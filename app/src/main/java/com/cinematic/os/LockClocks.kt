package com.cinematic.os

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle as Names
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin

/** The sixteen clocks of the lock screen and the four materials their digits are made of. */
fun clockName(k: LockClock) = when (k) { LockClock.DIGITAL -> "Digital"; LockClock.STACKED -> say("Stacked", "Bertingkat"); LockClock.ANALOG -> "Analog"; LockClock.WORDS -> say("In words", "Perkataan"); LockClock.SMALL -> say("Small", "Kecil"); LockClock.GIANT -> say("Giant", "Gergasi"); LockClock.SPLIT -> say("Split", "Terbelah"); LockClock.DUO -> say("Two weights", "Dua ketebalan"); LockClock.FOUR -> say("Four", "Empat")
    LockClock.FLIP -> say("Cards", "Kad"); LockClock.RING -> say("Ring", "Gelang"); LockClock.BAR -> say("Day bar", "Bar hari"); LockClock.ARC -> say("Arc", "Lengkung"); LockClock.DOTS -> say("Dots", "Titik"); LockClock.WEEK -> say("Week", "Minggu"); LockClock.PILL -> say("Pill", "Kapsul"); LockClock.TALL -> say("Tall", "Tinggi") }
fun inkName(k: LockInk) = when (k) { LockInk.SOLID -> say("Solid", "Padat"); LockInk.GLASS -> say("Glass", "Kaca"); LockInk.BLEND -> say("Gradient", "Gradien"); LockInk.LINE -> say("Outline", "Garis") }

/** Digits in the chosen material. */
@Composable
private fun N(size: Number, text: String, made: LockInk, color: Color = LocalLetter.current.ink, line: Float = 1f, modifier: Modifier = Modifier, font: androidx.compose.ui.text.font.FontFamily? = null) {
    val l = LocalLetter.current; val d = LocalDensity.current; val s = with(d) { (size.toFloat() * l.factor).dp.toSp() }
    val base = TextStyle(fontFamily = font ?: l.family, fontSize = s, lineHeight = s * line, fontFeatureSettings = "lnum, tnum", letterSpacing = s * -.02f, platformStyle = PlatformTextStyle(includeFontPadding = false), lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None))
    @Composable fun one(style: TextStyle) = androidx.compose.material3.Text(text, maxLines = 1, softWrap = false, style = style, modifier = modifier)
    when (made) {
        LockInk.SOLID -> one(base.copy(color = color, shadow = Shadow(Color(0x59000000), Offset(0f, 3f), 22f)))
        LockInk.GLASS -> Box { one(base.copy(color = Color(0x01FFFFFF), shadow = Shadow(Color(0x59000000), Offset(0f, 8f), 26f)))
            one(base.copy(brush = Brush.verticalGradient(0f to Color(0xF2FFFFFF), .42f to Color(0x7AFFFFFF), .58f to Color(0x52FFFFFF), 1f to Color(0xC9FFFFFF))))
            one(base.copy(color = Color(0xB8FFFFFF), drawStyle = Stroke(with(d) { 1.3.dp.toPx() }, join = StrokeJoin.Round))) }
        LockInk.BLEND -> one(base.copy(brush = Brush.verticalGradient(.25f to color, 1f to l.accent), shadow = Shadow(Color(0x40000000), Offset(0f, 4f), 16f)))
        LockInk.LINE -> one(base.copy(color = color, drawStyle = Stroke(with(d) { 2.4.dp.toPx() }, join = StrokeJoin.Round)))
    }
}
@Composable
private fun D(text: String, size: Number = 24, color: Color = LocalLetter.current.ink) = Big(size, text, color = color)

