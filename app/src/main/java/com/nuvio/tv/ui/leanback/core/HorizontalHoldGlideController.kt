package com.nuvio.tv.ui.leanback.core

import android.os.SystemClock
import android.view.View
import androidx.recyclerview.widget.RecyclerView
import kotlin.math.abs

/**
 * Pure frame-pacing math and VSync-locked continuous pixel glide controller for Leanback
 * horizontal poster rows ([ModernInteropHorizontalGridView] and [InteropHorizontalGridView]).
 *
 * Replaces discrete key-repeat `setSelectedPositionSmooth` ticks during D-pad hold (which alias
 * against Android's ~50ms key-repeat clock and fall into Leanback's asymmetric 85ms decelerating
 * `GridLinearSmoothScroller` on offscreen LEFT targets) with a constant-velocity `postOnAnimation`
 * `scrollBy(stepPx, 0)` loop, landing smoothly onto the momentum-biased keyline card on release.
 */
internal object HorizontalHoldGlideMath {
    /** Target time to traverse one full card + spacing step (~7.7 cards/sec, Option 1A). */
    const val MS_PER_CARD_STEP = 130f

    /** Maximum frame delta clamp (~3 frames at 60Hz) to prevent teleportation after a long frame. */
    const val MAX_FRAME_DT_SEC = 0.048f

    /**
     * Idle heartbeat window before auto-landing if `ACTION_UP` is ever dropped.
     * Long enough (>4 Android 50ms repeat cycles) to absorb Bluetooth remote jitter cleanly.
     */
    const val HOLD_IDLE_TIMEOUT_MS = 260L

    /**
     * Forward momentum landing threshold: once the current keyline card has travelled more than
     * 35% past the keyline in the glide direction, release snaps forward onto the incoming card
     * rather than pulling backward against the user's eye.
     */
    const val MOMENTUM_FORWARD_BIAS_FRACTION = 0.35f

    /** Speed factor for single-tap (`repeatCount == 0`) offscreen LEFT steps so they match RIGHT. */
    const val HORIZONTAL_STEP_SMOOTH_SCROLL_SPEED_FACTOR = 1.6f

    data class GlideStepResult(
        val stepPx: Int,
        val newRemainder: Float
    )

    data class VisibleCardSlot(
        val adapterPosition: Int,
        val leadingOffsetPx: Int,
        val widthPx: Int
    )

    fun computeVelocityPxPerSec(cardStepPx: Int, msPerCardStep: Float = MS_PER_CARD_STEP): Float {
        val safeStep = cardStepPx.coerceAtLeast(1)
        val safeMs = msPerCardStep.coerceAtLeast(16f)
        return safeStep * (1000f / safeMs)
    }

    /**
     * Accumulates fractional pixels across frames so 60Hz/90Hz/120Hz displays glide smoothly
     * without integer truncation jitter.
     *
     * @param scrollDxSign `+1` to scroll right-to-left (`dx > 0`), `-1` to scroll left-to-right (`dx < 0`).
     */
    fun computeGlideStepPx(
        dtSec: Float,
        velocityPxPerSec: Float,
        scrollDxSign: Int,
        remainderPx: Float
    ): GlideStepResult {
        if (scrollDxSign == 0 || velocityPxPerSec <= 0f || dtSec <= 0f) {
            return GlideStepResult(stepPx = 0, newRemainder = remainderPx)
        }
        val clampedDt = dtSec.coerceIn(0f, MAX_FRAME_DT_SEC)
        val total = remainderPx + scrollDxSign * velocityPxPerSec * clampedDt
        val stepPx = total.toInt()
        return GlideStepResult(
            stepPx = stepPx,
            newRemainder = total - stepPx
        )
    }

