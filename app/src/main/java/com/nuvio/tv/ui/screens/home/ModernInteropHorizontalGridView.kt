package com.nuvio.tv.ui.screens.home

import android.content.Context
import android.graphics.Rect
import android.os.SystemClock
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.view.animation.LinearInterpolator
import androidx.leanback.widget.HorizontalGridView
import androidx.leanback.widget.OnChildViewHolderSelectedListener
import androidx.recyclerview.widget.RecyclerView
import com.nuvio.tv.core.image.HomePosterScroll
import com.nuvio.tv.ui.leanback.core.HorizontalHoldGlideController
import com.nuvio.tv.ui.leanback.core.HorizontalHoldGlideMath
import com.nuvio.tv.ui.leanback.core.LeanbackCardExpandSpec
import com.nuvio.tv.ui.leanback.core.LeanbackCollapseTransitionHelper

internal const val MAX_HORIZONTAL_LOOKAHEAD = 2
private const val HORIZONTAL_REPEAT_INTERVAL_MS = 115L
private const val HORIZONTAL_HOLD_SCROLL_DURATION_MS = 140
private const val ACTIVE_HORIZONTAL_MOVE_WINDOW_MS = 260L
private val HORIZONTAL_HOLD_LINEAR_INTERPOLATOR = LinearInterpolator()

internal fun computeNextHorizontalTargetPosition(
    anchorPos: Int,
    pendingTargetPos: Int,
    step: Int,
    totalCount: Int,
    isScrolling: Boolean,
    maxLookahead: Int = MAX_HORIZONTAL_LOOKAHEAD
): Int {
    if (totalCount <= 0) return 0
    val lastIdx = totalCount - 1
    val safeAnchor = anchorPos.coerceIn(0, lastIdx)
    val basePos = if (pendingTargetPos != RecyclerView.NO_POSITION) {
        pendingTargetPos.coerceIn(0, lastIdx)
    } else {
        safeAnchor
    }
    val rawTarget = (basePos + step).coerceIn(0, lastIdx)
    if (!isScrolling || maxLookahead <= 0) return rawTarget
    return if (step > 0) {
        val maxAllowed = (safeAnchor + maxLookahead).coerceAtMost(lastIdx)
        rawTarget.coerceAtMost(maxAllowed)
    } else {
        val minAllowed = (safeAnchor - maxLookahead).coerceAtLeast(0)
        rawTarget.coerceAtLeast(minAllowed)
    }
}

/**
 * Specialized [HorizontalGridView] for Modern Home rows with anchored floating focus ring,
 * 60fps vertical glide handoff, RTL directional awareness, and root-view focus isolation.
 */
class ModernInteropHorizontalGridView(context: Context) : HorizontalGridView(context) {
    var onNavigateDown: (() -> Boolean)? = null
    var onNavigateUp: (() -> Boolean)? = null
    var onNavigateBack: (() -> Boolean)? = null
    var onNavigateLeftOnFirstItem: (() -> Boolean)? = null
    var onVerticalHoldScroll: ((Int) -> Boolean)? = null
    var onVerticalHoldRelease: (() -> Unit)? = null
    var isVerticalGlideActive: (() -> Boolean)? = null
    var onHorizontalInterrupt: (() -> Unit)? = null
    var onHorizontalHoldChanged: ((Boolean) -> Unit)? = null
    var onBackdropInteraction: (() -> Unit)? = null
    var animationsEnabled: Boolean = true

    private val expandBoundsTempRect = Rect()
    private val collapseTransitionHelper = LeanbackCollapseTransitionHelper(this)

    var floatingRingView: ModernRowFloatingFocusRingView? = null
    internal var configuredRowHeightPx: Int = Int.MIN_VALUE
    internal var configuredSpacingPx: Int = Int.MIN_VALUE
    internal var configuredStartPaddingPx: Int = Int.MIN_VALUE
    internal var configuredVerticalPaddingPx: Int = Int.MIN_VALUE
    internal var configuredAnimationsEnabled: Boolean? = null
    internal var configuredBackdropExpandEnabled: Boolean? = null

    private var hadRowFocus: Boolean = false
    private var consumedBackKeyDown: Boolean = false

    private val isOverlayRingActive: Boolean
        get() = isVerticalGlideActive?.invoke() == true

