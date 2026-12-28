package com.cinematic.os

/* Where everything stands in the two panels that follow the finger, and how a pull becomes a step. Pure Kotlin, all lengths in dp. */

/** A place and a size. */
data class Spot(val x: Float, val y: Float, val w: Float, val h: Float) { fun to(o: Spot, k: Float) = Spot(x + (o.x - x) * k, y + (o.y - y) * k, w + (o.w - w) * k, h + (o.h - h) * k) }
/** [small] is the place in the compact panel, null for what only the expanded one has. */
class Seat(val small: Spot?, val large: Spot)
class SheetPlan(val seats: Map<String, Seat>, val smallTall: Float, val largeTall: Float) {
    /** The place at [q], 0 compact to 1 expanded. A part of the expanded panel only stays inside the width of that moment. */
    fun at(id: String, q: Float): Spot? { val s = seats[id] ?: return null; val b = s.large; if (s.small != null) return s.small.to(b, q); val k = wide(q) / LARGE; return Spot(b.x * k, b.y - 46f * (1f - q), b.w * (if (b.w > 100f) k else 1f), b.h) }
    fun tall(q: Float) = smallTall + (largeTall - smallTall) * q
    companion object { const val SMALL = 378f; const val LARGE = 574f; fun wide(q: Float) = SMALL + (LARGE - SMALL) * q }
}
const val KEY_TOP = 354f; const val KEY_STEP = 98f; const val KEY_ROW = 102f; const val KEY_ROUND = 68f
/** [first]: extra room for a hint above everything. */
fun sheetPlan(keys: List<String>, edit: Boolean): SheetPlan { val m = LinkedHashMap<String, Seat>(); fun s(x: Float, y: Float, w: Float, h: Float) = Spot(x, y, w, h)
    m["wifi"] = Seat(s(0f, 46f, 182f, 84f), s(0f, 58f, 280f, 84f)); m["bluetooth"] = Seat(s(196f, 46f, 182f, 84f), s(294f, 58f, 280f, 84f)); m["media"] = Seat(s(0f, 144f, 182f, 182f), s(0f, 156f, 378f, 182f))
    m["br"] = Seat(s(196f, 144f, 84f, 182f), s(392f, 156f, 84f, 182f)); m["snd"] = Seat(s(294f, 144f, 84f, 182f), s(490f, 156f, 84f, 182f))
    keys.forEachIndexed { i, k -> m["k-$k"] = Seat(if (i < 4) s(i * KEY_STEP, 340f, 84f, 84f) else null, s(i % 6 * KEY_STEP + 8f, KEY_TOP + i / 6 * KEY_ROW, KEY_ROUND, KEY_ROUND)) }
    val end = KEY_TOP + maxOf(1, (keys.size + 5) / 6) * KEY_ROW + 4f
    if (edit) m["tray"] = Seat(null, s(0f, end, 574f, 112f)) else { m["air"] = Seat(null, s(0f, end, 280f, 84f)); m["moods"] = Seat(null, s(294f, end, 280f, 84f)) }
    return SheetPlan(m, 438f, end + (if (edit) 112f else 84f) + 14f) }
/** The key a finger is over, in the expanded panel. */
fun keySlot(x: Float, y: Float, count: Int): Int = (Math.round((y - KEY_TOP - 34f) / KEY_ROW).coerceAtLeast(0) * 6 + Math.round((x - 42f) / KEY_STEP).coerceIn(0, 5)).coerceIn(0, (count - 1).coerceAtLeast(0))

/** Pull in dp to steps: 0 closed, 1 compact, 2 expanded. The second step is as long as the lower edge travels, so the edge stays under the finger. */
object Pulling { const val OPEN = 200f; const val GROW = 232f
    fun step(pull: Float): Float { if (pull <= 0f) return 0f; val p = if (pull <= OPEN) pull / OPEN else 1f + (pull - OPEN) / GROW; return if (p > 2f) 2f + (1f - 1f / (1f + (p - 2f) * .6f)) * .5f else p }
    fun pull(step: Float) = if (step <= 1f) step.coerceAtLeast(0f) * OPEN else OPEN + (step.coerceAtMost(2f) - 1f) * GROW
    /** Where the panel comes to rest. [speed] in steps a second, [from] the step the pull began at, [edge]: it began at the edge of the screen. */
    fun rest(now: Float, speed: Float, from: Float, edge: Boolean): Int { var t = Math.round((now + speed * .16f).coerceIn(0f, 2f)); if (edge) { if (now < 1f && t == 2) t = 1; if (t == 0 && now > .35f && speed > -.8f) t = 1 }
        if (!edge) { if (from >= 1f && now < from && speed < -1.1f) t = minOf(t, Math.ceil(from.toDouble()).toInt() - 1); if (from in .9f..1.02f && speed > 1.6f) t = 2 }; return t.coerceIn(0, 2) } }
