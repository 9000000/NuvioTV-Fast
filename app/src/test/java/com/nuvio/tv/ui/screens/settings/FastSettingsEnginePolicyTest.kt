package com.nuvio.tv.ui.screens.settings

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FastSettingsEnginePolicyTest {

    private fun mainJavaRoot(): File =
        listOf(File("src/main/java"), File("app/src/main/java")).first { it.isDirectory }

    @Test
    fun `settings screen uses single unified focus tree without AnimatedContent or Horizon glide animations`() {
        val root = mainJavaRoot()
        val settingsScreen = File(root, "com/nuvio/tv/ui/screens/settings/SettingsScreen.kt").readText()

        assertFalse("SettingsScreen must not delegate to dual-tree FastSettingsScreen", settingsScreen.contains("FastSettingsScreen("))
        assertFalse("SettingsScreen must not import nativeengine", settingsScreen.contains("settings.nativeengine"))
        assertFalse("SettingsScreen must not run double-composition AnimatedContent on tab switch", settingsScreen.contains("AnimatedContent("))
        assertFalse("Horizon top bar must not run 5 simultaneous animateFloatAsState pill glides", settingsScreen.contains("animateFloatAsState("))
        assertTrue("Focus handoff delay must be 0ms", settingsScreen.contains("SETTINGS_DETAIL_FOCUS_DELAY_MS = 0L"))
        assertTrue("Tab settle debounce must wait 550ms before loading detail pane", settingsScreen.contains("SETTINGS_TAB_FOCUS_SELECT_DELAY_MS = 550L"))
        assertFalse("Rail focus must not bypass 550ms settle delay via lastRailFocusChangeMs", settingsScreen.contains("lastRailFocusChangeMs"))
        assertTrue("BackHandler must reset allowDetailAutofocus", settingsScreen.contains("detailHasFocus = false") && settingsScreen.contains("allowDetailAutofocus = false"))
        assertTrue("ExtensionsSettingsContent must receive live allowDetailAutofocus", settingsScreen.contains("autoFocusEnabled = allowDetailAutofocus"))

        for (category in SettingsCategory.entries) {
            assertTrue(
                "contentFocusRequesters must include SettingsCategory.${category.name}",
                settingsScreen.contains("SettingsCategory.${category.name} to FocusRequester()")
            )
        }
    }

    @Test
    fun `settings components and choice dialogs use lightweight drawBehind without native hybrid AndroidView`() {
        val root = mainJavaRoot()
        val designSystem = File(root, "com/nuvio/tv/ui/screens/settings/SettingsDesignSystem.kt").readText()
        val sectionComponents = File(root, "com/nuvio/tv/ui/screens/settings/SettingsSectionComponents.kt").readText()
        val scrollIndicators = File(root, "com/nuvio/tv/ui/screens/settings/SettingsScrollIndicators.kt").readText()

        assertFalse("Choice dialogs must not embed AndroidView FastSettingsNativeChoiceList", designSystem.contains("FastSettingsNativeChoiceList"))
        assertFalse("Choice dialogs must not use notifyDataSetChanged", designSystem.contains("notifyDataSetChanged"))
        assertTrue("SettingsDialogOptionRow must preserve option titleFontFamily preview", designSystem.contains("titleFontFamily = option.titleFontFamily"))
        assertTrue("SettingsActionRow must pass focus state to leading icon", designSystem.contains("focused = focusState.value"))
        assertTrue("SettingsDesignSystem must use drawBehind focus rendering", designSystem.contains(".drawBehind {"))
        assertTrue("SettingsResetButton must use drawBehind focus rendering", sectionComponents.contains(".drawBehind {"))
        assertTrue("SettingsScrollIndicators must use derivedStateOf", scrollIndicators.contains("derivedStateOf"))
        assertTrue("SettingsScrollIndicators must use graphicsLayer alpha", scrollIndicators.contains("graphicsLayer"))
        assertFalse("SettingsScrollIndicators must not use AnimatedVisibility", scrollIndicators.contains("AnimatedVisibility"))
    }

    @Test
    fun `debug and extensions screens preserve deterministic focus restoration`() {
        val root = mainJavaRoot()
        val debugScreen = File(root, "com/nuvio/tv/ui/screens/settings/DebugSettingsScreen.kt").readText()
        val extensionsScreen = File(root, "com/nuvio/tv/ui/screens/settings/fork/ExtensionsSettingsContent.kt").readText()

        assertTrue("DebugSettingsContent must accept initialFocusRequester", debugScreen.contains("initialFocusRequester: FocusRequester? = null"))
        assertTrue("ExtensionsSettingsContent must hoist hubListState across sub-section navigation", extensionsScreen.contains("val hubListState = rememberLazyListState()"))
        assertTrue("ExtensionsSettingsContent must restore focus via requestFocusAfterFrames", extensionsScreen.contains("target.requestFocusAfterFrames()"))
    }
}