    private val globalFocusListener = ViewTreeObserver.OnGlobalFocusChangeListener { _, newFocus ->
        if (isOverlayRingActive) {
            if (floatingRingView?.visibility == VISIBLE) {
                floatingRingView?.hideRing(true)
            }
            hadRowFocus = hasFocus()
            return@OnGlobalFocusChangeListener
        }
        val currentlyHasFocus = hasFocus()
        if (!hadRowFocus && !currentlyHasFocus) {
            return@OnGlobalFocusChangeListener
        }
        val hasRowFocus = (currentlyHasFocus || (newFocus != null && isDescendant(newFocus))) && mayTakeFocus()
        hadRowFocus = hasRowFocus
        if (!hasRowFocus) {
            if (isParkingFocusForGlide || (isReturningToFirstActive() && mayTakeFocus())) {
                return@OnGlobalFocusChangeListener
            }
            val wasHolding = isHoldingHorizontalKey || horizontalGlideController.isGliding
            abortHorizontalHoldGlide(restoreDescendantFocus = mayTakeFocus())
            isHoldingHorizontalKey = false
            isHoldingVerticalKey = false
            pendingTargetPosition = RecyclerView.NO_POSITION
            cancelDeferredSmoothSelection()
            clearActiveHorizontalMove()
            if (wasHolding) {
                rowAdapter?.flushPendingFocusedItem()
            }
            floatingRingView?.hideRing(false)
        } else if (horizontalGlideController.isGliding) {
            // Focus is intentionally parked on this grid during continuous VSync glide while
            // the anchored floating ring stays steady over the leading keyline.
            return@OnGlobalFocusChangeListener
        } else {
            val focusedChild = newFocus ?: findFocus()
            if (focusedChild != null && isDescendant(focusedChild)) {
                val holder = findContainingViewHolder(focusedChild) as? LeanbackCardViewHolder
                if (holder != null) {
                    if (floatingRingView?.currentTargetView !== holder.cardContainer) {
                        holder.updateFocusVisual(true)
                        floatingRingView?.moveToTarget(
                            target = holder.cardContainer,
                            dominantColor = holder.currentDominantColor,
                            animated = false,
                            keepColorIfVisible = isHoldingHorizontalKey,
                            isExpandedCard = holder.isBackdropExpanded,
                            explicitCardWidthPx = holder.currentEffectiveCardWidthPx(),
                            explicitCardHeightPx = holder.currentEffectiveCardHeightPx(),
                            useLivePosition = rowAdapter?.hasAnimatingWidthCard == true
                        )
                    }
                } else {
                    ensureChildFocusAndRing(animated = false)
                }
            } else if (currentlyHasFocus) {
                ensureChildFocusAndRing(animated = false)
            }
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        hadRowFocus = hasFocus()
        viewTreeObserver.addOnGlobalFocusChangeListener(globalFocusListener)
    }

    private var lastReportedHorizontalHold: Boolean = false

    private fun notifyHorizontalHoldChanged(holding: Boolean) {
        if (lastReportedHorizontalHold != holding) {
            lastReportedHorizontalHold = holding
            onHorizontalHoldChanged?.invoke(holding)
        }
    }

    private fun syncHorizontalScrollSignal(scrolling: Boolean) {
        if (scrolling) {
            HomePosterScroll.reportHorizontalScrolling(this)
            rowAdapter?.imageViewport?.let { vp ->
                vp.horizontalScrolling = true
                vp.lastFocusMoveAtMs = SystemClock.uptimeMillis()
            }
        } else {
            HomePosterScroll.reportHorizontalStopped(this)
            rowAdapter?.imageViewport?.horizontalScrolling = HomePosterScroll.scrolling
        }
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        horizontalGlideController.stop()
        restoreScrollEnabledSilently()
        deferredLayoutDuringGlide = false
        notifyHorizontalHoldChanged(false)
        cancelDeferredSmoothSelection()
        syncHorizontalScrollSignal(false)
        collapseTransitionHelper.cancel(resetTranslations = true)
        hadRowFocus = false
        isHoldingHorizontalKey = false
        isHoldingVerticalKey = false
        viewTreeObserver.removeOnGlobalFocusChangeListener(globalFocusListener)
        floatingRingView?.hideRing(true)
    }

    private var clearFocusDepth: Int = 0

    override fun clearFocus() {
        clearFocusDepth++
        try {
            super.clearFocus()
            if (!hasFocus()) {
                floatingRingView?.hideRing(true)
            }
        } finally {
            clearFocusDepth--
        }
    }

    private var pendingIncomingFocus: Boolean = false

    var canTakeFocus: (() -> Boolean)? = null

    private var isNavigatingToSidebar: Boolean = false
    @Volatile
    var isDetaching: Boolean = false

    fun prepareForIncomingFocus() {
        isDetaching = false
        isNavigatingToSidebar = false
        pendingIncomingFocus = true
        descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
    }

    fun mayTakeFocus(): Boolean = !isDetaching && (pendingIncomingFocus || canTakeFocus?.invoke() != false)

    val hasPendingHorizontalNavigation: Boolean
        get() = isHoldingHorizontalKey ||
            isHorizontalGliding ||
            pendingTargetPosition != RecyclerView.NO_POSITION ||
            scrollState != RecyclerView.SCROLL_STATE_IDLE

    val isCollapseTransitionActive: Boolean
        get() = collapseTransitionHelper.isActive

    val isSubmittingItems: Boolean
        get() = rowAdapter?.isSubmittingItems == true

    override fun clearChildFocus(child: View?) {
        val deliberateRowChange = isDetaching || isNavigatingToSidebar || canTakeFocus?.invoke() == false
        if ((isParkingFocusForGlide || horizontalGlideController.isGliding) &&
            isAttachedToWindow &&
            !deliberateRowChange
        ) {
            if (!isFocused) {
                descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
                isFocusable = true
                isFocusableInTouchMode = true
                super.requestFocus()
            }
            return
        }
        val shouldProtectFocus = isAttachedToWindow &&
            !deliberateRowChange &&
            (hasPendingHorizontalNavigation || isSubmittingItems)

        if (shouldProtectFocus) {
            val targetPos = if (pendingTargetPosition != RecyclerView.NO_POSITION) {
                pendingTargetPosition
            } else {
                selectedPosition.coerceAtLeast(0)
            }
            val targetVh = findViewHolderForAdapterPosition(targetPos)
            if (targetVh != null && targetVh.itemView !== child) {
                targetVh.itemView.requestFocus()
                return
            }
            if (!hasFocus() || findFocus() === child) {
                isFocusable = true
                isFocusableInTouchMode = true
                super.requestFocus()
            }
            return
        }
        super.clearChildFocus(child)
    }

    var isHoldingHorizontalKey: Boolean = false
        private set
    private var isHoldingVerticalKey: Boolean = false
    private var isParkingFocusForGlide: Boolean = false
    private var isHorizontalGliding: Boolean = false
    private var isSyncingGlideFocusPosition: Boolean = false
    private var deferredLayoutDuringGlide: Boolean = false

    private var arrivalAt0Time = 0L
    private var arrivedAt0FromEnd = false
    private var hasReleasedKeyAfterArrivingAt0 = true
    private var lastHorizontalRepeatDispatchMs = 0L
    private var lastVerticalRepeatDispatchMs = 0L
    private var pendingTargetPosition = RecyclerView.NO_POSITION
    internal fun activePendingTargetPosition(): Int = pendingTargetPosition
    private var isDispatchingHorizontalMove = false
    private var deferredSmoothTarget = RecyclerView.NO_POSITION
    private var deferredSmoothToken = 0
    private var activeHorizontalMoveTarget = RecyclerView.NO_POSITION
    private var activeHorizontalMoveDirection = 0
    private var activeHorizontalMoveDeadlineMs = 0L
    private var returningToFirstDeadlineMs = 0L
    private var returningToFirstToken = 0
    var restoredPosition: Int = 0

    private val horizontalGlideController = HorizontalHoldGlideController(
        recyclerView = this,
        itemCountProvider = { rowAdapter?.itemCount ?: 0 },
        cardStepPxProvider = {
            val cardW = rowAdapter?.cardWidthPx?.takeIf { it > 0 } ?: 180
            val spacing = configuredSpacingPx.takeIf { it >= 0 } ?: 0
            cardW + spacing
        },
        onGlideFrame = { indexDir, edgeReached ->
            handleHorizontalGlideFrame(indexDir, edgeReached)
        },
        onHeartbeatTimeout = { lastDir ->
            finishHorizontalHoldGlide(fromEdge = false, edgeDirection = lastDir)
        },
        onGlidingChanged = { gliding ->
            isHorizontalGliding = gliding
        }
    )

    private fun restoreScrollEnabledSilently() {
        if (!isScrollEnabled) {
            val prevStrategy = focusScrollStrategy
            focusScrollStrategy = FOCUS_SCROLL_ITEM
            setScrollEnabled(true)
            focusScrollStrategy = prevStrategy
        }
    }

    private fun flushDeferredLayoutAfterGlide() {
        if (deferredLayoutDuringGlide && !horizontalGlideController.isGliding) {
            deferredLayoutDuringGlide = false
            if (isAttachedToWindow && !isInLayout) {
                super.requestLayout()
            }
        }
    }

    /**
     * Keeps Leanback's internal `GridLayoutManager.mFocusPosition` advancing with the card
     * currently passing the leading keyline while `isScrollEnabled == false`.
     *
     * Because Leanback's `removeInvisibleViewsAtFront(mFocusPosition)` and
     * `removeInvisibleViewsAtEnd(mFocusPosition)` refuse to prune/recycle items past
     * `mFocusPosition`, and `onLayoutChildren()` re-anchors to `mFocusPosition`, keeping it
     * synced both enables continuous `sharedCardPool` recycling in both directions and prevents
     * any layout pass from ever snapping the row backward to the starting card.
     */
    private fun syncLeanbackFocusPositionDuringGlide() {
        if (!horizontalGlideController.isGliding || isScrollEnabled || isLayoutRequested) return
        val keylinePos = horizontalGlideController.resolveCurrentKeylineIndex(selectedPosition.coerceAtLeast(0))
        if (keylinePos == selectedPosition) return
        val keylineView = findViewHolderForAdapterPosition(keylinePos)?.itemView ?: return
        if (!keylineView.isAttachedToWindow) return
        isSyncingGlideFocusPosition = true
        try {
            setSelectedPositionSmooth(keylinePos)
        } finally {
            isSyncingGlideFocusPosition = false
        }
    }

    private fun startOrRefreshHorizontalHoldGlide(
        indexDirection: Int,
        nowUptimeMs: Long,
        hasExpandedOrAnimating: Boolean,
        adapterRef: LeanbackRowAdapter?
    ) {
        clearReturningToFirst()
        if (hasExpandedOrAnimating) {
            collapseTransitionHelper.cancel(resetTranslations = true)
            adapterRef?.collapseExpandedCardImmediate()
            onBackdropInteraction?.invoke()
        }
        val started = horizontalGlideController.startOrRefresh(indexDirection, nowUptimeMs)
        isHoldingHorizontalKey = true
        notifyHorizontalHoldChanged(true)
        floatingRingView?.setPrismHoldOrbit(true)
        syncHorizontalScrollSignal(true)
        if (!started) return

        collapseTransitionHelper.cancel(resetTranslations = true)
        cancelDeferredSmoothSelection()
        clearActiveHorizontalMove()
        pendingTargetPosition = RecyclerView.NO_POSITION
        stopScroll()
        // Disable Leanback's automatic selection-snap scrolling during VSync pixel glide so we
        // can advance GridLayoutManager.mFocusPosition silently per passing card without triggering
        // smooth-scroll fights, while keeping scrollBy(stepPx, 0) running at full 60fps.
        setScrollEnabled(false)
        // Park Android View focus on the grid itself during continuous VSync glide so passing
        // cards never fire requestFocus()/OnGlobalFocusChangeListener/shadow elevation churn.
        isParkingFocusForGlide = true
        try {
            descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
            isFocusable = true
            isFocusableInTouchMode = true
            if (!isFocused) {
                super.requestFocus()
            }
        } finally {
            isParkingFocusForGlide = false
        }
    }

    private fun handleHorizontalGlideFrame(indexDir: Int, edgeReached: Boolean) {
        if (edgeReached) {
            finishHorizontalHoldGlide(fromEdge = true, edgeDirection = indexDir)
        } else {
            syncLeanbackFocusPositionDuringGlide()
        }
    }

    private fun finishHorizontalHoldGlide(fromEdge: Boolean, edgeDirection: Int): Int {
        val stoppedDir = horizontalGlideController.stop()
        restoreScrollEnabledSilently()
        val glideDir = if (stoppedDir != 0) stoppedDir else edgeDirection
        val total = rowAdapter?.itemCount ?: 0
        if (mayTakeFocus()) {
            descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
        }
        val landingPos = when {
            total <= 0 -> 0
            fromEdge -> if (glideDir < 0) 0 else total - 1
            else -> horizontalGlideController.resolveLandingIndex(
                direction = glideDir,
                fallbackIndex = selectedPosition.coerceAtLeast(0)
            )
        }
        if (landingPos == 0) {
            arrivalAt0Time = SystemClock.uptimeMillis()
            if (glideDir < 0) {
                arrivedAt0FromEnd = true
                hasReleasedKeyAfterArrivingAt0 = !fromEdge
            }
        } else {
            arrivedAt0FromEnd = true
            hasReleasedKeyAfterArrivingAt0 = false
        }

        restoredPosition = landingPos
        pendingTargetPosition = landingPos
        clearActiveHorizontalMove()
        rowAdapter?.recordPendingFocusedPosition(landingPos)
        isHoldingHorizontalKey = false
        floatingRingView?.setPrismHoldOrbit(false)

        var launchedSnapScroll = false
        if (total > 0 && isAttachedToWindow && !isDetaching) {
            if (selectedPosition != landingPos) {
                dispatchSelectedPosition(landingPos, smooth = animationsEnabled)
                launchedSnapScroll = animationsEnabled && scrollState != RecyclerView.SCROLL_STATE_IDLE
            } else {
                val landingView = findViewHolderForAdapterPosition(landingPos)?.itemView
                if (landingView != null) {
                    val remainingDx = HorizontalHoldGlideMath.computeRemainingKeylineScrollDx(
                        childLeft = landingView.left,
                        childRight = landingView.right,
                        parentWidth = width,
                        paddingLeft = paddingLeft,
                        paddingRight = paddingRight,
                        isRtl = layoutDirection == LAYOUT_DIRECTION_RTL
                    )
                    if (remainingDx != 0) {
                        if (animationsEnabled) {
                            super.smoothScrollBy(remainingDx, 0, null, 140)
                            launchedSnapScroll = true
                        } else {
                            scrollBy(remainingDx, 0)
                        }
                    }
                }
            }
            if (landingPos >= (total - 12).coerceAtLeast(0)) {
                post {
                    if (isAttachedToWindow && !horizontalGlideController.isGliding) {
                        rowAdapter?.onLoadMore?.invoke()
                    }
                }
            }
        }

        if (!launchedSnapScroll && scrollState == RecyclerView.SCROLL_STATE_IDLE) {
            pendingTargetPosition = RecyclerView.NO_POSITION
            syncHorizontalScrollSignal(false)
            notifyHorizontalHoldChanged(false)
            flushDeferredLayoutAfterGlide()
            ensureChildFocusAndRing(targetPos = landingPos, animated = false)
            rowAdapter?.flushPendingFocusedItem()
            rowAdapter?.onScrollSettled()
            floatingRingView?.onScrollSettled()
        }
        return landingPos
    }

    private fun abortHorizontalHoldGlide(restoreDescendantFocus: Boolean) {
        val wasGliding = horizontalGlideController.isGliding
        if (wasGliding) {
            horizontalGlideController.stop()
            restoreScrollEnabledSilently()
            val keylinePos = horizontalGlideController.resolveCurrentKeylineIndex(selectedPosition.coerceAtLeast(0))
            restoredPosition = keylinePos
            rowAdapter?.recordPendingFocusedPosition(keylinePos)
        } else {
            restoreScrollEnabledSilently()
        }
        flushDeferredLayoutAfterGlide()
        if (restoreDescendantFocus && mayTakeFocus()) {
            descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
        }
        if (wasGliding || lastReportedHorizontalHold) {
            floatingRingView?.setPrismHoldOrbit(false)
            notifyHorizontalHoldChanged(false)
        }
    }

    private fun cancelDeferredSmoothSelection() {
        deferredSmoothTarget = RecyclerView.NO_POSITION
        deferredSmoothToken++
    }

    private fun clearActiveHorizontalMove() {
        activeHorizontalMoveTarget = RecyclerView.NO_POSITION
        activeHorizontalMoveDirection = 0
        activeHorizontalMoveDeadlineMs = 0L
    }

    private fun isBackwardGlitchSelection(position: Int): Boolean {
        if (activeHorizontalMoveTarget == RecyclerView.NO_POSITION || activeHorizontalMoveDirection == 0) {
            return false
        }
        if (SystemClock.uptimeMillis() > activeHorizontalMoveDeadlineMs) {
            clearActiveHorizontalMove()
            return false
        }
        return if (activeHorizontalMoveDirection > 0) {
            position < activeHorizontalMoveTarget
        } else {
            position > activeHorizontalMoveTarget
        }
    }

    private fun ensureAncestorLayoutPropagation() {
        var p = parent
        while (p != null) {
            if (!p.isLayoutRequested) {
                p.requestLayout()
                return
            }
            p = p.parent
        }
    }

    private fun executeSelectedPositionNow(target: Int, smooth: Boolean) {
        isDispatchingHorizontalMove = true
        try {
            if (smooth) {
                setSelectedPositionSmooth(target)
            } else {
                setSelectedPosition(target)
            }
        } finally {
            isDispatchingHorizontalMove = false
        }
    }

    private fun flushDeferredSmoothSelection(token: Int, fallbackTarget: Int) {
        if (token != deferredSmoothToken || !isAttachedToWindow || isDetaching) return
        cancelDeferredSmoothSelection()
        val total = rowAdapter?.itemCount ?: 0
        if (total <= 0) return
        val liveTarget = pendingTargetPosition
            .takeIf { it in 0 until total }
            ?: fallbackTarget.coerceIn(0, total - 1)
        executeSelectedPositionNow(liveTarget, smooth = true)
    }

    private fun scheduleDeferredSmoothFlush(token: Int, attempt: Int = 0) {
        postOnAnimation {
            if (token != deferredSmoothToken || deferredSmoothTarget == RecyclerView.NO_POSITION || !isAttachedToWindow || isDetaching) {
                return@postOnAnimation
            }
            if (!isLayoutRequested || attempt >= 2) {
                if (isLayoutRequested) {
                    ensureAncestorLayoutPropagation()
                }
                flushDeferredSmoothSelection(token, deferredSmoothTarget)
            } else {
                scheduleDeferredSmoothFlush(token, attempt + 1)
            }
        }
    }

    private fun dispatchSelectedPosition(target: Int, smooth: Boolean) {
        if (smooth && isLayoutRequested && isAttachedToWindow && !isDetaching) {
            val hadPendingFlush = deferredSmoothTarget != RecyclerView.NO_POSITION
            deferredSmoothTarget = target
            if (!hadPendingFlush) {
                val token = ++deferredSmoothToken
                scheduleDeferredSmoothFlush(token)
            }
            return
        }
        cancelDeferredSmoothSelection()
        executeSelectedPositionNow(target, smooth)
    }

    private fun isReturningToFirstActive(): Boolean =
        returningToFirstDeadlineMs > 0L && SystemClock.uptimeMillis() <= returningToFirstDeadlineMs

    private fun clearReturningToFirst() {
        returningToFirstDeadlineMs = 0L
    }

    private val rowAdapter: LeanbackRowAdapter?
        get() = adapter as? LeanbackRowAdapter

    fun notifyCardFocused(
        cardContainer: View,
        dominantColor: Int,
        isExpandedCard: Boolean = false,
        explicitCardWidthPx: Int? = null,
        explicitCardHeightPx: Int? = null
    ) {
        if (isOverlayRingActive || !mayTakeFocus()) {
            floatingRingView?.hideRing(true)
            return
        }
        floatingRingView?.moveToTarget(
            target = cardContainer,
            dominantColor = dominantColor,
            animated = animationsEnabled,
            keepColorIfVisible = isHoldingHorizontalKey,
            isExpandedCard = isExpandedCard,
            explicitCardWidthPx = explicitCardWidthPx,
            explicitCardHeightPx = explicitCardHeightPx,
            useLivePosition = rowAdapter?.hasAnimatingWidthCard == true
        )
    }

    fun notifyFocusedCardBoundsChanged(
        cardContainer: View,
        isAnimatingWidth: Boolean,
        isExpandedCard: Boolean,
        dominantColor: Int,
        explicitCardWidthPx: Int? = null,
        explicitCardHeightPx: Int? = null,
        bufferCardWidthPx: Int? = null
    ) {
        if (isOverlayRingActive || !mayTakeFocus()) {
            floatingRingView?.hideRing(true)
            return
        }
        floatingRingView?.syncToTargetBounds(
            target = cardContainer,
            isAnimatingWidth = isAnimatingWidth,
            isExpandedCard = isExpandedCard,
            dominantColor = dominantColor,
            explicitCardWidthPx = explicitCardWidthPx,
            explicitCardHeightPx = explicitCardHeightPx,
            bufferCardWidthPx = bufferCardWidthPx
        )
        if (!isAnimatingWidth && isExpandedCard && isAttachedToWindow && cardContainer.isAttachedToWindow && width > 0) {
            val resolvedW = explicitCardWidthPx ?: cardContainer.width
            val resolvedH = explicitCardHeightPx ?: cardContainer.height
            expandBoundsTempRect.set(0, 0, resolvedW, resolvedH)
            val ok = try {
                offsetDescendantRectToMyCoords(cardContainer, expandBoundsTempRect)
                true
            } catch (_: Exception) {
                false
            }
            if (ok) {
                val isRtl = layoutDirection == LAYOUT_DIRECTION_RTL
                if (!isRtl) {
                    val maxRight = width - paddingRight
                    val overflow = expandBoundsTempRect.right - maxRight
                    if (overflow > 0) {
                        smoothScrollBy(overflow, 0)
                    }
                } else {
                    val minLeft = paddingLeft
                    val overflow = expandBoundsTempRect.left - minLeft
                    if (overflow < 0) {
                        smoothScrollBy(overflow, 0)
                    }
                }
            }
        }
    }

    fun onSiblingCardWidthAnimationFinished() {
        if (!isAttachedToWindow || isOverlayRingActive || !mayTakeFocus()) return
        if (scrollState == RecyclerView.SCROLL_STATE_IDLE) {
            post {
                if (isAttachedToWindow && !isOverlayRingActive && !isComputingLayout) {
                    floatingRingView?.onScrollSettled()
                }
            }
        }
    }

    /**
     * Returns the live focused/targeted item position in this row so Back accurately
     * recognizes index 0 even when Compose-side row maps lag behind during scrolling.
     */
    fun resolveCurrentFocusedPosition(): Int {
        if (horizontalGlideController.isGliding) {
            return horizontalGlideController.resolveCurrentKeylineIndex(selectedPosition.coerceAtLeast(0))
        }
        val focusedChild = findFocus()
        val holderPos = if (focusedChild != null && focusedChild !== this) {
            findContainingViewHolder(focusedChild)?.bindingAdapterPosition
                ?.takeIf { it != RecyclerView.NO_POSITION }
        } else {
            null
        }
        return when {
            pendingTargetPosition != RecyclerView.NO_POSITION -> pendingTargetPosition
            holderPos != null -> holderPos
            selectedPosition != RecyclerView.NO_POSITION -> selectedPosition
            else -> 0
        }
    }

    /**
     * Atomically returns focus and scroll position to the first item (index 0) of this row,
     * clearing stale restored/pending positions so focus can never snap back to an older poster.
     */
    fun returnToFirstItem() {
        val total = rowAdapter?.itemCount ?: 0
        if (total <= 0) return
        horizontalGlideController.stop()
        notifyHorizontalHoldChanged(false)
        stopScroll()
        isHoldingHorizontalKey = false
        isHoldingVerticalKey = false
        restoredPosition = 0
        pendingTargetPosition = 0
        cancelDeferredSmoothSelection()
        clearActiveHorizontalMove()
        returningToFirstToken++
        returningToFirstDeadlineMs = SystemClock.uptimeMillis() + 600L
        rowAdapter?.clearPendingFocusedItem()
        prepareForIncomingFocus()
        val firstVh = findViewHolderForAdapterPosition(0) as? LeanbackCardViewHolder
        val animateRing = animationsEnabled && firstVh != null
        // Park focus on the grid container before jumping when item 0 is offscreen so the old
        // focused child cannot trigger GridLayoutManager to snap selectedPosition back to N.
        if (firstVh == null || !firstVh.itemView.hasFocus()) {
            descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
            isFocusable = true
            isFocusableInTouchMode = true
            super.requestFocus(View.FOCUS_DOWN, null)
        }
        setSelectedPosition(0)
        descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
        ensureChildFocusAndRing(targetPos = 0, animated = animateRing)
        val landedVh = findViewHolderForAdapterPosition(0)
        if (landedVh != null && landedVh.itemView.hasFocus()) {
            pendingTargetPosition = RecyclerView.NO_POSITION
            val token = returningToFirstToken
            post {
                if (token == returningToFirstToken &&
                    findViewHolderForAdapterPosition(0)?.itemView?.hasFocus() == true
                ) {
                    clearReturningToFirst()
                }
            }
        } else {
            post {
                if (isAttachedToWindow && mayTakeFocus() && isReturningToFirstActive()) {
                    if (selectedPosition != 0) {
                        setSelectedPosition(0)
                    }
                    ensureChildFocusAndRing(targetPos = 0, animated = false)
                }
            }
        }
        rowAdapter?.getItem(0)?.let { firstItem ->
            rowAdapter?.dispatchItemFocused(0, firstItem)
        }
    }

    fun prepareForRowChange() {
        collapseTransitionHelper.cancel(resetTranslations = true)
        rowAdapter?.collapseExpandedCardImmediate()
        val wasHolding = isHoldingHorizontalKey || horizontalGlideController.isGliding
        abortHorizontalHoldGlide(restoreDescendantFocus = false)
        isHoldingHorizontalKey = false
        isHoldingVerticalKey = false
        pendingIncomingFocus = false
        pendingTargetPosition = RecyclerView.NO_POSITION
        cancelDeferredSmoothSelection()
        clearActiveHorizontalMove()
        clearReturningToFirst()
        if (wasHolding) {
            rowAdapter?.flushPendingFocusedItem()
        }
        if (scrollState == RecyclerView.SCROLL_STATE_IDLE) {
            syncHorizontalScrollSignal(false)
        }
        if (canTakeFocus?.invoke() == false) {
            descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
        }
    }

    fun prepareForDetachment() {
        isDetaching = true
        syncHorizontalScrollSignal(false)
        prepareForRowChange()
        descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
    }

    fun ensureChildFocusAndRing(targetPos: Int = -1, animated: Boolean = false, retryCount: Int = 0) {
        if (!isAttachedToWindow || !mayTakeFocus()) return
        if (isOverlayRingActive) {
            floatingRingView?.hideRing(true)
            return
        }
        val pos = if (targetPos >= 0) targetPos else {
            if (pendingTargetPosition != RecyclerView.NO_POSITION) pendingTargetPosition
            else selectedPosition.coerceAtLeast(0)
        }
        val vh = findViewHolderForAdapterPosition(pos) as? LeanbackCardViewHolder
        if (vh != null) {
            if (!vh.itemView.hasFocus()) {
                vh.itemView.requestFocus()
            }
            vh.updateFocusVisual(true)
            floatingRingView?.moveToTarget(
                target = vh.cardContainer,
                dominantColor = vh.currentDominantColor,
                animated = animated,
                keepColorIfVisible = isHoldingHorizontalKey,
                isExpandedCard = vh.isBackdropExpanded,
                explicitCardWidthPx = vh.currentEffectiveCardWidthPx(),
                explicitCardHeightPx = vh.currentEffectiveCardHeightPx(),
                useLivePosition = rowAdapter?.hasAnimatingWidthCard == true
            )
        } else if (retryCount < 8 && !isHoldingHorizontalKey) {
            post {
                if (isAttachedToWindow && mayTakeFocus() && !isOverlayRingActive && !isHoldingHorizontalKey) {
                    ensureChildFocusAndRing(targetPos, animated, retryCount + 1)
                }
            }
        }
    }

    fun ensureTargetChildFocused(targetPos: Int, direction: Int, retryCount: Int = 0) {
        if (!isAttachedToWindow || !mayTakeFocus()) return
        if (isOverlayRingActive) {
            floatingRingView?.hideRing(true)
            return
        }
        val activeTarget = pendingTargetPosition
        if (activeTarget != RecyclerView.NO_POSITION && activeTarget != targetPos) return

        val vh = findViewHolderForAdapterPosition(targetPos) as? LeanbackCardViewHolder
        if (vh != null) {
            if (!vh.itemView.hasFocus()) {
                vh.itemView.requestFocus(direction)
            }
            vh.updateFocusVisual(true)
            floatingRingView?.moveToTarget(
                target = vh.cardContainer,
                dominantColor = vh.currentDominantColor,
                animated = animationsEnabled,
                keepColorIfVisible = isHoldingHorizontalKey,
                isExpandedCard = vh.isBackdropExpanded,
                explicitCardWidthPx = vh.currentEffectiveCardWidthPx(),
                explicitCardHeightPx = vh.currentEffectiveCardHeightPx(),
                useLivePosition = rowAdapter?.hasAnimatingWidthCard == true
            )
        } else if (retryCount < 10) {
            post {
                if (isAttachedToWindow && mayTakeFocus() && !isOverlayRingActive) {
                    ensureTargetChildFocused(targetPos, direction, retryCount + 1)
                }
            }
        }
    }

    init {
        descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
        itemAnimator = null
        layoutManager?.isItemPrefetchEnabled = true
        setHasFixedSize(true)
        setSmoothScrollSpeedFactor(HorizontalHoldGlideMath.HORIZONTAL_STEP_SMOOTH_SCROLL_SPEED_FACTOR)

        addOnChildAttachStateChangeListener(object : OnChildAttachStateChangeListener {
            override fun onChildViewAttachedToWindow(view: View) {}
            override fun onChildViewDetachedFromWindow(view: View) {
                collapseTransitionHelper.onChildDetached(view)
            }
        })

        addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrollStateChanged(recyclerView: RecyclerView, newState: Int) {
                if (newState != RecyclerView.SCROLL_STATE_IDLE) {
                    syncHorizontalScrollSignal(true)
                    return
                }
                if (isDispatchingHorizontalMove) {
                    return
                }
                if (horizontalGlideController.isGliding) {
                    return
                }
                val hasActiveHorizontalMove = activeHorizontalMoveTarget != RecyclerView.NO_POSITION &&
                    SystemClock.uptimeMillis() <= activeHorizontalMoveDeadlineMs
                val hasFreshPendingMove = pendingTargetPosition != RecyclerView.NO_POSITION &&
                    hasActiveHorizontalMove
                if (hasFreshPendingMove || (isHoldingHorizontalKey && hasActiveHorizontalMove)) {
                    return
                }
                if (isReturningToFirstActive()) {
                    val vh0 = findViewHolderForAdapterPosition(0)
                    if (vh0 == null || !vh0.itemView.hasFocus()) {
                        isHoldingHorizontalKey = false
                        post {
                            if (isAttachedToWindow && mayTakeFocus() && isReturningToFirstActive()) {
                                if (selectedPosition != 0) setSelectedPosition(0)
                                ensureChildFocusAndRing(targetPos = 0, animated = false)
                            }
                        }
                        return
                    }
                    clearReturningToFirst()
                }
                isHoldingHorizontalKey = false
                pendingTargetPosition = RecyclerView.NO_POSITION
                clearActiveHorizontalMove()
                syncHorizontalScrollSignal(false)
                notifyHorizontalHoldChanged(false)
                rowAdapter?.flushPendingFocusedItem()
                post {
                    if (!isComputingLayout && !hasPendingHorizontalNavigation && !isCollapseTransitionActive) {
                        flushDeferredLayoutAfterGlide()
                        ensureChildFocusAndRing(animated = false)
                        rowAdapter?.onScrollSettled()
                        floatingRingView?.onScrollSettled()
                    }
                }
            }

            override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
                floatingRingView?.onParentScrolled(dx)
            }
        })

        addOnChildViewHolderSelectedListener(object : OnChildViewHolderSelectedListener() {
            override fun onChildViewHolderSelected(
                parent: RecyclerView,
                child: RecyclerView.ViewHolder?,
                position: Int,
                subposition: Int
            ) {
                if (isSyncingGlideFocusPosition || horizontalGlideController.isGliding) {
                    return
                }
                val returningToFirst = isReturningToFirstActive()
                if (returningToFirst && position != 0) {
                    post {
                        if (isAttachedToWindow && mayTakeFocus() && isReturningToFirstActive()) {
                            if (selectedPosition != 0) setSelectedPosition(0)
                            ensureChildFocusAndRing(targetPos = 0, animated = false)
                        }
                    }
                    return
                }
                if (isBackwardGlitchSelection(position)) {
                    return
                }
                val hasPending = pendingTargetPosition != RecyclerView.NO_POSITION
                val isIntermediateWhilePending = hasPending && position != pendingTargetPosition
                if (position == pendingTargetPosition && child != null) {
                    if (!returningToFirst) {
                        pendingTargetPosition = RecyclerView.NO_POSITION
                    } else if (child.itemView.hasFocus()) {
                        pendingTargetPosition = RecyclerView.NO_POSITION
                        val token = returningToFirstToken
                        post {
                            if (token == returningToFirstToken &&
                                findViewHolderForAdapterPosition(0)?.itemView?.hasFocus() == true
                            ) {
                                clearReturningToFirst()
                            }
                        }
                    }
                }
                if (!isIntermediateWhilePending) {
                    if (position == 0) {
                        arrivalAt0Time = SystemClock.uptimeMillis()
                    } else {
                        arrivedAt0FromEnd = true
                        hasReleasedKeyAfterArrivingAt0 = false
                    }
                    restoredPosition = position
                }

                val hasGridFocus = (hasFocus() || isFocused || (parent as? View)?.hasFocus() == true ||
                    isHoldingHorizontalKey || hasPending) && mayTakeFocus()
                if (child != null && hasGridFocus) {
                    if (!isIntermediateWhilePending) {
                        if (!child.itemView.hasFocus()) {
                            child.itemView.requestFocus()
                        }
                        (child as? LeanbackCardViewHolder)?.let { vh ->
                            vh.updateFocusVisual(true)
                            if (!isOverlayRingActive) {
                                floatingRingView?.moveToTarget(
                                    target = vh.cardContainer,
                                    dominantColor = vh.currentDominantColor,
                                    animated = animationsEnabled,
                                    keepColorIfVisible = isHoldingHorizontalKey,
                                    isExpandedCard = vh.isBackdropExpanded,
                                    explicitCardWidthPx = vh.currentEffectiveCardWidthPx(),
                                    explicitCardHeightPx = vh.currentEffectiveCardHeightPx(),
                                    useLivePosition = rowAdapter?.hasAnimatingWidthCard == true
                                )
                            } else {
                                floatingRingView?.hideRing(true)
                            }
                        }
                        rowAdapter?.onFocusedPositionChanged(context, position)
                    }
                } else if (hasGridFocus) {
                    if (!isHoldingHorizontalKey && !isIntermediateWhilePending) {
                        ensureChildFocusAndRing(targetPos = position, animated = animationsEnabled)
                    }
                    rowAdapter?.onFocusedPositionChanged(context, position)
                }

                val totalCount = rowAdapter?.itemCount ?: 0
                val loadMoreThreshold = maxOf(8, totalCount - 12)
                if (position >= loadMoreThreshold && totalCount > 0) {
                    post {
                        rowAdapter?.onLoadMore?.invoke()
                    }
                }
            }
        })
    }

    override fun getRootView(): View = this

    private val isBusyLayout: Boolean
        get() = isComputingLayout || isInLayout || !isAttachedToWindow

    override fun requestFocus(direction: Int, previouslyFocusedRect: Rect?): Boolean {
        if (clearFocusDepth > 0) return false
        if (horizontalGlideController.isGliding) {
            return super.requestFocus(direction, previouslyFocusedRect)
        }
        isNavigatingToSidebar = false
        descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
        if (!mayTakeFocus()) return false
        if (isBusyLayout) {
            post { if (mayTakeFocus()) requestFocus(direction, previouslyFocusedRect) }
            return false
        }
        val targetPos = if (pendingTargetPosition != RecyclerView.NO_POSITION) {
            pendingTargetPosition
        } else if (restoredPosition > 0) {
            restoredPosition
        } else {
            selectedPosition.coerceAtLeast(0)
        }
        val vh = findViewHolderForAdapterPosition(targetPos) as? LeanbackCardViewHolder
        if (vh != null) {
            val granted = vh.itemView.requestFocus(direction)
            if (granted) {
                vh.updateFocusVisual(true)
                if (!isOverlayRingActive) {
                    floatingRingView?.moveToTarget(
                        target = vh.cardContainer,
                        dominantColor = vh.currentDominantColor,
                        animated = false,
                        keepColorIfVisible = isHoldingHorizontalKey,
                        isExpandedCard = vh.isBackdropExpanded,
                        explicitCardWidthPx = vh.currentEffectiveCardWidthPx(),
                        explicitCardHeightPx = vh.currentEffectiveCardHeightPx(),
                        useLivePosition = rowAdapter?.hasAnimatingWidthCard == true
                    )
                } else {
                    floatingRingView?.hideRing(true)
                }
                return true
            }
        }

        descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
        isFocusable = true
        isFocusableInTouchMode = true
        val granted = super.requestFocus(direction, previouslyFocusedRect)
        descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS

        setSelectedPosition(targetPos)
        ensureChildFocusAndRing(targetPos = targetPos, animated = false)
        post {
            if (isAttachedToWindow && mayTakeFocus()) {
                ensureChildFocusAndRing(animated = false)
            }
        }
        return granted
    }

    override fun requestChildFocus(child: View?, focused: View?) {
        if (!mayTakeFocus()) {
            floatingRingView?.hideRing(true)
            return
        }
        if (isBusyLayout) {
            post {
                if (!isAttachedToWindow || !mayTakeFocus() || child == null || !isDescendant(child)) {
                    return@post
                }
                val childPos = getChildAdapterPosition(child)
                val liveTarget = when {
                    pendingTargetPosition != RecyclerView.NO_POSITION -> pendingTargetPosition
                    selectedPosition != RecyclerView.NO_POSITION -> selectedPosition
                    else -> RecyclerView.NO_POSITION
                }
                val childStillFocused = child.hasFocus() || (focused != null && focused.hasFocus())
                if (!childStillFocused ||
                    (liveTarget != RecyclerView.NO_POSITION &&
                        childPos != RecyclerView.NO_POSITION &&
                        childPos != liveTarget)
                ) {
                    return@post
                }
                super.requestChildFocus(child, focused)
            }
            return
        }
        super.requestChildFocus(child, focused)
        val target = focused ?: child
        if (target != null && isDescendant(target)) {
            val holder = findContainingViewHolder(target) as? LeanbackCardViewHolder
            if (holder != null) {
                val holderPos = holder.bindingAdapterPosition
                if (holderPos == 0 && isReturningToFirstActive()) {
                    pendingTargetPosition = RecyclerView.NO_POSITION
                    // Clear on the next message so synchronous View.unFocus() -> onFocusChanged(false)
                    // fired during the container -> vh0 handoff still sees returningToFirst active.
                    val token = returningToFirstToken
                    post {
                        if (token == returningToFirstToken &&
                            findViewHolderForAdapterPosition(0)?.itemView?.hasFocus() == true
                        ) {
                            clearReturningToFirst()
                        }
                    }
                }
                holder.updateFocusVisual(true)
                if (!isOverlayRingActive) {
                    floatingRingView?.moveToTarget(
                        target = holder.cardContainer,
                        dominantColor = holder.currentDominantColor,
                        animated = false,
                        keepColorIfVisible = isHoldingHorizontalKey,
                        isExpandedCard = holder.isBackdropExpanded,
                        explicitCardWidthPx = holder.currentEffectiveCardWidthPx(),
                        explicitCardHeightPx = holder.currentEffectiveCardHeightPx(),
                        useLivePosition = rowAdapter?.hasAnimatingWidthCard == true
                    )
                } else {
                    floatingRingView?.hideRing(true)
                }
            } else {
                ensureChildFocusAndRing(animated = false)
            }
        }
    }

    override fun focusSearch(focused: View?, direction: Int): View? {
        if (isBusyLayout) {
            return focused ?: findFocus() ?: this
        }
        val total = rowAdapter?.itemCount ?: 0
        val currentPos = selectedPosition
        val isRtl = layoutDirection == LAYOUT_DIRECTION_RTL
        val towardStartDir = if (isRtl) View.FOCUS_RIGHT else View.FOCUS_LEFT
        val towardEndDir = if (isRtl) View.FOCUS_LEFT else View.FOCUS_RIGHT

        if (direction == towardStartDir && currentPos <= 0) {
            return focused ?: findFocus() ?: this
        }
        if (direction == towardEndDir && total > 0 && currentPos >= total - 1) {
            return focused ?: findFocus() ?: this
        }
        val result = super.focusSearch(focused, direction)
        if (result == null || result === this || !isDescendant(result)) {
            return focused?.takeIf { isDescendant(it) }
                ?: findFocus()?.takeIf { isDescendant(it) }
                ?: findViewHolderForAdapterPosition(currentPos)?.itemView
                ?: this
        }
        return result
    }

    private fun isDescendant(view: View): Boolean {
        var p = view.parent
        while (p != null) {
            if (p === this) return true
            p = p.parent
        }
        return false
    }

    override fun requestLayout() {
        if (isHorizontalGliding && isAttachedToWindow && !isInLayout) {
            deferredLayoutDuringGlide = true
            return
        }
        super.requestLayout()
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        if (isHorizontalGliding && !changed && childCount > 0) {
            deferredLayoutDuringGlide = true
            return
        }
        try {
            super.onLayout(changed, l, t, r, b)
        } catch (e: Exception) {
            android.util.Log.e("LeanbackModernRow", "Layout error in modern row", e)
        }
        if (deferredSmoothTarget != RecyclerView.NO_POSITION) {
            val target = deferredSmoothTarget
            val token = deferredSmoothToken
            post { flushDeferredSmoothSelection(token, target) }
        }
    }

    override fun removeViewAt(index: Int) {
        try { super.removeViewAt(index) } catch (_: Exception) {}
    }

    override fun removeViews(start: Int, count: Int) {
        try { super.removeViews(start, count) } catch (_: Exception) {}
    }

    override fun removeView(view: View) {
        try { super.removeView(view) } catch (_: Exception) {}
    }

    override fun removeViewInLayout(view: View?) {
        try { super.removeViewInLayout(view) } catch (_: Exception) {}
    }

    override fun requestChildRectangleOnScreen(child: View, rect: Rect, immediate: Boolean): Boolean {
        return true
    }

    override fun smoothScrollBy(dx: Int, dy: Int) {
        if (isHoldingHorizontalKey && dx != 0 && dy == 0) {
            super.smoothScrollBy(dx, dy, HORIZONTAL_HOLD_LINEAR_INTERPOLATOR, HORIZONTAL_HOLD_SCROLL_DURATION_MS)
        } else {
            super.smoothScrollBy(dx, dy)
        }
    }

    override fun onFocusChanged(gainFocus: Boolean, direction: Int, previouslyFocusedRect: Rect?) {
        super.onFocusChanged(gainFocus, direction, previouslyFocusedRect)
        if (!gainFocus && !hasFocus()) {
            if (isParkingFocusForGlide) return
            if (isReturningToFirstActive() && mayTakeFocus()) {
                post {
                    if (!isAttachedToWindow) return@post
                    if (!hasFocus()) {
                        if (!mayTakeFocus()) {
                            clearReturningToFirst()
                            pendingTargetPosition = RecyclerView.NO_POSITION
                            floatingRingView?.hideRing(isOverlayRingActive)
                        } else if (isReturningToFirstActive()) {
                            if (selectedPosition != 0) setSelectedPosition(0)
                            ensureChildFocusAndRing(targetPos = 0, animated = false)
                        } else {
                            floatingRingView?.hideRing(isOverlayRingActive)
                        }
                    } else if (selectedPosition == 0) {
                        ensureChildFocusAndRing(targetPos = 0, animated = false)
                    }
                }
                return
            }
            val wasHolding = isHoldingHorizontalKey || horizontalGlideController.isGliding
            abortHorizontalHoldGlide(restoreDescendantFocus = mayTakeFocus())
            isHoldingHorizontalKey = false
            isHoldingVerticalKey = false
            pendingTargetPosition = RecyclerView.NO_POSITION
            cancelDeferredSmoothSelection()
            clearActiveHorizontalMove()
            if (wasHolding) {
                rowAdapter?.flushPendingFocusedItem()
            }
            if (scrollState == RecyclerView.SCROLL_STATE_IDLE) {
                syncHorizontalScrollSignal(false)
            }
            floatingRingView?.hideRing(isOverlayRingActive)
        } else if (gainFocus || hasFocus()) {
            if (horizontalGlideController.isGliding) {
                return
            }
            if (selectedPosition <= 0) {
                hasReleasedKeyAfterArrivingAt0 = true
                arrivedAt0FromEnd = false
            }
            ensureChildFocusAndRing(animated = false)
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent?): Boolean {
        if (event == null) return false
        val isRtl = layoutDirection == LAYOUT_DIRECTION_RTL
        val towardStartKey = if (isRtl) KeyEvent.KEYCODE_DPAD_RIGHT else KeyEvent.KEYCODE_DPAD_LEFT
        val towardEndKey = if (isRtl) KeyEvent.KEYCODE_DPAD_LEFT else KeyEvent.KEYCODE_DPAD_RIGHT
        val towardStartFocusDir = if (isRtl) View.FOCUS_RIGHT else View.FOCUS_LEFT
        val towardEndFocusDir = if (isRtl) View.FOCUS_LEFT else View.FOCUS_RIGHT

        if (event.action == KeyEvent.ACTION_UP) {
            when (event.keyCode) {
                KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT -> {
                    if (horizontalGlideController.isGliding) {
                        val landed = finishHorizontalHoldGlide(fromEdge = false, edgeDirection = 0)
                        if (event.keyCode == towardStartKey && landed <= 0) {
                            hasReleasedKeyAfterArrivingAt0 = true
                            arrivedAt0FromEnd = false
                        }
                        return true
                    }
                    isHoldingHorizontalKey = false
                    notifyHorizontalHoldChanged(false)
                    floatingRingView?.setPrismHoldOrbit(false)
                    if (isNavigatingToSidebar) {
                        isNavigatingToSidebar = false
                        descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
                        return true
                    }
                    // Keep pendingTargetPosition intact until the FLIP collapse pre-draw
                    // dispatches setSelectedPositionSmooth on the normalized grid layout.
                    if (collapseTransitionHelper.isAwaitingLayout) {
                        return true
                    }
                    val total = rowAdapter?.itemCount ?: 0
                    val currentSelected = selectedPosition.coerceIn(0, (total - 1).coerceAtLeast(0))
                    val target = if (pendingTargetPosition != RecyclerView.NO_POSITION) {
                        pendingTargetPosition.coerceIn(0, (total - 1).coerceAtLeast(0))
                    } else {
                        currentSelected
                    }
                            pendingTargetPosition = RecyclerView.NO_POSITION

                    if (event.keyCode == towardStartKey && target <= 0) {
                        hasReleasedKeyAfterArrivingAt0 = true
                        arrivedAt0FromEnd = false
                    }

                    if (selectedPosition != target && total > 0) {
                        dispatchSelectedPosition(target, smooth = animationsEnabled)
                    }

                    rowAdapter?.flushPendingFocusedItem()
                    if (scrollState == RecyclerView.SCROLL_STATE_IDLE) {
                        syncHorizontalScrollSignal(false)
                        ensureChildFocusAndRing(targetPos = target, animated = false)
                        rowAdapter?.onScrollSettled()
                        floatingRingView?.onScrollSettled()
                    }
                    return true
                }
                KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_UP -> {
                    if (isHoldingVerticalKey || isOverlayRingActive) {
                        isHoldingVerticalKey = false
                        onVerticalHoldRelease?.invoke()
                        return true
                    }
                }
                KeyEvent.KEYCODE_BACK -> {
                    if (consumedBackKeyDown) {
                        consumedBackKeyDown = false
                        return true
                    }
                }
            }
        }

        if (event.action == KeyEvent.ACTION_DOWN) {
            val now = SystemClock.uptimeMillis()
            val adapterRef = rowAdapter
            val total = adapterRef?.itemCount ?: 0
            val focusedChild = findFocus()
            val holder = if (focusedChild != null) findContainingViewHolder(focusedChild) else null
            val resolvedHolderPos = holder?.bindingAdapterPosition?.takeIf { it != RecyclerView.NO_POSITION }
            val resolvedSelectedPos = selectedPosition.takeIf { it != RecyclerView.NO_POSITION }
            val anchorPos = if (scrollState == RecyclerView.SCROLL_STATE_IDLE) {
                resolvedHolderPos ?: resolvedSelectedPos ?: 0
            } else {
                resolvedSelectedPos ?: resolvedHolderPos ?: 0
            }
            val currentPos = if (pendingTargetPosition != RecyclerView.NO_POSITION) {
                pendingTargetPosition
            } else {
                anchorPos
            }
            val expandedOrAnimatingHolder = adapterRef?.findExpandedOrAnimatingHolder()
            val hasExpandedOrAnimating = expandedOrAnimatingHolder != null

            fun dispatchHorizontalMove(target: Int, focusDir: Int) {
                clearReturningToFirst()
                pendingTargetPosition = target
                val moveDir = when {
                    target > currentPos -> 1
                    target < currentPos -> -1
                    else -> 0
                }
                if (moveDir != 0) {
                    activeHorizontalMoveTarget = target
                    activeHorizontalMoveDirection = moveDir
                    activeHorizontalMoveDeadlineMs = SystemClock.uptimeMillis() + ACTIVE_HORIZONTAL_MOVE_WINDOW_MS
                } else {
                    clearActiveHorizontalMove()
                }
                val useFlipTransition = LeanbackCardExpandSpec.shouldUseNavigationCollapseTransition(
                    currentPos = currentPos,
                    targetPos = target,
                    hasExpandedOrAnimatingCard = hasExpandedOrAnimating,
                    repeatCount = event.repeatCount,
                    animationsEnabled = animationsEnabled
                )
                if (useFlipTransition) {
                    val baseW = adapterRef?.cardWidthPx ?: 0
                    val baseH = adapterRef?.cardHeightPx ?: 0
                    if (!isOverlayRingActive && baseW > 0 && baseH > 0) {
                        val targetColor = resolveRowTargetGlowColor(
                            grid = this,
                            cardIndex = target,
                            fallbackItem = adapterRef?.getItem(target)
                        )
                        floatingRingView?.animateMorphToCollapsedCardSize(
                            targetCardWidthPx = baseW,
                            targetCardHeightPx = baseH,
                            dominantColor = targetColor
                        )
                    }
                    collapseTransitionHelper.runNavigationCollapseTransition(
                        expandedItemView = expandedOrAnimatingHolder?.itemView,
                        animated = true,
                        collapseLayoutAction = {
                            adapterRef?.collapseExpandedCardImmediate(notifyRing = false)
                            onBackdropInteraction?.invoke()
                        },
                        onLayoutReady = {
                            if (!isAttachedToWindow || isDetaching || !mayTakeFocus()) return@runNavigationCollapseTransition
                            val itemCount = rowAdapter?.itemCount ?: 0
                            if (itemCount <= 0) return@runNavigationCollapseTransition
                            val resolvedTarget = pendingTargetPosition
                                .takeIf { it in 0 until itemCount }
                                ?: target.coerceIn(0, itemCount - 1)
                            dispatchSelectedPosition(resolvedTarget, smooth = true)
                            val nextVh = findViewHolderForAdapterPosition(resolvedTarget)
                            if (nextVh != null && !nextVh.itemView.hasFocus()) {
                                nextVh.itemView.requestFocus(focusDir)
                            }
                        }
                    )
                    return
                }

                if (hasExpandedOrAnimating) {
                    collapseTransitionHelper.cancel(resetTranslations = true)
                    adapterRef.collapseExpandedCardImmediate()
                }
                if (event.repeatCount == 0 || hasExpandedOrAnimating) {
                    onBackdropInteraction?.invoke()
                }

                if (!animationsEnabled) {
                    val nextVh = findViewHolderForAdapterPosition(target)
                    dispatchSelectedPosition(target, smooth = false)
                    if (nextVh != null) {
                        nextVh.itemView.requestFocus(focusDir)
                    } else {
                        ensureTargetChildFocused(target, focusDir)
                    }
                    return
                }

                dispatchSelectedPosition(target, smooth = true)
            }

            when (event.keyCode) {
                towardStartKey -> {
                    isHoldingVerticalKey = false
                    if (isOverlayRingActive) {
                        onHorizontalInterrupt?.invoke()
                    }
                    if (horizontalGlideController.isGliding) {
                        startOrRefreshHorizontalHoldGlide(-1, now, hasExpandedOrAnimating, adapterRef)
                        return true
                    }
                    if (currentPos <= 0 || total <= 0) {
                        if (hasExpandedOrAnimating) {
                            collapseTransitionHelper.cancel(resetTranslations = true)
                            val animateInPlace = animationsEnabled &&
                                event.repeatCount == 0 &&
                                scrollState == RecyclerView.SCROLL_STATE_IDLE
                            adapterRef.collapseExpandedCard(animated = animateInPlace)
                        }
                        if (event.repeatCount == 0 || hasExpandedOrAnimating) {
                            onBackdropInteraction?.invoke()
                        }
                        pendingTargetPosition = 0
                        if (selectedPosition != 0 && total > 0) {
                            if (animationsEnabled) {
                                setSelectedPositionSmooth(0)
                            } else {
                                setSelectedPosition(0)
                            }
                        }
                        if (isHoldingHorizontalKey) {
                            adapterRef?.flushPendingFocusedItem()
                        }
                        val arrivedRecently = arrivedAt0FromEnd && (now - arrivalAt0Time < 300L)
                        if (!arrivedRecently && event.repeatCount == 0 && hasReleasedKeyAfterArrivingAt0) {
                            if (onNavigateLeftOnFirstItem?.invoke() == true) {
                                isNavigatingToSidebar = true
                                isHoldingHorizontalKey = false
                                pendingTargetPosition = RecyclerView.NO_POSITION
                                floatingRingView?.hideRing(false)
                                descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
                                clearFocus()
                                return true
                            }
                        }
                        return true
                    }

                    if (event.repeatCount > 0) {
                        if (animationsEnabled) {
                            startOrRefreshHorizontalHoldGlide(-1, now, hasExpandedOrAnimating, adapterRef)
                            return true
                        }
                        isHoldingHorizontalKey = true
                        notifyHorizontalHoldChanged(true)
                        floatingRingView?.setPrismHoldOrbit(true)
                        syncHorizontalScrollSignal(true)
                        collapseTransitionHelper.cancel(resetTranslations = true)
                        if (now - lastHorizontalRepeatDispatchMs < HORIZONTAL_REPEAT_INTERVAL_MS) {
                            return true
                        }
                        lastHorizontalRepeatDispatchMs = now
                    } else {
                        isHoldingHorizontalKey = false
                        lastHorizontalRepeatDispatchMs = now
                    }

                    val isScrolling = scrollState != RecyclerView.SCROLL_STATE_IDLE
                    val target = computeNextHorizontalTargetPosition(
                        anchorPos = anchorPos,
                        pendingTargetPos = pendingTargetPosition,
                        step = -1,
                        totalCount = total,
                        isScrolling = isScrolling
                    )
                    if (isScrolling && target == pendingTargetPosition) {
                        return true
                    }
                    dispatchHorizontalMove(target = target, focusDir = towardStartFocusDir)
                    return true
                }
                towardEndKey -> {
                    isHoldingVerticalKey = false
                    if (isOverlayRingActive) {
                        onHorizontalInterrupt?.invoke()
                    }
                    if (horizontalGlideController.isGliding) {
                        startOrRefreshHorizontalHoldGlide(1, now, hasExpandedOrAnimating, adapterRef)
                        return true
                    }
                    if (total <= 0 || currentPos >= total - 1) {
                        if (hasExpandedOrAnimating) {
                            collapseTransitionHelper.cancel(resetTranslations = true)
                            val animateInPlace = animationsEnabled &&
                                event.repeatCount == 0 &&
                                scrollState == RecyclerView.SCROLL_STATE_IDLE
                            adapterRef.collapseExpandedCard(animated = animateInPlace)
                        }
                        if (event.repeatCount == 0 || hasExpandedOrAnimating) {
                            onBackdropInteraction?.invoke()
                        }
                        val lastIdx = (total - 1).coerceAtLeast(0)
                        pendingTargetPosition = lastIdx
                        if (selectedPosition != lastIdx && total > 0) {
                            if (animationsEnabled) {
                                setSelectedPositionSmooth(lastIdx)
                            } else {
                                setSelectedPosition(lastIdx)
                            }
                        }
                        if (isHoldingHorizontalKey) {
                            adapterRef?.flushPendingFocusedItem()
                        }
                        return true
                    }

                    if (event.repeatCount > 0) {
                        if (animationsEnabled) {
                            startOrRefreshHorizontalHoldGlide(1, now, hasExpandedOrAnimating, adapterRef)
                            return true
                        }
                        isHoldingHorizontalKey = true
                        notifyHorizontalHoldChanged(true)
                        floatingRingView?.setPrismHoldOrbit(true)
                        syncHorizontalScrollSignal(true)
                        collapseTransitionHelper.cancel(resetTranslations = true)
                        if (now - lastHorizontalRepeatDispatchMs < HORIZONTAL_REPEAT_INTERVAL_MS) {
                            return true
                        }
                        lastHorizontalRepeatDispatchMs = now
                    } else {
                        isHoldingHorizontalKey = false
                        lastHorizontalRepeatDispatchMs = now
                    }

                    val isScrolling = scrollState != RecyclerView.SCROLL_STATE_IDLE
                    val target = computeNextHorizontalTargetPosition(
                        anchorPos = anchorPos,
                        pendingTargetPos = pendingTargetPosition,
                        step = 1,
                        totalCount = total,
                        isScrolling = isScrolling
                    )
                    if (target >= (total - 12).coerceAtLeast(0) && total > 0) {
                        adapterRef?.onLoadMore?.invoke()
                    }
                    if (isScrolling && target == pendingTargetPosition) {
                        return true
                    }
                    dispatchHorizontalMove(target = target, focusDir = towardEndFocusDir)
                    return true
                }
                KeyEvent.KEYCODE_DPAD_DOWN -> {
                    if (hasExpandedOrAnimating) {
                        collapseTransitionHelper.cancel(resetTranslations = true)
                        adapterRef.collapseExpandedCardImmediate()
                    }
                    if (event.repeatCount == 0 || hasExpandedOrAnimating) {
                        onBackdropInteraction?.invoke()
                    }
                    val wasHoldingHorizontal = isHoldingHorizontalKey || horizontalGlideController.isGliding
                    abortHorizontalHoldGlide(restoreDescendantFocus = true)
                    isHoldingHorizontalKey = false
                    pendingTargetPosition = RecyclerView.NO_POSITION
                    if (wasHoldingHorizontal) {
                        adapterRef?.flushPendingFocusedItem()
                    }
                    if (event.repeatCount > 0) {
                        isHoldingVerticalKey = true
                        if (onVerticalHoldScroll?.invoke(1) == true) return true
                        if (now - lastVerticalRepeatDispatchMs < 115L) {
                            return true
                        }
                        lastVerticalRepeatDispatchMs = now
                    } else {
                        isHoldingVerticalKey = false
                        onVerticalHoldRelease?.invoke()
                        lastVerticalRepeatDispatchMs = now
                    }
                    if (onNavigateDown?.invoke() == true) return true
                }
                KeyEvent.KEYCODE_DPAD_UP -> {
                    if (hasExpandedOrAnimating) {
                        collapseTransitionHelper.cancel(resetTranslations = true)
                        adapterRef.collapseExpandedCardImmediate()
                    }
                    if (event.repeatCount == 0 || hasExpandedOrAnimating) {
                        onBackdropInteraction?.invoke()
                    }
                    val wasHoldingHorizontal = isHoldingHorizontalKey || horizontalGlideController.isGliding
                    abortHorizontalHoldGlide(restoreDescendantFocus = true)
                    isHoldingHorizontalKey = false
                    pendingTargetPosition = RecyclerView.NO_POSITION
                    if (wasHoldingHorizontal) {
                        adapterRef?.flushPendingFocusedItem()
                    }
                    if (event.repeatCount > 0) {
                        isHoldingVerticalKey = true
                        if (onVerticalHoldScroll?.invoke(-1) == true) return true
                        if (now - lastVerticalRepeatDispatchMs < 115L) {
                            return true
                        }
                        lastVerticalRepeatDispatchMs = now
                    } else {
                        isHoldingVerticalKey = false
                        onVerticalHoldRelease?.invoke()
                        lastVerticalRepeatDispatchMs = now
                    }
                    if (onNavigateUp?.invoke() == true) return true
                }
                KeyEvent.KEYCODE_BACK -> {
                    if (hasExpandedOrAnimating) {
                        collapseTransitionHelper.cancel(resetTranslations = true)
                        adapterRef.collapseExpandedCardImmediate()
                    }
                    onBackdropInteraction?.invoke()
                    val wasHoldingHorizontal = isHoldingHorizontalKey || horizontalGlideController.isGliding
                    abortHorizontalHoldGlide(restoreDescendantFocus = true)
                    isHoldingHorizontalKey = false
                    isHoldingVerticalKey = false
                    if (event.repeatCount == 0 && onNavigateBack?.invoke() == true) {
                        consumedBackKeyDown = true
                        return true
                    }
                    if (event.repeatCount > 0 && consumedBackKeyDown) {
                        return true
                    }
                    pendingTargetPosition = RecyclerView.NO_POSITION
                    clearReturningToFirst()
                    if (wasHoldingHorizontal) {
                        adapterRef?.flushPendingFocusedItem()
                    }
                    consumedBackKeyDown = false
                }
                KeyEvent.KEYCODE_DPAD_CENTER,
                KeyEvent.KEYCODE_ENTER,
                KeyEvent.KEYCODE_NUMPAD_ENTER,
                KeyEvent.KEYCODE_MENU -> {
                    clearReturningToFirst()
                    if (isHoldingHorizontalKey || horizontalGlideController.isGliding) {
                        abortHorizontalHoldGlide(restoreDescendantFocus = true)
                        isHoldingHorizontalKey = false
                        pendingTargetPosition = RecyclerView.NO_POSITION
                        rowAdapter?.flushPendingFocusedItem()
                    }
                }
            }
        }
        return super.dispatchKeyEvent(event)
    }
}
