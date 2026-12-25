package com.nuvio.tv.ui.dpad.theme

/**
 * Pure Android ARGB primitive color tokens (zero Jetpack Compose dependency).
 * Mirrors [com.nuvio.tv.ui.theme.NuvioPrimitives] bit-for-bit.
 */
object NuvioNativePrimitives {
    const val TRANSPARENT: Int = 0x00000000
    const val BLACK: Int = 0xFF000000.toInt()
    const val WHITE: Int = 0xFFFFFFFF.toInt()
    const val NEUTRAL_950: Int = 0xFF0D0D0D.toInt()
    const val NEUTRAL_925: Int = 0xFF111111.toInt()
    const val NEUTRAL_900: Int = 0xFF1A1A1A.toInt()
    const val NEUTRAL_875: Int = 0xFF1E1E1E.toInt()
    const val NEUTRAL_850: Int = 0xFF222222.toInt()
    const val NEUTRAL_825: Int = 0xFF242424.toInt()
    const val NEUTRAL_800: Int = 0xFF2D2D2D.toInt()
    const val NEUTRAL_750: Int = 0xFF333333.toInt()
    const val NEUTRAL_700: Int = 0xFF4D4D4D.toInt()
    const val NEUTRAL_650: Int = 0xFF6F6F6F.toInt()
    const val NEUTRAL_600: Int = 0xFF808080.toInt()
    const val NEUTRAL_500: Int = 0xFF9E9E9E.toInt()
    const val NEUTRAL_400: Int = 0xFFB3B3B3.toInt()
    const val NEUTRAL_200: Int = 0xFFE0E0E0.toInt()
    const val NEUTRAL_100: Int = 0xFFF5F5F5.toInt()

    const val RED_500: Int = 0xFFE53935.toInt()
    const val RED_600: Int = 0xFFC62828.toInt()
    const val RED_300: Int = 0xFFFF5252.toInt()
    const val BLUE_500: Int = 0xFF1E88E5.toInt()
    const val BLUE_700: Int = 0xFF1565C0.toInt()
    const val BLUE_300: Int = 0xFF42A5F5.toInt()
    const val VIOLET_500: Int = 0xFF8E24AA.toInt()
    const val VIOLET_700: Int = 0xFF6A1B9A.toInt()
    const val VIOLET_300: Int = 0xFFAB47BC.toInt()
    const val GREEN_500: Int = 0xFF43A047.toInt()
    const val GREEN_700: Int = 0xFF2E7D32.toInt()
    const val GREEN_300: Int = 0xFF66BB6A.toInt()
    const val AMBER_500: Int = 0xFFFB8C00.toInt()
    const val AMBER_700: Int = 0xFFEF6C00.toInt()
    const val AMBER_300: Int = 0xFFFFA726.toInt()
    const val ROSE_500: Int = 0xFFD81B60.toInt()
    const val ROSE_700: Int = 0xFFC2185B.toInt()
    const val ROSE_300: Int = 0xFFEC407A.toInt()

    const val RATING: Int = 0xFFFFD700.toInt()
    const val ERROR: Int = 0xFFCF6679.toInt()
    const val WARNING: Int = 0xFFFFB74D.toInt()
    const val SUCCESS: Int = 0xFF4CAF50.toInt()
    const val INFO: Int = 0xFF29B6F6.toInt()
    const val TORRENT: Int = 0xFF7E57C2.toInt()
    const val PREMIUM: Int = 0xFFFFD54F.toInt()
    const val TRAKT: Int = 0xFFED1C24.toInt()
    const val TMDB: Int = 0xFF01B4E4.toInt()
    const val IMDB: Int = 0xFFF5C518.toInt()
    const val MDBLIST: Int = 0xFF7DD3FC.toInt()

    val POSTER_RAINBOW_COLORS: List<Int> = listOf(
        0xFFFF2A55.toInt(),
        0xFFFF7E1D.toInt(),
        0xFFFFD000.toInt(),
        0xFF05DF72.toInt(),
        0xFF00D4FF.toInt(),
        0xFF2B7FFF.toInt(),
        0xFFB026FF.toInt(),
        0xFFFF2A55.toInt()
    )

    val POSTER_PRISM_COLORS: List<Int> = listOf(
        0xFF84B6FF.toInt(),
        0xFFFFFFFF.toInt(),
        0xFFFFBA74.toInt()
    )
}
