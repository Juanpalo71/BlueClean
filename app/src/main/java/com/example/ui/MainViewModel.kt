package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AppLanguage
import com.example.data.AppPreferences
import com.example.data.CacheRepository
import com.example.data.PermissionHelper
import com.example.model.AppCacheInfo
import com.example.model.AppFilter
import com.example.model.CacheCleanResult
import com.example.model.CleanMode
import com.example.model.CleanOutcome
import com.example.model.ClosedBackgroundApp
import com.example.model.PermissionState
import com.example.model.PreCleanSnapshot
import com.example.model.RamAppCloseStatus
import com.example.model.RamCleanResult
import com.example.model.StorageSummary
import com.example.notifications.CacheReminderScheduler
import com.example.service.CacheCleanCoordinator
import com.example.service.CleanSessionState
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class BlueCleanTab {
    CLEAN,
    DUPLICATES,
    FUNCTIONS,
}

enum class FunctionsSubTab {
    ABOUT,
    SETTINGS,
    VIRUSTOTAL,
}

data class CacheCleanerUiState(
    val permissions: PermissionState = PermissionState(),
    val isScanning: Boolean = true,
    val isCleaning: Boolean = false,
    val cleaningStatusText: String? = null,
    val storageSummary: StorageSummary = StorageSummary(),
    val apps: List<AppCacheInfo> = emptyList(),
    val selectedFilter: AppFilter = AppFilter.USER_DOWNLOADED,
    val selectedTab: BlueCleanTab = BlueCleanTab.CLEAN,
    val functionsSubTab: FunctionsSubTab = FunctionsSubTab.ABOUT,
    val isBlackTheme: Boolean = false,
    val appLanguage: AppLanguage = AppLanguage.SPANISH,
    val cleanResult: CacheCleanResult? = null,
    val ramCleanResult: RamCleanResult? = null,
    val showRamClosingDialog: Boolean = false,
    val showPermissionsDialog: Boolean = false,
    val showDonateDialog: Boolean = false,
    val showWelcomeScreen: Boolean = true,
    val showFiveDayReminderBanner: Boolean = false,
    val reminderBannerDismissedForSession: Boolean = false,
) {
    val filteredApps: List<AppCacheInfo>
        get() = when (selectedFilter) {
            AppFilter.USER_DOWNLOADED -> apps.filter { !it.isSystemApp }
            AppFilter.SYSTEM_NON_CRITICAL -> apps.filter { it.isSystemApp }
            AppFilter.ALL -> apps
        }
}

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = CacheRepository(application.applicationContext)

    private val _uiState = MutableStateFlow(
        CacheCleanerUiState(
            isBlackTheme = AppPreferences.isBlackThemeEnabled(application),
            appLanguage = AppPreferences.getAppLanguage(application),
        ),
    )
    val uiState: StateFlow<CacheCleanerUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            CacheCleanCoordinator.session.collect { session ->
                if (session.isActive) {
                    val localizedContext = AppPreferences.wrapContextWithLocale(getApplication())
                    val pkgLabel = _uiState.value.apps
                        .firstOrNull { it.packageName == session.currentPackage }
                        ?.appName ?: session.currentPackage.orEmpty()
                    val statusText = when {
                        session.mode == CleanMode.FREE_RAM ->
                            localizedContext.getString(com.example.R.string.status_closing_recents)
                        session.totalCount > 0 -> {
                            localizedContext.getString(
                                com.example.R.string.status_cleaning_progress_format,
                                session.currentIndex,
                                session.totalCount,
                                pkgLabel,
                            )
                        }
                        else -> null
                    }
                    _uiState.update {
                        it.copy(
                            isCleaning = true,
                            cleaningStatusText = statusText,
                        )
                    }
                }
            }
        }
        refreshPermissionsAndScan()
    }

    fun refreshPermissionsAndScan() {
        val context = getApplication<Application>().applicationContext
        CacheReminderScheduler.ensureNotificationChannel(context)
        CacheReminderScheduler.ensureScheduled(context)
        val perms = PermissionHelper.checkPermissions(context)
        val pendingReport = CacheCleanCoordinator.consumePendingReport()
        if (pendingReport?.mode == CleanMode.CLEAR_CACHE) {
            CacheReminderScheduler.markCacheCleanedAndReschedule(context)
        }

        _uiState.update {
            it.copy(
                permissions = perms,
                isScanning = true,
                showPermissionsDialog = if (perms.allGranted) false else it.showPermissionsDialog,
                showFiveDayReminderBanner = if (pendingReport?.mode == CleanMode.CLEAR_CACHE) false else it.showFiveDayReminderBanner,
            )
        }

        viewModelScope.launch {
            if (pendingReport != null) {
                delay(450L)
            }
            val snapshot = repository.scanDeviceAndApps()
            val cacheResult = pendingReport
                ?.takeIf { it.mode == CleanMode.CLEAR_CACHE }
                ?.let { buildCleanResult(it, snapshot.summary) }
            val ramResult = pendingReport
                ?.takeIf { it.mode == CleanMode.FREE_RAM }
                ?.let { buildRamCleanResult(it, snapshot.apps, snapshot.summary) }
            val reminderDue = CacheReminderScheduler.hasFiveDaysElapsed(context)

            _uiState.update {
                it.copy(
                    isScanning = false,
                    isCleaning = CacheCleanCoordinator.isCleaningActive(),
                    cleaningStatusText = if (CacheCleanCoordinator.isCleaningActive()) it.cleaningStatusText else null,
                    apps = snapshot.apps,
                    storageSummary = snapshot.summary,
                    cleanResult = cacheResult ?: it.cleanResult,
                    ramCleanResult = ramResult ?: it.ramCleanResult,
                    showRamClosingDialog = ramResult != null || it.showRamClosingDialog,
                    showFiveDayReminderBanner = reminderDue && !it.reminderBannerDismissedForSession,
                )
            }
        }
    }

    fun onFilterSelected(filter: AppFilter) {
        _uiState.update { it.copy(selectedFilter = filter) }
    }

    fun onTabSelected(tab: BlueCleanTab) {
        _uiState.update { it.copy(selectedTab = tab) }
    }

    fun onFunctionsSubTabSelected(subTab: FunctionsSubTab) {
        _uiState.update { it.copy(functionsSubTab = subTab) }
    }

    fun setBlackTheme(enabled: Boolean) {
        AppPreferences.setBlackThemeEnabled(getApplication(), enabled)
        _uiState.update { it.copy(isBlackTheme = enabled) }
    }

    fun setAppLanguage(language: AppLanguage): Boolean {
        if (_uiState.value.appLanguage == language) return false
        AppPreferences.setAppLanguage(getApplication(), language)
        _uiState.update { it.copy(appLanguage = language) }
        return true
    }

    fun setShowDonateDialog(show: Boolean) {
        _uiState.update { it.copy(showDonateDialog = show) }
    }

    fun onBroomFabClick() {
        startAutomatedSweep(mode = CleanMode.CLEAR_CACHE)
    }

    fun onFreeRamClick() {
        startAutomatedSweep(mode = CleanMode.FREE_RAM)
    }

    private fun startAutomatedSweep(mode: CleanMode) {
        val current = _uiState.value
        if (current.isScanning || current.isCleaning) return

        val context = getApplication<Application>().applicationContext
        val perms = PermissionHelper.checkPermissions(context)
        _uiState.update { it.copy(permissions = perms) }

        if (!perms.allGranted) {
            _uiState.update { it.copy(showPermissionsDialog = true) }
            return
        }

        val activeFilter = current.selectedFilter
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isCleaning = true,
                    cleanResult = if (mode == CleanMode.CLEAR_CACHE) null else it.cleanResult,
                    showRamClosingDialog = false,
                )
            }
            val beforeSnapshot = repository.scanDeviceAndApps()
            val preClean = PreCleanSnapshot(
                freeSpaceBeforeBytes = beforeSnapshot.summary.freeDeviceBytes,
                freeRamBeforeBytes = beforeSnapshot.summary.freeRamBytes,
            )

            val packagesToClean = if (mode == CleanMode.CLEAR_CACHE) {
                beforeSnapshot.apps
                    .filter { app ->
                        if (app.packageName == context.packageName) return@filter false
                        when (activeFilter) {
                            AppFilter.USER_DOWNLOADED -> !app.isSystemApp
                            AppFilter.SYSTEM_NON_CRITICAL -> app.isSystemApp
                            AppFilter.ALL -> true
                        }
                    }
                    .map { it.packageName }
            } else {
                emptyList()
            }

            if (packagesToClean.isEmpty() && mode == CleanMode.CLEAR_CACHE) {
                CacheReminderScheduler.markCacheCleanedAndReschedule(context)
                _uiState.update {
                    it.copy(
                        isCleaning = false,
                        apps = beforeSnapshot.apps,
                        storageSummary = beforeSnapshot.summary,
                        showFiveDayReminderBanner = false,
                        cleanResult = CacheCleanResult(
                            outcome = CleanOutcome.NO_CACHE_TO_CLEAN,
                            freedBytes = 0L,
                            freeSpaceBeforeBytes = preClean.freeSpaceBeforeBytes,
                            freeSpaceAfterBytes = beforeSnapshot.summary.freeDeviceBytes,
                            appsCleanedCount = 0,
                        ),
                    )
                }
                return@launch
            }

            CacheCleanCoordinator.startCleaning(
                context = context,
                packagesToClean = packagesToClean,
                snapshot = preClean,
                mode = mode,
            )
        }
    }

    fun dismissPermissionsDialog() {
        _uiState.update { it.copy(showPermissionsDialog = false) }
    }

    fun dismissWelcomeScreen() {
        _uiState.update { it.copy(showWelcomeScreen = false) }
    }

    fun dismissFiveDayReminderBanner() {
        _uiState.update {
            it.copy(
                showFiveDayReminderBanner = false,
                reminderBannerDismissedForSession = true,
            )
        }
    }

    fun dismissCleanResult() {
        _uiState.update { it.copy(cleanResult = null) }
    }

    fun dismissRamClosingDialog() {
        _uiState.update { it.copy(showRamClosingDialog = false) }
    }

    private fun buildCleanResult(
        session: CleanSessionState,
        afterSummary: StorageSummary,
    ): CacheCleanResult? {
        val preClean = session.snapshot ?: return null
        val freed = CacheRepository.calculateFreedSpace(
            freeBeforeBytes = preClean.freeSpaceBeforeBytes,
            freeAfterBytes = afterSummary.freeDeviceBytes,
        )
        val cleanedCount = session.clearedPackagesCount
        val outcome = if (freed > 0L || cleanedCount > 0) {
            CleanOutcome.SUCCESS
        } else {
            CleanOutcome.NO_CACHE_TO_CLEAN
        }
        return CacheCleanResult(
            outcome = outcome,
            freedBytes = freed,
            freeSpaceBeforeBytes = preClean.freeSpaceBeforeBytes,
            freeSpaceAfterBytes = afterSummary.freeDeviceBytes,
            appsCleanedCount = cleanedCount,
        )
    }

    private fun buildRamCleanResult(
        session: CleanSessionState,
        apps: List<AppCacheInfo>,
        afterSummary: StorageSummary,
    ): RamCleanResult? {
        val preClean = session.snapshot ?: return null
        val appsByLowerName = apps.associateBy { it.appName.trim().lowercase() }

        val closedWindowEntries = session.closedRecentWindows.mapIndexed { idx, title ->
            val matchedApp = appsByLowerName[title.trim().lowercase()]
            ClosedBackgroundApp(
                packageName = matchedApp?.packageName ?: "recent:$idx:$title",
                appName = matchedApp?.appName ?: title,
                status = RamAppCloseStatus.WINDOW_CLOSED,
            )
        }.distinctBy { it.packageName }

        val freedRam = (afterSummary.freeRamBytes - preClean.freeRamBeforeBytes).coerceAtLeast(0L)
        return RamCleanResult(
            freedRamBytes = freedRam,
            ramBeforeBytes = preClean.freeRamBeforeBytes,
            ramAfterBytes = afterSummary.freeRamBytes,
            closedApps = closedWindowEntries,
        )
    }
}
