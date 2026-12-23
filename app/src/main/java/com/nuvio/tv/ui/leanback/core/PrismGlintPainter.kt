package com.nuvio.tv.ui.leanback.core

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.Shader
import android.os.SystemClock
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Pure Canvas, zero-allocation renderer for Nuvio Arc's Prism Glint focus ring
 * (`ObsidianPrismRing`):
 * - Outer dark contrast groove (`#000000`, alpha 0.52, 3.6dp)
 * - 3 diagonally lit cut-edge hairlines (cool `#84B6FF` outside, white core, warm `#FFBA74` inside)
 * - 2 sweeping chromatic glints that split proportionally into blue (`#468CFF`) and amber
 *   (`#FF963C`) using `PorterDuff.Mode.ADD` and translated `RadialGradient` matrices.
 *
 * Geometry and shaders are rebuilt only when bounds, corner radius, shape, density, offset, or
 * rich flag change; per-frame [draw] and [drawAtPhase] allocate nothing, copy no paths, and never
 * call `canvas.save()`. Because no `BlurMaskFilter` is used, View hosts render with hardware
 * acceleration (no `LAYER_TYPE_SOFTWARE` buffer).
 */
class PrismGlintPainter {

    private val darkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Color.BLACK
    }

    private val linePaints = Array(LINE_COUNT) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
        }
    }

    private val spotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        xfermode = PorterDuffXfermode(PorterDuff.Mode.ADD)
    }

    private val linePaths = Array(LINE_COUNT) { Path() }
    private val glintPaths = Array(GLINT_PATH_COUNT) { Path() }
    private val placed = Array(SPOT_COUNT) { Matrix() }
    private val point = FloatArray(2)
    private val spotWidths = FloatArray(SPOT_KIND_COUNT)
    private var spots: Array<RadialGradient>? = null
    private var perimeter: Perimeter? = null
    private var split: Float = 0f

    private var cachedLeft: Float = Float.NaN
    private var cachedTop: Float = Float.NaN
    private var cachedRight: Float = Float.NaN
    private var cachedBottom: Float = Float.NaN
    private var cachedCornerRadiusPx: Float = Float.NaN
    private var cachedIsOval: Boolean = false
    private var cachedDensity: Float = Float.NaN
    private var cachedOffsetDp: Float = Float.NaN
    private var cachedRich: Boolean = true

    /** Updates cached geometry and shaders only when any input parameter changes. */
    fun updateGeometry(
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        cornerRadiusPx: Float,
        isOval: Boolean,
        density: Float,
        offsetDp: Float = DEFAULT_OFFSET_DP,
        rich: Boolean = true
    ) {
        val width = right - left
        val height = bottom - top
        if (width <= 0f || height <= 0f || density <= 0f) return
        if (cachedLeft == left &&
            cachedTop == top &&
            cachedRight == right &&
            cachedBottom == bottom &&
            cachedCornerRadiusPx == cornerRadiusPx &&
            cachedIsOval == isOval &&
            cachedDensity == density &&
            cachedOffsetDp == offsetDp &&
            cachedRich == rich &&
            spots != null
        ) {
            return
        }

        cachedLeft = left
        cachedTop = top
        cachedRight = right
        cachedBottom = bottom
        cachedCornerRadiusPx = cornerRadiusPx
        cachedIsOval = isOval
        cachedDensity = density
        cachedOffsetDp = offsetDp
        cachedRich = rich

        val offsetPx = offsetDp * density
        val ringLeft = left - offsetPx
        val ringTop = top - offsetPx
        val ringRight = right + offsetPx
        val ringBottom = bottom + offsetPx
        val ringRadius = (cornerRadiusPx + offsetPx).coerceAtLeast(0f)

        darkPaint.strokeWidth = DARK_STROKE_DP * density

        for (i in 0 until LINE_COUNT) {
            val expand = offsetPx + LINE_OFFSETS_DP[i] * density
            buildShapePath(
                target = linePaths[i],
                left = left - expand,
                top = top - expand,
                right = right + expand,
                bottom = bottom + expand,
                radius = (cornerRadiusPx + expand).coerceAtLeast(0f),
                isOval = isOval
            )
            linePaints[i].strokeWidth = LINE_WIDTHS_DP[i] * density
            linePaints[i].shader = createLitShader(
                left = ringLeft,
                top = ringTop,
                right = ringRight,
                bottom = ringBottom,
                rgb = LINE_COLORS_RGB[i],
                nearAlpha = LINE_NEAR_ALPHAS[i],
                farAlpha = LINE_FAR_ALPHAS[i]
            )
        }

        for (i in 0 until GLINT_PATH_COUNT) {
            val expand = offsetPx + GLINT_OFFSETS_DP[i] * density
            buildShapePath(
                target = glintPaths[i],
                left = left - expand,
                top = top - expand,
                right = right + expand,
                bottom = bottom + expand,
                radius = (cornerRadiusPx + expand).coerceAtLeast(0f),
                isOval = isOval
            )
        }

        val radiusPx = glintRadius(width, height, density)
        val newPerimeter = Perimeter(ringLeft, ringTop, ringRight, ringBottom, ringRadius, isOval)
        perimeter = newPerimeter
        val splitPx = chromaSplitPx(radiusPx, density)
        split = splitPx / max(1f, newPerimeter.length)

        spots = Array(SPOT_COUNT) { index ->
            when (index % SPOT_KIND_COUNT) {
                0 -> createSpotShader(radiusPx * CHROMA_RADIUS_FACTOR, BLUE_SPOT_RGB)
                1 -> createSpotShader(radiusPx * CHROMA_RADIUS_FACTOR, AMBER_SPOT_RGB)
                2 -> createSpotShader(radiusPx * HALO_RADIUS_FACTOR, WHITE_RGB)
                else -> createSpotShader(radiusPx * CORE_SPOT_RADIUS_FACTOR, WHITE_RGB)
            }
        }
        spotWidths[0] = CHROMA_STROKE_DP * density
        spotWidths[1] = CHROMA_STROKE_DP * density
        spotWidths[2] = HALO_STROKE_DP * density
        spotWidths[3] = CORE_SPOT_STROKE_DP * density
    }

    private var morphLeft: Float = Float.NaN
    private var morphTop: Float = Float.NaN
    private var morphRight: Float = Float.NaN
    private var morphBottom: Float = Float.NaN
    private var morphRadius: Float = Float.NaN
    private var morphDensity: Float = Float.NaN
    private val morphLinePaths = Array(LINE_COUNT) { Path() }
    private val morphLinePaints = Array(LINE_COUNT) { i ->
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = argb(MORPH_LINE_ALPHAS[i], LINE_COLORS_RGB[i])
        }
    }

    private fun drawStaticHairlines(canvas: Canvas, fade: Float) {
        if (fade <= 0f || spots == null) return
        darkPaint.alpha = (DARK_ALPHA * fade * 255f).toInt().coerceIn(0, 255)
        canvas.drawPath(linePaths[1], darkPaint)
        val lineAlpha = (fade * 255f).toInt().coerceIn(0, 255)
        for (i in 0 until LINE_COUNT) {
            linePaints[i].alpha = lineAlpha
            canvas.drawPath(linePaths[i], linePaints[i])
        }
    }

    /**
     * Draws the 3-layer cut-glass edge (cool blue / white / warm amber + dark contrast groove)
     * for live morphing bounds without allocating any shaders or [Perimeter] arrays per frame.
     */
    fun drawMorphHairlines(
        canvas: Canvas,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        cornerRadiusPx: Float,
        density: Float,
        offsetDp: Float = DEFAULT_OFFSET_DP,
        fadeAlpha: Float = 1f
    ) {
        val fade = fadeAlpha.coerceIn(0f, 1f)
        if (fade <= 0f || right <= left || bottom <= top || density <= 0f) return
        if (morphLeft != left ||
            morphTop != top ||
            morphRight != right ||
            morphBottom != bottom ||
            morphRadius != cornerRadiusPx ||
            morphDensity != density
        ) {
            morphLeft = left
            morphTop = top
            morphRight = right
            morphBottom = bottom
            morphRadius = cornerRadiusPx
            morphDensity = density
            val offsetPx = offsetDp * density
            darkPaint.strokeWidth = DARK_STROKE_DP * density
            for (i in 0 until LINE_COUNT) {
                val expand = offsetPx + LINE_OFFSETS_DP[i] * density
                buildShapePath(
                    target = morphLinePaths[i],
                    left = left - expand,
                    top = top - expand,
                    right = right + expand,
                    bottom = bottom + expand,
                    radius = (cornerRadiusPx + expand).coerceAtLeast(0f),
                    isOval = false
                )
                morphLinePaints[i].strokeWidth = LINE_WIDTHS_DP[i] * density
            }
        }
        darkPaint.alpha = (DARK_ALPHA * fade * 255f).toInt().coerceIn(0, 255)
        canvas.drawPath(morphLinePaths[1], darkPaint)
        for (i in 0 until LINE_COUNT) {
            morphLinePaints[i].alpha = (MORPH_LINE_ALPHAS[i] * fade * 255f).toInt().coerceIn(0, 255)
            canvas.drawPath(morphLinePaths[i], morphLinePaints[i])
        }
    }

    /** Draws the full prism glint ring for an explicit perimeter [phase] (0..1, wraps seamlessly). */
    fun drawAtPhase(
        canvas: Canvas,
        phase: Float,
        flashMultiplier: Float = 1f,
        growMultiplier: Float = 1f,
        fadeAlpha: Float = 1f
    ) {
        val fade = fadeAlpha.coerceIn(0f, 1f)
        val activeSpots = spots ?: return
        val activePerimeter = perimeter ?: return
        if (fade <= 0f || activePerimeter.length <= 0f) return

        drawStaticHairlines(canvas, fade)

        for (g in 0 until GLINT_COUNT) {
            val u = phase + g * SECOND_GLINT_OFFSET
            val strength = flashMultiplier * (if (g == 0) 1f else SECOND_GLINT_STRENGTH) * fade
            val slot = g * SPOT_KIND_COUNT
            if (cachedRich) {
                drawSpot(canvas, activeSpots, activePerimeter, slot, 0, u - split, min(1f, strength), 1, 1f)
                drawSpot(canvas, activeSpots, activePerimeter, slot + 1, 1, u + split, min(1f, AMBER_STRENGTH * strength), 2, 1f)
                drawSpot(canvas, activeSpots, activePerimeter, slot + 2, 2, u, HALO_STRENGTH * strength, 0, growMultiplier)
            }
            drawSpot(canvas, activeSpots, activePerimeter, slot + 3, 3, u, min(1f, strength), 0, growMultiplier)
        }
    }

    /** Draws the full prism glint ring for the current arrival progress [arrived] (0..1). */
    fun draw(
        canvas: Canvas,
        arrived: Float,
        side: Int,
        startPhase: Float,
        fadeAlpha: Float = 1f
    ) {
        val activePerimeter = perimeter ?: return
        if (activePerimeter.length <= 0f) return
        val clampedArrived = arrived.coerceIn(0f, 1f)
        val basePhase = if (side != 0) {
            activePerimeter.sideMiddle(side) + side * TRAVEL * clampedArrived
        } else {
            phase(startPhase, clampedArrived)
        }
        drawAtPhase(
            canvas = canvas,
            phase = basePhase,
            flashMultiplier = flash(clampedArrived),
            growMultiplier = grow(clampedArrived),
            fadeAlpha = fadeAlpha
        )
    }

    /** Resolves the resting phase (0..1) corresponding to [side] and [startPhase] without jumping. */
    fun resolveRestingPhase(side: Int, startPhase: Float): Float {
        val activePerimeter = perimeter ?: return startPhase
        if (activePerimeter.length <= 0f || side == 0) return startPhase
        return activePerimeter.sideMiddle(side) + side * TRAVEL
    }

    private fun drawSpot(
        canvas: Canvas,
        activeSpots: Array<RadialGradient>,
        activePerimeter: Perimeter,
        slot: Int,
        kind: Int,
        u: Float,
        alpha: Float,
        pathIndex: Int,
        widen: Float
    ) {
        activePerimeter.at(u, point)
        val shader = activeSpots[slot]
        placed[slot].setTranslate(point[0], point[1])
        shader.setLocalMatrix(placed[slot])
        spotPaint.shader = shader
        spotPaint.strokeWidth = spotWidths[kind] * widen
        spotPaint.alpha = (alpha * 255f).toInt().coerceIn(0, 255)
        canvas.drawPath(glintPaths[pathIndex], spotPaint)
    }

    private fun buildShapePath(
        target: Path,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        radius: Float,
        isOval: Boolean
    ) {
        target.reset()
        if (right <= left || bottom <= top) return
        if (isOval) {
            target.addOval(left, top, right, bottom, Path.Direction.CW)
        } else if (radius > 0f) {
            val clamped = radius.coerceIn(0f, min(right - left, bottom - top) * 0.5f)
            target.addRoundRect(left, top, right, bottom, clamped, clamped, Path.Direction.CW)
        } else {
            target.addRect(left, top, right, bottom, Path.Direction.CW)
        }
    }

    private fun createLitShader(
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        rgb: Int,
        nearAlpha: Float,
        farAlpha: Float
    ): LinearGradient = LinearGradient(
        left,
        top,
        right,
        bottom,
        intArrayOf(
            argb(nearAlpha, rgb),
            argb((nearAlpha + farAlpha) * 0.5f, rgb),
            argb(farAlpha, rgb)
        ),
        floatArrayOf(0f, 0.5f, 1f),
        Shader.TileMode.CLAMP
    )

    private fun createSpotShader(radius: Float, rgb: Int): RadialGradient {
        val safeRadius = max(radius, 1f)
        return RadialGradient(
            0f,
            0f,
            safeRadius,
            intArrayOf(argb(1f, rgb), argb(0.95f, rgb), argb(0.35f, rgb), argb(0f, rgb)),
            floatArrayOf(0f, 0.16f, 0.5f, 1f),
            Shader.TileMode.CLAMP
        )
    }

    private fun argb(alpha: Float, rgb: Int): Int =
        ((alpha.coerceIn(0f, 1f) * 255f).toInt() shl 24) or rgb

    /** Points along a rounded rectangle or oval outline, clockwise. */
    internal class Perimeter(
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        radius: Float,
        isOval: Boolean = false
    ) {
        private val xs: FloatArray
        private val ys: FloatArray
        private val lengths: FloatArray
        val length: Float

        init {
            val px = ArrayList<Float>(if (isOval) OVAL_SEGMENTS + 1 else 37)
            val py = ArrayList<Float>(if (isOval) OVAL_SEGMENTS + 1 else 37)
            if (isOval) {
                val cx = (left + right) * 0.5f
                val cy = (top + bottom) * 0.5f
                val rx = max(0f, (right - left) * 0.5f)
                val ry = max(0f, (bottom - top) * 0.5f)
                for (i in 0..OVAL_SEGMENTS) {
                    val a = (-PI / 2.0) + (2.0 * PI * i / OVAL_SEGMENTS)
                    px += (cx + rx * cos(a)).toFloat()
                    py += (cy + ry * sin(a)).toFloat()
                }
            } else {
                val r = radius.coerceIn(0f, max(0f, min(right - left, bottom - top) / 2f))
                val corners = arrayOf(
                    floatArrayOf(right - r, top + r, (-PI / 2).toFloat()),
                    floatArrayOf(right - r, bottom - r, 0f),
                    floatArrayOf(left + r, bottom - r, (PI / 2).toFloat()),
                    floatArrayOf(left + r, top + r, PI.toFloat())
                )
                for (c in corners) for (i in 0..8) {
                    val a = c[2] + (PI / 2).toFloat() * i / 8f
                    px += c[0] + r * cos(a)
                    py += c[1] + r * sin(a)
                }
                px += px[0]
                py += py[0]
            }
            xs = px.toFloatArray()
            ys = py.toFloatArray()
            lengths = FloatArray(xs.size)
            for (i in 1 until xs.size) {
                lengths[i] = lengths[i - 1] + hypot(xs[i] - xs[i - 1], ys[i] - ys[i - 1])
            }
            length = lengths.last()
        }

        private val leftMiddle by lazy(LazyThreadSafetyMode.NONE) { findSideMiddle(1) }
        private val rightMiddle by lazy(LazyThreadSafetyMode.NONE) { findSideMiddle(-1) }

        /** Where (0..1) the middle of the left side (`+1`) or right side (`-1`) sits. */
        fun sideMiddle(side: Int): Float = if (side >= 0) leftMiddle else rightMiddle

        private fun findSideMiddle(side: Int): Float {
            if (length <= 0f) return 0f
            var minX = Float.MAX_VALUE
            var maxX = -Float.MAX_VALUE
            var minY = Float.MAX_VALUE
            var maxY = -Float.MAX_VALUE
            for (i in xs.indices) {
                minX = min(minX, xs[i])
                maxX = max(maxX, xs[i])
                minY = min(minY, ys[i])
                maxY = max(maxY, ys[i])
            }
            val tx = if (side >= 0) minX else maxX
            val ty = (minY + maxY) / 2f
            var best = 0
            var bestD = Float.MAX_VALUE
            for (i in 0 until xs.size - 1) {
                val d = hypot(xs[i] - tx, ys[i] - ty)
                if (d < bestD) {
                    bestD = d
                    best = i
                }
            }
            val j = if (best + 1 < xs.size) best + 1 else best
            val span = hypot(xs[j] - xs[best], ys[j] - ys[best]).takeIf { it > 0f } ?: 1f
            val f = (((ty - ys[best]) * (ys[j] - ys[best]) + (tx - xs[best]) * (xs[j] - xs[best])) / (span * span))
                .coerceIn(0f, 1f)
            return (lengths[best] + (lengths[j] - lengths[best]) * f) / length
        }

        fun at(u: Float, out: FloatArray) {
            if (length <= 0f) {
                out[0] = xs.firstOrNull()?.takeIf { it.isFinite() } ?: 0f
                out[1] = ys.firstOrNull()?.takeIf { it.isFinite() } ?: 0f
                return
            }
            val d = (((u % 1f) + 1f) % 1f) * length
            var i = 1
            while (i < lengths.size - 1 && lengths[i] < d) i++
            val span = (lengths[i] - lengths[i - 1]).takeIf { it > 0f } ?: 1f
            val f = (d - lengths[i - 1]) / span
            out[0] = xs[i - 1] + (xs[i] - xs[i - 1]) * f
            out[1] = ys[i - 1] + (ys[i] - ys[i - 1]) * f
        }
    }

    companion object {
        const val ARRIVE_MS: Int = 1350
        const val TRAVEL: Float = 0.50f
        const val HELD_MS: Long = 250L
        const val DEFAULT_OFFSET_DP: Float = 1.0f
        const val CARD_EDGE_OFFSET_DP: Float = -0.5f

        const val ORBIT_PERIOD_MS: Float = 1400f
        const val ORBIT_HOLD_TAIL_MS: Long = 320L
        const val ORBIT_SETTLE_MS: Float = 1250f
        const val ORBIT_SETTLE_TRAVEL: Float = 0.45f
        const val ORBIT_FLASH: Float = 1.25f
        const val ORBIT_GROW: Float = 1.15f

        const val EXPAND_SPIN_MS: Long = 1400L
        const val EXPAND_SPIN_TRAVEL: Float = 1.0f
        const val EXPAND_SPIN_FLASH: Float = 1.45f
        const val EXPAND_SPIN_GROW: Float = 1.25f

        private const val SPLIT_DP: Float = 22f
        private const val CHROMA_SPLIT_RADIUS_RATIO: Float = 0.96f
        private const val HAIR_OFFSET_DP: Float = 1.3f
        private const val GLINT_SPLIT_OFFSET_DP: Float = 0.85f
        private const val DARK_STROKE_DP: Float = 3.6f
        private const val DARK_ALPHA: Float = 0.52f
        private const val HAIR_STROKE_DP: Float = 1.15f
        private const val CORE_STROKE_DP: Float = 1.5f
        private const val CHROMA_STROKE_DP: Float = 3.4f
        private const val HALO_STROKE_DP: Float = 5.0f
        private const val CORE_SPOT_STROKE_DP: Float = 2.2f

        private const val COOL_HAIR_RGB: Int = 0x84B6FF
        private const val WARM_HAIR_RGB: Int = 0xFFBA74
        private const val BLUE_SPOT_RGB: Int = 0x468CFF
        private const val AMBER_SPOT_RGB: Int = 0xFF963C
        private const val WHITE_RGB: Int = 0xFFFFFF

        private const val COOL_NEAR_ALPHA: Float = 0.62f
        private const val COOL_FAR_ALPHA: Float = 0.14f
        private const val CORE_NEAR_ALPHA: Float = 0.92f
        private const val CORE_FAR_ALPHA: Float = 0.34f
        private const val WARM_NEAR_ALPHA: Float = 0.56f
        private const val WARM_FAR_ALPHA: Float = 0.12f

        private val LINE_OFFSETS_DP = floatArrayOf(HAIR_OFFSET_DP, 0f, -HAIR_OFFSET_DP)
        private val LINE_WIDTHS_DP = floatArrayOf(HAIR_STROKE_DP, CORE_STROKE_DP, HAIR_STROKE_DP)
        private val LINE_COLORS_RGB = intArrayOf(COOL_HAIR_RGB, WHITE_RGB, WARM_HAIR_RGB)
        private val LINE_NEAR_ALPHAS = floatArrayOf(COOL_NEAR_ALPHA, CORE_NEAR_ALPHA, WARM_NEAR_ALPHA)
        private val LINE_FAR_ALPHAS = floatArrayOf(COOL_FAR_ALPHA, CORE_FAR_ALPHA, WARM_FAR_ALPHA)
        private val GLINT_OFFSETS_DP = floatArrayOf(0f, GLINT_SPLIT_OFFSET_DP, -GLINT_SPLIT_OFFSET_DP)
        private val MORPH_LINE_ALPHAS = floatArrayOf(0.55f, 0.88f, 0.45f)

        private const val CHROMA_RADIUS_FACTOR: Float = 1.05f
        private const val HALO_RADIUS_FACTOR: Float = 0.78f
        private const val CORE_SPOT_RADIUS_FACTOR: Float = 0.62f
        private const val AMBER_STRENGTH: Float = 1.0f
        private const val HALO_STRENGTH: Float = 0.22f
        private const val SECOND_GLINT_OFFSET: Float = 0.43f
        private const val SECOND_GLINT_STRENGTH: Float = 0.8f

        private const val MIN_GLINT_RADIUS_DP: Float = 18f
        private const val MAX_GLINT_RADIUS_DP: Float = 52f
        private const val GLINT_RADIUS_RATIO: Float = 0.27f

        private const val LINE_COUNT: Int = 3
        private const val GLINT_PATH_COUNT: Int = 3
        private const val GLINT_COUNT: Int = 2
        private const val SPOT_KIND_COUNT: Int = 4
        private const val SPOT_COUNT: Int = GLINT_COUNT * SPOT_KIND_COUNT
        private const val OVAL_SEGMENTS: Int = 64

        private val lastArrivalMs = AtomicLong(-HELD_MS)
        private val orbitLock = Any()
        private var orbitAnchorPhase: Float = 0f
        private var orbitAnchorMs: Long = 0L
        private var orbitDirection: Int = 1
        private var orbitActiveUntilMs: Long = 0L

        /** Where along the ring (0..1) the first glint sits during arrival. */
        internal fun phase(start: Float, arrived: Float): Float = start + (1f - arrived) * TRAVEL

        /** Glint size: 27% of the item's short side, clamped to 18..52 dp. */
        internal fun glintRadius(width: Float, height: Float, dp: Float): Float =
            (min(width, height) * GLINT_RADIUS_RATIO).coerceIn(MIN_GLINT_RADIUS_DP * dp, MAX_GLINT_RADIUS_DP * dp)

        /** Chromatic blue/amber separation scales with glint radius so large posters never bleach wings into the white core. */
        internal fun chromaSplitPx(radiusPx: Float, dp: Float): Float =
            max(SPLIT_DP * dp, radiusPx * CHROMA_SPLIT_RADIUS_RATIO)

        /** Arrival flash multiplier: brighter at the start of the sweep. */
        internal fun flash(arrived: Float): Float = 1f + 0.9f * (1f - arrived)

        /** Core glint width multiplier while sweeping. */
        internal fun grow(arrived: Float): Float = 1f + 0.8f * (1f - arrived)

        /** Sweep easing for progress [t] in 0..1: quick start, long soft settle. */
        internal fun ease(t: Float): Float = 1f - (1f - t) * (1f - t)

        /** Decays a peak flash/grow multiplier smoothly back to `1f` as [eased] approaches `1f`. */
        fun lerpToUnit(peak: Float, eased: Float): Float = 1f + (peak - 1f) * (1f - eased)

        /** Sweep runs when rich mode is active (controlled by animationsEnabled per user choice). */
        internal fun sweeps(rich: Boolean): Boolean = rich

        /** Whether two focus landings are close enough to enter continuous orbit instead of single sweep. */
        internal fun shouldSnapForHeldKey(nowMs: Long, previousArrivalMs: Long): Boolean =
            nowMs - previousArrivalMs < HELD_MS

        /**
         * Records a focus landing and returns `true` when rapid tapping / key hold is detected,
         * automatically pulsing the shared continuous orbit clock so glints rotate smoothly.
         */
        fun registerArrival(
            nowMs: Long = SystemClock.uptimeMillis(),
            side: Int = FocusArrivalTracker.recent(nowMs)
        ): Boolean {
            val prev = lastArrivalMs.getAndSet(nowMs)
            val isRapid = shouldSnapForHeldKey(nowMs, prev)
            if (isRapid) {
                pulseOrbit(side = side, nowMs = nowMs)
            }
            return isRapid
        }

        /**
         * Advances the shared continuous orbit phase without jumping and extends the active
         * orbit window by [ORBIT_HOLD_TAIL_MS].
         */
        fun pulseOrbit(
            side: Int = FocusArrivalTracker.recent(),
            nowMs: Long = SystemClock.uptimeMillis()
        ): Float = synchronized(orbitLock) {
            val phaseNow = computeOrbitPhaseLocked(nowMs)
            orbitAnchorPhase = phaseNow
            orbitAnchorMs = nowMs
            if (side != 0) {
                orbitDirection = if (side >= 0) 1 else -1
            }
            orbitActiveUntilMs = max(orbitActiveUntilMs, nowMs + ORBIT_HOLD_TAIL_MS)
            phaseNow
        }

        /** Returns the seamless wrapped orbit phase (0..1) at [nowMs]. */
        fun currentOrbitPhase(nowMs: Long = SystemClock.uptimeMillis()): Float =
            synchronized(orbitLock) { computeOrbitPhaseLocked(nowMs) }

        /** Returns the active orbit direction (+1 clockwise, -1 counter-clockwise). */
        fun currentOrbitDirection(): Int =
            synchronized(orbitLock) { orbitDirection }

        /** True while within the rapid-tap / hold-scroll orbit window. */
        fun isOrbitActive(nowMs: Long = SystemClock.uptimeMillis()): Boolean =
            synchronized(orbitLock) { nowMs <= orbitActiveUntilMs }

        /** Ends the active orbit window immediately and returns the current phase for smooth settle. */
        fun endOrbitWindow(nowMs: Long = SystemClock.uptimeMillis()): Float =
            synchronized(orbitLock) {
                val phaseNow = computeOrbitPhaseLocked(nowMs)
                orbitAnchorPhase = phaseNow
                orbitAnchorMs = nowMs
                orbitActiveUntilMs = 0L
                phaseNow
            }

        private fun computeOrbitPhaseLocked(nowMs: Long): Float {
            if (orbitAnchorMs == 0L) {
                orbitAnchorMs = nowMs
                return orbitAnchorPhase
            }
            val dtMs = (nowMs - orbitAnchorMs).coerceAtLeast(0L)
            val delta = (dtMs / ORBIT_PERIOD_MS) * orbitDirection
            return (((orbitAnchorPhase + delta) % 1f) + 1f) % 1f
        }

        internal fun resetOrbitStateForTest() = synchronized(orbitLock) {
            lastArrivalMs.set(-HELD_MS)
            orbitAnchorPhase = 0f
            orbitAnchorMs = 0L
            orbitDirection = 1
            orbitActiveUntilMs = 0L
        }
    }
}
