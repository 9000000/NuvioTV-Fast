package com.nuvio.tv.ui.screens.settings.nativeengine

import android.view.ViewGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.recyclerview.widget.RecyclerView
import com.nuvio.tv.ui.screens.settings.SettingsDetailHeader
import com.nuvio.tv.ui.screens.settings.SettingsGroupCard
import java.util.concurrent.atomic.AtomicReference

/**
 * Controller handle exposed by [FastSettingsNativeDetailPane] so the native Rail/TopBar
 * can transfer focus directly to the saved or first focusable native row in 0ms.
 */
internal class FastSettingsDetailFocusController {
    private val gridRef = AtomicReference<FastSettingsDetailGridView?>(null)
    private var lastFocusedRowId: String? = null

    fun attach(grid: FastSettingsDetailGridView) {
        gridRef.set(grid)
    }

    fun detach(grid: FastSettingsDetailGridView) {
        if (gridRef.get() === grid) {
            gridRef.set(null)
        }
    }

    fun recordFocusedRow(id: String) {
        lastFocusedRowId = id
    }

    fun focusSavedOrFirst(preferredId: String? = null): Boolean {
        val grid = gridRef.get() ?: return false
        if (!grid.isAttachedToWindow) return false
        return grid.focusItemById(preferredId = preferredId ?: lastFocusedRowId, fallbackIndex = 0)
    }
}

/**
 * Reusable native Detail Pane combining [SettingsDetailHeader] with a single persistent
 * [FastSettingsDetailGridView] backed by the shared Settings [RecyclerView.RecycledViewPool].
 */
@Composable
internal fun FastSettingsNativeDetailPane(
    title: String,
    subtitle: String,
    items: List<FastSettingsRowItem>,
    sharedPool: RecyclerView.RecycledViewPool,
    focusController: FastSettingsDetailFocusController,
    onNavigateToRail: () -> Boolean,
    onBackPressed: () -> Boolean = onNavigateToRail,
    footerOverlay: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val theme = rememberFastSettingsThemeStyle()
    val latestOnNavigateToRail = rememberUpdatedState(onNavigateToRail)
    val latestOnBackPressed = rememberUpdatedState(onBackPressed)

    val adapter = remember(sharedPool) {
        FastSettingsDetailAdapter(
            theme = theme,
            onRowFocused = { id -> focusController.recordFocusedRow(id) }
        )
    }

    Column(
        modifier = modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        SettingsDetailHeader(
            title = title,
            subtitle = subtitle
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            SettingsGroupCard(modifier = Modifier.fillMaxSize()) {
                AndroidView(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { clip = false },
                    factory = { ctx ->
                        FastSettingsDetailGridView(ctx).apply {
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                            setVerticalSpacing(ctx.dpToPx(if (theme.isFlat) 4f else 8f))
                            setPaddingRelative(0, ctx.dpToPx(4f), 0, ctx.dpToPx(24f))
                            isHorizonTopBarMode = theme.isHorizon
                            animationsEnabled = theme.animationsEnabled
                            this.onNavigateToRail = { latestOnNavigateToRail.value() }
                            this.onBackPressedInDetail = { latestOnBackPressed.value() }
                            setRecycledViewPool(sharedPool)
                            adapter.updateTheme(theme)
                            adapter.submitItems(items, resetList = true)
                            this.adapter = adapter
                            focusController.attach(this)
                        }
                    },
                    update = { grid ->
                        focusController.attach(grid)
                        grid.isHorizonTopBarMode = theme.isHorizon
                        grid.animationsEnabled = theme.animationsEnabled
                        grid.setVerticalSpacing(grid.context.dpToPx(if (theme.isFlat) 4f else 8f))
                        adapter.updateTheme(theme)
                        adapter.submitItems(items, resetList = false)
                        if (grid.adapter !== adapter) {
                            grid.adapter = adapter
                        }
                    },
                    onRelease = { grid ->
                        focusController.detach(grid)
                        grid.adapter = null
                    }
                )
            }
            footerOverlay?.invoke()
        }
    }

    DisposableEffect(focusController) {
        onDispose { }
    }
}
