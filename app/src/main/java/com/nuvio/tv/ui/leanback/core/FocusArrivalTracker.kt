package com.nuvio.tv.ui.leanback.core

import android.os.SystemClock
import android.view.KeyEvent

/**
 * Tracks the direction of the most recent D-pad key press so the Prism glint ring enters
 * from the edge the focus move came from:
 * - `+1` when focus moved right, up, or down (light enters from the left edge)
 * - `-1` when focus moved left (light enters from the right edge)
 * - `0` when no recent directional key press occurred (light starts at the card's own phase)
 *
 * Ported from Nuvio Arc's `FocusArrival`.
 */
object FocusArrivalTracker {
    internal const val RECENT_MS: Long = 400L

    @Volatile
    private var lastSide: Int = 0

    @Volatile
    private var lastAtMs: Long = -RECENT_MS

    fun onKey(event: KeyEvent) {
        if (event.action != KeyEvent.ACTION_DOWN) return
        val side = sideFor(event.keyCode)
        if (side == 0) return
        lastSide = side
        lastAtMs = SystemClock.uptimeMillis()
    }

    fun recent(nowMs: Long = SystemClock.uptimeMillis()): Int =
        if (nowMs - lastAtMs <= RECENT_MS) lastSide else 0

    internal fun sideFor(keyCode: Int): Int = when (keyCode) {
        KeyEvent.KEYCODE_DPAD_RIGHT -> 1
        KeyEvent.KEYCODE_DPAD_LEFT -> -1
        KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN -> 1
        else -> 0
    }
}
