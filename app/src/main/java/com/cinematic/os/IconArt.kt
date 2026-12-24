package com.cinematic.os

import kotlin.math.abs

/** What a card needs from an icon: a background colour and the logo cut free, as ARGB pixels. */
class CardArt(val color: Int, val logo: IntArray, val width: Int, val height: Int, val tile: Boolean)

private fun a(c: Int) = c ushr 24
private fun r(c: Int) = c shr 16 and 255
private fun g(c: Int) = c shr 8 and 255
private fun b(c: Int) = c and 255
private fun rgb(r: Int, g: Int, b: Int) = (255 shl 24) or (r shl 16) or (g shl 8) or b
private fun spread(c: Int) = maxOf(r(c), g(c), b(c)) - minOf(r(c), g(c), b(c))
private fun distance(x: Int, y: Int) = maxOf(abs(r(x) - r(y)), abs(g(x) - g(y)), abs(b(x) - b(y)))
private fun pale(c: Int) = spread(c) < 26 && minOf(r(c), g(c), b(c)) > 200
private fun mix(x: Int, y: Int, part: Float): Int {
    fun m(p: Int, q: Int) = (p + (q - p) * part).toInt()
    return rgb(m(r(x), r(y)), m(g(x), g(y)), m(b(x), b(y)))
}

/** The most common colour of the [picked] pixels, averaged within its group. */
private fun common(pixels: IntArray, picked: (Int) -> Boolean): Int? {
    val best = pixels.indices.filter(picked).groupBy { (r(pixels[it]) shr 5 shl 6) or (g(pixels[it]) shr 5 shl 3) or (b(pixels[it]) shr 5) }
        .maxByOrNull { it.value.size }?.value ?: return null
    return rgb(best.sumOf { r(pixels[it]) } / best.size, best.sumOf { g(pixels[it]) } / best.size, best.sumOf { b(pixels[it]) } / best.size)
}

/** Everything reachable from the outside through pixels that [pass]. */
private fun outside(w: Int, h: Int, pass: (Int) -> Boolean): BooleanArray {
    val out = BooleanArray(w * h)
    val queue = IntArray(w * h)
    var end = 0
    fun add(i: Int) { if (!out[i] && pass(i)) { out[i] = true; queue[end++] = i } }
    for (x in 0 until w) { add(x); add((h - 1) * w + x) }
    for (y in 0 until h) { add(y * w); add(y * w + w - 1) }
    var at = 0
    while (at < end) {
        val i = queue[at++]
        if (i % w > 0) add(i - 1)
        if (i % w < w - 1) add(i + 1)
        if (i >= w) add(i - w)
        if (i < w * (h - 1)) add(i + w)
    }
    return out
}

private fun grow(mask: BooleanArray, w: Int, h: Int, steps: Int): BooleanArray {
    var now = mask
    repeat(steps) {
        val old = now
        now = BooleanArray(w * h) { i ->
            old[i] || (i % w > 0 && old[i - 1]) || (i % w < w - 1 && old[i + 1]) || (i >= w && old[i - w]) || (i < w * (h - 1) && old[i + w])
        }
    }
    return now
}

/** Card colour for a logo that has no background of its own: a light tint of the logo's strongest colour. */
private fun tint(pixels: IntArray): Int {
    val strong = common(pixels) { a(pixels[it]) > 200 && spread(pixels[it]) > 70 }
    if (strong != null) return mix(rgb(255, 255, 255), strong, .2f)
    val light = pixels.filter { a(it) > 200 }
    // A white logo would vanish on a pale card
    return if (light.isNotEmpty() && light.count { pale(it) } > light.size * .6f) rgb(44, 50, 62) else rgb(236, 239, 244)
}

private fun trim(pixels: IntArray, w: Int, h: Int, color: Int, tile: Boolean): CardArt? {
    var left = w; var top = h; var right = -1; var bottom = -1
    for (i in pixels.indices) if (a(pixels[i]) > 40) {
        left = minOf(left, i % w); right = maxOf(right, i % w); top = minOf(top, i / w); bottom = maxOf(bottom, i / w)
    }
    if (right - left < w / 10 || bottom - top < h / 10) return null
    val nw = right - left + 1; val nh = bottom - top + 1
    return CardArt(color, IntArray(nw * nh) { pixels[(top + it / nw) * w + left + it % nw] }, nw, nh, tile)
}

/** An icon that comes as separate background and logo layers. Null when the logo layer is not usable alone. */
fun layeredArt(back: IntArray, front: IntArray, w: Int, h: Int): CardArt? {
    val solid = front.count { a(it) > 200 }
    if (solid > w * h * .8f || solid < w * h * .015f) return null
    val color = common(back) { a(back[it]) > 200 } ?: return null
    if (back.count { a(it) > 200 && distance(it, color) < 60 } < w * h * .6f) return null
    return trim(front, w, h, if (pale(color)) tint(front) else color, false)
}

/** An icon that is one flat picture, possibly inside a white frame added by the tablet's theme. */
fun flatArt(pixels: IntArray, w: Int, h: Int): CardArt? {
    val frame = outside(w, h) { i -> val c = pixels[i]; a(c) < 60 || pale(c) || (a(c) < 230 && spread(c) < 30) }
    val inside = frame.count { !it }
    if (inside < w * h * .02f) return null
    var left = w; var top = h; var right = -1; var bottom = -1
    frame.forEachIndexed { i, out -> if (!out) { left = minOf(left, i % w); right = maxOf(right, i % w); top = minOf(top, i / w); bottom = maxOf(bottom, i / w) } }
    val box = (right - left + 1) * (bottom - top + 1)
    val wide = (right - left + 1).toFloat() / (bottom - top + 1)
    if (inside < box * .74f || wide !in .8f..1.25f || box < w * h * .2f) {
        // A free-standing logo on white
        val logo = IntArray(w * h) { if (frame[it]) 0 else pixels[it] }
        return trim(logo, w, h, tint(logo), false)
    }
    // A coloured tile: two pixels of its rim still carry the frame
    val cut = grow(frame, w, h, 2)
    val rim = grow(cut, w, h, 7)
    val color = common(pixels) { rim[it] && !cut[it] } ?: return null
    val ring = pixels.indices.filter { rim[it] && !cut[it] }
    val even = ring.count { distance(pixels[it], color) < 45 } > ring.size * .85f
    if (even) {
        val plain = outside(w, h) { cut[it] || distance(pixels[it], color) < 60 }
        val logo = IntArray(w * h) {
            if (!plain[it]) pixels[it] else if (cut[it]) 0
            else (((distance(pixels[it], color) - 20).coerceIn(0, 40) * 255 / 40) shl 24) or (pixels[it] and 0xFFFFFF)
        }
        if (logo.count { a(it) > 200 } > w * h * .015f) trim(logo, w, h, color, false)?.let { return it }
    }
    return trim(IntArray(w * h) { if (cut[it]) 0 else pixels[it] }, w, h, color, true)
}
