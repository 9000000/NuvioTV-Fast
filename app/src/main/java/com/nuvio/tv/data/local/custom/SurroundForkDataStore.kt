package com.nuvio.tv.data.local.custom

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import com.nuvio.tv.BuildConfig
import com.nuvio.tv.core.profile.ProfileManager
import com.nuvio.tv.data.local.ProfileDataStoreFactory
import dagger.hilt.android.qualifiers.ApplicationContext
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

enum class SurroundFormatMode {
    AUTO,
    MANUAL;

    companion object {
        fun fromStoredString(value: String?): SurroundFormatMode =
            entries.firstOrNull { it.name == value } ?: AUTO
    }
}

enum class SurroundChannelTarget {
    AUTO,
    CH_2_0,
    CH_5_1,
    CH_7_1;

    companion object {
        fun fromStoredString(value: String?): SurroundChannelTarget =
            entries.firstOrNull { it.name == value } ?: AUTO
    }
}

enum class DeniedCodecHandling {
    DECODE_PCM,
    TRANSCODE_AC3;

    companion object {
        fun fromStoredString(value: String?): DeniedCodecHandling =
            entries.firstOrNull { it.name == value } ?: DECODE_PCM
    }
}

internal const val TUNNEL_STALL_MAX_AGE_MS: Long = 14L * 24 * 60 * 60 * 1000

/** A saved tunnel stall list lasts 14 days and ends with the next app update. */
internal fun tunnelStallsExpired(
    savedAtMs: Long?,
    savedAppVersion: Int?,
    nowMs: Long,
    currentAppVersion: Int,
): Boolean {
    if (savedAtMs == null || savedAppVersion == null) return true
    if (savedAppVersion != currentAppVersion) return true
    return kotlin.math.abs(nowMs - savedAtMs) > TUNNEL_STALL_MAX_AGE_MS
}

/**
 * Surround mode as stored. An install that never chose a mode but has a format switch
 * off, or transcodes denied formats, reads as MANUAL so those choices keep applying.
 */
internal fun storedSurroundFormatMode(
    storedMode: String?,
    allowSwitches: List<Boolean?>,
    storedDeniedCodecHandling: String?
): SurroundFormatMode {
    if (storedMode != null) return SurroundFormatMode.fromStoredString(storedMode)
    val hasManualChoice = allowSwitches.any { it == false } ||
        storedDeniedCodecHandling == DeniedCodecHandling.TRANSCODE_AC3.name
    return if (hasManualChoice) SurroundFormatMode.MANUAL else SurroundFormatMode.AUTO
}

/**
 * Device-local settings for the Surround / IEC 61937 / Tunneling Watchdog fork subsystem.
 * Stored in its own standalone DataStore ("custom_surround_fork") so hardware audio
 * capabilities & learned rejections never pollute upstream PlayerSettingsDataStore or
 * DeviceLocalPlayerPreferences and never leak to Supabase cloud sync.
 */
data class SurroundForkSettings(
    val useSystemPassthrough: Boolean = false,
    val surroundFormatMode: SurroundFormatMode = SurroundFormatMode.AUTO,
    val surroundChannelTarget: SurroundChannelTarget = SurroundChannelTarget.AUTO,
    val surroundTvArcSoundbar: Boolean = false,
    val allowAc3Passthrough: Boolean = true,
    val allowEac3Passthrough: Boolean = true,
    val allowTruehdPassthrough: Boolean = true,
    val allowDtsPassthrough: Boolean = true,
    val allowDtshdPassthrough: Boolean = true,
    val deniedCodecHandling: DeniedCodecHandling = DeniedCodecHandling.DECODE_PCM,
    val audioRejectionsSeen: Set<String> = emptySet(),
    val audioRejectionsConfirmed: Set<String> = emptySet(),
    val tunnelDeadAudioClasses: Set<String> = emptySet(),
    val tunnelDeadAudioSignature: String? = null,
    val tunnelFrameReportDecoders: Set<String> = emptySet()
)

