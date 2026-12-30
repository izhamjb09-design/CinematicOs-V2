package com.cinematic.os

import android.content.Context
import android.net.TrafficStats
import android.telephony.TelephonyManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/*
 * The signs of the bar at the top, drawn for each of the four identities. Every sign shows what Android reports: strength, speed, charge and mode. What the tablet does
 * not have, as a SIM card, is not drawn.
 */

private const val BOLT = "M13 2 5 13h5l-1 9 9-12h-6z"
private const val LEAF = "M4 19C4 9 10 5 20 4c0 10-4 15-12 14C6.500 18 5 19 4 21z"
private fun path(t: String) = PathParser().parsePathString(t).toPath()

/** Bytes per second in and out; read every two seconds while it is on the screen and only when a sign needs it. */
@Composable
private fun rememberFlow(on: Boolean): Pair<Long, Long> { var v by remember { mutableStateOf(0L to 0L) }
    if (on) WhileVisible(Unit) { var a = TrafficStats.getTotalRxBytes(); var b = TrafficStats.getTotalTxBytes(); while (true) { delay(2000); val x = TrafficStats.getTotalRxBytes(); val y = TrafficStats.getTotalTxBytes(); v = ((x - a).coerceAtLeast(0) / 2) to ((y - b).coerceAtLeast(0) / 2); a = x; b = y } }
    return v }
/** Bars of the mobile network, 0 to 4; null without a SIM card that is ready. */
@Composable
private fun rememberSim(): Int? { val c = LocalContext.current; var v by remember { mutableStateOf<Int?>(null) }
    WhileVisible(Unit) { while (true) { v = runCatching { val m = c.getSystemService(TelephonyManager::class.java); if (m.simState == TelephonyManager.SIM_STATE_READY) (m.signalStrength?.level ?: 0).coerceIn(0, 4) else null }.getOrNull(); delay(8000) } }
    return v }
/** The generation of the Wi-Fi, 4 to 7, where Android tells it; otherwise 0. */
private fun generation(c: Context): Int = if (android.os.Build.VERSION.SDK_INT < 30) 0 else runCatching { @Suppress("DEPRECATION") when (c.applicationContext.getSystemService(android.net.wifi.WifiManager::class.java).connectionInfo.wifiStandard) { 4 -> 4; 5 -> 5; 6 -> 6; 8 -> 7; else -> 0 } }.getOrDefault(0)
@Composable
private fun rememberMuted(): Int { val c = LocalContext.current; var v by remember { mutableIntStateOf(2) }; val a = remember { c.getSystemService(android.media.AudioManager::class.java) }
    WhileVisible(Unit) { while (true) { v = a.ringerMode; delay(3000) } }; return v }

/** All signs beside the clock. [high] is the height of one sign. */
@Composable
fun Signs(ink: Color, high: Dp, modifier: Modifier = Modifier, blue: Boolean = false) { val kit = LocalKit.current; val skin = CinematicThemeEngine.now; val c = LocalContext.current; val h = high * (kit.signSize / 100f); val w = kit.signWeight.toFloat(); val s = CinematicPerformanceEngine.signs; val wifi = rememberWifi()
    val flow = rememberFlow(kit.has(MARK_SPEED) || skin == Skin.ONEUI && wifi > 0); val sim = if (kit.has(MARK_SIM)) rememberSim() else null; val quiet = if (kit.has(MARK_MUTE)) rememberMuted() else 2; val gen = remember(wifi) { if (skin == Skin.ONEUI && wifi > 0) generation(c) else 0 }
    val face = rememberFont("Inter", (430 + 70 * kit.signWeight).coerceAtMost(900)); @Composable fun word(t: String, size: Dp, m: Modifier = Modifier, line: Float = 1f) { val k = with(androidx.compose.ui.platform.LocalDensity.current) { size.toSp() }; Text(t, m, color = ink, textAlign = TextAlign.End, softWrap = false, style = TextStyle(fontFamily = face, fontSize = k, lineHeight = k * line, fontFeatureSettings = "tnum")) }
    Row(modifier, Arrangement.spacedBy(h * .42f), Alignment.CenterVertically) {
        if (quiet != 2) MuteSign(ink, h, w, quiet == 1)
        if (blue && kit.has(MARK_BLUE)) BlueSign(ink, h, w, skin == Skin.NOTHING)
        if (kit.has(MARK_SPEED)) word(speedText(flow.first + flow.second), h * .5f, line = 1.06f)
        if (skin == Skin.IOS && sim != null) SimSign(sim, ink, h, w)
        WifiSign(wifi, ink, h, w, gen, flow)
        if (skin != Skin.IOS && sim != null) SimSign(sim, ink, h, w)
        if (s.battery in 0..100) { val beside = kit.percent == 2 || kit.percent == 1 && (skin == Skin.NOTHING || skin == Skin.ORIGINAL)
            val body: @Composable () -> Unit = { BatterySign(s.battery, s.charging, s.powerSave, ink, h, w, kit.percent == 1 && !beside) }; val number: @Composable () -> Unit = { word(if (skin == Skin.NOTHING) "${s.battery}" else "${s.battery}%", h * if (skin == Skin.NOTHING) .95f else .74f) }
            Row(horizontalArrangement = Arrangement.spacedBy(h * .22f), verticalAlignment = Alignment.CenterVertically) { if (beside && skin == Skin.IOS) number(); body(); if (beside && skin != Skin.IOS) number() } } } }

