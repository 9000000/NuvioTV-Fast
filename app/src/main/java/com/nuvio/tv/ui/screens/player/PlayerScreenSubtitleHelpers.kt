package com.nuvio.tv.ui.screens.player

import android.content.Context
import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.res.ResourcesCompat
import com.nuvio.tv.R
import com.nuvio.tv.core.player.SubtitleFontStore
import com.nuvio.tv.core.player.SubtitleFonts
import com.nuvio.tv.data.local.SubtitleStyleSettings
import com.nuvio.tv.domain.model.Subtitle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.util.Collections
import java.util.WeakHashMap
import java.util.concurrent.ConcurrentHashMap

/**
 * Isolated subtitle recomposition & typeface caching helpers for [PlayerScreen].
 * Prevents per-cue recomposition of the ExoPlayerSurface/AndroidView tree and caches
 * bold/custom Typeface instances off the hot subtitle render path.
 */
internal data class SubtitleTypographyConfig(
    val size: Int,
    val fontId: String,
    val bold: Boolean,
    val textColor: Int,
    val backgroundColor: Int,
    val outlineEnabled: Boolean,
    val outlineColor: Int,
    val isAss: Boolean
)

internal data class SubtitlePositionConfig(
    val verticalOffset: Int,
    val liftPx: Float
)

private val cachedBuiltInSubtitleTypefaces = ConcurrentHashMap<Pair<String, Boolean>, Typeface>()
private val measureBoldTypefaceCache = Collections.synchronizedMap(WeakHashMap<Typeface, Typeface>())
private val SUBTITLE_TITLE_MARGIN_ISOLATED = 16.dp
private const val PLAYER_CONTROLS_FADE_DURATION_MS_ISOLATED = 200

internal fun resolveCachedSubtitleTypeface(
    context: Context,
    fontId: String,
    bold: Boolean
): Typeface {
    val cacheKey = fontId to bold
    cachedBuiltInSubtitleTypefaces[cacheKey]?.let { return it }

    val base: Typeface? = when (fontId) {
        SubtitleFonts.PHIMMOI -> runCatching { ResourcesCompat.getFont(context, R.font.fontphimmoi) }.getOrNull()
        SubtitleFonts.OSWALD -> runCatching { ResourcesCompat.getFont(context, R.font.oswald) }.getOrNull()
        SubtitleFonts.SERIF -> Typeface.SERIF
        SubtitleFonts.MONO -> Typeface.MONOSPACE
        SubtitleFonts.DEFAULT -> null
        else -> SubtitleFontStore.get(context).cachedTypeface(fontId)
    }
    val resolved = if (base != null) {
        if (bold) Typeface.create(base, Typeface.BOLD) else base
    } else {
        if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
    }
    if (!SubtitleFonts.isCustom(fontId)) {
        cachedBuiltInSubtitleTypefaces[cacheKey] = resolved
    }
    return resolved
}

internal fun resolveCachedMeasureTypeface(metrics: SubtitleTextMetrics): Typeface {
    val base = metrics.typeface ?: Typeface.DEFAULT
    return if (metrics.bold) {
        if (base === Typeface.DEFAULT) {
            Typeface.DEFAULT_BOLD
        } else {
            measureBoldTypefaceCache.getOrPut(base) {
                Typeface.create(base, Typeface.BOLD)
            }
        }
    } else {
        base
    }
}

internal fun measureSubtitleBlockPxCached(
    paint: Paint,
    text: String,
    metrics: SubtitleTextMetrics
): Float {
    paint.textSize = metrics.textSizePx
    paint.typeface = resolveCachedMeasureTypeface(metrics)
    return subtitleBlockWidthPx(text, metrics) { paint.measureText(it) }
}

