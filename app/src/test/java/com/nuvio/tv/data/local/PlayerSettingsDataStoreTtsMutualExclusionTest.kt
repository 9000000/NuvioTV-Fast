package com.nuvio.tv.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import com.nuvio.tv.core.profile.ProfileManager
import com.nuvio.tv.data.local.custom.TtsSettingsDataStore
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
    private val ttsAutoStereoKey = TtsSettingsDataStore.ttsAutoStereoDownmixKey
    private val ttsSurroundAc3MixKey = TtsSettingsDataStore.ttsSurroundAc3MixEnabledKey

    @Test
    fun `enabling tts 5_1 AC-3 mix automatically disables tts 2_0 stereo without touching upstream audio settings`() = runBlocking {
        val harness = createHarness()
        harness.awaitInitialMigration(1)
        harness.playerDataStore.setSubtitlePreferredLanguage("en")

        // Configure upstream audio settings to verify they stay untouched.
        harness.playerDataStore.setTunnelingEnabled(true)
        harness.playerDataStore.setDownmixEnabled(true)
        harness.playerDataStore.setForceOpticalPassthrough(true)

        val initial = harness.ttsDataStore.settings.first()
        assertTrue(initial.autoStereoDownmix)
        assertFalse(initial.surroundAc3MixEnabled)

        harness.ttsDataStore.setTtsSurroundAc3MixEnabled(true)

        val afterAc3On = harness.ttsDataStore.settings.first()
        val upstreamAfter = harness.playerDataStore.playerSettings.first()
        assertTrue(afterAc3On.surroundAc3MixEnabled)
        assertFalse(afterAc3On.autoStereoDownmix)
        assertTrue(upstreamAfter.tunnelingEnabled)
        assertTrue(upstreamAfter.downmixEnabled)
        assertTrue(upstreamAfter.forceOpticalPassthrough)

        // Turning 5.1 AC-3 mix off must not unexpectedly re-enable 2.0 stereo.
        harness.ttsDataStore.setTtsSurroundAc3MixEnabled(false)
        val afterAc3Off = harness.ttsDataStore.settings.first()
        assertFalse(afterAc3Off.surroundAc3MixEnabled)
        assertFalse(afterAc3Off.autoStereoDownmix)
    }

    @Test
    fun `enabling tts 2_0 stereo automatically disables tts 5_1 AC-3 mix`() = runBlocking {
        val harness = createHarness()

        harness.ttsDataStore.setTtsSurroundAc3MixEnabled(true)
        assertTrue(harness.ttsDataStore.settings.first().surroundAc3MixEnabled)
        assertFalse(harness.ttsDataStore.settings.first().autoStereoDownmix)

        harness.ttsDataStore.setTtsAutoStereoDownmix(true)
        val afterStereoOn = harness.ttsDataStore.settings.first()
        assertTrue(afterStereoOn.autoStereoDownmix)
        assertFalse(afterStereoOn.surroundAc3MixEnabled)
    }

    @Test
    fun `legacy stored preferences with both tts 5_1 AC-3 and 2_0 stereo enabled normalize to 5_1 AC-3 only`() = runBlocking {
        val harness = createHarness()

        harness.ttsPreferencesStore(1).edit { prefs ->
            prefs[ttsSurroundAc3MixKey] = true
            prefs[ttsAutoStereoKey] = true
        }

        val normalized = harness.ttsDataStore.settings.first()
        assertTrue(normalized.surroundAc3MixEnabled)
        assertFalse(normalized.autoStereoDownmix)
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
        val tempFilesDir = java.io.File(System.getProperty("java.io.tmpdir"), "nuvio_tts_mutual_test")
        val context = mockk<Context>(relaxed = true) {
            every { filesDir } returns tempFilesDir
            every { applicationContext } returns this
        }
        val playerDataStore = PlayerSettingsDataStore(factory, profileManager, context)
        val ttsDataStore = TtsSettingsDataStore(factory, profileManager)
        return Harness(playerDataStore, ttsDataStore, stores)
    }

    private inner class Harness(
        val playerDataStore: PlayerSettingsDataStore,
        val ttsDataStore: TtsSettingsDataStore,
        private val stores: ConcurrentHashMap<Pair<Int, String>, TestPreferencesDataStore>
    ) {
        fun playerSettingsStore(profileId: Int): TestPreferencesDataStore =
            stores.computeIfAbsent(profileId to "player_settings") { TestPreferencesDataStore() }

        fun ttsPreferencesStore(profileId: Int): TestPreferencesDataStore =
            stores.computeIfAbsent(profileId to TtsSettingsDataStore.FEATURE) { TestPreferencesDataStore() }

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
