package com.cinematic.os

/* Saved arrangement of the Control Center. Pure Kotlin so it can be tested on a computer. */

enum class GlassQuality { HIGH, MEDIUM, LITE }

val QUICK_TILES = listOf("focus", "record", "screenshot", "cast", "torch", "battery")

data class CcLayout(val quality: GlassQuality = GlassQuality.HIGH, val order: List<String> = QUICK_TILES, val hidden: Set<String> = emptySet()) {
    val visible get() = order.filter { it !in hidden }

    fun encode() = "${quality.name};${order.joinToString(",")};${hidden.joinToString(",")}"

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
            val saved = p.getOrNull(1).orEmpty().split(",").filter { it in QUICK_TILES }.distinct()
            return CcLayout(GlassQuality.entries.find { it.name == p.getOrNull(0) } ?: GlassQuality.HIGH,
                saved + QUICK_TILES.filter { it !in saved }, p.getOrNull(2).orEmpty().split(",").filter { it in QUICK_TILES }.toSet())
        }
    }
}

/** Grid position a tile was dragged to, from how far the finger moved. */
fun dragTarget(from: Int, dx: Float, dy: Float, cellWidth: Float, cellHeight: Float, columns: Int, count: Int): Int {
    if (cellWidth <= 0 || cellHeight <= 0 || count == 0) return from
    val col = (from % columns + Math.round(dx / cellWidth)).coerceIn(0, columns - 1)
    val row = (from / columns + Math.round(dy / cellHeight)).coerceIn(0, (count - 1) / columns)
    return (row * columns + col).coerceIn(0, count - 1)
}
