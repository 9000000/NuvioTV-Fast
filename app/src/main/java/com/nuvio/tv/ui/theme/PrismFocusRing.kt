package com.nuvio.tv.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import com.nuvio.tv.ui.leanback.core.FocusArrivalTracker
import com.nuvio.tv.ui.leanback.core.PrismGlintPainter
import kotlin.random.Random

/**
 * Draws Nuvio Arc's Prism Glint focus ring directly over a Compose card using the shared
 * zero-allocation [PrismGlintPainter]. Returns immediately with zero overhead when [enabled]
 * or [isFocused] is false.
 */
@Composable
fun Modifier.prismFocusRing(
    isFocused: Boolean,
    shape: Shape,
    offsetDp: Float = PrismGlintPainter.DEFAULT_OFFSET_DP,
    enabled: Boolean = true,
    animationsEnabled: Boolean = NuvioTheme.animationsEnabled,
    isOval: Boolean = false
): Modifier {
    if (!enabled || !isFocused) return this

    val arrived = remember { mutableFloatStateOf(1f) }
    val useExplicitPhase = remember { booleanArrayOf(false) }
    val orbitPhase = remember { mutableFloatStateOf(0f) }
    val orbitFlash = remember { floatArrayOf(1f) }
    val orbitGrow = remember { floatArrayOf(1f) }
    val arrivalSide = remember { intArrayOf(0) }
    val startPhase = remember { floatArrayOf(Random.nextFloat()) }
    val painter = remember { PrismGlintPainter() }

    LaunchedEffect(animationsEnabled) {
        arrivalSide[0] = FocusArrivalTracker.recent()
        startPhase[0] = Random.nextFloat()
        if (!animationsEnabled) {
            useExplicitPhase[0] = false
            arrived.floatValue = 1f
            return@LaunchedEffect
        }
        val isRapid = PrismGlintPainter.registerArrival(side = arrivalSide[0])
        if (isRapid) {
            useExplicitPhase[0] = true
            orbitPhase.floatValue = PrismGlintPainter.currentOrbitPhase()
            orbitFlash[0] = PrismGlintPainter.ORBIT_FLASH
            orbitGrow[0] = PrismGlintPainter.ORBIT_GROW
            while (true) {
                withFrameMillis { it }
                val now = android.os.SystemClock.uptimeMillis()
                if (PrismGlintPainter.isOrbitActive(now)) {
                    orbitFlash[0] = PrismGlintPainter.ORBIT_FLASH
                    orbitGrow[0] = PrismGlintPainter.ORBIT_GROW
                    orbitPhase.floatValue = PrismGlintPainter.currentOrbitPhase(now)
                } else {
                    val settleStart = PrismGlintPainter.endOrbitWindow(now)
                    val dir = PrismGlintPainter.currentOrbitDirection()
                    val settleBegin = withFrameMillis { it }
                    while (true) {
                        val elapsed = withFrameMillis { (it - settleBegin).toFloat() }
                            .coerceAtMost(PrismGlintPainter.ORBIT_SETTLE_MS)
                        val eased = PrismGlintPainter.ease((elapsed / PrismGlintPainter.ORBIT_SETTLE_MS).coerceIn(0f, 1f))
                        orbitFlash[0] = PrismGlintPainter.lerpToUnit(PrismGlintPainter.ORBIT_FLASH, eased)
                        orbitGrow[0] = PrismGlintPainter.lerpToUnit(PrismGlintPainter.ORBIT_GROW, eased)
                        orbitPhase.floatValue = settleStart + dir * PrismGlintPainter.ORBIT_SETTLE_TRAVEL * eased
                        if (elapsed >= PrismGlintPainter.ORBIT_SETTLE_MS) break
                    }
                    break
                }
            }
            return@LaunchedEffect
        }
        useExplicitPhase[0] = false
        arrived.floatValue = 0f
        val startMs = withFrameMillis { it }
        while (true) {
            val elapsedMs = withFrameMillis { (it - startMs).toFloat() }
                .coerceAtMost(PrismGlintPainter.ARRIVE_MS.toFloat())
            val t = (elapsedMs / PrismGlintPainter.ARRIVE_MS).coerceIn(0f, 1f)
            arrived.floatValue = PrismGlintPainter.ease(t)
            if (elapsedMs >= PrismGlintPainter.ARRIVE_MS) break
        }
    }

    return drawWithCache {
        val outline = shape.createOutline(size, layoutDirection, this)
        val cornerRadiusPx = (outline as? Outline.Rounded)?.roundRect?.topLeftCornerRadius?.x ?: 0f
        painter.updateGeometry(
            left = 0f,
            top = 0f,
            right = size.width,
            bottom = size.height,
            cornerRadiusPx = cornerRadiusPx,
            isOval = isOval,
            density = density,
            offsetDp = offsetDp,
            rich = true
        )
        onDrawWithContent {
            drawContent()
            drawIntoCanvas { canvas ->
                if (useExplicitPhase[0]) {
                    painter.drawAtPhase(
                        canvas = canvas.nativeCanvas,
                        phase = orbitPhase.floatValue,
                        flashMultiplier = orbitFlash[0],
                        growMultiplier = orbitGrow[0],
                        fadeAlpha = 1f
                    )
                } else {
                    painter.draw(
                        canvas = canvas.nativeCanvas,
                        arrived = arrived.floatValue,
                        side = arrivalSide[0],
                        startPhase = startPhase[0],
                        fadeAlpha = 1f
                    )
                }
            }
        }
    }
}
