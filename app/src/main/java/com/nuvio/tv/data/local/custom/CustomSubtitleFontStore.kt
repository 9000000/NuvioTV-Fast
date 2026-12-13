package com.nuvio.tv.data.local.custom

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Built-in extended font options & legacy custom font path helper.
 * Kept isolated from upstream PlayerSettingsDataStore.
 */
object SubtitleFontOption {
    const val DEFAULT = "default"
    const val PHIMMOI = "phimmoi"
    const val INTER = "inter"
    const val OPENSANS = "opensans"
    const val DMSANS = "dmsans"
    const val OSWALD = "oswald"
    const val CUSTOM = "custom"
}

@Singleton
class CustomSubtitleFontStore @Inject constructor(
    @ApplicationContext private val context: Context
) {
    companion object {
        private const val GLOBAL_PREFS_NAME = "nuvio_global_subtitle_prefs"
        private const val PREF_KEY_CUSTOM_FONT_PATH = "custom_subtitle_font_path"
        private const val PREF_KEY_CUSTOM_FONT_NAME = "custom_subtitle_font_name"
    }

    private val globalPrefs by lazy {
        context.getSharedPreferences(GLOBAL_PREFS_NAME, Context.MODE_PRIVATE)
    }

    fun getCustomSubtitleFontPath(): String? = globalPrefs.getString(PREF_KEY_CUSTOM_FONT_PATH, null)

    fun getCustomSubtitleFontName(): String? = globalPrefs.getString(PREF_KEY_CUSTOM_FONT_NAME, null)

    fun setCustomSubtitleFont(displayName: String, internalPath: String) {
        globalPrefs.edit()
            .putString(PREF_KEY_CUSTOM_FONT_PATH, internalPath)
            .putString(PREF_KEY_CUSTOM_FONT_NAME, displayName)
            .apply()
    }

    fun clearCustomSubtitleFont() {
        val path = globalPrefs.getString(PREF_KEY_CUSTOM_FONT_PATH, null)
        if (path != null) {
            runCatching { File(path).delete() }
        }
        globalPrefs.edit()
            .remove(PREF_KEY_CUSTOM_FONT_PATH)
            .remove(PREF_KEY_CUSTOM_FONT_NAME)
            .apply()
    }
}
