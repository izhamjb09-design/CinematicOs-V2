package com.cinematic.os

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.sin

/*
 * The wallpaper collections of the four identities. They are drawn, not stored: sharp on every screen, in light and dark, and without a file. All of them are
 * designs of CinematicOS; none is taken from another maker.
 */

private fun DrawScope.ground(vararg c: Long, across: Boolean = true) = drawRect(Brush.linearGradient(c.map { Color(it) }, Offset.Zero, if (across) Offset(size.width, size.height * .55f) else Offset(size.width * .3f, size.height)))
private fun DrawScope.glow(c: Long, x: Float, y: Float, r: Float) { val k = Color(c); drawRect(Brush.radialGradient(listOf(k, k.copy(alpha = 0f)), Offset(size.width * x, size.height * y), maxOf(size.width, size.height) * r)) }
/** Large soft petals that lie over each other. */
private fun DrawScope.petals(o: Float, c: Color = Color.White) { val w = size.width; val h = size.height; val u = maxOf(w, h)
    listOf(Triple(.60f, 1.10f, .54f), Triple(.62f, 1.06f, .40f), Triple(.60f, 1.02f, .26f)).forEachIndexed { i, (x, y, r) -> val m = Offset(w * x, h * y - u * r * .28f); val q = u * r
        val p = Path().apply { moveTo(m.x - q, m.y + q * .4f); cubicTo(m.x - q * 1.05f, m.y - q * .55f, m.x - q * .45f, m.y - q * .8f, m.x + q * (.02f + i * .08f), m.y - q); cubicTo(m.x + q * .6f, m.y - q * .86f, m.x + q * 1.06f, m.y - q * .4f, m.x + q, m.y + q * .5f); cubicTo(m.x + q * .9f, m.y + q * 1.3f, m.x - q * .9f, m.y + q * 1.3f, m.x - q, m.y + q * .4f); close() }
        drawPath(p, Brush.verticalGradient(listOf(c.copy(alpha = o * (1.25f - i * .12f)), c.copy(alpha = o * .5f)), m.y - q, m.y + q)) } }
private fun DrawScope.dotField(step: Float, r: Float, c: Color, on: (Float, Float) -> Boolean = { _, _ -> true }) { val s = step.dp.toPx(); val all = ArrayList<Offset>(); var y = s / 2; while (y < size.height) { var x = s / 2; while (x < size.width) { if (on(x / size.width, y / size.height)) all += Offset(x, y); x += s }; y += s }; drawPoints(all, PointMode.Points, c, r.dp.toPx() * 2, StrokeCap.Round) }

