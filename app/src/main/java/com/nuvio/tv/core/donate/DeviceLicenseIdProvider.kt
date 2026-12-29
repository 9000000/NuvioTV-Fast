package com.nuvio.tv.core.donate

import android.annotation.SuppressLint
import android.content.Context
import android.provider.Settings
import com.nuvio.tv.BuildConfig
import dagger.hilt.android.qualifiers.ApplicationContext
import java.security.MessageDigest
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Produces a deterministic, bank-memo-safe 10-char Crockford Base32 activation code (`NV8K4P9M2X`,
 * formatted `NV-8K4P-9M2X`) tied to this Android TV device.
 */
@Singleton
class DeviceLicenseIdProvider @Inject constructor(
    @param:ApplicationContext private val context: Context
) {
    private val prefs by lazy {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    val normalizedCode: String by lazy {
        val rawId = resolveRawDeviceIdentity()
        computeDeviceCode(rawId, BuildConfig.APPLICATION_ID)
    }

    val formattedCode: String
        get() = formatPretty(normalizedCode)

    @SuppressLint("HardwareIds")
    private fun resolveRawDeviceIdentity(): String {
        val androidId = runCatching {
            Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID)
        }.getOrNull()?.trim().orEmpty()

        val usable = androidId.isNotEmpty() &&
            !androidId.equals(BROKEN_EMULATOR_ANDROID_ID, ignoreCase = true) &&
            androidId.any { it != '0' }

        if (usable) return androidId

        val stored = prefs.getString(KEY_FALLBACK_UUID, null)?.trim()
        if (!stored.isNullOrEmpty()) return stored

        val generated = "fallback-${UUID.randomUUID()}"
        prefs.edit().putString(KEY_FALLBACK_UUID, generated).apply()
        return generated
    }

    companion object {
        private const val PREFS_NAME = "donate_device_identity"
        private const val KEY_FALLBACK_UUID = "fallback_uuid"
        private const val BROKEN_EMULATOR_ANDROID_ID = "9774d56d682e549c"
        private const val HASH_DOMAIN_PREFIX = "nuvio-donate-v1"
        private const val CROCKFORD_ALPHABET = "0123456789ABCDEFGHJKMNPQRSTVWXYZ"
        private val EXACT_CODE_REGEX = Regex("""^NV[0-9A-HJKMNP-TV-Z]{8}$""")

        internal fun computeDeviceCode(rawIdentity: String, applicationId: String): String {
            val digest = MessageDigest.getInstance("SHA-256")
                .digest("$HASH_DOMAIN_PREFIX:$rawIdentity:$applicationId".toByteArray(Charsets.UTF_8))
            // Pack first 5 bytes (40 bits) into 8 x 5-bit Crockford Base32 symbols
            var value = 0L
            for (i in 0 until 5) {
                value = (value shl 8) or (digest[i].toLong() and 0xFFL)
            }
            val chars = CharArray(8)
            for (i in 7 downTo 0) {
                chars[i] = CROCKFORD_ALPHABET[(value and 0x1FL).toInt()]
                value = value ushr 5
            }
            return "NV" + String(chars)
        }

        fun formatPretty(normalized: String): String {
            val clean = normalize(normalized) ?: return normalized
            return "${clean.substring(0, 2)}-${clean.substring(2, 6)}-${clean.substring(6, 10)}"
        }

        fun normalize(raw: String?): String? {
            if (raw.isNullOrBlank()) return null
            val cleaned = buildString(raw.length) {
                for (ch in raw) {
                    if (!ch.isWhitespace() && ch != '-') {
                        append(ch.uppercaseChar())
                    }
                }
            }
            return cleaned.takeIf { EXACT_CODE_REGEX.matches(it) }
        }
    }
}
