package com.nuvio.tv.data.local.custom

import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.nuvio.tv.core.profile.ProfileManager
import com.nuvio.tv.data.local.ProfileDataStoreFactory
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Isolated settings model for Google Offline Subtitle TTS (2.0 Stereo & 5.1 AC-3 Mix).
 * Stored in its own profile-scoped DataStore ("custom_tts_settings") so TTS keys never
 * pollute upstream PlayerSettingsDataStore or leak into Supabase cloud sync.
 */
data class TtsSettings(
    val enabled: Boolean = false,
    val voiceName: String? = null,
    val allowNetworkVoiceFallback: Boolean = false,
    val movieVolume: Float = TtsSettingsDataStore.DEFAULT_MOVIE_VOLUME,
    val voiceVolume: Float = TtsSettingsDataStore.DEFAULT_VOICE_VOLUME,
    val baseSpeed: Float = TtsSettingsDataStore.DEFAULT_BASE_SPEED,
    val pitch: Float = TtsSettingsDataStore.DEFAULT_PITCH,
    val autoSpeedEnabled: Boolean = true,
    val maxAutoSpeed: Float = TtsSettingsDataStore.DEFAULT_MAX_AUTO_SPEED,
    val waitForCueCompletion: Boolean = false,
    val transliterateEnglishNames: Boolean = true,
    val hideSubtitlesWhenEnabled: Boolean = false,
    val autoStereoDownmix: Boolean = true,
    val surroundAc3MixEnabled: Boolean = false,
    val surroundDuckVolume: Float = TtsSettingsDataStore.DEFAULT_SURROUND_DUCK_VOLUME,
    val surroundLeadMs: Int = TtsSettingsDataStore.DEFAULT_SURROUND_LEAD_MS
)

