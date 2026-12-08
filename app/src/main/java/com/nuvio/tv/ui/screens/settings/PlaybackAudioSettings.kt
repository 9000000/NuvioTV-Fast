package com.nuvio.tv.ui.screens.settings

import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nuvio.tv.R
import com.nuvio.tv.core.tts.GoogleTtsVoiceInfo
import com.nuvio.tv.data.local.AVAILABLE_SUBTITLE_LANGUAGES
import com.nuvio.tv.data.local.AudioLanguageOption
import com.nuvio.tv.data.local.AudioOutputChannels
import com.nuvio.tv.data.local.DeniedCodecHandling
import com.nuvio.tv.data.local.DownmixLfeLevel
import com.nuvio.tv.data.local.NightMode
import com.nuvio.tv.data.local.PlayerPreference
import com.nuvio.tv.data.local.PlayerSettings
import com.nuvio.tv.data.local.SurroundChannelTarget
import com.nuvio.tv.data.local.SurroundFormatMode
import com.nuvio.tv.data.local.displayName
import com.nuvio.tv.ui.screens.player.PlayerTunnelAvSyncPolicy

/** Format names in learned rejection entries ("route::GROUP"), in passthrough settings order. */
internal fun learnedRejectionFormatLabels(entries: Set<String>): String {
    val groups = entries.mapNotNull { it.substringAfterLast("::", "").takeIf { group -> group.isNotEmpty() } }.toSet()
    return listOf("AC3" to "AC-3", "EAC3" to "E-AC-3", "TRUEHD" to "TrueHD", "DTS" to "DTS", "DTS_HD" to "DTS-HD")
        .filter { (group, _) -> group in groups }
        .joinToString(", ") { (_, label) -> label }
}

/** Sound types the player plays without the video tunnel: stored for this profile plus any found this run. */
internal fun rememberedTunnelStallClasses(settings: PlayerSettings): Set<String> =
    settings.tunnelDeadAudioClasses + PlayerTunnelAvSyncPolicy.deadAudioClasses

internal fun tunnelStallSubtitle(
    classes: Set<String>,
    remembered: (String) -> String,
    nothingRemembered: String
): String {
    val labels = PlayerTunnelAvSyncPolicy.memoLabels(classes)
    return if (labels.isEmpty()) nothingRemembered else remembered(labels.joinToString(", "))
}

