package com.nuvio.tv.core.sync.custom

import android.content.Context
import com.nuvio.tv.TestPreferencesStore
import com.nuvio.tv.core.profile.ProfileManager
import com.nuvio.tv.core.sync.shouldExcludePreferenceFromProfileSettingsSync
import com.nuvio.tv.core.torrent.TorrServerAddonConfig
import com.nuvio.tv.data.local.ProfileDataStoreFactory
import com.nuvio.tv.data.local.custom.CustomUiPreferencesDataStore
import com.nuvio.tv.data.local.custom.SurroundForkDataStore
import com.nuvio.tv.data.local.custom.TtsSettingsDataStore
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class CustomCloudSyncBridgeTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `attaching TorrServerAddonConfig after attachAutoSync never observes null config flow`() = runBlocking {
        val factory = mockk<ProfileDataStoreFactory>()
        val extraStore = TestPreferencesStore()
        every { factory.get(any(), CustomCloudSyncBridge.FEATURE) } returns extraStore

        val profileManager = mockk<ProfileManager>(relaxed = true)
        every { profileManager.activeProfileId } returns MutableStateFlow(2)

        val context = mockk<Context>(relaxed = true)
        every { context.applicationContext } returns context
        every { context.filesDir } returns tempFolder.root

        // Mirrors production order: ProfileSettingsSyncService attaches first at startup,
        // then TorrServerAddonConfig is constructed lazily when entering Settings -> Playback.
        CustomCloudSyncBridge.attachAutoSync(factory, profileManager)
        val torrServerConfig = TorrServerAddonConfig(context)

        // Allow CustomCloudSyncBridge's IO observer coroutine to start collecting config.config.
        delay(150)

        assertNotNull(torrServerConfig.config)
        val loaded = torrServerConfig.config.first()
        assertFalse(loaded.enabled)
    }

    @Test
    fun `hardware-dependent custom keys stay local-only while non-hardware keys sync`() {
        assertTrue(
            shouldExcludePreferenceFromProfileSettingsSync(
                CustomUiPreferencesDataStore.FEATURE,
                "gpu_offscreen_compositing_enabled"
            )
        )
        assertFalse(
            shouldExcludePreferenceFromProfileSettingsSync(
                CustomUiPreferencesDataStore.FEATURE,
                "startup_tab"
            )
        )

        assertTrue(
            shouldExcludePreferenceFromProfileSettingsSync(
                TtsSettingsDataStore.FEATURE,
                "tts_auto_stereo_downmix"
            )
        )
        assertTrue(
            shouldExcludePreferenceFromProfileSettingsSync(
                TtsSettingsDataStore.FEATURE,
                "tts_surround_ac3_mix_enabled"
            )
        )
        assertTrue(
            shouldExcludePreferenceFromProfileSettingsSync(
                TtsSettingsDataStore.FEATURE,
                "tts_surround_duck_volume"
            )
        )
        assertTrue(
            shouldExcludePreferenceFromProfileSettingsSync(
                TtsSettingsDataStore.FEATURE,
                "tts_surround_lead_ms"
            )
        )
        assertFalse(
            shouldExcludePreferenceFromProfileSettingsSync(
                TtsSettingsDataStore.FEATURE,
                "tts_enabled"
            )
        )

        assertTrue(
            shouldExcludePreferenceFromProfileSettingsSync(
                SurroundForkDataStore.STORE_NAME,
                "migrated_from_player_settings_v1"
            )
        )
    }
}
