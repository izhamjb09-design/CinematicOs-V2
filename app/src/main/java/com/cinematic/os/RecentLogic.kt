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
fun goneText(g: Map<String, Long>) = g.entries.sortedByDescending { it.value }.take(40).joinToString(",") { "${it.key}=${it.value}" }
fun goneFrom(t: String) = t.split(",").mapNotNull { p -> p.lastIndexOf('=').takeIf { it > 0 }?.let { i -> p.substring(i + 1).toLongOrNull()?.let { p.substring(0, i) to it } } }.toMap()
