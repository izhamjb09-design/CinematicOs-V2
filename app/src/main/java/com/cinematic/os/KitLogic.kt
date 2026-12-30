package com.cinematic.os

// What each of the four identities keeps for itself: icons, dock and widgets of the Normal Home. Pure Kotlin, so it can be checked on its own.

data class Kit(
    /** "theme": the collection of the identity; "own": the apps' icons untouched; otherwise the package of an icon pack. */
    val pack: String = THEME_PACK,
    /** 0 classic, 1 light, 2 dark, 3 tinted, 4 glass, 5 grey. */ val tint: Int = 0,
    /** -1 as the identity has it, 0 circle, 1 squircle, 2 rounded, 3 square. */ val form: Int = -1,
    /** All in percent. */ val size: Int = 100, val gap: Int = 100, val names: Boolean = true, val word: Int = 100,
    val clock: Boolean = true,
    val dockSize: Int = 100, val dockGap: Int = 100, /** Percent; -1 as the identity has it */ val dockRound: Int = -1, val dockBody: Int = -1, val dockBlur: Boolean = true,
    /** 0 below, 1 left, 2 right; the sides only on a wide screen. */ val side: Int = 0, val most: Int = 8,
    /** Icons of single apps: "sign:name", "file:name", "pack:package/name" or "own". */ val own: Map<String, String> = emptyMap(),
    /** Numbers of new messages on icons; icons of the dock grow under a sliding finger; all widgets in one place to swipe through. */ val badges: Boolean = true, val grow: Boolean = true, val stack: Boolean = false,
    /** Columns and rows of the grid, 0 as many as fit. */ val cols: Int = 0, val rows: Int = 0,
    /** Waves in the wallpaper in percent, -1 as the identity has it. */ val ripple: Int = -1,
    /** Widgets of the Normal Home; null until they are changed here. */ val widgets: String? = null,
    /** Signs of the bar at the top: thickness 1 to 5, size in percent, which ones, and the number of the battery: 0 none, 1 as the identity has it, 2 beside. */
    val signWeight: Int = 3, val signSize: Int = 100, val marks: Int = MARK_SIM or MARK_BLUE, val percent: Int = 1,
    /** Thickness of the clock, -1 as the identity has it, and its size in percent. */ val clockWeight: Int = -1, val clockSize: Int = 100,
    /** The person's own colour for this identity as ARGB, 0 none, and how much of it lies on cards and panels, in percent. */ val hue: Int = 0, val cards: Int = 0,
    /** Colours of the player: -1 as the identity has it, 0 the theme, 1 the cover, 2 [songHue]. */ val song: Int = -1, val songHue: Int = 0xFFF06A9B.toInt(),
    /** Light over the wallpaper; when it changes by itself: 0 never, 1 each day, 2 day and night, 3 each time the screen is opened; the clock behind the hills. */ val mood: Int = 0, val turn: Int = 0, val far: Boolean = false, val depth: Int = 60
) {
    /** Which colours the player takes: 0 the theme, 1 the cover, 2 its own. */
    fun song(skin: Skin) = if (song >= 0) song else if (skin == Skin.ORIGINAL || skin == Skin.IOS) 1 else 0
    fun has(mark: Int) = marks and mark != 0
    fun weight(skin: Skin) = if (clockWeight > 0) clockWeight else when (skin) { Skin.ORIGINAL -> 300; Skin.NOTHING -> 900; else -> 600 }
    fun with(pkg: String, value: String?) = copy(own = if (value == null) own - pkg else own + (pkg to value))
    fun encode(): String = listOf("p" to pack, "t" to tint, "f" to form, "s" to size, "g" to gap, "n" to bit(names), "w" to word, "c" to bit(clock), "ds" to dockSize, "dg" to dockGap, "dr" to dockRound, "db" to dockBody, "dl" to bit(dockBlur), "di" to side, "dm" to most, "b" to bit(badges), "gr" to bit(grow), "sk" to bit(stack), "gc" to cols, "rw" to rows, "rp" to ripple, "sw" to signWeight, "ss" to signSize, "sm" to marks, "sp" to percent, "cw" to clockWeight, "cs" to clockSize, "hu" to hue, "ca" to cards, "sg" to song, "sh" to songHue, "mo" to mood, "tu" to turn, "fc" to bit(far), "dp" to depth,
        "o" to own.entries.joinToString("|") { hold(it.key) + ">" + hold(it.value) }).let { l -> if (widgets == null) l else l + ("wd" to widgets) }.joinToString("\t") { (k, v) -> k + "=" + if (k == "o") v.toString() else hold(v.toString()) }
    companion object {
        private fun bit(b: Boolean) = if (b) 1 else 0
        internal fun hold(t: String) = buildString { t.forEach { c -> if (c in "%\t\n|>=") append('%').append(c.code.toString(16).padStart(2, '0')) else append(c) } }
        internal fun free(t: String) = Regex("%([0-9a-f]{2})").replace(t) { it.groupValues[1].toInt(16).toChar().toString() }
        /** How an identity begins. */
        fun first(skin: Skin) = when (skin) { Skin.ONEUI -> Kit(most = 12, marks = MARK_SIM or MARK_BLUE or MARK_MUTE); Skin.NOTHING -> Kit(marks = MARK_SIM or MARK_BLUE or MARK_SPEED); Skin.IOS -> Kit(marks = MARK_SIM); else -> Kit() }
        fun decode(text: String, skin: Skin): Kit { val d = first(skin); val v = text.split("\t").mapNotNull { p -> p.indexOf('=').takeIf { it > 0 }?.let { p.substring(0, it) to p.substring(it + 1) } }.toMap()
            fun num(k: String, other: Int, r: IntRange) = v[k]?.toIntOrNull()?.coerceIn(r) ?: other
            fun on(k: String, other: Boolean) = when (v[k]) { "1" -> true; "0" -> false; else -> other }
            return Kit(v["p"]?.let(::free)?.ifEmpty { null } ?: d.pack, num("t", d.tint, 0..5), num("f", d.form, -1..3), num("s", d.size, 70..130), num("g", d.gap, 60..160), on("n", d.names), num("w", d.word, 80..130), on("c", d.clock), num("ds", d.dockSize, 70..120), num("dg", d.dockGap, 50..180), num("dr", d.dockRound, -1..100), num("db", d.dockBody, -1..100), on("dl", d.dockBlur), num("di", d.side, 0..2), num("dm", d.most, 4..DOCK_MOST),
                v["o"].orEmpty().split("|").mapNotNull { e -> val p = e.split(">"); if (p.size == 2) free(p[0]) to free(p[1]) else null }.toMap(), on("b", d.badges), on("gr", d.grow), on("sk", d.stack), num("gc", d.cols, 0..12), num("rw", d.rows, 0..8), num("rp", d.ripple, -1..150), v["wd"]?.let(::free), num("sw", d.signWeight, 1..5), num("ss", d.signSize, 80..140), num("sm", d.marks, 0..15), num("sp", d.percent, 0..2), num("cw", d.clockWeight, -1..900), num("cs", d.clockSize, 70..120), v["hu"]?.toIntOrNull() ?: 0, num("ca", 0, 0..70), num("sg", -1, -1..2), v["sh"]?.toIntOrNull() ?: d.songHue, num("mo", 0, 0..5), num("tu", 0, 0..3), on("fc", d.far), num("dp", d.depth, 0..100)) }
    }
}
const val MARK_SIM = 1; const val MARK_BLUE = 2; const val MARK_SPEED = 4; const val MARK_MUTE = 8
/** A speed on two lines, as "3.53" above "KB/s". */
fun speedText(perSecond: Long): String { val k = perSecond / 1024f; val (v, u) = if (k < 1000f) k to "KB/s" else k / 1024f to "MB/s"; return String.format(java.util.Locale.ENGLISH, if (v < 10f) "%.2f" else if (v < 100f) "%.1f" else "%.0f", v) + "\n" + u }
const val THEME_PACK = "theme"
const val OWN_ICONS = "own"

