package com.cinematic.os

/*
 * The four identities of CinematicOS. No Android code, so every rule can be checked on an ordinary computer.
 * A skin only changes how things look. It is laid over the person's own look and never written into it, so going back to the original brings everything back as it was.
 */

enum class Skin(val id: String, val title: String) {
    ORIGINAL("cinematic_original", "CinematicOS Original"), ONEUI("samsung_one_ui_8", "One UI 8"), NOTHING("nothing_os", "Nothing OS"), IOS("ios_27", "iOS 27");
    companion object { fun of(id: String?) = entries.find { it.id == id } ?: ORIGINAL }
}

/** What a skin asks of the glass. */
private fun GlassLook.kept(what: String) = skins[skin.id + "." + what]
/** The look with the clothes of its skin on. [GlassLook.base] keeps the person's own look, which is what is saved. */
fun GlassLook.worn(): GlassLook {
    if (skin == Skin.ORIGINAL || base != null) return this
    val shade = Shade.entries.find { it.name == kept("shade") } ?: Shade.DARK; val mine = kept("wall")?.let { if (it == "own") wall else it }?.takeIf(::paperOk)
    val moves = when (skin) { Skin.ONEUI -> mapOf("settings" to Pass.ZOOM, "control" to Pass.ZOOM, "notes" to Pass.ZOOM); Skin.NOTHING -> mapOf("tab" to Pass.SLIDE, "settings" to Pass.SLIDE, "search" to Pass.SLIDE); else -> mapOf("tab" to Pass.BLUR, "settings" to Pass.ZOOM, "search" to Pass.BLUR) }
    return copy(kind = if (skin == Skin.IOS) GlassKind.CLEAR else GlassKind.FROST, style = Style.GLASS, shade = shade, through = 100, accent = 0, ways = moves + ways, base = this,
        body = if (skin == Skin.IOS) 24 else 60, shine = if (skin == Skin.IOS) 88 else 0, blur = if (skin == Skin.IOS) 34 else 60, shadow = when (skin) { Skin.IOS -> 34; Skin.ONEUI -> 16; else -> 0 },
        live = if (skin == Skin.NOTHING) 0 else live, wall = mine ?: papersOf(skin).first().id)
}
/** Takes the clothes off again. A choice the person made while wearing them is kept: light or dark and the wallpaper for this skin alone, the rest for all. */
fun GlassLook.plain(): GlassLook {
    val b = base ?: return this
    if (skin != b.skin) return b.copy(skin = skin)
    val w = b.worn(); var s = b.skins
    if (shade != w.shade) s = s + (skin.id + ".shade" to shade.name)
    if (wall != w.wall) s = s + (skin.id + ".wall" to wall)
    fun <T> keep(now: T, dressed: T, mine: T) = if (now == dressed) mine else now
    return copy(base = null, skins = s, kind = keep(kind, w.kind, b.kind), style = keep(style, w.style, b.style), shade = b.shade, through = keep(through, w.through, b.through), accent = keep(accent, w.accent, b.accent), ways = if (ways == w.ways) b.ways else b.ways + ways.filter { (k, v) -> w.ways[k] != v },
        body = keep(body, w.body, b.body), shine = keep(shine, w.shine, b.shine), blur = keep(blur, w.blur, b.blur), shadow = keep(shadow, w.shadow, b.shadow), live = keep(live, w.live, b.live), wall = b.wall)
}
/** Light or dark, for the skin that is on or for the launcher's own look. */
fun GlassLook.toned(shade: Shade): GlassLook = if (skin == Skin.ORIGINAL) copy(shade = shade) else plain().let { it.copy(skins = it.skins + (it.skin.id + ".shade" to shade.name)) }

/** Ground, card and lines of a skin as RGB, for dark and light. Null keeps the glass of the launcher. */
fun skinPane(skin: Skin, light: Boolean): Pane? { fun c(rgb: Int, o: Float) = ((o * 255).toInt() shl 24) or rgb
    return when (skin) {
        Skin.ONEUI -> if (light) Pane(c(0xFFFFFF, .88f), c(0xFCFCFE, .86f), c(0xF8F8FB, .88f), true, .2f, 0f) else Pane(c(0x2B2B30, .74f), c(0x242428, .76f), c(0x202024, .78f), true, .05f, 0f)
        Skin.NOTHING -> if (light) Pane(c(0xFFFFFF, .97f), c(0xFFFFFF, .97f), c(0xFFFFFF, .97f), false, .3f, 0f, 0x000000) else Pane(c(0x0E0E0E, .95f), c(0x0E0E0E, .95f), c(0x0E0E0E, .95f), false, .42f, 0f)
        // Clear glass: a little shade under white words, and what lies behind stays sharp
        Skin.IOS -> if (light) Pane(c(0xFFFFFF, .70f), c(0xFFFFFF, .56f), c(0xFFFFFF, .66f), false, .8f, .9f) else Pane(c(0x1A1720, .20f), c(0x16141C, .10f), c(0x16141C, .20f), false, .46f, .88f)
        else -> null } }

