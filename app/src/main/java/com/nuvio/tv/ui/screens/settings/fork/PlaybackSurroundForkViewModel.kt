package com.nuvio.tv.ui.screens.settings.fork

import androidx.lifecycle.ViewModel
import androidx.media3.common.util.UnstableApi
import com.nuvio.tv.data.local.PlayerSettings
import com.nuvio.tv.data.local.PlayerSettingsDataStore
import com.nuvio.tv.data.local.custom.DeniedCodecHandling
import com.nuvio.tv.data.local.custom.SurroundChannelTarget
import com.nuvio.tv.data.local.custom.SurroundForkDataStore
import com.nuvio.tv.data.local.custom.SurroundForkSettings
import com.nuvio.tv.data.local.custom.SurroundFormatMode
import com.nuvio.tv.ui.screens.player.PlayerTunnelAvSyncPolicy
import com.nuvio.tv.ui.screens.player.iec.PlatformIecAudioTrackFactory
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import javax.inject.Inject

enum class IecProbeFeedback { STARTED, AVAILABLE, UNAVAILABLE }

/**
 * Isolated ViewModel for the Surround / IEC 61937 / Tunneling Watchdog fork subsystem (1B),
 * backed by [SurroundForkDataStore].
 */
@UnstableApi
@HiltViewModel
class PlaybackSurroundForkViewModel @Inject constructor(
    private val surroundForkDataStore: SurroundForkDataStore,
    private val playerSettingsDataStore: PlayerSettingsDataStore
) : ViewModel() {

    val surroundSettings: Flow<SurroundForkSettings> = surroundForkDataStore.settings
    val playerSettings: Flow<PlayerSettings> = playerSettingsDataStore.playerSettings

    private val _iecProbeFeedback = MutableSharedFlow<IecProbeFeedback>(extraBufferCapacity = 4)
    val iecProbeFeedback: SharedFlow<IecProbeFeedback> = _iecProbeFeedback

    suspend fun setUseSystemPassthrough(enabled: Boolean) {
        surroundForkDataStore.setUseSystemPassthrough(enabled)
    }

    fun resetIecPassthroughProbe() {
        _iecProbeFeedback.tryEmit(IecProbeFeedback.STARTED)
        PlatformIecAudioTrackFactory.resetIec61937Probe { usable ->
            _iecProbeFeedback.tryEmit(
                if (usable) IecProbeFeedback.AVAILABLE else IecProbeFeedback.UNAVAILABLE
            )
        }
    }

    suspend fun setSurroundFormatMode(mode: SurroundFormatMode) {
        surroundForkDataStore.setSurroundFormatMode(mode)
    }

    suspend fun setAllowAc3Passthrough(enabled: Boolean) {
        surroundForkDataStore.setAllowAc3Passthrough(enabled)
    }

    suspend fun setAllowEac3Passthrough(enabled: Boolean) {
        surroundForkDataStore.setAllowEac3Passthrough(enabled)
    }

    suspend fun setAllowTruehdPassthrough(enabled: Boolean) {
        surroundForkDataStore.setAllowTruehdPassthrough(enabled)
    }

    suspend fun setAllowDtsPassthrough(enabled: Boolean) {
        surroundForkDataStore.setAllowDtsPassthrough(enabled)
    }

    suspend fun setAllowDtshdPassthrough(enabled: Boolean) {
        surroundForkDataStore.setAllowDtshdPassthrough(enabled)
    }

    suspend fun setTranscodeDeniedToAc3(enabled: Boolean) {
        surroundForkDataStore.setDeniedCodecHandling(
            if (enabled) DeniedCodecHandling.TRANSCODE_AC3 else DeniedCodecHandling.DECODE_PCM
        )
    }

    suspend fun forgetLearnedAudioRejections() {
        surroundForkDataStore.clearLearnedAudioRejections()
    }

    suspend fun forgetTunnelStalls() {
        PlayerTunnelAvSyncPolicy.resetMemo()
        surroundForkDataStore.clearTunnelDeadAudioClasses()
    }

    suspend fun setSurroundChannelTarget(target: SurroundChannelTarget) {
        surroundForkDataStore.setSurroundChannelTarget(target)
    }

    suspend fun setSurroundTvArcSoundbar(enabled: Boolean) {
        surroundForkDataStore.setSurroundTvArcSoundbar(enabled)
    }
}
