package com.cinematic.os

// The six scenes. Pure Kotlin, so it can be checked on its own.

/** [kinds]: groups of apps that come to the front, in this order. [first] keeps what was there before scenes were used. */
enum class Ambience(val id: String, private val en: String, private val ms: String, val icon: String, val wall: String, val hue: Long, val widgets: List<String>, val kinds: List<String>, val speed: Int, /** A light picture: dark words belong on it */ val light: Boolean = false) {
    DAILY("daily", "Daily", "Harian", "home", "hill_day", 0, listOf("analog", "liquid", "week"), emptyList(), 100),
    FILM("film", "Movie", "Filem", "film", "hill_film", 0xFFE0566B, listOf("player", "liquid", "digital"), listOf("video", "music"), 85),
    GAME("game", "Gaming", "Permainan", "game", "hill_game", 0xFFB06BFF, listOf("liquid", "analog", "player"), listOf("game", "music"), 125),
    STUDY("study", "Study", "Belajar", "book", "hill_study", 0xFFE08A3C, listOf("analog", "timer", "plan"), listOf("work", "photo"), 95, true),
    WORK("work", "Productivity", "Produktif", "brush", "hill_work", 0xFF3F7FC4, listOf("digital", "week", "todo"), listOf("work", "social"), 110, true),
    FUN("fun", "Entertainment", "Hiburan", "music", "hill_fun", 0xFFF0608A, listOf("vinyl", "analog", "liquid"), listOf("music", "video", "game"), 100);
    val title get() = say(en, ms)
    companion object { fun of(id: String) = entries.find { it.id == id } ?: DAILY }
}
/** What is on and what the others had: the first line names the scene, the rest is a [Wardrobe]. */
data class Scenes(val now: Ambience = Ambience.DAILY, val kept: String = "") {
    fun encode() = now.id + "\n" + kept
    companion object { fun decode(text: String) = Scenes(Ambience.of(text.substringBefore('\n')), text.substringAfter('\n', "")) }
}

/** Where windows go, as parts of the screen: left, top, width, height. */
enum class Tiling(val parts: List<FloatArray>) {
    HALF(listOf(floatArrayOf(0f, 0f, .5f, 1f), floatArrayOf(.5f, 0f, .5f, 1f))), TWO(listOf(floatArrayOf(0f, 0f, .66f, 1f), floatArrayOf(.66f, 0f, .34f, 1f))),
    THREE(listOf(floatArrayOf(0f, 0f, .3334f, 1f), floatArrayOf(.3333f, 0f, .3334f, 1f), floatArrayOf(.6667f, 0f, .3333f, 1f))), FOUR(listOf(floatArrayOf(0f, 0f, .5f, .5f), floatArrayOf(.5f, 0f, .5f, .5f), floatArrayOf(0f, .5f, .5f, .5f), floatArrayOf(.5f, .5f, .5f, .5f)));
    val title get() = when (this) { HALF -> say("Halves", "Separuh"); TWO -> say("Two thirds", "Dua pertiga"); THREE -> say("Three", "Tiga lajur"); FOUR -> say("Four", "Empat") }
}

/** Which wallpaper of [all] is due. [opened] counts how often the screen was opened. */
fun turned(all: List<String>, now: String, turn: Int, day: Long, hour: Int, opened: Int): String { if (all.isEmpty() || turn == 0) return now; val at = all.indexOf(now).coerceAtLeast(0); return when (turn) { 1 -> all[((day + at) % all.size).toInt()]; 2 -> if (hour in 7..18) now else dark(now, all); else -> all[(at + opened) % all.size] } }
private fun dark(now: String, all: List<String>) = when { now.startsWith("one_") -> "one_night"; now.startsWith("not_") || now == "dots" -> "dots"; now.startsWith("ios_") || now == "liquid" -> "ios_deep"; now.startsWith("hill_") -> "hill_film"; else -> "cin_slate" }
