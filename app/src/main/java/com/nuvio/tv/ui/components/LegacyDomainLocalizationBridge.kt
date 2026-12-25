package com.nuvio.tv.domain.model

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import com.nuvio.tv.core.tracking.TrackingListStatus

/**
 * Temporary Compose bridge keeping unmigrated Compose screens compiling during Strangler-Fig
 * Phases 2-8. Deleted in Phase 9 (The Great Purge).
 */
@Composable
fun trackingSourceTitle(trackingProviderId: String?): String =
    trackingSourceTitle(LocalContext.current, trackingProviderId)

@Composable
fun LibraryListTab.localizedTitle(): String =
    localizedTitle(LocalContext.current)

@Composable
fun TrackingListStatus.localizedTitle(): String =
    localizedTitle(LocalContext.current)
