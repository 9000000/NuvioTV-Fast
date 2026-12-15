package com.nuvio.tv.ui.screens.search

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SearchFieldValueTest {

    @Test
    fun `clampTextFieldValue clamps out-of-bounds selection and composition into empty text`() {
        val stale = TextFieldValue(
            text = "",
            selection = TextRange(2, 5),
            composition = TextRange(1, 3)
        )

        val clamped = clampTextFieldValue(stale)

        assertEquals(TextRange(0, 0), clamped.selection)
        assertNull(clamped.composition)
    }

    @Test
    fun `reconcileSearchFieldValue resets cursor to end when query changes externally`() {
        val previous = TextFieldValue(text = "ab", selection = TextRange(2))

        val cleared = reconcileSearchFieldValue(previous, query = "")
        assertEquals("", cleared.text)
        assertEquals(TextRange(0, 0), cleared.selection)

        val voice = reconcileSearchFieldValue(previous, query = "dune")
        assertEquals("dune", voice.text)
        assertEquals(TextRange(4, 4), voice.selection)
    }

    @Test
    fun `reconcileSearchFieldValue keeps valid in-text cursor when query matches`() {
        val editing = TextFieldValue(text = "matrix", selection = TextRange(2, 4))

        val reconciled = reconcileSearchFieldValue(editing, query = "matrix")

        assertEquals(editing, reconciled)
    }
}
