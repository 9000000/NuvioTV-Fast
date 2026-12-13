package com.nuvio.tv.ui.screens.detail

import com.nuvio.tv.ui.util.isRtlLayout
import android.view.KeyEvent as AndroidKeyEvent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import com.nuvio.tv.domain.model.CardDepthSurface
import com.nuvio.tv.ui.components.LocalCardDepthStyle
import com.nuvio.tv.ui.components.nuvioCardDepth
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import androidx.compose.foundation.border
import androidx.compose.foundation.Canvas
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import coil3.imageLoader
import coil3.memory.MemoryCache
import coil3.request.ImageRequest
import coil3.request.allowRgb565
import coil3.request.crossfade
import coil3.request.transformations
import com.nuvio.tv.R
import com.nuvio.tv.core.tracking.TrackingMediaReference
import com.nuvio.tv.domain.model.Meta
import com.nuvio.tv.domain.model.Video
import com.nuvio.tv.domain.model.EpisodeOptionsOverlayStyle
import com.nuvio.tv.ui.components.FocusMarqueeText
import com.nuvio.tv.ui.components.ImdbRatingSourceLabel
import com.nuvio.tv.ui.components.LightweightCard
import com.nuvio.tv.ui.components.MonochromePosterPlaceholder
import com.nuvio.tv.ui.components.NuvioDialog
import com.nuvio.tv.ui.theme.NuvioMotion
import com.nuvio.tv.ui.theme.NuvioTheme
import java.util.Locale
import com.nuvio.tv.ui.util.localizeEpisodeTitle
import com.nuvio.tv.ui.util.SmoothDownscaleTransformation
import com.nuvio.tv.ui.util.rememberLongPressKeyTracker
import com.nuvio.tv.ui.leanback.LeanbackNativeRow
import com.nuvio.tv.ui.leanback.model.LeanbackCardItem

