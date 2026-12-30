package com.nuvio.tv

import android.graphics.Rect
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorProducer
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnitType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Icon
import androidx.tv.material3.LocalTextStyle
import androidx.tv.material3.MaterialTheme
import com.nuvio.tv.domain.model.SidebarGlass
import com.nuvio.tv.ui.components.BrandWordmark
import com.nuvio.tv.ui.components.ProfileAvatarCircle
import com.nuvio.tv.ui.theme.NuvioComponents
import com.nuvio.tv.ui.theme.NuvioStrokes
import com.nuvio.tv.ui.theme.NuvioTheme
import com.nuvio.tv.ui.util.contentTextDirection
import com.nuvio.tv.ui.util.rememberRawSvgPainter
import dev.chrisbanes.haze.HazeInputScale
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeEffect

private val SidebarLeadingVisualSize = NuvioComponents.tokens.sidebar.leadingVisual
private val SidebarContentGap = NuvioComponents.tokens.sidebar.contentGap
private val SidebarProfileContentGap = NuvioComponents.tokens.sidebar.contentGap + NuvioTheme.spacing.xs

@Composable
internal fun ModernSidebarBlurPanel(
    drawerItems: List<DrawerItem>,
    selectedDrawerRoute: String?,
    keepSidebarFocusDuringCollapse: Boolean,
    sidebarLabelAlpha: Float,
    sidebarIconScale: Float,
    sidebarExpandProgressState: State<Float>,
    glass: SidebarGlass,
    sidebarHazeState: HazeState,
    panelShape: RoundedCornerShape,
    drawerItemFocusRequesters: Map<String, FocusRequester>,
    onDrawerItemFocused: (Int) -> Unit,
    onDrawerItemClick: (String) -> Unit,
    activeProfileName: String,
    activeProfileColorHex: String,
    activeProfileAvatarImageUrl: String?,
    showProfileSelector: Boolean,
    onSwitchProfile: () -> Unit,
    profileFocusRequester: FocusRequester? = null,
    useLegacySnapshotBlur: Boolean = false,
    legacyBlurImageBitmap: ImageBitmap? = null,
    onPanelBoundsChanged: ((Rect) -> Unit)? = null
) {
    val blurEnabled = glass != SidebarGlass.NONE
    val blurPanelRadius = sidebarPanelBlur(glass, NuvioTheme.effects.blurPanel)
    val behindGlass = NuvioTheme.colors.Background
    // Constant blurRadius on a dedicated sibling backdrop avoids mid-animation modifier swaps
    // and per-frame RenderEffect reallocations while keeping foreground focus draws isolated.
    val panelBlurModifier = if (blurEnabled) {
        Modifier.hazeEffect(state = sidebarHazeState) {
            blurRadius = blurPanelRadius
            inputScale = HazeInputScale.Fixed(0.33f)
            applySidebarGlass(glass, behindGlass)
        }
    } else {
        Modifier
    }
    val colors = NuvioTheme.colors
    val bgElevated = colors.BackgroundElevated
    val borderBase = colors.Border
    val isAmoledBlack = bgElevated == Color.Black
    val hasActiveLegacyBlur = useLegacySnapshotBlur && legacyBlurImageBitmap != null
    val panelTranslucent = blurEnabled || useLegacySnapshotBlur
    val baseColor = if (isAmoledBlack) Color.Black else Color(0xFF161618)
    val panelAlpha = when {
        blurEnabled -> 0.65f
        hasActiveLegacyBlur -> 0.70f
        useLegacySnapshotBlur -> 0.88f
        isAmoledBlack -> 1f
        else -> 0.97f
    }
    val panelColor = sidebarGlassColor(glass, baseColor.copy(alpha = panelAlpha))
    val panelBackgroundBrush = remember(panelColor) {
        Brush.verticalGradient(listOf(panelColor, panelColor))
    }
    val panelBorderColor = remember(isAmoledBlack, panelTranslucent, borderBase) {
        if (!panelTranslucent && isAmoledBlack) borderBase.copy(alpha = 0.9f) else Color.Transparent
    }
    val boundsModifier = if (onPanelBoundsChanged != null) {
        Modifier.onGloballyPositioned { coords ->
            val size = coords.size
            if (size.width > 0 && size.height > 0) {
                val pos = coords.positionInWindow()
                onPanelBoundsChanged(
                    Rect(
                        pos.x.toInt(),
                        pos.y.toInt(),
                        (pos.x + size.width).toInt(),
                        (pos.y + size.height).toInt()
                    )
                )
            }
        }
    } else {
        Modifier
    }

    Box(
        modifier = Modifier
            .fillMaxHeight()
            .then(boundsModifier)
            .graphicsLayer {
                val p = sidebarExpandProgressState.value
                alpha = p
                val s = 0.97f + (0.03f * p)
                scaleX = s
                scaleY = s
                transformOrigin = TransformOrigin(0f, 0f)
            }
            .clip(panelShape)
    ) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .then(panelBlurModifier)
        ) {
            if (useLegacySnapshotBlur && legacyBlurImageBitmap != null) {
                Image(
                    bitmap = legacyBlurImageBitmap,
                    contentDescription = null,
                    contentScale = ContentScale.FillBounds,
                    filterQuality = FilterQuality.Medium,
                    modifier = Modifier.fillMaxSize()
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(brush = panelBackgroundBrush, shape = panelShape)
                    .then(
                        if (panelBorderColor != Color.Transparent) {
                            Modifier.border(
                                width = NuvioStrokes.tokens.hairline,
                                color = panelBorderColor,
                                shape = panelShape
                            )
                        } else {
                            Modifier
                        }
                    )
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = NuvioTheme.spacing.md, vertical = NuvioTheme.spacing.md)
        ) {
            if (showProfileSelector && activeProfileName.isNotEmpty()) {
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    SidebarProfileItem(
                        profileName = activeProfileName,
                        profileColorHex = activeProfileColorHex,
                        profileAvatarImageUrl = activeProfileAvatarImageUrl,
                        focusEnabled = keepSidebarFocusDuringCollapse,
                        labelAlpha = sidebarLabelAlpha,
                        onFocusChanged = { focused ->
                            if (focused) onDrawerItemFocused(drawerItems.size)
                        },
                        onClick = onSwitchProfile,
                        modifier = Modifier
                            .fillMaxWidth(0.92f)
                            .then(
                                if (profileFocusRequester != null) {
                                    Modifier.focusRequester(profileFocusRequester)
                                } else {
                                    Modifier
                                }
                            )
                    )
                }
            } else {
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    BrandWordmark(
                        contentDescription = stringResource(R.string.app_name),
                        modifier = Modifier
                            .fillMaxWidth(0.72f)
                            .height(32.dp),
                        alpha = sidebarLabelAlpha
                    )
                }
            }

            Spacer(modifier = Modifier.height(NuvioTheme.spacing.sm))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.xs),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    drawerItems.forEachIndexed { index, item ->
                        key(item.route) {
                            SidebarNavigationItem(
                                label = item.label,
                                iconRes = item.iconRes,
                                icon = item.icon,
                                selected = selectedDrawerRoute == item.route,
                                accentWhenSelected = glass != SidebarGlass.LIGHT,
                                focusEnabled = keepSidebarFocusDuringCollapse,
                                labelAlpha = sidebarLabelAlpha,
                                iconScale = sidebarIconScale,
                                onFocusChanged = {
                                    if (it) {
                                        onDrawerItemFocused(index)
                                    }
                                },
                                onClick = { onDrawerItemClick(item.route) },
                                modifier = Modifier
                                    .fillMaxWidth(0.92f)
                                    .focusRequester(drawerItemFocusRequesters.getValue(item.route))
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Zero-recomposition TV sidebar item matching the 60fps SettingsRailButton / SettingsToggleRow
 * drawBehind architecture: focus fill and ring are rendered directly in Draw phase with zero
 * Card wrapper overhead and zero concurrent animations.
 */
@Composable
private fun SidebarNavigationItem(
    label: String,
    iconRes: Int?,
    icon: ImageVector?,
    selected: Boolean,
    accentWhenSelected: Boolean,
    focusEnabled: Boolean,
    labelAlpha: Float,
    iconScale: Float,
    onFocusChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val focusState = remember { mutableStateOf(false) }
    val colors = NuvioTheme.colors
    val accentColor = NuvioTheme.palette.secondary
    val focusRingBrush = NuvioTheme.focusRing.brush()
    val focusBorderWidth = NuvioTheme.spacing.xxs

    val selectedTint = if (accentWhenSelected) accentColor else colors.TextPrimary
    val focusedSelectedBg = if (accentWhenSelected) accentColor.copy(alpha = 0.28f) else Color.White.copy(alpha = 0.22f)
    val focusedBg = Color.White.copy(alpha = 0.14f)
    val selectedBg = if (accentWhenSelected) accentColor.copy(alpha = 0.15f) else Color.White.copy(alpha = 0.14f)
    val textStyle = LocalTextStyle.current

    Row(
        modifier = modifier
            .semantics {
                contentDescription = label
                role = Role.Tab
                this.selected = selected
            }
            .focusProperties { canFocus = focusEnabled }
            .onFocusChanged { state ->
                val nowFocused = state.hasFocus
                if (focusState.value != nowFocused) {
                    focusState.value = nowFocused
                }
                onFocusChanged(nowFocused)
            }
            .drawBehind {
                val focused = focusState.value
                val bg = when {
                    focused && selected -> focusedSelectedBg
                    focused -> focusedBg
                    selected -> selectedBg
                    else -> Color.Transparent
                }
                val radiusPx = size.height * 0.5f
                if (bg.alpha > 0f) {
                    drawRoundRect(
                        color = bg,
                        cornerRadius = CornerRadius(radiusPx, radiusPx)
                    )
                }
                if (focused) {
                    val strokePx = focusBorderWidth.toPx()
                    val half = strokePx * 0.5f
                    drawRoundRect(
                        brush = focusRingBrush,
                        topLeft = Offset(half, half),
                        size = Size(size.width - strokePx, size.height - strokePx),
                        cornerRadius = CornerRadius((radiusPx - half).coerceAtLeast(0f)),
                        style = Stroke(width = strokePx)
                    )
                }
            }
            .clickable(
                interactionSource = null,
                indication = null,
                onClick = onClick
            )
            .padding(
                horizontal = NuvioTheme.spacing.lg - NuvioTheme.spacing.xxs,
                vertical = 6.dp
            ),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(SidebarLeadingVisualSize)
                .graphicsLayer {
                    scaleX = iconScale
                    scaleY = iconScale
                },
            contentAlignment = Alignment.Center
        ) {
            SidebarNavigationItemIcon(
                icon = icon,
                iconRes = iconRes,
                selected = selected,
                focusState = focusState,
                accentColor = selectedTint,
                focusedTint = colors.TextPrimary,
                normalTint = colors.text.onOverlay
            )
        }
        Spacer(modifier = Modifier.width(SidebarContentGap))

        SidebarAutoResizeLabel(
            text = label,
            style = textStyle,
            colorProducer = ColorProducer {
                when {
                    selected -> selectedTint
                    focusState.value -> colors.TextPrimary
                    else -> colors.text.onOverlay
                }
            },
            modifier = Modifier
                .weight(1f)
                .graphicsLayer { alpha = labelAlpha }
        )
    }
}

@Composable
private fun SidebarNavigationItemIcon(
    icon: ImageVector?,
    iconRes: Int?,
    selected: Boolean,
    focusState: State<Boolean>,
    accentColor: Color,
    focusedTint: Color,
    normalTint: Color
) {
    val tint = when {
        selected -> accentColor
        focusState.value -> focusedTint
        else -> normalTint
    }
    val iconModifier = Modifier.size(NuvioComponents.tokens.sidebar.iconSize)
    when {
        icon != null -> Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = iconModifier
        )
        iconRes != null -> Icon(
            painter = rememberRawSvgPainter(iconRes),
            contentDescription = null,
            tint = tint,
            modifier = iconModifier
        )
    }
}

@Composable
private fun SidebarAutoResizeLabel(
    text: String,
    style: TextStyle,
    colorProducer: ColorProducer,
    modifier: Modifier = Modifier
) {
    val maxFontSize = if (style.fontSize.type == TextUnitType.Sp) style.fontSize else 14.sp
    val autoSize = remember(maxFontSize) {
        TextAutoSize.StepBased(
            minFontSize = 9.sp,
            maxFontSize = maxFontSize,
            stepSize = 1.sp
        )
    }
    BasicText(
        text = text,
        modifier = modifier,
        style = style,
        color = colorProducer,
        autoSize = autoSize,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Clip
    )
}

@Composable
private fun SidebarProfileItem(
    profileName: String,
    profileColorHex: String,
    profileAvatarImageUrl: String?,
    focusEnabled: Boolean,
    labelAlpha: Float,
    onFocusChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val focusState = remember { mutableStateOf(false) }
    val colors = NuvioTheme.colors
    val focusRingBrush = NuvioTheme.focusRing.brush()
    val focusBorderWidth = NuvioTheme.spacing.xxs
    val focusedBg = Color.White.copy(alpha = 0.14f)
    val baseProfileStyle = MaterialTheme.typography.titleLarge
    val profileStyle = remember(baseProfileStyle, profileName) {
        baseProfileStyle.copy(
            fontWeight = FontWeight.SemiBold,
            textDirection = profileName.contentTextDirection()
        )
    }

    Row(
        modifier = modifier
            .semantics {
                contentDescription = profileName
                role = Role.Button
            }
            .focusProperties { canFocus = focusEnabled }
            .onFocusChanged { state ->
                val nowFocused = state.hasFocus
                if (focusState.value != nowFocused) {
                    focusState.value = nowFocused
                }
                onFocusChanged(nowFocused)
            }
            .drawBehind {
                if (focusState.value) {
                    val radiusPx = size.height * 0.5f
                    drawRoundRect(
                        color = focusedBg,
                        cornerRadius = CornerRadius(radiusPx, radiusPx)
                    )
                    val strokePx = focusBorderWidth.toPx()
                    val half = strokePx * 0.5f
                    drawRoundRect(
                        brush = focusRingBrush,
                        topLeft = Offset(half, half),
                        size = Size(size.width - strokePx, size.height - strokePx),
                        cornerRadius = CornerRadius((radiusPx - half).coerceAtLeast(0f)),
                        style = Stroke(width = strokePx)
                    )
                }
            }
            .clickable(
                interactionSource = null,
                indication = null,
                onClick = onClick
            )
            .padding(
                horizontal = NuvioTheme.spacing.lg - NuvioTheme.spacing.xxs,
                vertical = 6.dp
            ),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier.size(SidebarLeadingVisualSize),
            contentAlignment = Alignment.Center
        ) {
            ProfileAvatarCircle(
                name = profileName,
                colorHex = profileColorHex,
                size = SidebarLeadingVisualSize,
                avatarImageUrl = profileAvatarImageUrl,
                imageCrossfade = false
            )
        }
        Spacer(modifier = Modifier.width(SidebarProfileContentGap))
        SidebarAutoResizeLabel(
            text = profileName,
            style = profileStyle,
            colorProducer = ColorProducer {
                if (focusState.value) colors.TextPrimary else colors.text.onOverlay
            },
            modifier = Modifier
                .weight(1f)
                .graphicsLayer { alpha = labelAlpha }
        )
    }
}