/** True when [id] was one of the collections and is drawn now. */
fun DrawScope.collected(id: String, light: Boolean): Boolean { val w = size.width; val h = size.height; val u = maxOf(w, h)
    when (id) {
        "one_wave" -> { if (light) ground(0xFFE9CDBD, 0xFFE2AFC6, 0xFFB79BDA, 0xFF8791D8) else ground(0xFF8A6358, 0xFF8A4F70, 0xFF5B4490, 0xFF30397F); petals(if (light) .2f else .10f) }
        "one_dawn" -> { if (light) ground(0xFFCFE6F7, 0xFFF6DFC6, 0xFFF2B9A0) else ground(0xFF14304F, 0xFF5B4560, 0xFF9A5548); petals(if (light) .22f else .08f, Color(0xFFFFE8D2)) }
        "one_leaf" -> { if (light) ground(0xFFD8EFE0, 0xFFA9DCC8, 0xFF7FB8C9) else ground(0xFF0E3B34, 0xFF12544F, 0xFF173B63); petals(if (light) .24f else .08f) }
        "one_night" -> { ground(0xFF1B1D26, 0xFF11131B, 0xFF06070B); petals(.05f, Color(0xFFB9C4FF)); glow(0x332F55FF, .2f, 1f, .5f) }
        "not_ring" -> { drawRect(if (light) Color(0xFFEDEDED) else Color(0xFF050505)); val c = if (light) Color(0x33000000) else Color(0x3DFFFFFF); val m = Offset(w * .7f, h * .52f); repeat(9) { i -> val r = u * (.07f + i * .045f); val n = (r / 7.dp.toPx()).toInt().coerceIn(20, 260); drawPoints(List(n) { k -> val a = k * 6.2831853f / n; Offset(m.x + cos(a) * r, m.y + sin(a) * r) }, PointMode.Points, c, (2.6f - i * .14f).dp.toPx(), StrokeCap.Round) }; drawCircle(Color(0xFFD81921), 5.dp.toPx(), Offset(m.x + u * .205f * cos(-.9f), m.y + u * .205f * sin(-.9f))) }
        "not_wave" -> { drawRect(if (light) Color(0xFFF2F2F2) else Color.Black); val s = 15.dp.toPx(); val c = if (light) Color.Black else Color.White; var x = s / 2; while (x < w) { var y = s / 2; while (y < h) { val f = sin(x / w * 7f + y / h * 2.2f) * .5f + sin(y / h * 8f - x / w * 3f) * .5f; if (f > -.2f) drawCircle(c.copy(alpha = .05f + .20f * (f + .2f)), (.7f + 1.5f * (f + .2f)).dp.toPx(), Offset(x, y)); y += s }; x += s } }
        "not_line" -> { drawRect(if (light) Color(0xFFE9E9E9) else Color(0xFF0A0A0A)); val c = (if (light) Color.Black else Color.White).copy(alpha = .10f); repeat(26) { i -> val r = u * (.10f + i * .042f); drawCircle(c, r, Offset(w * .08f, h * 1.02f), style = Stroke(1.dp.toPx())) }; drawCircle(Color(0xFFD81921), 7.dp.toPx(), Offset(w * .08f + u * .52f * .74f, h * 1.02f - u * .52f * .672f)) }
        "ios_glow" -> { if (light) ground(0xFFDDEBFF, 0xFFE9DCFF, 0xFFFFE2EC) else ground(0xFF0B1030, 0xFF1B1140, 0xFF2C0F33); glow(if (light) 0xB37FB2FF else 0x9936A0FF, .15f, .2f, .5f); glow(if (light) 0xA6C48CFF else 0x99A04BFF, .85f, .35f, .48f); glow(if (light) 0x99FFA7C4 else 0x80FF5C8F, .6f, 1.05f, .5f) }
        "ios_ribbon" -> { if (light) ground(0xFFF0F4FF, 0xFFDFE8FF) else ground(0xFF070A18, 0xFF0D1535); val hues = if (light) listOf(0xFF7FB6FF, 0xFFA79BFF, 0xFFFFA8D0, 0xFFFFCB9A) else listOf(0xFF2F7DFF, 0xFF7A4BFF, 0xFFE0489A, 0xFFFF8A4A)
            hues.forEachIndexed { i, c -> val y = .30f + i * .13f; val p = Path().apply { moveTo(-w * .05f, h * (y + .34f)); cubicTo(w * .28f, h * (y - .28f), w * .55f, h * (y + .5f), w * 1.05f, h * (y - .22f)); lineTo(w * 1.05f, h * (y - .06f)); cubicTo(w * .6f, h * (y + .66f), w * .3f, h * (y - .06f), -w * .05f, h * (y + .5f)); close() }; drawPath(p, Brush.horizontalGradient(listOf(Color(c).copy(alpha = .18f), Color(c).copy(alpha = .75f), Color(c).copy(alpha = .28f)))); drawPath(p, Color.White.copy(alpha = if (light) .5f else .22f), style = Stroke(1.2.dp.toPx())) } }
        "ios_deep" -> { if (light) ground(0xFFCDEBF2, 0xFFB5CFF2) else ground(0xFF041821, 0xFF08263F, 0xFF0A1230, across = false); repeat(5) { i -> val m = Offset(w * (.12f + i * .21f), h * (.75f - (i % 2) * .38f)); val r = u * (.13f + (i % 3) * .05f); drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = if (light) .5f else .02f), (if (light) Color.White else Color(0xFF6FD0FF)).copy(alpha = if (light) .62f else .22f)), m, r), r, m); drawCircle(Color.White.copy(alpha = if (light) .7f else .3f), r, m, style = Stroke(1.dp.toPx())) } }
        "cin_beam" -> { ground(0xFF17110E, 0xFF0B0A0C, across = false); val p = Path().apply { moveTo(w * .04f, h * .1f); lineTo(w * 1.05f, h * .22f); lineTo(w * 1.05f, h * 1.05f); lineTo(w * .55f, h * 1.05f); close() }; drawPath(p, Brush.linearGradient(listOf(Color(0x80FFD9A0), Color(0x1AFFB45E), Color.Transparent), Offset(w * .04f, h * .1f), Offset(w * .95f, h * .85f))); glow(0x66FFC27A, .04f, .1f, .3f) }
        "cin_amber" -> { ground(0xFF3A2A20, 0xFF1D1613, 0xFF0E0C0D); glow(0x73E8A45C, .75f, .15f, .55f); glow(0x4D7B5AA8, .1f, .95f, .5f); petals(.035f, Color(0xFFFFD9AE)) }
        "cin_slate" -> { ground(0xFF27303D, 0xFF161B24, 0xFF0B0D12); glow(0x5C6E8FB8, .2f, .1f, .55f); glow(0x4DB07A5C, .95f, 1f, .45f) }
        else -> return false }
    return true }