/** The kits of all identities in one text, one line for each. */
object Kits {
    private fun lines(text: String) = text.split("\n").mapNotNull { l -> l.indexOf(' ').takeIf { it > 0 }?.let { l.substring(0, it) to l.substring(it + 1) } }.toMap()
    /** The kit of [skin]. Before it has one, what was chosen for every Normal Home up to version 98 counts. */
    fun of(text: String, skin: Skin, old: NormalConfig = NormalConfig()): Kit = lines(text)[skin.id]?.let { Kit.decode(it, skin) } ?: Kit.first(skin).copy(tint = old.style, size = old.size, names = old.names, dockSize = old.dockSize, clock = old.clock)
    fun put(text: String, skin: Skin, kit: Kit): String = (lines(text) + (skin.id to kit.encode())).entries.joinToString("\n") { it.key + " " + it.value }
    fun drop(text: String, skin: Skin): String = (lines(text) - skin.id).entries.joinToString("\n") { it.key + " " + it.value }
}
/** The identity without anything the person chose for it alone. */
fun GlassLook.fresh(which: Skin?): GlassLook { val p = plain(); return p.copy(skins = if (which == null) emptyMap() else p.skins.filterKeys { !it.startsWith(which.id + ".") }) }

/** The kind of a basic app of the system, for the signs of the four collections. Null for all others: they keep their own official sign. */
fun signOf(pkg: String): String? { val p = pkg.lowercase(); if (listOf("com.android.", "com.huawei.", "com.hihonor.", "com.google.android.deskclock", "com.google.android.calculator", "com.google.android.contacts", "com.google.android.dialer", "com.sec.android.").none { p.startsWith(it) } && p != "android") return null
    return SIGN_WORDS.firstOrNull { (_, words) -> words.any { w -> if (w.startsWith("=")) p == w.drop(1) else p.contains(w) } }?.first }
