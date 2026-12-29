package com.nuvio.tv.ui.components

import com.nuvio.tv.R
import com.nuvio.tv.domain.model.AppIconOption
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CrystalSplashAndIconTest {

    @Test
    fun `crystal splash style maps theme attribute values accurately`() {
        assertNull(CrystalSplashStyle.fromAttrValue(0))
        assertEquals(CrystalSplashStyle.PRISM, CrystalSplashStyle.fromAttrValue(1))
        assertEquals(CrystalSplashStyle.GOLD, CrystalSplashStyle.fromAttrValue(2))
        assertEquals(CrystalSplashStyle.GOLD_ECLIPSE, CrystalSplashStyle.fromAttrValue(3))
        assertNull(CrystalSplashStyle.fromAttrValue(99))
    }

    @Test
    fun `crystal splash styles resolve to distinct animated WebP resources`() {
        assertEquals(R.raw.splash_crystal_3d, CrystalSplashStyle.PRISM.animatedWebpRes)
        assertEquals(R.raw.splash_crystal_gold_3d, CrystalSplashStyle.GOLD.animatedWebpRes)
        assertEquals(R.raw.splash_gold_eclipse, CrystalSplashStyle.GOLD_ECLIPSE.animatedWebpRes)
        assertEquals(
            3,
            setOf(
                CrystalSplashStyle.PRISM.animatedWebpRes,
                CrystalSplashStyle.GOLD.animatedWebpRes,
                CrystalSplashStyle.GOLD_ECLIPSE.animatedWebpRes
            ).size
        )
    }

    @Test
    fun `app icon options include crystal, golden crystal, and gold eclipse styles`() {
        val entries = AppIconOption.entries
        assertEquals(9, entries.size)
        assertTrue(entries.contains(AppIconOption.CRYSTAL))
        assertTrue(entries.contains(AppIconOption.CRYSTAL_GOLD))
        assertTrue(entries.contains(AppIconOption.GOLD_ECLIPSE))
        assertEquals("crystal", AppIconOption.CRYSTAL.key)
        assertEquals("crystal_gold", AppIconOption.CRYSTAL_GOLD.key)
        assertEquals("gold_eclipse", AppIconOption.GOLD_ECLIPSE.key)
        assertTrue(AppIconOption.CRYSTAL.requiresDonateUnlock)
        assertTrue(AppIconOption.CRYSTAL_GOLD.requiresDonateUnlock)
        assertTrue(AppIconOption.GOLD_ECLIPSE.requiresDonateUnlock)
        assertTrue(
            listOf(
                AppIconOption.ORIGINAL,
                AppIconOption.ARCTIC_BLUE,
                AppIconOption.EMERALD,
                AppIconOption.ROSE_GOLD,
                AppIconOption.COPPER,
                AppIconOption.GRAPHITE
            ).none { it.requiresDonateUnlock }
        )
    }
}