@Composable
fun WifiSign(bars: Int, ink: Color, h: Dp, w: Float, gen: Int = 0, flow: Pair<Long, Long> = 0L to 0L) { val skin = CinematicThemeEngine.now; val face = rememberFont("Inter", 800)
    Canvas(Modifier.size(h * (if (skin == Skin.ONEUI) 1.36f else 1.28f), h * .96f).semantics { contentDescription = when (bars) { 0 -> say("No Wi-Fi", "Tiada Wi-Fi"); 1 -> say("Wi-Fi, weak", "Wi-Fi, lemah"); 2 -> say("Wi-Fi, fair", "Wi-Fi, sederhana"); else -> say("Wi-Fi, strong", "Wi-Fi, kuat") } }) { fun lit(n: Int) = ink.copy(alpha = ink.alpha * if (bars >= n) 1f else .34f)
        if (skin == Skin.IOS || skin == Skin.ORIGINAL) { val k = minOf(size.width / 27f, size.height / 20f); translate((size.width - 27f * k) / 2, (size.height - 20f * k) / 2) { scale(k, Offset.Zero) { val line = Stroke(1.9f + w * .6f)
            drawPath(Path().apply { moveTo(13.5f, 19.4f); lineTo(9.7f, 15.5f); quadraticBezierTo(13.5f, 12.1f, 17.3f, 15.5f); close() }, lit(1)); drawArc(lit(2), 225f, 90f, false, Offset(3.8f, 9.6f), Size(19.4f, 19.4f), style = line); drawArc(lit(3), 225f, 90f, false, Offset(-2.6f, 3.2f), Size(32.2f, 32.2f), style = line)
            if (bars == 0) drawLine(ink, Offset(4f, 1.5f), Offset(23f, 19f), 2.2f, StrokeCap.Round) } } }
        else { val one = skin == Skin.ONEUI; val k = minOf(size.width / 36f, size.height / 25f); translate((size.width - 36f * k) / 2, -4.6f * k) { scale(k, Offset.Zero) { val o = if (one) 1f else 0f; val m = Offset(18f, 24.5f + o); fun ring(r: Float, n: Int) = drawArc(lit(n), 223.4f, 93.2f, false, Offset(m.x - r, m.y - r), Size(r * 2, r * 2), style = Stroke((1.5f + w * .42f) * if (one) .85f else 1.35f, cap = if (one) StrokeCap.Round else StrokeCap.Butt))
            if (one) { val cut = Path().apply { if (gen > 0) addRect(Rect(26.5f, 0f, 44f, 15.5f)); addRoundRect(RoundRect(21.5f, 17.5f, 37.5f, 31.5f, CornerRadius(3f))) }; clipPath(cut, ClipOp.Difference) { ring(16f, 3); ring(10.4f, 2); drawCircle(lit(1), 1.4f + w * .35f, Offset(18f, 24.5f)) }
                fun arrow(x: Float, up: Boolean, on: Boolean) { val a = ink.copy(alpha = ink.alpha * if (on) 1f else .42f); drawLine(a, Offset(x, 21f), Offset(x, 28f), 1.5f, StrokeCap.Round); val y = if (up) 21f else 28f; val d = if (up) 2.4f else -2.4f; drawLine(a, Offset(x - 2.2f, y + d), Offset(x, y), 1.5f, StrokeCap.Round); drawLine(a, Offset(x + 2.2f, y + d), Offset(x, y), 1.5f, StrokeCap.Round) }
                if (bars > 0) { arrow(25f, false, flow.first > 512); arrow(31f, true, flow.second > 512) }
                if (gen > 0) drawContext.canvas.nativeCanvas.drawText("$gen", 31.5f, 15f, android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { textSize = 13.5f; textAlign = android.graphics.Paint.Align.CENTER; color = ink.toArgb(); typeface = Faces.of(face) }) }
            else { ring(16f, 3); ring(10.4f, 2); drawPath(path("M18 27 13.6 22.4 A6.4 6.4 0 0 1 22.4 22.4 Z"), lit(1)) }
            if (bars == 0) drawLine(ink, Offset(6f, 8f), Offset(30f, 28f), 2.2f, StrokeCap.Round) } } } } }

