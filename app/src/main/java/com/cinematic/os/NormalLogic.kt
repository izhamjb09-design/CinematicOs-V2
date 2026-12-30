package com.cinematic.os

// The Normal Home: what lies where. Pure Kotlin, so it can be checked on its own.

/** One place on Home: an app, or a folder with apps in it. */
data class HomeSpot(val id: String, val name: String = "", val apps: List<String> = emptyList()) { val folder get() = id.startsWith(FOLDER) }
const val FOLDER = "@f"
/** Two signs of the launcher itself that lie in the dock at first. */
const val TO_CINEMA = "@cinema"
const val TO_SETTINGS = "@settings"

data class NormalConfig(
    val on: Boolean = false,
    /** In reading order; the pages come from the size of the screen, so the order also holds when the tablet is turned. */
    val spots: List<HomeSpot> = emptyList(),
    val dock: List<String> = emptyList(),
    /** Taken off Home; still in the App Library. */
    val off: Set<String> = emptySet(),
    val clock: Boolean = true, val names: Boolean = true,
    /** 0 classic, 1 light, 2 dark, 3 tinted, 4 glass, 5 grey. */
    val style: Int = 0,
    /** Icon size and dock size in percent. */
    val size: Int = 100, val dockSize: Int = 100,
    /** Hello on a start of the launcher. */
    val hello: Boolean = false,
    /** The dock was filled once. */
    val made: Boolean = false,
    /** With a taskbar and a start menu instead of the dock, on a tablet. */
    val desk: Boolean = false
) {
    fun encode() = listOf("on" to bit(on), "s" to spots.joinToString(",") { s -> if (s.folder) (listOf(s.id, s.name) + s.apps).joinToString("|", transform = ::hold) else hold(s.id) }, "d" to dock.joinToString(",", transform = ::hold), "o" to off.sorted().joinToString(",", transform = ::hold),
        "c" to bit(clock), "n" to bit(names), "st" to style, "sz" to size, "ds" to dockSize, "h" to bit(hello), "m" to bit(made), "w" to bit(desk)).joinToString(";") { "${it.first}=${it.second}" }
    companion object {
        private fun bit(b: Boolean) = if (b) 1 else 0
        /** The signs that part the text are written as numbers inside a name. */
        private fun hold(t: String) = buildString { t.forEach { c -> if (c in "%,;|=") append('%').append(c.code.toString(16).padStart(2, '0')) else append(c) } }
        private fun free(t: String) = Regex("%([0-9a-f]{2})").replace(t) { it.groupValues[1].toInt(16).toChar().toString() }
        fun decode(text: String): NormalConfig { val v = text.split(";").mapNotNull { p -> p.indexOf('=').takeIf { it > 0 }?.let { p.substring(0, it) to p.substring(it + 1) } }.toMap(); val d = NormalConfig()
            fun on(k: String, other: Boolean) = when (v[k]) { "1" -> true; "0" -> false; else -> other }
            fun num(k: String, other: Int, r: IntRange) = v[k]?.toIntOrNull()?.coerceIn(r) ?: other
            fun list(k: String) = v[k].orEmpty().split(",").filter { it.isNotEmpty() }
            val spots = list("s").map { row -> val p = row.split("|").map(::free); if (p[0].startsWith(FOLDER)) HomeSpot(p[0], p.getOrElse(1) { "" }, p.drop(2).filter { it.isNotEmpty() }) else HomeSpot(p[0]) }.filter { !it.folder || it.apps.isNotEmpty() }.distinctBy { it.id }
            return NormalConfig(on("on", d.on), spots, list("d").map(::free).distinct(), list("o").map(::free).toSet(), on("c", d.clock), on("n", d.names), num("st", d.style, 0..5), num("sz", d.size, 80..120), num("ds", d.dockSize, 80..115), on("h", d.hello), on("m", d.made), on("w", d.desk)) }
    }

    private val placed get() = spots.flatMap { if (it.folder) it.apps else listOf(it.id) }.toSet() + dock
    /** Every app has a place: those that came since are added at the end. Places of apps that are away for the moment stay kept. */
    fun settled(all: List<String>): NormalConfig { val have = placed + off; val new = all.filter { it !in have }; return if (new.isEmpty()) this else copy(spots = spots + new.map { HomeSpot(it) }) }
    /** Without [id], wherever it lies. A folder that is left with one app gives way to that app, an empty one goes. */
    fun without(id: String): NormalConfig = copy(dock = dock - id, spots = spots.filter { it.id != id }.mapNotNull { s -> if (!s.folder || id !in s.apps) s else (s.apps - id).let { a -> when (a.size) { 0 -> null; 1 -> HomeSpot(a[0]); else -> s.copy(apps = a) } } })
    private fun taken(id: String) = spots.find { it.id == id } ?: HomeSpot(id)
    /** [id] comes to stand before [next], at the end when that is null. */
    fun before(id: String, next: String?): NormalConfig { if (id == next) return this; val s = taken(id); val rest = without(id); val at = rest.spots.indexOfFirst { it.id == next }.let { if (it < 0) rest.spots.size else it }; return rest.copy(spots = rest.spots.toMutableList().also { it.add(at, s) }, off = off - id) }
    /** [id] is put on [target]: into that folder, or together with that app into a new one. */
    fun joined(id: String, target: String, name: String): NormalConfig { val s = taken(id); val t = spots.find { it.id == target }; if (id == target || s.folder || t == null || id.startsWith("@") || target.startsWith("@") && !t.folder) return this
        val key = if (t.folder) t.id else generateSequence(1) { it + 1 }.map { FOLDER + it }.first { k -> spots.none { it.id == k } }
        val rest = without(id); return rest.copy(off = off - id, spots = rest.spots.map { if (it.id == target) HomeSpot(key, if (t.folder) t.name else name, (if (t.folder) it.apps.ifEmpty { listOf(it.id) } else listOf(target)) + id) else it }) }
    /** Into the dock at [at]. A folder stays outside, and a full dock takes nothing more. */
    fun docked(id: String, at: Int): NormalConfig { if (id.startsWith(FOLDER) || id !in dock && dock.size >= DOCK_MOST) return this; val rest = without(id); return rest.copy(dock = rest.dock.toMutableList().also { it.add(at.coerceIn(0, it.size), id) }, off = off - id) }
    /** Taken off Home. The launcher's own signs go out of the dock onto the pages, so that the way to the settings is never lost. */
    fun cleared(id: String): NormalConfig = if (id.startsWith("@") && !id.startsWith(FOLDER)) before(id, null) else if (id.startsWith(FOLDER)) { val f = spots.find { it.id == id }; if (f == null) this else copy(spots = spots.flatMap { s -> if (s.id == id) s.apps.map { HomeSpot(it) } else listOf(s) }) } else without(id).copy(off = off + id)
    fun named(id: String, name: String) = copy(spots = spots.map { if (it.id == id) it.copy(name = name.take(30)) else it })
    /** Inside its folder [id] comes to stand before [next]. */
    fun sorted(folder: String, id: String, next: String?) = copy(spots = spots.map { s -> if (s.id != folder || id !in s.apps || id == next) s else (s.apps - id).toMutableList().let { a -> val at = a.indexOf(next); a.add(if (at < 0) a.size else at, id); s.copy(apps = a) } })
}
const val DOCK_MOST = 12

