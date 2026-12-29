package com.nuvio.tv.core.donate

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DeviceLicenseIdProviderTest {

    @Test
    fun `computeDeviceCode is deterministic and uses bank-safe Crockford Base32`() {
        val code1 = DeviceLicenseIdProvider.computeDeviceCode("a9f3c2810b4e7d21", "com.nuvio.tv.fast")
        val code2 = DeviceLicenseIdProvider.computeDeviceCode("a9f3c2810b4e7d21", "com.nuvio.tv.fast")
        val other = DeviceLicenseIdProvider.computeDeviceCode("b000000000000001", "com.nuvio.tv.fast")

        assertEquals(code1, code2)
        assertNotEquals(code1, other)
        assertEquals(10, code1.length)
        assertTrue(code1.startsWith("NV"))
        // Crockford Base32 never emits ambiguous O, I, L, U
        val body = code1.substring(2)
        assertTrue(body.none { it in setOf('O', 'I', 'L', 'U') })
        assertEquals(code1, DeviceLicenseIdProvider.normalize(DeviceLicenseIdProvider.formatPretty(code1)))
    }

    @Test
    fun `formatPretty and normalize handle dashes and whitespace`() {
        assertEquals("NV-8K4P-9M2X", DeviceLicenseIdProvider.formatPretty("nv8k4p9m2x"))
        assertEquals("NV8K4P9M2X", DeviceLicenseIdProvider.normalize("  nv-8k4p 9m2x "))
        assertNull(DeviceLicenseIdProvider.normalize("NV0O1I2L3U"))
        assertNull(DeviceLicenseIdProvider.normalize("SHORT"))
    }
}
