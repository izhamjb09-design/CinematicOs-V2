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
    /** Widgets of the Normal Home; null until they are changed here. */ val widgets: String? = null
) {
    fun with(pkg: String, value: String?) = copy(own = if (value == null) own - pkg else own + (pkg to value))
    fun encode(): String = listOf("p" to pack, "t" to tint, "f" to form, "s" to size, "g" to gap, "n" to bit(names), "w" to word, "c" to bit(clock), "ds" to dockSize, "dg" to dockGap, "dr" to dockRound, "db" to dockBody, "dl" to bit(dockBlur), "di" to side, "dm" to most, "b" to bit(badges), "gr" to bit(grow), "sk" to bit(stack), "gc" to cols, "rw" to rows, "rp" to ripple,
        "o" to own.entries.joinToString("|") { hold(it.key) + ">" + hold(it.value) }).let { l -> if (widgets == null) l else l + ("wd" to widgets) }.joinToString("\t") { (k, v) -> k + "=" + if (k == "o") v.toString() else hold(v.toString()) }
    companion object {
        private fun bit(b: Boolean) = if (b) 1 else 0
        internal fun hold(t: String) = buildString { t.forEach { c -> if (c in "%\t\n|>=") append('%').append(c.code.toString(16).padStart(2, '0')) else append(c) } }
        internal fun free(t: String) = Regex("%([0-9a-f]{2})").replace(t) { it.groupValues[1].toInt(16).toChar().toString() }
        /** How an identity begins. */
        fun first(skin: Skin) = if (skin == Skin.ONEUI) Kit(most = 12) else Kit()
        fun decode(text: String, skin: Skin): Kit { val d = first(skin); val v = text.split("\t").mapNotNull { p -> p.indexOf('=').takeIf { it > 0 }?.let { p.substring(0, it) to p.substring(it + 1) } }.toMap()
            fun num(k: String, other: Int, r: IntRange) = v[k]?.toIntOrNull()?.coerceIn(r) ?: other
            fun on(k: String, other: Boolean) = when (v[k]) { "1" -> true; "0" -> false; else -> other }
            return Kit(v["p"]?.let(::free)?.ifEmpty { null } ?: d.pack, num("t", d.tint, 0..5), num("f", d.form, -1..3), num("s", d.size, 70..130), num("g", d.gap, 60..160), on("n", d.names), num("w", d.word, 80..130), on("c", d.clock), num("ds", d.dockSize, 70..120), num("dg", d.dockGap, 50..180), num("dr", d.dockRound, -1..100), num("db", d.dockBody, -1..100), on("dl", d.dockBlur), num("di", d.side, 0..2), num("dm", d.most, 4..DOCK_MOST),
                v["o"].orEmpty().split("|").mapNotNull { e -> val p = e.split(">"); if (p.size == 2) free(p[0]) to free(p[1]) else null }.toMap(), on("b", d.badges), on("gr", d.grow), on("sk", d.stack), num("gc", d.cols, 0..12), num("rw", d.rows, 0..8), num("rp", d.ripple, -1..150), v["wd"]?.let(::free)) }
    }
}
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
