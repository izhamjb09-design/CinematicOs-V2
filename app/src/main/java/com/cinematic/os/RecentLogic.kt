package com.cinematic.os

// Which apps stand in the list of recent apps. Pure Kotlin, so it can be checked on its own.

data class Recent(val pkg: String, /** 0: when it was used is not known */ val last: Long)

/**
 * Newest first. [seen]: apps that came to the front and when, as Android tells with the usage permission. [own]: apps opened from the launcher, newest first, without a time.
 * [gone]: cards swept away and when; an app that was used again after that is back. [can]: apps that have an entry of their own and can be opened.
 */
fun recentApps(seen: List<Pair<String, Long>>, own: List<String>, gone: Map<String, Long>, can: (String) -> Boolean, self: String, most: Int = 14): List<Recent> {
    val last = LinkedHashMap<String, Long>()
    for ((p, t) in seen) if (p != self && can(p)) last[p] = maxOf(last[p] ?: 0L, t)
    val known = last.entries.sortedByDescending { it.value }.map { Recent(it.key, it.value) }
    val rest = own.filter { it !in last && it != self && can(it) }.distinct().map { Recent(it, 0L) }
    return (known + rest).filter { r -> gone[r.pkg].let { it == null || r.last > it } }.take(most)
}
/**
 * Whether a screen that opened is the tablet's own list of recent apps. [shell]: it belongs to the tablet's launcher or its system bar. [taught]: the name that was learned on this tablet, empty if none.
 */
fun isRecents(shell: Boolean, name: String, taught: String) = shell && (name.contains("recents", true) || taught.isNotEmpty() && name == taught)
/** Names of Android's own building blocks stand for many screens, so they cannot be learned. */
fun canTeach(shell: Boolean, name: String) = shell && name.isNotEmpty() && !name.startsWith("android.") && !name.startsWith("androidx.")

/** The card to rest on after a drag from [start] to [now] that ended at [speed], in cards and cards a second. A clear drag always leads to the next card; a speed against the drag is a faulty reading. */
fun restCard(start: Float, now: Float, speed: Float, count: Int): Int { val way = now - start; val go = if (speed * way > 0f) speed else 0f; var aim = Math.round(now + go * .26f); val from = Math.round(start)
    if (aim == from && Math.abs(way) > .15f) aim = from + if (way > 0f) 1 else -1
    return aim.coerceIn(0, (count - 1).coerceAtLeast(0)) }
fun goneText(g: Map<String, Long>) = g.entries.sortedByDescending { it.value }.take(40).joinToString(",") { "${it.key}=${it.value}" }
fun goneFrom(t: String) = t.split(",").mapNotNull { p -> p.lastIndexOf('=').takeIf { it > 0 }?.let { i -> p.substring(i + 1).toLongOrNull()?.let { p.substring(0, i) to it } } }.toMap()
