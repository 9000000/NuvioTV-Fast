package com.nuvio.tv.core.device

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DeviceMemoryTierTest {

    @Test
    fun `1_5GB stick is both lowRam and constrained`() {
        assertTrue(DeviceMemoryTier.computeIsLowRam(totalRamMb = 1450L, isLowRamDevice = false))
        assertTrue(DeviceMemoryTier.computeIsConstrained(totalRamMb = 1450L, isLowRamDevice = false))
        assertEquals(3, DeviceMemoryTier.streamFetchConcurrencyFor(isLowRam = true, isConstrained = true))
    }

    @Test
    fun `2GB Mi Box 4 with isLowRamDevice=false is constrained but not lowRam`() {
        // Xiaomi Mi Box 4 reports ~1987 MB totalMem and ro.config.low_ram=false
        assertFalse(DeviceMemoryTier.computeIsLowRam(totalRamMb = 1987L, isLowRamDevice = false))
        assertTrue(DeviceMemoryTier.computeIsConstrained(totalRamMb = 1987L, isLowRamDevice = false))
        assertEquals(6, DeviceMemoryTier.streamFetchConcurrencyFor(isLowRam = false, isConstrained = true))
    }

    @Test
    fun `4GB TV box is neither lowRam nor constrained`() {
        assertFalse(DeviceMemoryTier.computeIsLowRam(totalRamMb = 3800L, isLowRamDevice = false))
        assertFalse(DeviceMemoryTier.computeIsConstrained(totalRamMb = 3800L, isLowRamDevice = false))
        assertEquals(8, DeviceMemoryTier.streamFetchConcurrencyFor(isLowRam = false, isConstrained = false))
    }

    @Test
    fun `ActivityManager isLowRamDevice flag forces both lowRam and constrained`() {
        assertTrue(DeviceMemoryTier.computeIsLowRam(totalRamMb = 4096L, isLowRamDevice = true))
        assertTrue(DeviceMemoryTier.computeIsConstrained(totalRamMb = 4096L, isLowRamDevice = true))
    }
}
