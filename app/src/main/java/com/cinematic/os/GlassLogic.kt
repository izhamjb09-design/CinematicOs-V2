package com.cinematic.os

/*
 * CinematicOS liquid glass: one material for the whole launcher in three kinds, the wallpapers and the living background. No Android code, so every rule can
 * be checked on an ordinary computer. Bad or old values are put right while reading.
 */

enum class GlassKind { FROST, CLEAR, TINT }
/** How something comes and goes. */
enum class Pass { DOOR, SLIDE, ZOOM, DROP, FLIP, BLUR, CUBE, STACK }
enum class Shade { THEME, SYSTEM, DARK, LIGHT, TIME }
/** Liquid glass or plain cards. Everything else, functions and places, is the same in both. */
enum class Style { GLASS, CLASSIC }
/** Ground, card and edge of the Classic theme in dark and in light, as RGB. */
class Scheme(private val en: String, private val ms: String, val dark: List<Int>, val light: List<Int>) { val name get() = say(en, ms); fun of(bright: Boolean) = if (bright) light else dark }
val SCHEMES = listOf(Scheme("Graphite", "Grafit", listOf(0x16181C, 0x22252B, 0x363A43), listOf(0xECEDEF, 0xFFFFFF, 0xD3D6DB)), Scheme("Midnight Blue", "Biru malam", listOf(0x0E1526, 0x18233B, 0x2B3A5C), listOf(0xE8EDF6, 0xFFFFFF, 0xCBD6E8)),
    Scheme("Silver", "Perak", listOf(0x24272B, 0x32363C, 0x494E56), listOf(0xE2E5E9, 0xF8F9FA, 0xC5CAD1)), Scheme("Warm Grey", "Kelabu hangat", listOf(0x1C1917, 0x2A2623, 0x413B36), listOf(0xEFEBE6, 0xFDFBF8, 0xD9D1C7)))

/** [front]: the picture has a part of its own that can stand before the clock of the lock screen. */
class Paper(val id: String, private val en: String, private val ms: String, val front: Boolean, val painted: Boolean = true) { val name get() = say(en, ms) }
val PAPERS = listOf(Paper("room", "Bedroom", "Bilik tidur", false, false), Paper("r_kl", "KL at night", "KL waktu malam", false), Paper("r_dusk", "KL at sunset", "KL waktu senja", false), Paper("r_dim", "KL, lights low", "KL, lampu malap", false), Paper("r_cosy", "Bedroom, lights low", "Bilik tidur, lampu malap", false),
    Paper("bridge", "Terengganu bridge", "Jambatan Terengganu", false), Paper("mocha", "Taupe glass", "Kaca taupe", false), Paper("silk", "Silk", "Sutera", true), Paper("ocean", "Lagoon", "Lagun", true), Paper("graphite", "Graphite", "Grafit", true), Paper("rose", "Rose", "Mawar", true),
    Paper("peak", "Snow peak", "Puncak salji", true), Paper("dunes", "Dunes", "Bukit pasir", true), Paper("planet", "Planet", "Planet", true), Paper("forest", "Misty pines", "Pokok berkabus", true), Paper("orbs", "Drops", "Titisan", true),
    Paper("aurora", "Northern lights", "Aurora", true), Paper("moon", "Full moon", "Bulan penuh", true), Paper("palms", "Palms", "Pokok palma", true), Paper("city", "Blue hour", "Bandar senja", true), Paper("retro", "Retro sun", "Matahari retro", true), Paper("bloom", "Bloom", "Kelopak", true),
    Paper("ink", "Ink and gold", "Dakwat emas", false), Paper("contour", "Contours", "Kontur", false), Paper("haze", "Soft haze", "Warna lembut", false),
    Paper("night", "Moonlight", "Malam", false, false), Paper("mist", "Mist", "Kabus", false, false), Paper("theme", "Theme colours", "Warna tema", false, false),
    Paper("oneui", "Blue light", "Cahaya biru", false, false), Paper("dots", "Dot matrix", "Matriks titik", false, false), Paper("liquid", "Liquid colours", "Warna cecair", false, false),
    Paper("one_wave", "Petals", "Kelopak lembut", false, false), Paper("one_dawn", "Dawn", "Fajar", false, false), Paper("one_leaf", "Leaf", "Daun", false, false), Paper("one_night", "Night petals", "Kelopak malam", false, false),
    Paper("not_ring", "Dotted rings", "Gelang titik", false, false), Paper("not_wave", "Dotted wave", "Ombak titik", false, false), Paper("not_line", "Lines", "Garisan", false, false),
    Paper("ios_glow", "Glow", "Cahaya", false, false), Paper("ios_ribbon", "Ribbons", "Reben", false, false), Paper("ios_deep", "Deep water", "Air dalam", false, false),
    Paper("cin_beam", "Projector", "Projektor", false, false), Paper("cin_amber", "Amber", "Ambar", false, false), Paper("cin_slate", "Slate", "Batu", false, false),
    Paper("hill_day", "Hills", "Bukit senja", false, false), Paper("hill_film", "Hills at night", "Bukit malam", false, false), Paper("hill_game", "Violet hills", "Bukit ungu", false, false), Paper("hill_study", "Golden hills", "Bukit emas", false, false), Paper("hill_work", "Blue hills", "Bukit biru", false, false), Paper("hill_fun", "Red hills", "Bukit merah", false, false))
