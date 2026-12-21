package com.nuvio.tv.ui.components

import com.nuvio.tv.ui.screens.home.continueWatchingItemKey

import android.view.KeyEvent as AndroidKeyEvent
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.nuvio.tv.R
import com.nuvio.tv.domain.model.CardDepthSurface
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.zIndex
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.tv.material3.Border
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.Text
import com.nuvio.tv.ui.screens.home.ContinueWatchingItem
import com.nuvio.tv.ui.screens.home.canMarkWatched
import com.nuvio.tv.ui.screens.home.logoUrl
import com.nuvio.tv.ui.screens.home.resolveExpandedBackdropArtwork
import com.nuvio.tv.ui.leanback.core.LeanbackCardExpandSpec
import com.nuvio.tv.ui.theme.NuvioTheme
import androidx.compose.ui.platform.LocalContext
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.transformations
import coil3.request.crossfade
import java.util.concurrent.TimeUnit
import com.nuvio.tv.ui.util.recompositionHighlighter
import com.nuvio.tv.ui.util.localizeEpisodeTitle
import com.nuvio.tv.ui.util.rememberLongPressKeyTracker
import com.nuvio.tv.ui.util.computeAirDateBadgeText
import com.nuvio.tv.ui.util.computeAirDateBadgeTextShort
import com.nuvio.tv.ui.util.computePremiereBadgeText
import com.nuvio.tv.domain.model.ContinueWatchingCardStyle
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.text.TextStyle
import com.nuvio.tv.domain.model.CardDepthStyle
import kotlinx.coroutines.delay
import com.nuvio.tv.ui.util.contentTextDirection

private val BadgeShape = RoundedCornerShape(NuvioTheme.radii.xs)
private val CwNewEpisodeBadgeColor = Color(0xFF1D4ED8)
internal val CwNewSeasonBadgeColor = Color(0xFFB45309)
internal val CwPremiereBadgeColor = Color(0xFF7C3AED)

/** URLs that failed to load — skip them immediately on next recomposition. */
internal val brokenImageUrls = java.util.Collections.synchronizedSet(mutableSetOf<String>())

// How long a focused card waits before its title starts scrolling, so briefly passing focus stays still.
private const val TITLE_MARQUEE_DELAY_MS = 3_000L

// Poster cards are narrower than landscape cards, so the title is scaled down to fit more of it.
private const val POSTER_TITLE_SCALE = 0.85f

// Line height multiplier for the poster title, kept near 1 so the row below the artwork stays compact.
private const val POSTER_TITLE_LINE_HEIGHT = 1.1f

internal fun TextStyle.posterTitleStyle(): TextStyle {
    val scaled = fontSize * POSTER_TITLE_SCALE
    return copy(fontSize = scaled, lineHeight = scaled * POSTER_TITLE_LINE_HEIGHT)
}

// Fixed height of the poster title row, sized for the two lines the mobile card allows.
private val POSTER_TITLE_BLOCK_HEIGHT = 30.dp

// Width to height ratio of poster art, used to size the wide card's artwork strip.
private const val WIDE_POSTER_ASPECT = 2f / 3f

// The wide card fills its strip with poster art, so the strip width follows the card height and the poster is never cropped.
internal fun continueWatchingArtworkWidth(
    cardStyle: ContinueWatchingCardStyle,
    cardWidth: Dp,
    cardHeight: Dp
): Dp = if (cardStyle == ContinueWatchingCardStyle.WIDE) cardHeight * WIDE_POSTER_ASPECT else cardWidth

