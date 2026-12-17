package com.example.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Context
import android.graphics.Path
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.example.model.CleanMode

class CacheCleanerAccessibilityService : AccessibilityService() {

    private val pollHandler = Handler(Looper.getMainLooper())
    private var recentsOpenedAtMs: Long = 0L
    private var lastRecentsActionMs: Long = 0L
    private var recentsScrollCount: Int = 0
    private var recentsIdleChecks: Int = 0
    private var recentsDismissCount: Int = 0
    private var retriedOpenRecents: Boolean = false
    private val attemptedRecentsCards = mutableMapOf<String, Int>()
    private val pollRunnable = object : Runnable {
        override fun run() {
            if (!CacheCleanCoordinator.isCleaningActive()) return
            processCurrentWindow()
            if (CacheCleanCoordinator.isCleaningActive()) {
                pollHandler.postDelayed(this, POLL_INTERVAL_MS)
            }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onDestroy() {
        pollHandler.removeCallbacks(pollRunnable)
        if (instance === this) instance = null
        super.onDestroy()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (!CacheCleanCoordinator.isCleaningActive()) return
        val pkg = event?.packageName?.toString() ?: return
        if (pkg == applicationContext.packageName) return
        processCurrentWindow()
    }

    override fun onInterrupt() {
        pollHandler.removeCallbacks(pollRunnable)
        CacheCleanCoordinator.cancelCleaning()
    }

    private fun schedulePoll() {
        pollHandler.removeCallbacks(pollRunnable)
        pollHandler.postDelayed(pollRunnable, 220L)
    }

    private fun openRecentsAndPoll() {
        recentsOpenedAtMs = System.currentTimeMillis()
        lastRecentsActionMs = 0L
        recentsScrollCount = 0
        recentsIdleChecks = 0
        recentsDismissCount = 0
        retriedOpenRecents = false
        attemptedRecentsCards.clear()

        performGlobalAction(GLOBAL_ACTION_RECENTS)
        pollHandler.removeCallbacks(pollRunnable)
        pollHandler.postDelayed(pollRunnable, RECENTS_SETTLE_DELAY_MS)
    }

    private fun processCurrentWindow() {
        if (!CacheCleanCoordinator.isCleaningActive()) return
        val state = CacheCleanCoordinator.session.value
        val roots = collectCandidateRoots()
        if (roots.isEmpty()) return

        if (state.mode == CleanMode.FREE_RAM) {
            processClosingRecentsWindow(roots)
        } else {
            processClearCacheWindow(state, roots)
        }
    }

    private fun processClosingRecentsWindow(roots: List<AccessibilityNodeInfo>) {
        val now = System.currentTimeMillis()
        if (now - recentsOpenedAtMs < RECENTS_SETTLE_DELAY_MS) return
        if (now - lastRecentsActionMs < RECENTS_ACTION_COOLDOWN_MS) return

        val activePkg = rootInActiveWindow?.packageName?.toString()
        if (activePkg == applicationContext.packageName) {
            if (!retriedOpenRecents && now - recentsOpenedAtMs > 1000L) {
                retriedOpenRecents = true
                performGlobalAction(GLOBAL_ACTION_RECENTS)
                lastRecentsActionMs = now
            } else if (now - recentsOpenedAtMs > 2600L) {
                CacheCleanCoordinator.finishRecentsPhase(this)
            }
            return
        }

        if (recentsDismissCount >= MAX_RECENTS_DISMISSALS) {
            CacheCleanCoordinator.finishRecentsPhase(this)
            return
        }

        val dm = resources.displayMetrics
        val screenW = dm.widthPixels.coerceAtLeast(1)
        val screenH = dm.heightPixels.coerceAtLeast(1)
        var sawBlueCleanCard = false

        for (root in roots) {
            val rootPkg = root.packageName?.toString() ?: continue
            if (rootPkg == applicationContext.packageName) continue

            val windowTexts = collectWindowTexts(root)
            if (AccessibilityNodeMatcher.isRecentsEmptyMessage(windowTexts)) {
                CacheCleanCoordinator.finishRecentsPhase(this)
                return
            }

            val candidates = findRecentsTaskCards(root, screenW, screenH)
            for (card in candidates) {
                val cardTexts = collectSubtreeTexts(card.node)
                if (cardTexts.isNotEmpty() && cardTexts.all { AccessibilityNodeMatcher.isRecentsSystemControlText(it) }) {
                    continue
                }
                if (AccessibilityNodeMatcher.isBlueCleanLabel(cardTexts)) {
                    sawBlueCleanCard = true
                    continue
                }

                val title = cardTexts.firstOrNull {
                    !AccessibilityNodeMatcher.isRecentsSystemControlText(it) && it.length in 2..60
                } ?: card.node.packageName?.toString()?.takeIf {
                    !it.contains("launcher") && !it.contains("systemui")
                } ?: "Aplicación reciente"

                val cardKey = "${title.lowercase()}@${card.bounds.left / 48}_${card.bounds.top / 48}"
                val attempts = attemptedRecentsCards[cardKey] ?: 0
                if (attempts >= 2) continue

                val dismissed = dismissRecentsCard(card.node, card.bounds, attempt = attempts, screenW = screenW)
                if (dismissed) {
                    attemptedRecentsCards[cardKey] = attempts + 1
                    recentsDismissCount++
                    lastRecentsActionMs = now
                    recentsIdleChecks = 0
                    CacheCleanCoordinator.markRecentsWindowClosed(title)
                    return
                }
            }
        }

        if (recentsScrollCount < MAX_RECENTS_SCROLLS) {
            val scrolled = scrollRecentsForMoreWindows(roots, screenW, screenH)
            recentsScrollCount++
            lastRecentsActionMs = now
            if (scrolled) {
                return
            }
        }

        recentsIdleChecks++
        if (recentsIdleChecks >= 2 || (sawBlueCleanCard && recentsScrollCount >= MAX_RECENTS_SCROLLS)) {
            CacheCleanCoordinator.finishRecentsPhase(this)
        }
    }

    private data class RecentsCardCandidate(
        val node: AccessibilityNodeInfo,
        val bounds: Rect,
    )

    private fun findRecentsTaskCards(
        root: AccessibilityNodeInfo,
        screenW: Int,
        screenH: Int,
    ): List<RecentsCardCandidate> {
        val result = mutableListOf<RecentsCardCandidate>()
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)

        while (queue.isNotEmpty()) {
            val node = queue.removeFirst()
            val viewId = node.viewIdResourceName?.lowercase().orEmpty()
            val rect = Rect()
            node.getBoundsInScreen(rect)

            val validSize = rect.width() >= (screenW * 0.24f) &&
                rect.height() >= (screenH * 0.18f) &&
                rect.width() <= (screenW * 0.96f) &&
                rect.centerX() in 0..screenW &&
                rect.centerY() in 0..screenH

            val looksLikeTaskView = viewId.contains("task_view") ||
                viewId.contains("taskview") ||
                viewId.contains("recent_card") ||
                viewId.contains("snapshot") ||
                (node.parent?.isScrollable == true && (node.isClickable || node.childCount > 0))

            if (validSize && looksLikeTaskView) {
                result.add(RecentsCardCandidate(node, rect))
                continue
            }

            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { queue.add(it) }
            }
        }
        return result
    }