@Singleton
@OptIn(ExperimentalCoroutinesApi::class)
class TtsSettingsDataStore @Inject constructor(
    private val factory: ProfileDataStoreFactory,
    private val profileManager: ProfileManager
) {
    companion object {
        const val FEATURE = "custom_tts_settings"
        private const val LEGACY_PLAYER_SETTINGS_FEATURE = "player_settings"
        private val migratedFlagKey = booleanPreferencesKey("migrated_from_player_settings_v1")

        const val MIN_VOLUME = 0.0f
        const val MAX_VOLUME = 1.0f
        const val DEFAULT_MOVIE_VOLUME = 0.25f
        const val DEFAULT_VOICE_VOLUME = 1.0f
        const val DEFAULT_SURROUND_DUCK_VOLUME = 0.65f
        const val MIN_BASE_SPEED = 0.7f
        const val MAX_BASE_SPEED = 2.0f
        const val DEFAULT_BASE_SPEED = 1.4f
        const val MIN_PITCH = 0.6f
        const val MAX_PITCH = 1.5f
        const val DEFAULT_PITCH = 1.0f
        const val MIN_MAX_AUTO_SPEED = 1.4f
        const val MAX_MAX_AUTO_SPEED = 3.0f
        const val DEFAULT_MAX_AUTO_SPEED = 2.5f
        const val MIN_SURROUND_LEAD_MS = 0
        const val MAX_SURROUND_LEAD_MS = 2000
        const val DEFAULT_SURROUND_LEAD_MS = 700

        fun clampVolume(value: Float, fallback: Float): Float =
            if (value.isFinite()) value.coerceIn(MIN_VOLUME, MAX_VOLUME) else fallback

        fun clampBaseSpeed(value: Float): Float =
            if (value.isFinite()) value.coerceIn(MIN_BASE_SPEED, MAX_BASE_SPEED) else DEFAULT_BASE_SPEED

        fun clampPitch(value: Float): Float =
            if (value.isFinite()) value.coerceIn(MIN_PITCH, MAX_PITCH) else DEFAULT_PITCH

        fun clampMaxAutoSpeed(value: Float): Float =
            if (value.isFinite()) value.coerceIn(MIN_MAX_AUTO_SPEED, MAX_MAX_AUTO_SPEED) else DEFAULT_MAX_AUTO_SPEED

        fun clampSurroundLeadMs(value: Int): Int =
            value.coerceIn(MIN_SURROUND_LEAD_MS, MAX_SURROUND_LEAD_MS)

        val ttsEnabledKey = booleanPreferencesKey("tts_enabled")
        val ttsVoiceNameKey = stringPreferencesKey("tts_voice_name")
        val ttsAllowNetworkVoiceFallbackKey = booleanPreferencesKey("tts_allow_network_voice_fallback")
        val ttsMovieVolumeKey = floatPreferencesKey("tts_movie_volume")
        val ttsVoiceVolumeKey = floatPreferencesKey("tts_voice_volume")
        val ttsBaseSpeedKey = floatPreferencesKey("tts_base_speed")
        val ttsPitchKey = floatPreferencesKey("tts_pitch")
        val ttsAutoSpeedEnabledKey = booleanPreferencesKey("tts_auto_speed_enabled")
        val ttsMaxAutoSpeedKey = floatPreferencesKey("tts_max_auto_speed")
        val ttsWaitForCueCompletionKey = booleanPreferencesKey("tts_wait_for_cue_completion")
        val ttsTransliterateEnglishNamesKey = booleanPreferencesKey("tts_transliterate_english_names")
        val ttsHideSubtitlesWhenEnabledKey = booleanPreferencesKey("tts_hide_subtitles_when_enabled")
        val ttsAutoStereoDownmixKey = booleanPreferencesKey("tts_auto_stereo_downmix")
        val ttsSurroundAc3MixEnabledKey = booleanPreferencesKey("tts_surround_ac3_mix_enabled")
        val ttsSurroundDuckVolumeKey = floatPreferencesKey("tts_surround_duck_volume")
        val ttsSurroundLeadMsKey = intPreferencesKey("tts_surround_lead_ms")

        private val allLegacyKeys: List<Preferences.Key<*>> = listOf(
            ttsEnabledKey, ttsVoiceNameKey, ttsAllowNetworkVoiceFallbackKey,
            ttsMovieVolumeKey, ttsVoiceVolumeKey, ttsBaseSpeedKey, ttsPitchKey,
            ttsAutoSpeedEnabledKey, ttsMaxAutoSpeedKey, ttsWaitForCueCompletionKey,
            ttsTransliterateEnglishNamesKey, ttsHideSubtitlesWhenEnabledKey,
            ttsAutoStereoDownmixKey, ttsSurroundAc3MixEnabledKey,
            ttsSurroundDuckVolumeKey, ttsSurroundLeadMsKey
        )
    }

    private val migratedProfiles = ConcurrentHashMap.newKeySet<Int>()

    private fun store(profileId: Int = profileManager.activeProfileId.value) =
        factory.get(profileId, FEATURE)

    private suspend fun migrateLegacyIfNeeded(profileId: Int) {
        if (!migratedProfiles.add(profileId)) return
        runCatching {
            val targetStore = factory.get(profileId, FEATURE)
            val targetPrefs = targetStore.data.first()
            if (targetPrefs[migratedFlagKey] == true) return

            val legacyStore = factory.get(profileId, LEGACY_PLAYER_SETTINGS_FEATURE)
            val legacyPrefs = legacyStore.data.first()
            val hasAnyLegacy = allLegacyKeys.any { it in legacyPrefs }

            targetStore.edit { dst ->
                if (hasAnyLegacy) {
                    legacyPrefs[ttsEnabledKey]?.let { dst[ttsEnabledKey] = it }
                    legacyPrefs[ttsVoiceNameKey]?.let { dst[ttsVoiceNameKey] = it }
                    legacyPrefs[ttsAllowNetworkVoiceFallbackKey]?.let { dst[ttsAllowNetworkVoiceFallbackKey] = it }
                    legacyPrefs[ttsMovieVolumeKey]?.let { dst[ttsMovieVolumeKey] = it }
                    legacyPrefs[ttsVoiceVolumeKey]?.let { dst[ttsVoiceVolumeKey] = it }
                    legacyPrefs[ttsBaseSpeedKey]?.let { dst[ttsBaseSpeedKey] = it }
                    legacyPrefs[ttsPitchKey]?.let { dst[ttsPitchKey] = it }
                    legacyPrefs[ttsAutoSpeedEnabledKey]?.let { dst[ttsAutoSpeedEnabledKey] = it }
                    legacyPrefs[ttsMaxAutoSpeedKey]?.let { dst[ttsMaxAutoSpeedKey] = it }
                    legacyPrefs[ttsWaitForCueCompletionKey]?.let { dst[ttsWaitForCueCompletionKey] = it }
                    legacyPrefs[ttsTransliterateEnglishNamesKey]?.let { dst[ttsTransliterateEnglishNamesKey] = it }
                    legacyPrefs[ttsHideSubtitlesWhenEnabledKey]?.let { dst[ttsHideSubtitlesWhenEnabledKey] = it }
                    legacyPrefs[ttsAutoStereoDownmixKey]?.let { dst[ttsAutoStereoDownmixKey] = it }
                    legacyPrefs[ttsSurroundAc3MixEnabledKey]?.let { dst[ttsSurroundAc3MixEnabledKey] = it }
                    legacyPrefs[ttsSurroundDuckVolumeKey]?.let { dst[ttsSurroundDuckVolumeKey] = it }
                    legacyPrefs[ttsSurroundLeadMsKey]?.let { dst[ttsSurroundLeadMsKey] = it }
                }
                dst[migratedFlagKey] = true
            }

            if (hasAnyLegacy) {
                // Scrub migrated TTS keys from upstream player_settings so they never leak to Supabase sync
                legacyStore.edit { src ->
                    allLegacyKeys.forEach { src.remove(it) }
                }
            }
        }
    }

    val settings: Flow<TtsSettings> = profileManager.activeProfileId.flatMapLatest { pid ->
        factory.get(pid, FEATURE).data
            .onStart { migrateLegacyIfNeeded(pid) }
            .catch { e ->
                if (e is IOException) emit(emptyPreferences()) else throw e
            }
            .map(::mapPreferences)
    }

    private fun mapPreferences(prefs: Preferences): TtsSettings {
        val ac3Mix = prefs[ttsSurroundAc3MixEnabledKey] ?: false
        return TtsSettings(
            enabled = prefs[ttsEnabledKey] ?: false,
            voiceName = prefs[ttsVoiceNameKey]?.takeIf { it.isNotBlank() },
            allowNetworkVoiceFallback = prefs[ttsAllowNetworkVoiceFallbackKey] ?: false,
            movieVolume = clampVolume(
                value = prefs[ttsMovieVolumeKey] ?: DEFAULT_MOVIE_VOLUME,
                fallback = DEFAULT_MOVIE_VOLUME
            ),
            voiceVolume = clampVolume(
                value = prefs[ttsVoiceVolumeKey] ?: DEFAULT_VOICE_VOLUME,
                fallback = DEFAULT_VOICE_VOLUME
            ),
            baseSpeed = clampBaseSpeed(
                prefs[ttsBaseSpeedKey] ?: DEFAULT_BASE_SPEED
            ),
            pitch = clampPitch(
                prefs[ttsPitchKey] ?: DEFAULT_PITCH
            ),
            autoSpeedEnabled = prefs[ttsAutoSpeedEnabledKey] ?: true,
            maxAutoSpeed = clampMaxAutoSpeed(
                prefs[ttsMaxAutoSpeedKey] ?: DEFAULT_MAX_AUTO_SPEED
            ),
            waitForCueCompletion = prefs[ttsWaitForCueCompletionKey] ?: false,
            transliterateEnglishNames = prefs[ttsTransliterateEnglishNamesKey] ?: true,
            hideSubtitlesWhenEnabled = prefs[ttsHideSubtitlesWhenEnabledKey] ?: false,
            autoStereoDownmix = if (ac3Mix) false else (prefs[ttsAutoStereoDownmixKey] ?: true),
            surroundAc3MixEnabled = ac3Mix,
            surroundDuckVolume = clampVolume(
                value = prefs[ttsSurroundDuckVolumeKey] ?: DEFAULT_SURROUND_DUCK_VOLUME,
                fallback = DEFAULT_SURROUND_DUCK_VOLUME
            ),
            surroundLeadMs = clampSurroundLeadMs(
                prefs[ttsSurroundLeadMsKey] ?: DEFAULT_SURROUND_LEAD_MS
            )
        )
    }

    suspend fun setTtsEnabled(enabled: Boolean) {
        store().edit { it[ttsEnabledKey] = enabled }
    }

    suspend fun setTtsVoiceName(voiceName: String?) {
        store().edit { prefs ->
            val normalized = voiceName?.trim()?.takeIf { it.isNotEmpty() }
            if (normalized != null) prefs[ttsVoiceNameKey] = normalized
            else prefs.remove(ttsVoiceNameKey)
        }
    }

    suspend fun setTtsAllowNetworkVoiceFallback(enabled: Boolean) {
        store().edit { it[ttsAllowNetworkVoiceFallbackKey] = enabled }
    }

    suspend fun setTtsMovieVolume(volume: Float) {
        store().edit {
            it[ttsMovieVolumeKey] = clampVolume(
                value = volume,
                fallback = DEFAULT_MOVIE_VOLUME
            )
        }
    }

    suspend fun setTtsVoiceVolume(volume: Float) {
        store().edit {
            it[ttsVoiceVolumeKey] = clampVolume(
                value = volume,
                fallback = DEFAULT_VOICE_VOLUME
            )
        }
    }

    suspend fun setTtsBaseSpeed(speed: Float) {
        store().edit { it[ttsBaseSpeedKey] = clampBaseSpeed(speed) }
    }

    suspend fun setTtsPitch(pitch: Float) {
        store().edit { it[ttsPitchKey] = clampPitch(pitch) }
    }

    suspend fun setTtsAutoSpeedEnabled(enabled: Boolean) {
        store().edit { it[ttsAutoSpeedEnabledKey] = enabled }
    }

    suspend fun setTtsMaxAutoSpeed(speed: Float) {
        store().edit { it[ttsMaxAutoSpeedKey] = clampMaxAutoSpeed(speed) }
    }

    suspend fun setTtsWaitForCueCompletion(enabled: Boolean) {
        store().edit { it[ttsWaitForCueCompletionKey] = enabled }
    }

    suspend fun setTtsTransliterateEnglishNames(enabled: Boolean) {
        store().edit { it[ttsTransliterateEnglishNamesKey] = enabled }
    }

    suspend fun setTtsHideSubtitlesWhenEnabled(enabled: Boolean) {
        store().edit { it[ttsHideSubtitlesWhenEnabledKey] = enabled }
    }

    suspend fun setTtsAutoStereoDownmix(enabled: Boolean) {
        store().edit { prefs ->
            prefs[ttsAutoStereoDownmixKey] = enabled
            if (enabled) prefs[ttsSurroundAc3MixEnabledKey] = false
        }
    }

    suspend fun setTtsSurroundAc3MixEnabled(enabled: Boolean) {
        store().edit { prefs ->
            prefs[ttsSurroundAc3MixEnabledKey] = enabled
            if (enabled) prefs[ttsAutoStereoDownmixKey] = false
        }
    }

    suspend fun setTtsSurroundDuckVolume(volume: Float) {
        store().edit {
            it[ttsSurroundDuckVolumeKey] = clampVolume(
                value = volume,
                fallback = DEFAULT_SURROUND_DUCK_VOLUME
            )
        }
    }

    suspend fun setTtsSurroundLeadMs(leadMs: Int) {
        store().edit { it[ttsSurroundLeadMsKey] = clampSurroundLeadMs(leadMs) }
    }
}