/** The doors of a settings page of its own: which page they lead to and what they are called there. */
class SetDoor(val page: String, private val en: String, private val ms: String) { val name get() = say(en, ms) }
class DoorShelf(private val en: String, private val ms: String, val doors: List<SetDoor>) { val name get() = say(en, ms) }
private val OWN = listOf(SetDoor("cc", "Control Center", "Control Center"), SetDoor("island", "Live Island", "Live Island"), SetDoor("climate", "Climate Control", "Kawalan aircond"), SetDoor("media", "Music", "Muzik"), SetDoor("stream", "Movie posters", "Poster filem"))
private val LOOKS9 = listOf(SetDoor("nhome", "Normal or Cinematic Home", "Home Normal atau Cinematic"), SetDoor("ostheme", "OS theme", "Tema OS"), SetDoor("hue", "Theme colour", "Warna tema"), SetDoor("scenes", "Scenes", "Suasana"), SetDoor("zane", "Zane", "Zane"), SetDoor("charge", "Charging animation", "Animasi mengecas"), SetDoor("icons", "Icon Studio", "Studio Ikon"), SetDoor("dock", "Dock", "Dok"), SetDoor("opening", "Opening", "Pembukaan"), SetDoor("appearance", "Appearance", "Penampilan"), SetDoor("motion", "Motion and touch", "Gerakan dan sentuhan"), SetDoor("personal", "Personalization", "Personalisasi"), SetDoor("studio", "Studio", "Studio"))
fun doorsOf(skin: Skin): List<DoorShelf> = when (skin) {
    Skin.ONEUI -> listOf(DoorShelf("", "", listOf(SetDoor("net", "Connections", "Sambungan"), SetDoor("links", "Connected devices", "Peranti bersambung"))),
        DoorShelf("", "", listOf(SetDoor("helpers", "Modes and Routines", "Mod dan Rutin"), SetDoor("audio", "Sounds and vibration", "Bunyi dan getaran"), SetDoor("alerts", "Notifications", "Notifikasi"))),
        DoorShelf("", "", listOf(SetDoor("screen", "Display", "Paparan"), SetDoor("wallpapers", "Wallpaper and style", "Kertas dinding dan gaya"), SetDoor("look", "Home screen", "Skrin Utama"), SetDoor("lockscreen", "Lock screen", "Skrin kunci"))),
        DoorShelf("", "", listOf(SetDoor("programs", "Apps", "Aplikasi"), SetDoor("battery", "Battery", "Bateri"), SetDoor("storage", "Storage", "Storan"), SetDoor("perf", "Performance", "Prestasi"))),
        DoorShelf("", "", listOf(SetDoor("safe", "Privacy", "Privasi"), SetDoor("access", "Accessibility", "Kebolehcapaian"))), DoorShelf("CinematicOS", "CinematicOS", LOOKS9 + OWN), DoorShelf("", "", listOf(SetDoor("system", "General management", "Pengurusan am"), SetDoor("about", "About CinematicOS", "Tentang CinematicOS"))))
    Skin.NOTHING -> listOf(DoorShelf("Network", "Rangkaian", listOf(SetDoor("net", "Connections", "Sambungan"), SetDoor("links", "Connected devices", "Peranti bersambung"))),
        DoorShelf("Device", "Peranti", listOf(SetDoor("screen", "Display", "Paparan"), SetDoor("audio", "Sound", "Bunyi"), SetDoor("alerts", "Notifications", "Notifikasi"), SetDoor("personal", "Personalization", "Personalisasi"), SetDoor("wallpapers", "Wallpaper", "Kertas dinding"), SetDoor("look", "Home screen", "Skrin Utama"), SetDoor("lockscreen", "Lock screen", "Skrin kunci"))),
        DoorShelf("Apps", "Aplikasi", listOf(SetDoor("programs", "Applications", "Aplikasi"), SetDoor("battery", "Battery", "Bateri"), SetDoor("storage", "Storage", "Storan"), SetDoor("perf", "Performance", "Prestasi"))),
        DoorShelf("Safety", "Keselamatan", listOf(SetDoor("safe", "Privacy", "Privasi"), SetDoor("access", "Accessibility", "Kebolehcapaian"))), DoorShelf("CinematicOS", "CinematicOS", LOOKS9.filter { it.page != "personal" } + SetDoor("helpers", "Smart helpers", "Pembantu pintar") + OWN), DoorShelf("System", "Sistem", listOf(SetDoor("system", "System", "Sistem"), SetDoor("about", "About CinematicOS", "Tentang CinematicOS"))))
    else -> listOf(DoorShelf("", "", listOf(SetDoor("net", "Connectivity", "Sambungan"), SetDoor("links", "Connected devices", "Peranti bersambung"))),
        DoorShelf("", "", listOf(SetDoor("alerts", "Notifications", "Notifikasi"), SetDoor("audio", "Sounds and haptics", "Bunyi dan haptik"), SetDoor("helpers", "Focus and scenes", "Fokus dan scene"))),
        DoorShelf("", "", listOf(SetDoor("system", "General", "Umum"), SetDoor("access", "Accessibility", "Kebolehcapaian"), SetDoor("screen", "Display", "Paparan"), SetDoor("wallpapers", "Wallpaper", "Kertas dinding"), SetDoor("look", "Home screen", "Skrin Utama"), SetDoor("lockscreen", "Lock screen", "Skrin kunci"))),
        DoorShelf("", "", listOf(SetDoor("programs", "Applications", "Aplikasi"), SetDoor("battery", "Battery", "Bateri"), SetDoor("storage", "Storage", "Storan"), SetDoor("perf", "Performance", "Prestasi"), SetDoor("safe", "Privacy", "Privasi"))), DoorShelf("CinematicOS", "CinematicOS", LOOKS9 + OWN), DoorShelf("", "", listOf(SetDoor("about", "About CinematicOS", "Tentang CinematicOS"))))
}

