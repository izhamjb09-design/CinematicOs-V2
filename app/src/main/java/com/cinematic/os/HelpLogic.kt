package com.cinematic.os

/* The helpers: their choices and the thinking behind them. Pure Kotlin, so that it can be tested on a computer. */

/** [room]: the bedroom follows the time of day. [eco]: the aircond saves once the room is cool. [charge]: percent at which charging is reported, 0 never. [times]: minute of the day for a scene. */
data class HelpConfig(val room: Boolean = true, val daily: Boolean = true, val often: Boolean = true, val groups: Boolean = true, val undo: Boolean = true, val eco: Boolean = false, val charge: Int = 0, val locked: Set<String> = emptySet(), val times: Map<String, Int> = emptyMap()) {
    fun encode() = listOf("room" to b(room), "daily" to b(daily), "often" to b(often), "groups" to b(groups), "undo" to b(undo), "eco" to b(eco), "charge" to charge, "locked" to locked.joinToString(","), "times" to times.entries.joinToString(",") { "${it.key}:${it.value}" }).joinToString("\n") { "${it.first}=${it.second}" }
    private fun b(v: Boolean) = if (v) 1 else 0
    companion object { fun decode(text: String): HelpConfig { val v = text.split("\n").mapNotNull { p -> p.indexOf('=').takeIf { it > 0 }?.let { p.substring(0, it) to p.substring(it + 1) } }.toMap(); val d = HelpConfig(); fun on(k: String, o: Boolean) = when (v[k]) { "1" -> true; "0" -> false; else -> o }
        return HelpConfig(on("room", d.room), on("daily", d.daily), on("often", d.often), on("groups", d.groups), on("undo", d.undo), on("eco", d.eco), v["charge"]?.toIntOrNull()?.takeIf { it in setOf(0, 80, 90, 100) } ?: 0, v["locked"].orEmpty().split(",").filter { it.isNotEmpty() }.toSet(),
            v["times"].orEmpty().split(",").mapNotNull { e -> val p = e.split(":"); p.getOrNull(1)?.toIntOrNull()?.takeIf { it in 0..1439 }?.let { p[0] to it } }.toMap()) } } }

/** The bedroom for a minute of the day: cosy by day, sunset, night, then the lights low until the morning. */
fun roomAt(minute: Int) = when (minute) { in 7 * 60 until 18 * 60 + 30 -> "r_cosy"; in 18 * 60 + 30 until 19 * 60 + 45 -> "r_dusk"; in 19 * 60 + 45 until 22 * 60 + 30 -> "r_kl"; else -> "r_dim" }
/** Minutes until the room changes next. */
fun roomLeft(minute: Int): Int { val n = listOf(7 * 60, 18 * 60 + 30, 19 * 60 + 45, 22 * 60 + 30).firstOrNull { it > minute } ?: (7 * 60 + 1440); return n - minute }

/** Counts of openings per app and hour, kept small. "pkg|hour|count" per line. */
fun oftenAdd(text: String, pkg: String, hour: Int): String { val all = oftenRead(text).toMutableMap(); val k = pkg to hour; all[k] = (all[k] ?: 0) + 1; val halve = all.values.sum() > 1500; return all.mapValues { if (halve) it.value / 2 else it.value }.filterValues { it > 0 }.entries.sortedByDescending { it.value }.take(400).joinToString("\n") { "${it.key.first}|${it.key.second}|${it.value}" } }
private fun oftenRead(text: String) = text.split("\n").mapNotNull { val p = it.split("|"); if (p.size == 3) (p[0] to (p[1].toIntOrNull() ?: return@mapNotNull null)) to (p[2].toIntOrNull() ?: return@mapNotNull null) else null }.toMap()
/** Apps opened most around this hour. An hour beside it counts half. */
fun oftenNow(text: String, hour: Int, limit: Int = 6): List<String> { val sum = HashMap<String, Float>(); oftenRead(text).forEach { (k, n) -> val off = Math.floorMod(k.second - hour, 24).let { minOf(it, 24 - it) }; if (off <= 1) sum[k.first] = (sum[k.first] ?: 0f) + n * if (off == 0) 1f else .5f }; return sum.entries.filter { it.value >= 2f }.sortedByDescending { it.value }.take(limit).map { it.key } }

