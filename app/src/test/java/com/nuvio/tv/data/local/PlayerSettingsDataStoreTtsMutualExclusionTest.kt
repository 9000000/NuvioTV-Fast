package com.nuvio.tv.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import com.nuvio.tv.core.profile.ProfileManager
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.ConcurrentHashMap

class PlayerSettingsDataStoreTtsMutualExclusionTest {

    private val lastMigrationKey = booleanPreferencesKey("migration_vod_cache_back_buffer_zeroed_done")
    private val ttsAutoStereoKey = booleanPreferencesKey("tts_auto_stereo_downmix")
    private val ttsSurroundAc3MixKey = booleanPreferencesKey("tts_surround_ac3_mix_enabled")

    @Test
    fun `enabling tts 5_1 AC-3 mix automatically disables tts 2_0 stereo without touching upstream audio settings`() = runBlocking {
        val harness = createHarness()
        harness.awaitInitialMigration(1)
        harness.dataStore.setSubtitlePreferredLanguage("en")

        // Configure upstream audio settings to verify they stay untouched.
        harness.dataStore.setTunnelingEnabled(true)
        harness.dataStore.setDownmixEnabled(true)
        harness.dataStore.setForceOpticalPassthrough(true)
        harness.dataStore.setAllowAc3Passthrough(true)

        val initial = harness.dataStore.playerSettings.first()
        assertTrue(initial.ttsAutoStereoDownmix)
        assertFalse(initial.ttsSurroundAc3MixEnabled)

        harness.dataStore.setTtsSurroundAc3MixEnabled(true)

        val afterAc3On = harness.dataStore.playerSettings.first()
        assertTrue(afterAc3On.ttsSurroundAc3MixEnabled)
        assertFalse(afterAc3On.ttsAutoStereoDownmix)
        assertTrue(afterAc3On.tunnelingEnabled)
        assertTrue(afterAc3On.downmixEnabled)
        assertTrue(afterAc3On.forceOpticalPassthrough)
        assertTrue(afterAc3On.allowAc3Passthrough)

        // Turning 5.1 AC-3 mix off must not unexpectedly re-enable 2.0 stereo.
        harness.dataStore.setTtsSurroundAc3MixEnabled(false)
        val afterAc3Off = harness.dataStore.playerSettings.first()
        assertFalse(afterAc3Off.ttsSurroundAc3MixEnabled)
        assertFalse(afterAc3Off.ttsAutoStereoDownmix)
    }

    @Test
    fun `enabling tts 2_0 stereo automatically disables tts 5_1 AC-3 mix`() = runBlocking {
        val harness = createHarness()
        harness.awaitInitialMigration(1)
        harness.dataStore.setSubtitlePreferredLanguage("en")

        harness.dataStore.setTtsSurroundAc3MixEnabled(true)
        assertTrue(harness.dataStore.playerSettings.first().ttsSurroundAc3MixEnabled)
        assertFalse(harness.dataStore.playerSettings.first().ttsAutoStereoDownmix)

        harness.dataStore.setTtsAutoStereoDownmix(true)
        val afterStereoOn = harness.dataStore.playerSettings.first()
        assertTrue(afterStereoOn.ttsAutoStereoDownmix)
        assertFalse(afterStereoOn.ttsSurroundAc3MixEnabled)
    }

    @Test
    fun `legacy stored preferences with both tts 5_1 AC-3 and 2_0 stereo enabled normalize to 5_1 AC-3 only`() = runBlocking {
        val harness = createHarness()
        harness.awaitInitialMigration(1)
        harness.dataStore.setSubtitlePreferredLanguage("en")

        harness.playerSettingsStore(1).edit { prefs ->
            prefs[ttsSurroundAc3MixKey] = true
            prefs[ttsAutoStereoKey] = true
        }

        val normalized = harness.dataStore.playerSettings.first()
        assertTrue(normalized.ttsSurroundAc3MixEnabled)
        assertFalse(normalized.ttsAutoStereoDownmix)
    }

    private fun createHarness(): Harness {
        val stores = ConcurrentHashMap<Pair<Int, String>, TestPreferencesDataStore>()
        val factory = mockk<ProfileDataStoreFactory>()
        every { factory.get(any(), any()) } answers {
            val profileId = firstArg<Int>()
            val feature = secondArg<String>()
            stores.computeIfAbsent(profileId to feature) { TestPreferencesDataStore() }
        }
        val activeProfileId = MutableStateFlow(1)
        val profileManager = mockk<ProfileManager>(relaxed = true) {
            every { this@mockk.activeProfileId } returns activeProfileId
        }
        val context = mockk<Context>(relaxed = true)
        val dataStore = PlayerSettingsDataStore(factory, profileManager, context)
        return Harness(dataStore, stores)
    }

    private inner class Harness(
        val dataStore: PlayerSettingsDataStore,
        private val stores: ConcurrentHashMap<Pair<Int, String>, TestPreferencesDataStore>
    ) {
        fun playerSettingsStore(profileId: Int): TestPreferencesDataStore =
            stores.computeIfAbsent(profileId to "player_settings") { TestPreferencesDataStore() }

        suspend fun awaitInitialMigration(profileId: Int) {
            withTimeout(5_000) {
                playerSettingsStore(profileId).data.first { prefs ->
                    prefs[lastMigrationKey] == true
                }
            }
        }
    }

    private class TestPreferencesDataStore(
        initial: Preferences = emptyPreferences()
    ) : DataStore<Preferences> {
        private val mutex = Mutex()
        private val state = MutableStateFlow(initial)
        override val data: Flow<Preferences> = state

        override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences {
            return mutex.withLock {
                transform(state.value).also { updated ->
                    state.value = updated
                }
            }
        }
    }
}
