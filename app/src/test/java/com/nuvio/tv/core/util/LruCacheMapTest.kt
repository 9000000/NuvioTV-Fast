package com.nuvio.tv.core.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LruCacheMapTest {

    @Test
    fun `evicts least recently used entry once size exceeds maxSize`() {
        val map = lruCacheMap<String, Int>(maxSize = 3)
        map["a"] = 1
        map["b"] = 2
        map["c"] = 3
        // Touch "a" so "b" becomes least recently used
        assertEquals(1, map["a"])
        map["d"] = 4

        assertEquals(3, map.size)
        assertTrue("a" in map)
        assertFalse("b" in map)
        assertTrue("c" in map)
        assertTrue("d" in map)
    }
}
