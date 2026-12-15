package com.nuvio.tv.core.sync

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ProfileSettingsSignatureTest {

    @Test
    fun `hashFeatureSignatureEntries is deterministic across entry and nested object key ordering`() {
        val objA = buildJsonObject {
            put("type", "string")
            put("value", "hello \"world\"\nline\t2")
        }
        val objB = buildJsonObject {
            put("value", "hello \"world\"\nline\t2")
            put("type", "string")
        }
        val setEntry = buildJsonObject {
            put("type", "string_set")
            put("value", JsonArray(listOf(JsonPrimitive("a"), JsonPrimitive("b"))))
        }

        val hash1 = hashFeatureSignatureEntries(listOf("b" to setEntry, "a" to objA))
        val hash2 = hashFeatureSignatureEntries(listOf("a" to objB, "b" to setEntry))

        assertEquals(64, hash1.length)
        assertEquals(hash1, hash2)
    }

    @Test
    fun `hashFeatureSignatureEntries distinguishes unicode, escapes, nulls, and different values`() {
        val unicodeA = buildJsonObject {
            put("type", "string")
            put("value", "Tiếng Việt 😀")
        }
        val unicodeB = buildJsonObject {
            put("type", "string")
            put("value", "Tiếng Việt 😎")
        }

        val hashA = hashFeatureSignatureEntries(listOf("k" to unicodeA, "n" to JsonNull))
        val hashB = hashFeatureSignatureEntries(listOf("k" to unicodeB, "n" to JsonNull))

        assertNotEquals(hashA, hashB)
    }

    @Test
    fun `hashFeatureSignatureEntries handles multi-megabyte values without OOM`() {
        val largeValue = "x".repeat(4 * 1024 * 1024)
        val largeEntry = buildJsonObject {
            put("type", "string")
            put("value", largeValue)
        }

        val hash1 = hashFeatureSignatureEntries(listOf("blob" to largeEntry))
        val hash2 = hashFeatureSignatureEntries(listOf("blob" to largeEntry))

        assertEquals(64, hash1.length)
        assertEquals(hash1, hash2)
    }

    @Test
    fun `oversized string detection agrees for raw preferences and encoded JSON`() {
        val atLimit = "a".repeat(MAX_SYNCED_PREFERENCE_STRING_CHARS)
        val overLimit = "a".repeat(MAX_SYNCED_PREFERENCE_STRING_CHARS + 1)

        assertFalse(isOversizedCloudPreferenceValue(atLimit))
        assertTrue(isOversizedCloudPreferenceValue(overLimit))
        assertFalse(isOversizedCloudPreferenceValue(42))

        assertFalse(
            isOversizedCloudEncodedValue(
                buildJsonObject {
                    put("type", "string")
                    put("value", atLimit)
                }
            )
        )
        assertTrue(
            isOversizedCloudEncodedValue(
                buildJsonObject {
                    put("type", "string")
                    put("value", overLimit)
                }
            )
        )
        assertFalse(
            isOversizedCloudEncodedValue(
                buildJsonObject {
                    put("type", "string_set")
                    put("value", JsonArray(listOf(JsonPrimitive(overLimit))))
                }
            )
        )
    }
}
