package com.nuvio.tv.ui.screens.player

import androidx.media3.common.text.Cue
import androidx.media3.common.text.CueGroup
import androidx.media3.exoplayer.text.TextOutput
import com.nuvio.tv.core.player.SubtitleFonts
import com.nuvio.tv.data.local.SubtitleStyleSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

internal const val SUBTITLE_BASE_TEXT_SP = 24f
private const val STYLED_SUBTITLE_PADDING_X = 10f

internal val SubtitleStyleSettings.usesStyledRenderer: Boolean
    get() = fontId != SubtitleFonts.DEFAULT ||
        (backgroundColor ushr 24) > 0 ||
        shadowEnabled ||
        (outlineEnabled && outlineWidth != SubtitleStyleSettings.OUTLINE_WIDTH_DEFAULT)

internal fun styledSubtitlePaddingXPx(textSizePx: Float): Float =
    STYLED_SUBTITLE_PADDING_X * textSizePx / SUBTITLE_BASE_TEXT_SP

internal enum class SubtitleVerticalPosition { TOP, MIDDLE, BOTTOM }
internal enum class SubtitleHorizontalPosition { START, CENTER, END }

internal data class StyledSubtitleBlock(
    val text: CharSequence,
    val vertical: SubtitleVerticalPosition = SubtitleVerticalPosition.BOTTOM,
    val horizontal: SubtitleHorizontalPosition = SubtitleHorizontalPosition.CENTER
)

internal data class StyledSubtitleCues(val blocks: List<StyledSubtitleBlock> = emptyList()) {
    val isEmpty: Boolean get() = blocks.all { it.text.isEmpty() }
}

internal class StyledSubtitlePresenter {
    private val mutableCues = MutableStateFlow(StyledSubtitleCues())
    val cues: StateFlow<StyledSubtitleCues> = mutableCues.asStateFlow()
    private var lastCues: List<Cue> = emptyList()

    fun present(cues: List<Cue>, styled: Boolean): List<Cue> {
        lastCues = cues
        return route(styled)
    }

    fun refresh(styled: Boolean): List<Cue> = route(styled)

    fun showMpvText(text: String?) {
        val cleaned = text?.trim().orEmpty()
        mutableCues.value = if (cleaned.isEmpty()) {
            StyledSubtitleCues()
        } else {
            StyledSubtitleCues(listOf(StyledSubtitleBlock(cleaned)))
        }
    }

    fun clear() {
        lastCues = emptyList()
        mutableCues.value = StyledSubtitleCues()
    }

    private fun route(styled: Boolean): List<Cue> {
        if (!styled) {
            mutableCues.value = StyledSubtitleCues()
            return lastCues
        }
        mutableCues.value = StyledSubtitleCues(
            lastCues.mapNotNull { cue ->
                val raw = cue.text?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                StyledSubtitleBlock(raw)
            }
        )
        return emptyList()
    }
}

internal class StyledCueTextOutput(
    private val delegate: TextOutput,
    private val presentCues: (List<Cue>) -> List<Cue>
) : TextOutput {
    override fun onCues(cueGroup: CueGroup) {
        val forwarded = presentCues(cueGroup.cues)
        delegate.onCues(CueGroup(forwarded, cueGroup.presentationTimeUs))
    }

    @Deprecated("Deprecated in Media3")
    override fun onCues(cues: MutableList<Cue>) {
        delegate.onCues(CueGroup(presentCues(cues), 0L))
    }
}