private val SIGN_WORDS: List<Pair<String, List<String>>> = listOf("settings" to listOf("=com.android.settings"), "shield" to listOf("systemmanager", "securitycenter"), "phone" to listOf("dialer", "=com.android.phone", "telephone"), "contact" to listOf("contacts"), "chat" to listOf(".mms", "messaging", ".message"), "mail" to listOf("email", ".mail"), "calendar" to listOf("calendar"), "clock" to listOf("deskclock", "clock"), "calc" to listOf("calculator"), "camera" to listOf("camera"), "gallery" to listOf("gallery", "photos"),
    "folder" to listOf("filemanager", "hidisk", "documentsui", "myfiles"), "note" to listOf("notepad", "notes", ".memo"), "mic" to listOf("soundrecorder", "voicenote"), "record" to listOf("screenrecorder"), "weather" to listOf("weather"), "globe" to listOf("browser", "webview"), "compass" to listOf("compass"), "torch" to listOf("flashlight"), "scan" to listOf("scanner"), "heart" to listOf("health"), "bulb" to listOf(".tips"), "bag" to listOf("appmarket"), "map" to listOf("maps", "petalmaps"), "book" to listOf("hwread", ".books", "reader"), "music" to listOf("mediacenter", ".music"), "video" to listOf("himovie", "videoplayer", ".video"), "search" to listOf("quicksearchbox", "hisearch", "globalsearch"), "mirror" to listOf("mirror"), "theme" to listOf("thememanager", ".theme"))

/** The grid as the person wants it, as far as icons of [icon] dp still find room. */
fun Kit.grid(natural: Fit, w: Float, h: Float, icon: Float): Fit = Fit(if (cols == 0) natural.cols else cols.coerceIn(1, maxOf(1, (w / (icon + 8f)).toInt())), if (rows == 0) natural.rows else rows.coerceIn(1, maxOf(1, (h / (icon + if (names) 28f else 10f)).toInt())))

/**
 * What is laid out for one identity: the places of apps, folders and dock, the widgets, the workspaces and the lock screen. When another identity is put on, everything is
 * laid by under the name of the old one and what the new one had comes back. The first time it begins with the same apps in the same places.
 */
object Wardrobe {
    fun read(text: String): Map<String, String> = text.split("\n").mapNotNull { l -> l.indexOf(' ').takeIf { it > 0 }?.let { l.substring(0, it) to Kit.free(l.substring(it + 1)) } }.toMap()
    fun write(m: Map<String, String>) = m.entries.joinToString("\n") { it.key + " " + Kit.hold(it.value) }
    /** [now]: name and text of each thing that is on. Returns what is kept and what is on afterwards; a missing name was never laid out for [to]. */
    fun change(kept: String, was: String, to: String, now: Map<String, String>): Pair<String, Map<String, String>> { val all = read(kept) + now.map { (k, v) -> "$was.$k" to v }; return write(all) to now.keys.mapNotNull { k -> all["$to.$k"]?.let { k to it } }.toMap() }
}

/** The charging ring. [mode]: 0 the colour of the theme, 1 [one], 2 from [one] to [two]. [wait] and [stay] in seconds, the others in percent and degrees. */
data class ChargeLook(val on: Boolean = true, val mode: Int = 0, val one: Int = 0xFF4F7DF9.toInt(), val two: Int = 0xFF9A62F2.toInt(), val dir: Int = 135, val glow: Int = 45, val thick: Int = 52, val speed: Int = 100, val wait: Int = 3, val stay: Int = 5) {
    fun encode() = listOf(if (on) 1 else 0, mode, one, two, dir, glow, thick, speed, wait, stay).joinToString(",")
    companion object { fun decode(text: String): ChargeLook { val v = text.split(",").map { it.toIntOrNull() }; val d = ChargeLook(); if (v.size < 10 || v.any { it == null }) return d; fun n(i: Int, r: IntRange) = v[i]!!.coerceIn(r)
        return ChargeLook(v[0] != 0, n(1, 0..2), v[2]!!, v[3]!!, n(4, 0..360), n(5, 0..100), n(6, 10..100), n(7, 50..180), n(8, 0..8), n(9, 2..15)) } }
}
/** The surface of a heavy liquid: a slope and one wave that swing like springs. [weight] 0 light, 1 a little heavy, 2 thick. */
class Slosh { var slope = 0f; private var pace = 0f; var wave = 0f; private var rise = 0f; /** The liquid behind follows late. */ var late = 0f
    fun push(v: Float) { pace = (pace + v).coerceIn(-3f, 3f) }
    fun step(dt: Float, aim: Float, weight: Int) { val w = listOf(6.4f, 3.5f, 2.2f)[weight]; val z = listOf(.10f, .27f, .55f)[weight]; val ac = -w * w * (slope - aim) - 2 * z * w * pace; pace += ac * dt; slope = (slope + pace * dt).coerceIn(-.6f, .6f)
        rise += (-w * w * 3 * wave - 4 * z * w * rise + ac * .10f) * dt; wave = (wave + rise * dt).coerceIn(-.12f, .12f); late += (slope - late) * minOf(1f, dt * w * .6f) }
    fun calm(aim: Float) = kotlin.math.abs(pace) < .004f && kotlin.math.abs(rise) < .003f && kotlin.math.abs(slope - aim) < .004f
}
