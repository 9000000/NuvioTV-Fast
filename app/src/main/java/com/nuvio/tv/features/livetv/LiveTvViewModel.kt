package com.nuvio.tv.features.livetv

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject

internal data class LiveTvEpgSyncSignature(
    val playlistKeys: List<String>,
    val customEpgUrl: String,
    val channelKeys: List<String>
)

internal fun LiveTvUiState.toEpgSyncSignature(): LiveTvEpgSyncSignature = LiveTvEpgSyncSignature(
    playlistKeys = playlists.map {
        "${it.id}|${it.type.name}|${it.isEnabled}|${it.source}|${it.epgUrl.orEmpty().trim()}"
    },
    customEpgUrl = settings.customEpgUrl.trim(),
    channelKeys = channels.map { it.key }
)

internal fun shouldSyncEpgFromNetwork(
    signature: LiveTvEpgSyncSignature,
    lastSyncedSignature: LiveTvEpgSyncSignature?,
    lastSyncedAtMs: Long,
    nowMs: Long,
    refreshIntervalMs: Long,
    force: Boolean
): Boolean {
    if (signature.channelKeys.isEmpty()) return false
    if (force) return true
    if (signature != lastSyncedSignature) return true
    if (lastSyncedAtMs <= 0L) return true
    return (nowMs - lastSyncedAtMs) >= refreshIntervalMs
}

data class CatchupSession(
    val channel: LiveTvChannel,
    val program: EpgProgram,
    val offsetMs: Long = 0L,
    val recordingId: String? = null
)

data class RecordingItem(
    val id: String = "",
    val channelKey: String = "",
    val channelName: String = "",
    val channelLogo: String? = null,
    val programTitle: String = "",
    val startedAtMs: Long = 0L,
    val stopAtMs: Long = 0L,
    val isRecording: Boolean = false,
    val durationSec: Int = 0,
    val fromCatchup: Boolean = false,
    val programStartMs: Long = 0L
)

data class ScheduleItem(
    val channel: LiveTvChannel,
    val program: EpgProgram,
    val startMs: Long
)

data class SeriesRule(
    val channel: LiveTvChannel,
    val norm: String
)