@Singleton
@OptIn(ExperimentalCoroutinesApi::class)
class SurroundForkDataStore @Inject constructor(
    @ApplicationContext private val context: Context,
    private val factory: ProfileDataStoreFactory,
    private val profileManager: ProfileManager
) {
    companion object {
        const val STORE_NAME = "custom_surround_fork"
        private val migratedFlagKey = booleanPreferencesKey("migrated_from_player_settings_v1")

        val allowAc3PassthroughKey = booleanPreferencesKey("allow_ac3_passthrough")
        val allowEac3PassthroughKey = booleanPreferencesKey("allow_eac3_passthrough")
        val allowTruehdPassthroughKey = booleanPreferencesKey("allow_truehd_passthrough")
        val allowDtsPassthroughKey = booleanPreferencesKey("allow_dts_passthrough")
        val allowDtshdPassthroughKey = booleanPreferencesKey("allow_dtshd_passthrough")
        val allowDtshdPassthroughLegacyKey = booleanPreferencesKey("allow_dts_hd_passthrough")
        val useSystemPassthroughKey = booleanPreferencesKey("use_system_passthrough")
        val surroundFormatModeKey = stringPreferencesKey("surround_format_mode")
        val surroundChannelTargetKey = stringPreferencesKey("surround_channel_target")
        val surroundTvArcSoundbarKey = booleanPreferencesKey("surround_tv_arc_soundbar")
        val deniedCodecHandlingKey = stringPreferencesKey("denied_codec_handling")
        val audioRejectionsSeenKey = stringSetPreferencesKey("audio_rejections_seen")
        val audioRejectionsConfirmedKey = stringSetPreferencesKey("audio_rejections_confirmed")
        val audioRefusalEvidenceKey = stringSetPreferencesKey("audio_refusal_evidence")
        val audioRejectionResetTokenKey = stringPreferencesKey("audio_rejection_reset_token")
        val tunnelDeadAudioClassesKey = stringSetPreferencesKey("tunnel_dead_audio_classes")
        val tunnelDeadAudioSignatureKey = stringPreferencesKey("tunnel_dead_audio_signature")
        val tunnelDeadAudioSavedAtKey = longPreferencesKey("tunnel_dead_audio_saved_at_ms")
        val tunnelDeadAudioAppVersionKey = intPreferencesKey("tunnel_dead_audio_app_version")
        val tunnelFrameReportDecodersKey = stringSetPreferencesKey("tunnel_frame_report_decoders")

        private val allLegacyPlayerKeys: List<Preferences.Key<*>> = listOf(
            allowAc3PassthroughKey, allowEac3PassthroughKey, allowTruehdPassthroughKey,
            allowDtsPassthroughKey, allowDtshdPassthroughKey, allowDtshdPassthroughLegacyKey,
            useSystemPassthroughKey, surroundFormatModeKey, surroundChannelTargetKey,
            surroundTvArcSoundbarKey, deniedCodecHandlingKey, audioRejectionsSeenKey,
            audioRejectionsConfirmedKey, audioRefusalEvidenceKey, audioRejectionResetTokenKey,
            tunnelDeadAudioClassesKey, tunnelDeadAudioSignatureKey,
            tunnelDeadAudioSavedAtKey, tunnelDeadAudioAppVersionKey
        )
    }

    internal var tunnelStallClock: () -> Long = System::currentTimeMillis
    internal var tunnelStallAppVersion: () -> Int = { BuildConfig.VERSION_CODE }

    private val migratedProfiles = ConcurrentHashMap.newKeySet<Int>()

    private fun store(profileId: Int = profileManager.activeProfileId.value): DataStore<Preferences> =
        factory.get(profileId, STORE_NAME)

    private suspend fun migrateLegacyIfNeeded(profileId: Int) {
        if (!migratedProfiles.add(profileId)) return
        runCatching {
            val dstStore = store(profileId)
            val dstPrefs = dstStore.data.first()
            if (dstPrefs[migratedFlagKey] == true) return

            val legacyStore = factory.get(profileId, "player_settings")
            val legacyPrefs = legacyStore.data.first()
            val hasAnyLegacy = allLegacyPlayerKeys.any { it in legacyPrefs }

            dstStore.edit { dst ->
                if (hasAnyLegacy) {
                    legacyPrefs[allowAc3PassthroughKey]?.let { dst[allowAc3PassthroughKey] = it }
                    legacyPrefs[allowEac3PassthroughKey]?.let { dst[allowEac3PassthroughKey] = it }
                    legacyPrefs[allowTruehdPassthroughKey]?.let { dst[allowTruehdPassthroughKey] = it }
                    legacyPrefs[allowDtsPassthroughKey]?.let { dst[allowDtsPassthroughKey] = it }
                    (legacyPrefs[allowDtshdPassthroughKey] ?: legacyPrefs[allowDtshdPassthroughLegacyKey])?.let {
                        dst[allowDtshdPassthroughKey] = it
                    }
                    legacyPrefs[useSystemPassthroughKey]?.let { dst[useSystemPassthroughKey] = it }
                    legacyPrefs[surroundFormatModeKey]?.let { dst[surroundFormatModeKey] = it }
                    legacyPrefs[surroundChannelTargetKey]?.let { dst[surroundChannelTargetKey] = it }
                    legacyPrefs[surroundTvArcSoundbarKey]?.let { dst[surroundTvArcSoundbarKey] = it }
                    legacyPrefs[deniedCodecHandlingKey]?.let { dst[deniedCodecHandlingKey] = it }
                    legacyPrefs[audioRejectionsSeenKey]?.let { dst[audioRejectionsSeenKey] = it }
                    legacyPrefs[audioRejectionsConfirmedKey]?.let { dst[audioRejectionsConfirmedKey] = it }
                    legacyPrefs[audioRefusalEvidenceKey]?.let { dst[audioRefusalEvidenceKey] = it }
                    legacyPrefs[audioRejectionResetTokenKey]?.let { dst[audioRejectionResetTokenKey] = it }
                    legacyPrefs[tunnelDeadAudioClassesKey]?.let { dst[tunnelDeadAudioClassesKey] = it }
                    legacyPrefs[tunnelDeadAudioSignatureKey]?.let { dst[tunnelDeadAudioSignatureKey] = it }
                    legacyPrefs[tunnelDeadAudioSavedAtKey]?.let { dst[tunnelDeadAudioSavedAtKey] = it }
                    legacyPrefs[tunnelDeadAudioAppVersionKey]?.let { dst[tunnelDeadAudioAppVersionKey] = it }
                }
                dst[migratedFlagKey] = true
            }

            if (hasAnyLegacy) {
                legacyStore.edit { src ->
                    allLegacyPlayerKeys.forEach { src.remove(it) }
                }
            }
        }
    }

    val settings: Flow<SurroundForkSettings> = profileManager.activeProfileId.flatMapLatest { pid ->
        store(pid).data
            .onStart { migrateLegacyIfNeeded(pid) }
            .catch { e ->
                if (e is IOException) emit(emptyPreferences()) else throw e
            }
            .map { prefs ->
            val tunnelStallsRunOut = tunnelDeadAudioClassesExpired(prefs)
            SurroundForkSettings(
                useSystemPassthrough = prefs[useSystemPassthroughKey] ?: false,
                surroundFormatMode = storedSurroundFormatMode(
                    storedMode = prefs[surroundFormatModeKey],
                    allowSwitches = listOf(
                        prefs[allowAc3PassthroughKey],
                        prefs[allowEac3PassthroughKey],
                        prefs[allowTruehdPassthroughKey],
                        prefs[allowDtsPassthroughKey],
                        prefs[allowDtshdPassthroughKey] ?: prefs[allowDtshdPassthroughLegacyKey]
                    ),
                    storedDeniedCodecHandling = prefs[deniedCodecHandlingKey]
                ),
                surroundChannelTarget = SurroundChannelTarget.fromStoredString(prefs[surroundChannelTargetKey]),
                surroundTvArcSoundbar = prefs[surroundTvArcSoundbarKey] ?: false,
                allowAc3Passthrough = prefs[allowAc3PassthroughKey] ?: true,
                allowEac3Passthrough = prefs[allowEac3PassthroughKey] ?: true,
                allowTruehdPassthrough = prefs[allowTruehdPassthroughKey] ?: true,
                allowDtsPassthrough = prefs[allowDtsPassthroughKey] ?: true,
                allowDtshdPassthrough = prefs[allowDtshdPassthroughKey]
                    ?: prefs[allowDtshdPassthroughLegacyKey]
                    ?: true,
                deniedCodecHandling = DeniedCodecHandling.fromStoredString(prefs[deniedCodecHandlingKey]),
                audioRejectionsSeen = prefs[audioRejectionsSeenKey] ?: emptySet(),
                audioRejectionsConfirmed = prefs[audioRejectionsConfirmedKey] ?: emptySet(),
                tunnelDeadAudioClasses = if (tunnelStallsRunOut) emptySet() else (prefs[tunnelDeadAudioClassesKey] ?: emptySet()),
                tunnelDeadAudioSignature = if (tunnelStallsRunOut) null else prefs[tunnelDeadAudioSignatureKey],
                tunnelFrameReportDecoders = prefs[tunnelFrameReportDecodersKey] ?: emptySet()
            )
        }
    }

    val tunnelFrameReportDecoders: Flow<Set<String>> = settings.map { it.tunnelFrameReportDecoders }

    suspend fun addTunnelFrameReportDecoder(key: String) {
        if (key.isBlank()) return
        store().edit { prefs ->
            val current = prefs[tunnelFrameReportDecodersKey] ?: emptySet()
            if (key !in current) {
                prefs[tunnelFrameReportDecodersKey] = current + key
            }
        }
    }

    suspend fun recordTunnelDeadAudioClass(audioClass: String, signature: String) {
        store().edit { prefs ->
            val sameChain = prefs[tunnelDeadAudioSignatureKey] == signature
            val keep = sameChain && !tunnelDeadAudioClassesExpired(prefs)
            val current = if (keep) prefs[tunnelDeadAudioClassesKey] ?: emptySet() else emptySet()
            prefs[tunnelDeadAudioClassesKey] = current + audioClass
            prefs[tunnelDeadAudioSignatureKey] = signature
            prefs[tunnelDeadAudioSavedAtKey] = tunnelStallClock()
            prefs[tunnelDeadAudioAppVersionKey] = tunnelStallAppVersion()
        }
    }

    suspend fun clearTunnelDeadAudioClasses() {
        store().edit { prefs -> removeTunnelDeadAudioClasses(prefs) }
    }

    suspend fun expireTunnelDeadAudioClasses(): Set<String> {
        val prefs = store().data.first()
        if (!tunnelDeadAudioClassesExpired(prefs)) return emptySet()
        var expired = emptySet<String>()
        store().edit { current ->
            if (tunnelDeadAudioClassesExpired(current)) {
                expired = current[tunnelDeadAudioClassesKey] ?: emptySet()
                removeTunnelDeadAudioClasses(current)
            }
        }
        return expired
    }

    private fun tunnelDeadAudioClassesExpired(prefs: Preferences): Boolean =
        !prefs[tunnelDeadAudioClassesKey].isNullOrEmpty() && tunnelStallsExpired(
            savedAtMs = prefs[tunnelDeadAudioSavedAtKey],
            savedAppVersion = prefs[tunnelDeadAudioAppVersionKey],
            nowMs = tunnelStallClock(),
            currentAppVersion = tunnelStallAppVersion()
        )

    private fun removeTunnelDeadAudioClasses(prefs: MutablePreferences) {
        prefs.remove(tunnelDeadAudioClassesKey)
        prefs.remove(tunnelDeadAudioSignatureKey)
        prefs.remove(tunnelDeadAudioSavedAtKey)
        prefs.remove(tunnelDeadAudioAppVersionKey)
    }

    suspend fun setUseSystemPassthrough(enabled: Boolean) {
        store().edit { it[useSystemPassthroughKey] = enabled }
    }

    suspend fun setSurroundFormatMode(mode: SurroundFormatMode) {
        store().edit { it[surroundFormatModeKey] = mode.name }
    }

    suspend fun setSurroundChannelTarget(target: SurroundChannelTarget) {
        store().edit { it[surroundChannelTargetKey] = target.name }
    }

    suspend fun setSurroundTvArcSoundbar(enabled: Boolean) {
        store().edit { it[surroundTvArcSoundbarKey] = enabled }
    }

    private fun pinSurroundFormatMode(prefs: MutablePreferences) {
        if (prefs[surroundFormatModeKey] != null) return
        prefs[surroundFormatModeKey] = storedSurroundFormatMode(
            storedMode = null,
            allowSwitches = listOf(
                prefs[allowAc3PassthroughKey],
                prefs[allowEac3PassthroughKey],
                prefs[allowTruehdPassthroughKey],
                prefs[allowDtsPassthroughKey],
                prefs[allowDtshdPassthroughKey] ?: prefs[allowDtshdPassthroughLegacyKey]
            ),
            storedDeniedCodecHandling = prefs[deniedCodecHandlingKey]
        ).name
    }

    suspend fun setAllowAc3Passthrough(enabled: Boolean) {
        store().edit { prefs ->
            pinSurroundFormatMode(prefs)
            prefs[allowAc3PassthroughKey] = enabled
        }
    }

    suspend fun setAllowEac3Passthrough(enabled: Boolean) {
        store().edit { prefs ->
            pinSurroundFormatMode(prefs)
            prefs[allowEac3PassthroughKey] = enabled
        }
    }

    suspend fun setAllowTruehdPassthrough(enabled: Boolean) {
        store().edit { prefs ->
            pinSurroundFormatMode(prefs)
            prefs[allowTruehdPassthroughKey] = enabled
        }
    }

    suspend fun setAllowDtsPassthrough(enabled: Boolean) {
        store().edit { prefs ->
            pinSurroundFormatMode(prefs)
            prefs[allowDtsPassthroughKey] = enabled
        }
    }

    suspend fun setAllowDtshdPassthrough(enabled: Boolean) {
        store().edit { prefs ->
            pinSurroundFormatMode(prefs)
            prefs[allowDtshdPassthroughKey] = enabled
            prefs.remove(allowDtshdPassthroughLegacyKey)
        }
    }

    suspend fun setDeniedCodecHandling(handling: DeniedCodecHandling) {
        store().edit { prefs ->
            pinSurroundFormatMode(prefs)
            prefs[deniedCodecHandlingKey] = handling.name
        }
    }

    suspend fun recordAudioRejection(routeKey: String, formatGroup: String) {
        val entry = "$routeKey::$formatGroup"
        store().edit { prefs ->
            val confirmed = prefs[audioRejectionsConfirmedKey] ?: emptySet()
            prefs[audioRejectionsConfirmedKey] = confirmed + entry
            prefs.remove(audioRejectionsSeenKey)
        }
    }

    suspend fun audioRefusalEvidence(): Set<String> = store().data.first()[audioRefusalEvidenceKey] ?: emptySet()

    suspend fun saveAudioRefusalEvidence(records: Set<String>) {
        store().edit { prefs ->
            if (records.isEmpty()) prefs.remove(audioRefusalEvidenceKey) else prefs[audioRefusalEvidenceKey] = records
        }
    }

    suspend fun clearAudioRejection(entry: String) {
        store().edit { prefs ->
            val confirmed = prefs[audioRejectionsConfirmedKey] ?: emptySet()
            if (entry in confirmed) prefs[audioRejectionsConfirmedKey] = confirmed - entry
        }
    }

    suspend fun clearLearnedAudioRejections() {
        store().edit { prefs -> prefs.removeLearnedAudioRejections() }
    }

    private fun MutablePreferences.removeLearnedAudioRejections() {
        remove(audioRejectionsSeenKey)
        remove(audioRejectionsConfirmedKey)
        remove(audioRefusalEvidenceKey)
    }

    suspend fun consumeAudioRejectionReset(token: String): Boolean {
        if (token.isBlank() || token == "0" || token.length > 64) return false
        var consumed = false
        store().edit { prefs ->
            if (prefs[audioRejectionResetTokenKey] != token) {
                prefs.removeLearnedAudioRejections()
                prefs[audioRejectionResetTokenKey] = token
                consumed = true
            }
        }
        return consumed
    }
}
