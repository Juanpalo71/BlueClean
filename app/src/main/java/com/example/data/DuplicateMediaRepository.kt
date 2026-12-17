package com.example.data

import android.content.ContentResolver
import android.content.ContentUris
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Size
import com.example.model.DuplicateMediaGroup
import com.example.model.DuplicateScanResult
import com.example.model.MediaItem
import com.example.model.MediaType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.security.MessageDigest

class DuplicateMediaRepository(private val context: Context) {

    suspend fun scanForDuplicates(): DuplicateScanResult = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val images = queryMediaCollection(
            resolver = resolver,
            collectionUri = MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            mediaType = MediaType.IMAGE,
        )
        val videos = queryMediaCollection(
            resolver = resolver,
            collectionUri = MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
            mediaType = MediaType.VIDEO,
        )

        val allItems = images + videos
        val sizeCollisionCandidates = allItems
            .groupBy { it.mediaType to it.sizeBytes }
            .values
            .filter { it.size >= 2 }
            .flatten()

        val hashedCandidates = sizeCollisionCandidates.mapNotNull { item ->
            val hash = computeSha256(resolver, item.uri) ?: return@mapNotNull null
            item.copy(contentHash = hash)
        }

        val groups = groupExactDuplicates(hashedCandidates)
        DuplicateScanResult(
            scannedImagesCount = images.size,
            scannedVideosCount = videos.size,
            groups = groups,
        )
    }

    suspend fun loadThumbnail(item: MediaItem, sizePx: Int = 160): Bitmap? = withContext(Dispatchers.IO) {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                context.contentResolver.loadThumbnail(item.uri, Size(sizePx, sizePx), null)
            } else {
                @Suppress("DEPRECATION")
                when (item.mediaType) {
                    MediaType.IMAGE -> MediaStore.Images.Thumbnails.getThumbnail(
                        context.contentResolver,
                        item.id,
                        MediaStore.Images.Thumbnails.MINI_KIND,
                        null,
                    )
                    MediaType.VIDEO -> MediaStore.Video.Thumbnails.getThumbnail(
                        context.contentResolver,
                        item.id,
                        MediaStore.Video.Thumbnails.MINI_KIND,
                        null,
                    )
                }
            }
        }.getOrNull()
    }

    private fun queryMediaCollection(
        resolver: ContentResolver,
        collectionUri: Uri,
        mediaType: MediaType,
    ): List<MediaItem> {
        val projection = arrayOf(
            MediaStore.MediaColumns._ID,
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.SIZE,
            MediaStore.MediaColumns.DATE_ADDED,
            MediaStore.MediaColumns.MIME_TYPE,
            MediaStore.MediaColumns.BUCKET_DISPLAY_NAME,
        )
        val selection = "${MediaStore.MediaColumns.SIZE} > 0"
        val items = mutableListOf<MediaItem>()

        runCatching {
            resolver.query(
                collectionUri,
                projection,
                selection,
                null,
                "${MediaStore.MediaColumns.DATE_ADDED} ASC",
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.SIZE)
                val dateCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_ADDED)
                val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.MIME_TYPE)
                val bucketCol = cursor.getColumnIndex(MediaStore.MediaColumns.BUCKET_DISPLAY_NAME)

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val size = cursor.getLong(sizeCol)
                    if (size <= 0L) continue
                    val name = cursor.getString(nameCol)?.takeIf { it.isNotBlank() } ?: "#$id"
                    val dateAdded = cursor.getLong(dateCol)
                    val mime = cursor.getString(mimeCol).orEmpty()
                    val bucket = if (bucketCol >= 0) {
                        cursor.getString(bucketCol)?.takeIf { it.isNotBlank() } ?: "Galería"
                    } else {
                        "Galería"
                    }
                    val contentUri = ContentUris.withAppendedId(collectionUri, id)
                    items.add(
                        MediaItem(
                            id = id,
                            uri = contentUri,
                            displayName = name,
                            sizeBytes = size,
                            dateAddedSeconds = dateAdded,
                            mimeType = mime,
                            bucketName = bucket,
                            mediaType = mediaType,
                        ),
                    )
                }
            }
        }

        return items
    }

    private fun computeSha256(resolver: ContentResolver, uri: Uri): String? {
        return runCatching {
            resolver.openInputStream(uri)?.use { stream ->
                val buffered = BufferedInputStream(stream, HASH_BUFFER_SIZE)
                val digest = MessageDigest.getInstance("SHA-256")
                val buffer = ByteArray(HASH_BUFFER_SIZE)
                var read = buffered.read(buffer)
                while (read > 0) {
                    digest.update(buffer, 0, read)
                    read = buffered.read(buffer)
                }
                digest.digest().joinToString("") { byte -> "%02x".format(byte) }
            }
        }.getOrNull()
    }

    companion object {
        private const val HASH_BUFFER_SIZE = 32 * 1024

        fun groupExactDuplicates(items: List<MediaItem>): List<DuplicateMediaGroup> {
            return items
                .filter { it.sizeBytes > 0L && it.contentHash.isNotBlank() }
                .groupBy { Triple(it.mediaType, it.sizeBytes, it.contentHash) }
                .values
                .filter { it.size >= 2 }
                .map { identical ->
                    val sorted = identical.sortedWith(
                        compareBy<MediaItem>(
                            { if (it.dateAddedSeconds > 0L) it.dateAddedSeconds else Long.MAX_VALUE },
                            { it.displayName.length },
                            { it.id },
                        ),
                    )
                    val original = sorted.first()
                    val duplicates = sorted.drop(1)
                    DuplicateMediaGroup(
                        groupKey = "${original.mediaType.name}:${original.sizeBytes}:${original.contentHash}",
                        mediaType = original.mediaType,
                        sizeBytes = original.sizeBytes,
                        original = original,
                        duplicates = duplicates,
                    )
                }
                .sortedByDescending { it.recoverableBytes }
        }

        fun filterDeletableDuplicateUris(
            groups: List<DuplicateMediaGroup>,
            selectedUris: Set<Uri>,
        ): List<Uri> {
            val allowedDuplicateUris = groups
                .flatMap { group -> group.duplicates.map { it.uri } }
                .toSet()
            return selectedUris.filter { it in allowedDuplicateUris }
        }
    }
}