@HiltViewModel
class LiveTvViewModel @Inject constructor(
    @param:ApplicationContext private val context: Context,
    val epgDatabase: EpgDatabase,
    val playback: LiveTvPlaybackController
) : ViewModel() {

    val repository = LiveTvRepository
    val playbackState: StateFlow<LivePlaybackState> = playback.state

    val uiState: StateFlow<LiveTvUiState> = repository.uiState
    val settings: StateFlow<LiveTvSettings> = uiState.map { it.settings }
        .stateIn(viewModelScope, SharingStarted.Eagerly, LiveTvStorage.loadLiveTvSettings())

    val settingsLoaded = MutableStateFlow(true)
    val menuStyleLoaded = MutableStateFlow(true)

    private val _now = MutableStateFlow(System.currentTimeMillis())
    val now: StateFlow<Long> = _now.asStateFlow()

    private val _programs = MutableStateFlow<Map<String, List<EpgProgram>>>(emptyMap())
    val programs: StateFlow<Map<String, List<EpgProgram>>> = _programs.asStateFlow()

    private val _userState = MutableStateFlow(
        uiState.value.let { state ->
            LiveUserState(
                favorites = state.favoriteChannelIds.toList(),
                recent = state.recentChannelIds,
                lastChannelKey = state.lastWatchedChannelId
            )
        }
    )
    val userState: StateFlow<LiveUserState> = _userState.asStateFlow()

    private val _catchup = MutableStateFlow<CatchupSession?>(null)
    val catchup: StateFlow<CatchupSession?> = _catchup.asStateFlow()

    private val _recordings = MutableStateFlow<List<RecordingItem>>(emptyList())
    val recordings: StateFlow<List<RecordingItem>> = _recordings.asStateFlow()

    private val _schedules = MutableStateFlow<List<ScheduleItem>>(emptyList())
    val schedules: StateFlow<List<ScheduleItem>> = _schedules.asStateFlow()

    private val _seriesRules = MutableStateFlow<List<SeriesRule>>(emptyList())
    val seriesRules: StateFlow<List<SeriesRule>> = _seriesRules.asStateFlow()

    private val _status = MutableStateFlow<String?>(null)
    val status: StateFlow<String?> = _status.asStateFlow()

    private val _pictureShapes = MutableStateFlow<Map<String, String>>(emptyMap())
    val pictureShapes: StateFlow<Map<String, String>> = _pictureShapes.asStateFlow()

    private val epgRefreshRequests = MutableStateFlow(0)

    init {
        LiveTvRepository.ensureLoaded()

        // Ticker updating now timestamp
        viewModelScope.launch {
            while (isActive) {
                _now.value = System.currentTimeMillis()
                delay(10_000L)
            }
        }

        // Sync user state with repository favorites and recents
        viewModelScope.launch {
            uiState
                .distinctUntilChangedBy { Triple(it.favoriteChannelIds, it.recentChannelIds, it.lastWatchedChannelId) }
                .collect { state ->
                    _userState.update { current ->
                        current.copy(
                            favorites = state.favoriteChannelIds.toList(),
                            recent = state.recentChannelIds,
                            lastChannelKey = state.lastWatchedChannelId
                        )
                    }
                }
        }

        // Auto trigger EPG sync only when playlists, custom EPG URL, or channel list change (not on zapping/favorites)
        viewModelScope.launch(Dispatchers.IO) {
            var lastSyncedSignature: LiveTvEpgSyncSignature? = null
            var lastSyncedAtMs = 0L
            var lastHandledRefreshGen = 0

            val epgInputs = uiState
                .map { it.toEpgSyncSignature() to it }
                .distinctUntilChangedBy { it.first }

            combine(epgInputs, epgRefreshRequests) { input, refreshGen ->
                Triple(input.first, input.second, refreshGen)
            }.collectLatest { (signature, state, refreshGen) ->
                if (state.channels.isEmpty()) return@collectLatest

                loadEpgWindowNow(state.channels)

                val forceSync = refreshGen != lastHandledRefreshGen
                val refreshIntervalMs = state.settings.epgRefreshHours.coerceAtLeast(1) * 3_600_000L
                val nowMs = System.currentTimeMillis()
                if (shouldSyncEpgFromNetwork(
                        signature = signature,
                        lastSyncedSignature = lastSyncedSignature,
                        lastSyncedAtMs = lastSyncedAtMs,
                        nowMs = nowMs,
                        refreshIntervalMs = refreshIntervalMs,
                        force = forceSync
                    )
                ) {
                    LiveTvEpgSyncService.syncAll(state.playlists, state.channels, epgDatabase) {
                        loadEpgWindow(state.channels)
                    }
                    lastSyncedSignature = signature
                    lastSyncedAtMs = System.currentTimeMillis()
                    lastHandledRefreshGen = refreshGen
                }
            }
        }
    }

    fun loadEpgWindow(channels: List<LiveTvChannel>) {
        viewModelScope.launch(Dispatchers.IO) {
            loadEpgWindowNow(channels)
        }
    }

    private fun loadEpgWindowNow(channels: List<LiveTvChannel>) {
        val nowMs = System.currentTimeMillis()
        val fromMs = nowMs - 24 * 3600 * 1000L
        val toMs = nowMs + 24 * 3600 * 1000L
        val keys = channels.map { it.key }
        val loaded = epgDatabase.range(fromMs, toMs, channels = keys).toMutableMap()

        // Generate synthetic EPG schedules for channels without XMLTV entries
        for (ch in channels) {
            if (loaded[ch.key].isNullOrEmpty()) {
                val synthetic = SyntheticEpgGenerator.generate(ch, nowMs)
                if (synthetic.isNotEmpty()) {
                    loaded[ch.key] = synthetic
                }
            }
        }

        _programs.update { prev ->
            val combined = prev.toMutableMap()
            combined.putAll(loaded)
            combined
        }
    }

    fun play(channel: LiveTvChannel, watchedInGroupId: String? = null) {
        viewModelScope.launch {
            _catchup.value = null
            playback.play(channel)
            repository.recordLastWatched(channel, group = watchedInGroupId)
            if (watchedInGroupId != null) {
                _userState.update { current ->
                    current.copy(
                        lastChannelKey = channel.key,
                        lastGroupId = watchedInGroupId,
                        recentGroups = current.recentGroups + (channel.key to watchedInGroupId)
                    )
                }
            }
        }
    }

    fun playCatchup(channel: LiveTvChannel, program: EpgProgram, offsetMs: Long = 0L): Boolean {
        val catchup = channel.catchup ?: return false
        val nowMs = System.currentTimeMillis()
        if (!CatchupUrlBuilder.isAvailable(catchup, program.startMs, nowMs)) return false

        val url = CatchupUrlBuilder.build(
            liveUrl = channel.url,
            catchup = catchup,
            startMs = program.startMs,
            stopMs = program.stopMs,
            nowMs = nowMs
        ) ?: return false

        playback.play(
            channel = channel,
            overrideUrl = url,
            catchupTitle = program.title,
            catchupStartMs = program.startMs
        )
        _catchup.value = CatchupSession(channel, program, offsetMs)
        return true
    }

    fun backToLive(channel: LiveTvChannel) {
        _catchup.value = null
        playback.play(channel)
    }

    fun stopPlayback() {
        playback.stop()
    }

    fun stopRecordingPlayback() {
        _catchup.value = null
        playback.stop()
    }

    fun toggleFavorite(channel: LiveTvChannel) {
        repository.toggleFavoriteChannel(channel.id)
    }

    fun toggleFavorite(channelKey: String) {
        repository.toggleFavoriteChannel(channelKey)
    }

    fun updateSettings(newSettings: LiveTvSettings) {
        repository.updateLiveTvSettings(newSettings)
    }

    fun refreshChannels() {
        epgRefreshRequests.update { it + 1 }
        repository.refresh(force = true, showLoadingIfHasChannels = true)
    }

    fun toggleRecording(channel: LiveTvChannel): String {
        return "Recording not configured"
    }

    fun toggleScheduled(channel: LiveTvChannel, program: EpgProgram): String {
        return "Scheduled recording"
    }

    fun toggleSeries(channel: LiveTvChannel, program: EpgProgram): String {
        return "Series recording"
    }
}
