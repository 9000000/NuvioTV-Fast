package com.nuvio.tv.ui.screens.settings.fork

import android.content.Context
import androidx.lifecycle.ViewModel
import com.nuvio.tv.core.tts.GoogleTtsAvailability
import com.nuvio.tv.core.tts.GoogleTtsVoiceInfo
import com.nuvio.tv.core.tts.SubtitleTtsCoordinator
import com.nuvio.tv.data.local.PlayerSettings
import com.nuvio.tv.data.local.PlayerSettingsDataStore
import com.nuvio.tv.data.local.custom.SurroundForkDataStore
import com.nuvio.tv.data.local.custom.SurroundForkSettings
import com.nuvio.tv.data.local.custom.TtsSettings
import com.nuvio.tv.data.local.custom.TtsSettingsDataStore
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject

/**
 * Isolated ViewModel for Offline Subtitle Narration (Google TTS) settings inside
 * the Extensions hub, backed by [TtsSettingsDataStore] so upstream PlaybackSettingsViewModel
 * requires zero TTS hooks.
 */
@HiltViewModel
class PlaybackTtsViewModel @Inject constructor(
    private val ttsSettingsDataStore: TtsSettingsDataStore,
    private val playerSettingsDataStore: PlayerSettingsDataStore,
    private val surroundForkDataStore: SurroundForkDataStore,
    private val subtitleTtsCoordinator: SubtitleTtsCoordinator,
    @ApplicationContext private val context: Context
) : ViewModel() {

    val ttsSettings: Flow<TtsSettings> = ttsSettingsDataStore.settings
    val playerSettings: Flow<PlayerSettings> = playerSettingsDataStore.playerSettings
    val surroundSettings: Flow<SurroundForkSettings> = surroundForkDataStore.settings
    val ttsVoices: StateFlow<List<GoogleTtsVoiceInfo>> = subtitleTtsCoordinator.voices
    val ttsAvailability: StateFlow<GoogleTtsAvailability> = subtitleTtsCoordinator.availability

    suspend fun setTtsEnabled(enabled: Boolean) = ttsSettingsDataStore.setTtsEnabled(enabled)
    suspend fun setTtsVoiceName(voiceName: String?) = ttsSettingsDataStore.setTtsVoiceName(voiceName)
    suspend fun setTtsAllowNetworkVoiceFallback(allowed: Boolean) = ttsSettingsDataStore.setTtsAllowNetworkVoiceFallback(allowed)
    suspend fun setTtsMovieVolume(volume: Float) = ttsSettingsDataStore.setTtsMovieVolume(volume)
    suspend fun setTtsVoiceVolume(volume: Float) = ttsSettingsDataStore.setTtsVoiceVolume(volume)
    suspend fun setTtsBaseSpeed(speed: Float) = ttsSettingsDataStore.setTtsBaseSpeed(speed)
    suspend fun setTtsPitch(pitch: Float) = ttsSettingsDataStore.setTtsPitch(pitch)
    suspend fun setTtsAutoSpeedEnabled(enabled: Boolean) = ttsSettingsDataStore.setTtsAutoSpeedEnabled(enabled)
    suspend fun setTtsMaxAutoSpeed(maxSpeed: Float) = ttsSettingsDataStore.setTtsMaxAutoSpeed(maxSpeed)
    suspend fun setTtsWaitForCueCompletion(waitForCue: Boolean) = ttsSettingsDataStore.setTtsWaitForCueCompletion(waitForCue)
    suspend fun setTtsTransliterateEnglishNames(enabled: Boolean) = ttsSettingsDataStore.setTtsTransliterateEnglishNames(enabled)
    suspend fun setTtsHideSubtitlesWhenEnabled(hideSubtitles: Boolean) = ttsSettingsDataStore.setTtsHideSubtitlesWhenEnabled(hideSubtitles)
    suspend fun setTtsAutoStereoDownmix(enabled: Boolean) = ttsSettingsDataStore.setTtsAutoStereoDownmix(enabled)
    suspend fun setTtsSurroundAc3MixEnabled(enabled: Boolean) = ttsSettingsDataStore.setTtsSurroundAc3MixEnabled(enabled)
    suspend fun setTtsSurroundDuckVolume(volume: Float) = ttsSettingsDataStore.setTtsSurroundDuckVolume(volume)
    suspend fun setTtsSurroundLeadMs(leadMs: Int) = ttsSettingsDataStore.setTtsSurroundLeadMs(leadMs)

    fun previewTtsVoice(sampleText: String? = null) {
        if (sampleText != null) {
            subtitleTtsCoordinator.previewVoice(sampleText = sampleText)
        } else {
            subtitleTtsCoordinator.previewVoice()
        }
    }

    fun openOfflineVoiceDataInstaller(): Boolean =
        subtitleTtsCoordinator.openOfflineVoiceDataInstaller(context)
}
