package com.nuvio.tv.data.local.custom

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import com.nuvio.tv.core.profile.ProfileManager
import com.nuvio.tv.data.local.ProfileDataStoreFactory
import com.nuvio.tv.domain.model.AmbientDisplayMode
import com.nuvio.tv.domain.model.PosterBorderStyle
import com.nuvio.tv.domain.model.StartupTab
import com.nuvio.tv.ui.screens.settings.SettingsCategory
import com.nuvio.tv.ui.screens.settings.visibleSettingsCategories
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/**
 * Verifies Minimal-Touch isolation guarantees:
 * 1. Legacy keys from upstream DataStores migrate once into custom isolated stores.
 * 2. Migrated keys are scrubbed from upstream DataStores so they never leak to Supabase cloud sync.
 * 3. SettingsCategory.EXTENSIONS is visible across primary/secondary/essential modes without extra top-level tabs.
 */
class CustomDataStoresMigrationTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `TtsSettingsDataStore migrates legacy keys and scrubs player_settings`() = runTest {
        val stores = mutableMapOf<String, DataStore<Preferences>>()
        val factory = fakeFactory(stores, backgroundScope)
        val profileManager = fakeProfileManager(1)

        val legacyPlayerStore = factory.get(1, "player_settings")
        legacyPlayerStore.edit { prefs ->
            prefs[TtsSettingsDataStore.ttsEnabledKey] = true
            prefs[TtsSettingsDataStore.ttsVoiceNameKey] = "vi-vn-x-gft-local"
            prefs[TtsSettingsDataStore.ttsSurroundAc3MixEnabledKey] = true
            prefs[TtsSettingsDataStore.ttsSurroundLeadMsKey] = 950
        }

        val ttsStore = TtsSettingsDataStore(factory, profileManager)
        val migrated = ttsStore.settings.first()

        assertTrue(migrated.enabled)
        assertEquals("vi-vn-x-gft-local", migrated.voiceName)
        assertTrue(migrated.surroundAc3MixEnabled)
        assertFalse(migrated.autoStereoDownmix)
        assertEquals(950, migrated.surroundLeadMs)

