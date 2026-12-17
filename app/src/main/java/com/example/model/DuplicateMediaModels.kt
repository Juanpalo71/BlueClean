package com.example.model

import android.net.Uri

enum class MediaType {
    IMAGE,
    VIDEO,
}

enum class DuplicateMediaFilter {
    ALL,
    IMAGES,
    VIDEOS,
}

enum class MediaAccessLevel {
    NONE,
    PARTIAL,
    FULL,
}

data class MediaItem(
    val id: Long,
    val uri: Uri,
    val displayName: String,
    val sizeBytes: Long,
    val dateAddedSeconds: Long,
    val mimeType: String,
    val bucketName: String,
    val mediaType: MediaType,
    val contentHash: String = "",
)

data class DuplicateMediaGroup(
    val groupKey: String,
    val mediaType: MediaType,
    val sizeBytes: Long,
    val original: MediaItem,
    val duplicates: List<MediaItem>,
) {
    val recoverableBytes: Long
        get() = sizeBytes * duplicates.size
}

data class DuplicateScanResult(
    val scannedImagesCount: Int = 0,
    val scannedVideosCount: Int = 0,
    val groups: List<DuplicateMediaGroup> = emptyList(),
) {
    val totalDuplicatesCount: Int
        get() = groups.sumOf { it.duplicates.size }

    val totalRecoverableBytes: Long
        get() = groups.sumOf { it.recoverableBytes }
}

data class DuplicateDeleteResult(
    val deletedCount: Int,
    val freedBytes: Long,
)