/** The collection of each identity, its own first. */
fun papersOf(skin: Skin): List<Paper> = when (skin) { Skin.ONEUI -> listOf("one_wave", "one_dawn", "one_leaf", "one_night", "oneui"); Skin.NOTHING -> listOf("dots", "not_ring", "not_wave", "not_line"); Skin.IOS -> listOf("liquid", "ios_glow", "ios_ribbon", "ios_deep"); else -> listOf("silk", "mocha", "cin_beam", "cin_amber", "cin_slate", "ink") }.mapNotNull(::paper)
private fun shut(t: String) = t.replace("%", "%25").replace(":", "%3a").replace(",", "%2c").replace("\n", "")
private fun open9(t: String) = t.replace("%2c", ",").replace("%3a", ":").replace("%25", "%")
val HILL_PAPERS get() = PAPERS.filter { it.id.startsWith("hill_") }
/** The bedrooms. They take on the light of the aircond's temperature. */
fun isRoom(id: String) = id == "room" || id.startsWith("r_")
fun paper(id: String) = PAPERS.find { it.id == id }
/** "own:" and an address: a picture of the person. */
fun paperOk(id: String) = id.startsWith("own:") || paper(id) != null

data class GlassLook(val kind: GlassKind = GlassKind.FROST, /** All three in percent */ val blur: Int = 15, val body: Int = 18, val shine: Int = 55, val shade: Shade = Shade.THEME,
    /** Behind the settings, the Control Center and the Apps tab, and behind Home. */ val wall: String = "silk", val home: String = "room",
    /** Light under the finger, 0 still to 2 lively, fading edges */ val touch: Boolean = true, val live: Int = 1, val fade: Boolean = true,
    /** Notifications beside the controls */ val duo: Boolean = true, /** Apps in a row; 0 as many as fit */ val row: Int = 6, /** Height of the app cards in the Movies tab, in dp */ val top: Int = 32,
    val style: Style = Style.GLASS, val scheme: Int = 0, /** How much of the wallpaper comes through, in percent */ val through: Int = 100, val shadow: Int = 40,
    /** Percent of the usual speed of every movement */ val speed: Int = 100, /** Size of the words in percent */ val words: Int = 100, /** An accent colour of the person's own as ARGB, 0 none */ val accent: Int = 0,
    /** Water drop when an app opens; light while it loads: 0 never, 1 heavy apps, 2 all; water over the album for the next song */ val open: Boolean = true, val load: Int = 1, val song: Boolean = true, /** The pictures follow the tilt of the tablet: 0 off, 1 soft, 2 strong */ val tilt: Int = 1,
    /** Ways chosen for tab, settings, control, notes and search */ val ways: Map<String, Pass> = emptyMap(), /** A card for new messages, and how many seconds it stays */ val pop: Boolean = true, val popStay: Int = 5,
    /** The bedroom of this hour; it stands in for [home] and is never written down */ val homeNow: String = "",
    /** Which of the four identities is on, and what was chosen for each of them alone */ val skin: Skin = Skin.ORIGINAL, val skins: Map<String, String> = emptyMap(),
    /** The person's own look while a skin lies over it; never written down */ val base: GlassLook? = null) {
    val bed get() = homeNow.ifEmpty { home }
    fun way(part: String) = ways[part] ?: if (part == "tab") Pass.SLIDE else Pass.DOOR
    fun with(part: String, way: Pass) = copy(ways = ways + (part to way))
    val classic get() = style == Style.CLASSIC
    fun encode(): String = if (base != null) plain().encode() else listOf("kind" to kind.name, "blur" to blur, "body" to body, "shine" to shine, "shade" to shade.name, "wall" to wall, "home" to home, "touch" to bit(touch), "live" to live, "fade" to bit(fade), "duo" to bit(duo), "row" to row, "top" to top, "style" to style.name, "scheme" to scheme, "through" to through, "shadow" to shadow, "speed" to speed, "words" to words, "accent" to accent, "open" to bit(open), "load" to load, "song" to bit(song), "tilt" to tilt, "ways" to ways.entries.joinToString(",") { it.key + ":" + it.value.name }, "pop" to bit(pop), "stay" to popStay, "skin" to skin.id, "skins" to skins.entries.joinToString(",") { it.key + ":" + shut(it.value) }, "frost" to 1).joinToString("\n") { "${it.first}=${it.second}" }
    fun light(theme: Boolean, hour: Int, system: Boolean = false) = when (shade) { Shade.THEME -> theme; Shade.SYSTEM -> system; Shade.DARK -> false; Shade.LIGHT -> true; Shade.TIME -> hour in 7..18 }
    companion object {
        private fun bit(b: Boolean) = if (b) 1 else 0
        fun decode(text: String): GlassLook {
            val v = text.split("\n").mapNotNull { p -> p.indexOf('=').takeIf { it > 0 }?.let { p.substring(0, it) to p.substring(it + 1) } }.toMap(); val d = GlassLook()
            fun num(k: String, other: Int, range: IntRange) = v[k]?.toIntOrNull()?.coerceIn(range) ?: other
            fun on(k: String, other: Boolean) = when (v[k]) { "1" -> true; "0" -> false; else -> other }
            // Looks saved before the frosted glass of version 86 start with it once; the choice is free again after that
            val old = v["frost"] == null
            return GlassLook(if (old) d.kind else GlassKind.entries.find { it.name == v["kind"] } ?: d.kind, if (old) d.blur else num("blur", d.blur, 0..100), if (old) d.body else num("body", d.body, 0..100), if (old) d.shine else num("shine", d.shine, 0..100), Shade.entries.find { it.name == v["shade"] } ?: d.shade, v["wall"]?.takeIf(::paperOk) ?: d.wall, v["home"]?.takeIf(::paperOk) ?: d.home,
                on("touch", d.touch), num("live", d.live, 0..2), on("fade", d.fade), on("duo", d.duo), num("row", d.row, 0..8).let { if (it in 1..4) 5 else it }, num("top", d.top, 22..60), Style.entries.find { it.name == v["style"] } ?: d.style, num("scheme", 0, 0..SCHEMES.lastIndex), num("through", 100, 0..100), num("shadow", d.shadow, 0..100), num("speed", 100, 50..200), num("words", 100, 80..130), v["accent"]?.toIntOrNull() ?: 0, on("open", true), num("load", 1, 0..2), on("song", true), num("tilt", 1, 0..2),
                v["ways"].orEmpty().split(",").mapNotNull { e -> val p = e.split(":"); Pass.entries.find { it.name == p.getOrNull(1) }?.let { p[0] to it } }.toMap(), on("pop", true), num("stay", 5, 3..15), skin = Skin.of(v["skin"]), skins = v["skins"].orEmpty().split(",").mapNotNull { e -> val p = e.split(":"); if (p.size == 2) p[0] to open9(p[1]) else null }.toMap())
        }
    }
}

