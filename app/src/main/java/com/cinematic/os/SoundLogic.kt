package com.cinematic.os

// Interface sounds: which there are, what the person chose, and when one may be heard. Pure Kotlin, so it can be checked on its own.

enum class FxKind { TOUCH, NAV, MOVE, NOTES, SYSTEM }
/** [file] is the name in every sound set. [weight]: a heavier sound replaces a lighter one that would sound with it. */
enum class Fx(val file: String, val kind: FxKind, val weight: Int, val en: String, val ms: String) {
    TOUCH("touch", FxKind.TOUCH, 0, "Touch", "Sentuh"), SELECT("select", FxKind.TOUCH, 2, "Icon held", "Ikon dipilih"), DOCK("dock", FxKind.TOUCH, 2, "Dock", "Dok"), SLIDE("slide", FxKind.TOUCH, 1, "Slider let go", "Peluncur dilepas"),
    ON("on", FxKind.TOUCH, 2, "Switch on", "Suis hidup"), OFF("off", FxKind.TOUCH, 2, "Switch off", "Suis mati"),
    NAV("nav", FxKind.NAV, 1, "Settings page", "Halaman tetapan"), PAGE("page", FxKind.NAV, 1, "Next page or tab", "Tukar halaman atau tab"), FOLDER_OPEN("folder_open", FxKind.NAV, 3, "Folder opens", "Folder dibuka"), FOLDER_CLOSE("folder_close", FxKind.NAV, 2, "Folder closes", "Folder ditutup"),
    DRAWER_OPEN("drawer_open", FxKind.NAV, 3, "App Library opens", "Pustaka App dibuka"), DRAWER_CLOSE("drawer_close", FxKind.NAV, 2, "App Library closes", "Pustaka App ditutup"), CONTROL_OPEN("control_open", FxKind.NAV, 3, "Control Center opens", "Control Center dibuka"), CONTROL_CLOSE("control_close", FxKind.NAV, 2, "Control Center closes", "Control Center ditutup"),
    DIALOG_OPEN("dialog_open", FxKind.NAV, 3, "Window or menu opens", "Tetingkap atau menu dibuka"), DIALOG_CLOSE("dialog_close", FxKind.NAV, 1, "Window or menu closes", "Tetingkap atau menu ditutup"),
    APP_OPEN("app_open", FxKind.MOVE, 5, "App opens", "App dibuka"), APP_CLOSE("app_close", FxKind.MOVE, 4, "Back from an app", "Kembali dari app"), RECENT_OPEN("recent_open", FxKind.MOVE, 5, "Recent apps open", "App terkini dibuka"), RECENT_CLOSE("recent_close", FxKind.MOVE, 2, "Recent apps close", "App terkini ditutup"),
    NOTES_OPEN("notes_open", FxKind.NOTES, 3, "Notifications open", "Notifikasi dibuka"), NOTES_CLOSE("notes_close", FxKind.NOTES, 2, "Notifications close", "Notifikasi ditutup"), DISMISS("dismiss", FxKind.NOTES, 3, "Swept away", "Dibuang"), NOTIFY("notify", FxKind.NOTES, 4, "New notification", "Notifikasi baharu"),
    SUCCESS("success", FxKind.SYSTEM, 6, "Done", "Berjaya"), ERROR("error", FxKind.SYSTEM, 6, "Not possible", "Ralat"), THEME("theme", FxKind.SYSTEM, 7, "Theme changes", "Tukar tema"), WALLPAPER("wallpaper", FxKind.SYSTEM, 6, "Wallpaper changes", "Tukar kertas dinding"), PLACE("place", FxKind.SYSTEM, 3, "Widget or icon placed", "Widget atau ikon diletak"), PIN("pin", FxKind.SYSTEM, 3, "Added to the dock", "Ditambah ke dok")
}
/** The folders of the four sets, in the order of [Skin]. */
val SOUND_SETS = listOf("original", "oneui", "nothing", "ios")

data class SoundConfig(
    val on: Boolean = true,
    /** In percent. */
    val volume: Int = 60,
    /** The set to use; -1 follows the theme. */
    val set: Int = -1,
    val off: Set<FxKind> = emptySet(),
    /** Loudness of each kind in percent, 100 when it is not in here. */
    val part: Map<FxKind, Int> = emptyMap(),
    /** A tone when a message card appears. The app that sent it usually sounds by itself. */
    val tone: Boolean = false,
    /** While music or a film plays: 0 as always, 1 softer, 2 silent. */
    val media: Int = 1
) {
    fun encode() = listOf("on" to bit(on), "v" to volume, "s" to set, "o" to off.sorted().joinToString("+") { it.name }, "p" to part.toSortedMap().entries.joinToString("+") { "${it.key.name}:${it.value}" }, "t" to bit(tone), "m" to media).joinToString(";") { "${it.first}=${it.second}" }
    fun setFor(skin: Int) = if (set in SOUND_SETS.indices) set else skin.coerceIn(SOUND_SETS.indices)
    /** How loud [fx] is, 0 to 1. Even steps of the slider are even steps for the ear. */
    fun loud(fx: Fx, music: Boolean): Float { if (!on || fx.kind in off || fx == Fx.NOTIFY && !tone || music && media == 2) return 0f; val v = volume / 100f * (part[fx.kind] ?: 100) / 100f; return Math.pow(v.toDouble(), 1.6).toFloat() * if (music && media == 1) .4f else 1f }
    companion object { private fun bit(b: Boolean) = if (b) 1 else 0
        fun decode(text: String): SoundConfig { val v = text.split(";").mapNotNull { p -> p.indexOf('=').takeIf { it > 0 }?.let { p.substring(0, it) to p.substring(it + 1) } }.toMap(); val d = SoundConfig()
            fun kind(n: String) = FxKind.entries.find { it.name == n }
            fun on(k: String, other: Boolean) = when (v[k]) { "1" -> true; "0" -> false; else -> other }
            fun num(k: String, o: Int, r: IntRange) = v[k]?.toIntOrNull()?.coerceIn(r) ?: o
            return SoundConfig(on("on", d.on), num("v", d.volume, 0..100), num("s", d.set, -1..3), v["o"].orEmpty().split("+").mapNotNull(::kind).toSet(), v["p"].orEmpty().split("+").mapNotNull { p -> val k = kind(p.substringBefore(':')); val n = p.substringAfter(':', "").toIntOrNull(); if (k == null || n == null) null else k to n.coerceIn(0, 100) }.toMap(), on("t", d.tone), num("m", d.media, 0..2)) } }
}

/** Lets through what belongs to one action and holds back the rest, so that sounds never pile up. */
class SoundGate {
    private var last: Fx? = null; private var at = -10_000L; private val own = HashMap<Fx, Long>()
    /** Whether [fx] may sound at [now]. */
    fun pass(fx: Fx, now: Long): Boolean {
        if (now - (own[fx] ?: -10_000L) < if (fx.weight == 0) 55 else 120) return false
        val before = last
        // Within a moment of a heavier one a lighter one belongs to the same action
        if (before != null && now - at < 170 && fx.weight < before.weight) return false
        last = fx; at = now; own[fx] = now; return true
    }
}
