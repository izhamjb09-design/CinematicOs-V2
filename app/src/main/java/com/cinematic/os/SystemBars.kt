package com.cinematic.os

import android.content.Context
import android.provider.Settings
import androidx.core.view.WindowInsetsCompat

/** What the tablet does with its bar at the bottom: 0 decides by itself, 1 leaves it, 2 hides it. */
object SystemBars {
    var choice = 0

    /** True when Android's own three buttons are used. Null when the tablet does not say. */
    private fun buttons(c: Context): Boolean? {
        val r = c.contentResolver
        // Huawei keeps its own switch for gestures
        if (runCatching { Settings.Secure.getInt(r, "secure_gesture_navigation", 0) }.getOrDefault(0) == 1) return false
        val mode = runCatching { Settings.Secure.getInt(r, "navigation_mode", -1) }.getOrDefault(-1)
        if (mode >= 0) return mode != 2
        val id = c.resources.getIdentifier("config_navBarInteractionMode", "integer", "android")
        return if (id > 0) runCatching { c.resources.getInteger(id) != 2 }.getOrNull() else null
    }
    /**
     * Android ignores the Back and Home gestures while its bottom bar is hidden: the first swipe only calls the bar up. With gestures that
     * bar is a thin line, so it stays and one swipe is enough. The top bar is hidden in every case.
     */
    fun keepsBottom(c: Context) = when (choice) { 1 -> true; 2 -> false; else -> buttons(c) != true }
    /** Buttons that stay on the screen need room of their own; the gesture line does not. */
    fun needsRoom(c: Context) = keepsBottom(c) && buttons(c) != false
    fun hidden(c: Context) = if (keepsBottom(c)) WindowInsetsCompat.Type.statusBars() else WindowInsetsCompat.Type.systemBars()
}