/** What a pane of glass is made of: three see-through colours from corner to corner as ARGB, how much of the blurred ground shows, and the light on its edge. */
class Pane(val a: Int, val b: Int, val c: Int, val blurred: Boolean, val edge: Float, val shine: Float, /** Colour of the line around it */ val line: Int = 0xFFFFFF)
private fun argb(rgb: Int, o: Float) = ((o.coerceIn(0f, 1f) * 255).toInt() shl 24) or (rgb and 0xFFFFFF)
fun pane(kind: GlassKind, light: Boolean, body: Int, shine: Int, accent: Int, strong: Int, deep: Int): Pane { val f = body / 100f; val s = shine / 100f; val w = 0xFFFFFF
    val (a, b, c) = when (kind) {
        GlassKind.FROST -> if (light) Triple(argb(w, .5f + f * .42f), argb(w, .3f + f * .44f), argb(w, .36f + f * .46f)) else Triple(argb(w, .12f + f * .24f), argb(0x8C98C4, .08f + f * .2f), argb(0x181B30, .1f + f * .42f))
        GlassKind.CLEAR -> if (light) Triple(argb(w, .36f + f * .36f), argb(w, .2f + f * .24f), argb(w, .28f + f * .34f)) else Triple(argb(w, .08f + f * .13f), argb(w, .02f + f * .05f), argb(w, .05f + f * .1f))
        GlassKind.TINT -> if (light) Triple(argb(blend(accent, w, .55f), .4f + f * .45f), argb(blend(accent, w, .4f), .35f + f * .42f), argb(blend(accent, w, .25f), .3f + f * .4f)) else Triple(argb(accent, .2f + f * .3f), argb(strong, .18f + f * .38f), argb(blend(deep, 0x0A0C1C, .45f), .28f + f * .5f)) }
    return Pane(a, b, c, kind != GlassKind.CLEAR, (if (light) .5f else .16f) + s * (if (light) .45f else .34f), s) }