@Composable
internal fun LeanbackEpisodesRow(
    episodes: List<Video>,
    episodeProgressMap: Map<Pair<Int, Int>, com.nuvio.tv.domain.model.WatchProgress> = emptyMap(),
    episodeRatings: Map<Pair<Int, Int>, Double> = emptyMap(),
    watchedEpisodes: Set<Pair<Int, Int>> = emptySet(),
    rewatchedEpisodes: Set<Pair<Int, Int>> = emptySet(),
    episodeWatchedPendingKeys: Set<String> = emptySet(),
    blurUnwatchedEpisodes: Boolean = false,
    episodeOptionsOverlayStyle: EpisodeOptionsOverlayStyle = EpisodeOptionsOverlayStyle.ARTWORK,
    posterCardCornerRadiusDp: Int = 12,
    onEpisodeClick: (Video) -> Unit,
    canPlayEpisode: (Video) -> Boolean = { true },
    onEpisodeManualPlayClick: (Video) -> Unit = onEpisodeClick,
    onEpisodeStartFromBeginningClick: (Video) -> Unit = onEpisodeClick,
    onToggleEpisodeWatched: (Video) -> Unit,
    onMarkEpisodeRewatched: (Video) -> Unit = {},
    onUnmarkEpisodeRewatched: (Video) -> Unit = {},
    showManualPlayOption: Boolean = false,
    onMarkSeasonWatched: (Int) -> Unit = {},
    onMarkSeasonUnwatched: (Int) -> Unit = {},
    isSeasonFullyWatched: Boolean = false,
    selectedSeason: Int = 1,
    onOpenEpisodeComments: (Video) -> Unit = {},
    showOpenEpisodeComments: Boolean = false,
    onMarkPreviousEpisodesWatched: (Video) -> Unit = {},
    upFocusRequester: FocusRequester? = null,
    downFocusRequester: FocusRequester? = null,
    entryFocusRequester: FocusRequester? = null,
    entryFocusNonce: Int = 0,
    entryFocusIndex: Int = 0,
    onClearEntryFocus: () -> Unit = {},
    onNavigateDown: (() -> Boolean)? = null,
    onNavigateUp: (() -> Boolean)? = null,
    episodeFocusRequesters: MutableMap<String, FocusRequester> = mutableMapOf(),
    restoreEpisodeId: String? = null,
    restoreFocusToken: Int = 0,
    onRestoreFocusHandled: () -> Unit = {},
    onEpisodeFocused: (episodeId: String) -> Unit = {},
    scrollToEpisodeId: String? = null,
    onScrollToEpisodeHandled: () -> Unit = {},
    anchorEpisodeId: String? = null,
    windowResetKey: String? = null,
    isFocusEnabled: Boolean = true,
    ratingMedia: (Video) -> TrackingMediaReference? = { null },
    /**
     * Called when the user moves past the row's start (direction = -1) or end (direction = 1).
     * Return true if a season switch was triggered.
     */
    onSeasonEdgeReached: (direction: Int) -> Boolean = { false },
    /**
     * False while this row is animating out after a season change. Its cards stay focusable so the
     * focused card keeps focus until the new row takes it, but it no longer triggers season switches.
     */
    isInteractive: Boolean = true
) {
    val dedupedEpisodes = remember(episodes) { episodes.distinctBy { it.id } }
    var focusedEpisodeId by remember { mutableStateOf<String?>(null) }
    var optionsEpisode by remember { mutableStateOf<Video?>(null) }
    val cardMetrics = rememberEpisodeCardMetrics(posterCardCornerRadiusDp)
    LaunchedEffect(restoreFocusToken, restoreEpisodeId, dedupedEpisodes) {
        if (restoreFocusToken <= 0 || restoreEpisodeId.isNullOrBlank()) return@LaunchedEffect
        if (dedupedEpisodes.none { it.id == restoreEpisodeId }) {
            if (dedupedEpisodes.isEmpty()) return@LaunchedEffect
            delay(EPISODE_RESTORE_FALLBACK_MS)
            if (dedupedEpisodes.none { it.id == restoreEpisodeId }) {
                onRestoreFocusHandled()
            }
        }
    }

    val context = LocalContext.current
    val leanbackEpisodes = remember(
        dedupedEpisodes,
        episodeProgressMap,
        episodeRatings,
        watchedEpisodes,
        rewatchedEpisodes,
        blurUnwatchedEpisodes,
        context
    ) {
        dedupedEpisodes.map { episode ->
            val seasonEp = episode.season?.let { s -> episode.episode?.let { e -> s to e } }
            val progress = seasonEp?.let { episodeProgressMap[it] }
            val imdbRating = seasonEp?.let { episodeRatings[it] }
            val isMarkedWatched = seasonEp?.let { watchedEpisodes.contains(it) } ?: false
            val isCompleted = progress?.isCompleted() == true || isMarkedWatched
            val isMarkedRewatched = seasonEp?.let { rewatchedEpisodes.contains(it) } ?: false
            val progressPercent = progress?.progressPercent?.toInt()
                ?: if (progress != null && progress.duration > 0) ((progress.position.toFloat() / progress.duration) * 100).toInt() else null
            val seasonNumber = episode.season
            val episodeNumber = episode.episode

            LeanbackCardItem.Episode(
                key = episode.id,
                title = episode.title.localizeEpisodeTitle(context),
                imageUrl = episode.thumbnail,
                description = episode.overview?.trim()?.takeIf { it.isNotEmpty() },
                episodeNumber = episodeNumber,
                seasonNumber = seasonNumber,
                episodeLabel = when {
                    seasonNumber != null && episodeNumber != null ->
                        context.getString(R.string.season_episode_format, seasonNumber, episodeNumber)

                    episodeNumber != null ->
                        "${context.getString(R.string.episodes_episode)} $episodeNumber"

                    else -> null
                },
                runtimeMinutes = episode.runtime,
                progressPercent = progressPercent,
                isWatched = isCompleted,
                isRewatched = isCompleted && isMarkedRewatched,
                releaseDate = episode.released?.let(::formatReleaseDate)?.takeIf { it.isNotBlank() },
                imdbRating = imdbRating?.let { String.format(Locale.US, "%.1f", it) },
                isAvailable = episode.available != false,
                blurThumbnail = blurUnwatchedEpisodes && !isCompleted,
                payload = episode
            )
        }
    }

    val targetFocusEpisodeId = restoreEpisodeId ?: scrollToEpisodeId ?: anchorEpisodeId
    val initialIdx = remember(dedupedEpisodes, targetFocusEpisodeId) {
        if (!targetFocusEpisodeId.isNullOrBlank()) {
            dedupedEpisodes.indexOfFirst { it.id == targetFocusEpisodeId }.coerceAtLeast(0)
        } else 0
    }
    val shouldRequestEpisodeFocus = !restoreEpisodeId.isNullOrBlank() && restoreFocusToken > 0

    LaunchedEffect(scrollToEpisodeId) {
        if (!scrollToEpisodeId.isNullOrBlank()) {
            onScrollToEpisodeHandled()
        }
    }

    LeanbackNativeRow(
        rowKey = "episodes_season_${selectedSeason}_${windowResetKey ?: "default"}",
        items = leanbackEpisodes,
        cardWidth = cardMetrics.cardWidth,
        cardHeight = cardMetrics.cardHeight,
        cornerRadius = cardMetrics.cornerRadius,
        showLabels = false,
        animationsEnabled = NuvioTheme.animationsEnabled,
        startPadding = cardMetrics.rowHorizontalPadding,
        spacing = cardMetrics.itemSpacing,
        isFocusEnabled = isFocusEnabled && isInteractive,
        onItemFocused = { _, cardItem ->
            val ep = cardItem.payload as? Video ?: return@LeanbackNativeRow
            focusedEpisodeId = ep.id
            onEpisodeFocused(ep.id)
            if (ep.id == scrollToEpisodeId && !scrollToEpisodeId.isNullOrBlank()) {
                onScrollToEpisodeHandled()
            }
        },
        onItemClick = { cardItem ->
            val ep = cardItem.payload as? Video ?: return@LeanbackNativeRow
            onEpisodeClick(ep)
        },
        onItemLongClick = { cardItem ->
            val ep = cardItem.payload as? Video ?: return@LeanbackNativeRow
            optionsEpisode = ep
        },
        onNavigateUp = {
            if (onNavigateUp != null && onNavigateUp()) {
                true
            } else if (upFocusRequester != null) {
                runCatching { upFocusRequester.requestFocus() }.getOrDefault(false)
            } else {
                false
            }
        },
        onNavigateDown = {
            if (onNavigateDown != null && onNavigateDown()) {
                true
            } else if (downFocusRequester != null) {
                runCatching { downFocusRequester.requestFocus() }.getOrDefault(false)
            } else {
                false
            }
        },
        onNavigateLeftOnFirstItem = { isInteractive && onSeasonEdgeReached(-1) },
        onNavigateRightOnLastItem = { isInteractive && onSeasonEdgeReached(1) },
        initialFocusPosition = initialIdx,
        isPendingFocus = shouldRequestEpisodeFocus,
        pendingFocusIndex = initialIdx,
        pendingFocusNonce = restoreFocusToken,
        onClearPendingFocus = {
            if (!restoreEpisodeId.isNullOrBlank()) {
                onRestoreFocusHandled()
            }
            if (!scrollToEpisodeId.isNullOrBlank()) {
                onScrollToEpisodeHandled()
            }
        },
        entryFocusRequester = entryFocusRequester,
        entryFocusNonce = entryFocusNonce,
        entryFocusIndex = entryFocusIndex,
        onClearEntryFocus = onClearEntryFocus
    )

    optionsEpisode?.let { selectedEpisode ->
        val selectedWatched = selectedEpisode.season?.let { season ->
            selectedEpisode.episode?.let { episode ->
                episodeProgressMap[season to episode]?.isCompleted() == true
                    || watchedEpisodes.contains(season to episode)
            }
        } ?: false
        val isPending = episodeWatchedPendingKeys.contains(episodePendingKey(selectedEpisode))
        val firstEpisodeInSeason = dedupedEpisodes.minByOrNull { it.episode ?: Int.MAX_VALUE }
        val hasPreviousEpisodes = selectedEpisode.episode != null &&
            firstEpisodeInSeason?.episode != null &&
            selectedEpisode.episode > firstEpisodeInSeason.episode

        EpisodeOptionsOverlay(
            episode = selectedEpisode,
            imdbRating = selectedEpisode.season?.let { season ->
                selectedEpisode.episode?.let { episode -> episodeRatings[season to episode] }
            },
            isWatched = selectedWatched,
            isRewatched = selectedEpisode.season?.let { season ->
                selectedEpisode.episode?.let { episode -> rewatchedEpisodes.contains(season to episode) }
            } ?: false,
            hasActiveRewatch = rewatchedEpisodes.isNotEmpty(),
            blurUnwatchedEpisodes = blurUnwatchedEpisodes,
            style = episodeOptionsOverlayStyle,
            isPending = isPending,
            isSeasonFullyWatched = isSeasonFullyWatched,
            hasPreviousEpisodes = hasPreviousEpisodes,
            hasProgress = selectedEpisode.season?.let { season ->
                selectedEpisode.episode?.let { episode ->
                    episodeProgressMap[season to episode]?.let { progress ->
                        !progress.isCompleted() && progress.position > 0
                    }
                }
            } ?: false,
            onDismiss = { optionsEpisode = null },
            onNavigateEpisode = { step ->
                adjacentEpisode(dedupedEpisodes, selectedEpisode, step)?.let { optionsEpisode = it }
            },
            isPlayEnabled = canPlayEpisode(selectedEpisode),
            onPlay = {
                onEpisodeClick(selectedEpisode)
                optionsEpisode = null
            },
            onStartFromBeginning = {
                onEpisodeStartFromBeginningClick(selectedEpisode)
                optionsEpisode = null
            },
            onOpenEpisodeComments = {
                onOpenEpisodeComments(selectedEpisode)
                optionsEpisode = null
            },
            showOpenEpisodeComments = showOpenEpisodeComments,
            onPlayManually = {
                onEpisodeManualPlayClick(selectedEpisode)
                optionsEpisode = null
            },
            showPlayManually = showManualPlayOption && canPlayEpisode(selectedEpisode),
            onToggleWatched = {
                onToggleEpisodeWatched(selectedEpisode)
                optionsEpisode = null
            },
            onMarkRewatched = {
                onMarkEpisodeRewatched(selectedEpisode)
                optionsEpisode = null
            },
            onUnmarkRewatched = {
                onUnmarkEpisodeRewatched(selectedEpisode)
                optionsEpisode = null
            },
            onMarkSeasonWatched = {
                onMarkSeasonWatched(selectedSeason)
                optionsEpisode = null
            },
            onMarkSeasonUnwatched = {
                onMarkSeasonUnwatched(selectedSeason)
                optionsEpisode = null
            },
            onMarkPreviousEpisodesWatched = {
                onMarkPreviousEpisodesWatched(selectedEpisode)
                optionsEpisode = null
            },
            ratingMedia = ratingMedia(selectedEpisode)
        )
    }
}
