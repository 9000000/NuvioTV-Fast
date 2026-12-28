package com.nuvio.tv.ui.leanback.container

import android.content.Context
import android.graphics.Rect
import android.os.SystemClock
import android.util.AttributeSet
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.animation.LinearInterpolator
import androidx.leanback.widget.HorizontalGridView
import androidx.leanback.widget.OnChildViewHolderSelectedListener
import androidx.recyclerview.widget.RecyclerView
import com.nuvio.tv.core.image.HomePosterScroll
import com.nuvio.tv.ui.leanback.adapter.LeanbackUniversalAdapter
import com.nuvio.tv.ui.leanback.core.HorizontalHoldGlideController
import com.nuvio.tv.ui.leanback.core.HorizontalHoldGlideMath
import com.nuvio.tv.ui.leanback.core.LeanbackCardExpandSpec
import com.nuvio.tv.ui.leanback.core.LeanbackCollapseTransitionHelper
import com.nuvio.tv.ui.leanback.holder.LeanbackBaseViewHolder
import com.nuvio.tv.ui.screens.home.computeNextHorizontalTargetPosition

private const val HORIZONTAL_REPEAT_INTERVAL_MS = 115L
private const val HORIZONTAL_HOLD_SCROLL_DURATION_MS = 140
private val HORIZONTAL_HOLD_LINEAR_INTERPOLATOR = LinearInterpolator()

/**
 * Android Leanback HorizontalGridView customized for Jetpack Compose interop.
 * Handles D-pad rapid key acceleration, RTL directional mapping, boundary edge transitions,
 * detached view sanitization, and layout race prevention.
 */
class InteropHorizontalGridView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : HorizontalGridView(context, attrs, defStyleAttr) {

    var onNavigateDown: (() -> Boolean)? = null
    var onNavigateUp: (() -> Boolean)? = null
    var onNavigateBack: (() -> Boolean)? = null
    var onNavigateLeftOnFirstItem: (() -> Boolean)? = null
    var onNavigateRightOnLastItem: (() -> Boolean)? = null
    var onVerticalHoldScroll: ((Int) -> Boolean)? = null
    var onVerticalHoldRelease: (() -> Unit)? = null
    var onHorizontalHoldChanged: ((Boolean) -> Unit)? = null
    var onBackdropInteraction: (() -> Unit)? = null
    var animationsEnabled: Boolean = true

    private val expandBoundsTempRect = Rect()
    private val collapseTransitionHelper = LeanbackCollapseTransitionHelper(this)

