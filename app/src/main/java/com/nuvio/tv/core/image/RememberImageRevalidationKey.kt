package com.nuvio.tv.core.image

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue

/**
 * Legacy Compose bridge returning a key that increments when [imageUrl] gets a fresh version
 * via background revalidation. Removed in Phase 9 once Compose cards are replaced.
 */
@Composable
fun rememberImageRevalidationKey(imageUrl: String?): Int {
    if (imageUrl == null) return 0
    val baseline = remember(imageUrl) { ImageInvalidationBus.versionFor(imageUrl) }
    var version by remember(imageUrl) { mutableIntStateOf(baseline) }
    LaunchedEffect(imageUrl) {
        ImageInvalidationBus.events.collect { invalidatedUrl ->
            if (invalidatedUrl == imageUrl) {
                version = ImageInvalidationBus.versionFor(imageUrl)
            }
        }
    }
    return version - baseline
}