@OptIn(ExperimentalTvMaterial3Api::class, ExperimentalComposeUiApi::class, ExperimentalFoundationApi::class)
@Composable
fun ContinueWatchingSection(
    items: List<ContinueWatchingItem>,
    onItemClick: (ContinueWatchingItem) -> Unit,
    onDetailsClick: (ContinueWatchingItem) -> Unit = onItemClick,
    onRemoveItem: (ContinueWatchingItem) -> Unit,
    onStartFromBeginning: (ContinueWatchingItem) -> Unit = {},
    showManualPlayOption: Boolean = false,
    onPlayManually: (ContinueWatchingItem) -> Unit = {},
    onMarkWatched: (ContinueWatchingItem) -> Unit = {},
    modifier: Modifier = Modifier,
    title: String? = null,
    focusedItemIndex: Int = -1,
    onItemFocused: (itemIndex: Int) -> Unit = {},
    blurUnwatchedEpisodes: Boolean = false,
    useEpisodeThumbnails: Boolean = true,
    downFocusRequester: FocusRequester? = null,
    entryFocusRequester: FocusRequester? = null,
    focusRequesters: MutableMap<Int, FocusRequester> = remember { mutableMapOf() },
    rowFocusRequester: FocusRequester = remember { FocusRequester() },
    listState: LazyListState = rememberLazyListState(),
    lastFocusedIndexState: MutableIntState = remember { mutableIntStateOf(-1) },
    cardWidth: Dp = 288.dp,
    imageHeight: Dp = 162.dp,
    cardStyle: ContinueWatchingCardStyle = ContinueWatchingCardStyle.CARD,
    cornerRadius: Dp = NuvioTheme.radii.md,
    posterTitleOverride: TextStyle? = null,
    useExpandedBackdropArt: Boolean = false,
    alwaysShowLandscapeClearlogo: Boolean = LocalAlwaysBackdropWithLogo.current
) {
    if (items.isEmpty()) return

    var lastFocusedIndex by lastFocusedIndexState
    var lastRequestedFocusIndex by remember { mutableIntStateOf(-1) }
    var pendingFocusIndex by remember { mutableStateOf<Int?>(null) }
    var optionsItem by remember { mutableStateOf<ContinueWatchingItem?>(null) }

    // Restore focus to specific item if requested
    LaunchedEffect(focusedItemIndex) {
        if (focusedItemIndex >= 0 && focusedItemIndex < items.size) {
            if (lastRequestedFocusIndex == focusedItemIndex) return@LaunchedEffect
            var focused = false
            for (attempt in 0 until 3) {
                withFrameNanos { }
                val requester = focusRequesters[focusedItemIndex] ?: continue
                focused = runCatching { requester.requestFocus() }.isSuccess
                if (focused) break
            }
            if (focused) {
                lastRequestedFocusIndex = focusedItemIndex
            }
        } else {
            lastRequestedFocusIndex = -1
        }
    }

    Column(modifier = modifier.then(
        if (entryFocusRequester != null) Modifier.focusRequester(entryFocusRequester) else Modifier
    )) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = NuvioTheme.spacing.xxxl, end = NuvioTheme.spacing.xxxl, bottom = NuvioTheme.spacing.lg),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title ?: stringResource(R.string.continue_watching),
                style = MaterialTheme.typography.headlineMedium,
                color = NuvioTheme.colors.TextPrimary
            )
        }

        val density = LocalDensity.current
        val defaultBringIntoViewSpec = LocalBringIntoViewSpec.current
        val layoutDirection = LocalLayoutDirection.current
        val isRtl = layoutDirection == LayoutDirection.Rtl
        val animationsEnabled = NuvioTheme.animationsEnabled
        val horizontalBringIntoViewSpec = remember(density, defaultBringIntoViewSpec, isRtl, animationsEnabled) {
            val startPx = with(density) { NuvioTheme.spacing.xxxl.roundToPx() }
            @Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
            object : BringIntoViewSpec {
                override val scrollAnimationSpec: AnimationSpec<Float> =
                    if (animationsEnabled) tween(durationMillis = 110, easing = LinearOutSlowInEasing) else snap()
                override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float {
                    val childSize = kotlin.math.abs(size)
                    if (isRtl) {
                        val childSmallerThanParent = childSize <= containerSize
                        val initialTarget = containerSize - startPx.toFloat()
                        val targetForTrailingEdge =
                            if (childSmallerThanParent && initialTarget < childSize) {
                                childSize
                            } else {
                                initialTarget
                            }
                        return (offset + size) - targetForTrailingEdge
                    } else {
                        val target = startPx.toFloat()
                        val space = containerSize - target
                        val leading = if (childSize <= containerSize && space < childSize) containerSize - childSize else target
                        return offset - leading
                    }
                }
            }
        }

        CompositionLocalProvider(LocalBringIntoViewSpec provides horizontalBringIntoViewSpec) {
        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(rowFocusRequester)
                .then(
                    @Suppress("DEPRECATION")
                    Modifier.focusRestorer {
                        val visibleIndices = listState.layoutInfo.visibleItemsInfo
                            .map { it.index }
                            .filter { it in items.indices }
                        val idx = lastFocusedIndex.takeIf { it in visibleIndices }
                            ?: visibleIndices.firstOrNull()
                        idx?.let { focusRequesters[it] }
                            ?: FocusRequester.Default
                    }
                )
                .focusGroup(),
            contentPadding = PaddingValues(horizontal = NuvioTheme.spacing.xxxl),
            horizontalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.lg),
            state = listState
        ) {
            itemsIndexed(
                items = items,
                key = { _, progress -> continueWatchingItemKey(progress) }
            ) { index, progress ->
                val requester = focusRequesters.getOrPut(index) { FocusRequester() }
                val focusModifier = Modifier.focusRequester(requester)
                val stableOnClick = remember(progress) { { onItemClick(progress) } }
                val stableOnLongPress = remember(progress) { { optionsItem = progress } }
                var isCardFocused by remember { mutableStateOf(false) }

                    ContinueWatchingCard(
                    item = progress,
                    onClick = stableOnClick,
                    onLongPress = stableOnLongPress,
                    blurUnwatchedEpisodes = blurUnwatchedEpisodes,
                    useEpisodeThumbnails = useEpisodeThumbnails,
                    cardWidth = cardWidth,
                    imageHeight = imageHeight,
                    cardStyle = cardStyle,
                    cornerRadius = cornerRadius,
                    isFocused = isCardFocused,
                    posterTitleOverride = posterTitleOverride,
                    useExpandedBackdropArt = useExpandedBackdropArt,
                    alwaysShowLandscapeClearlogo = alwaysShowLandscapeClearlogo,
                    modifier = Modifier
                        .onFocusChanged { focusState ->
                            isCardFocused = focusState.isFocused
                            if (focusState.isFocused) {
                                if (lastFocusedIndex != index) {
                                    lastFocusedIndex = index
                                }
                                onItemFocused(index)
                            }
                        }
                        .then(
                            if (downFocusRequester != null) {
                                Modifier.focusProperties { down = downFocusRequester }
                            } else Modifier
                        )
                        .then(focusModifier)
                )
            }
        }
        } // CompositionLocalProvider
    }

    val menuItem = optionsItem
    if (menuItem != null) {
        ContinueWatchingOptionsDialog(
            item = menuItem,
            onDismiss = { optionsItem = null },
            onRemove = {
                val targetIndex = if (items.size <= 1) null else minOf(lastFocusedIndex, items.size - 2)
                pendingFocusIndex = targetIndex
                onRemoveItem(menuItem)
                optionsItem = null
            },
            onDetails = {
                onDetailsClick(menuItem)
                optionsItem = null
            },
            onStartFromBeginning = {
                onStartFromBeginning(menuItem)
                optionsItem = null
            },
            showPlayManually = showManualPlayOption,
            onPlayManually = {
                onPlayManually(menuItem)
                optionsItem = null
            },
            onMarkWatched = {
                pendingFocusIndex = if (items.size <= 1) null else minOf(lastFocusedIndex, items.lastIndex)
                onMarkWatched(menuItem)
                optionsItem = null
            }
        )
    }

    LaunchedEffect(items.size, pendingFocusIndex) {
        val target = pendingFocusIndex
        if (target != null && target >= 0) {
            val requester = focusRequesters[target]
            if (requester != null) {
                var focused = false
                for (attempt in 0 until 3) {
                    withFrameNanos { }
                    focused = runCatching { requester.requestFocus() }.isSuccess
                    if (focused) break
                }
                if (focused) {
                    lastRequestedFocusIndex = target
                }
            }
            pendingFocusIndex = null
        }
    }
}

// Poster cards always show poster art, so the episode thumbnail setting does not apply to them.
internal fun continueWatchingUsesEpisodeThumbnails(
    cardStyle: ContinueWatchingCardStyle,
    useEpisodeThumbnails: Boolean
): Boolean = useEpisodeThumbnails && cardStyle != ContinueWatchingCardStyle.POSTER