/** Four bars of the mobile network. */
@Composable
private fun SimSign(level: Int, ink: Color, h: Dp, w: Float) { val skin = CinematicThemeEngine.now
    Canvas(Modifier.size(h * 1.05f, h).semantics { contentDescription = say("Mobile network, $level of 4", "Rangkaian mudah alih, $level daripada 4") }) { val k = size.width / 30f; scale(k, Offset.Zero) { val bw = if (skin == Skin.ONEUI) 1.6f + w * .35f else 2.4f + w * .55f; val r = if (skin == Skin.NOTHING) 0f else bw / 2
        repeat(4) { i -> val hh = when (skin) { Skin.IOS -> 9f + i * 4.4f; Skin.ONEUI -> 5f + i * 5f; else -> 8f + i * 5f }; drawRoundRect(ink.copy(alpha = ink.alpha * if (i < level) 1f else .34f), Offset(2f + i * 7f, 25f - hh), Size(bw, hh), CornerRadius(r)) } } } }
@Composable
private fun BlueSign(ink: Color, h: Dp, w: Float, dots: Boolean) = Canvas(Modifier.size(h).semantics { contentDescription = "Bluetooth" }) { scale(size.width / 24f, Offset.Zero) { drawPath(path("M7 7l10 10-5 4.5V2.5L17 7 7 17"), ink, style = Stroke(1.3f + w * .35f, cap = StrokeCap.Round, join = StrokeJoin.Round)); if (dots) { drawCircle(ink, 1.7f, Offset(3.5f, 12f)); drawCircle(ink, 1.7f, Offset(20.5f, 12f)) } } }
@Composable
private fun MuteSign(ink: Color, h: Dp, w: Float, shakes: Boolean) = Canvas(Modifier.size(h).semantics { contentDescription = if (shakes) say("Vibrate", "Getar") else say("Silent", "Senyap") }) { scale(size.width / 24f, Offset.Zero) { val s = Stroke(1f + w * .35f, cap = StrokeCap.Round, join = StrokeJoin.Round); val p = path("M4 9v6h4l6 5V4L8 9z"); drawPath(p, ink); drawPath(p, ink, style = s)
    if (shakes) drawPath(path("M18 6l2 2.4-2 2.4 2 2.4-2 2.4 2 2.4"), ink, style = s) else { drawLine(ink, Offset(3f, 3f), Offset(21f, 21f), 1.4f + w * .3f, StrokeCap.Round) } } }

