package com.nuvio.tv.ui.components

import com.nuvio.tv.R
import com.nuvio.tv.domain.model.AppIconOption
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CrystalSplashAndIconTest {

    private fun mainResRawDir(): File =
        listOf(File("src/main/res/raw"), File("app/src/main/res/raw")).first { it.isDirectory }

    private fun mainJavaRoot(): File =
        listOf(File("src/main/java"), File("app/src/main/java")).first { it.isDirectory }

    @Test
    fun `crystal splash style maps theme attribute values accurately`() {
        assertNull(CrystalSplashStyle.fromAttrValue(0))
        assertEquals(CrystalSplashStyle.PRISM, CrystalSplashStyle.fromAttrValue(1))
        assertEquals(CrystalSplashStyle.GOLD, CrystalSplashStyle.fromAttrValue(2))
        assertEquals(CrystalSplashStyle.GOLD_ECLIPSE, CrystalSplashStyle.fromAttrValue(3))
        assertNull(CrystalSplashStyle.fromAttrValue(99))
    }

    @Test
    fun `crystal splash styles resolve to distinct hardware MP4 video resources`() {
        assertEquals(R.raw.splash_crystal_3d, CrystalSplashStyle.PRISM.videoRes)
        assertEquals(R.raw.splash_crystal_gold_3d, CrystalSplashStyle.GOLD.videoRes)
        assertEquals(R.raw.splash_gold_eclipse, CrystalSplashStyle.GOLD_ECLIPSE.videoRes)
        assertEquals(
            3,
            setOf(
                CrystalSplashStyle.PRISM.videoRes,
                CrystalSplashStyle.GOLD.videoRes,
                CrystalSplashStyle.GOLD_ECLIPSE.videoRes
            ).size
        )
        val rawDir = mainResRawDir()
        listOf(
            "splash.mp4",
            "splash_arctic_blue.mp4",
            "splash_emerald.mp4",
            "splash_rose_gold.mp4",
            "splash_copper.mp4",
            "splash_graphite.mp4",
            "splash_crystal_3d.mp4",
            "splash_crystal_gold_3d.mp4",
            "splash_gold_eclipse.mp4"
        ).forEach { name ->
            assertTrue("Expected hardware MP4 splash asset $name", File(rawDir, name).isFile)
        }
        val staleSplashJsons = rawDir.listFiles()?.filter { it.name.startsWith("splash") && it.name.endsWith(".json") }.orEmpty()
        assertTrue("Expected no legacy Lottie splash JSONs remaining, found $staleSplashJsons", staleSplashJsons.isEmpty())
        val splashSource = File(mainJavaRoot(), "com/nuvio/tv/ui/components/Crystal3DSplashAnimation.kt").readText()
        assertFalse("Splash must not CPU-decode AnimatedImageDrawable", splashSource.contains("AnimatedImageDrawable"))
        assertTrue("Splash must play on isolated SurfaceView", splashSource.contains("setZOrderOnTop(true)"))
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
