package com.cinematic.os

// Entries of the person's own beside the apps (pairs, links, pages of the settings) and the workspaces. Pure Kotlin, so it can be checked on its own.

enum class EntryKind { PAIR, LINK, PAGE }
/** [a] and [b]: two apps; or an address; or the name of a settings page. */
data class Entry(val id: String, val kind: EntryKind, val name: String, val a: String, val b: String = "") { val key get() = OWN_ENTRY + id }
const val OWN_ENTRY = "own:"
fun entriesOf(text: String): List<Entry> = text.split("\n").mapNotNull { l -> val p = l.split("\t").map(Kit::free); val k = EntryKind.entries.find { it.name == p.getOrNull(1) }; if (p.size < 5 || k == null || p[0].isEmpty() || p[3].isEmpty() || k == EntryKind.PAIR && (p[4].isEmpty() || p[3] == p[4])) null else Entry(p[0], k, p[2], p[3], p[4]) }.distinctBy { it.id }
fun entriesText(list: List<Entry>) = list.joinToString("\n") { e -> listOf(e.id, e.kind.name, e.name, e.a, e.b).joinToString("\t", transform = Kit::hold) }
fun List<Entry>.next(): String = generateSequence(1) { it + 1 }.map { "e$it" }.first { id -> none { it.id == id } }
/** A web address as a person writes it. Anything else than http and https is refused. */
fun webAddress(typed: String): String? { val t = typed.trim(); if (t.isEmpty() || t.any { it.isWhitespace() }) return null; val full = if (t.contains("://")) t else "https://$t"; val host = full.substringAfter("://").substringBefore('/').substringBefore('?').substringAfterLast('@').substringBefore(':')
    return full.takeIf { (it.startsWith("https://", true) || it.startsWith("http://", true)) && '.' in host && !host.startsWith(".") && !host.endsWith(".") } }

/** Several arrangements of the Normal Home and its dock. The one that is on is kept where it always was; the others wait here. */
data class Works(val now: String = "", val rest: Map<String, String> = emptyMap()) {
    val names get() = (listOf(now) + rest.keys)
    fun encode() = (listOf(Kit.hold(now)) + rest.entries.map { Kit.hold(it.key) + "\t" + Kit.hold(it.value) }).joinToString("\n")
    /** Goes to [name] and gives back what is to be shown there; [held] is the arrangement so far. What Home it is, stays. */
    fun to(name: String, held: NormalConfig): Pair<Works, NormalConfig> { if (name == now) return this to held; val got = NormalConfig.decode(rest[name].orEmpty()); return Works(name, rest - name + (now to held.encode())) to got.copy(on = held.on, desk = held.desk, hello = held.hello) }
    fun plus(name: String) = if (name.isBlank() || name in names || names.size >= 8) this else copy(rest = rest + (name.trim().take(24) to ""))
    fun minus(name: String) = copy(rest = rest - name)
    companion object { fun decode(text: String): Works { val l = text.split("\n"); return Works(Kit.free(l[0]), l.drop(1).mapNotNull { r -> val p = r.split("\t"); if (p.size == 2) Kit.free(p[0]) to Kit.free(p[1]) else null }.toMap()) } }
}

/** One wave on the ground: how far a point [r] dp from the finger is moved outwards, [t] seconds after the press. Nothing at its rim and at its end, so no edge shows. */
fun rippleShift(r: Float, t: Float, reach: Float, strong: Float): Float { if (t <= 0f || t >= RIPPLE_LIFE || r >= reach || r < 0f) return 0f; val front = reach * .92f * (1f - (1f - t / RIPPLE_LIFE).let { it * it }); val d = r - front; val width = reach * .20f
    val ring = kotlin.math.exp(-(d / width) * (d / width)); val end = (1f - t / RIPPLE_LIFE).let { it * (2f - it) }; val rim = 1f - (r / reach).let { it * it * it * it }; val middle = (r / 18f).coerceAtMost(1f); return kotlin.math.sin(d / width * 2.6f) * ring * end * rim * middle * 11f * strong }
const val RIPPLE_LIFE = .95f
/** How strong each identity takes it, in percent. */
fun rippleOf(skin: Skin) = when (skin) { Skin.IOS -> 100; Skin.ONEUI -> 60; Skin.NOTHING -> 40; else -> 80 }
/** How much an icon of the dock grows, [d] icons away from the finger. */
fun magnified(d: Float) = 1f + .30f * kotlin.math.exp(-d * d * .9f)