/** How many icons fit beside and below each other, in dp. */
data class Fit(val cols: Int, val rows: Int) { val count get() = cols * rows }
fun fit(w: Float, h: Float, icon: Float, names: Boolean, /** Room between icons, 1 the usual */ gap: Float = 1f): Fit = Fit((w / (icon + 34f * gap)).toInt().coerceIn(3, 11), (h / (icon + (if (names) 42f else 26f) * (.5f + gap / 2))).toInt().coerceIn(1, 7))
/** The first page holds fewer, because clock and widgets lie there. */
fun <T> paged(list: List<T>, first: Int, more: Int): List<List<T>> = if (list.size <= first) listOf(list) else listOf(list.take(first)) + list.drop(first).chunked(more.coerceAtLeast(1))

/** Where a finger at ([x], [y]) inside a grid points: the place in reading order, and whether it lies on the middle of an icon. */
fun aim(x: Float, y: Float, cw: Float, ch: Float, f: Fit, icon: Float): Pair<Int, Boolean> { val c = (x / cw).toInt().coerceIn(0, f.cols - 1); val r = (y / ch).toInt().coerceIn(0, f.rows - 1)
    val dx = x - (c + .5f) * cw; val dy = y - (r * ch + icon / 2 + 6f); return r * f.cols + c to (kotlin.math.abs(dx) < icon * .36f && kotlin.math.abs(dy) < icon * .42f) }

/** The first letters of a sorted list with the place each begins at. Digits and signs share one. */
fun drawerLetters(names: List<String>): List<Pair<Char, Int>> { val out = ArrayList<Pair<Char, Int>>(); names.forEachIndexed { i, n -> val c = n.trim().firstOrNull()?.uppercaseChar()?.takeIf { it.isLetter() } ?: '#'; if (out.none { it.first == c }) out += c to i }; return out }
/** The identities that have a Normal Home of their own. */
val NORMAL_SKINS = Skin.entries.toSet()
