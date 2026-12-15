package com.nuvio.tv.core.sync.custom

import com.nuvio.tv.core.sync.shouldExcludePreferenceFromProfileSettingsSync
import com.nuvio.tv.data.local.custom.CustomUiPreferencesDataStore
import com.nuvio.tv.data.local.custom.SurroundForkDataStore
import com.nuvio.tv.data.local.custom.TtsSettingsDataStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CustomCloudSyncBridgeTest {

    @Test
    fun `torrserver keys stay local-only while livetv and dns keys sync`() {
        val localOnlyTorrServerKeys = listOf(
            "torrserver_enabled",
            "torrserver_use_embedded",
            "torrserver_server_url",
            "torrserver_addon_url",
            "torrserver_auth_username",
            "torrserver_auth_password",
            "torrserver_preload",
            "torrserver_save_to_db",
            "torrserver_gst"
        )
        localOnlyTorrServerKeys.forEach { key ->
            assertTrue(
                "Expected $key to stay local-only",
                shouldExcludePreferenceFromProfileSettingsSync(CustomCloudSyncBridge.FEATURE, key)
            )
        }

        val syncedExtraKeys = listOf(
            "dns_service",
            "dns_custom_url",
            "livetv_nav_enabled",
            "livetv_playlist_url",
            "livetv_playlists_blob",
            "livetv_favorites_blob",
            "livetv_settings",
            "livetv_stalker_settings",
            "livetv_xtream_settings"
        )
        syncedExtraKeys.forEach { key ->
            assertFalse(
                "Expected $key to sync",
                shouldExcludePreferenceFromProfileSettingsSync(CustomCloudSyncBridge.FEATURE, key)
            )
        }
    }

    @Test
    fun `hardware-dependent custom keys stay local-only while non-hardware keys sync`() {
        assertTrue(
            shouldExcludePreferenceFromProfileSettingsSync(
                CustomUiPreferencesDataStore.FEATURE,
                "gpu_offscreen_compositing_enabled"
            )
        )
        assertFalse(
            shouldExcludePreferenceFromProfileSettingsSync(
                CustomUiPreferencesDataStore.FEATURE,
                "startup_tab"
            )
        )
        assertFalse(
            shouldExcludePreferenceFromProfileSettingsSync(
                CustomUiPreferencesDataStore.FEATURE,
                "modern_single_row_enabled"
            )
        )

        assertTrue(
            shouldExcludePreferenceFromProfileSettingsSync(
                TtsSettingsDataStore.FEATURE,
                "tts_auto_stereo_downmix"
            )
        )
        assertTrue(
            shouldExcludePreferenceFromProfileSettingsSync(
                TtsSettingsDataStore.FEATURE,
                "tts_surround_ac3_mix_enabled"
            )
        )
        assertTrue(
            shouldExcludePreferenceFromProfileSettingsSync(
                TtsSettingsDataStore.FEATURE,
                "tts_surround_duck_volume"
            )
        )
        assertTrue(
            shouldExcludePreferenceFromProfileSettingsSync(
                TtsSettingsDataStore.FEATURE,
                "tts_surround_lead_ms"
            )
        )
        assertFalse(
            shouldExcludePreferenceFromProfileSettingsSync(
                TtsSettingsDataStore.FEATURE,
                "tts_enabled"
            )
        )

        assertTrue(
            shouldExcludePreferenceFromProfileSettingsSync(
                SurroundForkDataStore.STORE_NAME,
                "migrated_from_player_settings_v1"
            )
        )
    }

    @Test
    fun `sanitizeCloudPlaylistsBlob rejects oversized inline M3U blobs and keeps normal blobs`() {
        val normal = """[{"id":"p1","source":"https://example.com/list.m3u"}]"""
        assertEquals(normal, CustomCloudSyncBridge.sanitizeCloudPlaylistsBlob(normal))

        val atLimit = "a".repeat(CustomCloudSyncBridge.MAX_CLOUD_PLAYLISTS_BLOB_CHARS)
        assertEquals(atLimit, CustomCloudSyncBridge.sanitizeCloudPlaylistsBlob(atLimit))

        val oversized = "a".repeat(CustomCloudSyncBridge.MAX_CLOUD_PLAYLISTS_BLOB_CHARS + 1)
        assertNull(CustomCloudSyncBridge.sanitizeCloudPlaylistsBlob(oversized))
        assertNull(CustomCloudSyncBridge.sanitizeCloudPlaylistsBlob(null))
    }
}
