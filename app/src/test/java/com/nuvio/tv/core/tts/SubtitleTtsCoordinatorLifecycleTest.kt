package com.nuvio.tv.core.tts

import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SubtitleTtsCoordinatorLifecycleTest {

    private fun createCoordinator(
        enabled: Boolean = true,
        waitForCueCompletion: Boolean = false,
    ): Pair<SubtitleTtsCoordinator, GoogleOfflineTtsEngine> {
        val engine = mockk<GoogleOfflineTtsEngine>(relaxed = true)
        every { engine.availability } returns MutableStateFlow(GoogleTtsAvailability.READY)
        every { engine.voices } returns MutableStateFlow(emptyList())
        every { engine.activeVoiceName } returns MutableStateFlow(null)
        every { engine.isGoogleEngineActive } returns MutableStateFlow(true)
        every { engine.isSpeaking } returns MutableStateFlow(false)
        every { engine.hasActiveUtteranceStarted() } returns false
        every { engine.isEngineSpeakingNow() } returns false

        val configFlow = MutableStateFlow(
            SubtitleTtsConfig(
                enabled = enabled,
                waitForCueCompletion = waitForCueCompletion,
                transliterateEnglishNames = false,
            ),
        )
        val coordinator = SubtitleTtsCoordinator(
            engine = engine,
            configFlow = configFlow,
            mainDispatcher = UnconfinedTestDispatcher(),
            transliterator = null,
        )
        return coordinator to engine
    }

    @Test
    fun startSessionDoesNotSpeakBeforePlaybackBecomesActiveAndSpeaksBufferedCueOnceOnStart() {
        val (coordinator, engine) = createCoordinator(enabled = true)
        coordinator.startSession()

        val ctx = SubtitleCuePlaybackContext(
            currentCue = TimedSpeechCue("Xin chào", startMs = 0L, endMs = 3_000L),
        )
        coordinator.onSubtitleCueChanged("Xin chào", ctx)

        verify(exactly = 0) {
            engine.speak(any(), any(), any(), any(), any(), any(), any(), any(), any())
        }

        coordinator.setPlaybackActive(true)

        val spoken = mutableListOf<String>()
        verify(exactly = 1) {
            engine.speak(capture(spoken), any(), any(), any(), any(), any(), any(), any(), any())
        }
        assertEquals(listOf("Xin chào."), spoken)
    }

    @Test
    fun clearBufferedCuePreventsZeroTimestampCueFromSpeakingAfterStartupResumeSeek() {
        val (coordinator, engine) = createCoordinator(enabled = true)
        coordinator.startSession()

        // Sidecar emits 00:00 intro cue while player is still preparing resume seek
        coordinator.onSubtitleCueChanged(
            "Giới thiệu mở đầu",
            SubtitleCuePlaybackContext(TimedSpeechCue("Giới thiệu mở đầu", startMs = 0L, endMs = 2_000L)),
        )
        coordinator.clearBufferedCue()
        coordinator.setPlaybackActive(true)

        verify(exactly = 0) {
            engine.speak(any(), any(), any(), any(), any(), any(), any(), any(), any())
        }
    }

    @Test
    fun pauseAndResumeDoesNotRepeatAlreadySpokenCue() {
        val (coordinator, engine) = createCoordinator(enabled = true)
        coordinator.startSession(initiallyPlaying = true)

        val ctx = SubtitleCuePlaybackContext(
            currentCue = TimedSpeechCue("Câu thoại một", startMs = 5_000L, endMs = 9_000L),
        )
        coordinator.onSubtitleCueChanged("Câu thoại một", ctx)
        coordinator.setPlaybackActive(false)
        coordinator.setPlaybackActive(true)

        verify(exactly = 1) {
            engine.speak(any(), any(), any(), any(), any(), any(), any(), any(), any())
        }
    }

    @Test
    fun rebuildWithPreservedHistoryDoesNotRepeatLastSpokenCueWhileUserSeekDoes() {
        val (coordinator, engine) = createCoordinator(enabled = true)
        val token1 = coordinator.startSession(initiallyPlaying = true)

        val ctx = SubtitleCuePlaybackContext(
            currentCue = TimedSpeechCue("Câu đang phát", startMs = 20_000L, endMs = 24_000L),
        )
        coordinator.onSubtitleCueChanged("Câu đang phát", ctx)

        // In-place player rebuild preserves spoken history
        coordinator.stopSession(token1, preserveSpokenHistory = true)
        coordinator.startSession(initiallyPlaying = false, preserveSpokenHistory = true)
        coordinator.onSubtitleCueChanged("Câu đang phát", ctx.copy(positionMs = 20_500L))
        coordinator.setPlaybackActive(true)

        verify(exactly = 1) {
            engine.speak(any(), any(), any(), any(), any(), any(), any(), any(), any())
        }

        // User-initiated seek clears history so re-watching the scene speaks again
        coordinator.onSeek()
        coordinator.onSubtitleCueChanged("Câu đang phát", ctx)

        verify(exactly = 2) {
            engine.speak(any(), any(), any(), any(), any(), any(), any(), any(), any())
        }
    }

    @Test
    fun previewVoiceDoesNotLeakIntoCueQueueCompletionCallbacks() {
        val (coordinator, engine) = createCoordinator(enabled = true, waitForCueCompletion = true)
        coordinator.startSession(initiallyPlaying = true)

        coordinator.previewVoice(sampleText = "Thử giọng")

        verify(exactly = 1) {
            engine.speak(
                text = "Thử giọng.",
                voiceName = any(),
                pitch = any(),
                speed = any(),
                volume = any(),
                allowNetworkVoiceFallback = any(),
                preferredLanguageCode = any(),
                usePcmSinkIfAvailable = false,
                onCompleted = null,
            )
        }
    }

    @Test
    fun isVietnameseTtsTargetFollowsSelectedAndActiveVoiceOverPreferredLanguage() {
        val viVoice = GoogleTtsVoiceInfo(
            name = "vi-vn-x-gft-local",
            displayName = "vi-VN • gft (Offline)",
            localeTag = "vi-VN",
            isOffline = true,
        )
        val enVoice = GoogleTtsVoiceInfo(
            name = "en-us-x-sfg-local",
            displayName = "en-US • sfg (Offline)",
            localeTag = "en-US",
            isOffline = true,
        )
        val voices = listOf(viVoice, enVoice)

        // Explicit English voice must NOT receive Vietnamese transliteration even if sub preference is "vi"
        assertFalse(
            SubtitleTtsCoordinator.isVietnameseTtsTarget(
                config = SubtitleTtsConfig(preferredLanguageCode = "vi", voiceName = enVoice.name),
                activeVoiceName = viVoice.name,
                availableVoices = voices,
            ),
        )

        // Active Vietnamese voice MUST receive transliteration even if default sub preference is "en"
        assertTrue(
            SubtitleTtsCoordinator.isVietnameseTtsTarget(
                config = SubtitleTtsConfig(preferredLanguageCode = "en", voiceName = null),
                activeVoiceName = viVoice.name,
                availableVoices = voices,
            ),
        )

        // Fallback to preferredLanguageCode (including ISO 639-2 "vie") when no voice is active yet
        assertTrue(
            SubtitleTtsCoordinator.isVietnameseTtsTarget(
                config = SubtitleTtsConfig(preferredLanguageCode = "vie", voiceName = null),
                activeVoiceName = null,
                availableVoices = emptyList(),
            ),
        )
        assertFalse(
            SubtitleTtsCoordinator.isVietnameseTtsTarget(
                config = SubtitleTtsConfig(preferredLanguageCode = "en", voiceName = null),
                activeVoiceName = null,
                availableVoices = emptyList(),
            ),
        )
    }

    @Test
    fun enablingTtsOrTransliterationMidSessionPreloadsDictionaryAndTransliteratesVietnameseVoiceOnly() {
        val engine = mockk<GoogleOfflineTtsEngine>(relaxed = true)
        val voicesFlow = MutableStateFlow(
            listOf(
                GoogleTtsVoiceInfo("vi-vn-x-gft-local", "vi-VN", "vi-VN", true),
                GoogleTtsVoiceInfo("en-us-x-sfg-local", "en-US", "en-US", true),
            ),
        )
        val activeVoiceFlow = MutableStateFlow<String?>("vi-vn-x-gft-local")
        every { engine.availability } returns MutableStateFlow(GoogleTtsAvailability.READY)
        every { engine.voices } returns voicesFlow
        every { engine.activeVoiceName } returns activeVoiceFlow
        every { engine.isGoogleEngineActive } returns MutableStateFlow(true)
        every { engine.isSpeaking } returns MutableStateFlow(false)
        every { engine.hasActiveUtteranceStarted() } returns false
        every { engine.isEngineSpeakingNow() } returns false

        var preloadCount = 0
        val preset = TtsPhoneticDictionary.parseFromInputStream(
            "tony stark\tTô ni Xờ tác\n".byteInputStream(Charsets.UTF_8),
        )
        val transliterator = EnglishToVietnameseTransliterator(
            dictionaryProvider = { preset },
            preloadAction = { preloadCount++ },
        )

        val configFlow = MutableStateFlow(
            SubtitleTtsConfig(
                enabled = false,
                preferredLanguageCode = "en",
                transliterateEnglishNames = false,
            ),
        )
        val coordinator = SubtitleTtsCoordinator(
            engine = engine,
            configFlow = configFlow,
            mainDispatcher = UnconfinedTestDispatcher(),
            transliterator = transliterator,
        )
        assertEquals(0, preloadCount)

        // Enabling transliteration preloads the dictionary once even while TTS is still disabled
        // so clicking Preview in Settings never blocks the main thread on TSV parsing.
        configFlow.value = configFlow.value.copy(transliterateEnglishNames = true)
        assertEquals(1, preloadCount)

        // Subsequent config changes do not re-trigger redundant preloads
        configFlow.value = configFlow.value.copy(enabled = true)
        assertEquals(1, preloadCount)

        coordinator.startSession(initiallyPlaying = true)
        coordinator.onSubtitleCueChanged(
            "Gặp Tony Stark",
            SubtitleCuePlaybackContext(TimedSpeechCue("Gặp Tony Stark", startMs = 1_000L, endMs = 4_000L)),
        )

        // Switching to explicit English voice disables Vietnamese transliteration
        configFlow.value = configFlow.value.copy(preferredLanguageCode = "vi", voiceName = "en-us-x-sfg-local")
        coordinator.onSubtitleCueChanged(
            "Hello Tony Stark",
            SubtitleCuePlaybackContext(TimedSpeechCue("Hello Tony Stark", startMs = 5_000L, endMs = 8_000L)),
        )

        val spoken = mutableListOf<String>()
        verify(exactly = 2) {
            engine.speak(capture(spoken), any(), any(), any(), any(), any(), any(), any(), any())
        }
        assertEquals(listOf("Gặp Tô ni Xờ tác.", "Hello Tony Stark."), spoken)
    }

    @Test
    fun cueProcessingRunsOffMainThreadOnWorkerDispatcherAndRespectsControlCancellation() {
        val engine = mockk<GoogleOfflineTtsEngine>(relaxed = true)
        every { engine.availability } returns MutableStateFlow(GoogleTtsAvailability.READY)
        every { engine.voices } returns MutableStateFlow(emptyList())
        every { engine.activeVoiceName } returns MutableStateFlow(null)
        every { engine.isGoogleEngineActive } returns MutableStateFlow(true)
        every { engine.isSpeaking } returns MutableStateFlow(false)
        every { engine.hasActiveUtteranceStarted() } returns false
        every { engine.isEngineSpeakingNow() } returns false

        val workerDispatcher = StandardTestDispatcher()
        val configFlow = MutableStateFlow(
            SubtitleTtsConfig(
                enabled = true,
                waitForCueCompletion = true,
                transliterateEnglishNames = false,
            ),
        )
        val coordinator = SubtitleTtsCoordinator(
            engine = engine,
            configFlow = configFlow,
            mainDispatcher = UnconfinedTestDispatcher(),
            transliterator = null,
            workerDispatcher = workerDispatcher,
        )
        workerDispatcher.scheduler.runCurrent()

        coordinator.startSession(initiallyPlaying = true)
        val ctx = SubtitleCuePlaybackContext(
            currentCue = TimedSpeechCue("Câu kiểm tra worker", startMs = 1_000L, endMs = 3_000L),
        )
        coordinator.onSubtitleCueChanged("Câu kiểm tra worker", ctx)

        // Nothing executed synchronously on the calling (Main) thread yet.
        verify(exactly = 0) {
            engine.speak(any(), any(), any(), any(), any(), any(), any(), any(), any())
        }

        // Seeking before the worker drains cancels the queued cue cleanly.
        coordinator.onSeek()
        workerDispatcher.scheduler.runCurrent()
        verify(exactly = 0) {
            engine.speak(any(), any(), any(), any(), any(), any(), any(), any(), any())
        }

        // A fresh cue after seek runs on the worker dispatcher once drained.
        coordinator.onSubtitleCueChanged("Câu mới sau khi tua", ctx.copy(currentCue = ctx.currentCue.copy(startMs = 10_000L)))
        workerDispatcher.scheduler.runCurrent()
        verify(exactly = 1) {
            engine.speak(eq("Câu mới sau khi tua."), any(), any(), any(), any(), any(), any(), any(), any())
        }
    }
}
