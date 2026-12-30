package com.cinematic.os

import kotlin.math.abs

/*
 * CinematicOS Liquid System: the settings behind the panels, the look and the gestures. No Android code, so every rule can be checked
 * on an ordinary computer. Bad or old values are put right while reading, never later.
 */

enum class Moving { FULL, LIGHT, REDUCED, OFF }

data class SysConfig(
    /** 0 follows the theme, otherwise a colour of [ACCENTS]. */
    val accent: Int = 0,
    /** Corner size, density and size of everything, in percent. 100 is the look the launcher always had. */
    val radius: Int = 100, val space: Int = 100, val zoom: Int = 100,
    val motion: Moving = Moving.FULL,
    /** How far the picture behind glass is blurred: 0 off, 1 light, 2 medium, 3 strong. */
    val blur: Int = 2,
    /** Swipes from the top edge: 0 off, 1 firm, 2 normal, 3 light. */
    val edge: Int = 2, val edgeKeys: Boolean = false,
    val group: Boolean = true,
    /** Notification text: 0 shown, 1 hidden when its app calls it private, 2 always hidden until pressed. */
    val hide: Int = 0,
    val past: Boolean = true, val shadeMedia: Boolean = true, val muted: Set<String> = emptySet(),
    val haptic: Boolean = false, val coverGlow: Boolean = true,
    /** How the chosen tab is shown: 0 icons, 1 glass, 2 large words, 3 neon. */
    val tabs: Int = 1,
    /** The tablet's bar at the bottom: 0 automatic, 1 stays, 2 hidden. */
    val foot: Int = 0,
    /** Look of the control bar in the Music tab, 0 to 7. */
    val player: Int = 8,
    /** The recent apps of CinematicOS come up instead of the tablet's own. */
    val recents: Boolean = true,
    /** Swipes from the top edge open the panels of CinematicOS over other apps as well. */
    val away: Boolean = true
) {
    fun encode() = listOf("accent" to accent, "radius" to radius, "space" to space, "zoom" to zoom, "motion" to motion.name, "blur" to blur, "edge" to edge, "keys" to bit(edgeKeys),
        "group" to bit(group), "hide" to hide, "past" to bit(past), "media" to bit(shadeMedia), "muted" to muted.sorted().joinToString(","), "haptic" to bit(haptic), "glow" to bit(coverGlow), "tab" to tabs, "foot" to foot, "bar" to player, "rec" to bit(recents), "away" to bit(away)).joinToString(";") { "${it.first}=${it.second}" }

    companion object {
        private fun bit(b: Boolean) = if (b) 1 else 0
        fun decode(text: String): SysConfig {
            val v = text.split(";").mapNotNull { p -> p.indexOf('=').takeIf { it > 0 }?.let { p.substring(0, it) to p.substring(it + 1) } }.toMap()
            val d = SysConfig()
            fun num(k: String, other: Int, range: IntRange) = v[k]?.toIntOrNull()?.coerceIn(range) ?: other
            fun on(k: String, other: Boolean) = when (v[k]) { "1" -> true; "0" -> false; else -> other }
            return SysConfig(num("accent", d.accent, 0..ACCENTS.size), num("radius", d.radius, 50..150), num("space", d.space, 80..125), num("zoom", d.zoom, 85..120),
                Moving.entries.find { it.name == v["motion"] } ?: d.motion, num("blur", d.blur, 0..3), num("edge", d.edge, 0..3), on("keys", d.edgeKeys), on("group", d.group), num("hide", d.hide, 0..2),
                on("past", d.past), on("media", d.shadeMedia), v["muted"].orEmpty().split(",").filter { it.isNotEmpty() }.toSet(), on("haptic", d.haptic), on("glow", d.coverGlow), num("tab", d.tabs, 0..3), num("foot", d.foot, 0..2), (v["bar"]?.toIntOrNull()?.takeIf { it in 0..8 } ?: v["player"]?.toIntOrNull()?.takeIf { it in 1..7 } ?: d.player), on("rec", d.recents), on("away", d.away))
        }
    }
}

/** Quiet accents that stay readable on dark glass. */
val ACCENTS = listOf(0xFF8AB4F8, 0xFF6FB6E8, 0xFF7FC8B8, 0xFF9CC98A, 0xFFE3C07A, 0xFFE8A17F, 0xFFE59AA6, 0xFFB9A6EE, 0xFFC4CBD6)

// ---- Swipes from the top edge ----

enum class Side { LEFT, RIGHT }

/** One rule for every place that watches the top edge, so they never disagree. All lengths in dp. */
object EdgeRule {
    /** From here on, as a part of the width, a swipe belongs to the right panel. One UI keeps the right third for its Quick Panel. */
    var split = .5f
    /** Where the last swipe began, as a part of the width: a floating panel opens there. */
    var at = 0f
    /** Height of the strip in which a swipe has to begin. */
    fun band(level: Int) = when (level) { 0 -> 0f; 1 -> 24f; 3 -> 52f; else -> 40f }
    /** How far down the finger has to go. */
    fun reach(level: Int) = when (level) { 1 -> 72f; 3 -> 28f; else -> 44f }
    /** From here on the panel stands under the finger. */
    fun start(level: Int) = when (level) { 1 -> 26f; 3 -> 9f; else -> 14f }
    /** How much more down than sideways. */
    private fun steep(level: Int) = when (level) { 1 -> 2f; 3 -> 1f; else -> 1.25f }

    /** Null while it is not, or will never be, a swipe that opens a panel. */
    fun side(level: Int, startX: Float, startY: Float, dx: Float, dy: Float, width: Float, fingers: Int = 1, far: Float = reach(level)): Side? = when {
        level == 0 || fingers != 1 || width <= 0f -> null
        startY > band(level) || dy < far || dy < abs(dx) * steep(level) -> null
        startX < width * split -> Side.LEFT.also { at = startX / width }
        else -> Side.RIGHT
    }
}

// ---- Notifications in groups ----

/** Same app together, the group with the newest message first. Off: every message on its own. */
fun <T> grouped(all: List<T>, on: Boolean, app: (T) -> String, key: (T) -> String, time: (T) -> Long): List<Pair<String, List<T>>> {
    val sorted = all.sortedByDescending(time)
    return if (on) sorted.groupBy(app).toList() else sorted.map { key(it) to listOf(it) }
}

/** [visibility] as Android gives it: 1 public, 0 private, -1 secret. A locked tablet hides everything that is not public. */
fun textHidden(choice: Int, visibility: Int, locked: Boolean) = when { locked -> visibility != 1; choice == 2 -> true; choice == 1 -> visibility == -1 || visibility == 0; else -> false }
