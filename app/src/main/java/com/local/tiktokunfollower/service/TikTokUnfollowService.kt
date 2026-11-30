package com.local.tiktokunfollower.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.graphics.Rect
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Toast
import com.local.tiktokunfollower.data.AppPreferences
import com.local.tiktokunfollower.state.AutomationStatus
import com.local.tiktokunfollower.state.UnfollowState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.random.Random

class TikTokUnfollowService : AccessibilityService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var automationJob: Job? = null

    private lateinit var overlay: FloatingControlOverlay
    private lateinit var notificationHelper: AutomationNotificationHelper

    override fun onServiceConnected() {
        super.onServiceConnected()
        UnfollowState.loadFromPreferences(AppPreferences(applicationContext))
        overlay = FloatingControlOverlay(
            context = this,
            onTogglePause = { UnfollowState.togglePause() },
            onStop = { UnfollowState.stopSession("Stopped from floating control.") }
        )
        notificationHelper = AutomationNotificationHelper(applicationContext)
        Log.d(TAG, "Accessibility service connected")

        serviceScope.launch {
            var lastStatus = AutomationStatus.IDLE
            combine(
                UnfollowState.status,
                UnfollowState.unfollowedCount,
                UnfollowState.maxLimit,
                UnfollowState.floatingControlEnabled
            ) { status, count, limit, floatingEnabled ->
                UiSyncState(status, count, limit, floatingEnabled)
            }.collect { state ->
                val transitioningFromIdle =
                    lastStatus == AutomationStatus.IDLE && state.status == AutomationStatus.RUNNING
                lastStatus = state.status

                when (state.status) {
                    AutomationStatus.IDLE -> {
                        stopAutomationLoop()
                        overlay.hide()
                        notificationHelper.dismiss()
                    }
                    AutomationStatus.RUNNING, AutomationStatus.PAUSED -> {
                        if (transitioningFromIdle) {
                            UnfollowState.sessionProcessedRows.clear()
                        }
                        if (state.floatingEnabled) {
                            overlay.show(state.status, state.count, state.limit)
                        } else {
                            overlay.hide()
                        }
                        notificationHelper.showOrUpdate(state.status, state.count, state.limit)
                        ensureSingleLoopRunning()
                    }
                }
            }
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (UnfollowState.status.value == AutomationStatus.IDLE) return
        val pkg = event?.packageName?.toString() ?: return
        if (pkg in TIKTOK_PACKAGES) {
            ensureSingleLoopRunning()
        }
    }

    override fun onInterrupt() {
        Log.w(TAG, "Accessibility service interrupted")
        stopAutomationLoop()
        if (::overlay.isInitialized) overlay.hide()
        if (::notificationHelper.isInitialized) notificationHelper.dismiss()
    }

    override fun onDestroy() {
        Log.d(TAG, "Accessibility service destroyed")
        if (::overlay.isInitialized) overlay.hide()
        if (::notificationHelper.isInitialized) notificationHelper.dismiss()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun ensureSingleLoopRunning() {
        if (automationJob?.isActive == true) return
        Log.d(TAG, "Starting single-instance automation loop")
        automationJob = serviceScope.launch {
            var previousScreenHash: Int? = null
            var identicalScrollCount = 0

            try {
                delay(INITIAL_LOOP_START_DELAY_MS)
                while (isActive && UnfollowState.status.value != AutomationStatus.IDLE) {
                    if (UnfollowState.status.value == AutomationStatus.PAUSED) {
                        delay(350L)
                        continue
                    }

                    if (UnfollowState.unfollowedCount.value >= UnfollowState.maxLimit.value) {
                        autoStop("Reached max limit (${UnfollowState.maxLimit.value}).")
                        break
                    }

                    val root = findTikTokRootWindow()
                    if (root == null) {
                        UnfollowState.updateStatus("Waiting for TikTok Following list...")
                        delay(1000L)
                        continue
                    }

                    val screenTexts = collectAllTexts(root)
                    val rateLimitMatch = UnfollowState.findRateLimitKeyword(screenTexts)
                    if (rateLimitMatch != null) {
                        Log.w(TAG, "Rate-limit warning detected: '$rateLimitMatch'")
                        autoStop("Stopped: TikTok rate-limit warning detected ($rateLimitMatch).")
                        break
                    }

                    // Process at most ONE fresh target per scan cycle to avoid stale node clicks.
                    val target = findNextValidTarget(root)
                    if (target != null) {
                        identicalScrollCount = 0
                        previousScreenHash = null

                        val refreshed = target.buttonNode.refresh()
                        val stillValid = refreshed && UnfollowState.isUnfollowButtonLabel(
                            target.buttonNode.text?.toString(),
                            target.buttonNode.contentDescription?.toString()
                        )
                        if (!stillValid) {
                            Log.w(TAG, "Skipped target: label changed after refresh()")
                            delay(250L)
                            continue
                        }

                        if (clickNodeOrParent(target.buttonNode, MAX_CLICK_PARENT_DEPTH)) {
                            if (target.fingerprint.isNotEmpty()) {
                                UnfollowState.sessionProcessedRows.add(target.fingerprint)
                            }
                            handlePrivateAccountDialog()

                            val count = UnfollowState.incrementUnfollowed()
                            val limit = UnfollowState.maxLimit.value
                            UnfollowState.updateStatus("Unfollowed $count / $limit")
                            Log.d(TAG, "Unfollowed account ($count / $limit)")

                            if (count >= limit) {
                                autoStop("Completed: Unfollowed $count accounts.")
                                break
                            }

                            val delayMs = randomDelayMs()
                            Log.d(TAG, "Waiting ${delayMs}ms before next scan")
                            delayWithPauseCheck(delayMs)
                        } else {
                            Log.w(TAG, "Could not click target node or its parents")
                            delay(300L)
                        }
                        continue
                    }

                    val currentHash = screenTexts.joinToString("|").hashCode()
                    if (previousScreenHash != null && currentHash == previousScreenHash) {
                        identicalScrollCount++
                        Log.d(TAG, "Screen unchanged after scroll ($identicalScrollCount/$MAX_IDENTICAL_SCROLLS)")
                        if (identicalScrollCount >= MAX_IDENTICAL_SCROLLS) {
                            autoStop("Stopped: Reached bottom of Following list.")
                            break
                        }
                    } else {
                        identicalScrollCount = 0
                    }
                    previousScreenHash = currentHash

                    UnfollowState.updateStatus("Scrolling Following list...")
                    val swiped = performSafeLeftSwipeUp()
                    Log.d(TAG, "Left-side swipe gesture completed=$swiped")
                    delayWithPauseCheck(Random.nextLong(700L, 1101L))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Unexpected error in automation loop", e)
                autoStop("Stopped due to error: ${e.message ?: "unknown"}")
            }
        }
    }

    private suspend fun delayWithPauseCheck(totalMs: Long) {
        var remaining = totalMs
        while (remaining > 0 && UnfollowState.status.value == AutomationStatus.RUNNING) {
            val step = remaining.coerceAtMost(250L)
            delay(step)
            remaining -= step
        }
    }

    private fun stopAutomationLoop() {
        automationJob?.cancel()
        automationJob = null
    }

    private fun autoStop(reason: String) {
        Log.i(TAG, "Auto-stop: $reason")
        UnfollowState.stopSession(reason)
        Toast.makeText(applicationContext, reason, Toast.LENGTH_LONG).show()
    }

    private fun findTikTokRootWindow(): AccessibilityNodeInfo? {
        for (window in windows) {
            val root = window.root ?: continue
            if (root.packageName?.toString() in TIKTOK_PACKAGES) {
                return root
            }
        }
        val activeRoot = rootInActiveWindow ?: return null
        return if (activeRoot.packageName?.toString() in TIKTOK_PACKAGES) activeRoot else null
    }

    private fun findNextValidTarget(root: AccessibilityNodeInfo): TargetCandidate? {
        val screenHeight = resources.displayMetrics.heightPixels
        val safeTop = (screenHeight * SAFE_ZONE_TOP_RATIO).toInt()
        val safeBottom = (screenHeight * SAFE_ZONE_BOTTOM_RATIO).toInt()
        val whitelist = UnfollowState.whitelist.value
        val rect = Rect()
        var found: TargetCandidate? = null

        traverseNodes(root) { node ->
            if (found != null) return@traverseNodes
            if (node.isSelected || !node.isVisibleToUser) return@traverseNodes

            val text = node.text?.toString()
            val desc = node.contentDescription?.toString()
            if (!UnfollowState.isUnfollowButtonLabel(text, desc)) return@traverseNodes

            node.getBoundsInScreen(rect)
            if (rect.centerY() !in safeTop..safeBottom) return@traverseNodes

            val rowContainer = findSingleRowContainer(node, screenHeight)
            val rowTexts = if (rowContainer != null) collectAllTexts(rowContainer) else emptyList()
            val fingerprint = UnfollowState.buildRowFingerprint(rowTexts)

            if (fingerprint.isNotEmpty() && fingerprint in UnfollowState.sessionProcessedRows) {
                Log.d(TAG, "Skipping already-processed row: $fingerprint")
                return@traverseNodes
            }
            if (UnfollowState.isRowWhitelisted(rowTexts, whitelist)) {
                Log.d(TAG, "Skipping whitelisted row: $fingerprint")
                if (fingerprint.isNotEmpty()) UnfollowState.sessionProcessedRows.add(fingerprint)
                return@traverseNodes
            }

            found = TargetCandidate(node, fingerprint)
        }
        return found
    }

    private fun findSingleRowContainer(
        buttonNode: AccessibilityNodeInfo,
        screenHeight: Int
    ): AccessibilityNodeInfo? {
        val maxRowHeight = (screenHeight * MAX_SINGLE_ROW_HEIGHT_RATIO).toInt()
        val bounds = Rect()
        var bestRow: AccessibilityNodeInfo? = null
        var current = buttonNode.parent
        while (current != null) {
            val className = current.className?.toString().orEmpty()
            val isListContainer = current.isScrollable ||
                className.contains("RecyclerView", ignoreCase = true) ||
                className.contains("ListView", ignoreCase = true)
            if (isListContainer) break

            current.getBoundsInScreen(bounds)
            if (bounds.height() >= maxRowHeight) break

            bestRow = current
            current = current.parent
        }
        return bestRow ?: buttonNode.parent
    }

    private fun clickNodeOrParent(node: AccessibilityNodeInfo, maxDepth: Int): Boolean {
        var current: AccessibilityNodeInfo? = node
        var depth = 0
        while (current != null && depth <= maxDepth) {
            if (current.isClickable && current.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                Log.d(TAG, "Clicked node at parent depth=$depth")
                return true
            }
            current = current.parent
            depth++
        }
        return false
    }

    private suspend fun handlePrivateAccountDialog() {
        delay(CONFIRM_DIALOG_CHECK_DELAY_MS)
        val dialogRoot = findTikTokRootWindow() ?: return
        var confirmNode: AccessibilityNodeInfo? = null
        traverseNodes(dialogRoot) { node ->
            if (confirmNode != null) return@traverseNodes
            val label = node.text?.toString() ?: node.contentDescription?.toString()
            if (UnfollowState.isConfirmationButtonLabel(label) && node.isVisibleToUser) {
                confirmNode = node
            }
        }
        confirmNode?.let { node ->
            val clicked = clickNodeOrParent(node, MAX_CLICK_PARENT_DEPTH)
            Log.d(TAG, "Private account confirmation dialog handled=$clicked")
        }
    }

    private suspend fun performSafeLeftSwipeUp(): Boolean {
        val metrics = resources.displayMetrics
        val width = metrics.widthPixels.toFloat()
        val height = metrics.heightPixels.toFloat()

        // Swipe on the left column (18%..32% width) over avatars/usernames, away from right-side buttons.
        val startX = width * Random.nextFloat(0.18f, 0.32f)
        val endX = (startX + Random.nextFloat(-20f, 20f)).coerceIn(width * 0.10f, width * 0.40f)
        val startY = height * Random.nextFloat(0.68f, 0.72f)
        val endY = height * Random.nextFloat(0.26f, 0.30f)
        val durationMs = Random.nextLong(280L, 421L)

        val path = Path().apply {
            moveTo(startX, startY)
            lineTo(endX, endY)
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, durationMs)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()

        return suspendCancellableCoroutine { cont ->
            val dispatched = dispatchGesture(
                gesture,
                object : GestureResultCallback() {
                    override fun onCompleted(gestureDescription: GestureDescription?) {
                        if (cont.isActive) cont.resume(true)
                    }

                    override fun onCancelled(gestureDescription: GestureDescription?) {
                        if (cont.isActive) cont.resume(false)
                    }
                },
                null
            )
            if (!dispatched && cont.isActive) {
                cont.resume(false)
            }
        }
    }

    private fun randomDelayMs(): Long {
        val minMs = (UnfollowState.minDelaySeconds.value * 1000f).toLong()
        val maxMs = (UnfollowState.maxDelaySeconds.value * 1000f).toLong().coerceAtLeast(minMs + 1L)
        return Random.nextLong(minMs, maxMs + 1L)
    }

    private fun collectAllTexts(root: AccessibilityNodeInfo): List<String> {
        val texts = mutableListOf<String>()
        traverseNodes(root) { node ->
            node.text?.toString()?.takeIf { it.isNotBlank() }?.let(texts::add)
            node.contentDescription?.toString()?.takeIf { it.isNotBlank() }?.let(texts::add)
        }
        return texts
    }

    private fun traverseNodes(
        node: AccessibilityNodeInfo?,
        visitor: (AccessibilityNodeInfo) -> Unit
    ) {
        if (node == null) return
        visitor(node)
        for (i in 0 until node.childCount) {
            traverseNodes(node.getChild(i), visitor)
        }
    }

    private fun Random.nextFloat(from: Float, until: Float): Float =
        from + nextFloat() * (until - from)

    private data class TargetCandidate(
        val buttonNode: AccessibilityNodeInfo,
        val fingerprint: String
    )

    private data class UiSyncState(
        val status: AutomationStatus,
        val count: Int,
        val limit: Int,
        val floatingEnabled: Boolean
    )

    companion object {
        private const val TAG = "TikTokUnfollow"
        private val TIKTOK_PACKAGES = setOf(
            "com.zhiliaoapp.musically",
            "com.ss.android.ugc.trill"
        )
        private const val SAFE_ZONE_TOP_RATIO = 0.22f
        private const val SAFE_ZONE_BOTTOM_RATIO = 0.92f
        private const val MAX_SINGLE_ROW_HEIGHT_RATIO = 0.22f
        private const val MAX_CLICK_PARENT_DEPTH = 4
        private const val INITIAL_LOOP_START_DELAY_MS = 700L
        private const val CONFIRM_DIALOG_CHECK_DELAY_MS = 350L
        private const val MAX_IDENTICAL_SCROLLS = 2
    }
}