/** The charge. [inside]: the number stands in the battery and is cut out of it, so the wallpaper shows through. */
@Composable
fun BatterySign(level: Int, charging: Boolean, saving: Boolean, ink: Color, h: Dp, w: Float, inside: Boolean) { val skin = CinematicThemeEngine.now; val face = rememberFont("Inter", (520 + 70 * w.toInt()).coerceAtMost(900)); val dark = ink.luminance() < .5f
    val sign = if (charging) BOLT else if (saving) LEAF else null; val low = level <= 5 && !charging; val wide = when (skin) { Skin.IOS -> 63f; Skin.NOTHING -> 49f; Skin.ONEUI -> if ((sign != null || low) && inside) 74f else 58f; else -> 57f }; val tall = when (skin) { Skin.NOTHING -> 28f; Skin.ONEUI -> 31f; else -> 30f }
    Canvas(Modifier.size(h * (wide / tall), h).semantics { contentDescription = say("Battery $level%", "Bateri $level%") + (if (charging) say(", charging", ", mengecas") else "") + if (saving) say(", power saving", ", penjimat kuasa") else "" }) { scale(size.height / tall, Offset.Zero) { val part = level / 100f; val rest = ink.copy(alpha = ink.alpha * .46f)
        fun number(x: Float, y: Float, size: Float, mode: BlendMode) = drawContext.canvas.nativeCanvas.drawText("$level", x, y, android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { textSize = size; textAlign = android.graphics.Paint.Align.CENTER; typeface = Faces.of(face); color = android.graphics.Color.BLACK; if (mode == BlendMode.DstOut) xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.DST_OUT) })
        fun layer(draw: () -> Unit) { drawContext.canvas.saveLayer(Rect(0f, 0f, wide, tall), Paint()); draw(); drawContext.canvas.restore() }
        when (skin) {
            Skin.IOS -> { val full = if (charging) Color(0xFF34C759) else if (saving) Color(0xFFFFD60A) else if (level <= 20) Color(0xFFFF453A) else ink
                layer { clipPath(Path().apply { addRoundRect(RoundRect(1f, 1f, 55f, 29f, CornerRadius(9.5f))) }) { drawRect(rest, Offset(1f, 0f), Size(54f, 30f)); drawRect(full, Offset(1f, 0f), Size(54f * part, 30f)) }; if (inside) number(28f, 22.2f, 19f, BlendMode.DstOut) }
                drawPath(path("M57.5 10v10q4-1.5 4-5t-4-5z"), rest); if (charging && !inside) translate(16f, 3f) { drawPath(path(BOLT), Color.White) } }
            Skin.NOTHING -> { val full = if (charging) Color(0xFF1F9D3A) else if (saving) Color(0xFFF2B705) else if (level <= 20) Color(0xFFD81921) else ink; val t = 1.6f + w * .5f
                layer { drawRoundRect(ink, Offset(3f, 4f), Size(36f, 20f), CornerRadius(4.5f), style = Stroke(t)); drawRoundRect(full, Offset(3f + t, 4f + t), Size(((36f - 2 * t) * part).coerceAtLeast(1f), 20f - 2 * t), CornerRadius(1.5f))
                    if (charging) translate(26f, 1f) { val b = path(BOLT); drawPath(b, Color.Black, style = Stroke(3.6f, join = StrokeJoin.Round), blendMode = BlendMode.DstOut); drawPath(b, ink) } else drawRoundRect(ink, Offset(41.5f, 10f), Size(3.6f, 8f), CornerRadius(1.5f)) } }
            Skin.ONEUI -> { val full = if (charging) (if (dark) Color(0xFF1DB954) else Color(0xFF25E23B)) else if (saving) Color(0xFF3FCFA4) else if (level <= 15) Color(0xFFFF2B20) else ink; val at = if ((sign != null || low) && inside) wide / 2 + 11f else wide / 2
                layer { clipPath(Path().apply { addRoundRect(RoundRect(0f, 0f, wide, 31f, CornerRadius(15.5f))) }) { drawRect(rest, size = Size(wide, 31f)); if (!low) drawRect(full, size = Size(wide * part, 31f)) }
                    if (inside) number(at, 23.3f, 21.5f, BlendMode.DstOut); if (sign != null) translate(if (inside) 9f else wide / 2 - 11f, 4.5f) { scale(.92f, Offset.Zero) { drawPath(path(sign), Color.Black, blendMode = BlendMode.DstOut) } } }
                if (low) { val x = if (inside) 18f else wide / 2; drawLine(Color(0xFFE01B12), Offset(x, 7f), Offset(x, 18f), 3.6f, StrokeCap.Round); drawCircle(Color(0xFFE01B12), 2f, Offset(x, 23.5f)) } }
            Skin.ORIGINAL -> { val full = if (charging) CinematicThemeEngine.good else if (level <= 20) Color(0xFFFF7A5C) else if (dark) Color(0xFFB07A35) else Color(0xFFE8C08A); drawRoundRect(ink.copy(alpha = .72f), Offset(2f, 3f), Size(48f, 24f), CornerRadius(12f), style = Stroke(1.2f + w * .3f)); drawRoundRect(full, Offset(6f, 7f), Size((40f * part).coerceAtLeast(8f), 16f), CornerRadius(8f)); if (charging) translate(15f, 3f) { drawPath(path(BOLT), ink) } } } } } }