@Composable
fun FaceClock(look: LockLook, now: LocalDateTime, locale: Locale, wide: Boolean, text: TextAlign) {
    val l = LocalLetter.current; val m = look.made; val k = look.size / 100f; val ink = l.ink; val accent = l.accent
    fun f(p: String): String { return now.format(DateTimeFormatter.ofPattern(p, locale)) }
    val hm = f("HH:mm"); val h = f("HH"); val mm = f("mm"); val date = f("EEEE, d MMMM"); val small = if (wide) 1f else .8f
    val day = (now.hour * 60 + now.minute) / 1440f
    when (look.clock) {
        LockClock.DIGITAL -> { D(date); N(168 * small, hm, m) }
        LockClock.STACKED -> { N(160, h, m, line = .92f); N(160, mm, m, accent, .92f); D(date) }
        LockClock.ANALOG -> { Dial(true, ink, accent, Modifier.size((290 * k).dp)); Spacer(Modifier.height(10.dp)); D(date) }
        LockClock.WORDS -> { D(date); Big(82, spokenTime(now.hour, now.minute, malay), Modifier.widthIn(max = 720.dp), lines = 4, line = 1.04f, align = text) }
        LockClock.SMALL -> { N(66, hm, m); D(date, 17) }
        LockClock.GIANT -> { N(300 * small, hm, m, line = .86f); Spacer(Modifier.height(10.dp)); D(date) }
        LockClock.SPLIT -> Row(verticalAlignment = Alignment.CenterVertically) { N(200 * small, h, m); Column(Modifier.padding(horizontal = (26 * k).dp), Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) { D(f("EEE"), 20); Box(Modifier.size(2.dp, (46 * k).dp).background(accent)); D(f("d MMM"), 20) }; N(200 * small, mm, m) }
        LockClock.DUO -> { D(date); Row(verticalAlignment = Alignment.Bottom) { N(168 * small, h, m, font = rememberFont(look.font, 700)); Spacer(Modifier.width((14 * k).dp)); N(168 * small, mm, m, accent, font = rememberFont(look.font, 300)) } }
        LockClock.FOUR -> { Row(horizontalArrangement = Arrangement.spacedBy((22 * k).dp)) { h.forEach { N(180, "$it", m, line = .92f) } }; Row(horizontalArrangement = Arrangement.spacedBy((22 * k).dp)) { mm.forEach { N(180, "$it", m, accent, .92f) } }; D(date) }
        LockClock.FLIP -> { Row(horizontalArrangement = Arrangement.spacedBy((18 * k).dp)) { listOf(h, mm).forEach { v -> val shape = RoundedCornerShape((38 * k).dp); Box(Modifier.clip(shape).background(Brush.verticalGradient(listOf(Color(0x66FFFFFF), Color(0x2EFFFFFF)))).drawWithContent { drawContent(); drawLine(Color(0x40000000), Offset(0f, size.height / 2), Offset(size.width, size.height / 2), 2.dp.toPx()) }.padding(horizontal = (26 * k).dp, vertical = (18 * k).dp)) { N(150 * small, v, m) } } }; Spacer(Modifier.height(14.dp)); D(date) }
        LockClock.RING -> Box(Modifier.size((310 * k).dp), Alignment.Center) { Canvas(Modifier.fillMaxSize()) { val w = 10.dp.toPx(); val s = androidx.compose.ui.geometry.Size(size.width - w, size.height - w); drawArc(Color(0x3DFFFFFF), 0f, 360f, false, Offset(w / 2, w / 2), s, style = Stroke(w)); drawArc(accent, -90f, now.minute * 6f, false, Offset(w / 2, w / 2), s, style = Stroke(w, cap = StrokeCap.Round)) }
            Column(horizontalAlignment = Alignment.CenterHorizontally) { N(92, hm, m); D(f("EEE, d MMM"), 18) } }
        LockClock.BAR -> { N(150 * small, hm, m); D(date); Spacer(Modifier.height(12.dp)); Box(Modifier.size((430 * k).dp, 8.dp).clip(CircleShape).background(Color(0x40FFFFFF))) { Box(Modifier.fillMaxHeight().fillMaxWidth(day).clip(CircleShape).background(accent)) }; Spacer(Modifier.height(6.dp)); D(say("${Math.round(day * 100)}% of the day", "${Math.round(day * 100)}% hari ini"), 15) }
        LockClock.ARC -> { val r = 250 * k; Box(contentAlignment = Alignment.TopCenter) { ArcWords(date.uppercase(locale), Modifier.size((2 * r).dp, (70 * k).dp), (27 * k * .85f).dp); Box(Modifier.padding(top = (46 * k).dp)) { N(168 * small, hm, m) } } }
        LockClock.DOTS -> { N(200 * small, hm, m, font = rememberFont("Doto", 800)); D(date) }
        LockClock.WEEK -> { N(190 * small, f("EEE").uppercase(locale), m, line = .92f); Row(Modifier.padding(top = 6.dp), Arrangement.spacedBy((22 * k).dp)) { D(hm, 38); D(f("d MMMM"), 38, accent) } }
        // The digits are drawn out in height and take that room as well
        LockClock.TALL -> { D(date); Spacer(Modifier.height((18 * k).dp)); Box(Modifier.layout { m, c -> val p = m.measure(c); val high = (p.height * 1.62f).toInt(); layout(p.width, high) { p.place(0, (high - p.height) / 2) } }.graphicsLayer { scaleY = 1.62f }) { N(205 * small, hm, m, line = .84f) } }
        LockClock.PILL -> Row(Modifier.clip(CircleShape).background(Brush.verticalGradient(listOf(Color(0x59FFFFFF), Color(0x26FFFFFF)))).padding(horizontal = (36 * k).dp, vertical = (14 * k).dp), Arrangement.spacedBy((24 * k).dp), Alignment.CenterVertically) { N(74, hm, m); Box(Modifier.size(1.5.dp, (50 * k).dp).background(ink.copy(alpha = .5f))); D(f("EEE, d MMM"), 22) }
    }
}
/** The date on an arch above the time. */
@Composable
private fun ArcWords(text: String, modifier: Modifier, size: Dp) { val l = LocalLetter.current; val face = androidx.compose.ui.platform.LocalFontFamilyResolver.current.resolve(l.family).value as? android.graphics.Typeface
    Canvas(modifier) { val w = this.size.width; val up = this.size.height; val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { typeface = face; textSize = size.toPx(); color = l.ink.toArgb(); textAlign = android.graphics.Paint.Align.CENTER; letterSpacing = .06f; setShadowLayer(12f, 0f, 2f, 0x59000000) }
        val r = (w * w / 4 + up * up) / (2 * up); val cy = r + size.toPx(); val sweep = Math.toDegrees(Math.asin((w / 2 / r).toDouble().coerceAtMost(1.0))).toFloat()
        val path = android.graphics.Path().apply { addArc(w / 2 - r, cy - r, w / 2 + r, cy + r, -90f - sweep, sweep * 2) }; drawIntoCanvas { it.nativeCanvas.drawTextOnPath(text, path, 0f, 0f, p) } } }