    /**
     * Computes a child's signed distance from the leading keyline along the adapter-index
     * progression axis:
     * - `0`: aligned squarely on the leading keyline
     * - `< 0`: already moved behind the leading keyline (toward index 0)
     * - `> 0`: ahead of the leading keyline (toward `itemCount - 1`)
     */
    fun computeLeadingOffsetPx(
        childLeft: Int,
        childRight: Int,
        parentWidth: Int,
        paddingLeft: Int,
        paddingRight: Int,
        isRtl: Boolean
    ): Int = if (isRtl) {
        (parentWidth - paddingRight) - childRight
    } else {
        childLeft - paddingLeft
    }

    /**
     * Computes the exact raw `dx` to pass to `RecyclerView.scrollBy(dx, 0)` / `smoothScrollBy(dx, 0)`
     * so [childLeft]/[childRight] aligns cleanly to the leading keyline in both LTR and RTL.
     */
    fun computeRemainingKeylineScrollDx(
        childLeft: Int,
        childRight: Int,
        parentWidth: Int,
        paddingLeft: Int,
        paddingRight: Int,
        isRtl: Boolean
    ): Int = if (isRtl) {
        childRight - (parentWidth - paddingRight)
    } else {
        childLeft - paddingLeft
    }

    /**
     * Picks the best landing card from visible slots using momentum bias in [indexDirection]
     * (`+1` moving toward higher indices, `-1` moving toward index `0`).
     */
    fun resolveMomentumLandingIndex(
        slots: List<VisibleCardSlot>,
        cardStepPx: Int,
        indexDirection: Int,
        totalCount: Int,
        fallbackIndex: Int,
        forwardBiasFraction: Float = MOMENTUM_FORWARD_BIAS_FRACTION
    ): Int {
        if (totalCount <= 0) return 0
        if (slots.isEmpty()) return fallbackIndex.coerceIn(0, totalCount - 1)
        val safeStep = cardStepPx.coerceAtLeast(1).toFloat()
        val biasOffsetPx = indexDirection * (0.5f - forwardBiasFraction.coerceIn(0f, 0.5f)) * safeStep

        var bestPos = slots[0].adapterPosition
        var bestDist = abs(slots[0].leadingOffsetPx - biasOffsetPx)
        for (i in 1 until slots.size) {
            val slot = slots[i]
            val dist = abs(slot.leadingOffsetPx - biasOffsetPx)
            val isTieBetter = abs(dist - bestDist) < 0.5f && (
                (indexDirection > 0 && slot.adapterPosition > bestPos) ||
                    (indexDirection < 0 && slot.adapterPosition < bestPos)
                )
            if (dist < bestDist - 0.5f || isTieBetter) {
                bestDist = dist
                bestPos = slot.adapterPosition
            }
        }
        return bestPos.coerceIn(0, totalCount - 1)
    }

    /**
     * Picks the card whose center is closest to the leading keyline (zero bias), used to keep
     * Classic Home's lightweight hold border tracking the card currently passing the leading slot.
     */
    fun resolveKeylineIndex(
        slots: List<VisibleCardSlot>,
        totalCount: Int,
        fallbackIndex: Int
    ): Int {
        if (totalCount <= 0) return 0
        if (slots.isEmpty()) return fallbackIndex.coerceIn(0, totalCount - 1)
        var bestPos = slots[0].adapterPosition
        var bestDist = abs(slots[0].leadingOffsetPx)
        for (i in 1 until slots.size) {
            val slot = slots[i]
            val dist = abs(slot.leadingOffsetPx)
            if (dist < bestDist) {
                bestDist = dist
                bestPos = slot.adapterPosition
            }
        }
        return bestPos.coerceIn(0, totalCount - 1)
    }
}

/**
 * Stateful VSync-locked continuous glide driver attached to a single horizontal [RecyclerView].
 * Allocates zero objects per frame during active glide.
 */
