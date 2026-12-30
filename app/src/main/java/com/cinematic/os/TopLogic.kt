package com.cinematic.os

// Where the bar at the top puts its signs. Pure Kotlin, so it can be checked on its own. All lengths in dp.

/** A part of the screen that belongs to the camera. */
class Cut(val left: Float, val top: Float, val right: Float, val bottom: Float)
/** [high]: height of the bar; [start] and [end]: room kept at the sides; [left]: up to where the clock and the notifications may reach; [scale]: size of the signs. */
data class TopPlan(val high: Float, val start: Float, val end: Float, val left: Float, val scale: Float) {
    /** How many signs of notifications fit beside a clock of [clock] dp. */
    fun signs(clock: Float, most: Int) = ((left - start - clock * scale - 4f) / (SIGN * scale)).toInt().coerceIn(0, most)
    companion object { const val SIGN = 21f }
}

/** The bar for a window of [w] by [h]. It is as high as the strip of the camera, and its signs stand beside the camera wherever that lies. */
fun topPlan(w: Float, h: Float, inset: Float, sideLeft: Float, sideRight: Float, cuts: List<Cut>): TopPlan {
    val small = minOf(w, h); val phone = small < 600f; val scale = if (phone) (small / 400f).coerceIn(.84f, 1.08f) else 1.12f
    val edge = (if (phone) (if (w > h) 14f else 20f) else 26f) * scale; val high = maxOf(30f * scale, inset)
    var start = edge + sideLeft; var end = edge + sideRight; var left = w * .56f
    cuts.filter { it.top < 8f && it.bottom <= high + 6f && it.right - it.left < w * .7f }.forEach { c ->
        when { c.right < w * .34f -> start = maxOf(start, c.right + 9f); c.left > w * .66f -> end = maxOf(end, w - c.left + 9f); else -> left = minOf(left, c.left - 8f) } }
    return TopPlan(high, start, end, left, scale)
}
