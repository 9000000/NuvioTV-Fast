package com.nuvio.tv.core.tts

import android.content.Context
import android.util.Log
import com.nuvio.tv.data.local.PlayerSettingsDataStore
import com.nuvio.tv.data.local.custom.TtsSettingsDataStore
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Coordinates subtitle cue synchronization, carry-over queueing, playback lifecycle hooks, and
 * voice previewing against [GoogleOfflineTtsEngine] and profile-scoped [SubtitleTtsConfig].
 */
@OptIn(ExperimentalCoroutinesApi::class)
@Singleton
class SubtitleTtsCoordinator internal constructor(
    private val engine: GoogleOfflineTtsEngine,
    configFlow: Flow<SubtitleTtsConfig>,
    mainDispatcher: CoroutineDispatcher,
    private val transliterator: EnglishToVietnameseTransliterator? = null,
    workerDispatcher: CoroutineDispatcher = mainDispatcher,
) {
    @Inject
    constructor(
        engine: GoogleOfflineTtsEngine,
        ttsSettingsDataStore: TtsSettingsDataStore,
        playerSettingsDataStore: PlayerSettingsDataStore,
        transliterator: EnglishToVietnameseTransliterator,
    ) : this(
        engine = engine,
        configFlow = combine(
            ttsSettingsDataStore.settings,
            playerSettingsDataStore.playerSettings
                .map { it.subtitleStyle.preferredLanguage to it.subtitleStyle.secondaryPreferredLanguage }
                .distinctUntilChanged(),
        ) { tts, (preferredLang, secondaryLang) ->
            tts.toSubtitleTtsConfig(
                preferredSubtitleLanguage = preferredLang,
                secondarySubtitleLanguage = secondaryLang,
            )
        }.distinctUntilChanged(),
        mainDispatcher = Dispatchers.Main.immediate,
        transliterator = transliterator,
        workerDispatcher = Dispatchers.Default.limitedParallelism(1),
    )

    companion object {
        const val DEFAULT_SAMPLE_TEXT =
            "Chào mừng bạn đến với Nuvio TV, đây là giọng đọc phụ đề tiếng Việt."
        private const val MIN_PREVIEW_VOLUME = 0.05f
        private const val FALLBACK_PREVIEW_VOLUME = 0.6f
        private const val TAG = "SubtitleTtsCoordinator"

        /**
         * Determines whether the effective TTS voice is Vietnamese so English-to-Vietnamese
         * transliteration never feeds Vietnamese phonetics into a non-Vietnamese voice and still
         * runs when the active voice is Vietnamese even if preferred subtitle language defaults
         * to English.
         */
        internal fun isVietnameseTtsTarget(
            config: SubtitleTtsConfig,
            activeVoiceName: String?,
            availableVoices: List<GoogleTtsVoiceInfo>,
        ): Boolean {
            val effectiveVoiceName = config.voiceName?.takeIf { it.isNotBlank() }
                ?: activeVoiceName?.takeIf { it.isNotBlank() }
            if (effectiveVoiceName != null) {
                val matchedVoice = availableVoices.firstOrNull { it.name == effectiveVoiceName }
                if (matchedVoice != null) {
                    return isVietnameseLanguageTag(matchedVoice.localeTag)
                }
                return isVietnameseLanguageTag(effectiveVoiceName)
            }
            return isVietnameseLanguageTag(config.preferredLanguageCode)
        }

        private fun isVietnameseLanguageTag(tag: String): Boolean {
            val base = tag.trim().replace('_', '-').substringBefore('-').lowercase(Locale.ROOT)
            return base == "vi" || base == "vie"
        }
    }

    private val workerScope = CoroutineScope(SupervisorJob() + workerDispatcher)
    private val queueState = SubtitleTtsCueQueueState()
    private val timerLock = Any()
    private val sessionSeq = AtomicLong(0L)
    private val controlSeq = AtomicLong(0L)

    private var carryOverTimeoutJob: Job? = null
    private var speechWatchdogJob: Job? = null

    @Volatile private var currentSessionToken: Long = 0L
    @Volatile private var isSessionActive: Boolean = false
    @Volatile private var isPlaybackActive: Boolean = false
    @Volatile private var activeSpeechGen: Long = 0L
    @Volatile private var activeSpeechStartedAtMs: Long = 0L
    @Volatile private var activeSpeechEstimatedMs: Long = 0L
    @Volatile private var hasPreloadedDictionary: Boolean = false

    private val _config = MutableStateFlow(SubtitleTtsConfig())
    val config: StateFlow<SubtitleTtsConfig> = _config.asStateFlow()

    val availability: StateFlow<GoogleTtsAvailability>
        get() = engine.availability

    val voices: StateFlow<List<GoogleTtsVoiceInfo>>
        get() = engine.voices

    val activeVoiceName: StateFlow<String?>
        get() = engine.activeVoiceName

    val isGoogleEngineActive: StateFlow<Boolean>
        get() = engine.isGoogleEngineActive

    val isSpeaking: StateFlow<Boolean>
        get() = engine.isSpeaking

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    init {
        workerScope.launch {
            configFlow
                .catch { error ->
                    Log.w(TAG, "Error observing player TTS settings", error)
                }
                .collect { updated ->
                    if (updated.transliterateEnglishNames) {
                        ensureDictionaryPreloaded()
                    }
                    applyConfigUpdate(updated)
                }
        }
    }

    private fun ensureDictionaryPreloaded() {
        if (hasPreloadedDictionary) return
        hasPreloadedDictionary = true
        transliterator?.preloadAsync()
    }

    /**
     * Starts an active playback TTS session and returns its ownership token.
     *
     * Defaults to [initiallyPlaying] = `false` so subtitles are never spoken while the player is
     * still loading, buffering, priming its first frame, or waiting for a startup resume seek.
     */
    fun startSession(
        initiallyPlaying: Boolean = false,
        preserveSpokenHistory: Boolean = false,
    ): Long {
        val token = sessionSeq.incrementAndGet()
        controlSeq.incrementAndGet()
        currentSessionToken = token
        isSessionActive = true
        isPlaybackActive = initiallyPlaying
        cancelCarryOverTimer()
        if (preserveSpokenHistory) {
            queueState.resetActivePlayback()
        } else {
            queueState.resetAllHistory()
        }
        val currentConfig = _config.value
        if (currentConfig.enabled) {
            if (currentConfig.transliterateEnglishNames) {
                ensureDictionaryPreloaded()
            }
            engine.ensureInitialized(
                allowNetworkVoiceFallback = currentConfig.allowNetworkVoiceFallback,
                preferredLanguageCode = currentConfig.preferredLanguageCode,
            )
        }
        return token
    }

    /** Stops the session matching [token], cancelling pending timers and stopping speech. */
    fun stopSession(
        token: Long,
        preserveSpokenHistory: Boolean = false,
    ) {
        if (token != currentSessionToken || !isSessionActive) return
        releaseSessionInternal(preserveSpokenHistory = preserveSpokenHistory)
    }

    /** Unconditionally releases whichever playback TTS session is currently active. */
    fun releaseSession() {
        releaseSessionInternal(preserveSpokenHistory = false)
    }

    /**
     * Updates whether media playback is actively advancing (pauses speech immediately when `false`).
     * When transitioning `false -> true` during an active session, evaluates the currently buffered
     * subtitle cue once so an un-spoken cue at startup/resume starts cleanly while already-spoken
     * cues remain deduplicated.
     */
    fun setPlaybackActive(active: Boolean) {
        if (isPlaybackActive == active) return
        isPlaybackActive = active
        if (!active) {
            stopSpeaking()
        } else if (isSessionActive && _config.value.enabled) {
            val (activeRaw, activeContext) = queueState.snapshotActiveCue()
            if (activeRaw.isNotBlank()) {
                onSubtitleCueChanged(activeRaw, activeContext)
            }
        }
    }

    /** Pauses active TTS narration when media playback pauses. */
    fun onPlaybackPaused() {
        setPlaybackActive(false)
    }

    /** Resumes eligibility for TTS narration when media playback resumes. */
    fun onPlaybackResumed() {
        setPlaybackActive(true)
    }

    /** Clears cue history and stops current speech when the user seeks to a new position. */
    fun onSeek() {
        controlSeq.incrementAndGet()
        cancelCarryOverTimer()
        queueState.resetAllHistory()
        engine.stop()
    }

    /** Clears cue history and stops current speech when the subtitle track is changed or disabled. */
    fun onSubtitleTrackChanged() {
        controlSeq.incrementAndGet()
        cancelCarryOverTimer()
        queueState.resetAllHistory()
        engine.stop()
    }

    /** Stops active speech and clears any pending carry-over cue without wiping active cue snapshot. */
    fun stopSpeaking() {
        controlSeq.incrementAndGet()
        cancelCarryOverTimer()
        queueState.resetActivePlayback()
        engine.stop()
    }

    /**
     * Clears any buffered pre-playback cue snapshot (e.g. a `00:00` cue seen before a startup
     * resume seek) while preserving recent spoken history for seamless in-place player rebuilds.
     */
    fun clearBufferedCue() {
        controlSeq.incrementAndGet()
        cancelCarryOverTimer()
        queueState.clearBufferedActiveCue()
        engine.stop()
    }

    /** Convenience overload when only raw subtitle text is available without timing metadata. */
    fun onSubtitleCueTextChanged(rawText: String) {
        onSubtitleCueChanged(rawText, timingContext = null)
    }

    /** Dispatches a subtitle cue update using [timingContext] for timing-aware speed control. */
    fun onSubtitleCueChanged(
        rawText: String,
        timingContext: SubtitleCuePlaybackContext? = null,
    ) {
        val currentConfig = _config.value
        if (!isSessionActive || !isPlaybackActive || !currentConfig.enabled) {
            queueState.recordRawCueWhenDisabled(rawText, timingContext)
            return
        }

        val sessionSnap = currentSessionToken
        val controlSnap = controlSeq.get()
        workerScope.launch {
            processSubtitleCueOnWorker(
                rawText = rawText,
                timingContext = timingContext,
                sessionSnap = sessionSnap,
                controlSnap = controlSnap,
            )
        }
    }

    private fun processSubtitleCueOnWorker(
        rawText: String,
        timingContext: SubtitleCuePlaybackContext?,
        sessionSnap: Long,
        controlSnap: Long,
    ) {
        val currentConfig = _config.value
        if (!isSessionActive ||
            !isPlaybackActive ||
            currentSessionToken != sessionSnap ||
            controlSeq.get() != controlSnap ||
            !currentConfig.enabled
        ) {
            return
        }

        engine.ensureInitialized(
            allowNetworkVoiceFallback = currentConfig.allowNetworkVoiceFallback,
            preferredLanguageCode = currentConfig.preferredLanguageCode,
        )

        when (val decision = queueState.onCueArrived(rawText, timingContext, currentConfig.waitForCueCompletion)) {
            CueDispatchDecision.Ignored -> return
            is CueDispatchDecision.QueuedPending -> {
                if (isActiveSpeechAlreadyQuiet(decision.expectedActiveGen)) {
                    handlePlaybackCompleted(decision.expectedActiveGen)
                } else {
                    val pendingBudgetMs = SubtitleTtsTimingCalculator.resolveSpeechBudgetMs(timingContext)
                    if (decision.startCarryOverTimer || carryOverTimeoutJob == null || decision.queuedCount >= MAX_PENDING_QUEUE_SIZE) {
                        startCarryOverTimer(
                            expectedActiveGen = decision.expectedActiveGen,
                            pendingCueBudgetMs = pendingBudgetMs,
                        )
                    }
                }
            }
            is CueDispatchDecision.SpeakNow -> {
                cancelCarryOverTimer()
                startSpeakingCue(
                    playbackGen = decision.playbackGen,
                    cleanText = decision.cleanText,
                    budgetMs = decision.budgetMs,
                    config = currentConfig,
                    backlogCount = 0,
                )
            }
        }
    }

    /** Attaches or detaches a realtime PCM sink (e.g. native 5.1 AC-3 mixer). */
    fun setPcmSink(sink: TtsPcmSink?) {
        engine.setPcmSink(sink)
    }

    /** Speaks a preview sample even when subtitle TTS is disabled or outside a playback session. */
    fun previewVoice(
        sampleText: String = DEFAULT_SAMPLE_TEXT,
        overrideConfig: SubtitleTtsConfig? = null,
    ) {
        stopSpeaking()
        val controlSnap = controlSeq.get()
        val effectiveConfig = overrideConfig ?: _config.value

        workerScope.launch {
            if (controlSeq.get() != controlSnap) return@launch
            engine.ensureInitialized(
                allowNetworkVoiceFallback = effectiveConfig.allowNetworkVoiceFallback,
                preferredLanguageCode = effectiveConfig.preferredLanguageCode,
            )

            val clampedVolume = SubtitleTtsTimingCalculator.clampVolume(
                value = effectiveConfig.voiceVolume,
                fallback = SubtitleTtsTimingCalculator.DEFAULT_VOICE_VOLUME,
            )
            val previewVolume = if (clampedVolume <= MIN_PREVIEW_VOLUME) {
                FALLBACK_PREVIEW_VOLUME
            } else {
                clampedVolume
            }
            val cleanText = SubtitleTtsTextCleaner.clean(sampleText).ifBlank { sampleText.trim() }
            val (_, finalSpeechText) = prepareSpeechText(cleanText, effectiveConfig)
            if (finalSpeechText.isBlank() || controlSeq.get() != controlSnap) return@launch

            _statusMessage.value = null
            // Keep preview playback isolated from the movie cue queue so previewing a voice inside
            // the player overlay never latches isSpeechActive or triggers queued playback advances.
            engine.speak(
                text = finalSpeechText,
                voiceName = effectiveConfig.voiceName,
                pitch = SubtitleTtsTimingCalculator.clampPitch(effectiveConfig.pitch),
                speed = SubtitleTtsTimingCalculator.clampBaseSpeed(effectiveConfig.baseSpeed),
                volume = previewVolume,
                allowNetworkVoiceFallback = effectiveConfig.allowNetworkVoiceFallback,
                preferredLanguageCode = effectiveConfig.preferredLanguageCode,
                usePcmSinkIfAvailable = false,
                onCompleted = null,
            )
        }
    }

    /** Refreshes available Google TTS voices for [allowNetworkFallback] and [preferredLanguageCode]. */
    fun refreshVoices(
        allowNetworkFallback: Boolean = _config.value.allowNetworkVoiceFallback,
        preferredLanguageCode: String = _config.value.preferredLanguageCode,
    ) {
        engine.refreshVoices(
            allowNetworkFallback = allowNetworkFallback,
            preferredLanguageCode = preferredLanguageCode,
        )
    }

    /** Opens Google TTS voice data installation or Android TTS settings. */
    fun openOfflineVoiceDataInstaller(context: Context): Boolean =
        engine.openOfflineVoiceDataInstaller(context)

    /** Clears any transient coordinator status message. */
    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    private fun applyConfigUpdate(updated: SubtitleTtsConfig) {
        val previous = _config.value
        if (updated == previous) return
        _config.value = updated

        if (updated.transliterateEnglishNames) {
            ensureDictionaryPreloaded()
        }

        if (previous.allowNetworkVoiceFallback != updated.allowNetworkVoiceFallback ||
            previous.preferredLanguageCode != updated.preferredLanguageCode
        ) {
            engine.refreshVoices(
                allowNetworkFallback = updated.allowNetworkVoiceFallback,
                preferredLanguageCode = updated.preferredLanguageCode,
            )
        } else if (updated.enabled && !previous.enabled) {
            engine.ensureInitialized(
                allowNetworkVoiceFallback = updated.allowNetworkVoiceFallback,
                preferredLanguageCode = updated.preferredLanguageCode,
            )
        }

        if (previous.waitForCueCompletion && !updated.waitForCueCompletion) {
            cancelCarryOverTimer()
            queueState.clearPendingQueue()
        }

        if (!updated.enabled && previous.enabled) {
            stopSpeaking()
        } else if (updated.enabled && !previous.enabled && isSessionActive && isPlaybackActive) {
            val (activeRaw, activeContext) = queueState.clearSpokenHistoryAndSnapshotActive()
            if (activeRaw.isNotBlank()) {
                onSubtitleCueChanged(activeRaw, activeContext)
            }
        }
    }

    private fun releaseSessionInternal(preserveSpokenHistory: Boolean = false) {
        controlSeq.incrementAndGet()
        isSessionActive = false
        isPlaybackActive = false
        cancelCarryOverTimer()
        if (preserveSpokenHistory) {
            queueState.resetActivePlayback()
        } else {
            queueState.resetAllHistory()
        }
        engine.stop()
    }

    private fun prepareSpeechText(
        cleanText: String,
        config: SubtitleTtsConfig,
    ): Pair<String, String> {
        val isVietnameseTarget = isVietnameseTtsTarget(
            config = config,
            activeVoiceName = engine.activeVoiceName.value,
            availableVoices = engine.voices.value,
        )
        val spokenCleanText = if (config.transliterateEnglishNames && isVietnameseTarget && transliterator != null) {
            transliterator.transliterate(cleanText)
        } else {
            cleanText
        }
        val speechText = SubtitleTtsTextCleaner.ensureSentenceEndingPunctuation(spokenCleanText)
        return spokenCleanText to speechText
    }

    private fun startSpeakingCue(
        playbackGen: Long,
        cleanText: String,
        budgetMs: Long?,
        config: SubtitleTtsConfig,
        backlogCount: Int = 0,
    ) {
        val (spokenCleanText, finalSpeechText) = prepareSpeechText(cleanText, config)
        val targetSpeed = SubtitleTtsTimingCalculator.calculateTimingAwareSpeed(
            cleanText = spokenCleanText,
            budgetMs = budgetMs,
            baseSpeed = config.baseSpeed,
            autoSpeedEnabled = config.autoSpeedEnabled,
            maxAutoSpeed = config.maxAutoSpeed,
            backlogCount = backlogCount,
        )
        val estimatedSpeechMs = SubtitleTtsTimingCalculator.estimateSpokenDurationMs(
            cleanText = spokenCleanText,
            speechSpeed = targetSpeed,
        )
        activeSpeechGen = playbackGen
        activeSpeechStartedAtMs = defaultMonotonicNowMs()
        activeSpeechEstimatedMs = estimatedSpeechMs
        startSpeechCompletionWatchdog(playbackGen, estimatedSpeechMs)
        engine.speak(
            text = finalSpeechText,
            voiceName = config.voiceName,
            pitch = config.pitch,
            speed = targetSpeed,
            volume = config.voiceVolume,
            allowNetworkVoiceFallback = config.allowNetworkVoiceFallback,
            preferredLanguageCode = config.preferredLanguageCode,
            onCompleted = { dispatchPlaybackCompleted(playbackGen) },
        )
    }

    private fun isActiveSpeechAlreadyQuiet(expectedGen: Long): Boolean {
        if (expectedGen != activeSpeechGen) return false
        val elapsedMs = (defaultMonotonicNowMs() - activeSpeechStartedAtMs).coerceAtLeast(0L)
        if (engine.hasActiveUtteranceStarted() && !engine.isEngineSpeakingNow()) {
            return true
        }
        val overdueSilenceFloorMs = (activeSpeechEstimatedMs + 450L).coerceAtLeast(700L)
        return elapsedMs >= overdueSilenceFloorMs && !engine.isEngineSpeakingNow()
    }

    private fun startSpeechCompletionWatchdog(expectedGen: Long, estimatedSpeechMs: Long) {
        synchronized(timerLock) {
            speechWatchdogJob?.cancel()
            lateinit var job: Job
            job = workerScope.launch(start = CoroutineStart.LAZY) {
                val initialDelayMs = (estimatedSpeechMs * 0.70).toLong().coerceIn(280L, 2_500L)
                delay(initialDelayMs)
                val hardDeadlineAtMs = activeSpeechStartedAtMs + (estimatedSpeechMs + 1_200L).coerceAtLeast(1_500L)
                while (queueState.currentGen() == expectedGen && queueState.hasActiveSpeech()) {
                    val now = defaultMonotonicNowMs()
                    val finishedQuietly = engine.hasActiveUtteranceStarted() && !engine.isEngineSpeakingNow()
                    val exceededHardDeadline = now >= hardDeadlineAtMs && !engine.isEngineSpeakingNow()
                    if (finishedQuietly || exceededHardDeadline) {
                        handlePlaybackCompleted(expectedGen)
                        break
                    }
                    if (now >= hardDeadlineAtMs + 1_500L) {
                        handlePlaybackCompleted(expectedGen)
                        break
                    }
                    delay(70L)
                }
                synchronized(timerLock) {
                    if (speechWatchdogJob === job) {
                        speechWatchdogJob = null
                    }
                }
            }
            speechWatchdogJob = job
            job.start()
        }
    }

    private fun dispatchPlaybackCompleted(gen: Long) {
        workerScope.launch {
            handlePlaybackCompleted(gen)
        }
    }

    private fun handlePlaybackCompleted(gen: Long) {
        when (val decision = queueState.onPlaybackCompleted(gen)) {
            CompletionAdvanceDecision.Idle -> {
                if (!queueState.hasActiveSpeech()) {
                    cancelSpeechWatchdog()
                }
            }
            CompletionAdvanceDecision.DroppedStale -> {
                cancelCarryOverTimer()
            }
            is CompletionAdvanceDecision.SpeakQueued -> {
                cancelCarryOverTimer()
                val currentConfig = _config.value
                if (!currentConfig.enabled || !isSessionActive || !isPlaybackActive) {
                    queueState.clearActiveIfGen(decision.playbackGen)
                    return
                }
                startSpeakingCue(
                    playbackGen = decision.playbackGen,
                    cleanText = decision.request.cleanText,
                    budgetMs = decision.adjustedBudgetMs,
                    config = currentConfig,
                    backlogCount = decision.remainingQueuedCount,
                )
            }
        }
    }

    private fun startCarryOverTimer(
        expectedActiveGen: Long,
        pendingCueBudgetMs: Long? = null,
    ) {
        val elapsedMs = if (expectedActiveGen == activeSpeechGen) {
            (defaultMonotonicNowMs() - activeSpeechStartedAtMs).coerceAtLeast(0L)
        } else {
            0L
        }
        val waitLimitMs = SubtitleTtsTimingCalculator.computeDynamicCarryOverMs(
            elapsedCurrentSpeechMs = elapsedMs,
            estimatedCurrentSpeechMs = activeSpeechEstimatedMs,
            pendingCueBudgetMs = pendingCueBudgetMs,
        )
        synchronized(timerLock) {
            carryOverTimeoutJob?.cancel()
            lateinit var job: Job
            job = workerScope.launch(start = CoroutineStart.LAZY) {
                val deadlineAtMs = defaultMonotonicNowMs() + waitLimitMs
                while (defaultMonotonicNowMs() < deadlineAtMs) {
                    if (queueState.currentGen() != expectedActiveGen || !queueState.hasActiveSpeech()) {
                        synchronized(timerLock) {
                            if (carryOverTimeoutJob === job) {
                                carryOverTimeoutJob = null
                            }
                        }
                        return@launch
                    }
                    if (isActiveSpeechAlreadyQuiet(expectedActiveGen)) {
                        synchronized(timerLock) {
                            if (carryOverTimeoutJob === job) {
                                carryOverTimeoutJob = null
                            }
                        }
                        handlePlaybackCompleted(expectedActiveGen)
                        return@launch
                    }
                    val remaining = (deadlineAtMs - defaultMonotonicNowMs()).coerceAtLeast(1L)
                    delay(minOf(60L, remaining))
                }
                synchronized(timerLock) {
                    if (carryOverTimeoutJob === job) {
                        carryOverTimeoutJob = null
                    }
                }
                when (val decision = queueState.onCarryOverTimeout(expectedActiveGen)) {
                    CompletionAdvanceDecision.Idle -> Unit
                    CompletionAdvanceDecision.DroppedStale -> {
                        cancelSpeechWatchdog()
                        engine.stop()
                    }
                    is CompletionAdvanceDecision.SpeakQueued -> {
                        cancelSpeechWatchdog()
                        val currentConfig = _config.value
                        if (!currentConfig.enabled || !isSessionActive || !isPlaybackActive) {
                            queueState.clearActiveIfGen(decision.playbackGen)
                            engine.stop()
                            return@launch
                        }
                        startSpeakingCue(
                            playbackGen = decision.playbackGen,
                            cleanText = decision.request.cleanText,
                            budgetMs = decision.adjustedBudgetMs,
                            config = currentConfig,
                            backlogCount = decision.remainingQueuedCount,
                        )
                    }
                }
            }
            carryOverTimeoutJob = job
            job.start()
        }
    }

    private fun cancelSpeechWatchdog() {
        synchronized(timerLock) {
            speechWatchdogJob?.cancel()
            speechWatchdogJob = null
        }
    }

    private fun cancelCarryOverTimer() {
        synchronized(timerLock) {
            carryOverTimeoutJob?.cancel()
            carryOverTimeoutJob = null
            speechWatchdogJob?.cancel()
            speechWatchdogJob = null
        }
    }
}