internal class HorizontalHoldGlideController(
    private val recyclerView: RecyclerView,
    private val itemCountProvider: () -> Int,
    private val cardStepPxProvider: () -> Int,
    private val onGlideFrame: (indexDirection: Int, edgeReached: Boolean) -> Unit,
    private val onHeartbeatTimeout: (lastDirection: Int) -> Unit,
    private val onGlidingChanged: (Boolean) -> Unit = {}
) {
    var isGliding: Boolean = false
        private set

    /** `+1` when moving toward higher adapter indices (`0 -> N`), `-1` toward `0`. */
    var indexDirection: Int = 0
        private set

    private var lastFrameNanos: Long = 0L
    private var lastHeartbeatUptimeMs: Long = 0L
    private var remainderPx: Float = 0f
    private var frameScheduled: Boolean = false
    private val reusableSlots = ArrayList<HorizontalHoldGlideMath.VisibleCardSlot>(12)

    private val frameRunnable = object : Runnable {
        override fun run() {
            frameScheduled = false
            if (!isGliding || !recyclerView.isAttachedToWindow) {
                stop()
                return
            }
            val nowUptimeMs = SystemClock.uptimeMillis()
            if (nowUptimeMs - lastHeartbeatUptimeMs >= HorizontalHoldGlideMath.HOLD_IDLE_TIMEOUT_MS) {
                val lastDir = indexDirection
                stop()
                onHeartbeatTimeout(lastDir)
                return
            }

            val nowNanos = System.nanoTime()
            val dtSec = if (lastFrameNanos == 0L) {
                1f / 60f
            } else {
                (nowNanos - lastFrameNanos) / 1_000_000_000f
            }
            lastFrameNanos = nowNanos

            val isRtl = recyclerView.layoutDirection == View.LAYOUT_DIRECTION_RTL
            val scrollDxSign = if (isRtl) -indexDirection else indexDirection
            val velocityPxPerSec = HorizontalHoldGlideMath.computeVelocityPxPerSec(resolveCardStepPx())
            val result = HorizontalHoldGlideMath.computeGlideStepPx(
                dtSec = dtSec,
                velocityPxPerSec = velocityPxPerSec,
                scrollDxSign = scrollDxSign,
                remainderPx = remainderPx
            )
            remainderPx = result.newRemainder

            var edgeReached = false
            if (result.stepPx != 0) {
                val anchorChild = recyclerView.getChildAt(0)
                val anchorLeftBefore = anchorChild?.left ?: 0
                recyclerView.scrollBy(result.stepPx, 0)
                val moved = recyclerView.getChildAt(0) !== anchorChild ||
                    (anchorChild != null && anchorChild.left != anchorLeftBefore)
                if (!moved) {
                    edgeReached = true
                }
            }

            val dir = indexDirection
            if (edgeReached) {
                stop()
            }
            onGlideFrame(dir, edgeReached)

            if (isGliding && !edgeReached) {
                scheduleNextFrame()
            }
        }
    }

    fun startOrRefresh(newIndexDirection: Int, nowUptimeMs: Long = SystemClock.uptimeMillis()): Boolean {
        if (newIndexDirection == 0) return false
        lastHeartbeatUptimeMs = nowUptimeMs
        if (isGliding) {
            if (indexDirection != newIndexDirection) {
                indexDirection = newIndexDirection
                remainderPx = 0f
            }
            if (!frameScheduled) {
                scheduleNextFrame()
            }
            return false
        }
        isGliding = true
        onGlidingChanged(true)
        indexDirection = newIndexDirection
        lastFrameNanos = 0L
        remainderPx = 0f
        scheduleNextFrame()
        return true
    }

    fun stop(): Int {
        val wasGliding = isGliding
        val lastDir = indexDirection
        isGliding = false
        indexDirection = 0
        lastFrameNanos = 0L
        remainderPx = 0f
        if (frameScheduled) {
            recyclerView.removeCallbacks(frameRunnable)
            frameScheduled = false
        }
        if (wasGliding) {
            onGlidingChanged(false)
        }
        return lastDir
    }

    fun resolveCardStepPx(): Int {
        val provided = cardStepPxProvider()
        if (provided > 0) return provided
        val count = recyclerView.childCount
        if (count >= 2) {
            val c0 = recyclerView.getChildAt(0)
            val c1 = recyclerView.getChildAt(1)
            if (c0 != null && c1 != null) {
                val p0 = recyclerView.getChildAdapterPosition(c0)
                val p1 = recyclerView.getChildAdapterPosition(c1)
                if (p0 != RecyclerView.NO_POSITION && p1 != RecyclerView.NO_POSITION && abs(p1 - p0) == 1) {
                    val delta = abs(c1.left - c0.left)
                    if (delta > 0) return delta
                }
            }
        }
        return 1
    }

    fun collectVisibleSlots(): List<HorizontalHoldGlideMath.VisibleCardSlot> {
        reusableSlots.clear()
        val isRtl = recyclerView.layoutDirection == View.LAYOUT_DIRECTION_RTL
        val parentWidth = recyclerView.width
        val padLeft = recyclerView.paddingLeft
        val padRight = recyclerView.paddingRight
        for (i in 0 until recyclerView.childCount) {
            val child = recyclerView.getChildAt(i) ?: continue
            val pos = recyclerView.getChildAdapterPosition(child)
            if (pos == RecyclerView.NO_POSITION) continue
            val leadingOffset = HorizontalHoldGlideMath.computeLeadingOffsetPx(
                childLeft = child.left,
                childRight = child.right,
                parentWidth = parentWidth,
                paddingLeft = padLeft,
                paddingRight = padRight,
                isRtl = isRtl
            )
            reusableSlots.add(
                HorizontalHoldGlideMath.VisibleCardSlot(
                    adapterPosition = pos,
                    leadingOffsetPx = leadingOffset,
                    widthPx = child.width.coerceAtLeast(1)
                )
            )
        }
        return reusableSlots
    }

    fun resolveLandingIndex(direction: Int, fallbackIndex: Int): Int {
        val total = itemCountProvider()
        val slots = collectVisibleSlots()
        return HorizontalHoldGlideMath.resolveMomentumLandingIndex(
            slots = slots,
            cardStepPx = resolveCardStepPx(),
            indexDirection = direction,
            totalCount = total,
            fallbackIndex = fallbackIndex
        )
    }

    fun resolveCurrentKeylineIndex(fallbackIndex: Int): Int {
        val total = itemCountProvider()
        if (total <= 0) return 0
        val count = recyclerView.childCount
        if (count == 0) return fallbackIndex.coerceIn(0, total - 1)
        val isRtl = recyclerView.layoutDirection == View.LAYOUT_DIRECTION_RTL
        val parentWidth = recyclerView.width
        val padLeft = recyclerView.paddingLeft
        val padRight = recyclerView.paddingRight
        var bestPos = RecyclerView.NO_POSITION
        var bestDist = Int.MAX_VALUE
        for (i in 0 until count) {
            val child = recyclerView.getChildAt(i) ?: continue
            val pos = recyclerView.getChildAdapterPosition(child)
            if (pos == RecyclerView.NO_POSITION) continue
            val dist = abs(
                HorizontalHoldGlideMath.computeLeadingOffsetPx(
                    childLeft = child.left,
                    childRight = child.right,
                    parentWidth = parentWidth,
                    paddingLeft = padLeft,
                    paddingRight = padRight,
                    isRtl = isRtl
                )
            )
            if (dist < bestDist) {
                bestDist = dist
                bestPos = pos
            }
        }
        return if (bestPos != RecyclerView.NO_POSITION) {
            bestPos.coerceIn(0, total - 1)
        } else {
            fallbackIndex.coerceIn(0, total - 1)
        }
    }

    fun resolveMaxVisibleAdapterPosition(): Int {
        var maxPos = RecyclerView.NO_POSITION
        for (i in 0 until recyclerView.childCount) {
            val child = recyclerView.getChildAt(i) ?: continue
            val pos = recyclerView.getChildAdapterPosition(child)
            if (pos > maxPos) maxPos = pos
        }
        return maxPos
    }

    private fun scheduleNextFrame() {
        if (frameScheduled || !recyclerView.isAttachedToWindow) return
        frameScheduled = true
        recyclerView.postOnAnimation(frameRunnable)
    }
}
