package com.nuvio.tv.ui.components

import android.view.KeyEvent as AndroidKeyEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.tv.material3.Border
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.nuvio.tv.core.image.CustomPosterFallbackInterceptor
import com.nuvio.tv.domain.model.CardDepthSurface
import com.nuvio.tv.ui.leanback.core.LeanbackCardExpandSpec
import com.nuvio.tv.ui.screens.home.ContinueWatchingItem
import com.nuvio.tv.ui.screens.home.logoUrl
import com.nuvio.tv.ui.screens.home.resolveExpandedBackdropArtwork
import com.nuvio.tv.ui.theme.NuvioTheme
import com.nuvio.tv.ui.theme.PosterFocusedBorderWidth
import com.nuvio.tv.ui.theme.rememberPosterFocusRingStyle
import com.nuvio.tv.ui.util.recompositionHighlighter
import com.nuvio.tv.ui.util.rememberLongPressKeyTracker

/**
 * Isolated Home expanded-backdrop Continue Watching card (16:9 artwork + Clearlogo overlay +
 * custom poster focus ring). Keeps upstream ContinueWatchingCard & textBelowArtwork untouched.
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
internal fun FastExpandedContinueWatchingCard(
    item: ContinueWatchingItem,
    onClick: () -> Unit,
    onLongPress: () -> Unit,
    modifier: Modifier = Modifier,
    cardWidth: Dp = 288.dp,
    imageHeight: Dp = 162.dp,
    isFocused: Boolean = false,
    cornerRadius: Dp = NuvioTheme.radii.md,
    alwaysShowLandscapeClearlogo: Boolean = LocalAlwaysBackdropWithLogo.current
) {
    var internalFocused by remember { mutableStateOf(false) }
    val effectivelyFocused = isFocused || internalFocused

    val cwCardShape = remember(cornerRadius) { RoundedCornerShape(cornerRadius) }
    val cwClipShape = remember(cornerRadius) { RoundedCornerShape(topStart = cornerRadius, topEnd = cornerRadius) }
    var longPressTriggered by remember { mutableStateOf(false) }
    val longPressTracker = rememberLongPressKeyTracker()

    val progress = (item as? ContinueWatchingItem.InProgress)?.progress
    val nextUp = (item as? ContinueWatchingItem.NextUp)?.info
    val progressFraction = remember(progress) { progress?.progressPercentage ?: 0f }

    val expandedArtwork = remember(item, alwaysShowLandscapeClearlogo) {
        item.resolveExpandedBackdropArtwork(
            alwaysShowLandscapeClearlogo = alwaysShowLandscapeClearlogo,
            brokenUrls = brokenImageUrls
        )
    }
    val imageModel = expandedArtwork.imageUrl
    val fallbackImageModel = expandedArtwork.fallbackUrl
    var usesFallbackImage by remember { mutableStateOf(false) }
    LaunchedEffect(imageModel) { usesFallbackImage = false }

    val rawLogoUrl = remember(item) { item.logoUrl }
    var logoLoadFailed by remember(rawLogoUrl) { mutableStateOf(false) }

    val effectiveImageModel = if (usesFallbackImage) fallbackImageModel else imageModel
    val showExpandedOverlay = false
    val expandedLogoUrl = rawLogoUrl?.takeIf { !logoLoadFailed }
    val titleText = remember(progress, nextUp) { progress?.name ?: nextUp?.name.orEmpty() }

    val context = LocalContext.current
    val density = LocalDensity.current
    val requestWidthPx = remember(cardWidth, density) { with(density) { cardWidth.roundToPx() }.coerceAtLeast(1) }
    val requestHeightPx = remember(imageHeight, density) { with(density) { imageHeight.roundToPx() }.coerceAtLeast(1) }

    val imageRequest = remember(effectiveImageModel, requestWidthPx, requestHeightPx) {
        val builder = ImageRequest.Builder(context)
            .data(effectiveImageModel)
            .crossfade(false)
            .memoryCacheKey(continueWatchingImageCacheKey(effectiveImageModel, requestWidthPx, requestHeightPx, false))
            .size(width = requestWidthPx, height = requestHeightPx)
        val fallbackUrl = expandedArtwork.fallbackUrl ?: when (item) {
            is ContinueWatchingItem.InProgress -> item.originalPoster
            is ContinueWatchingItem.NextUp -> item.originalPoster
        }
        if (fallbackUrl != null) {
            builder.memoryCacheKeyExtra(CustomPosterFallbackInterceptor.FALLBACK_URL_KEY, fallbackUrl)
        }
        builder.build()
    }

    val bgCardColor = NuvioTheme.colors.BackgroundCard
    val backgroundPainter = remember(bgCardColor) { ColorPainter(bgCardColor) }
    val cardDepthStyle = LocalCardDepthStyle.current
    val focusRingStyle = rememberPosterFocusRingStyle(imageUrl = effectiveImageModel, isFocused = effectivelyFocused)
    val focusGlow = com.nuvio.tv.ui.theme.rememberPosterFocusGlow(
        imageUrl = effectiveImageModel,
        focusRingStyle = focusRingStyle,
        isFocused = effectivelyFocused
    )
    val focusedBorder = remember(focusRingStyle, cwCardShape) {
        Border(
            border = focusRingStyle.border(PosterFocusedBorderWidth, alpha = 1.0f),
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
                if (native.keyCode == AndroidKeyEvent.KEYCODE_MENU) {
                    if (native.action == AndroidKeyEvent.ACTION_DOWN) {
                        longPressTriggered = true
                        onLongPress()
                    }
                    true
                } else {
                    val handled = longPressTracker.handle(native, ::isSelectKey) {
                        longPressTriggered = true
                        onLongPress()
                    }
                    if (handled) {
                        if (native.action == AndroidKeyEvent.ACTION_UP) {
                            longPressTriggered = false
                        }
                        true
                    } else if (native.action == AndroidKeyEvent.ACTION_UP && longPressTriggered && isSelectKey(native.keyCode)) {
                        longPressTriggered = false
                        true
                    } else {
                        false
                    }
                }
            },
        shape = cwCardShape,
        containerColor = NuvioTheme.colors.BackgroundCard,
        focusedScale = 1f,
        focusedBorder = focusedBorder,
        focusedGlow = focusGlow,
        prismBorderEnabled = com.nuvio.tv.ui.theme.LocalPosterBorderStyle.current == com.nuvio.tv.domain.model.PosterBorderStyle.PRISM
    ) {
        Column(
            modifier = Modifier.nuvioCardDepth(
                shape = cwCardShape,
                surface = CardDepthSurface.CONTINUE_WATCHING,
                style = cardDepthStyle
            )
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(imageHeight)
                    .clip(cwClipShape)
            ) {
                if (effectiveImageModel.isNullOrBlank()) {
                    Box(modifier = Modifier.fillMaxSize().background(NuvioTheme.colors.BackgroundCard))
                } else {
                    AsyncImage(
                        model = imageRequest,
                        placeholder = backgroundPainter,
                        error = backgroundPainter,
                        contentDescription = null,
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(cwClipShape)
                            .drawWithContent {
                                drawContent()
                                if (showExpandedOverlay) {
                                    val expandedGradient = Brush.verticalGradient(
                                        colorStops = arrayOf(
                                            0.0f to Color.Transparent,
                                            0.5f to Color.Black.copy(alpha = 60f / 255f),
                                            1.0f to Color.Black.copy(alpha = 194f / 255f)
                                        ),
                                        startY = 0f,
                                        endY = size.height
                                    )
                                    drawRect(
                                        brush = expandedGradient,
                                        topLeft = Offset.Zero,
                                        size = size
                                    )
                                }
                            },
                        contentScale = ContentScale.Crop,
                        onError = {
                            if (!usesFallbackImage) {
                                brokenImageUrls.add(effectiveImageModel)
                                if (fallbackImageModel != null && fallbackImageModel != effectiveImageModel) {
                                    usesFallbackImage = true
                                }
                            }
                        }
                    )
                }

                if (showExpandedOverlay) {
                    ExpandedBackdropLogoOverlay(
                        logoUrl = expandedLogoUrl,
                        titleText = titleText,
                        maxWidth = cardWidth * LeanbackCardExpandSpec.EXPANDED_LOGO_WIDTH_FRACTION,
                        maxHeight = imageHeight * LeanbackCardExpandSpec.EXPANDED_LOGO_HEIGHT_FRACTION,
                        bottomPadding = if (progress != null) 14.dp else 8.dp,
                        onLogoError = { logoLoadFailed = true },
                        modifier = Modifier.align(Alignment.BottomStart)
                    )
                }

                if (progress != null) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(horizontal = 10.dp, vertical = NuvioTheme.spacing.xs)
                            .fillMaxWidth()
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(3.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(Color.White.copy(alpha = 0.25f))
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(progressFraction.coerceIn(0f, 1f))
                                    .height(3.dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(NuvioTheme.colors.Secondary)
                            )
                        }
                    }
                }
            }
        }
    }
}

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

private fun isSelectKey(keyCode: Int): Boolean =
    keyCode == AndroidKeyEvent.KEYCODE_DPAD_CENTER ||
        keyCode == AndroidKeyEvent.KEYCODE_ENTER ||
        keyCode == AndroidKeyEvent.KEYCODE_NUMPAD_ENTER
