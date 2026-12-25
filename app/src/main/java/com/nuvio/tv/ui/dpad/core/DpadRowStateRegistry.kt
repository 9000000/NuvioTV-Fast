package com.nuvio.tv.ui.dpad.core

import android.os.Bundle
import android.os.Parcelable
import com.rubensousa.dpadrecyclerview.DpadRecyclerView

/**
 * Per-screen state registry saving and restoring nested horizontal [DpadRecyclerView] scroll
 * states and selected positions keyed by logical row ID across recycling and back-stack pops.
 */
class DpadRowStateRegistry {
    private val layoutStates = LinkedHashMap<String, Parcelable>()
    private val selectedPositions = LinkedHashMap<String, Int>()
    var verticalSelectedPosition: Int = 0
        private set

    fun saveRowState(rowKey: String, recyclerView: DpadRecyclerView) {
        val pos = recyclerView.getSelectedPosition()
        if (pos >= 0) {
            selectedPositions[rowKey] = pos
        }
        recyclerView.layoutManager?.onSaveInstanceState()?.let { state ->
            layoutStates[rowKey] = state
        }
    }

    fun restoreRowState(rowKey: String, recyclerView: DpadRecyclerView, fallbackPosition: Int = 0) {
        val savedState = layoutStates[rowKey]
        if (savedState != null) {
            recyclerView.layoutManager?.onRestoreInstanceState(savedState)
        }
        val savedPos = selectedPositions[rowKey] ?: fallbackPosition
        val count = recyclerView.adapter?.itemCount ?: 0
        if (count > 0) {
            recyclerView.setSelectedPosition(savedPos.coerceIn(0, count - 1))
        }
    }

    fun recordRowPosition(rowKey: String, position: Int) {
        if (position >= 0) {
            selectedPositions[rowKey] = position
        }
    }

    fun getRowPosition(rowKey: String, defaultPosition: Int = 0): Int =
        selectedPositions[rowKey] ?: defaultPosition

    fun recordVerticalPosition(position: Int) {
        if (position >= 0) {
            verticalSelectedPosition = position
        }
    }

    fun clearRow(rowKey: String) {
        selectedPositions.remove(rowKey)
        layoutStates.remove(rowKey)
    }

    fun clearAll() {
        selectedPositions.clear()
        layoutStates.clear()
        verticalSelectedPosition = 0
    }

    fun saveToBundle(outState: Bundle, prefix: String = "dpad_state") {
        outState.putInt("${prefix}_vpos", verticalSelectedPosition)
        val keys = ArrayList(selectedPositions.keys)
        val positions = IntArray(keys.size) { selectedPositions[keys[it]] ?: 0 }
        outState.putStringArrayList("${prefix}_keys", keys)
        outState.putIntArray("${prefix}_pos", positions)
    }

    fun restoreFromBundle(savedInstanceState: Bundle?, prefix: String = "dpad_state") {
        if (savedInstanceState == null) return
        verticalSelectedPosition = savedInstanceState.getInt("${prefix}_vpos", 0)
        val keys = savedInstanceState.getStringArrayList("${prefix}_keys") ?: return
        val positions = savedInstanceState.getIntArray("${prefix}_pos") ?: return
        selectedPositions.clear()
        val count = minOf(keys.size, positions.size)
        for (i in 0 until count) {
            selectedPositions[keys[i]] = positions[i]
        }
    }
}
