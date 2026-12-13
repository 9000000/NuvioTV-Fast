package com.nuvio.tv.core.tts

import com.nuvio.tv.data.local.custom.TtsSettings

/**
 * Metadata describing a Google TTS voice reported by Android's `TextToSpeech` engine.
 */
data class GoogleTtsVoiceInfo(
    val name: String,
    val displayName: String,
    val localeTag: String,
    val isOffline: Boolean,
)

/**
 * Availability state of the Google Offline TTS engine (`com.google.android.tts`).
 */
enum class GoogleTtsAvailability {
    INITIALIZING,
    READY,
    ENGINE_MISSING,
    NO_OFFLINE_VOICE,
    ERROR,
}

/**
 * Subtitle cue timing metadata used to align TTS speech pacing with subtitle slot boundaries.
 */
data class TimedSpeechCue(
    val rawText: String,
    val startMs: Long,
    val endMs: Long? = null,
    val nextCueStartMs: Long? = null,
)

/**
 * Runtime playback timing context for the active subtitle cue and upcoming lookahead cues.
 */
data class SubtitleCuePlaybackContext(
    val currentCue: TimedSpeechCue,
    val upcomingCues: List<TimedSpeechCue> = emptyList(),
    val playbackSpeed: Float = SubtitleTtsTimingCalculator.DEFAULT_PLAYBACK_SPEED,
    val positionMs: Long = currentCue.startMs,
)

/**
 * Normalized runtime configuration for Google Offline subtitle TTS.
 */
data class SubtitleTtsConfig(
    val enabled: Boolean = false,
    val voiceName: String? = null,
    val allowNetworkVoiceFallback: Boolean = false,
    val movieVolume: Float = SubtitleTtsTimingCalculator.DEFAULT_MOVIE_VOLUME,
    val voiceVolume: Float = SubtitleTtsTimingCalculator.DEFAULT_VOICE_VOLUME,
    val baseSpeed: Float = SubtitleTtsTimingCalculator.DEFAULT_BASE_SPEED,
    val pitch: Float = SubtitleTtsTimingCalculator.DEFAULT_PITCH,
    val autoSpeedEnabled: Boolean = true,
    val maxAutoSpeed: Float = SubtitleTtsTimingCalculator.DEFAULT_MAX_AUTO_SPEED,
    val waitForCueCompletion: Boolean = false,
    val hideSubtitlesWhenEnabled: Boolean = false,
    val autoStereoDownmix: Boolean = true,
    val surroundAc3MixEnabled: Boolean = false,
    val surroundDuckVolume: Float = SubtitleTtsTimingCalculator.DEFAULT_SURROUND_DUCK_VOLUME,
    val surroundLeadMs: Int = SubtitleTtsTimingCalculator.DEFAULT_SURROUND_LEAD_MS,
    val transliterateEnglishNames: Boolean = true,
    val preferredLanguageCode: String = GoogleOfflineTtsVoiceSelector.DEFAULT_LANGUAGE,
) {
    /** Whether visual subtitles should be suppressed while subtitle TTS is reading. */
    val shouldHideVisualSubtitles: Boolean
        get() = enabled && hideSubtitlesWhenEnabled

    /** Whether playback audio should be temporarily forced to 2.0 Stereo PCM while TTS is active. */
    val shouldForceStereoDownmix: Boolean
        get() = enabled && autoStereoDownmix && !surroundAc3MixEnabled

    /** Whether playback audio prefers realtime 5.1 AC-3 center-mix narration when supported. */
    val shouldUseSurroundAc3Mix: Boolean
        get() = enabled && surroundAc3MixEnabled
}

/**
 * Projects isolated [TtsSettings] and subtitle language preferences into a clamped [SubtitleTtsConfig].
 */
fun TtsSettings.toSubtitleTtsConfig(
    preferredSubtitleLanguage: String = "en",
    secondarySubtitleLanguage: String? = null,
): SubtitleTtsConfig = SubtitleTtsConfig(
    enabled = enabled,
    voiceName = voiceName?.takeIf { it.isNotBlank() },
    allowNetworkVoiceFallback = allowNetworkVoiceFallback,
    movieVolume = SubtitleTtsTimingCalculator.clampVolume(
        value = movieVolume,
        fallback = SubtitleTtsTimingCalculator.DEFAULT_MOVIE_VOLUME,
    ),
    voiceVolume = SubtitleTtsTimingCalculator.clampVolume(
        value = voiceVolume,
        fallback = SubtitleTtsTimingCalculator.DEFAULT_VOICE_VOLUME,
    ),
    baseSpeed = SubtitleTtsTimingCalculator.clampBaseSpeed(baseSpeed),
    pitch = SubtitleTtsTimingCalculator.clampPitch(pitch),
    autoSpeedEnabled = autoSpeedEnabled,
    maxAutoSpeed = SubtitleTtsTimingCalculator.clampMaxAutoSpeed(maxAutoSpeed),
    waitForCueCompletion = waitForCueCompletion,
    hideSubtitlesWhenEnabled = hideSubtitlesWhenEnabled,
    autoStereoDownmix = autoStereoDownmix,
    surroundAc3MixEnabled = surroundAc3MixEnabled,
    surroundDuckVolume = SubtitleTtsTimingCalculator.clampVolume(
        value = surroundDuckVolume,
        fallback = SubtitleTtsTimingCalculator.DEFAULT_SURROUND_DUCK_VOLUME,
    ),
    surroundLeadMs = SubtitleTtsTimingCalculator.clampSurroundLeadMs(surroundLeadMs),
    transliterateEnglishNames = transliterateEnglishNames,
    preferredLanguageCode = GoogleOfflineTtsVoiceSelector.resolvePreferredLanguageCode(
        preferredSubtitleLanguage = preferredSubtitleLanguage,
        secondarySubtitleLanguage = secondarySubtitleLanguage,
    ),
)
