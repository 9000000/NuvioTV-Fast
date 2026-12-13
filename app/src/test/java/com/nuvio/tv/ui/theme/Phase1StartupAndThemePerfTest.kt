package com.nuvio.tv.ui.theme

import androidx.compose.ui.graphics.Color
import com.nuvio.tv.core.sync.FULL_STARTUP_PULL_TTL_MS
import com.nuvio.tv.core.sync.shouldUseWarmStartupSync
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class Phase1StartupAndThemePerfTest {

    @Test
    fun nuvioColorScheme_usesValueEqualityForStaticCompositionLocalSkipping() {
        val schemeA = NuvioColorScheme(ThemeColors.Ocean, amoledMode = false, amoledSurfacesMode = false)
        val schemeB = NuvioColorScheme(ThemeColors.Ocean, amoledMode = false, amoledSurfacesMode = false)
        val schemeAmoled = NuvioColorScheme(ThemeColors.Ocean, amoledMode = true, amoledSurfacesMode = false)

        assertEquals(schemeA, schemeB)
        assertEquals(schemeA.hashCode(), schemeB.hashCode())
        assertNotEquals(schemeA, schemeAmoled)
    }

    @Test
    fun nuvioFocusRingStyle_usesValueEqualityForStaticCompositionLocalSkipping() {
        val styleA = createFocusRingStyle(ThemeColors.Ocean)
        val styleB = createFocusRingStyle(ThemeColors.Ocean)
        val styleDifferent = NuvioFocusRingStyle(Color.Red, listOf(Color.Red, Color.Yellow))

        assertEquals(styleA, styleB)
        assertEquals(styleA.hashCode(), styleB.hashCode())
        assertNotEquals(styleA, styleDifferent)
    }

    @Test
    fun shouldUseWarmStartupSync_allowsColdStartWarmSyncWithinTtl() {
        val now = 10_000_000L
        val ttl = FULL_STARTUP_PULL_TTL_MS

        assertTrue(
            shouldUseWarmStartupSync(
                force = false,
                userId = "user-1",
                includeProfileSettings = true,
                lastFullPullUserId = "user-1",
                lastFullPullAtMs = now - 60_000L,
                lastFullPullIncludedProfileSettings = true,
                nowMs = now,
                ttlMs = ttl
            )
        )
        assertFalse(
            shouldUseWarmStartupSync(
                force = true,
                userId = "user-1",
                includeProfileSettings = true,
                lastFullPullUserId = "user-1",
                lastFullPullAtMs = now - 60_000L,
                lastFullPullIncludedProfileSettings = true,
                nowMs = now,
                ttlMs = ttl
            )
        )
        assertFalse(
            shouldUseWarmStartupSync(
                force = false,
                userId = "user-1",
                includeProfileSettings = true,
                lastFullPullUserId = "user-1",
                lastFullPullAtMs = now - ttl,
                lastFullPullIncludedProfileSettings = true,
                nowMs = now,
                ttlMs = ttl
            )
        )
        assertFalse(
            shouldUseWarmStartupSync(
                force = false,
                userId = "user-2",
                includeProfileSettings = true,
                lastFullPullUserId = "user-1",
                lastFullPullAtMs = now - 60_000L,
                lastFullPullIncludedProfileSettings = true,
                nowMs = now,
                ttlMs = ttl
            )
        )
        assertFalse(
            shouldUseWarmStartupSync(
                force = false,
                userId = "user-1",
                includeProfileSettings = true,
                lastFullPullUserId = "user-1",
                lastFullPullAtMs = now - 60_000L,
                lastFullPullIncludedProfileSettings = false,
                nowMs = now,
                ttlMs = ttl
            )
        )
    }
}
