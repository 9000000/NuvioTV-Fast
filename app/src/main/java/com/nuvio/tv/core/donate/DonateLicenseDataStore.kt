package com.nuvio.tv.core.donate

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

private val Context.donateLicenseDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "donate_license_store",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() }
)

data class StoredSignedLicense(
    val canonical: String,
    val signatureB64: String,
    val lastVerifiedMs: Long
)

interface DonateLicenseStorage {
    fun readFastSnapshot(): StoredSignedLicense?
    suspend fun readStored(): StoredSignedLicense?
    suspend fun save(license: StoredSignedLicense)
    suspend fun clear()
}

@Singleton
class DonateLicenseDataStore @Inject constructor(
    @param:ApplicationContext private val context: Context
) : DonateLicenseStorage {

    private val dataStore = context.donateLicenseDataStore
    private val fastPrefs by lazy {
        context.getSharedPreferences(FAST_PREFS_NAME, Context.MODE_PRIVATE)
    }

    override fun readFastSnapshot(): StoredSignedLicense? {
        val canonical = fastPrefs.getString(KEY_CANONICAL_STR, null)?.trim().orEmpty()
        val signature = fastPrefs.getString(KEY_SIGNATURE_STR, null)?.trim().orEmpty()
        if (canonical.isEmpty() || signature.isEmpty()) return null
        val verifiedAt = fastPrefs.getLong(KEY_LAST_VERIFIED_STR, 0L)
        return StoredSignedLicense(canonical, signature, verifiedAt)
    }

    override suspend fun readStored(): StoredSignedLicense? {
        val prefs = runCatching { dataStore.data.first() }.getOrNull() ?: return readFastSnapshot()
        val canonical = prefs[KEY_CANONICAL]?.trim().orEmpty()
        val signature = prefs[KEY_SIGNATURE]?.trim().orEmpty()
        if (canonical.isEmpty() || signature.isEmpty()) return readFastSnapshot()
        return StoredSignedLicense(
            canonical = canonical,
            signatureB64 = signature,
            lastVerifiedMs = prefs[KEY_LAST_VERIFIED_MS] ?: 0L
        )
    }

    override suspend fun save(license: StoredSignedLicense) {
        fastPrefs.edit()
            .putString(KEY_CANONICAL_STR, license.canonical)
            .putString(KEY_SIGNATURE_STR, license.signatureB64)
            .putLong(KEY_LAST_VERIFIED_STR, license.lastVerifiedMs)
            .apply()

        runCatching {
            dataStore.edit { prefs ->
                prefs[KEY_CANONICAL] = license.canonical
                prefs[KEY_SIGNATURE] = license.signatureB64
                prefs[KEY_LAST_VERIFIED_MS] = license.lastVerifiedMs
            }
        }
    }

    override suspend fun clear() {
        fastPrefs.edit().clear().apply()
        runCatching {
            dataStore.edit { it.clear() }
        }
    }

    companion object {
        private const val FAST_PREFS_NAME = "donate_license_fast"
        private const val KEY_CANONICAL_STR = "canonical"
        private const val KEY_SIGNATURE_STR = "signature_b64"
        private const val KEY_LAST_VERIFIED_STR = "last_verified_ms"

        private val KEY_CANONICAL = stringPreferencesKey(KEY_CANONICAL_STR)
        private val KEY_SIGNATURE = stringPreferencesKey(KEY_SIGNATURE_STR)
        private val KEY_LAST_VERIFIED_MS = longPreferencesKey(KEY_LAST_VERIFIED_STR)
    }
}
