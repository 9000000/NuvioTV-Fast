package com.nuvio.tv.features.livetv

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

@OptIn(UnstableApi::class)
@Singleton
class LiveTvPlaybackController @Inject constructor(
    @param:ApplicationContext private val context: Context
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var _player: ExoPlayer? = null
    val player: ExoPlayer? get() = _player

    private val _state = MutableStateFlow(LivePlaybackState())
    val state: StateFlow<LivePlaybackState> = _state.asStateFlow()

    private var currentChannel: LiveTvChannel? = null
    private var sourceChannel: LiveTvChannel? = null
    val playingChannel: LiveTvChannel? get() = currentChannel

    companion object {
        @Volatile
        private var INSTANCE: LiveTvPlaybackController? = null

        fun getInstance(context: Context): LiveTvPlaybackController =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: LiveTvPlaybackController(context.applicationContext).also { INSTANCE = it }
            }
    }

    private var currentUrl: String? = null
    private var currentOverrideUrl: String? = null
    val playingUrl: String? get() = currentUrl

    private var attachCount = 0
    internal val activeAttachCount: Int get() = attachCount
    private var playJob: Job? = null
    private var releaseJob: Job? = null
    private var reconnectJob: Job? = null
    var autoReconnect: Boolean = true

    private val mediaSourceFactory by lazy {
        com.nuvio.tv.ui.screens.player.PlayerMediaSourceFactory(context)
    }

    internal var playerFactory: (() -> ExoPlayer)? = null
    internal var prepareChannelForPlayback: (suspend (LiveTvChannel) -> LiveTvChannel)? = null
    internal var mediaSourceBinder: ((ExoPlayer, LiveTvChannel, String) -> Unit)? = null
    internal var releaseDelayMs: Long = 1_000L

    private fun ensurePlayer(): ExoPlayer {
        releaseJob?.cancel()
        releaseJob = null
        return _player ?: (playerFactory?.invoke() ?: buildPlayer()).also { _player = it }
    }

    fun attach(): ExoPlayer {
        attachCount++
        return ensurePlayer()
    }

    fun detach() {
        attachCount = (attachCount - 1).coerceAtLeast(0)
        if (attachCount == 0) {
            releaseJob?.cancel()
            releaseJob = scope.launch {
                delay(releaseDelayMs)
                if (attachCount == 0) release()
            }
        }
    }

    fun play(
        channel: LiveTvChannel,
        overrideUrl: String? = null,
        catchupTitle: String? = null,
        catchupStartMs: Long? = null,
        reconnectAttempt: Int = 0
    ) {
        playJob?.cancel()
        playJob = scope.launch {
            val prepared = try {
                prepareChannelForPlayback?.invoke(channel)
                    ?: LiveTvRepository.prepareForPlayback(channel)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                channel
            }
            ensureActive()

            val targetUrl = overrideUrl ?: prepared.streamUrl
            if (targetUrl.isBlank()) {
                _state.value = _state.value.copy(error = "Stream URL is empty", isBuffering = false)
                return@launch
            }

            val sameStream = currentChannel?.id == prepared.id && currentUrl == targetUrl &&
                _state.value.catchupTitle == catchupTitle && _state.value.error == null

            if (sameStream && _player?.isPlaying == false) {
                _player?.play()
                return@launch
            }

            reconnectJob?.cancel()
            sourceChannel = channel
            currentOverrideUrl = overrideUrl
            currentChannel = prepared
            currentUrl = targetUrl

            val p = ensurePlayer()
            _state.value = LivePlaybackState(
                channelKey = prepared.id,
                isBuffering = true,
                catchupTitle = catchupTitle,
                reconnectAttempt = reconnectAttempt
            )

            try {
                val binder = mediaSourceBinder
                if (binder != null) {
                    binder.invoke(p, prepared, targetUrl)
                } else {
                    val effectiveType = prepared.streamType?.takeIf(String::isNotBlank)
                        ?: when {
                            targetUrl.contains(".flv", ignoreCase = true) -> "flv"
                            targetUrl.contains(".ts", ignoreCase = true) -> "ts"
                            targetUrl.contains(".mp4", ignoreCase = true) -> "mp4"
                            targetUrl.contains(".mkv", ignoreCase = true) -> "mkv"
                            targetUrl.contains(".mpd", ignoreCase = true) -> "mpd"
                            targetUrl.contains(".m3u8", ignoreCase = true) -> "m3u8"
                            else -> "m3u8"
                        }
                    val filename = "live.$effectiveType"
                    val mediaSource = mediaSourceFactory.createMediaSource(
                        context = context,
                        url = targetUrl,
                        headers = prepared.headers,
                        filename = filename,
                        drmType = prepared.drmType,
                        drmKey = prepared.drmKey
                    )
                    p.setMediaSource(mediaSource)
                    p.prepare()
                    p.playWhenReady = true
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.value = _state.value.copy(error = e.message ?: "Failed to play stream", isBuffering = false)
            }
        }
    }

    fun preview(channel: LiveTvChannel) {
        if (currentChannel?.id == channel.id && (_state.value.isPlaying || _state.value.isBuffering)) {
            return
        }
        play(channel)
    }

    fun togglePause() {
        val p = _player ?: return
        if (p.isPlaying) {
            p.pause()
            _state.value = _state.value.copy(userPaused = true)
        } else {
            p.play()
            _state.value = _state.value.copy(userPaused = false)
        }
    }

    fun seekBy(ms: Long) {
        val p = _player ?: return
        p.seekTo((p.currentPosition + ms).coerceAtLeast(0))
    }

    fun stop() {
        playJob?.cancel()
        playJob = null
        reconnectJob?.cancel()
        reconnectJob = null
        _player?.playWhenReady = false
        _player?.stop()
        _player?.clearMediaItems()
        sourceChannel = null
        currentOverrideUrl = null
        currentChannel = null
        currentUrl = null
        _state.value = LivePlaybackState()
    }

    fun retry() {
        val ch = sourceChannel ?: currentChannel ?: return
        LiveTvRepository.invalidateStreamResolution(ch.streamUrl)
        play(ch, currentOverrideUrl, _state.value.catchupTitle)
    }

    fun audioTracks(): List<LiveTrackOption> = tracksOf(C.TRACK_TYPE_AUDIO)

    fun subtitleTracks(): List<LiveTrackOption> = tracksOf(C.TRACK_TYPE_TEXT)

    fun selectTrack(type: Int, option: LiveTrackOption?) {
        val p = _player ?: return
        val builder = p.trackSelectionParameters.buildUpon()
        if (option == null) {
            builder.setTrackTypeDisabled(type, true)
        } else {
            val group = p.currentTracks.groups.getOrNull(option.groupIndex) ?: return
            builder.setTrackTypeDisabled(type, false)
            builder.setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, option.trackIndex))
        }
        p.trackSelectionParameters = builder.build()
    }

    private fun tracksOf(type: Int): List<LiveTrackOption> {
        val p = _player ?: return emptyList()
        val out = mutableListOf<LiveTrackOption>()
        p.currentTracks.groups.forEachIndexed { gi, group: Tracks.Group ->
            if (group.type != type) return@forEachIndexed
            for (ti in 0 until group.length) {
                if (!group.isTrackSupported(ti)) continue
                val f = group.getTrackFormat(ti)
                val parts = listOfNotNull(
                    f.label,
                    f.language?.let { java.util.Locale.forLanguageTag(it).displayLanguage.ifBlank { it } },
                    f.sampleMimeType?.substringAfter('/')?.uppercase(),
                    if (f.channelCount > 0) "${f.channelCount}ch" else null
                )
                out += LiveTrackOption(
                    groupIndex = gi,
                    trackIndex = ti,
                    label = parts.distinct().joinToString(" · ").ifBlank { "Track ${out.size + 1}" },
                    selected = group.isTrackSelected(ti),
                    kind = null,
                    language = f.language,
                    channels = f.channelCount.coerceAtLeast(0)
                )
            }
        }
        return out
    }

    private fun buildPlayer(): ExoPlayer {
        val renderers = DefaultRenderersFactory(context)
            .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON)
            .setEnableDecoderFallback(true)

        // Low latency buffer control for Live TV (Fast startup)
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                /* minBufferMs = */ 3_000,
                /* maxBufferMs = */ 10_000,
                /* bufferForPlaybackMs = */ 500,
                /* bufferForPlaybackAfterRebufferMs = */ 1_000
            )
            .setBackBuffer(0, false)
            .build()

        val exoplayer = ExoPlayer.Builder(context, renderers)
            .setLoadControl(loadControl)
            .build()

        exoplayer.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                val isBuffering = state == Player.STATE_BUFFERING
                val isEnded = state == Player.STATE_ENDED
                val isReady = state == Player.STATE_READY
                _state.value = _state.value.copy(
                    isBuffering = isBuffering,
                    isPlaying = isReady && exoplayer.playWhenReady,
                    error = if (isReady) null else _state.value.error
                )
                if (isEnded && autoReconnect) {
                    scheduleReconnect("Stream reached end")
                }
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                _state.value = _state.value.copy(isPlaying = isPlaying)
            }

            override fun onPlayerError(error: PlaybackException) {
                val msg = formatError(error)
                _state.value = _state.value.copy(
                    error = msg,
                    isBuffering = false,
                    isPlaying = false
                )
                if (autoReconnect) {
                    scheduleReconnect(msg)
                }
            }

            override fun onVideoSizeChanged(videoSize: androidx.media3.common.VideoSize) {
                _state.value = _state.value.copy(
                    videoWidth = videoSize.width,
                    videoHeight = videoSize.height,
                    pixelRatio = videoSize.pixelWidthHeightRatio
                )
            }
        })

        return exoplayer
    }

    private fun scheduleReconnect(reason: String) {
        val ch = sourceChannel ?: currentChannel ?: return
        val overrideUrl = currentOverrideUrl
        reconnectJob?.cancel()
        reconnectJob = scope.launch {
            val attempt = _state.value.reconnectAttempt + 1
            if (attempt > 5) {
                _state.value = _state.value.copy(
                    error = "Failed to reconnect after multiple attempts: $reason",
                    isBuffering = false
                )
                return@launch
            }
            delay(2_000L * attempt)
            LiveTvRepository.invalidateStreamResolution(ch.streamUrl)
            play(ch, overrideUrl, _state.value.catchupTitle, reconnectAttempt = attempt)
        }
    }

    private fun formatError(e: PlaybackException): String {
        return when (e.errorCode) {
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT ->
                "Network connection failed or timed out"
            PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS ->
                "Server returned an HTTP error"
            PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
            PlaybackException.ERROR_CODE_DECODING_FAILED ->
                "Decoder failed for this stream format"
            else -> e.message ?: "Playback error"
        }
    }

    fun release() {
        playJob?.cancel()
        playJob = null
        releaseJob?.cancel()
        releaseJob = null
        reconnectJob?.cancel()
        reconnectJob = null
        attachCount = 0
        _player?.release()
        _player = null
        sourceChannel = null
        currentOverrideUrl = null
        currentChannel = null
        currentUrl = null
        _state.value = LivePlaybackState()
    }
}