/** Android's own typeface behind a font of Compose, for words that are drawn. */
object Faces { private val kept = HashMap<androidx.compose.ui.text.font.FontFamily, android.graphics.Typeface?>()
    fun of(f: androidx.compose.ui.text.font.FontFamily): android.graphics.Typeface? = kept.getOrPut(f) { OwnFonts.face(f) } }

// ---- Settings ----

/** The bar at the top and the clock of the Normal Home, for the theme that is on. */
@Composable
fun TopPage(h: SetHost) { val k = h.kit; val skin = LocalLook.current.skin; val t = tintOf(Tone.FOLLOW)
    SetGroup(skin.title, SetKind.OWN, say("Each theme keeps its own choice.", "Setiap tema simpan pilihannya sendiri.")) { Box(Modifier.fillMaxWidth().padding(vertical = 14.dp), Alignment.Center) { Signs(t.ink, 24.dp, blue = true) } }
    SetGroup(say("Signs of the bar", "Ikon bar atas"), SetKind.OWN) { SetSlider(say("Thickness", "Ketebalan"), k.signWeight, 1..5, "") { h.kit(k.copy(signWeight = it)) }; SetSlider(say("Size", "Saiz"), k.signSize, 80..140) { h.kit(k.copy(signSize = it)) }
        @Composable fun mark(n: String, note: String, m: Int) = PanelSwitch(n, note, k.has(m)) { h.kit(k.copy(marks = if (it) k.marks or m else k.marks and m.inv())) }
        mark(say("Mobile network", "Isyarat SIM"), say("Only with a SIM card", "Hanya bila ada kad SIM"), MARK_SIM); mark("Bluetooth", say("While it is on", "Semasa ia hidup"), MARK_BLUE); mark(say("Speed of the internet", "Kelajuan internet"), say("Read every two seconds", "Dibaca setiap dua saat"), MARK_SPEED); mark(say("Silent and vibrate", "Senyap dan getar"), say("While the tablet is silent", "Semasa tablet senyap"), MARK_MUTE) }
    SetGroup(say("Battery percentage", "Peratus bateri"), SetKind.OWN) { val two = skin == Skin.NOTHING || skin == Skin.ORIGINAL; PanelChoice(say("Number", "Nombor"), if (two) listOf(say("None", "Tiada"), say("Show", "Papar")) else listOf(say("None", "Tiada"), say("Inside", "Dalam bateri"), say("Beside", "Di sebelah")), if (two) minOf(k.percent, 1) else k.percent) { h.kit(k.copy(percent = it)) } }
    SetGroup(say("Clock of the Normal Home", "Jam Home Normal"), SetKind.OWN) { SetSlider(say("Thickness", "Ketebalan"), k.weight(skin), 100..900, "") { h.kit(k.copy(clockWeight = it)) }; SetSlider(say("Size", "Saiz"), k.clockSize, 70..120) { h.kit(k.copy(clockSize = it)) } }
    ResetRow(say("Signs and clock of this theme as they were first.", "Ikon bar dan jam tema ini seperti asal.")) { val d = Kit.first(skin); h.kit(k.copy(signWeight = d.signWeight, signSize = d.signSize, marks = d.marks, percent = d.percent, clockWeight = d.clockWeight, clockSize = d.clockSize)) } }
