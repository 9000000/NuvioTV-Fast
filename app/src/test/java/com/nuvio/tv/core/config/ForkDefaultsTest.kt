package com.nuvio.tv.core.config

import com.nuvio.tv.data.local.PlayerSettings
import com.nuvio.tv.domain.model.AmbientDisplayMode
import com.nuvio.tv.domain.model.PosterBorderStyle
import com.nuvio.tv.ui.screens.home.HomeUiState
import com.nuvio.tv.ui.screens.settings.AdvancedSettingsUiState
import com.nuvio.tv.ui.screens.settings.LayoutSettingsUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ForkDefaultsTest {

    @Test
    fun `fork defaults match requested out-of-the-box settings`() {
        assertTrue(ForkDefaults.FOCUSED_POSTER_BACKDROP_EXPAND_ENABLED)
        assertEquals(2, ForkDefaults.FOCUSED_POSTER_BACKDROP_EXPAND_DELAY_SECONDS)
        assertTrue(ForkDefaults.FOCUSED_POSTER_BACKDROP_TRAILER_ENABLED)
        assertEquals(AmbientDisplayMode.TRAILER, ForkDefaults.AMBIENT_DISPLAY_MODE)
        assertEquals(PosterBorderStyle.POSTER_COLOR, PosterBorderStyle.Default)
        assertTrue(ForkDefaults.SHOW_STREAM_SEARCH)
        assertTrue(ForkDefaults.NUVIO_PERFORMANCE_MODE_ENABLED)
        assertTrue(PlayerSettings.DEFAULT_NUVIO_PERFORMANCE_MODE_ENABLED)

        val homeDefaults = HomeUiState()
        assertTrue(homeDefaults.focusedPosterBackdropExpandEnabled)
        assertEquals(2, homeDefaults.focusedPosterBackdropExpandDelaySeconds)
        assertTrue(homeDefaults.focusedPosterBackdropTrailerEnabled)

        val layoutDefaults = LayoutSettingsUiState()
        assertTrue(layoutDefaults.focusedPosterBackdropExpandEnabled)
        assertEquals(2, layoutDefaults.focusedPosterBackdropExpandDelaySeconds)
        assertTrue(layoutDefaults.focusedPosterBackdropTrailerEnabled)

        val advancedDefaults = AdvancedSettingsUiState()
        assertTrue(advancedDefaults.rgb565Enabled)
    }
}
