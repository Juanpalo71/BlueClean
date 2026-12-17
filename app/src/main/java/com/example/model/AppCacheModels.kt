package com.example.model

enum class AppFilter {
    USER_DOWNLOADED,
    SYSTEM_NON_CRITICAL,
    ALL,
}

enum class CleanMode {
    CLEAR_CACHE,
    FREE_RAM,
}

enum class CleanOutcome {
    SUCCESS,
    NO_CACHE_TO_CLEAN,
    CANCELED,
}

enum class RamCleanPhase {
    NONE,
    CLOSING_RECENTS,
    STOPPING_BACKGROUND,
}

enum class RamAppCloseStatus {
    WINDOW_CLOSED,
    STOPPED,
    ALREADY_INACTIVE,
}

data class ClosedBackgroundApp(
    val packageName: String,
    val appName: String,
    val status: RamAppCloseStatus,
)

data class PermissionState(
    val hasAccessibilityService: Boolean = false,
) {
    val allGranted: Boolean
        get() = hasAccessibilityService
}

data class AppCacheInfo(
    val packageName: String,
    val appName: String,
    val isSystemApp: Boolean,
)

data class StorageSummary(
    val totalDeviceBytes: Long = 0L,
    val freeDeviceBytes: Long = 0L,
    val totalRamBytes: Long = 0L,
    val freeRamBytes: Long = 0L,
    val userAppsCount: Int = 0,
    val systemAppsCount: Int = 0,
) {
    val totalAppsCount: Int
        get() = userAppsCount + systemAppsCount
}

data class CacheCleanResult(
    val outcome: CleanOutcome,
    val freedBytes: Long,
    val freeSpaceBeforeBytes: Long,
    val freeSpaceAfterBytes: Long,
    val appsCleanedCount: Int,
    val timestampMillis: Long = System.currentTimeMillis(),
)

data class RamCleanResult(
    val freedRamBytes: Long,
    val ramBeforeBytes: Long,
    val ramAfterBytes: Long,
    val closedApps: List<ClosedBackgroundApp>,
    val timestampMillis: Long = System.currentTimeMillis(),
) {
    val stoppedCount: Int
        get() = closedApps.count {
            it.status == RamAppCloseStatus.STOPPED || it.status == RamAppCloseStatus.WINDOW_CLOSED
        }
}

data class PreCleanSnapshot(
    val freeSpaceBeforeBytes: Long,
    val freeRamBeforeBytes: Long = 0L,
)
