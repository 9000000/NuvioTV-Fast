package com.nuvio.tv.ui.components

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FastSidebarPolicyTest {

    private fun mainJavaRoot(): File =
        listOf(File("src/main/java"), File("app/src/main/java")).first { it.isDirectory }

    @Test
    fun `modern and legacy sidebar panels use zero-recomposition drawBehind without Card or per-item animations`() {
        val root = mainJavaRoot()
        val modernPanel = File(root, "com/nuvio/tv/ModernSidebarBlurPanel.kt").readText()
        val mainActivity = File(root, "com/nuvio/tv/MainActivity.kt").readText()

        assertFalse("ModernSidebarBlurPanel must not wrap items in tv.material3.Card", modernPanel.contains("Card("))
        assertFalse("ModernSidebarBlurPanel must not animate colors per focus step", modernPanel.contains("animateColorAsState("))
        assertFalse("ModernSidebarBlurPanel must not animate scale per focus step", modernPanel.contains("animateFloatAsState("))
        assertFalse("ModernSidebarBlurPanel must not use offscreen compositing per item", modernPanel.contains("CompositingStrategy.Offscreen"))
        assertTrue("ModernSidebarBlurPanel must render focus in drawBehind", modernPanel.contains(".drawBehind {"))
        assertTrue("ModernSidebarBlurPanel must support vertical scrolling for small viewports", modernPanel.contains("verticalScroll("))
        assertFalse("ModernSidebarBlurPanel must not apply negative vertical offset that clips top item inside verticalScroll", modernPanel.contains(".offset(y = (-12).dp)"))
        assertTrue("ModernSidebarBlurPanel must preserve ProfileAvatarCircle avatar URL", modernPanel.contains("avatarImageUrl = profileAvatarImageUrl"))

        assertFalse("MainActivity must not wrap LegacySidebarButton in tv.material3.Card", mainActivity.contains("Card("))
        assertFalse("MainActivity must not use animateColorAsState in sidebar items", mainActivity.contains("animateColorAsState("))
        assertFalse("MainActivity must not use animateDpAsState layout animations in LegacySidebarScaffold", mainActivity.contains("animateDpAsState("))
        assertFalse("LegacySidebarScaffold must not use overlapping offset(y = 28.dp) under header", mainActivity.contains(".offset(y = 28.dp)"))
        assertTrue("MainActivity must render LegacySidebarButton focus in drawBehind", mainActivity.contains(".drawBehind {"))
    }

    @Test
    fun `sidebar scaffolds share single unified Compose focus tree with state isolation and 0ms close`() {
        val root = mainJavaRoot()
        val mainActivity = File(root, "com/nuvio/tv/MainActivity.kt").readText()
        val fastUiConfig = File(root, "com/nuvio/tv/ui/fast/FastUiConfig.kt").readText()
        val layoutPrefs = File(root, "com/nuvio/tv/data/local/LayoutPreferenceDataStore.kt").readText()

        assertFalse("MainActivity must not delegate to hybrid FastNativeSidebarScaffold", mainActivity.contains("FastNativeSidebarScaffold("))
        assertFalse("FastNativeSidebarScaffold must be removed", File(root, "com/nuvio/tv/FastNativeSidebarScaffold.kt").exists())
        assertFalse("NativeSidebarView must be removed", File(root, "com/nuvio/tv/ui/components/NativeSidebarView.kt").exists())
        assertTrue("FastUiConfig.useNativeSidebar must default to false", fastUiConfig.contains("useNativeSidebar: Boolean = false"))
        assertTrue("LayoutPreferenceDataStore.modernSidebarEnabled must default to true", layoutPrefs.contains("prefs[legacyModernSidebarEnabledKey] ?: true"))

        assertFalse("Sidebar close must not stall on artificial delay(95L)", mainActivity.contains("delay(95L)"))
        assertTrue("ModernSidebarScaffold must isolate overlay state in ModernSidebarOverlayHost", mainActivity.contains("private fun ModernSidebarOverlayHost("))
        assertTrue("ModernSidebarScaffold must isolate pill state in CollapsedSidebarPillHost", mainActivity.contains("private fun CollapsedSidebarPillHost("))
        assertTrue("Content container must preserve focus across all root screens via focusRestorer", mainActivity.contains(".focusRestorer()"))
        assertTrue("Modern and Legacy scaffolds must both provide LocalOpenSidebar", mainActivity.split("LocalOpenSidebar provides").size >= 3)
        assertTrue("Modern and Legacy scaffolds must both pass discoverIsRoot to NuvioNavHost", mainActivity.split("discoverIsRoot = Screen.Discover.route in rootRoutes").size >= 3)
    }

    @Test
    fun `collapsed pill, legacy blur snapshot, and LiveTV inset avoid layout jank and main-thread stalls`() {
        val root = mainJavaRoot()
        val mainActivity = File(root, "com/nuvio/tv/MainActivity.kt").readText()
        val legacyBlur = File(root, "com/nuvio/tv/ui/components/LegacySidebarBlurSnapshot.kt").readText()
        val customNavGraph = File(root, "com/nuvio/tv/ui/navigation/CustomNavGraph.kt").readText()

        assertFalse("CollapsedSidebarPill must not run expandHorizontally AnimatedVisibility during Home scroll", mainActivity.contains("expandHorizontally("))
        assertFalse("CollapsedSidebarPill must not run live hazeEffect blur while scrolling Home", mainActivity.contains("Modifier.hazeEffect("))
        assertFalse("ModernSidebarOverlayHost must not hide panel with awaitingLegacyBlurSnapshot", mainActivity.contains("awaitingLegacyBlurSnapshot"))
        assertFalse("LegacySidebarBlurSnapshot must not call synchronous decorView.draw on Main Thread", legacyBlur.contains("decorView.draw("))
        assertTrue("CustomNavGraph must apply LocalRootContentInset to LiveTv root route", customNavGraph.contains("LocalRootContentInset.current"))
    }
}
