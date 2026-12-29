@file:OptIn(ExperimentalTvMaterial3Api::class)

package com.nuvio.tv.ui.screens.settings

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Lock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.sin
import androidx.tv.material3.Border
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.nuvio.tv.BuildConfig
import com.nuvio.tv.R
import com.nuvio.tv.domain.model.AppIconOption
import com.nuvio.tv.launcher.AppIconSettingsState
import com.nuvio.tv.ui.components.NuvioDialog
import com.nuvio.tv.ui.screens.detail.requestFocusAfterFrames
import com.nuvio.tv.ui.theme.NuvioTheme

@Composable
internal fun AppIconPickerDialog(
    state: AppIconSettingsState,
    isDonateUnlocked: Boolean = true,
    donateFeatureEnabled: Boolean = BuildConfig.FEATURE_DONATE_UNLOCK_ENABLED,
    onSelected: (AppIconOption) -> Unit,
    onDismiss: () -> Unit
) {
    val selectedFocusRequester = remember { FocusRequester() }

    LaunchedEffect(state.selected) {
        selectedFocusRequester.requestFocusAfterFrames()
    }

    NuvioDialog(
        onDismiss = onDismiss,
        title = stringResource(R.string.appearance_app_icon_picker_title),
        subtitle = stringResource(
            if (state.changeFailed) {
                R.string.appearance_app_icon_change_failed
            } else {
                R.string.appearance_app_icon_picker_subtitle
            }
        ),
        width = 760.dp,
        suppressFirstKeyUp = false,
        usePlatformDefaultWidth = false,
        contentPadding = 18.dp,
        contentSpacing = 12.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            AppIconOption.entries.chunked(3).forEach { options ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    options.forEach { option ->
                        val locked = donateFeatureEnabled && option.requiresDonateUnlock && !isDonateUnlocked
                        AppIconOptionCard(
                            option = option,
                            selected = state.selected == option,
                            locked = locked,
                            enabled = state.pending == null,
                            onClick = { onSelected(option) },
                            modifier = Modifier
                                .weight(1f)
                                .then(
                                    if (state.selected == option) {
                                        Modifier.focusRequester(selectedFocusRequester)
                                    } else {
                                        Modifier
                                    }
                                )
                        )
                    }
                    repeat(3 - options.size) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
internal fun AppIconChangeConfirmationDialog(
    option: AppIconOption,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val confirmFocusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        confirmFocusRequester.requestFocusAfterFrames()
    }

    NuvioDialog(
        onDismiss = onDismiss,
        title = stringResource(R.string.appearance_app_icon_confirmation_title),
        subtitle = stringResource(
            R.string.appearance_app_icon_confirmation_message,
            option.localizedName()
        ),
        suppressFirstKeyUp = false
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.md)
        ) {
            Button(
                onClick = onDismiss,
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.colors(
                    containerColor = NuvioTheme.colors.BackgroundCard,
                    contentColor = NuvioTheme.colors.TextPrimary
                )
            ) {
                Text(stringResource(R.string.action_cancel))
            }
            Button(
                onClick = onConfirm,
                modifier = Modifier
                    .weight(1f)
                    .focusRequester(confirmFocusRequester),
                colors = ButtonDefaults.colors(
                    containerColor = NuvioTheme.colors.BackgroundCard,
                    contentColor = NuvioTheme.colors.TextPrimary
                )
            ) {
                Text(stringResource(android.R.string.ok))
            }
        }
    }
}

