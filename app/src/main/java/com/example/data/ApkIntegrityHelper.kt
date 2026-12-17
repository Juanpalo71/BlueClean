package com.example.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest

object ApkIntegrityHelper {

    private const val BUFFER_SIZE = 32 * 1024
    private const val SHARED_APKS_DIR = "shared_apks"
    const val VIRUSTOTAL_UPLOAD_URL = "https://www.virustotal.com/gui/home/upload"

    fun resolveInstalledApkFile(context: Context): File? {
        val apkPath = context.applicationInfo.publicSourceDir
            ?.takeIf { it.isNotBlank() }
            ?: context.applicationInfo.sourceDir
            ?: return null
        val file = File(apkPath)
        return file.takeIf { it.exists() && it.isFile && it.canRead() }
    }

    suspend fun computeInstalledApkSha256(context: Context): String? = withContext(Dispatchers.IO) {
        val sourceFile = resolveInstalledApkFile(context) ?: return@withContext null
        computeFileSha256(sourceFile)
    }

    fun computeFileSha256(file: File): String? {
        if (!file.exists() || !file.isFile || !file.canRead()) return null
        return runCatching {
            BufferedInputStream(FileInputStream(file), BUFFER_SIZE).use { input ->
                val digest = MessageDigest.getInstance("SHA-256")
                val buffer = ByteArray(BUFFER_SIZE)
                var read = input.read(buffer)
                while (read > 0) {
                    digest.update(buffer, 0, read)
                    read = input.read(buffer)
                }
                digest.digest().joinToString("") { "%02x".format(it) }
            }
        }.getOrNull()
    }

    suspend fun duplicateApkToShareCache(context: Context): File? = withContext(Dispatchers.IO) {
        val sourceFile = resolveInstalledApkFile(context) ?: return@withContext null
        duplicateFileToDir(
            sourceFile = sourceFile,
            targetDir = File(context.cacheDir, SHARED_APKS_DIR),
            fileName = buildExportFileName(context),
        )
    }

    fun duplicateFileToDir(
        sourceFile: File,
        targetDir: File,
        fileName: String,
    ): File? {
        if (!sourceFile.exists() || !sourceFile.isFile || !sourceFile.canRead()) return null
        return runCatching {
            if (!targetDir.exists()) targetDir.mkdirs()
            val destination = File(targetDir, fileName)
            BufferedInputStream(FileInputStream(sourceFile), BUFFER_SIZE).use { input ->
                FileOutputStream(destination, false).use { output ->
                    val buffer = ByteArray(BUFFER_SIZE)
                    var read = input.read(buffer)
                    while (read > 0) {
                        output.write(buffer, 0, read)
                        read = input.read(buffer)
                    }
                    output.flush()
                }
            }
            destination
        }.getOrNull()
    }

    suspend fun copyInstalledApkToUri(
        context: Context,
        destinationUri: Uri,
    ): Boolean = withContext(Dispatchers.IO) {
        val sourceFile = resolveInstalledApkFile(context) ?: return@withContext false
        runCatching {
            BufferedInputStream(FileInputStream(sourceFile), BUFFER_SIZE).use { input ->
                context.contentResolver.openOutputStream(destinationUri)?.use { output ->
                    val buffer = ByteArray(BUFFER_SIZE)
                    var read = input.read(buffer)
                    while (read > 0) {
                        output.write(buffer, 0, read)
                        read = input.read(buffer)
                    }
                    output.flush()
                    true
                } ?: false
            }
        }.getOrDefault(false)
    }

    fun buildExportFileName(context: Context): String {
        val versionName = runCatching {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull()?.takeIf { it.isNotBlank() } ?: "1.0"
        val cleanVersion = versionName.replace(Regex("[^A-Za-z0-9._-]"), "_")
        return "BlueClean-v$cleanVersion.apk"
    }

    fun createShareApkChooserIntent(
        context: Context,
        duplicatedApkFile: File,
        chooserTitle: String,
    ): Intent {
        val contentUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            duplicatedApkFile,
        )
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "application/vnd.android.package-archive"
            putExtra(Intent.EXTRA_STREAM, contentUri)
            putExtra(Intent.EXTRA_SUBJECT, duplicatedApkFile.name)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Intent.createChooser(sendIntent, chooserTitle).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun buildVirusTotalFileUrl(sha256: String): String {
        val normalized = sha256.trim().lowercase()
        return if (normalized.isNotEmpty()) {
            "https://www.virustotal.com/gui/file/$normalized"
        } else {
            VIRUSTOTAL_UPLOAD_URL
        }
    }

    fun createVirusTotalUploadIntent(): Intent {
        return Intent(Intent.ACTION_VIEW, Uri.parse(VIRUSTOTAL_UPLOAD_URL)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun createVirusTotalFileLookupIntent(sha256: String): Intent {
        return Intent(Intent.ACTION_VIEW, Uri.parse(buildVirusTotalFileUrl(sha256))).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }
}