// Selects the primary Continue Watching image URL, shared by the card and the home-row prefetch so both request the same model.
internal fun continueWatchingImageModel(
    item: ContinueWatchingItem,
    useEpisodeThumbnails: Boolean,
    preferPosterArtwork: Boolean = false
): String? {
    val customLandscape = when (item) {
        is ContinueWatchingItem.InProgress -> item.customLandscapePoster
        is ContinueWatchingItem.NextUp -> item.customLandscapePoster
    }
    // Poster art is already 2:3 so it wins here, and only an opted-in episode thumbnail outranks it.
    if (preferPosterArtwork) {
        val posterProgress = (item as? ContinueWatchingItem.InProgress)?.progress
        val posterNextUp = (item as? ContinueWatchingItem.NextUp)?.info
        val poster = posterNextUp?.poster ?: posterProgress?.poster
        val backdrop = posterNextUp?.backdrop ?: posterProgress?.backdrop
        val thumbnail = posterNextUp?.thumbnail
            ?: (item as? ContinueWatchingItem.InProgress)?.episodeThumbnail
        fun firstUsable(vararg candidates: String?): String? =
            candidates.firstOrNull { !it.isNullOrBlank() && it !in brokenImageUrls }?.trim()
        // Movies carry no episode thumbnail, so they keep their poster without needing a content type check.
        // A thumbnail that is switched off leaves the chain entirely, because Trakt rows hydrate their artwork late and a demoted thumbnail would show until it lands.
        return if (useEpisodeThumbnails) {
            firstUsable(thumbnail, poster, backdrop)
        } else {
            firstUsable(poster, backdrop)
        }
    }
    val progress = (item as? ContinueWatchingItem.InProgress)?.progress
    val nextUp = (item as? ContinueWatchingItem.NextUp)?.info
    fun firstNonBroken(vararg candidates: String?): String? =
        candidates.firstOrNull { !it.isNullOrBlank() && it !in brokenImageUrls }?.trim()
    return when {
        nextUp != null && !nextUp.hasAired ->
            firstNonBroken(
                customLandscape,
                nextUp.backdrop,
                nextUp.poster,
                nextUp.thumbnail.takeIf { useEpisodeThumbnails }
            )
        nextUp != null && useEpisodeThumbnails ->
            firstNonBroken(nextUp.thumbnail, customLandscape, nextUp.backdrop, nextUp.poster)
        nextUp != null ->
            firstNonBroken(customLandscape, nextUp.backdrop, nextUp.poster)
        useEpisodeThumbnails -> firstNonBroken(
            (item as? ContinueWatchingItem.InProgress)?.episodeThumbnail,
            customLandscape,
            progress?.backdrop,
            progress?.poster
        )
        else -> firstNonBroken(
            customLandscape,
            progress?.backdrop,
            progress?.poster
        )
    }
}

// Whether the unwatched-episode spoiler blur applies to this item.
internal fun continueWatchingShouldBlur(
    item: ContinueWatchingItem,
    blurUnwatchedEpisodes: Boolean,
    useEpisodeThumbnails: Boolean,
    preferPosterArtwork: Boolean = false
): Boolean {
    if (!blurUnwatchedEpisodes || !useEpisodeThumbnails) return false
    if (item is ContinueWatchingItem.InProgress && item.progress.isCompleted()) return false
    val thumbnail = when (item) {
        is ContinueWatchingItem.InProgress -> item.episodeThumbnail
        is ContinueWatchingItem.NextUp -> item.info.thumbnail
    }?.trim()?.takeIf { it.isNotBlank() } ?: return false
    val seriesArtwork = when (item) {
        is ContinueWatchingItem.InProgress -> listOf(item.progress.backdrop, item.progress.poster)
        is ContinueWatchingItem.NextUp -> listOf(item.info.backdrop, item.info.poster)
    }
    if (seriesArtwork.any { it?.trim() == thumbnail }) return false
    val resolved = continueWatchingImageModel(item, useEpisodeThumbnails, preferPosterArtwork)
    return resolved?.trim() == thumbnail
}

