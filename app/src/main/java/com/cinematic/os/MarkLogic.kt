package com.cinematic.os

import kotlin.math.abs

/* Pure Kotlin, so that it can be tested on a computer. */

private fun lum(p: Int) = ((p shr 16 and 255) * 299 + (p shr 8 and 255) * 587 + (p and 255) * 114) / 1000
private fun far(p: Int, q: Int) = maxOf(abs((p shr 16 and 255) - (q shr 16 and 255)), abs((p shr 8 and 255) - (q shr 8 and 255)), abs((p and 255) - (q and 255)))

/** Turns an icon of [w] by [h] ARGB points into its sign in white: the ground becomes clear, lighter and darker parts become more and less white. */
fun whiteMark(src: IntArray, w: Int, h: Int): IntArray {
    val solid = src.count { (it ushr 24) > 200 }; val whole = solid > src.size * .72f
    // A full icon: its ground is the colour met most often a little inside its edge
    val ground = if (!whole) null else { val seen = HashMap<Int, IntArray>()
        for (y in 0 until h) for (x in 0 until w) { val e = minOf(x.toFloat() / w, y.toFloat() / h, 1f - x.toFloat() / w, 1f - y.toFloat() / h); if (e !in .06f..(.16f)) continue; val p = src[y * w + x]; if ((p ushr 24) < 200) continue
            val c = seen.getOrPut((p shr 20 and 15 shl 8) or (p shr 12 and 15 shl 4) or (p shr 4 and 15)) { IntArray(4) }; c[0]++; c[1] += p shr 16 and 255; c[2] += p shr 8 and 255; c[3] += p and 255 }
        seen.values.maxByOrNull { it[0] }?.let { c -> (c[1] / c[0] shl 16) or (c[2] / c[0] shl 8) or (c[3] / c[0]) } }
    val a = FloatArray(src.size) { i -> val p = src[i]; val o = (p ushr 24) / 255f; if (ground == null) o else o * ((far(p, ground) - 34) / 46f).coerceIn(0f, 1f) }
    var low = 255; var high = 0; val spread = IntArray(256); var n = 0
    for (i in src.indices) if (a[i] > .6f) { spread[lum(src[i])]++; n++ }
    // Nothing but ground, or no ground at all: the whole picture in shades of white
    if (n < src.size * .012f || ground != null && n > src.size * .9f) { val o = IntArray(src.size); for (i in src.indices) { val p = src[i]; o[i] = ((p ushr 24) * (60 + lum(p) * 195 / 255) / 255 shl 24) or 0xFFFFFF }; return o }
    var sum = 0; for (l in 0..255) { sum += spread[l]; if (sum < n * .04f) low = l + 1; if (sum <= n * .96f) high = l + 1 }
    low = low.let { if (it > 255) 0 else it }; if (high < low) { val t = high; high = low; low = t }; val range = high - low
    // White parts on a white ground cannot tell themselves apart by brightness: then the darkest is the sign
    val turned = ground != null && lum(ground) > 200
    return IntArray(src.size) { i -> var k = 1f; if (range > 40) { k = ((lum(src[i]) - low).toFloat() / range).coerceIn(0f, 1f); if (turned) k = 1f - k; k = .46f + .54f * k }; ((a[i] * k * 255).toInt().coerceIn(0, 255) shl 24) or 0xFFFFFF }
}
