package com.nuvio.tv

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.unit.dp

// Temporary Strangler-Fig bridge kept only during Phase 8; deleted in Phase 9 along with all Compose UI.
val LocalSidebarExpanded = compositionLocalOf { false }
val LocalRootContentInset = compositionLocalOf { 0.dp }
val LocalContentFocusRequester = compositionLocalOf { FocusRequester.Default }

data class SplashBackground(
    val profileColorHex: String? = null,
    val backgroundUrl: String? = null,
    val backgroundCacheKey: String? = null,
    val skipGradient: Boolean = false
)