/** What the search can answer itself. */
sealed class SearchReply { class Degrees(val to: Int) : SearchReply(); class Power(val on: Boolean) : SearchReply(); class Sum(val text: String) : SearchReply(); class Do(val scene: String) : SearchReply() }
fun reply(q: String): SearchReply? { val t = q.trim().lowercase(); if (t.isEmpty()) return null
    Regex("^(?:aircond|ac|suhu|temperature)\\s+(\\d{2})\\s*°?c?$").find(t)?.let { return SearchReply.Degrees(it.groupValues[1].toInt()) }
    Regex("^(?:aircond|ac)\\s+(on|off|hidup|pasang|tutup|mati)$").find(t)?.let { return SearchReply.Power(it.groupValues[1] in setOf("on", "hidup", "pasang")) }
    mapOf("FILM" to listOf("movie night", "malam filem"), "SLEEP" to listOf("sleep", "tidur"), "MORNING" to listOf("morning", "pagi"), "AWAY" to listOf("going out", "keluar")).forEach { (k, names) -> if (t in names) return SearchReply.Do(k) }
    units(t)?.let { return SearchReply.Sum(it) }
    if (t.any { it.isDigit() } && t.any { it in "+-*/x×÷%^" } && t.all { it.isDigit() || it in "+-*/x×÷%^(). ," }) Maths(t.replace('x', '*').replace('×', '*').replace('÷', '/').replace(",", "").replace(" ", "")).run()?.let { return SearchReply.Sum(plain(it)) }
    return null }
private fun plain(v: Double) = if (v == Math.rint(v) && Math.abs(v) < 1e15) v.toLong().toString() else java.math.BigDecimal(v).round(java.math.MathContext(8)).stripTrailingZeros().toPlainString()
private val SIZES = mapOf("mm" to (0 to .001), "cm" to (0 to .01), "m" to (0 to 1.0), "km" to (0 to 1000.0), "in" to (0 to .0254), "inch" to (0 to .0254), "inci" to (0 to .0254), "ft" to (0 to .3048), "kaki" to (0 to .3048), "mi" to (0 to 1609.344), "batu" to (0 to 1609.344), "g" to (1 to .001), "kg" to (1 to 1.0), "lb" to (1 to .45359237), "oz" to (1 to .028349523), "ml" to (2 to .001), "l" to (2 to 1.0), "cup" to (2 to .25), "cawan" to (2 to .25), "mb" to (3 to 1.0), "gb" to (3 to 1024.0), "tb" to (3 to 1048576.0))
private fun units(t: String): String? { val m = Regex("^(-?\\d+(?:[.]\\d+)?)\\s*°?([a-z]+)\\s+(?:to|in|ke|dalam|=)\\s+°?([a-z]+)$").find(t) ?: return null; val v = m.groupValues[1].toDouble(); val a = m.groupValues[2]; val b = m.groupValues[3]
    if (a == "c" && b == "f") return plain(Math.round((v * 9 / 5 + 32) * 100) / 100.0) + " °F"; if (a == "f" && b == "c") return plain(Math.round((v - 32) * 5 / 9 * 100) / 100.0) + " °C"
    val x = SIZES[a] ?: return null; val y = SIZES[b] ?: return null; if (x.first != y.first) return null; return plain(java.math.BigDecimal(v * x.second / y.second).round(java.math.MathContext(6)).toDouble()) + " " + b }
/** Sums with brackets, powers and percent. Null when it is no complete sum. */
private class Maths(val s: String) { var i = 0
    fun run(): Double? = runCatching { val v = add(); if (i != s.length || v.isNaN() || v.isInfinite()) null else v }.getOrNull()
    private fun add(): Double { var v = mul(); while (i < s.length && s[i] in "+-") { val o = s[i++]; val at = i; val r = mul(); val share = s.getOrNull(i - 1) == '%' && s.substring(at, i - 1).all { it.isDigit() || it == '.' }; val w = if (share) v * r else r; v = if (o == '+') v + w else v - w }; return v }
    private fun mul(): Double { var v = pow(); while (i < s.length && s[i] in "*/") { val o = s[i++]; val r = pow(); v = if (o == '*') v * r else v / r }; return v }
    private fun pow(): Double { val v = one(); return if (i < s.length && s[i] == '^') { i++; Math.pow(v, pow()) } else v }
    private fun one(): Double { var v: Double; if (s[i] == '-') { i++; return -one() }; if (s[i] == '(') { i++; v = add(); require(s[i] == ')'); i++ } else { val a = i; while (i < s.length && (s[i].isDigit() || s[i] == '.')) i++; v = s.substring(a, i).toDouble() }; if (i < s.length && s[i] == '%') { i++; v /= 100 }; return v } }

/** Android's own category of an app, in the groups shown above the list. */
fun groupOf(category: Int, game: Boolean, video: Boolean, music: Boolean) = when { video -> "video"; music -> "music"; game || category == 0 -> "game"; category == 1 -> "music"; category == 2 -> "video"; category == 3 -> "photo"; category == 4 -> "social"; category == 5 -> "news"; category == 6 -> "maps"; category == 7 -> "work"; else -> "other" }
