package com.cinematic.os

/* Saved arrangement of the Control Center. Pure Kotlin so it can be tested on a computer. */

enum class GlassQuality { HIGH, MEDIUM, LITE }

/** Every tile there is. In the compact panel the first six are visible and the others are reached by sliding the row. */
val QUICK_TILES = listOf("wifi", "bluetooth", "plane", "silent", "rotate", "screenshot", "torch", "location", "record", "eye", "hotspot", "dark", "focus", "battery", "cast", "camera", "bell", "timer", "eq")
/** These have a place of their own in the large panel. */
val OWN_PLACE = setOf("wifi", "bluetooth", "battery", "bell")
/** In the compact panel these three have keys of their own. */
val NET_TILES = setOf("wifi", "bluetooth", "plane")
private val OLD_TILES = setOf("rotate", "cast", "torch", "camera", "bell", "timer", "record", "screenshot", "focus", "battery", "eq")

data class CcLayout(val quality: GlassQuality = GlassQuality.HIGH, val order: List<String> = QUICK_TILES, val hidden: Set<String> = setOf("camera", "eq", "focus", "cast", "timer"), val opacity: Int = 16,
    /** The panel with a grid of named tiles. Off is the slim one. */
    val grid: Boolean = true, val columns: Int = 4, val wide: Set<String> = setOf("wifi", "bluetooth")) {
    val visible get() = order.filter { it !in hidden }

    fun encode() = "${quality.name};${order.joinToString(",")};${hidden.joinToString(",")};$opacity;${if (grid) 1 else 0};$columns;${wide.joinToString(",")}"

    /** Moves a tile to a place among [shown]; the others keep their places. */
    fun move(id: String, to: Int, shown: List<String> = visible): CcLayout {
        val next = shown.toMutableList()
        if (!next.remove(id)) return this
        next.add(to.coerceIn(0, next.size), id)
        val i = next.iterator()
        return copy(order = order.map { if (it in shown) i.next() else it })
    }

    fun toggle(id: String) = copy(hidden = if (id in hidden) hidden - id else hidden + id)
    fun resize(id: String) = copy(wide = if (id in wide) wide - id else wide + id)

    companion object {
        fun decode(text: String): CcLayout {
            val p = text.split(";")
            val quality = GlassQuality.entries.find { it.name == p.getOrNull(0) } ?: GlassQuality.HIGH
            // Arrangements saved before the glass design used other tiles
            val opacity = p.getOrNull(3)?.toIntOrNull()?.coerceIn(4, 45) ?: return CcLayout(quality)
            fun ids(i: Int) = p.getOrNull(i).orEmpty().split(",").filter { it in QUICK_TILES }.distinct()
            val saved = ids(1); val gone = ids(2).toSet()
            // Saved before the grid existed: the order and hidden tiles of the person stay, the new tiles come first
            if (p.size < 7) return CcLayout(quality, QUICK_TILES.filter { it !in OLD_TILES } + saved.filter { it in OLD_TILES } + OLD_TILES.filter { it !in saved }, gone, opacity)
            return CcLayout(quality, saved + QUICK_TILES.filter { it !in saved }, gone, opacity, p[4] != "0", p[5].toIntOrNull()?.coerceIn(3, 5) ?: 4, ids(6).toSet())
        }
    }
}

/** Position in a row a tile was dragged to, from how far the finger moved. */
fun rowTarget(from: Int, dx: Float, step: Float, count: Int): Int =
    if (step <= 0 || count == 0) from else (from + Math.round(dx / step)).coerceIn(0, count - 1)

/** Where a tile stands in the grid: column, row and how many columns it takes. */
data class Cell(val id: String, val column: Int, val row: Int, val span: Int)
/** Fills row after row. A wide tile that does not fit starts the next row, and a later small one closes the gap. */
fun cells(ids: List<String>, wide: Set<String>, columns: Int): List<Cell> {
    val taken = ArrayList<BooleanArray>()
    fun free(row: Int, column: Int, span: Int): Boolean { while (taken.size <= row) taken.add(BooleanArray(columns)); return column + span <= columns && (column until column + span).none { taken[row][it] } }
    return ids.map { id ->
        val span = if (id in wide) minOf(2, columns) else 1
        var row = 0; var column = 0
        while (!free(row, column, span)) { column++; if (column >= columns) { column = 0; row++ } }
        (column until column + span).forEach { taken[row][it] = true }
        Cell(id, column, row, span)
    }
}
/** The tile whose place is nearest to a point, both measured in columns and rows. */
fun cellTarget(all: List<Cell>, column: Float, row: Float): Int = all.indices.minByOrNull { i -> val c = all[i]; val x = c.column + c.span / 2f - column; val y = (c.row + .5f - row) * 1.4f; x * x + y * y } ?: 0
