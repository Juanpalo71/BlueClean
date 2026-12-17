package com.example.service

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import com.example.MainActivity
import com.example.model.CleanMode
import com.example.model.PreCleanSnapshot
import com.example.model.RamCleanPhase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class CleanSessionState(
    val isActive: Boolean = false,
    val mode: CleanMode = CleanMode.CLEAR_CACHE,
    val ramPhase: RamCleanPhase = RamCleanPhase.NONE,
    val currentPackage: String? = null,
    val currentIndex: Int = 0,
    val totalCount: Int = 0,
    val hasClickedStorageForCurrent: Boolean = false,
    val scrollCountForCurrent: Int = 0,
    val lastScrollTimeMs: Long = 0L,
    val hasClickedClearForCurrent: Boolean = false,
    val awaitingDialogConfirm: Boolean = false,
    val storageClickTimeMs: Long = 0L,
    val clearedPackagesCount: Int = 0,
    val closedRecentWindows: List<String> = emptyList(),
    val completedSessionPendingReport: Boolean = false,
    val snapshot: PreCleanSnapshot? = null,
)

object CacheCleanCoordinator {

    private val _session = MutableStateFlow(CleanSessionState())
    val session: StateFlow<CleanSessionState> = _session.asStateFlow()

    private val queue = ArrayDeque<String>()
    private val handler = Handler(Looper.getMainLooper())
    private var appTimeoutRunnable: Runnable? = null
    private var advanceRunnable: Runnable? = null

    private var recentsTimeoutRunnable: Runnable? = null

    private const val RECENTS_PHASE_MAX_MS = 12_000L
    private const val PER_APP_CACHE_TIMEOUT_MS = 8000L
    private const val POST_CLEAR_DELAY_MS = 1100L
    private const val POST_CONFIRM_DELAY_MS = 450L

    fun startCleaning(
        context: Context,
        packagesToClean: List<String>,
        snapshot: PreCleanSnapshot,
        mode: CleanMode = CleanMode.CLEAR_CACHE,
    ) {
        cancelTimers()
        queue.clear()

        if (mode == CleanMode.FREE_RAM) {
            _session.value = CleanSessionState(
                isActive = true,
                mode = CleanMode.FREE_RAM,
                ramPhase = RamCleanPhase.CLOSING_RECENTS,
                totalCount = 0,
                snapshot = snapshot,
            )
            val appContext = context.applicationContext
            val recentsTimeout = Runnable {
                val latest = _session.value
                if (latest.isActive && latest.ramPhase == RamCleanPhase.CLOSING_RECENTS) {
                    finishRecentsPhase(CacheCleanerAccessibilityService.activeServiceOr(appContext))
                }
            }
            recentsTimeoutRunnable = recentsTimeout
            handler.postDelayed(recentsTimeout, RECENTS_PHASE_MAX_MS)
            CacheCleanerAccessibilityService.requestOpenRecents()
            return
        }

        queue.addAll(packagesToClean)

        if (queue.isEmpty()) {
            _session.value = CleanSessionState(
                isActive = false,
                mode = mode,
                completedSessionPendingReport = true,
                snapshot = snapshot,
            )
            return
        }

        _session.value = CleanSessionState(
            isActive = true,
            mode = mode,
            ramPhase = RamCleanPhase.NONE,
            totalCount = queue.size,
            snapshot = snapshot,
        )
        advanceToNextApp(context)
        CacheCleanerAccessibilityService.triggerPollIfRunning()
    }

    fun markRecentsWindowClosed(windowTitle: String) {
        val cleanTitle = windowTitle.trim()
        if (cleanTitle.isEmpty()) return
        val current = _session.value
        val exists = current.closedRecentWindows.any { it.equals(cleanTitle, ignoreCase = true) }
        if (!exists) {
            _session.value = current.copy(
                closedRecentWindows = current.closedRecentWindows + cleanTitle,
            )
        }
    }

    fun finishRecentsPhase(context: Context) {
        recentsTimeoutRunnable?.let { handler.removeCallbacks(it) }
        recentsTimeoutRunnable = null
        val current = _session.value
        if (!current.isActive || current.ramPhase != RamCleanPhase.CLOSING_RECENTS) return

        val launchContext = CacheCleanerAccessibilityService.activeServiceOr(context.applicationContext)
        finishSession(launchContext)
    }

    fun isCleaningActive(): Boolean = _session.value.isActive