// Builds the Coil memory-cache key that the card and prefetch must share, including the blur suffix, so the prefetch is not wasted.
internal fun continueWatchingImageCacheKey(
    model: String?,
    widthPx: Int,
    heightPx: Int,
    shouldBlur: Boolean
): String = "${model}_${widthPx}x${heightPx}_blur${shouldBlur}"

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun ContinueWatchingCard(
    item: ContinueWatchingItem,
    onClick: () -> Unit,
    onLongPress: () -> Unit,
    modifier: Modifier = Modifier,
    cardWidth: Dp = 288.dp,
    imageHeight: Dp = 162.dp,
    blurUnwatchedEpisodes: Boolean = false,
    useEpisodeThumbnails: Boolean = true,
    cardStyle: ContinueWatchingCardStyle = ContinueWatchingCardStyle.CARD,
    isFocused: Boolean = false,
    cornerRadius: Dp = NuvioTheme.radii.md,
    posterTitleOverride: TextStyle? = null,
    showAiredBadge: Boolean = true,
    useExpandedBackdropArt: Boolean = false,
    alwaysShowLandscapeClearlogo: Boolean = LocalAlwaysBackdropWithLogo.current
) {
    val effectiveCardStyle = if (useExpandedBackdropArt) ContinueWatchingCardStyle.CARD else cardStyle
    val isPosterStyle = effectiveCardStyle == ContinueWatchingCardStyle.POSTER
    val isWideStyle = effectiveCardStyle == ContinueWatchingCardStyle.WIDE

    var internalFocused by remember { mutableStateOf(false) }
    val effectivelyFocused = isFocused || internalFocused

    // No scale-up on focus for Continue Watching cards — layout stability is preferred.
    val targetScale = 1f

    val effectiveEpisodeThumbnails = if (useExpandedBackdropArt) {
        false
    } else {
        continueWatchingUsesEpisodeThumbnails(effectiveCardStyle, useEpisodeThumbnails)
    }
    // The wide card shows its art in a poster shaped strip, so it resolves artwork the same way a poster card does.
    val usePosterArtwork = !useExpandedBackdropArt && (isPosterStyle || isWideStyle)
    // Poster cards put their title under the artwork like the mobile app, the landscape card keeps it on top.
    val textBelowArtwork = isPosterStyle

    // Follow the user's poster corner radius so these cards match the catalog rows.
    val cwCardShape = remember(cornerRadius) { RoundedCornerShape(cornerRadius) }
    val cwClipShape = remember(cornerRadius, textBelowArtwork) {
        if (textBelowArtwork) {
            RoundedCornerShape(cornerRadius)
        } else {
            RoundedCornerShape(topStart = cornerRadius, topEnd = cornerRadius)
        }
    }
    var longPressTriggered by remember { mutableStateOf(false) }
    val cardDepthStyle = LocalCardDepthStyle.current
    val longPressKeyTracker = rememberLongPressKeyTracker()

    val progress = remember(item) { (item as? ContinueWatchingItem.InProgress)?.progress }
    val nextUp = remember(item) { (item as? ContinueWatchingItem.NextUp)?.info }
    val cardContext = LocalContext.current
    val episodeStr = remember(progress, nextUp, cardContext) {
        val season = progress?.season ?: nextUp?.season
        val episode = progress?.episode ?: nextUp?.episode
        if (season != null && episode != null) {
            cardContext.getString(R.string.season_episode_format, season, episode)
        } else {
            null
        }
    }
    val strUpcoming = stringResource(R.string.cw_upcoming)
    val strNextUp = stringResource(R.string.cw_next_up)
    val strNextUpShort = stringResource(R.string.cw_next_up_short)
    val strNewEpisode = stringResource(R.string.cw_new_episode)
    val strNewEpisodeShort = stringResource(R.string.cw_new_episode_short)
    val strNewSeason = stringResource(R.string.cw_new_season)
    val strPremiere = stringResource(R.string.cw_premiere)
    val strResume = stringResource(R.string.cw_resume)
    val strPercentWatched = stringResource(R.string.cw_percent_watched)
    val strHoursMinLeft = stringResource(R.string.cw_hours_min_left)
    val strMinLeft = stringResource(R.string.cw_min_left)
    // In wide and poster styles, use the short label to save space.
    val useShortLabels = isPosterStyle || isWideStyle
    val effectiveNextUpLabel = if (useShortLabels) strNextUpShort else strNextUp
    val effectiveNewEpisodeLabel = if (useShortLabels) strNewEpisodeShort else strNewEpisode
    val today = java.time.LocalDate.now()
    val nextUpBadgeText = remember(
        nextUp,
        useShortLabels,
        cardContext,
        today,
        strPremiere,
        strNewSeason,
        effectiveNewEpisodeLabel,
        strUpcoming,
        effectiveNextUpLabel
    ) {
        nextUp?.let { info ->
            if (info.isPremiere) {
                if (info.hasAired) {
                    strPremiere
                } else if (useShortLabels) {
                    computeAirDateBadgeTextShort(cardContext, info.released, info.airDateLabel) ?: strPremiere
                } else {
                    computePremiereBadgeText(cardContext, info.released, info.airDateLabel) ?: strPremiere
                }
            } else if (info.isReleaseAlert) {
                if (info.isNewSeasonRelease) strNewSeason else effectiveNewEpisodeLabel
            } else if (!info.hasAired) {
                val airDateText = if (useShortLabels) {
                    computeAirDateBadgeTextShort(cardContext, info.released, info.airDateLabel)
                } else {
                    computeAirDateBadgeText(cardContext, info.released, info.airDateLabel)
                }
                airDateText ?: strUpcoming
            } else {
                effectiveNextUpLabel
            }
        }
    }
    val remainingText = progress?.let {
        remember(it.position, it.duration, it.progressPercent) {
            formatContinueWatchingProgressLabel(
                progress = it,
                resumeLabel = strResume,
                percentWatchedLabel = strPercentWatched,
                hoursMinLeftLabel = strHoursMinLeft,
                minLeftLabel = strMinLeft
            )
        }
    }
    val badgeText = remember(remainingText, nextUpBadgeText, effectiveNextUpLabel) {
        remainingText ?: nextUpBadgeText ?: effectiveNextUpLabel
    }
    val hideAiredBadge = !showAiredBadge && nextUp != null && nextUp.hasAired &&
        !nextUp.isReleaseAlert && !nextUp.isPremiere
    val progressFraction = remember(progress) { progress?.progressPercentage ?: 0f }
    val expandedArtwork = remember(item, useExpandedBackdropArt, alwaysShowLandscapeClearlogo) {
        if (useExpandedBackdropArt) {
            item.resolveExpandedBackdropArtwork(
                alwaysShowLandscapeClearlogo = alwaysShowLandscapeClearlogo,
                brokenUrls = brokenImageUrls
            )
        } else {
            null
        }
    }
    val imageModel = remember(item, effectiveEpisodeThumbnails, usePosterArtwork, expandedArtwork) {
        if (expandedArtwork != null) {
            expandedArtwork.imageUrl
        } else {
            continueWatchingImageModel(item, effectiveEpisodeThumbnails, usePosterArtwork)
        }
    }
    // A poster card keeps poster art first when falling back, so a load failure does not drop it to a cropped backdrop.
    val fallbackImageModel = remember(nextUp, progress, item, usePosterArtwork, expandedArtwork) {
        if (expandedArtwork != null) {
            expandedArtwork.fallbackUrl
        } else {
            when {
                usePosterArtwork && nextUp != null -> firstNonBlank(nextUp.poster, nextUp.backdrop)
                usePosterArtwork -> firstNonBlank(progress?.poster, progress?.backdrop)
                nextUp != null -> firstNonBlank(nextUp.backdrop, nextUp.poster)
                else -> firstNonBlank(progress?.backdrop, progress?.poster)
            }
        }
    }
    val rawLogoUrl = remember(item, useExpandedBackdropArt) { if (useExpandedBackdropArt) item.logoUrl else null }
    var logoLoadFailed by remember(rawLogoUrl) { mutableStateOf(false) }
    // Reset fallback state when the item changes
    var usesFallbackImage by remember(imageModel) { mutableStateOf(false) }

    val effectiveImageModel = if (usesFallbackImage) fallbackImageModel else imageModel
    val showExpandedOverlay = expandedArtwork == null || expandedArtwork.showOverlay || usesFallbackImage
    val expandedLogoUrl = rawLogoUrl?.takeIf { !logoLoadFailed }
    val titleText = remember(progress, nextUp) { progress?.name ?: nextUp?.name.orEmpty() }
    val context = LocalContext.current
    val episodeTitle = remember(progress, nextUp, context, today) {
        when {
            progress != null -> progress.episodeTitle?.localizeEpisodeTitle(context)
            nextUp != null && !nextUp.hasAired -> nextUp.episodeTitle?.localizeEpisodeTitle(context)
                ?: computeAirDateBadgeText(context, nextUp.released, nextUp.airDateLabel)
            else -> nextUp?.episodeTitle?.localizeEpisodeTitle(context)
        }
    }
    val density = LocalDensity.current
    val artworkWidth = continueWatchingArtworkWidth(effectiveCardStyle, cardWidth, imageHeight)
    val requestWidthPx = remember(artworkWidth, density) {
        with(density) { artworkWidth.roundToPx() }.coerceAtLeast(1)
    }
    val requestHeightPx = remember(imageHeight, density) {
        with(density) { imageHeight.roundToPx() }.coerceAtLeast(1)
    }
    val shouldBlur = if (useExpandedBackdropArt) {
        false
    } else {
        continueWatchingShouldBlur(item, blurUnwatchedEpisodes, effectiveEpisodeThumbnails, usePosterArtwork)
    }

    val baseTitleStyle = MaterialTheme.typography.titleSmall
    val titleStyle = remember(baseTitleStyle, isPosterStyle, posterTitleOverride) {
        if (isPosterStyle && posterTitleOverride != null) {
            posterTitleOverride
        } else if (isPosterStyle) {
            // Tight line height keeps the title row short so the poster can stay catalog sized.
            baseTitleStyle.posterTitleStyle()
        } else {
            baseTitleStyle
        }
    }

    // Hold the title still until focus has settled, then let it scroll if it overflows.
    var titleMarqueeActive by remember(effectivelyFocused, titleText) { mutableStateOf(false) }
    if (effectivelyFocused) {
        LaunchedEffect(titleText) {
            delay(TITLE_MARQUEE_DELAY_MS)
            titleMarqueeActive = true
        }
    }
    val imageRequest = remember(effectiveImageModel, requestWidthPx, requestHeightPx, shouldBlur) {
        val builder = ImageRequest.Builder(context)
            .data(effectiveImageModel)
            .crossfade(false)
            .memoryCacheKey(
                continueWatchingImageCacheKey(
                    effectiveImageModel, requestWidthPx, requestHeightPx, shouldBlur
                )
            )
            .size(width = requestWidthPx, height = requestHeightPx)
            .apply {
                if (shouldBlur) transformations(com.nuvio.tv.ui.util.BlurTransformation())
            }
        val fallbackUrl = expandedArtwork?.fallbackUrl ?: when (item) {
            is ContinueWatchingItem.InProgress -> item.originalPoster
            is ContinueWatchingItem.NextUp -> item.originalPoster
        }
        if (!fallbackUrl.isNullOrBlank() && fallbackUrl != effectiveImageModel) {
            builder.memoryCacheKeyExtras(
                mapOf(com.nuvio.tv.core.image.CustomPosterFallbackInterceptor.FALLBACK_URL_KEY to fallbackUrl)
            )
        }
        builder.build()
    }

    val bgColor = NuvioTheme.colors.Background
    val badgeBackground = remember(bgColor, nextUp) {
        when {
            nextUp?.isPremiere == true -> CwPremiereBadgeColor
            nextUp?.isNewSeasonRelease == true -> CwNewSeasonBadgeColor
            nextUp?.isReleaseAlert == true -> CwNewEpisodeBadgeColor
            else -> bgColor.copy(alpha = 0.8f)
        }
    }
    
    val bgCardColor = NuvioTheme.colors.BackgroundCard
    val backgroundPainter = remember(bgCardColor) { androidx.compose.ui.graphics.painter.ColorPainter(bgCardColor) }
    val focusRingBorderWidth = com.nuvio.tv.ui.theme.PosterFocusedBorderWidth
    val focusRingStyle = com.nuvio.tv.ui.theme.rememberPosterFocusRingStyle(
        imageUrl = effectiveImageModel,
        isFocused = effectivelyFocused
    )
    val focusedBorder = remember(focusRingStyle, focusRingBorderWidth, cwCardShape) {
        Border(
            border = focusRingStyle.border(focusRingBorderWidth, alpha = 1.0f),
            shape = cwCardShape
        )
    }

    LightweightCard(
        onClick = {
            if (longPressTriggered) {
                longPressTriggered = false
            } else {
                onClick()
            }
        },
        modifier = modifier
            .width(cardWidth)
            .then(if (effectivelyFocused) Modifier.zIndex(1f) else Modifier)
            .onFocusChanged { internalFocused = it.isFocused }
            .recompositionHighlighter()
            .onPreviewKeyEvent { event ->
                val native = event.nativeKeyEvent
                if (native.action == AndroidKeyEvent.ACTION_DOWN) {
                    if (native.keyCode == AndroidKeyEvent.KEYCODE_MENU) {
                        longPressTriggered = true
                        onLongPress()
                        return@onPreviewKeyEvent true
                    }
                }
                if (longPressKeyTracker.handle(native, ::isSelectKey) {
                        longPressTriggered = true
                        onLongPress()
                    }
                ) {
                    if (native.action == AndroidKeyEvent.ACTION_UP) {
                        longPressTriggered = false
                    }
                    return@onPreviewKeyEvent true
                }
                if (native.action == AndroidKeyEvent.ACTION_UP &&
                    longPressTriggered &&
                    (isSelectKey(native.keyCode) || native.keyCode == AndroidKeyEvent.KEYCODE_MENU)
                ) {
                    longPressTriggered = false
                    return@onPreviewKeyEvent true
                }
                false
            },
        shape = cwCardShape,
        containerColor = Color.Transparent,
        // With text under the artwork the card border would ring the text too, so the artwork draws its own.
        focusedBorder = if (textBelowArtwork) {
            Border.None
        } else {
            focusedBorder
        }
    ) {
        if (isWideStyle) {
            WideCardContent(
                imageRequest = imageRequest,
                effectiveImageModel = effectiveImageModel,
                shouldBlur = shouldBlur,
                backgroundPainter = backgroundPainter,
                stripWidth = artworkWidth,
                stripHeight = imageHeight,
                cardShape = cwCardShape,
                cardDepthStyle = cardDepthStyle,
                titleText = titleText,
                titleStyle = titleStyle,
                titleMarqueeActive = titleMarqueeActive,
                episodeStr = episodeStr,
                episodeTitle = episodeTitle,
                badgeText = badgeText,
                badgeBackground = badgeBackground,
                showBadge = progress == null && !hideAiredBadge,
                shufflePlayback = item.shufflePlayback,
                progressFraction = progressFraction,
                hasProgress = progress != null,
                onImageError = {
                    if (!usesFallbackImage && effectiveImageModel != null) {
                        brokenImageUrls.add(effectiveImageModel)
                        if (fallbackImageModel != null && fallbackImageModel != effectiveImageModel) {
                            usesFallbackImage = true
                        }
                    }
                }
            )
            return@LightweightCard
        }
        Column(
            modifier = if (textBelowArtwork) {
                Modifier
            } else {
                Modifier.nuvioCardDepth(
                    shape = cwCardShape,
                    surface = CardDepthSurface.CONTINUE_WATCHING,
                    style = cardDepthStyle
                )
            }
        ) {
            // Thumbnail with progress overlay
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(imageHeight)
                    .then(
                        if (textBelowArtwork) {
                            Modifier.nuvioCardDepth(
                                shape = cwClipShape,
                                surface = CardDepthSurface.CONTINUE_WATCHING,
                                style = cardDepthStyle
                            )
                        } else {
                            Modifier
                        }
                    )
                    .clip(cwClipShape)
                    .then(
                        if (textBelowArtwork && effectivelyFocused) {
                            Modifier.border(
                                border = focusRingStyle.border(focusRingBorderWidth, alpha = 1.0f),
                                shape = cwClipShape
                            )
                        } else {
                            Modifier
                        }
                    )
            ) {
                // Background image with size hints for efficient decoding
                if (effectiveImageModel.isNullOrBlank()) {
                    MonochromePosterPlaceholder()
                } else {
                    AsyncImage(
                        model = imageRequest,
                        contentDescription = null,
                        modifier = Modifier
                            .fillMaxSize()
                            // Gradient overlay matching expanded backdrop card (BOTTOM_TOP black fade) in Home mode,
                            // or standard Continue Watching gradient when text sits on the artwork.
                            .drawWithCache {
                                val startYPos = size.height * 0.45f
                                val expandedGradient = if (showExpandedOverlay && useExpandedBackdropArt) {
                                    Brush.verticalGradient(
                                        colorStops = arrayOf(
                                            0.0f to Color.Transparent,
                                            0.5f to Color.Black.copy(alpha = 60f / 255f),
                                            1.0f to Color.Black.copy(alpha = 194f / 255f)
                                        ),
                                        startY = 0f,
                                        endY = size.height
                                    )
                                } else {
                                    null
                                }
                                val standardGradient = if (showExpandedOverlay && !useExpandedBackdropArt && !textBelowArtwork) {
                                    Brush.verticalGradient(
                                        colorStops = arrayOf(
                                            0.0f to Color.Transparent,
                                            0.6f to bgColor.copy(alpha = 0.7f),
                                            1.0f to bgColor.copy(alpha = 0.95f)
                                        ),
                                        startY = startYPos,
                                        endY = size.height
                                    )
                                } else {
                                    null
                                }
                                onDrawWithContent {
                                    drawContent()
                                    if (expandedGradient != null) {
                                        drawRect(
                                            brush = expandedGradient,
                                            topLeft = Offset.Zero,
                                            size = size
                                        )
                                    } else if (standardGradient != null) {
                                        drawRect(
                                            brush = standardGradient,
                                            topLeft = Offset(-2f, startYPos),
                                            size = Size(size.width + 4f, (size.height - startYPos) + 4f)
                                        )
                                    }
                                }
                            },
                        placeholder = backgroundPainter,
                        error = backgroundPainter,
                        fallback = backgroundPainter,
                        contentScale = ContentScale.Crop,
                        onError = {
                            // Primary image failed (e.g. broken thumbnail URL) — remember and try fallback.
                            if (!usesFallbackImage) {
                                brokenImageUrls.add(effectiveImageModel)
                                if (fallbackImageModel != null && fallbackImageModel != effectiveImageModel) {
                                    usesFallbackImage = true
                                }
                            }
                        }
                    )
                }

                if (item.shufflePlayback) EpisodeShuffleBadge(Modifier.align(Alignment.TopStart))

                // Content info at bottom: Clearlogo (or bold white title fallback) in Home mode,
                // without season/episode/time text overlaid on artwork.
                if (showExpandedOverlay) {
                    if (useExpandedBackdropArt) {
                        ExpandedBackdropLogoOverlay(
                            logoUrl = expandedLogoUrl,
                            titleText = titleText,
                            maxWidth = cardWidth * LeanbackCardExpandSpec.EXPANDED_LOGO_WIDTH_FRACTION,
                            maxHeight = imageHeight * LeanbackCardExpandSpec.EXPANDED_LOGO_HEIGHT_FRACTION,
                            bottomPadding = if (progress != null) 14.dp else 8.dp,
                            onLogoError = { logoLoadFailed = true },
                            modifier = Modifier.align(Alignment.BottomStart)
                        )
                    } else if (!textBelowArtwork) {
                        Column(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(NuvioTheme.spacing.md)
                        ) {
                            ContinueWatchingCardText(
                                episodeStr = episodeStr,
                                titleText = titleText,
                                titleStyle = titleStyle,
                                titleMarqueeActive = titleMarqueeActive,
                                episodeTitle = episodeTitle
                            )
                        }
                    }
                }

                // Remaining time / status badge (hidden on Home expanded-backdrop cards)
                if (!useExpandedBackdropArt && !hideAiredBadge) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(NuvioTheme.spacing.sm)
                            .clip(BadgeShape)
                            .background(badgeBackground)
                            .padding(horizontal = NuvioTheme.spacing.sm, vertical = NuvioTheme.spacing.xs)
                    ) {
                        Text(
                            text = badgeText,
                            style = MaterialTheme.typography.labelSmall,
                            color = NuvioTheme.colors.TextPrimary
                        )
                    }
                }

                if (progress != null) {
                    val barInset = NuvioTheme.spacing.xs
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(horizontal = 10.dp, vertical = barInset)
                            .fillMaxWidth()
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(1.5.dp))
                                .height(3.dp)
                                .background(Color.Black.copy(alpha = 0.3f))
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(progressFraction)
                                    .clip(RoundedCornerShape(1.5.dp))
                                    .height(3.dp)
                                    .background(NuvioTheme.colors.Secondary)
                            )
                        }
                    }
                }
            }
            if (textBelowArtwork) {
                // The title wraps to two lines beside the episode code like the mobile poster card, and the
                // row height is fixed so a one line title does not make its card shorter than the rest.
                val titleBlockHeight = if (posterTitleOverride != null) 46.dp else POSTER_TITLE_BLOCK_HEIGHT
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            top = NuvioTheme.spacing.xxs,
                            start = NuvioTheme.spacing.xs,
                            end = NuvioTheme.spacing.xs
                        )
                        .height(titleBlockHeight),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Box(modifier = Modifier.weight(1f)) {
                        Text(
                            text = titleText,
                            modifier = Modifier.fillMaxWidth(),
                            style = titleStyle.copy(textDirection = titleText.contentTextDirection()),
                            color = NuvioTheme.colors.TextPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (episodeStr != null) {
                        Text(
                            text = episodeStr,
                            modifier = Modifier.padding(start = NuvioTheme.spacing.xs),
                            style = if (posterTitleOverride != null) {
                                MaterialTheme.typography.labelMedium
                            } else {
                                MaterialTheme.typography.labelSmall
                            },
                            color = NuvioTheme.extendedColors.textSecondary,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

// Wide card layout with the artwork as a strip on the left and the details stacked beside it.
@Composable
private fun WideCardContent(
    imageRequest: ImageRequest,
    effectiveImageModel: String?,
    shouldBlur: Boolean,
    backgroundPainter: Painter,
    stripWidth: Dp,
    stripHeight: Dp,
    cardShape: RoundedCornerShape,
    cardDepthStyle: CardDepthStyle,
    titleText: String,
    titleStyle: TextStyle,
    titleMarqueeActive: Boolean,
    episodeStr: String?,
    episodeTitle: String?,
    badgeText: String,
    badgeBackground: Color,
    showBadge: Boolean,
    shufflePlayback: Boolean,
    progressFraction: Float,
    hasProgress: Boolean,
    onImageError: () -> Unit
) {
    // The card takes its height from this row, so pin it here or a taller text column would stretch the card.
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(stripHeight)
            .nuvioCardDepth(
                shape = cardShape,
                surface = CardDepthSurface.CONTINUE_WATCHING,
                style = cardDepthStyle
            )
            .clip(cardShape)
            .background(NuvioTheme.colors.BackgroundCard)
    ) {
        Box(
            modifier = Modifier
                .width(stripWidth)
                .fillMaxHeight()
        ) {
            if (effectiveImageModel.isNullOrBlank()) {
                MonochromePosterPlaceholder()
            } else {
                AsyncImage(
                    model = imageRequest,
                    contentDescription = null,
                    modifier = Modifier
                        .fillMaxSize()
                        .then(if (shouldBlur) Modifier.blur(12.dp) else Modifier),
                    placeholder = backgroundPainter,
                    error = backgroundPainter,
                    fallback = backgroundPainter,
                    contentScale = ContentScale.Crop,
                    onError = { onImageError() }
                )
            }
            if (shufflePlayback) EpisodeShuffleBadge(Modifier.align(Alignment.TopStart))
        }

        Column(
            modifier = Modifier
                .fillMaxHeight()
                .weight(1f)
                .padding(
                    horizontal = NuvioTheme.spacing.md,
                    vertical = NuvioTheme.spacing.sm
                ),
            verticalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.xxs)
        ) {
            // Text content takes available space; progress bar appears at bottom only when present.
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.xxs)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(modifier = Modifier.weight(1f)) {
                        FocusMarqueeText(
                            text = titleText,
                            focused = titleMarqueeActive,
                            modifier = Modifier.fillMaxWidth(),
                            style = titleStyle.copy(textDirection = titleText.contentTextDirection()),
                            color = NuvioTheme.colors.TextPrimary
                        )
                    }
                    if (showBadge) {
                        Box(
                            modifier = Modifier
                                .padding(start = NuvioTheme.spacing.xs)
                                .clip(BadgeShape)
                                .background(badgeBackground)
                                .padding(
                                    horizontal = NuvioTheme.spacing.sm,
                                    vertical = NuvioTheme.spacing.xxs
                                )
                        ) {
                            Text(
                                text = badgeText,
                                style = MaterialTheme.typography.labelSmall,
                                color = NuvioTheme.colors.TextPrimary
                            )
                        }
                    }
                }
                // Both lines are always laid out so a movie with no episode data keeps the same shape as a show.
                Text(
                    text = episodeStr.orEmpty(),
                    style = MaterialTheme.typography.labelMedium,
                    color = NuvioTheme.extendedColors.textSecondary,
                    maxLines = 1,
                    minLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Box(modifier = Modifier.fillMaxWidth()) {
                    FocusMarqueeText(
                        text = episodeTitle.orEmpty(),
                        focused = titleMarqueeActive,
                        modifier = Modifier.fillMaxWidth(),
                        style = MaterialTheme.typography.bodySmall.copy(
                            textDirection = episodeTitle.orEmpty().contentTextDirection()
                        ),
                        color = NuvioTheme.extendedColors.textSecondary
                    )
                }
            }

            // The bar keeps its space even with no progress so every card lays out identically.
            Column(
                modifier = Modifier
                    .padding(top = NuvioTheme.spacing.xxs)
                    .alpha(if (hasProgress) 1f else 0f),
                verticalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.xxs)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(1.5.dp))
                        .height(3.dp)
                        .background(Color.Black.copy(alpha = 0.3f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(progressFraction)
                            .clip(RoundedCornerShape(1.5.dp))
                            .height(3.dp)
                            .background(NuvioTheme.colors.Secondary)
                    )
                }
                Text(
                    text = badgeText,
                    style = MaterialTheme.typography.labelSmall,
                    color = NuvioTheme.extendedColors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

// Expanded-card Clearlogo (or bold white fallback title) drawn on Home Continue Watching artwork.
@Composable
private fun ExpandedBackdropLogoOverlay(
    logoUrl: String?,
    titleText: String,
    maxWidth: Dp,
    maxHeight: Dp,
    bottomPadding: Dp,
    onLogoError: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    Box(
        modifier = modifier.padding(start = 10.dp, end = 10.dp, bottom = bottomPadding)
    ) {
        if (!logoUrl.isNullOrBlank()) {
            val wPx = remember(maxWidth, density) { with(density) { maxWidth.roundToPx() }.coerceAtLeast(1) }
            val hPx = remember(maxHeight, density) { with(density) { maxHeight.roundToPx() }.coerceAtLeast(1) }
            val request = remember(logoUrl, wPx, hPx) {
                ImageRequest.Builder(context).data(logoUrl).crossfade(false).size(wPx, hPx).build()
            }
            AsyncImage(
                model = request,
                contentDescription = titleText,
                modifier = Modifier.widthIn(max = maxWidth).heightIn(max = maxHeight),
                alignment = Alignment.BottomStart,
                contentScale = ContentScale.Fit,
                onError = { onLogoError() }
            )
        } else if (titleText.isNotBlank()) {
            Text(
                text = titleText,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    shadow = Shadow(
                        color = Color.Black.copy(alpha = 180f / 255f),
                        offset = Offset(0f, 1f),
                        blurRadius = 4f
                    )
                ),
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = maxWidth)
            )
        }
    }
}

// Title block drawn on top of the artwork by the landscape card.
@Composable
private fun ContinueWatchingCardText(
    episodeStr: String?,
    titleText: String,
    titleStyle: TextStyle,
    titleMarqueeActive: Boolean,
    episodeTitle: String?
) {
    if (episodeStr != null) {
        Text(
            text = episodeStr,
            style = MaterialTheme.typography.labelMedium,
            color = NuvioTheme.colors.TextPrimary
        )
    }

    FocusMarqueeText(
        text = titleText,
        focused = titleMarqueeActive,
        modifier = Modifier.fillMaxWidth(),
        style = titleStyle.copy(textDirection = titleText.contentTextDirection()),
        color = NuvioTheme.colors.TextPrimary
    )

    episodeTitle?.let { title ->
        Text(
            text = title,
            modifier = Modifier.fillMaxWidth(),
            style = MaterialTheme.typography.bodySmall.copy(textDirection = title.contentTextDirection()),
            color = NuvioTheme.extendedColors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun ContinueWatchingOptionsDialog(
    item: ContinueWatchingItem,
    onDismiss: () -> Unit,
    onRemove: () -> Unit,
    onDetails: () -> Unit,
    onStartFromBeginning: () -> Unit = {},
    showPlayManually: Boolean = false,
    onPlayManually: () -> Unit = {},
    onMarkWatched: () -> Unit = {}
) {
    val isPlayEnabled = LocalPlaybackAvailability.current.canStream(item)
    val title = when (item) {
        is ContinueWatchingItem.InProgress -> item.progress.name
        is ContinueWatchingItem.NextUp -> item.info.name
    }

    val detailsFocusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        detailsFocusRequester.requestFocus()
    }

    NuvioDialog(
        onDismiss = onDismiss,
        title = title,
        subtitle = stringResource(R.string.cw_dialog_subtitle)
    ) {
        Button(
            onClick = onDetails,
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(detailsFocusRequester),
            colors = ButtonDefaults.colors(
                containerColor = NuvioTheme.colors.BackgroundCard,
                contentColor = NuvioTheme.colors.TextPrimary
            )
        ) {
            Text(stringResource(R.string.cw_action_go_to_details))
        }

        if (showPlayManually && isPlayEnabled) {
            Button(
                onClick = onPlayManually,
                colors = ButtonDefaults.colors(
                    containerColor = NuvioTheme.colors.BackgroundCard,
                    contentColor = NuvioTheme.colors.TextPrimary
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.play_manually))
            }
        }

        if (item is ContinueWatchingItem.InProgress && isPlayEnabled) {
            Button(
                onClick = onStartFromBeginning,
                colors = ButtonDefaults.colors(
                    containerColor = NuvioTheme.colors.BackgroundCard,
                    contentColor = NuvioTheme.colors.TextPrimary
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.cw_action_start_from_beginning))
            }
        }

        if (item.canMarkWatched()) {
            Button(
                onClick = onMarkWatched,
                colors = ButtonDefaults.colors(
                    containerColor = NuvioTheme.colors.BackgroundCard,
                    contentColor = NuvioTheme.colors.TextPrimary
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.hero_mark_watched))
            }
        }

        Button(
            onClick = onRemove,
            colors = ButtonDefaults.colors(
                containerColor = NuvioTheme.colors.BackgroundCard,
                contentColor = NuvioTheme.colors.TextPrimary
            ),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(stringResource(R.string.cw_action_remove))
        }
    }
}

private fun isSelectKey(keyCode: Int): Boolean {
    return keyCode == AndroidKeyEvent.KEYCODE_DPAD_CENTER ||
        keyCode == AndroidKeyEvent.KEYCODE_ENTER ||
        keyCode == AndroidKeyEvent.KEYCODE_NUMPAD_ENTER
}

private fun firstNonBlank(vararg candidates: String?): String? {
    return candidates.firstOrNull { !it.isNullOrBlank() }?.trim()
}

internal fun formatRemainingTime(
    remainingMs: Long,
    strHoursMinLeft: String,
    strMinLeft: String,
    strAlmostDone: String
): String {
    val totalMinutes = TimeUnit.MILLISECONDS.toMinutes(remainingMs)
    val hours = totalMinutes / 60
    val minutes = totalMinutes % 60

    return when {
        hours > 0 -> strHoursMinLeft.format(hours, minutes)
        minutes > 0 -> strMinLeft.format(minutes)
        else -> strAlmostDone
    }
}