@Composable
private fun AppIconOptionCard(
    option: AppIconOption,
    selected: Boolean,
    locked: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(12.dp)
    Card(
        onClick = { if (enabled) onClick() },
        modifier = modifier
            .alpha(if (enabled) 1f else 0.55f)
            .semantics {
                role = Role.RadioButton
                this.selected = selected
            },
        colors = CardDefaults.colors(
            containerColor = NuvioTheme.colors.BackgroundCard,
            focusedContainerColor = NuvioTheme.colors.FocusBackground
        ),
        border = CardDefaults.border(
            border = if (selected) {
                Border(
                    border = NuvioTheme.focusRing.border(NuvioTheme.spacing.hairline),
                    shape = shape
                )
            } else {
                Border.None
            },
            focusedBorder = Border(
                border = NuvioTheme.focusRing.border(NuvioTheme.spacing.xxs),
                shape = shape
            )
        ),
        shape = CardDefaults.shape(shape),
        scale = CardDefaults.scale(focusedScale = 1f, pressedScale = 1f)
    ) {
        Column(modifier = Modifier.padding(8.dp)) {
            val crystalPalette = option.crystalShimmerPalette
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(8.dp))
            ) {
                if (crystalPalette != null) {
                    AnimatedCrystalBannerPreview(
                        bannerRes = option.bannerPreviewResource,
                        palette = crystalPalette,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Image(
                        painter = painterResource(option.bannerPreviewResource),
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Fit
                    )
                }
                if (locked) {
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(5.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color(0xD91A1205))
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = null,
                            tint = Color(0xFFFCD34D),
                            modifier = Modifier.size(11.dp)
                        )
                        Text(
                            text = stringResource(R.string.donate_badge_label),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFFFDE68A),
                            maxLines = 1
                        )
                    }
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (crystalPalette != null) {
                    AnimatedCrystalIconPreview(
                        iconRes = option.iconResource,
                        palette = crystalPalette,
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(7.dp))
                    )
                } else {
                    Image(
                        painter = painterResource(option.iconResource),
                        contentDescription = null,
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(7.dp)),
                        contentScale = ContentScale.Fit
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = option.localizedName(),
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.labelMedium,
                    color = NuvioTheme.colors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (selected) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = null,
                        tint = NuvioTheme.colors.Primary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

internal val AppIconOption.iconResource: Int
    get() = when (this) {
        AppIconOption.ORIGINAL -> R.mipmap.ic_launcher
        AppIconOption.ARCTIC_BLUE -> R.mipmap.ic_launcher_arctic_blue
        AppIconOption.EMERALD -> R.mipmap.ic_launcher_emerald
        AppIconOption.ROSE_GOLD -> R.mipmap.ic_launcher_rose_gold
        AppIconOption.COPPER -> R.mipmap.ic_launcher_copper
        AppIconOption.GRAPHITE -> R.mipmap.ic_launcher_graphite
        AppIconOption.CRYSTAL -> R.mipmap.ic_launcher_crystal
        AppIconOption.CRYSTAL_GOLD -> R.mipmap.ic_launcher_crystal_gold
        AppIconOption.GOLD_ECLIPSE -> R.mipmap.ic_launcher_gold_eclipse
    }

internal val AppIconOption.bannerResource: Int
    get() = when (this) {
        AppIconOption.ORIGINAL -> R.mipmap.banner
        AppIconOption.ARCTIC_BLUE -> R.mipmap.banner_arctic_blue
        AppIconOption.EMERALD -> R.mipmap.banner_emerald
        AppIconOption.ROSE_GOLD -> R.mipmap.banner_rose_gold
        AppIconOption.COPPER -> R.mipmap.banner_copper
        AppIconOption.GRAPHITE -> R.mipmap.banner_graphite
        AppIconOption.CRYSTAL -> R.mipmap.banner_crystal
        AppIconOption.CRYSTAL_GOLD -> R.mipmap.banner_crystal_gold
        AppIconOption.GOLD_ECLIPSE -> R.mipmap.banner_gold_eclipse
    }

internal val AppIconOption.bannerPreviewResource: Int
    get() = when (this) {
        AppIconOption.CRYSTAL -> R.drawable.banner_crystal_preview
        AppIconOption.CRYSTAL_GOLD -> R.drawable.banner_crystal_gold_preview
        AppIconOption.GOLD_ECLIPSE -> R.drawable.banner_gold_eclipse_preview
        else -> bannerResource
    }

@Composable
internal fun AppIconOption.localizedName(): String = when (this) {
    AppIconOption.ORIGINAL -> stringResource(R.string.appearance_app_icon_original)
    AppIconOption.ARCTIC_BLUE -> stringResource(R.string.appearance_app_icon_arctic_blue)
    AppIconOption.EMERALD -> stringResource(R.string.appearance_app_icon_emerald)
    AppIconOption.ROSE_GOLD -> stringResource(R.string.appearance_app_icon_rose_gold)
    AppIconOption.COPPER -> stringResource(R.string.appearance_app_icon_copper)
    AppIconOption.GRAPHITE -> stringResource(R.string.appearance_app_icon_graphite)
    AppIconOption.CRYSTAL -> stringResource(R.string.appearance_app_icon_crystal)
    AppIconOption.CRYSTAL_GOLD -> stringResource(R.string.appearance_app_icon_crystal_gold)
    AppIconOption.GOLD_ECLIPSE -> stringResource(R.string.appearance_app_icon_gold_eclipse)
}

private data class CrystalSparkleSpec(
    val xFraction: Float,
    val yFraction: Float,
    val radiusFraction: Float,
    val phaseOffset: Float
)

private data class CrystalShimmerPalette(
    val bannerSweepStops: Array<Pair<Float, Color>>,
    val iconSweepStops: Array<Pair<Float, Color>>,
    val sparkleTints: List<Color>
)

private val PrismCrystalShimmerPalette = CrystalShimmerPalette(
    bannerSweepStops = arrayOf(
        0.00f to Color.Transparent,
        0.28f to Color(0x226AEBFF),
        0.46f to Color(0x52FFFFFF),
        0.56f to Color(0x38E08CFF),
        0.74f to Color(0x1A80B8FF),
        1.00f to Color.Transparent
    ),
    iconSweepStops = arrayOf(
        0.0f to Color.Transparent,
        0.45f to Color(0x4CFFFFFF),
        0.65f to Color(0x2CD49BFF),
        1.0f to Color.Transparent
    ),
    sparkleTints = listOf(
        Color(0xFFD6FCFF),
        Color(0xFFFCE4FF),
        Color(0xFFE3D4FF),
        Color(0xFFEAF7FF),
        Color(0xFFFFFFFF),
        Color(0xFFC8F4FF)
    )
)

private val GoldCrystalShimmerPalette = CrystalShimmerPalette(
    bannerSweepStops = arrayOf(
        0.00f to Color.Transparent,
        0.28f to Color(0x24FFD66B),
        0.46f to Color(0x58FFFDF2),
        0.58f to Color(0x3AFFAE42),
        0.76f to Color(0x1AE6B24C),
        1.00f to Color.Transparent
    ),
    iconSweepStops = arrayOf(
        0.0f to Color.Transparent,
        0.45f to Color(0x52FFFDF2),
        0.65f to Color(0x30FFC252),
        1.0f to Color.Transparent
    ),
    sparkleTints = listOf(
        Color(0xFFFFF4CC),
        Color(0xFFFFE599),
        Color(0xFFFFDCA3),
        Color(0xFFFFFBF0),
        Color(0xFFFFFFFF),
        Color(0xFFFFE28A)
    )
)

private val GoldEclipseShimmerPalette = CrystalShimmerPalette(
    bannerSweepStops = arrayOf(
        0.00f to Color.Transparent,
        0.28f to Color(0x2AFFC038),
        0.46f to Color(0x5AFFF4CC),
        0.58f to Color(0x40FF9524),
        0.76f to Color(0x1EE0861C),
        1.00f to Color.Transparent
    ),
    iconSweepStops = arrayOf(
        0.0f to Color.Transparent,
        0.45f to Color(0x54FFF5CF),
        0.65f to Color(0x34FFA22B),
        1.0f to Color.Transparent
    ),
    sparkleTints = listOf(
        Color(0xFFFFF4C4),
        Color(0xFFFFCA45),
        Color(0xFFFFA830),
        Color(0xFFFFFBE8),
        Color(0xFFFFFFFF),
        Color(0xFFFFD863)
    )
)

private val AppIconOption.crystalShimmerPalette: CrystalShimmerPalette?
    get() = when (this) {
        AppIconOption.CRYSTAL -> PrismCrystalShimmerPalette
        AppIconOption.CRYSTAL_GOLD -> GoldCrystalShimmerPalette
        AppIconOption.GOLD_ECLIPSE -> GoldEclipseShimmerPalette
        else -> null
    }

private val CrystalBannerSparkles = listOf(
    CrystalSparkleSpec(0.235f, 0.355f, 0.085f, 0.00f),
    CrystalSparkleSpec(0.378f, 0.500f, 0.095f, 0.22f),
    CrystalSparkleSpec(0.232f, 0.655f, 0.075f, 0.45f),
    CrystalSparkleSpec(0.425f, 0.445f, 0.068f, 0.63f),
    CrystalSparkleSpec(0.768f, 0.445f, 0.088f, 0.80f),
    CrystalSparkleSpec(0.585f, 0.535f, 0.058f, 0.35f)
)

@Composable
private fun AnimatedCrystalBannerPreview(
    bannerRes: Int,
    palette: CrystalShimmerPalette,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "crystal_banner_shimmer")
    val sweepProgress by transition.animateFloat(
        initialValue = -0.55f,
        targetValue = 1.55f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "prismatic_sweep"
    )
    val twinkleClock by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "diamond_twinkle"
    )
    val starPath = remember { Path() }

    Box(modifier = modifier) {
        Image(
            painter = painterResource(bannerRes),
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop
        )
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height

            // Diagonal iridescent diamond shimmer ribbon sweeping across the banner
            val bandWidth = w * 0.42f
            val startX = sweepProgress * w - bandWidth * 0.5f
            val sweepBrush = Brush.linearGradient(
                colorStops = palette.bannerSweepStops,
                start = Offset(startX, 0f),
                end = Offset(startX + bandWidth, h * 0.88f)
            )
            drawRect(brush = sweepBrush)

            // Twinkling 4-point diamond star glints on crystal facets & wordmark
            CrystalBannerSparkles.forEachIndexed { index, spec ->
                val wave = sin(((twinkleClock + spec.phaseOffset) % 1f) * 2f * PI.toFloat())
                val intensity = ((wave + 1f) * 0.5f).let { it * it }
                if (intensity > 0.04f) {
                    val center = Offset(w * spec.xFraction, h * spec.yFraction)
                    val radius = h * spec.radiusFraction * (0.45f + 0.65f * intensity)
                    val angleDeg = (twinkleClock + spec.phaseOffset) * 35f
                    val tint = palette.sparkleTints[index % palette.sparkleTints.size]
                    drawCrystalStarGlint(
                        path = starPath,
                        center = center,
                        radius = radius,
                        alpha = 0.25f + 0.75f * intensity,
                        angleDeg = angleDeg,
                        tint = tint
                    )
                }
            }
        }
    }
}

