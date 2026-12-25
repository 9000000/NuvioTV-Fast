package com.nuvio.tv.ui.fast

/**
 * Centralized feature flags for NuvioTV-Fast native UI acceleration.
 * Every upstream Compose component remains intact as an instant fallback when
 * the corresponding flag is disabled, eliminating massive delete/rewrite conflicts.
 */
object FastUiConfig {
    @Volatile var useNativeLeanbackModernRows: Boolean = true
    @Volatile var useNativeLeanbackCatalogRows: Boolean = true
    @Volatile var useNativeLeanbackDetailRows: Boolean = true
    @Volatile var useNativeLeanbackGrids: Boolean = true
    @Volatile var useNativeSidebar: Boolean = false
    @Volatile var useExpandedContinueWatchingCards: Boolean = true
}