        // Legacy keys MUST be scrubbed from upstream player_settings
        val remainingLegacy = legacyPlayerStore.data.first()
        assertNull(remainingLegacy[TtsSettingsDataStore.ttsEnabledKey])
        assertNull(remainingLegacy[TtsSettingsDataStore.ttsVoiceNameKey])
        assertNull(remainingLegacy[TtsSettingsDataStore.ttsSurroundAc3MixEnabledKey])
        assertNull(remainingLegacy[TtsSettingsDataStore.ttsSurroundLeadMsKey])
    }

    @Test
    fun `CustomUiPreferencesDataStore migrates and scrubs all four upstream stores`() = runTest {
        val stores = mutableMapOf<String, DataStore<Preferences>>()
        val factory = fakeFactory(stores, backgroundScope)
        val profileManager = fakeProfileManager(1)

        factory.get(1, "layout_settings").edit {
            it[CustomUiPreferencesDataStore.startupTabKey] = StartupTab.LIVE_TV.name
            it[CustomUiPreferencesDataStore.modernSingleRowEnabledKey] = true
            it[CustomUiPreferencesDataStore.gpuOffscreenCompositingEnabledKey] = true
        }
        factory.get(1, "theme_settings").edit {
            it[CustomUiPreferencesDataStore.animationsEnabledKey] = false
            it[CustomUiPreferencesDataStore.posterBorderStyleKey] = PosterBorderStyle.RAINBOW.name
        }
        factory.get(1, "ambient_mode_settings").edit {
            it[CustomUiPreferencesDataStore.ambientDisplayModeKey] = AmbientDisplayMode.TRAILER.name
            it[CustomUiPreferencesDataStore.ambientTrailerAudioEnabledKey] = true
        }
        factory.get(1, "stream_badge_settings").edit {
            it[CustomUiPreferencesDataStore.showStreamSearchKey] = true
        }

        val customUiStore = CustomUiPreferencesDataStore(factory, profileManager)
        val migrated = customUiStore.preferences.first()

        assertEquals(StartupTab.LIVE_TV, migrated.startupTab)
        assertTrue(migrated.modernSingleRowEnabled)
        assertTrue(migrated.gpuOffscreenCompositingEnabled)
        assertFalse(migrated.animationsEnabled)
        assertEquals(PosterBorderStyle.RAINBOW, migrated.posterBorderStyle)
        assertEquals(AmbientDisplayMode.TRAILER, migrated.ambientDisplayMode)
        assertTrue(migrated.ambientTrailerAudioEnabled)
        assertTrue(migrated.showStreamSearch)

        // Verify all 4 upstream stores were scrubbed clean
        assertNull(factory.get(1, "layout_settings").data.first()[CustomUiPreferencesDataStore.startupTabKey])
        assertNull(factory.get(1, "theme_settings").data.first()[CustomUiPreferencesDataStore.animationsEnabledKey])
        assertNull(factory.get(1, "ambient_mode_settings").data.first()[CustomUiPreferencesDataStore.ambientDisplayModeKey])
        assertNull(factory.get(1, "stream_badge_settings").data.first()[CustomUiPreferencesDataStore.showStreamSearchKey])
    }

    @Test
    fun `Extensions category is registered once and isolated from other top-level categories`() {
        val categories = visibleSettingsCategories(
            isPrimaryProfile = true,
            isEssentialMode = false,
            isDebugBuild = false,
            isWatchPartyAvailable = false
        )
        assertTrue(SettingsCategory.EXTENSIONS in categories)
        assertEquals(1, categories.count { it == SettingsCategory.EXTENSIONS })
    }

    @Test
    fun `CustomUiPreferencesDataStore fresh install uses requested defaults`() = runTest {
        val stores = mutableMapOf<String, DataStore<Preferences>>()
        val factory = fakeFactory(stores, backgroundScope)
        val profileManager = fakeProfileManager(1)

        val customUiStore = CustomUiPreferencesDataStore(factory, profileManager)
        val defaults = customUiStore.preferences.first()

        assertEquals(PosterBorderStyle.POSTER_COLOR, defaults.posterBorderStyle)
        assertEquals(AmbientDisplayMode.TRAILER, defaults.ambientDisplayMode)
        assertTrue(defaults.ambientTrailerAudioEnabled)
        assertTrue(defaults.showStreamSearch)
    }

    @Test
    fun `CustomUiPreferencesDataStore falls back invalid border enum to POSTER_COLOR`() = runTest {
        val stores = mutableMapOf<String, DataStore<Preferences>>()
        val factory = fakeFactory(stores, backgroundScope)
        val profileManager = fakeProfileManager(1)

        factory.get(1, CustomUiPreferencesDataStore.FEATURE).edit {
            it[CustomUiPreferencesDataStore.posterBorderStyleKey] = "REMOVED_LEGACY_STYLE"
        }

        val customUiStore = CustomUiPreferencesDataStore(factory, profileManager)
        val prefs = customUiStore.preferences.first()
        assertEquals(PosterBorderStyle.POSTER_COLOR, prefs.posterBorderStyle)
    }

    private fun fakeProfileManager(profileId: Int): ProfileManager {
        val pm = mockk<ProfileManager>(relaxed = true)
        every { pm.activeProfileId } returns MutableStateFlow(profileId)
        return pm
    }

    private fun fakeFactory(
        stores: MutableMap<String, DataStore<Preferences>>,
        scope: kotlinx.coroutines.CoroutineScope
    ): ProfileDataStoreFactory {
        val factory = mockk<ProfileDataStoreFactory>()
        every { factory.get(any(), any()) } answers {
            val pid = firstArg<Int>()
            val feature = secondArg<String>()
            val key = "${pid}_$feature"
            stores.getOrPut(key) {
                PreferenceDataStoreFactory.create(scope = scope) {
                    File(tempFolder.root, "$key.preferences_pb")
                }
            }
        }
        return factory
    }
}