    fun ensureExpandedCardVisible(cardContainer: View) {
        if (!isAttachedToWindow || !cardContainer.isAttachedToWindow || width <= 0) return
        expandBoundsTempRect.set(0, 0, cardContainer.width, cardContainer.height)
        val ok = try {
            offsetDescendantRectToMyCoords(cardContainer, expandBoundsTempRect)
            true
        } catch (_: Exception) {
            false
        }
        if (!ok) return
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

    internal var configuredRowHeightPx: Int = Int.MIN_VALUE
    internal var configuredSpacingPx: Int = Int.MIN_VALUE
    internal var configuredStartPaddingPx: Int = Int.MIN_VALUE
    internal var configuredVerticalPaddingPx: Int = Int.MIN_VALUE
    internal var configuredAnimationsEnabled: Boolean? = null
    internal var configuredBackdropExpandEnabled: Boolean? = null
    internal var configuredFocusEnabled: Boolean? = null

    var canTakeFocus: (() -> Boolean)? = null

    private var isNavigatingToSidebar: Boolean = false
    private var isNavigatingOutOfRow: Boolean = false

    fun mayTakeFocus(): Boolean = isFocusable &&
        descendantFocusability != ViewGroup.FOCUS_BLOCK_DESCENDANTS &&
        !isNavigatingToSidebar &&
        (canTakeFocus?.invoke() != false)

    /**
     * Stricter check used by deferred focus-guard callbacks and ACTION_UP:
     * when [canTakeFocus] is unset, only reclaim focus if this row still owns focus
     * or no sibling view in the parent hierarchy currently holds focus.
     */
    fun canReclaimFocus(): Boolean {
        if (!mayTakeFocus()) return false
        if (canTakeFocus != null) return true
        if (hasFocus() || isFocused) return true
        val hostParent = parent as? ViewGroup
        val siblingFocus = hostParent?.findFocus()
        return siblingFocus == null || siblingFocus === this || isChildOfThis(siblingFocus)
    }

    var isHoldingHorizontalKey: Boolean = false
        private set

    val hasPendingHorizontalNavigation: Boolean
        get() = isHoldingHorizontalKey ||
            isHorizontalGliding ||
            pendingTargetPosition != RecyclerView.NO_POSITION ||
            scrollState != RecyclerView.SCROLL_STATE_IDLE

    private var arrivalAt0Time = 0L
    private var arrivedAt0FromEnd = false
    private var hasReleasedKeyAfterArrivingAt0 = true
    private var lastHorizontalKeyTime = 0L
    private var lastVerticalKeyTime = 0L
    private var pendingTargetPosition = RecyclerView.NO_POSITION
    private var deferredSmoothTarget = RecyclerView.NO_POSITION
    private var deferredSmoothToken = 0

    private fun cancelDeferredSmoothSelection() {
        deferredSmoothTarget = RecyclerView.NO_POSITION
        deferredSmoothToken++
    }

    private fun flushDeferredSmoothSelection(token: Int, fallbackTarget: Int) {
        if (token != deferredSmoothToken || !isAttachedToWindow) return
        cancelDeferredSmoothSelection()
        val total = universalAdapter?.itemCount ?: 0
        if (total <= 0) return
        val liveTarget = pendingTargetPosition
            .takeIf { it in 0 until total }
            ?: fallbackTarget.coerceIn(0, total - 1)
        setSelectedPositionSmooth(liveTarget)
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

    private fun scheduleDeferredSmoothFlush(token: Int, attempt: Int = 0) {
        postOnAnimation {
            if (token != deferredSmoothToken || deferredSmoothTarget == RecyclerView.NO_POSITION || !isAttachedToWindow) {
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

    private fun dispatchSmoothSelection(target: Int) {
        if (isLayoutRequested && isAttachedToWindow) {
            val hadPendingFlush = deferredSmoothTarget != RecyclerView.NO_POSITION
            deferredSmoothTarget = target
            if (!hadPendingFlush) {
                val token = ++deferredSmoothToken
                scheduleDeferredSmoothFlush(token)
            }
            return
        }
        cancelDeferredSmoothSelection()
        setSelectedPositionSmooth(target)
    }
    var restoredPosition: Int = 0
    private var lastReportedHorizontalHold: Boolean = false
    private var isParkingFocusForGlide: Boolean = false
    private var isHorizontalGliding: Boolean = false
    private var isSyncingGlideFocusPosition: Boolean = false
    private var deferredLayoutDuringGlide: Boolean = false
    private var glidingHighlightHolder: LeanbackBaseViewHolder? = null

    private fun notifyHorizontalHoldChanged(holding: Boolean) {
        if (lastReportedHorizontalHold != holding) {
            lastReportedHorizontalHold = holding
            onHorizontalHoldChanged?.invoke(holding)
        }
    }

    private fun syncHorizontalScrollSignal(scrolling: Boolean) {
        if (scrolling) {
            HomePosterScroll.reportHorizontalScrolling(this)
            universalAdapter?.imageViewport?.let { vp ->
                vp.horizontalScrolling = true
                vp.lastFocusMoveAtMs = SystemClock.uptimeMillis()
            }
        } else {
            HomePosterScroll.reportHorizontalStopped(this)
            universalAdapter?.imageViewport?.horizontalScrolling = HomePosterScroll.scrolling
        }
    }

    private fun clearGlidingHighlight() {
        glidingHighlightHolder?.setHoldBorderActive(false)
        glidingHighlightHolder = null
    }

    private fun updateGlidingHighlightForKeyline() {
        val keylinePos = horizontalGlideController.resolveCurrentKeylineIndex(selectedPosition.coerceAtLeast(0))
        val targetHolder = findViewHolderForAdapterPosition(keylinePos) as? LeanbackBaseViewHolder
        if (targetHolder !== glidingHighlightHolder) {
            glidingHighlightHolder?.setHoldBorderActive(false)
            glidingHighlightHolder = targetHolder
            targetHolder?.setHoldBorderActive(true)
        }
    }

    private val horizontalGlideController = HorizontalHoldGlideController(
        recyclerView = this,
        itemCountProvider = { universalAdapter?.itemCount ?: 0 },
        cardStepPxProvider = {
            val cardW = universalAdapter?.cardWidthPx?.takeIf { it > 0 } ?: 180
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
        adapterRef: LeanbackUniversalAdapter?
    ) {
        if (hasExpandedOrAnimating) {
            collapseTransitionHelper.cancel(resetTranslations = true)
            adapterRef?.collapseExpandedCardImmediate()
            onBackdropInteraction?.invoke()
        }
        val started = horizontalGlideController.startOrRefresh(indexDirection, nowUptimeMs)
        isHoldingHorizontalKey = true
        notifyHorizontalHoldChanged(true)
        syncHorizontalScrollSignal(true)
        if (!started) return

        collapseTransitionHelper.cancel(resetTranslations = true)
        cancelDeferredSmoothSelection()
        pendingTargetPosition = RecyclerView.NO_POSITION
        stopScroll()
        setScrollEnabled(false)
        // Park View focus on this grid during continuous VSync glide while tracking the leading
        // keyline card with a lightweight border drawable (no software glow or focus churn).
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
        updateGlidingHighlightForKeyline()
    }

    private fun handleHorizontalGlideFrame(indexDir: Int, edgeReached: Boolean) {
        if (edgeReached) {
            finishHorizontalHoldGlide(fromEdge = true, edgeDirection = indexDir)
        } else {
            syncLeanbackFocusPositionDuringGlide()
            updateGlidingHighlightForKeyline()
        }
    }

    private fun finishHorizontalHoldGlide(fromEdge: Boolean, edgeDirection: Int): Int {
        val stoppedDir = horizontalGlideController.stop()
        restoreScrollEnabledSilently()
        val glideDir = if (stoppedDir != 0) stoppedDir else edgeDirection
        clearGlidingHighlight()
        val total = universalAdapter?.itemCount ?: 0
        if (configuredFocusEnabled != false && isFocusable) {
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
        universalAdapter?.recordPendingFocusedPosition(landingPos)
        isHoldingHorizontalKey = false

        var launchedSnapScroll = false
        if (total > 0 && isAttachedToWindow) {
            if (selectedPosition != landingPos) {
                if (animationsEnabled) {
                    dispatchSmoothSelection(landingPos)
                    launchedSnapScroll = scrollState != RecyclerView.SCROLL_STATE_IDLE
                } else {
                    setSelectedPosition(landingPos)
                }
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
            if (landingPos >= (total - 5).coerceAtLeast(0)) {
                post {
                    if (isAttachedToWindow && !horizontalGlideController.isGliding) {
                        universalAdapter?.requestLoadMore()
                    }
                }
            }
        }

        val vh = findViewHolderForAdapterPosition(landingPos)
        if (!launchedSnapScroll && vh != null) {
            if (!vh.itemView.hasFocus() && canReclaimFocus()) {
                vh.itemView.requestFocus()
            }
            (vh as? LeanbackBaseViewHolder)?.updateFocusVisual(true)
        } else if (!launchedSnapScroll && scrollState == RecyclerView.SCROLL_STATE_IDLE) {
            ensureTargetChildFocused(
                landingPos,
                if (glideDir < 0) View.FOCUS_LEFT else View.FOCUS_RIGHT
            )
        }

        if (!launchedSnapScroll && scrollState == RecyclerView.SCROLL_STATE_IDLE) {
            pendingTargetPosition = RecyclerView.NO_POSITION
            syncHorizontalScrollSignal(false)
            notifyHorizontalHoldChanged(false)
            flushDeferredLayoutAfterGlide()
            universalAdapter?.flushPendingFocusedItem()
            universalAdapter?.onScrollSettled()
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
            universalAdapter?.recordPendingFocusedPosition(keylinePos)
        } else {
            restoreScrollEnabledSilently()
        }
        flushDeferredLayoutAfterGlide()
        clearGlidingHighlight()
        if (restoreDescendantFocus && configuredFocusEnabled != false && isFocusable) {
            descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
        }
        if (wasGliding || lastReportedHorizontalHold) {
            syncHorizontalScrollSignal(false)
            notifyHorizontalHoldChanged(false)
        }
    }

    fun prepareForRowChange() {
        cancelDeferredSmoothSelection()
        collapseTransitionHelper.cancel(resetTranslations = true)
        universalAdapter?.collapseExpandedCardImmediate()
        val wasHolding = isHoldingHorizontalKey || horizontalGlideController.isGliding
        abortHorizontalHoldGlide(restoreDescendantFocus = false)
        isHoldingHorizontalKey = false
        pendingTargetPosition = RecyclerView.NO_POSITION
        if (wasHolding) {
            universalAdapter?.flushPendingFocusedItem()
        }
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        horizontalGlideController.stop()
        restoreScrollEnabledSilently()
        deferredLayoutDuringGlide = false
        clearGlidingHighlight()
        syncHorizontalScrollSignal(false)
        notifyHorizontalHoldChanged(false)
        isHoldingHorizontalKey = false
        cancelDeferredSmoothSelection()
        collapseTransitionHelper.cancel(resetTranslations = true)
    }

    private val universalAdapter: LeanbackUniversalAdapter?
        get() = adapter as? LeanbackUniversalAdapter

    init {
        descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
        itemAnimator = null
        layoutManager?.isItemPrefetchEnabled = true
        setHasFixedSize(true)
        setItemViewCacheSize(8)
        setSmoothScrollSpeedFactor(HorizontalHoldGlideMath.HORIZONTAL_STEP_SMOOTH_SCROLL_SPEED_FACTOR)

        addOnChildAttachStateChangeListener(object : OnChildAttachStateChangeListener {
            override fun onChildViewAttachedToWindow(view: View) {}
            override fun onChildViewDetachedFromWindow(view: View) {
                collapseTransitionHelper.onChildDetached(view)
                if (glidingHighlightHolder?.itemView === view) {
                    clearGlidingHighlight()
                }
            }
        })

        addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrollStateChanged(recyclerView: RecyclerView, newState: Int) {
                if (newState != RecyclerView.SCROLL_STATE_IDLE) {
                    syncHorizontalScrollSignal(true)
                    return
                }
                if (horizontalGlideController.isGliding) {
                    return
                }
                isHoldingHorizontalKey = false
                pendingTargetPosition = RecyclerView.NO_POSITION
                syncHorizontalScrollSignal(false)
                notifyHorizontalHoldChanged(false)
                flushDeferredLayoutAfterGlide()
                universalAdapter?.flushPendingFocusedItem()
                universalAdapter?.onScrollSettled()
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
                val hasPending = pendingTargetPosition != RecyclerView.NO_POSITION
                val isIntermediateWhilePending = hasPending && position != pendingTargetPosition
                // Keep pendingTargetPosition intact until the target ViewHolder is actually laid out
                if (position == pendingTargetPosition && child != null) {
                    pendingTargetPosition = RecyclerView.NO_POSITION
                }
                if (position == 0) {
                    arrivalAt0Time = SystemClock.uptimeMillis()
                } else {
                    arrivedAt0FromEnd = true
                    hasReleasedKeyAfterArrivingAt0 = false
                }

                restoredPosition = position

                val hasGridFocus = (hasFocus() || isFocused || (parent as? View)?.hasFocus() == true ||
                    isHoldingHorizontalKey || hasPending) && mayTakeFocus()
                if (child != null && hasGridFocus) {
                    if (!isIntermediateWhilePending && !child.itemView.hasFocus()) {
                        child.itemView.requestFocus()
                    }
                    (child as? LeanbackBaseViewHolder)?.updateFocusVisual(true)
                    universalAdapter?.onFocusedPositionChanged(context, position)
                } else if (hasGridFocus) {
                    universalAdapter?.onFocusedPositionChanged(context, position)
                }

                val totalCount = universalAdapter?.itemCount ?: 0
                if (position >= totalCount - 5 && totalCount > 0) {
                    post {
                        universalAdapter?.requestLoadMore()
                    }
                }
            }
        })
    }

    private var clearFocusDepth: Int = 0

    override fun getRootView(): View = this

    override fun clearFocus() {
        clearFocusDepth++
        try {
            super.clearFocus()
        } finally {
            clearFocusDepth--
        }
    }

    fun ensureTargetChildFocused(targetPos: Int, direction: Int, retryCount: Int = 0) {
        if (!isAttachedToWindow || !mayTakeFocus()) return
        // Abort stale retry if the user already moved to a newer horizontal target
        val activeTarget = if (pendingTargetPosition != RecyclerView.NO_POSITION) {
            pendingTargetPosition
        } else {
            selectedPosition
        }
        if (activeTarget != RecyclerView.NO_POSITION && activeTarget != targetPos) return

        val vh = findViewHolderForAdapterPosition(targetPos)
        if (vh != null) {
            if (!vh.itemView.hasFocus()) {
                vh.itemView.requestFocus(direction)
            }
            (vh as? LeanbackBaseViewHolder)?.updateFocusVisual(true)
        } else if (retryCount < 10) {
            post {
                if (isAttachedToWindow && mayTakeFocus()) {
                    ensureTargetChildFocused(targetPos, direction, retryCount + 1)
                }
            }
        }
    }

    private val isBusyLayout: Boolean
        get() = isComputingLayout || isInLayout || !isAttachedToWindow

    override fun requestFocus(direction: Int, previouslyFocusedRect: Rect?): Boolean {
        if (clearFocusDepth > 0) return false
        if (horizontalGlideController.isGliding) {
            return super.requestFocus(direction, previouslyFocusedRect)
        }
        if (configuredFocusEnabled == false || !isFocusable || canTakeFocus?.invoke() == false) {
            return false
        }
        isNavigatingToSidebar = false
        isNavigatingOutOfRow = false
        descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
        if (!mayTakeFocus()) return false
        if (isBusyLayout) {
            post { if (mayTakeFocus()) requestFocus(direction, previouslyFocusedRect) }
            return false
        }
        val total = universalAdapter?.itemCount ?: 0
        val targetPos = if (pendingTargetPosition != RecyclerView.NO_POSITION) {
            pendingTargetPosition
        } else if (total > 0 && restoredPosition in 0 until total) {
            restoredPosition
        } else {
            selectedPosition.coerceAtLeast(0)
        }
        val vh = findViewHolderForAdapterPosition(targetPos)
        if (vh != null) {
            val focused = vh.itemView.requestFocus(direction)
            if (focused) {
                (vh as? LeanbackBaseViewHolder)?.updateFocusVisual(true)
                return true
            }
        }
        descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
        isFocusable = true
        isFocusableInTouchMode = true
        val result = super.requestFocus(direction, previouslyFocusedRect)
        descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS

        setSelectedPosition(targetPos)
        ensureTargetChildFocused(targetPos, direction)
        post {
            if (isAttachedToWindow && mayTakeFocus()) {
                ensureTargetChildFocused(targetPos, direction)
            }
        }
        return result
    }

    override fun requestChildFocus(child: View?, focused: View?) {
        if (isBusyLayout) {
            post {
                if (!isAttachedToWindow || child == null || !isChildOfThis(child)) {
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
    }

    override fun clearChildFocus(child: View?) {
        val deliberateRowChange = isNavigatingToSidebar || isNavigatingOutOfRow || canTakeFocus?.invoke() == false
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
            (hasPendingHorizontalNavigation || universalAdapter?.isSubmittingItems == true || isComputingLayout || isInLayout)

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

    override fun focusSearch(focused: View?, direction: Int): View? {
        if (isBusyLayout) {
            return focused ?: findFocus() ?: this
        }
        if (direction == View.FOCUS_DOWN || direction == View.FOCUS_UP) {
            return (parent as? ViewGroup)?.focusSearch(focused, direction)
        }
        val total = universalAdapter?.itemCount ?: 0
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
        if (result == null || result === this || !isChildOfThis(result)) {
            return focused?.takeIf { isChildOfThis(it) }
                ?: findFocus()?.takeIf { isChildOfThis(it) }
                ?: findViewHolderForAdapterPosition(currentPos)?.itemView
                ?: this
        }
        return result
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
            android.util.Log.e("InteropHorizontalGridView", "Layout error in row", e)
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
        if (!animationsEnabled) {
            return super.requestChildRectangleOnScreen(child, rect, true)
        }
        return super.requestChildRectangleOnScreen(child, rect, immediate)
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
        if (!gainFocus) {
            if (isParkingFocusForGlide) return
            cancelDeferredSmoothSelection()
            val wasHolding = isHoldingHorizontalKey || horizontalGlideController.isGliding
            abortHorizontalHoldGlide(restoreDescendantFocus = mayTakeFocus())
            isHoldingHorizontalKey = false
            pendingTargetPosition = RecyclerView.NO_POSITION
            if (wasHolding) {
                universalAdapter?.flushPendingFocusedItem()
            }
        } else {
            if (horizontalGlideController.isGliding) {
                return
            }
            isNavigatingOutOfRow = false
            if (selectedPosition <= 0) {
                hasReleasedKeyAfterArrivingAt0 = true
                arrivedAt0FromEnd = false
            }
            if (findFocus() === this) {
                val targetPos = selectedPosition.coerceAtLeast(0)
                val vh = findViewHolderForAdapterPosition(targetPos)
                if (vh != null) {
                    vh.itemView.requestFocus()
                    (vh as? LeanbackBaseViewHolder)?.updateFocusVisual(true)
                } else {
                    post {
                        if (isAttachedToWindow && findFocus() === this) {
                            val deferredVh = findViewHolderForAdapterPosition(targetPos)
                            deferredVh?.itemView?.requestFocus()
                            (deferredVh as? LeanbackBaseViewHolder)?.updateFocusVisual(true)
                        }
                    }
                }
            }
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
                    if (isNavigatingToSidebar) {
                        isNavigatingToSidebar = false
                        if (configuredFocusEnabled != false && isFocusable) {
                            descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
                        }
                        return true
                    }
                    if (!canReclaimFocus()) {
                        universalAdapter?.flushPendingFocusedItem()
                        return true
                    }
                    // Keep pendingTargetPosition intact until the FLIP collapse pre-draw
                    // dispatches setSelectedPositionSmooth on the normalized grid layout.
                    if (collapseTransitionHelper.isAwaitingLayout) {
                        return true
                    }
                    val total = universalAdapter?.itemCount ?: 0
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

                    // Never call stopScroll() — let Leanback settle smoothly onto the keyline
                    if (selectedPosition != target && total > 0) {
                        if (animationsEnabled) {
                            setSelectedPositionSmooth(target)
                        } else {
                            setSelectedPosition(target)
                        }
                    }

                    val vh = findViewHolderForAdapterPosition(target)
                    if (vh != null) {
                        if (!vh.itemView.hasFocus()) {
                            vh.itemView.requestFocus()
                        }
                        (vh as? LeanbackBaseViewHolder)?.updateFocusVisual(true)
                    } else if (scrollState == RecyclerView.SCROLL_STATE_IDLE) {
                        ensureTargetChildFocused(
                            target,
                            if (event.keyCode == KeyEvent.KEYCODE_DPAD_LEFT) View.FOCUS_LEFT else View.FOCUS_RIGHT
                        )
                    }
                    universalAdapter?.flushPendingFocusedItem()
                    if (scrollState == RecyclerView.SCROLL_STATE_IDLE) {
                        universalAdapter?.onScrollSettled()
                    }
                    return true
                }
            }
        }

        if (event.action == KeyEvent.ACTION_DOWN) {
            val now = SystemClock.uptimeMillis()
            val adapterRef = universalAdapter
            val focusedChild = findFocus()
            val holder = if (focusedChild != null) findContainingViewHolder(focusedChild) else null
            val resolvedHolderPos = holder?.bindingAdapterPosition?.takeIf { it != RecyclerView.NO_POSITION }
            val resolvedSelectedPos = selectedPosition.takeIf { it != RecyclerView.NO_POSITION }
            val anchorPos = if (scrollState == RecyclerView.SCROLL_STATE_IDLE) {
                resolvedHolderPos ?: resolvedSelectedPos ?: 0
            } else {
                resolvedSelectedPos ?: resolvedHolderPos ?: 0
            }
            val actualPos = if (pendingTargetPosition != RecyclerView.NO_POSITION) {
                pendingTargetPosition
            } else {
                anchorPos
            }
            val total = adapterRef?.itemCount ?: 0
            val expandedOrAnimatingHolder = adapterRef?.findExpandedOrAnimatingHolder()
            val hasExpandedOrAnimating = expandedOrAnimatingHolder != null

            fun dispatchHorizontalMove(target: Int, focusDir: Int) {
                pendingTargetPosition = target
                val useFlipTransition = LeanbackCardExpandSpec.shouldUseNavigationCollapseTransition(
                    currentPos = actualPos,
                    targetPos = target,
                    hasExpandedOrAnimatingCard = hasExpandedOrAnimating,
                    repeatCount = event.repeatCount,
                    animationsEnabled = animationsEnabled
                )
                if (useFlipTransition) {
                    collapseTransitionHelper.runNavigationCollapseTransition(
                        expandedItemView = expandedOrAnimatingHolder?.itemView,
                        animated = true,
                        collapseLayoutAction = {
                            adapterRef?.collapseExpandedCardImmediate()
                            onBackdropInteraction?.invoke()
                        },
                        onLayoutReady = {
                            if (!isAttachedToWindow || !mayTakeFocus()) return@runNavigationCollapseTransition
                            val itemCount = universalAdapter?.itemCount ?: 0
                            if (itemCount <= 0) return@runNavigationCollapseTransition
                            val resolvedTarget = pendingTargetPosition
                                .takeIf { it in 0 until itemCount }
                                ?: target.coerceIn(0, itemCount - 1)
                            setSelectedPositionSmooth(resolvedTarget)
                            if (!isHoldingHorizontalKey) {
                                val nextVh = findViewHolderForAdapterPosition(resolvedTarget)
                                if (nextVh != null) {
                                    if (!nextVh.itemView.hasFocus()) {
                                        nextVh.itemView.requestFocus(focusDir)
                                    }
                                } else {
                                    ensureTargetChildFocused(resolvedTarget, focusDir)
                                }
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
                    setSelectedPosition(target)
                    if (nextVh != null) {
                        nextVh.itemView.requestFocus(focusDir)
                    } else {
                        ensureTargetChildFocused(target, focusDir)
                    }
                    return
                }
                dispatchSmoothSelection(target)
                if (!isHoldingHorizontalKey) {
                    val nextVh = findViewHolderForAdapterPosition(target)
                    if (nextVh != null) {
                        if (!nextVh.itemView.hasFocus()) {
                            nextVh.itemView.requestFocus(focusDir)
                        }
                    } else {
                        ensureTargetChildFocused(target, focusDir)
                    }
                }
            }

            when (event.keyCode) {
                towardStartKey -> {
                    if (horizontalGlideController.isGliding) {
                        startOrRefreshHorizontalHoldGlide(-1, now, hasExpandedOrAnimating, adapterRef)
                        return true
                    }
                    if (actualPos <= 0 || total <= 0) {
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
                        syncHorizontalScrollSignal(true)
                        collapseTransitionHelper.cancel(resetTranslations = true)
                        if (now - lastHorizontalKeyTime < HORIZONTAL_REPEAT_INTERVAL_MS) {
                            return true
                        }
                    } else {
                        isHoldingHorizontalKey = false
                    }
                    lastHorizontalKeyTime = now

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
                    if (horizontalGlideController.isGliding) {
                        startOrRefreshHorizontalHoldGlide(1, now, hasExpandedOrAnimating, adapterRef)
                        return true
                    }
                    if (total <= 0 || actualPos >= total - 1) {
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
                        if (event.repeatCount == 0 && onNavigateRightOnLastItem?.invoke() == true) {
                            isHoldingHorizontalKey = false
                            pendingTargetPosition = RecyclerView.NO_POSITION
                            return true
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
                        syncHorizontalScrollSignal(true)
                        collapseTransitionHelper.cancel(resetTranslations = true)
                        if (now - lastHorizontalKeyTime < HORIZONTAL_REPEAT_INTERVAL_MS) {
                            return true
                        }
                    } else {
                        isHoldingHorizontalKey = false
                    }
                    lastHorizontalKeyTime = now

                    val isScrolling = scrollState != RecyclerView.SCROLL_STATE_IDLE
                    val target = computeNextHorizontalTargetPosition(
                        anchorPos = anchorPos,
                        pendingTargetPos = pendingTargetPosition,
                        step = 1,
                        totalCount = total,
                        isScrolling = isScrolling
                    )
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
                    val wasHolding = isHoldingHorizontalKey || horizontalGlideController.isGliding
                    abortHorizontalHoldGlide(restoreDescendantFocus = true)
                    isHoldingHorizontalKey = false
                    pendingTargetPosition = RecyclerView.NO_POSITION
                    if (wasHolding) {
                        adapterRef?.flushPendingFocusedItem()
                    }
                    if (event.repeatCount > 0) {
                        if (onVerticalHoldScroll?.invoke(1) == true) {
                            isNavigatingOutOfRow = true
                            return true
                        }
                        if (now - lastVerticalKeyTime < 115L) {
                            return true
                        }
                    } else {
                        onVerticalHoldRelease?.invoke()
                    }
                    lastVerticalKeyTime = now
                    if (onNavigateDown?.invoke() == true) {
                        isNavigatingOutOfRow = true
                        return true
                    }
                }
                KeyEvent.KEYCODE_DPAD_UP -> {
                    if (hasExpandedOrAnimating) {
                        collapseTransitionHelper.cancel(resetTranslations = true)
                        adapterRef.collapseExpandedCardImmediate()
                    }
                    if (event.repeatCount == 0 || hasExpandedOrAnimating) {
                        onBackdropInteraction?.invoke()
                    }
                    val wasHolding = isHoldingHorizontalKey || horizontalGlideController.isGliding
                    abortHorizontalHoldGlide(restoreDescendantFocus = true)
                    isHoldingHorizontalKey = false
                    pendingTargetPosition = RecyclerView.NO_POSITION
                    if (wasHolding) {
                        adapterRef?.flushPendingFocusedItem()
                    }
                    if (event.repeatCount > 0) {
                        if (onVerticalHoldScroll?.invoke(-1) == true) {
                            isNavigatingOutOfRow = true
                            return true
                        }
                        if (now - lastVerticalKeyTime < 115L) {
                            return true
                        }
                    } else {
                        onVerticalHoldRelease?.invoke()
                    }
                    lastVerticalKeyTime = now
                    if (onNavigateUp?.invoke() == true) {
                        isNavigatingOutOfRow = true
                        return true
                    }
                }
                KeyEvent.KEYCODE_BACK -> {
                    if (hasExpandedOrAnimating) {
                        collapseTransitionHelper.cancel(resetTranslations = true)
                        adapterRef.collapseExpandedCardImmediate()
                    }
                    onBackdropInteraction?.invoke()
                    val wasHolding = isHoldingHorizontalKey || horizontalGlideController.isGliding
                    abortHorizontalHoldGlide(restoreDescendantFocus = true)
                    isHoldingHorizontalKey = false
                    pendingTargetPosition = RecyclerView.NO_POSITION
                    if (wasHolding) {
                        adapterRef?.flushPendingFocusedItem()
                    }
                    if (onNavigateBack?.invoke() == true) return true
                }
                KeyEvent.KEYCODE_DPAD_CENTER,
                KeyEvent.KEYCODE_ENTER,
                KeyEvent.KEYCODE_NUMPAD_ENTER,
                KeyEvent.KEYCODE_MENU -> {
                    if (isHoldingHorizontalKey || horizontalGlideController.isGliding) {
                        abortHorizontalHoldGlide(restoreDescendantFocus = true)
                        isHoldingHorizontalKey = false
                        pendingTargetPosition = RecyclerView.NO_POSITION
                        universalAdapter?.flushPendingFocusedItem()
                    }
                }
            }
        }
        return super.dispatchKeyEvent(event)
    }

    private fun isChildOfThis(target: View): Boolean {
        var p = target.parent
        while (p != null) {
            if (p === this) return true
            p = p.parent
        }
        return false
    }
}
