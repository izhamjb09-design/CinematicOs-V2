package com.cinematic.os

/* Saved arrangement of the Control Center. Pure Kotlin so it can be tested on a computer. */

enum class GlassQuality { HIGH, MEDIUM, LITE }

/** Round tools; the first six are visible, the others are reached by sliding the row. */
val QUICK_TILES = listOf("rotate", "cast", "torch", "camera", "bell", "timer", "record", "screenshot", "focus", "battery", "eq")

data class CcLayout(val quality: GlassQuality = GlassQuality.HIGH, val order: List<String> = QUICK_TILES, val hidden: Set<String> = emptySet(), val opacity: Int = 16) {
    val visible get() = order.filter { it !in hidden }

    fun encode() = "${quality.name};${order.joinToString(",")};${hidden.joinToString(",")};$opacity"

    /** Moves a visible tile to another visible position; hidden tiles keep their places. */
    fun move(id: String, to: Int): CcLayout {
        val shown = visible.toMutableList()
        if (!shown.remove(id)) return this
        shown.add(to.coerceIn(0, shown.size), id)
        val next = shown.iterator()
        return copy(order = order.map { if (it in hidden) it else next.next() })
    }

    fun toggle(id: String) = copy(hidden = if (id in hidden) hidden - id else hidden + id)

    companion object {
        fun decode(text: String): CcLayout {
            val p = text.split(";")
            val quality = GlassQuality.entries.find { it.name == p.getOrNull(0) } ?: GlassQuality.HIGH
            // Arrangements saved before the glass design used other tiles
            val opacity = p.getOrNull(3)?.toIntOrNull() ?: return CcLayout(quality)
            val saved = p[1].split(",").filter { it in QUICK_TILES }.distinct()
            return CcLayout(quality, saved + QUICK_TILES.filter { it !in saved }, p[2].split(",").filter { it in QUICK_TILES }.toSet(), opacity.coerceIn(4, 45))
        }
    }
}

/** Position in a row a tile was dragged to, from how far the finger moved. */
fun rowTarget(from: Int, dx: Float, step: Float, count: Int): Int =
    if (step <= 0 || count == 0) from else (from + Math.round(dx / step)).coerceIn(0, count - 1)
