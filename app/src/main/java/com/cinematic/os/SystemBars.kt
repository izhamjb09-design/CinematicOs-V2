package com.cinematic.os

import android.content.Context
import android.provider.Settings
import androidx.core.view.WindowInsetsCompat

/** What the tablet does with its bar at the bottom: 0 decides by itself, 1 leaves it, 2 hides it. */
object SystemBars {
    var choice = 0

    /** Height of the bar the tablet really draws, in dp. Three buttons need about 48, the gesture line a third of that. Negative while unknown. */
    var bar = -1f
    /** True when the tablet's own three buttons are used. Null when it does not say. */
    private fun buttons(c: Context): Boolean? {
        val r = c.contentResolver
        // Huawei keeps switches of its own for gestures
        if (runCatching { Settings.Secure.getInt(r, "secure_gesture_navigation", 0) }.getOrDefault(0) == 1) return false
        if (runCatching { Settings.Global.getInt(r, "navigationbar_is_min", 0) }.getOrDefault(0) == 1) return false
        if (runCatching { Settings.Secure.getInt(r, "navigation_mode", -1) }.getOrDefault(-1) == 2) return false
        // Not every tablet fills those in, so the bar itself has the last word
        if (bar >= 0f) return bar >= 36f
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
