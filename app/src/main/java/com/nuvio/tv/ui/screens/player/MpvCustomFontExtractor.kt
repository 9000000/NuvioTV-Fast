package com.nuvio.tv.ui.screens.player

import android.content.Context
import com.nuvio.tv.R
import com.nuvio.tv.core.player.SubtitleFonts
import java.io.File

/**
 * Isolated helper extracting bundled custom subtitle TTF fonts for libmpv's `sub-fonts-dir`
 * and resolving the MPV `sub-font` family name from [SubtitleStyleSettings.fontId].
 */
internal object MpvCustomFontExtractor {
    fun ensureExtracted(context: Context): File {
        val fontsDir = File(context.filesDir, "fonts").apply { mkdirs() }
        val fontResources = listOf(
            "fontphimmoi.ttf" to R.font.fontphimmoi,
            "inter_variable.ttf" to R.font.inter_variable,
            "opensans_variable.ttf" to R.font.opensans_variable,
            "dm_sans_variable.ttf" to R.font.dm_sans_variable,
            "oswald.ttf" to R.font.oswald
        )
        for ((fileName, resId) in fontResources) {
            val target = File(fontsDir, fileName)
            val resourceLength = runCatching {
                context.resources.openRawResourceFd(resId)?.use { it.length } ?: -1L
            }.getOrDefault(-1L)
            val needsExtract = !target.exists() || target.length() == 0L || (resourceLength > 0L && target.length() != resourceLength)
            if (needsExtract) {
                runCatching {
                    context.resources.openRawResource(resId).use { input ->
                        target.outputStream().use { output ->
                            input.copyTo(output)
                        }
                    }
                }
            }
        }
        return fontsDir
    }

    fun resolveMpvSubFontName(fontId: String): String = when (fontId) {
        SubtitleFonts.PHIMMOI -> "UVN Hong Ha Hep, PhimMoi"
        SubtitleFonts.OSWALD -> "Oswald"
        SubtitleFonts.SERIF -> "serif"
        SubtitleFonts.MONO -> "monospace"
        else -> "Roboto"
    }
}
