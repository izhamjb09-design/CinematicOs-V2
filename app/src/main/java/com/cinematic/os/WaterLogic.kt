package com.cinematic.os

import kotlin.math.hypot

/* The rules of the water drop and of the light while an app loads. No Android code. */

/** What an app is for, which decides what moves behind its name. */
enum class Sort { FILM, WAVE, SONG, SKY, LENS, GAME, KIDS, RING }
private val SORTS = listOf(Sort.KIDS to listOf("youtube.kids", "kids"), Sort.SONG to listOf("music", "spotify", "joox", "deezer", "soundcloud", "tidal", "audiomack"), Sort.WAVE to listOf("youtube", "tiktok", "musically", "bili", "danmaku", "twitch", "vimeo"),
    Sort.FILM to listOf("netflix", "viu", "iqiyi", "disney", "primevideo", "hbo", "tencent.qqlivei18n", "wetv", "tonton", "astro", "moviebox", "plex", "mxtech", "vlc"), Sort.SKY to listOf("weather", "cuaca"), Sort.LENS to listOf("camera", "gallery", "photos", "clock"))
fun sortOf(pkg: String, name: String, game: Boolean, video: Boolean): Sort { val t = "$pkg $name".lowercase(); if (game) return Sort.GAME; return SORTS.find { (_, w) -> w.any { it in t } }?.first ?: if (video) Sort.FILM else Sort.RING }
/** Apps of these kinds take long on their first opening; so does everything inside GBox or GSpace. */
fun heavy(s: Sort, inside: Boolean) = inside || s in setOf(Sort.FILM, Sort.WAVE, Sort.SONG, Sort.GAME, Sort.KIDS)
/** Whether the loading light shows: 0 never, 1 heavy apps, 2 all. */
fun loads(choice: Int, s: Sort, inside: Boolean) = choice == 2 || choice == 1 && heavy(s, inside)

/** How far the farthest corner is, so that the drop covers the whole screen. */
fun reach(x: Float, y: Float, w: Float, h: Float) = hypot(maxOf(x, w - x), maxOf(y, h - y))
/** Radius of the drop at [v] from 0 to 1: it lands, gives way a little, then spreads. */
fun dropRadius(v: Float, small: Float, far: Float): Float = when { v <= 0f -> 0f; v < .16f -> small * 1.2f * ease(v / .16f); v < .28f -> small * (1.2f - .16f * ease((v - .16f) / .12f)); else -> { val k = (v - .28f) / .72f; small * 1.04f + (far - small * 1.04f) * k * k * (3 - 2 * k) } }
private fun ease(k: Float) = 1f - (1f - k) * (1f - k)

/** Three colours of an icon: the strongest ones that differ from each other, bright enough to light a dark screen. Falls back to [other]. */
fun iconHues(pixels: IntArray, other: Int): List<Int> {
    class Bin { var n = 0f; var r = 0f; var g = 0f; var b = 0f }
    val bins = Array(18) { Bin() }
    for (p in pixels) { if (p ushr 24 < 160) continue; val (h, s, l) = hsl(p); if (s < .22f || l < .1f || l > .93f) continue; val w = s * (1f - kotlin.math.abs(l - .5f)); val k = bins[(h / 20f).toInt().coerceIn(0, 17)]; k.n += w; k.r += w * (p shr 16 and 255); k.g += w * (p shr 8 and 255); k.b += w * (p and 255) }
    val order = bins.indices.filter { bins[it].n > 0f }.sortedByDescending { bins[it].n }; val best = order.firstOrNull()?.let { bins[it].n } ?: 0f
    val some = order.filter { bins[it].n > best * .07f }.fold(emptyList<Int>()) { all, i -> if (all.size < 3 && all.none { minOf((it - i + 18) % 18, (i - it + 18) % 18) < 2 }) all + i else all }.map { i -> bins[i].let { lift(((it.r / it.n).toInt() shl 16) or ((it.g / it.n).toInt() shl 8) or (it.b / it.n).toInt()) } }
    val a = some.getOrNull(0) ?: lift(other and 0xFFFFFF); val b = some.getOrNull(1) ?: blend(a, 0x6A5CFF, .34f); val c = some.getOrNull(2) ?: blend(a, 0xFFFFFF, .5f); return listOf(a, b, c)
}
private fun lift(rgb: Int): Int { val top = maxOf(rgb shr 16 and 255, rgb shr 8 and 255, rgb and 255); if (top == 0) return 0x5A78C8; val k = maxOf(1f, 215f / top); fun c(s: Int) = ((rgb shr s and 255) * k).toInt().coerceAtMost(255) shl s
    return c(16) or c(8) or c(0) }
private fun hsl(p: Int): Triple<Float, Float, Float> { val r = (p shr 16 and 255) / 255f; val g = (p shr 8 and 255) / 255f; val b = (p and 255) / 255f; val hi = maxOf(r, g, b); val lo = minOf(r, g, b); val l = (hi + lo) / 2; val d = hi - lo; if (d == 0f) return Triple(0f, 0f, l)
    val s = d / (1f - kotlin.math.abs(2 * l - 1f)).coerceAtLeast(.001f); val h = when (hi) { r -> ((g - b) / d + 6f) % 6f; g -> (b - r) / d + 2f; else -> (r - g) / d + 4f } * 60f; return Triple(h, s.coerceAtMost(1f), l) }