/** Passes and width of the blur over a picture 400 points wide. */
fun blurOf(percent: Int): Int = (2 + percent.coerceIn(0, 100) * 14 / 100)

/** How much of an edge of a scrolling page is faded: nothing at its very beginning and end. [left] is how far it can still go, in pixels. */
fun fadePart(left: Float, zone: Float) = if (zone <= 0f) 0f else (left / (zone * .6f)).coerceIn(0f, 1f)

/** Vertical shift in percent of the clock and what a wallpaper needs so that its front part covers only a little of it are kept in the themes. */

/** Turns gravity into a tilt. The way the tablet is held becomes the middle after a few seconds, and the shaking of a hand is left out. */
class TiltAim { private var bx = Float.NaN; private var by = 0f; private var x = 0f; private var y = 0f
    /** Gravity along the width, the height and the depth of the screen. Null when nothing worth showing changed. */
    fun feel(gx: Float, gy: Float, gz: Float): Pair<Float, Float>? { val g = kotlin.math.sqrt(gx * gx + gy * gy + gz * gz); if (g < 1f) return null
        val ax = Math.toDegrees(kotlin.math.asin((gx / g).coerceIn(-1f, 1f)).toDouble()).toFloat(); val ay = Math.toDegrees(kotlin.math.asin((gy / g).coerceIn(-1f, 1f)).toDouble()).toFloat()
        if (bx.isNaN()) { bx = ax; by = ay }; bx += (ax - bx) * .012f; by += (ay - by) * .012f
        val nx = (-(ax - bx) / 16f).coerceIn(-1f, 1f); val ny = ((ay - by) / 16f).coerceIn(-1f, 1f); if (kotlin.math.abs(nx - x) + kotlin.math.abs(ny - y) < .045f) return null; x = nx; y = ny; return x to y }
}