@Composable
private fun AnimatedCrystalIconPreview(
    iconRes: Int,
    palette: CrystalShimmerPalette,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "crystal_icon_shimmer")
    val sweep by transition.animateFloat(
        initialValue = -0.6f,
        targetValue = 1.6f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "icon_sweep"
    )
    Box(modifier = modifier) {
        Image(
            painter = painterResource(iconRes),
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Fit
        )
        Canvas(modifier = Modifier.fillMaxSize()) {
            val band = size.width * 0.65f
            val x = sweep * size.width - band * 0.5f
            drawRect(
                brush = Brush.linearGradient(
                    colorStops = palette.iconSweepStops,
                    start = Offset(x, 0f),
                    end = Offset(x + band, size.height)
                )
            )
        }
    }
}

private fun DrawScope.drawCrystalStarGlint(
    path: Path,
    center: Offset,
    radius: Float,
    alpha: Float,
    angleDeg: Float,
    tint: Color
) {
    // Soft prismatic halo behind the star
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                Color.White.copy(alpha = alpha * 0.65f),
                tint.copy(alpha = alpha * 0.28f),
                Color.Transparent
            ),
            center = center,
            radius = radius * 1.15f
        ),
        radius = radius * 1.15f,
        center = center
    )

    // Razor-sharp 4-point diamond star
    val inner = radius * 0.14f
    path.reset()
    path.moveTo(center.x, center.y - radius)
    path.lineTo(center.x + inner, center.y - inner)
    path.lineTo(center.x + radius, center.y)
    path.lineTo(center.x + inner, center.y + inner)
    path.lineTo(center.x, center.y + radius)
    path.lineTo(center.x - inner, center.y + inner)
    path.lineTo(center.x - radius, center.y)
    path.lineTo(center.x - inner, center.y - inner)
    path.close()

    rotate(degrees = angleDeg, pivot = center) {
        drawPath(
            path = path,
            color = tint.copy(alpha = alpha)
        )
        drawCircle(
            color = Color.White.copy(alpha = alpha),
            radius = inner * 1.35f,
            center = center
        )
    }
}
