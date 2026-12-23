package com.nuvio.tv.ui.leanback

import android.view.KeyEvent
import com.nuvio.tv.ui.leanback.core.FocusArrivalTracker
import com.nuvio.tv.ui.leanback.core.PrismGlintPainter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PrismGlintPainterTest {

    @Test
    fun `points along the rounded rect ring stay on outline and wrap round`() {
        val ring = PrismGlintPainter.Perimeter(0f, 0f, 200f, 100f, 0f)
        assertEquals(600f, ring.length, 1f)
        val p = FloatArray(2)
        ring.at(0f, p)
        assertEquals(200f, p[0], 0.5f)
        assertEquals(0f, p[1], 0.5f)
        ring.at(0.5f, p)
        assertEquals(0f, p[0], 0.5f)
        assertEquals(100f, p[1], 0.5f)
        val q = FloatArray(2)
        ring.at(1.5f, q)
        assertEquals(p[0], q[0], 0.01f)
        assertEquals(p[1], q[1], 0.01f)
    }

    @Test
    fun `rounded corners make the ring shorter than rectangle`() {
        val square = PrismGlintPainter.Perimeter(0f, 0f, 100f, 100f, 0f).length
        val round = PrismGlintPainter.Perimeter(0f, 0f, 100f, 100f, 20f).length
        assertTrue(round < square)
        assertEquals(400f - 8f * 20f + 2f * Math.PI.toFloat() * 20f, round, 1.5f)
    }

    @Test
    fun `oval perimeter wraps cleanly and stays on ellipse bounds`() {
        val oval = PrismGlintPainter.Perimeter(0f, 0f, 100f, 100f, 50f, isOval = true)
        assertEquals((2.0 * Math.PI * 50.0).toFloat(), oval.length, 2f)
        val p = FloatArray(2)
        oval.at(0f, p)
        assertEquals(50f, p[0], 0.5f)
        assertEquals(0f, p[1], 0.5f)
        oval.at(oval.sideMiddle(1), p)
        assertEquals(0f, p[0], 2f)
        assertEquals(50f, p[1], 2f)
        oval.at(oval.sideMiddle(-1), p)
        assertEquals(100f, p[0], 2f)
        assertEquals(50f, p[1], 2f)
    }

    @Test
    fun `glints sweep smoothly along the ring while arriving then settle`() {
        assertEquals(0.1f + PrismGlintPainter.TRAVEL, PrismGlintPainter.phase(0.1f, 0f), 1e-5f)
        assertEquals(0.1f, PrismGlintPainter.phase(0.1f, 1f), 1e-5f)
        assertEquals(1.9f, PrismGlintPainter.flash(0f), 1e-5f)
        assertEquals(1f, PrismGlintPainter.flash(1f), 1e-5f)
        assertEquals(1.8f, PrismGlintPainter.grow(0f), 1e-5f)
        assertEquals(1f, PrismGlintPainter.grow(1f), 1e-5f)
        assertEquals(0f, PrismGlintPainter.ease(0f), 1e-5f)
        assertEquals(1f, PrismGlintPainter.ease(1f), 1e-5f)
        assertEquals(1.45f, PrismGlintPainter.lerpToUnit(1.45f, 0f), 1e-5f)
        assertEquals(1.225f, PrismGlintPainter.lerpToUnit(1.45f, 0.5f), 1e-5f)
        assertEquals(1f, PrismGlintPainter.lerpToUnit(1.45f, 1f), 1e-5f)
        assertTrue(PrismGlintPainter.ARRIVE_MS in 1100..1600)
        assertTrue(PrismGlintPainter.TRAVEL >= 0.45f)
        assertTrue(PrismGlintPainter.ORBIT_SETTLE_MS >= 1000f)
        assertTrue(PrismGlintPainter.ORBIT_SETTLE_TRAVEL >= 0.40f)
        assertEquals(1.0f, PrismGlintPainter.EXPAND_SPIN_TRAVEL, 1e-5f)
        assertEquals(1400L, PrismGlintPainter.EXPAND_SPIN_MS)
        assertTrue(PrismGlintPainter.HELD_MS <= 300L)
        assertTrue(PrismGlintPainter.sweeps(rich = true))
        assertFalse(PrismGlintPainter.sweeps(rich = false))
    }

    @Test
    fun `held key debounce snaps rapid landings and allows normal taps to sweep`() {
        assertTrue(PrismGlintPainter.shouldSnapForHeldKey(nowMs = 1000L, previousArrivalMs = 800L))
        assertFalse(PrismGlintPainter.shouldSnapForHeldKey(nowMs = 1050L, previousArrivalMs = 800L))
        assertFalse(PrismGlintPainter.shouldSnapForHeldKey(nowMs = 1500L, previousArrivalMs = 800L))
    }

    @Test
    fun `glint size follows short side clamped between 18 and 52 dp`() {
        assertEquals(36f, PrismGlintPainter.glintRadius(100f, 100f, 2f), 1e-4f)
        assertEquals(54f, PrismGlintPainter.glintRadius(1000f, 200f, 2f), 1e-4f)
        assertEquals(104f, PrismGlintPainter.glintRadius(1000f, 1000f, 2f), 1e-4f)
    }

    @Test
    fun `chromatic split scales with glint radius on large home posters`() {
        val density = 2f
        val calendarRadius = PrismGlintPainter.glintRadius(115f * density, 80f * density, density)
        val homePosterRadius = PrismGlintPainter.glintRadius(130f * density, 195f * density, density)
        val expandedPosterRadius = PrismGlintPainter.glintRadius(345f * density, 195f * density, density)

        val calendarSplit = PrismGlintPainter.chromaSplitPx(calendarRadius, density)
        val homeSplit = PrismGlintPainter.chromaSplitPx(homePosterRadius, density)
        val expandedSplit = PrismGlintPainter.chromaSplitPx(expandedPosterRadius, density)

        // Small calendar cells keep the 22dp floor; larger home posters scale proportionally
        assertEquals(22f * density, calendarSplit, 1e-4f)
        assertTrue(homeSplit > 22f * density)
        assertTrue(expandedSplit > homeSplit)
        assertTrue(homeSplit / homePosterRadius >= 0.95f)
        assertTrue(expandedSplit / expandedPosterRadius >= 0.95f)
    }

    @Test
    fun `empty bounds produce finite coordinates`() {
        val ring = PrismGlintPainter.Perimeter(6f, 6f, -6f, -6f, 12f)
        val p = FloatArray(2)
        ring.at(0.3f, p)
        assertTrue(p[0].isFinite() && p[1].isFinite())
    }

    @Test
    fun `focus arrival maps directional dpad keys accurately`() {
        assertEquals(1, FocusArrivalTracker.sideFor(KeyEvent.KEYCODE_DPAD_RIGHT))
        assertEquals(-1, FocusArrivalTracker.sideFor(KeyEvent.KEYCODE_DPAD_LEFT))
        assertEquals(1, FocusArrivalTracker.sideFor(KeyEvent.KEYCODE_DPAD_UP))
        assertEquals(1, FocusArrivalTracker.sideFor(KeyEvent.KEYCODE_DPAD_DOWN))
        assertEquals(0, FocusArrivalTracker.sideFor(KeyEvent.KEYCODE_DPAD_CENTER))
        assertEquals(0, FocusArrivalTracker.sideFor(KeyEvent.KEYCODE_ENTER))
    }

    @Test
    fun `draw loop copies no paths and uses setLocalMatrix without save`() {
        val root = listOf(File("src/main/java"), File("app/src/main/java")).first { it.isDirectory }
        val source = File(root, "com/nuvio/tv/ui/leanback/core/PrismGlintPainter.kt").readText()
        val drawSection = source.substringAfter("fun drawAtPhase(").substringBefore("private fun buildShapePath(")
        assertFalse(drawSection.contains(".offset("))
        assertFalse(drawSection.contains("canvas.save("))
        assertTrue(drawSection.contains("shader.setLocalMatrix(placed[slot])"))
    }

    @Test
    fun `prism geometry uses Nuvio Arc 1dp offset and continuous 1_4s orbit advances seamlessly`() {
        assertEquals(1.0f, PrismGlintPainter.DEFAULT_OFFSET_DP, 1e-5f)
        assertEquals(1400f, PrismGlintPainter.ORBIT_PERIOD_MS, 1e-5f)

        PrismGlintPainter.resetOrbitStateForTest()
        val p0 = PrismGlintPainter.pulseOrbit(side = 1, nowMs = 1000L)
        assertEquals(0f, p0, 1e-5f)
        assertTrue(PrismGlintPainter.isOrbitActive(nowMs = 1200L))
        // Half a revolution (700ms / 1400ms = 0.5) clockwise
        assertEquals(0.5f, PrismGlintPainter.currentOrbitPhase(nowMs = 1700L), 1e-4f)
        // Reversing direction at t=1700ms continues seamlessly from 0.5 without jumping
        val reversedAnchor = PrismGlintPainter.pulseOrbit(side = -1, nowMs = 1700L)
        assertEquals(0.5f, reversedAnchor, 1e-4f)
        assertEquals(-1, PrismGlintPainter.currentOrbitDirection())
        assertEquals(0.25f, PrismGlintPainter.currentOrbitPhase(nowMs = 2050L), 1e-4f)
        // Active window expires after ORBIT_HOLD_TAIL_MS
        assertFalse(PrismGlintPainter.isOrbitActive(nowMs = 1700L + PrismGlintPainter.ORBIT_HOLD_TAIL_MS + 1L))
        // endOrbitWindow clears active flag immediately for smooth deceleration settle
        PrismGlintPainter.pulseOrbit(side = 1, nowMs = 3000L)
        assertTrue(PrismGlintPainter.isOrbitActive(nowMs = 3100L))
        PrismGlintPainter.endOrbitWindow(nowMs = 3100L)
        assertFalse(PrismGlintPainter.isOrbitActive(nowMs = 3100L))
    }
}