@Composable
internal fun SubtitleLiftStateCoordinator(
    subtitleCueTracker: SubtitleCueTracker,
    selectedSubtitleTrackIndex: Int,
    selectedAddonSubtitle: Subtitle?,
    renderedSubtitleStyle: SubtitleStyleSettings,
    subtitleTextMetrics: SubtitleTextMetrics?,
    isPlaying: Boolean,
    previewConfiguredSubtitlePosition: Boolean,
    playerControlsVisible: Boolean,
    subtitleControlsClearancePx: Float,
    progressBarSubtitleClearancePx: Float,
    controlsTitleRightPx: Float,
    fallbackSubtitleLiftPx: Float,
    skipButtonActuallyVisible: Boolean,
    skipClearancePx: FloatState,
    postPlayOverlayVisible: Boolean,
    postPlayClearancePx: Float,
    seekOverlayVisible: Boolean,
    seekClearancePx: Float,
    onSubtitleLiftPxChanged: (Float) -> Unit
) {
    val subtitleCueState by subtitleCueTracker.state.collectAsState()
    val prescannedSubtitleTexts by subtitleCueTracker.prescannedTexts.collectAsState()
    val styledSubtitleTypeface = rememberSubtitleTypeface(renderedSubtitleStyle.fontId)
    val measuredSubtitleTextMetrics = remember(
        subtitleTextMetrics,
        renderedSubtitleStyle.usesStyledRenderer,
        styledSubtitleTypeface
    ) {
        subtitleTextMetrics?.let { metrics ->
            if (renderedSubtitleStyle.usesStyledRenderer) metrics.forStyledRenderer(styledSubtitleTypeface) else metrics
        }
    }
    val subtitleWidthKey = remember(selectedSubtitleTrackIndex, selectedAddonSubtitle, measuredSubtitleTextMetrics) {
        listOf(selectedSubtitleTrackIndex, selectedAddonSubtitle, measuredSubtitleTextMetrics)
    }
    var widestSubtitleBlockPx by remember(subtitleWidthKey) { mutableStateOf<Float?>(null) }
    val subtitleMeasurePaint = remember { Paint(Paint.ANTI_ALIAS_FLAG) }
    LaunchedEffect(subtitleWidthKey, prescannedSubtitleTexts) {
        val metrics = measuredSubtitleTextMetrics ?: return@LaunchedEffect
        val texts = prescannedSubtitleTexts
        if (texts.isEmpty()) return@LaunchedEffect
        val widest = withContext(Dispatchers.Default) {
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            texts.maxOfOrNull { measureSubtitleBlockPxCached(paint, it, metrics) }
        } ?: return@LaunchedEffect
        widestSubtitleBlockPx = maxOf(widestSubtitleBlockPx ?: 0f, widest)
    }
    LaunchedEffect(subtitleWidthKey, subtitleCueState) {
        val metrics = measuredSubtitleTextMetrics ?: return@LaunchedEffect
        if (!subtitleCueState.visible) return@LaunchedEffect
        val width = if (subtitleCueState.hasBitmap) {
            Float.MAX_VALUE
        } else {
            measureSubtitleBlockPxCached(subtitleMeasurePaint, subtitleCueState.text, metrics)
        }
        widestSubtitleBlockPx = maxOf(widestSubtitleBlockPx ?: 0f, width)
    }
    val subtitleTitleMarginPx = with(LocalDensity.current) { SUBTITLE_TITLE_MARGIN_ISOLATED.toPx() }
    val subtitleClearsControlsTitle = measuredSubtitleTextMetrics?.let {
        subtitleClearsTitle(widestSubtitleBlockPx, it.centerXPx, controlsTitleRightPx, subtitleTitleMarginPx)
    } == true
    val effectiveControlsClearancePx = effectiveSubtitleControlsClearancePx(
        fullClearancePx = subtitleControlsClearancePx,
        progressBarClearancePx = progressBarSubtitleClearancePx,
        clearsTitle = subtitleClearsControlsTitle
    )
    var heldControlsClearancePx by remember { mutableFloatStateOf(0f) }
    val controlsClearanceMeasured = playerControlsVisible && subtitleControlsClearancePx > 0f
    LaunchedEffect(controlsClearanceMeasured, effectiveControlsClearancePx) {
        heldControlsClearancePx = if (controlsClearanceMeasured) {
            maxOf(heldControlsClearancePx, effectiveControlsClearancePx)
        } else {
            0f
        }
    }
    val targetSubtitleLiftPx = computeSubtitleLiftPx(
        previewConfiguredPosition = previewConfiguredSubtitlePosition,
        controlsVisible = controlsClearanceMeasured,
        controlsClearancePx = maxOf(heldControlsClearancePx, effectiveControlsClearancePx),
        fallbackControlsLiftPx = fallbackSubtitleLiftPx,
        skipVisible = skipButtonActuallyVisible,
        skipClearancePx = skipClearancePx.floatValue,
        postPlayVisible = postPlayOverlayVisible,
        postPlayClearancePx = postPlayClearancePx,
        seekVisible = seekOverlayVisible,
        seekClearancePx = seekClearancePx
    )
    var appliedLiftPx by remember { mutableFloatStateOf(0f) }
    var pendingDropCueVersion by remember { mutableStateOf<Long?>(null) }
    var subtitleDropTimedOut by remember { mutableStateOf(false) }
    var controlsHideAnimationFinished by remember { mutableStateOf(false) }
    val latestOnSubtitleLiftPxChanged by rememberUpdatedState(onSubtitleLiftPxChanged)

    LaunchedEffect(playerControlsVisible) {
        controlsHideAnimationFinished = false
        if (!playerControlsVisible) {
            delay(PLAYER_CONTROLS_FADE_DURATION_MS_ISOLATED.toLong())
            controlsHideAnimationFinished = true
        }
    }
    val applySubtitleLiftImmediately = shouldApplySubtitleLiftImmediately(
        isPlaying = isPlaying,
        previewConfiguredPosition = previewConfiguredSubtitlePosition,
        controlsVisible = playerControlsVisible || !controlsHideAnimationFinished
    )
    LaunchedEffect(
        targetSubtitleLiftPx,
        subtitleCueState,
        applySubtitleLiftImmediately,
        subtitleDropTimedOut
    ) {
        val decision = nextSubtitleLift(
            targetLiftPx = targetSubtitleLiftPx,
            appliedLiftPx = appliedLiftPx,
            cueVersion = subtitleCueState.version,
            cueVisible = subtitleCueState.visible,
            applyImmediately = applySubtitleLiftImmediately,
            pendingDropCueVersion = pendingDropCueVersion,
            dropTimedOut = subtitleDropTimedOut
        )
        appliedLiftPx = decision.appliedLiftPx
        pendingDropCueVersion = decision.pendingDropCueVersion
        if (decision.pendingDropCueVersion == null) subtitleDropTimedOut = false
        latestOnSubtitleLiftPxChanged(decision.appliedLiftPx)
    }
    LaunchedEffect(pendingDropCueVersion) {
        if (pendingDropCueVersion != null) {
            delay(SUBTITLE_LIFT_DROP_TIMEOUT_MS)
            subtitleDropTimedOut = true
        }
    }
}

@Composable
internal fun StyledSubtitleLayer(
    styledSubtitles: StyledSubtitlePresenter,
    style: SubtitleStyleSettings,
    subtitleTextMetrics: SubtitleTextMetrics?,
    liftPx: Float,
    modifier: Modifier = Modifier
) {
    val styledSubtitleCues by styledSubtitles.cues.collectAsState()
    if (styledSubtitleCues.isEmpty) return
    val fallbackSubtitleTextSizePx = with(LocalDensity.current) {
        (SUBTITLE_BASE_TEXT_SP * style.size / 100f).sp.toPx()
    }
    StyledSubtitleOverlay(
        cues = styledSubtitleCues,
        style = style,
        textSizePx = subtitleTextMetrics?.textSizePx ?: fallbackSubtitleTextSizePx,
        liftPx = liftPx,
        modifier = modifier
    )
}
