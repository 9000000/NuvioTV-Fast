package com.nuvio.tv.ui.screens.settings

import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nuvio.tv.R
import com.nuvio.tv.core.tts.GoogleTtsVoiceInfo
import com.nuvio.tv.core.tts.SubtitleTtsTimingCalculator
import com.nuvio.tv.data.local.PlayerPreference
import com.nuvio.tv.data.local.PlayerSettings
import com.nuvio.tv.data.local.SurroundFormatMode
import java.util.Locale
import kotlin.math.round

/**
 * Isolated Playback Settings section for Offline Subtitle Narration (Google TTS).
 * Keeps [PlaybackAudioSettings] aligned with upstream NuvioTV.
 */
@Composable
internal fun PlaybackTtsSection(
    settings: PlayerSettings,
    onUpdate: PlaybackSettingsUpdate,
    onOpenDialog: (PlaybackDialog) -> Unit
) {
    val enabled = settings.playerPreference != PlayerPreference.EXTERNAL
    val isExoEngine = settings.usesExoPlayerEngine

    SettingsToggleRow(
        title = stringResource(R.string.tts_enable_title),
        subtitle = stringResource(R.string.tts_enable_subtitle),
        checked = settings.ttsEnabled,
        onToggle = { onUpdate { setTtsEnabled(!settings.ttsEnabled) } },
        enabled = enabled
    )

    if (!settings.ttsEnabled) return

    val selectedVoiceLabel = settings.ttsVoiceName?.takeIf { it.isNotBlank() }
        ?: stringResource(R.string.tts_voice_default)

    SettingsActionRow(
        title = stringResource(R.string.tts_voice_title),
        subtitle = stringResource(R.string.tts_voice_subtitle),
        value = selectedVoiceLabel,
        enabled = enabled,
        onClick = { onOpenDialog(PlaybackDialog.TTS_VOICE) }
    )

    SettingsToggleRow(
        title = stringResource(R.string.tts_allow_network_fallback_title),
        subtitle = stringResource(R.string.tts_allow_network_fallback_subtitle),
        checked = settings.ttsAllowNetworkVoiceFallback,
        onToggle = { onUpdate { setTtsAllowNetworkVoiceFallback(!settings.ttsAllowNetworkVoiceFallback) } },
        enabled = enabled
    )

    SettingsActionRow(
        title = stringResource(R.string.tts_movie_volume_title),
        subtitle = stringResource(
            if (isExoEngine && settings.ttsSurroundAc3MixEnabled) {
                R.string.tts_movie_volume_center_subtitle
            } else {
                R.string.tts_movie_volume_subtitle
            }
        ),
        value = "${(settings.ttsMovieVolume * 100).toInt()}%",
        enabled = enabled,
        onClick = {
            val next = SubtitleTtsTimingCalculator.nextSteppedOption(
                SubtitleTtsTimingCalculator.MOVIE_VOLUME_STEPS,
                settings.ttsMovieVolume
            )
            onUpdate { setTtsMovieVolume(next) }
        }
    )

    if (isExoEngine && settings.ttsSurroundAc3MixEnabled) {
        val surroundPct = round(settings.ttsSurroundDuckVolume * 100f).toInt().coerceIn(0, 100)
        SliderSettingsItem(
            title = stringResource(R.string.tts_surround_duck_volume_title),
            subtitle = stringResource(R.string.tts_surround_duck_volume_subtitle),
            value = surroundPct,
            valueText = "$surroundPct%",
            minValue = 0,
            maxValue = 100,
            step = 5,
            enabled = enabled,
            onValueChange = { pct ->
                onUpdate { setTtsSurroundDuckVolume(pct / 100f) }
            }
        )
        SliderSettingsItem(
            title = stringResource(R.string.tts_surround_lead_title),
            subtitle = stringResource(R.string.tts_surround_lead_subtitle),
            value = settings.ttsSurroundLeadMs,
            valueText = "${settings.ttsSurroundLeadMs} ms",
            minValue = SubtitleTtsTimingCalculator.MIN_SURROUND_LEAD_MS,
            maxValue = SubtitleTtsTimingCalculator.MAX_SURROUND_LEAD_MS,
            step = 50,
            enabled = enabled,
            onValueChange = { ms ->
                onUpdate { setTtsSurroundLeadMs(ms) }
            }
        )
    }

    SettingsActionRow(
        title = stringResource(R.string.tts_voice_volume_title),
        subtitle = stringResource(R.string.tts_voice_volume_subtitle),
        value = "${(settings.ttsVoiceVolume * 100).toInt()}%",
        enabled = enabled,
        onClick = {
            val next = SubtitleTtsTimingCalculator.nextSteppedOption(
                SubtitleTtsTimingCalculator.VOICE_VOLUME_STEPS,
                settings.ttsVoiceVolume
            )
            onUpdate { setTtsVoiceVolume(next) }
        }
    )

    SettingsActionRow(
        title = stringResource(R.string.tts_base_speed_title),
        subtitle = null,
        value = String.format(Locale.US, "%.2fx", settings.ttsBaseSpeed),
        enabled = enabled,
        onClick = {
            val next = SubtitleTtsTimingCalculator.nextSteppedOption(
                SubtitleTtsTimingCalculator.BASE_SPEED_STEPS,
                settings.ttsBaseSpeed
            )
            onUpdate { setTtsBaseSpeed(next) }
        }
    )

    SettingsActionRow(
        title = stringResource(R.string.tts_pitch_title),
        subtitle = null,
        value = String.format(Locale.US, "%.2f", settings.ttsPitch),
        enabled = enabled,
        onClick = {
            val next = SubtitleTtsTimingCalculator.nextSteppedOption(
                SubtitleTtsTimingCalculator.PITCH_STEPS,
                settings.ttsPitch
            )
            onUpdate { setTtsPitch(next) }
        }
    )

    SettingsToggleRow(
        title = stringResource(R.string.tts_auto_speed_title),
        subtitle = stringResource(R.string.tts_auto_speed_subtitle),
        checked = settings.ttsAutoSpeedEnabled,
        onToggle = { onUpdate { setTtsAutoSpeedEnabled(!settings.ttsAutoSpeedEnabled) } },
        enabled = enabled
    )

    if (settings.ttsAutoSpeedEnabled) {
        SettingsActionRow(
            title = stringResource(R.string.tts_max_auto_speed_title),
            subtitle = null,
            value = String.format(Locale.US, "%.2fx", settings.ttsMaxAutoSpeed),
            enabled = enabled,
            onClick = {
                val next = SubtitleTtsTimingCalculator.nextSteppedOption(
                    SubtitleTtsTimingCalculator.MAX_AUTO_SPEED_STEPS,
                    settings.ttsMaxAutoSpeed
                )
                onUpdate { setTtsMaxAutoSpeed(next) }
            }
        )
    }

    SettingsToggleRow(
        title = stringResource(R.string.tts_wait_for_cue_title),
        subtitle = stringResource(R.string.tts_wait_for_cue_subtitle),
        checked = settings.ttsWaitForCueCompletion,
        onToggle = { onUpdate { setTtsWaitForCueCompletion(!settings.ttsWaitForCueCompletion) } },
        enabled = enabled
    )

    SettingsToggleRow(
        title = stringResource(R.string.tts_transliterate_names_title),
        subtitle = stringResource(R.string.tts_transliterate_names_subtitle),
        checked = settings.ttsTransliterateEnglishNames,
        onToggle = { onUpdate { setTtsTransliterateEnglishNames(!settings.ttsTransliterateEnglishNames) } },
        enabled = enabled
    )

    SettingsToggleRow(
        title = stringResource(R.string.tts_hide_subtitles_title),
        subtitle = stringResource(R.string.tts_hide_subtitles_subtitle),
        checked = settings.ttsHideSubtitlesWhenEnabled,
        onToggle = { onUpdate { setTtsHideSubtitlesWhenEnabled(!settings.ttsHideSubtitlesWhenEnabled) } },
        enabled = enabled
    )

    if (isExoEngine) {
        SettingsToggleRow(
            title = stringResource(R.string.tts_surround_ac3_mix_title),
            subtitle = stringResource(R.string.tts_surround_ac3_mix_subtitle),
            checked = settings.ttsSurroundAc3MixEnabled,
            onToggle = { onUpdate { setTtsSurroundAc3MixEnabled(!settings.ttsSurroundAc3MixEnabled) } },
            enabled = enabled
        )
        if (settings.ttsSurroundAc3MixEnabled) {
            val ac3DisabledInManual = settings.surroundFormatMode == SurroundFormatMode.MANUAL &&
                !settings.allowAc3Passthrough &&
                !settings.isForceOpticalActive
            val hasSoftOverride = settings.effectiveTunnelingEnabled ||
                settings.effectiveDownmixEnabled ||
                settings.forceOpticalPassthrough ||
                settings.decoderPriority == 0
            if (ac3DisabledInManual) {
                SettingsNote(
                    text = stringResource(R.string.tts_surround_ac3_mix_manual_ac3_disabled_warning),
                    tone = SettingsNoteTone.Warning
                )
            } else if (hasSoftOverride) {
                SettingsNote(
                    text = stringResource(R.string.tts_surround_ac3_mix_override_note)
                )
            }
        }
    }

    SettingsToggleRow(
        title = stringResource(R.string.tts_auto_stereo_title),
        subtitle = stringResource(R.string.tts_auto_stereo_subtitle),
        checked = settings.ttsAutoStereoDownmix,
        onToggle = { onUpdate { setTtsAutoStereoDownmix(!settings.ttsAutoStereoDownmix) } },
        enabled = enabled
    )

    val context = LocalContext.current
    SettingsActionRow(
        title = stringResource(R.string.tts_preview_button),
        subtitle = null,
        enabled = enabled,
        onClick = {
            onUpdate { previewTtsVoice() }
            Toast.makeText(context, context.getString(R.string.tts_preview_toast), Toast.LENGTH_SHORT).show()
        }
    )

    SettingsActionRow(
        title = stringResource(R.string.tts_install_voice_title),
        subtitle = stringResource(R.string.tts_install_voice_subtitle),
        enabled = enabled,
        onClick = {
            onUpdate {
                val success = openOfflineVoiceDataInstaller()
                if (!success) {
                    Toast.makeText(context, context.getString(R.string.tts_install_voice_error), Toast.LENGTH_SHORT).show()
                }
            }
        }
    )
}

@Composable
internal fun TtsSettingsDialogs(
    dialog: PlaybackDialog?,
    settings: PlayerSettings,
    onUpdate: PlaybackSettingsUpdate,
    onDismiss: () -> Unit,
    ttsVoices: List<GoogleTtsVoiceInfo> = emptyList()
) {
    if (dialog != PlaybackDialog.TTS_VOICE) return
    val defaultOption = SettingsPickerOption<String?>(
        value = null,
        title = stringResource(R.string.tts_voice_default)
    )
    val voiceOptions = listOf(defaultOption) + ttsVoices.map { voice ->
        SettingsPickerOption<String?>(
            value = voice.name,
            title = voice.displayName
        )
    }
    SettingsSingleChoiceDialog(
        title = stringResource(R.string.tts_voice_title),
        subtitle = stringResource(R.string.tts_voice_subtitle),
        options = voiceOptions,
        selectedValue = settings.ttsVoiceName,
        onOptionSelected = { voiceName ->
            onUpdate { setTtsVoiceName(voiceName) }
            onDismiss()
        },
        onDismiss = onDismiss,
        width = 460.dp,
        maxHeight = 400.dp
    )
}