    private fun collectSubtreeTexts(node: AccessibilityNodeInfo): List<String> {
        val texts = mutableListOf<String>()
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(node)
        var visited = 0
        while (queue.isNotEmpty() && visited < 30) {
            val current = queue.removeFirst()
            visited++
            current.text?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let { texts.add(it) }
            current.contentDescription?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let { texts.add(it) }
            for (i in 0 until current.childCount) {
                current.getChild(i)?.let { queue.add(it) }
            }
        }
        return texts
    }

    private fun dismissRecentsCard(
        cardNode: AccessibilityNodeInfo,
        bounds: Rect,
        attempt: Int,
        screenW: Int,
    ): Boolean {
        val dismissButton = findTaskDismissButton(cardNode)
        if (dismissButton != null) {
            val clickable = findClickableAncestor(dismissButton)
            if (clickable != null && clickable.isEnabled && clickable.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                return true
            }
        }

        val supportsDismiss = cardNode.actionList.any { it.id == AccessibilityNodeInfo.ACTION_DISMISS }
        if (supportsDismiss && cardNode.performAction(AccessibilityNodeInfo.ACTION_DISMISS)) {
            return true
        }

        val startX = bounds.centerX().toFloat().coerceIn(40f, (screenW - 40).toFloat())
        val startY = bounds.centerY().toFloat().coerceAtLeast(140f)
        return if (attempt == 0) {
            val endY = (bounds.top - bounds.height() * 0.45f).coerceAtLeast(24f)
            dispatchSwipeGesture(startX, startY, startX, endY, durationMs = 220L)
        } else {
            val endX = if (bounds.centerX() < screenW / 2) 24f else (screenW - 24).toFloat()
            dispatchSwipeGesture(startX, startY, endX, startY, durationMs = 220L)
        }
    }

