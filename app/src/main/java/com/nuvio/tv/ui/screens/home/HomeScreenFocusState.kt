package com.nuvio.tv.ui.screens.home

data class HomeScreenFocusState(
    val verticalScrollIndex: Int = 0,
    val verticalScrollOffset: Int = 0,
    val focusedRowKey: String? = null,
    val focusedItemKeyByRow: Map<String, String> = emptyMap(),
    val focusedRowIndex: Int = 0,
    val focusedItemIndex: Int = 0,
    val catalogRowScrollStates: Map<String, Int> = emptyMap(),
    val catalogRowScrollAnchors: Map<String, String> = emptyMap(),
    val focusedItemKey: String? = null,
    val hasSavedFocus: Boolean = false
)
