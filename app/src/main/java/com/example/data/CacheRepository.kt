package com.example.data

import android.app.ActivityManager
import android.app.usage.StorageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.os.storage.StorageManager
import com.example.model.AppCacheInfo
import com.example.model.StorageSummary
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class ScanSnapshot(
    val apps: List<AppCacheInfo>,
    val summary: StorageSummary,
)

class CacheRepository(private val context: Context) {

    suspend fun scanDeviceAndApps(): ScanSnapshot = withContext(Dispatchers.IO) {
        val pm = context.packageManager
        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)

        val launcherActivities = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(
                launcherIntent,
                PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_ALL.toLong()),
            )
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(launcherIntent, PackageManager.MATCH_ALL)
        }

        val appInfoMap = LinkedHashMap<String, ApplicationInfo>()
        for (resolveInfo in launcherActivities) {
            val ai = resolveInfo.activityInfo?.applicationInfo ?: continue
            appInfoMap[ai.packageName] = ai
        }

        val apps = appInfoMap.values
            .filter { ai ->
                if (ai.packageName == context.packageName) return@filter false
                val isSystem = (ai.flags and ApplicationInfo.FLAG_SYSTEM) != 0
                !isSystem || !isCoreSystemPackage(ai.packageName)
            }
            .map { ai ->
                val label = runCatching { pm.getApplicationLabel(ai).toString() }
                    .getOrDefault(ai.packageName)
                val isSystem = (ai.flags and ApplicationInfo.FLAG_SYSTEM) != 0

                AppCacheInfo(
                    packageName = ai.packageName,
                    appName = label,
                    isSystemApp = isSystem,
                )
            }
            .sortedWith(
                compareBy<AppCacheInfo> { it.isSystemApp }
                    .thenBy { it.appName.lowercase(Locale.getDefault()) },
            )

        val (totalDeviceBytes, freeDeviceBytes) = queryDeviceStorageBytes()
        val (totalRamBytes, freeRamBytes) = queryDeviceRamBytes()
        val userAppsCount = apps.count { !it.isSystemApp }
        val systemAppsCount = apps.count { it.isSystemApp }

        ScanSnapshot(
            apps = apps,
            summary = StorageSummary(
                totalDeviceBytes = totalDeviceBytes,
                freeDeviceBytes = freeDeviceBytes,
                totalRamBytes = totalRamBytes,
                freeRamBytes = freeRamBytes,
                userAppsCount = userAppsCount,
                systemAppsCount = systemAppsCount,
            ),
        )
    }

    private fun isCoreSystemPackage(packageName: String): Boolean {
        val pkg = packageName.lowercase(Locale.ROOT)
        return pkg == "android" ||
            pkg.startsWith("com.android.settings") ||
            pkg.startsWith("com.android.systemui") ||
            pkg.startsWith("com.android.phone") ||
            pkg.startsWith("com.android.providers") ||
            pkg.startsWith("com.android.server") ||
            pkg.startsWith("com.android.packageinstaller") ||
            pkg.startsWith("com.google.android.packageinstaller") ||
            pkg.startsWith("com.google.android.gms") ||
            pkg.startsWith("com.google.android.gsf") ||
            pkg.startsWith("com.android.vending") ||
            pkg.contains("permissioncontroller") ||
            pkg.contains("telecom") ||
            pkg.contains("dialer") ||
            pkg.contains("contacts") ||
            pkg.contains("messaging") ||
            pkg.contains("overlay")
    }

    private fun queryDeviceStorageBytes(): Pair<Long, Long> {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val storageStatsManager =
                context.getSystemService(Context.STORAGE_STATS_SERVICE) as? StorageStatsManager
            if (storageStatsManager != null) {
                val result = runCatching {
                    val total = storageStatsManager.getTotalBytes(StorageManager.UUID_DEFAULT)
                    val free = storageStatsManager.getFreeBytes(StorageManager.UUID_DEFAULT)
                    total to free
                }.getOrNull()
                if (result != null && result.first > 0L) return result
            }
        }

        val statFs = StatFs(Environment.getDataDirectory().path)
        return statFs.totalBytes to statFs.availableBytes
    }

    private fun queryDeviceRamBytes(): Pair<Long, Long> {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return 0L to 0L
        val memInfo = ActivityManager.MemoryInfo()
        return runCatching {
            am.getMemoryInfo(memInfo)
            memInfo.totalMem to memInfo.availMem
        }.getOrDefault(0L to 0L)
    }

    companion object {
        fun formatBytes(bytes: Long): String {
            if (bytes <= 0L) return "0 B"
            val kb = 1024.0
            val mb = kb * 1024.0
            val gb = mb * 1024.0
            return when {
                bytes >= gb -> String.format(Locale.getDefault(), "%.2f GB", bytes / gb)
                bytes >= mb -> String.format(Locale.getDefault(), "%.1f MB", bytes / mb)
                bytes >= kb -> String.format(Locale.getDefault(), "%.0f KB", bytes / kb)
                else -> "$bytes B"
            }
        }

        fun calculateFreedSpace(
            freeBeforeBytes: Long,
            freeAfterBytes: Long,
        ): Long {
            return (freeAfterBytes - freeBeforeBytes).coerceAtLeast(0L)
        }
    }
}