    fun markStorageClicked() {
        _session.value = _session.value.copy(
            hasClickedStorageForCurrent = true,
            storageClickTimeMs = System.currentTimeMillis(),
        )
    }

    fun markScrolled() {
        val current = _session.value
        _session.value = current.copy(
            scrollCountForCurrent = current.scrollCountForCurrent + 1,
            lastScrollTimeMs = System.currentTimeMillis(),
        )
    }

    fun markClearCacheClicked(context: Context) {
        val current = _session.value
        if (!current.isActive || current.hasClickedClearForCurrent) return
        _session.value = current.copy(
            hasClickedClearForCurrent = true,
            awaitingDialogConfirm = true,
            clearedPackagesCount = current.clearedPackagesCount + 1,
        )
        scheduleAdvance(context, POST_CLEAR_DELAY_MS)
    }

    fun markClearCacheConfirmed(context: Context) {
        val current = _session.value
        if (!current.isActive || !current.awaitingDialogConfirm) return
        _session.value = current.copy(awaitingDialogConfirm = false)
        scheduleAdvance(context, POST_CONFIRM_DELAY_MS)
    }

    fun markCurrentAppSkipped(context: Context) {
        val current = _session.value
        if (!current.isActive || current.hasClickedClearForCurrent) return
        _session.value = current.copy(
            hasClickedClearForCurrent = true,
            awaitingDialogConfirm = false,
        )
        scheduleAdvance(context, 220L)
    }

    fun consumePendingReport(): CleanSessionState? {
        val current = _session.value
        if (!current.completedSessionPendingReport) return null
        _session.value = CleanSessionState()
        return current
    }

    fun cancelCleaning() {
        cancelTimers()
        queue.clear()
        _session.value = CleanSessionState()
    }

    private fun scheduleAdvance(context: Context, delayMs: Long) {
        advanceRunnable?.let { handler.removeCallbacks(it) }
        val launchContext = CacheCleanerAccessibilityService.activeServiceOr(context.applicationContext)
        val runnable = Runnable { advanceToNextApp(launchContext) }
        advanceRunnable = runnable
        handler.postDelayed(runnable, delayMs)
    }

    private fun advanceToNextApp(context: Context) {
        cancelTimers()
        val nextPkg = queue.removeFirstOrNull()
        if (nextPkg == null) {
            finishSession(context)
            return
        }

        val current = _session.value
        val nextIndex = current.currentIndex + 1
        _session.value = current.copy(
            currentPackage = nextPkg,
            currentIndex = nextIndex,
            hasClickedStorageForCurrent = false,
            scrollCountForCurrent = 0,
            lastScrollTimeMs = 0L,
            hasClickedClearForCurrent = false,
            awaitingDialogConfirm = false,
            storageClickTimeMs = 0L,
        )

        val launchContext = CacheCleanerAccessibilityService.activeServiceOr(context.applicationContext)
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", nextPkg, null)
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TASK,
            )
        }
        runCatching {
            launchContext.startActivity(intent)
        }.onFailure {
            advanceToNextApp(launchContext)
            return
        }

        val appContext = context.applicationContext
        val timeout = Runnable {
            val latest = _session.value
            if (latest.isActive && latest.currentPackage == nextPkg) {
                advanceToNextApp(CacheCleanerAccessibilityService.activeServiceOr(appContext))
            }
        }
        appTimeoutRunnable = timeout
        handler.postDelayed(timeout, PER_APP_CACHE_TIMEOUT_MS)
        CacheCleanerAccessibilityService.triggerPollIfRunning()
    }

    private fun finishSession(context: Context) {
        cancelTimers()
        val current = _session.value
        _session.value = current.copy(
            isActive = false,
            currentPackage = null,
            awaitingDialogConfirm = false,
            completedSessionPendingReport = true,
        )

        val launchContext = CacheCleanerAccessibilityService.activeServiceOr(context.applicationContext)
        val returnIntent = Intent(launchContext, MainActivity::class.java).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP,
            )
        }
        runCatching { launchContext.startActivity(returnIntent) }
    }

    private fun cancelTimers() {
        recentsTimeoutRunnable?.let { handler.removeCallbacks(it) }
        recentsTimeoutRunnable = null
        appTimeoutRunnable?.let { handler.removeCallbacks(it) }
        appTimeoutRunnable = null
        advanceRunnable?.let { handler.removeCallbacks(it) }
        advanceRunnable = null
    }
}