    private fun findTaskDismissButton(cardRoot: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(cardRoot)
        while (queue.isNotEmpty()) {
            val node = queue.removeFirst()
            if (AccessibilityNodeMatcher.isTaskDismissButton(
                    text = node.text?.toString(),
                    contentDescription = node.contentDescription?.toString(),
                    viewIdResourceName = node.viewIdResourceName,
                )
            ) {
                return node
            }
            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { queue.add(it) }
            }
        }
        return null
    }

    private fun scrollRecentsForMoreWindows(
        roots: List<AccessibilityNodeInfo>,
        screenW: Int,
        screenH: Int,
    ): Boolean {
        for (root in roots) {
            val scrollable = findScrollableNode(root)
            if (scrollable != null) {
                if (scrollable.performAction(AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD)) {
                    return true
                }
                if (scrollable.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)) {
                    return true
                }
            }
        }
        val y = (screenH * 0.48f)
        return dispatchSwipeGesture(
            startX = screenW * 0.25f,
            startY = y,
            endX = screenW * 0.78f,
            endY = y,
            durationMs = 240L,
        )
    }

    private fun dispatchSwipeGesture(
        startX: Float,
        startY: Float,
        endX: Float,
        endY: Float,
        durationMs: Long,
    ): Boolean {
        val path = Path().apply {
            moveTo(startX, startY)
            lineTo(endX, endY)
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, durationMs)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        return dispatchGesture(gesture, null, null)
    }

    private fun processClearCacheWindow(
        state: CleanSessionState,
        roots: List<AccessibilityNodeInfo>,
    ) {
        // Handle OEM confirmation dialogs (e.g., MIUI / HyperOS "¿Limpiar caché?" -> "Aceptar")
        if (state.hasClickedClearForCurrent) {
            if (!state.awaitingDialogConfirm) return
            for (root in roots) {
                val rootPkg = root.packageName?.toString()
                if (rootPkg == applicationContext.packageName || rootPkg == "com.android.systemui") continue

                val windowTexts = collectWindowTexts(root)
                if (AccessibilityNodeMatcher.isCacheConfirmationDialog(windowTexts)) {
                    val confirmBtn = findCacheConfirmButton(root)
                    val clickable = findClickableAncestor(confirmBtn)
                    if (clickable != null && clickable.isEnabled && confirmBtn?.isEnabled == true) {
                        if (clickable.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                            CacheCleanCoordinator.markClearCacheConfirmed(this)
                            return
                        }
                    }
                }
            }
            return
        }

        for (root in roots) {
            val rootPkg = root.packageName?.toString()
            if (rootPkg == applicationContext.packageName || rootPkg == "com.android.systemui") continue

            // Step 2: Check for Clear Cache button (strictly cache-only across languages)
            val clearCacheNode = findClearCacheNode(root)
            if (clearCacheNode != null) {
                val clickable = findClickableAncestor(clearCacheNode)
                if (clickable != null && clickable.isEnabled && clearCacheNode.isEnabled) {
                    val clicked = clickable.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                    if (clicked) {
                        CacheCleanCoordinator.markClearCacheClicked(this)
                        return
                    }
                } else {
                    CacheCleanCoordinator.markCurrentAppSkipped(this)
                    return
                }
            }

            // Step 1: On App Info screen, look for the Storage row across supported languages
            val now = System.currentTimeMillis()
            val canClickStorageAgain = !state.hasClickedStorageForCurrent ||
                (now - state.storageClickTimeMs > 1500L)

            if (canClickStorageAgain) {
                val storageRowNode = findStorageRowNode(root)
                if (storageRowNode != null) {
                    val clickable = findClickableAncestor(storageRowNode)
                    if (clickable != null && clickable.isEnabled) {
                        val clicked = clickable.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                        if (clicked) {
                            CacheCleanCoordinator.markStorageClicked()
                            return
                        }
                    }
                } else if (
                    state.scrollCountForCurrent < MAX_SCROLL_STEPS &&
                    now - state.lastScrollTimeMs >= SCROLL_COOLDOWN_MS
                ) {
                    // Scroll down in App Info across multiple steps for tall OEM screens (One UI, ColorOS, Pixel)
                    val scrollable = findScrollableNode(root)
                    if (scrollable != null) {
                        scrollable.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)
                        CacheCleanCoordinator.markScrolled()
                        return
                    }
                }
            }
        }
    }

    private fun collectCandidateRoots(): List<AccessibilityNodeInfo> {
        val list = mutableListOf<AccessibilityNodeInfo>()
        rootInActiveWindow?.let { list.add(it) }
        runCatching {
            windows?.forEach { window ->
                window.root?.let { root ->
                    if (list.none { it == root }) {
                        list.add(root)
                    }
                }
            }
        }
        return list
    }

    private fun collectWindowTexts(root: AccessibilityNodeInfo): List<String> {
        val texts = mutableListOf<String>()
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var visited = 0
        while (queue.isNotEmpty() && visited < 60) {
            val node = queue.removeFirst()
            visited++
            node.text?.toString()?.takeIf { it.isNotBlank() }?.let { texts.add(it) }
            node.contentDescription?.toString()?.takeIf { it.isNotBlank() }?.let { texts.add(it) }
            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { queue.add(it) }
            }
        }
        return texts
    }

    private fun findCacheConfirmButton(root: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        while (queue.isNotEmpty()) {
            val node = queue.removeFirst()
            val matches = AccessibilityNodeMatcher.isPositiveDialogConfirmButton(
                text = node.text?.toString(),
                contentDescription = node.contentDescription?.toString(),
                viewIdResourceName = node.viewIdResourceName,
            )
            if (matches && findClickableAncestor(node) != null) {
                return node
            }
            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { queue.add(it) }
            }
        }
        return null
    }

    private fun findClearCacheNode(root: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        while (queue.isNotEmpty()) {
            val node = queue.removeFirst()
            val matches = AccessibilityNodeMatcher.isClearCacheButton(
                text = node.text?.toString(),
                contentDescription = node.contentDescription?.toString(),
                viewIdResourceName = node.viewIdResourceName,
            )

            if (matches && findClickableAncestor(node) != null) {
                return node
            }

            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { queue.add(it) }
            }
        }
        return null
    }

    private fun findStorageRowNode(root: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        while (queue.isNotEmpty()) {
            val node = queue.removeFirst()
            val matches = AccessibilityNodeMatcher.isStorageRow(
                text = node.text?.toString(),
                contentDescription = node.contentDescription?.toString(),
            )

            if (matches && findClickableAncestor(node) != null) {
                return node
            }

            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { queue.add(it) }
            }
        }
        return null
    }

    private fun findScrollableNode(root: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        while (queue.isNotEmpty()) {
            val node = queue.removeFirst()
            if (node.isScrollable) return node
            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { queue.add(it) }
            }
        }
        return null
    }

    private fun findClickableAncestor(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        var current = node
        var depth = 0
        while (current != null && depth < 8) {
            if (current.isClickable && !current.isScrollable) return current
            current = current.parent
            depth++
        }
        return null
    }

    companion object {
        private const val POLL_INTERVAL_MS = 320L
        private const val MAX_SCROLL_STEPS = 4
        private const val SCROLL_COOLDOWN_MS = 450L
        private const val RECENTS_SETTLE_DELAY_MS = 550L
        private const val RECENTS_ACTION_COOLDOWN_MS = 650L
        private const val MAX_RECENTS_SCROLLS = 4
        private const val MAX_RECENTS_DISMISSALS = 24

        @Volatile
        private var instance: CacheCleanerAccessibilityService? = null

        fun isConnected(): Boolean = instance != null

        fun activeServiceOr(fallback: Context): Context = instance ?: fallback

        fun triggerPollIfRunning() {
            instance?.schedulePoll()
        }

        fun requestOpenRecents() {
            val svc = instance ?: return
            svc.pollHandler.post {
                svc.openRecentsAndPoll()
            }
        }
    }
}
