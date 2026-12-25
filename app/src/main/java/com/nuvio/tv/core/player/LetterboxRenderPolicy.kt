package com.nuvio.tv.core.player

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

object PlayerWindowBackdrop {

    private val _transparentRequests = MutableStateFlow(0)
    private val _isTransparentRequested = MutableStateFlow(false)
    val isTransparentRequestedFlow: StateFlow<Boolean> = _isTransparentRequested.asStateFlow()

    val isTransparentRequested: Boolean
        get() = _transparentRequests.value > 0

    fun acquireTransparent() {
        _transparentRequests.update { count ->
            val next = count + 1
            _isTransparentRequested.value = next > 0
            next
        }
    }

    fun releaseTransparent() {
        _transparentRequests.update { count ->
            val next = (count - 1).coerceAtLeast(0)
            _isTransparentRequested.value = next > 0
            next
        }
    }
}
