package com.cinematic.os

// Pure Kotlin (no Android types), so the session accounting can be tested on its own.
enum class Kind { RESUME, PAUSE, ALL_OFF }

data class UsageEvent(val pkg: String, val screen: String, val time: Long, val kind: Kind)

data class AppUsage(val total: Long, val opens: Int, val lastUsed: Long, val perDay: List<Long>)

/** dayStarts holds the start time of each day shown, oldest first. Time before the first is ignored. */
fun summarize(events: List<UsageEvent>, dayStarts: List<Long>, now: Long): Map<String, AppUsage> {
    val visible = HashMap<String, MutableSet<String>>()
    val since = HashMap<String, Long>()
    val perDay = HashMap<String, LongArray>()
    val opens = HashMap<String, Int>()
    val last = HashMap<String, Long>()
    val lastEnd = HashMap<String, Long>()

    fun close(pkg: String, end: Long) {
        val start = since.remove(pkg) ?: return
        lastEnd[pkg] = end
        if (end <= dayStarts.first()) return
        val days = perDay.getOrPut(pkg) { LongArray(dayStarts.size) }
        for (i in dayStarts.indices) {
            val dayEnd = dayStarts.getOrNull(i + 1) ?: now
            val overlap = minOf(end, dayEnd) - maxOf(start, dayStarts[i])
            if (overlap > 0) days[i] += overlap
        }
        last[pkg] = end
    }

    for (e in events) {
        when (e.kind) {
            Kind.RESUME -> {
                visible.getOrPut(e.pkg) { HashSet() }.add(e.screen)
                if (e.pkg !in since) {
                    since[e.pkg] = e.time
                    // Moving between two screens of one app is not a new opening
                    val previous = lastEnd[e.pkg]
                    if (e.time >= dayStarts.first() && (previous == null || e.time - previous > 2000)) {
                        opens[e.pkg] = (opens[e.pkg] ?: 0) + 1
                    }
                }
            }
            Kind.PAUSE -> {
                val screens = visible[e.pkg] ?: continue
                screens.remove(e.screen)
                if (screens.isEmpty()) close(e.pkg, e.time)
            }
            Kind.ALL_OFF -> {
                since.keys.toList().forEach { close(it, e.time) }
                visible.clear()
            }
        }
    }
    since.keys.toList().forEach { close(it, now) }
    return perDay.mapValues { (pkg, days) -> AppUsage(days.sum(), opens[pkg] ?: 0, last.getValue(pkg), days.toList()) }
}

fun formatDuration(ms: Long): String {
    val minutes = ms / 60000
    return if (minutes >= 60) "${minutes / 60}h ${minutes % 60}m" else if (minutes > 0) "${minutes}m" else "<1m"
}

fun formatBytes(bytes: Long): String = when {
    bytes >= 1_000_000_000L -> String.format("%.1f GB", bytes / 1e9)
    bytes >= 1_000_000L -> String.format("%.1f MB", bytes / 1e6)
    bytes >= 1_000L -> String.format("%.0f KB", bytes / 1e3)
    else -> "$bytes B"
}