@Composable
internal fun PlaybackAudioSection(
    settings: PlayerSettings,
    onUpdate: PlaybackSettingsUpdate,
    onOpenDialog: (PlaybackDialog) -> Unit
) {
    val enabled = settings.playerPreference != PlayerPreference.EXTERNAL
    val isExoEngine = settings.usesExoPlayerEngine

    SettingsNote(text = stringResource(R.string.audio_passthrough_info))

    SettingsActionRow(
        title = stringResource(R.string.audio_preferred_lang),
        subtitle = null,
        value = audioLanguageLabel(settings.preferredAudioLanguage),
        enabled = enabled,
        onClick = { onOpenDialog(PlaybackDialog.AUDIO_LANGUAGE) }
    )
    SettingsActionRow(
        title = stringResource(R.string.sub_secondary_lang),
        subtitle = null,
        value = secondaryAudioLanguageLabel(settings.secondaryPreferredAudioLanguage),
        enabled = enabled,
        onClick = { onOpenDialog(PlaybackDialog.SECONDARY_AUDIO_LANGUAGE) }
    )

    if (isExoEngine) {
        SettingsToggleRow(
            title = stringResource(R.string.audio_skip_silence),
            subtitle = stringResource(R.string.audio_skip_silence_sub),
            checked = settings.skipSilence,
            onToggle = { onUpdate { setSkipSilence(!settings.skipSilence) } },
            enabled = enabled
        )
        SettingsActionRow(
            title = stringResource(R.string.audio_night_mode),
            subtitle = stringResource(R.string.audio_night_mode_sub),
            value = nightModeLabel(settings.nightMode),
            enabled = enabled,
            onClick = { onOpenDialog(PlaybackDialog.NIGHT_MODE) }
        )
    }

    SettingsToggleRow(
        title = stringResource(R.string.audio_remember_delay_per_device),
        subtitle = stringResource(R.string.audio_remember_delay_per_device_sub),
        checked = settings.rememberAudioDelayPerDevice,
        onToggle = { onUpdate { setRememberAudioDelayPerDevice(!settings.rememberAudioDelayPerDevice) } },
        enabled = enabled
    )

    SettingsSectionLabel(text = stringResource(R.string.tts_settings_header))
    SettingsToggleRow(
        title = stringResource(R.string.tts_enable_title),
        subtitle = stringResource(R.string.tts_enable_subtitle),
        checked = settings.ttsEnabled,
        onToggle = { onUpdate { setTtsEnabled(!settings.ttsEnabled) } },
        enabled = enabled
    )

    if (settings.ttsEnabled) {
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
                val next = com.nuvio.tv.core.tts.SubtitleTtsTimingCalculator.nextSteppedOption(
                    com.nuvio.tv.core.tts.SubtitleTtsTimingCalculator.MOVIE_VOLUME_STEPS,
                    settings.ttsMovieVolume
                )
                onUpdate { setTtsMovieVolume(next) }
            }
        )

        if (isExoEngine && settings.ttsSurroundAc3MixEnabled) {
            val surroundPct = kotlin.math.round(settings.ttsSurroundDuckVolume * 100f).toInt().coerceIn(0, 100)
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
        }

        SettingsActionRow(
            title = stringResource(R.string.tts_voice_volume_title),
            subtitle = stringResource(R.string.tts_voice_volume_subtitle),
            value = "${(settings.ttsVoiceVolume * 100).toInt()}%",
            enabled = enabled,
            onClick = {
                val next = com.nuvio.tv.core.tts.SubtitleTtsTimingCalculator.nextSteppedOption(
                    com.nuvio.tv.core.tts.SubtitleTtsTimingCalculator.VOICE_VOLUME_STEPS,
                    settings.ttsVoiceVolume
                )
                onUpdate { setTtsVoiceVolume(next) }
            }
        )

        SettingsActionRow(
            title = stringResource(R.string.tts_base_speed_title),
            subtitle = null,
            value = String.format(java.util.Locale.US, "%.2fx", settings.ttsBaseSpeed),
            enabled = enabled,
            onClick = {
                val next = com.nuvio.tv.core.tts.SubtitleTtsTimingCalculator.nextSteppedOption(
                    com.nuvio.tv.core.tts.SubtitleTtsTimingCalculator.BASE_SPEED_STEPS,
                    settings.ttsBaseSpeed
                )
                onUpdate { setTtsBaseSpeed(next) }
            }
        )

        SettingsActionRow(
            title = stringResource(R.string.tts_pitch_title),
            subtitle = null,
            value = String.format(java.util.Locale.US, "%.2f", settings.ttsPitch),
            enabled = enabled,
            onClick = {
                val next = com.nuvio.tv.core.tts.SubtitleTtsTimingCalculator.nextSteppedOption(
                    com.nuvio.tv.core.tts.SubtitleTtsTimingCalculator.PITCH_STEPS,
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
                value = String.format(java.util.Locale.US, "%.2fx", settings.ttsMaxAutoSpeed),
                enabled = enabled,
                onClick = {
                    val next = com.nuvio.tv.core.tts.SubtitleTtsTimingCalculator.nextSteppedOption(
                        com.nuvio.tv.core.tts.SubtitleTtsTimingCalculator.MAX_AUTO_SPEED_STEPS,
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
                    !(settings.forceOpticalPassthrough && settings.decoderPriority != 0)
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

    if (!isExoEngine) return

    SettingsSectionLabel(text = stringResource(R.string.audio_advanced_section))
    SettingsNote(text = stringResource(R.string.audio_advanced_warning), tone = SettingsNoteTone.Warning)

    SettingsActionRow(
        title = stringResource(R.string.audio_decoder_priority),
        subtitle = null,
        value = decoderPriorityLabel(settings.decoderPriority),
        enabled = enabled,
        onClick = { onOpenDialog(PlaybackDialog.DECODER_PRIORITY) }
    )
    SettingsToggleRow(
        title = stringResource(R.string.audio_enable_downmix_title),
        subtitle = stringResource(R.string.audio_enable_downmix_subtitle),
        checked = settings.effectiveDownmixEnabled,
        onToggle = { onUpdate { setDownmixEnabled(!settings.effectiveDownmixEnabled) } },
        enabled = enabled && settings.decoderPriority != 0
    )
    if (settings.effectiveDownmixEnabled) {
        SettingsActionRow(
            title = stringResource(R.string.audio_number_of_channels),
            subtitle = null,
            value = settings.audioOutputChannels.displayLabel,
            enabled = enabled,
            onClick = { onOpenDialog(PlaybackDialog.AUDIO_OUTPUT_CHANNELS) }
        )
        SettingsToggleRow(
            title = stringResource(R.string.audio_maintain_original_audio_on_downmix_title),
            subtitle = stringResource(R.string.audio_maintain_original_audio_on_downmix_subtitle),
            checked = settings.maintainOriginalAudioOnDownmix,
            onToggle = { onUpdate { setMaintainOriginalAudioOnDownmix(!settings.maintainOriginalAudioOnDownmix) } },
            enabled = enabled
        )
        SettingsActionRow(
            title = stringResource(R.string.audio_downmix_lfe_level),
            subtitle = stringResource(R.string.audio_downmix_lfe_level_sub),
            value = downmixLfeLevelLabel(settings.downmixLfeLevel),
            enabled = enabled && !settings.audioOutputChannels.hasLfe,
            onClick = { onOpenDialog(PlaybackDialog.DOWNMIX_LFE_LEVEL) }
        )
    }
    SettingsToggleRow(
        title = stringResource(R.string.audio_tunneled),
        subtitle = if (settings.isTunnelingCompatible) {
            stringResource(R.string.audio_tunneled_sub)
        } else {
            stringResource(R.string.audio_tunneled_sub_prefer_app)
        },
        checked = settings.effectiveTunnelingEnabled,
        onToggle = { onUpdate { setTunnelingEnabled(!settings.effectiveTunnelingEnabled) } },
        enabled = enabled && settings.isTunnelingCompatible
    )

    SurroundSettingsRows(settings = settings, enabled = enabled, onUpdate = onUpdate, onOpenDialog = onOpenDialog)

    SettingsToggleRow(
        title = stringResource(R.string.audio_force_optical_passthrough),
        subtitle = stringResource(R.string.audio_force_optical_passthrough_sub),
        checked = settings.forceOpticalPassthrough && settings.decoderPriority != 0,
        onToggle = { onUpdate { setForceOpticalPassthrough(!settings.forceOpticalPassthrough) } },
        enabled = enabled && settings.decoderPriority != 0
    )
}

@Composable
private fun SurroundSettingsRows(
    settings: PlayerSettings,
    enabled: Boolean,
    onUpdate: PlaybackSettingsUpdate,
    onOpenDialog: (PlaybackDialog) -> Unit
) {
    val context = LocalContext.current

    SettingsSectionLabel(text = stringResource(R.string.audio_surround_header))
    SettingsActionRow(
        title = stringResource(R.string.audio_surround_format_mode),
        subtitle = null,
        value = surroundFormatModeLabel(settings.surroundFormatMode),
        enabled = enabled,
        onClick = { onOpenDialog(PlaybackDialog.SURROUND_FORMAT_MODE) }
    )

    if (settings.surroundFormatMode == SurroundFormatMode.AUTO) {
        SettingsToggleRow(
            title = stringResource(R.string.audio_surround_tv_arc_soundbar),
            subtitle = stringResource(R.string.audio_surround_tv_arc_soundbar_sub),
            checked = settings.surroundTvArcSoundbar,
            onToggle = { onUpdate { setSurroundTvArcSoundbar(!settings.surroundTvArcSoundbar) } },
            enabled = enabled && settings.decoderPriority != 0
        )
    }

    if (settings.surroundFormatMode == SurroundFormatMode.MANUAL) {
        val deviceOnly = settings.decoderPriority == 0
        val switchesEnabled = enabled && !deviceOnly
        SettingsToggleRow(
            title = stringResource(R.string.audio_surround_allow_ac3),
            subtitle = stringResource(R.string.audio_surround_allow_ac3_sub),
            checked = settings.allowAc3Passthrough || deviceOnly,
            onToggle = { onUpdate { setAllowAc3Passthrough(!settings.allowAc3Passthrough) } },
            enabled = switchesEnabled
        )
        SettingsToggleRow(
            title = stringResource(R.string.audio_surround_allow_eac3),
            subtitle = stringResource(R.string.audio_surround_allow_eac3_sub),
            checked = settings.allowEac3Passthrough || deviceOnly,
            onToggle = { onUpdate { setAllowEac3Passthrough(!settings.allowEac3Passthrough) } },
            enabled = switchesEnabled
        )
        SettingsToggleRow(
            title = stringResource(R.string.audio_surround_allow_truehd),
            subtitle = stringResource(R.string.audio_surround_allow_truehd_sub),
            checked = settings.allowTruehdPassthrough || deviceOnly,
            onToggle = { onUpdate { setAllowTruehdPassthrough(!settings.allowTruehdPassthrough) } },
            enabled = switchesEnabled
        )
        SettingsToggleRow(
            title = stringResource(R.string.audio_surround_allow_dts),
            subtitle = stringResource(R.string.audio_surround_allow_dts_sub),
            checked = settings.allowDtsPassthrough || deviceOnly,
            onToggle = { onUpdate { setAllowDtsPassthrough(!settings.allowDtsPassthrough) } },
            enabled = switchesEnabled
        )
        SettingsToggleRow(
            title = stringResource(R.string.audio_surround_allow_dtshd),
            subtitle = stringResource(R.string.audio_surround_allow_dtshd_sub),
            checked = settings.allowDtshdPassthrough || deviceOnly,
            onToggle = { onUpdate { setAllowDtshdPassthrough(!settings.allowDtshdPassthrough) } },
            enabled = switchesEnabled
        )
        val transcodeDenied = settings.deniedCodecHandling == DeniedCodecHandling.TRANSCODE_AC3
        SettingsToggleRow(
            title = stringResource(R.string.audio_surround_transcode_denied),
            subtitle = stringResource(R.string.audio_surround_transcode_denied_sub),
            checked = transcodeDenied && !deviceOnly,
            onToggle = { onUpdate { setTranscodeDeniedToAc3(!transcodeDenied) } },
            enabled = switchesEnabled
        )
    }

    SettingsActionRow(
        title = stringResource(R.string.audio_surround_channel_target),
        subtitle = null,
        value = surroundChannelTargetLabel(settings.surroundChannelTarget),
        enabled = enabled && settings.decoderPriority != 0,
        onClick = { onOpenDialog(PlaybackDialog.SURROUND_CHANNEL_TARGET) }
    )
    SettingsToggleRow(
        title = stringResource(R.string.audio_use_system_passthrough),
        subtitle = stringResource(R.string.audio_use_system_passthrough_sub),
        checked = settings.useSystemPassthrough,
        onToggle = { onUpdate { setUseSystemPassthrough(!settings.useSystemPassthrough) } },
        enabled = enabled
    )
    SettingsActionRow(
        title = stringResource(R.string.audio_surround_reset_iec_probe),
        subtitle = stringResource(R.string.audio_surround_reset_iec_probe_sub),
        enabled = enabled && !settings.useSystemPassthrough,
        onClick = { onUpdate { resetIecPassthroughProbe() } }
    )

    val clearedMessage = stringResource(R.string.audio_forget_rejections_done)
    val nothingLearned = stringResource(R.string.audio_forget_rejections_none)
    val learnedFormats = learnedRejectionFormatLabels(settings.audioRejectionsConfirmed)
    SettingsActionRow(
        title = stringResource(R.string.audio_forget_rejections_title),
        subtitle = stringResource(R.string.audio_forget_rejections_sub),
        value = learnedFormats.ifEmpty { nothingLearned },
        trailingIcon = null,
        enabled = enabled && learnedFormats.isNotEmpty(),
        onClick = {
            onUpdate { forgetLearnedAudioRejections() }
            Toast.makeText(context, clearedMessage, Toast.LENGTH_SHORT).show()
        }
    )

    val stallsClearedMessage = stringResource(R.string.audio_forget_tunnel_stalls_done)
    val nothingRemembered = stringResource(R.string.audio_forget_tunnel_stalls_none)
    var stallMemoCleared by remember { mutableStateOf(false) }
    val stallClasses = if (stallMemoCleared) settings.tunnelDeadAudioClasses else rememberedTunnelStallClasses(settings)
    SettingsActionRow(
        title = stringResource(R.string.audio_forget_tunnel_stalls_title),
        subtitle = tunnelStallSubtitle(
            stallClasses,
            remembered = { formats -> context.getString(R.string.audio_forget_tunnel_stalls_sub, formats) },
            nothingRemembered = nothingRemembered
        ),
        trailingIcon = null,
        enabled = enabled && stallClasses.isNotEmpty(),
        onClick = {
            stallMemoCleared = true
            onUpdate { forgetTunnelStalls() }
            Toast.makeText(context, stallsClearedMessage, Toast.LENGTH_SHORT).show()
        }
    )
}

@Composable
internal fun audioLanguageLabel(code: String): String = when (code) {
    AudioLanguageOption.DEFAULT -> stringResource(R.string.audio_lang_default)
    AudioLanguageOption.DEVICE -> stringResource(R.string.audio_lang_device)
    AudioLanguageOption.ORIGINAL -> stringResource(R.string.audio_lang_original)
    else -> AVAILABLE_SUBTITLE_LANGUAGES.find { it.code == code }?.displayName ?: code
}

@Composable
private fun secondaryAudioLanguageLabel(code: String?): String = when {
    code == null -> stringResource(R.string.sub_not_set)
    code.equals(AudioLanguageOption.ORIGINAL, ignoreCase = true) -> stringResource(R.string.audio_lang_original)
    else -> AVAILABLE_SUBTITLE_LANGUAGES.find { it.code == code }?.displayName ?: code
}

@Composable
internal fun decoderPriorityLabel(priority: Int): String = when (priority) {
    0 -> stringResource(R.string.audio_decoder_device_only)
    2 -> stringResource(R.string.audio_decoder_prefer_app)
    else -> stringResource(R.string.audio_decoder_prefer_device)
}

@Composable
private fun surroundFormatModeLabel(mode: SurroundFormatMode): String = when (mode) {
    SurroundFormatMode.AUTO -> stringResource(R.string.audio_surround_mode_auto)
    SurroundFormatMode.MANUAL -> stringResource(R.string.audio_surround_mode_manual)
}

@Composable
private fun surroundChannelTargetLabel(target: SurroundChannelTarget): String = when (target) {
    SurroundChannelTarget.AUTO -> stringResource(R.string.audio_surround_channel_auto)
    SurroundChannelTarget.CH_2_0 -> stringResource(R.string.audio_surround_channel_2_0)
    SurroundChannelTarget.CH_5_1 -> stringResource(R.string.audio_surround_channel_5_1)
    SurroundChannelTarget.CH_7_1 -> stringResource(R.string.audio_surround_channel_7_1)
}

@Composable
private fun downmixLfeLevelLabel(level: DownmixLfeLevel): String = when (level) {
    DownmixLfeLevel.OFF -> stringResource(R.string.audio_downmix_lfe_level_off)
    DownmixLfeLevel.HALF -> stringResource(R.string.audio_downmix_lfe_level_half)
    DownmixLfeLevel.FULL -> stringResource(R.string.audio_downmix_lfe_level_full)
}

@Composable
private fun nightModeLabel(mode: NightMode): String = when (mode) {
    NightMode.OFF -> stringResource(R.string.audio_night_mode_off)
    NightMode.LIGHT -> stringResource(R.string.audio_night_mode_light)
    NightMode.MEDIUM -> stringResource(R.string.audio_night_mode_medium)
    NightMode.STRONG -> stringResource(R.string.audio_night_mode_strong)
}

@Composable
internal fun AudioSettingsDialogs(
    dialog: PlaybackDialog?,
    settings: PlayerSettings,
    onUpdate: PlaybackSettingsUpdate,
    onDismiss: () -> Unit,
    ttsVoices: List<GoogleTtsVoiceInfo> = emptyList()
) {
    when (dialog) {
        PlaybackDialog.TTS_VOICE -> {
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
        PlaybackDialog.AUDIO_LANGUAGE -> AudioLanguageSelectionDialog(
            selectedLanguage = settings.preferredAudioLanguage,
            onLanguageSelected = { language ->
                onUpdate { setPreferredAudioLanguage(language) }
                onDismiss()
            },
            onDismiss = onDismiss
        )
        PlaybackDialog.SECONDARY_AUDIO_LANGUAGE -> LanguageSelectionDialog(
            title = stringResource(R.string.sub_secondary_lang),
            selectedLanguage = settings.secondaryPreferredAudioLanguage,
            showNoneOption = true,
            extraOptions = listOf(
                AudioLanguageOption.ORIGINAL to stringResource(R.string.audio_lang_original)
            ),
            onLanguageSelected = { language ->
                onUpdate { setSecondaryPreferredAudioLanguage(language) }
                onDismiss()
            },
            onDismiss = onDismiss
        )
        PlaybackDialog.AUDIO_OUTPUT_CHANNELS -> AudioOutputChannelsDialog(
            selectedChannels = settings.audioOutputChannels,
            onChannelsSelected = { channels ->
                onUpdate { setAudioOutputChannels(channels) }
                onDismiss()
            },
            onDismiss = onDismiss
        )
        PlaybackDialog.DOWNMIX_LFE_LEVEL -> SettingsSingleChoiceDialog(
            title = stringResource(R.string.audio_downmix_lfe_level),
            subtitle = stringResource(R.string.audio_downmix_lfe_level_desc),
            options = DownmixLfeLevel.entries.map { SettingsPickerOption(it, downmixLfeLevelLabel(it)) },
            selectedValue = settings.downmixLfeLevel,
            onOptionSelected = { level ->
                onUpdate { setDownmixLfeLevel(level) }
                onDismiss()
            },
            onDismiss = onDismiss,
            width = 420.dp,
            maxHeight = 320.dp
        )
        PlaybackDialog.NIGHT_MODE -> NightModeDialog(
            selectedMode = settings.nightMode,
            onModeSelected = { mode ->
                onUpdate { setNightMode(mode) }
                onDismiss()
            },
            onDismiss = onDismiss
        )
        PlaybackDialog.DECODER_PRIORITY -> DecoderPriorityDialog(
            selectedPriority = settings.decoderPriority,
            onPrioritySelected = { priority ->
                onUpdate { setDecoderPriority(priority) }
                onDismiss()
            },
            onDismiss = onDismiss
        )
        PlaybackDialog.SURROUND_FORMAT_MODE -> SurroundFormatModeDialog(
            selectedMode = settings.surroundFormatMode,
            onModeSelected = { mode ->
                onUpdate { setSurroundFormatMode(mode) }
                onDismiss()
            },
            onDismiss = onDismiss
        )
        PlaybackDialog.SURROUND_CHANNEL_TARGET -> SurroundChannelTargetDialog(
            selectedTarget = settings.surroundChannelTarget,
            onTargetSelected = { target ->
                onUpdate { setSurroundChannelTarget(target) }
                onDismiss()
            },
            onDismiss = onDismiss
        )
        else -> Unit
    }
}

@Composable
private fun AudioOutputChannelsDialog(
    selectedChannels: AudioOutputChannels,
    onChannelsSelected: (AudioOutputChannels) -> Unit,
    onDismiss: () -> Unit
) {
    SettingsSingleChoiceDialog(
        title = stringResource(R.string.audio_number_of_channels),
        subtitle = stringResource(R.string.audio_number_of_channels_desc),
        options = AudioOutputChannels.entries.map { SettingsPickerOption(it, it.displayLabel) },
        selectedValue = selectedChannels,
        onOptionSelected = onChannelsSelected,
        onDismiss = onDismiss,
        width = 420.dp,
        maxHeight = 420.dp
    )
}

@Composable
private fun NightModeDialog(
    selectedMode: NightMode,
    onModeSelected: (NightMode) -> Unit,
    onDismiss: () -> Unit
) {
    val options = listOf(
        SettingsPickerOption(NightMode.OFF, stringResource(R.string.audio_night_mode_off)),
        SettingsPickerOption(
            NightMode.LIGHT,
            stringResource(R.string.audio_night_mode_light),
            stringResource(R.string.audio_night_mode_light_desc)
        ),
        SettingsPickerOption(
            NightMode.MEDIUM,
            stringResource(R.string.audio_night_mode_medium),
            stringResource(R.string.audio_night_mode_medium_desc)
        ),
        SettingsPickerOption(
            NightMode.STRONG,
            stringResource(R.string.audio_night_mode_strong),
            stringResource(R.string.audio_night_mode_strong_desc)
        )
    )

    SettingsSingleChoiceDialog(
        title = stringResource(R.string.audio_night_mode),
        subtitle = stringResource(R.string.audio_night_mode_desc),
        options = options,
        selectedValue = selectedMode,
        onOptionSelected = onModeSelected,
        onDismiss = onDismiss,
        width = 420.dp,
        maxHeight = 320.dp
    )
}

@Composable
private fun AudioLanguageSelectionDialog(
    selectedLanguage: String,
    onLanguageSelected: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val specialOptions = listOf(
        AudioLanguageOption.DEFAULT to stringResource(R.string.audio_lang_default),
        AudioLanguageOption.DEVICE to stringResource(R.string.audio_lang_device),
        AudioLanguageOption.ORIGINAL to stringResource(R.string.audio_lang_original)
    )
    val originalHint = stringResource(R.string.audio_lang_original_hint)
    val allOptions = specialOptions.map { (code, name) ->
        SettingsPickerOption(
            value = code,
            title = name,
            description = if (code == AudioLanguageOption.ORIGINAL) originalHint else null
        )
    } + AVAILABLE_SUBTITLE_LANGUAGES.sortedBy { it.displayName.lowercase() }.map {
        SettingsPickerOption(
            value = it.code,
            title = it.displayName,
            trailing = it.code.uppercase()
        )
    }

    SettingsSingleChoiceDialog(
        title = stringResource(R.string.audio_preferred_lang),
        options = allOptions,
        selectedValue = selectedLanguage,
        onOptionSelected = onLanguageSelected,
        onDismiss = onDismiss,
        width = 400.dp,
        maxHeight = 320.dp
    )
}

@Composable
private fun SurroundFormatModeDialog(
    selectedMode: SurroundFormatMode,
    onModeSelected: (SurroundFormatMode) -> Unit,
    onDismiss: () -> Unit
) {
    val options = listOf(
        SettingsPickerOption(
            SurroundFormatMode.AUTO,
            stringResource(R.string.audio_surround_mode_auto),
            stringResource(R.string.audio_surround_mode_auto_desc)
        ),
        SettingsPickerOption(
            SurroundFormatMode.MANUAL,
            stringResource(R.string.audio_surround_mode_manual),
            stringResource(R.string.audio_surround_mode_manual_desc)
        )
    )

    SettingsSingleChoiceDialog(
        title = stringResource(R.string.audio_surround_format_mode),
        subtitle = stringResource(R.string.audio_surround_format_dialog_subtitle),
        options = options,
        selectedValue = selectedMode,
        onOptionSelected = onModeSelected,
        onDismiss = onDismiss,
        width = 460.dp,
        maxHeight = 320.dp
    )
}

@Composable
private fun SurroundChannelTargetDialog(
    selectedTarget: SurroundChannelTarget,
    onTargetSelected: (SurroundChannelTarget) -> Unit,
    onDismiss: () -> Unit
) {
    val options = listOf(
        SettingsPickerOption(
            SurroundChannelTarget.AUTO,
            stringResource(R.string.audio_surround_channel_auto),
            stringResource(R.string.audio_surround_channel_auto_desc)
        ),
        SettingsPickerOption(
            SurroundChannelTarget.CH_2_0,
            stringResource(R.string.audio_surround_channel_2_0),
            stringResource(R.string.audio_surround_channel_2_0_desc)
        ),
        SettingsPickerOption(
            SurroundChannelTarget.CH_5_1,
            stringResource(R.string.audio_surround_channel_5_1),
            stringResource(R.string.audio_surround_channel_5_1_desc)
        ),
        SettingsPickerOption(
            SurroundChannelTarget.CH_7_1,
            stringResource(R.string.audio_surround_channel_7_1),
            stringResource(R.string.audio_surround_channel_7_1_desc)
        )
    )

    SettingsSingleChoiceDialog(
        title = stringResource(R.string.audio_surround_channel_target),
        subtitle = stringResource(R.string.audio_surround_channel_target_dialog_subtitle),
        options = options,
        selectedValue = selectedTarget,
        onOptionSelected = onTargetSelected,
        onDismiss = onDismiss,
        width = 460.dp,
        maxHeight = 420.dp
    )
}

@Composable
internal fun DecoderPriorityDialog(
    selectedPriority: Int,
    onPrioritySelected: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val options = listOf(
        SettingsPickerOption(0, stringResource(R.string.audio_decoder_device_only), stringResource(R.string.audio_decoder_device_only_desc)),
        SettingsPickerOption(1, stringResource(R.string.audio_decoder_prefer_device), stringResource(R.string.audio_decoder_prefer_device_desc)),
        SettingsPickerOption(2, stringResource(R.string.audio_decoder_prefer_app), stringResource(R.string.audio_decoder_prefer_app_desc))
    )

    SettingsSingleChoiceDialog(
        title = stringResource(R.string.audio_decoder_priority),
        subtitle = stringResource(R.string.audio_decoder_controls),
        options = options,
        selectedValue = selectedPriority,
        onOptionSelected = onPrioritySelected,
        onDismiss = onDismiss,
        width = 420.dp,
        maxHeight = 320.dp
    )
}

