package com.nuvio.tv.ui.screens.detail

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DetailEpisodeReturnFocusPolicyTest {

    @Test
    fun `people tabs cannot steal focus while episode restore is pending`() {
        assertFalse(
            shouldAllowPeopleTabsFocus(
                initialHeroFocusRequested = true,
                pendingRestoreType = RestoreTarget.EPISODE
            )
        )
    }

    @Test
    fun `people tabs are blocked during any pending restore or before initial hero focus`() {
        assertFalse(
            shouldAllowPeopleTabsFocus(
                initialHeroFocusRequested = false,
                pendingRestoreType = null
            )
        )
        RestoreTarget.entries.forEach { target ->
            assertFalse(
                "People tabs should stay non-focusable during restore target $target",
                shouldAllowPeopleTabsFocus(
                    initialHeroFocusRequested = true,
                    pendingRestoreType = target
                )
            )
        }
    }

    @Test
    fun `people tabs are focusable during normal navigation`() {
        assertTrue(
            shouldAllowPeopleTabsFocus(
                initialHeroFocusRequested = true,
                pendingRestoreType = null
            )
        )
    }

    @Test
    fun `transient hero focus does not clear active episode restore`() {
        assertFalse(
            shouldHeroFocusClearPendingRestore(
                pendingRestoreType = RestoreTarget.EPISODE,
                restoreOnNextResume = true,
                restoreFocusToken = 0
            )
        )
        assertFalse(
            shouldHeroFocusClearPendingRestore(
                pendingRestoreType = RestoreTarget.EPISODE,
                restoreOnNextResume = false,
                restoreFocusToken = 1
            )
        )
        assertFalse(
            shouldHeroFocusClearPendingRestore(
                pendingRestoreType = RestoreTarget.HERO,
                restoreOnNextResume = false,
                restoreFocusToken = 0
            )
        )
        assertTrue(
            shouldHeroFocusClearPendingRestore(
                pendingRestoreType = RestoreTarget.EPISODE,
                restoreOnNextResume = false,
                restoreFocusToken = 0
            )
        )
        assertTrue(
            shouldHeroFocusClearPendingRestore(
                pendingRestoreType = RestoreTarget.CAST_MEMBER,
                restoreOnNextResume = false,
                restoreFocusToken = 0
            )
        )
        assertFalse(
            shouldHeroFocusClearPendingRestore(
                pendingRestoreType = RestoreTarget.EPISODE,
                restoreOnNextResume = false,
                restoreFocusToken = 0,
                hasPendingEpisodeFocusLock = true
            )
        )
    }

    @Test
    fun `people tabs and cast section stay blocked while episode return or season edge lock is active`() {
        assertFalse(
            shouldAllowPeopleTabsFocus(
                initialHeroFocusRequested = true,
                pendingRestoreType = null,
                hasPendingEpisodeFocusLock = true
            )
        )
        assertTrue(
            shouldBlockSecondarySectionRestore(
                initialHeroFocusRequested = true,
                pendingRestoreType = null,
                sectionTarget = RestoreTarget.CAST_MEMBER,
                hasPendingEpisodeFocusLock = true
            )
        )
        assertTrue(
            shouldBlockSecondarySectionRestore(
                initialHeroFocusRequested = true,
                pendingRestoreType = RestoreTarget.EPISODE,
                sectionTarget = RestoreTarget.CAST_MEMBER,
                hasPendingEpisodeFocusLock = true
            )
        )
        assertFalse(
            shouldBlockSecondarySectionRestore(
                initialHeroFocusRequested = true,
                pendingRestoreType = null,
                sectionTarget = RestoreTarget.CAST_MEMBER,
                hasPendingEpisodeFocusLock = false
            )
        )
        assertFalse(
            shouldBlockSecondarySectionRestore(
                initialHeroFocusRequested = true,
                pendingRestoreType = RestoreTarget.CAST_MEMBER,
                sectionTarget = RestoreTarget.CAST_MEMBER,
                hasPendingEpisodeFocusLock = false
            )
        )
    }

    @Test
    fun `episode restore scrolls episodes row into view only when seasons exist and row is offscreen`() {
        assertTrue(
            shouldScrollToEpisodesRowForRestore(
                hasEpisodesRowVisible = false,
                hasSeasons = true
            )
        )
        assertFalse(
            shouldScrollToEpisodesRowForRestore(
                hasEpisodesRowVisible = true,
                hasSeasons = true
            )
        )
        assertFalse(
            shouldScrollToEpisodesRowForRestore(
                hasEpisodesRowVisible = false,
                hasSeasons = false
            )
        )
    }
}