/** When the opening plays. */
data class OpenConfig(val boot: Boolean = true, val lock: Boolean = true, val sound: Boolean = true, val minutes: Int = 5, /** Files of the person's own instead of the built-in sounds */ val own: String = "", val ownBack: String = "",
    /** Loudness in percent of what the tablet plays media with */ val loud: Int = 80, /** The round arrow waits for a press before the opening and before the greeting */ val tap: Boolean = true) {
    fun encode() = listOf("boot" to (if (boot) 1 else 0), "lock" to (if (lock) 1 else 0), "sound" to (if (sound) 1 else 0), "min" to minutes, "own" to own, "back" to ownBack, "loud" to loud, "arrow" to (if (tap) 1 else 0)).joinToString("\n") { "${it.first}=${it.second}" }
    companion object { fun decode(text: String): OpenConfig { val v = text.split("\n").mapNotNull { p -> p.indexOf('=').takeIf { it > 0 }?.let { p.substring(0, it) to p.substring(it + 1) } }.toMap(); fun on(k: String) = v[k] != "0"
        return OpenConfig(on("boot"), on("lock"), on("sound"), v["min"]?.toIntOrNull()?.takeIf { it in listOf(1, 5, 10, 30) } ?: 5, v["own"].orEmpty(), v["back"].orEmpty(), v["loud"]?.toIntOrNull()?.coerceIn(0, 100) ?: 80, v["arrow"] != "0") } } }

/** Curves of the opening, the same as in the approved film. */
object Curve {
    fun part(t: Float, a: Float, b: Float) = ((t - a) / (b - a)).coerceIn(0f, 1f)
    fun inOut(x: Float): Float { val c = x.coerceIn(0f, 1f); return if (c < .5f) 4 * c * c * c else 1f - (-2 * c + 2).let { it * it * it } / 2 }
    fun out(x: Float): Float { val c = 1f - x.coerceIn(0f, 1f); return 1f - c * c * c * c }
    fun mix(a: Float, b: Float, k: Float) = a + (b - a) * k
    /** Runs past its goal and settles there. */
    fun spring(x: Float, damp: Float = .62f, speed: Float = 10f): Float { if (x <= 0f) return 0f; val q = kotlin.math.sqrt(1f - damp * damp); return 1f - kotlin.math.exp(-damp * speed * x) * (kotlin.math.cos(q * speed * x) + damp / q * kotlin.math.sin(q * speed * x)) }
    /** Seconds from the press to the end of the long opening, and from the swipe to the end of the short one. */
    const val LONG = 7.6f; const val SHORT = 2.05f
}
