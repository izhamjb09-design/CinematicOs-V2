package com.cinematic.os

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

// ---- Hills: a wallpaper in layers ----

private class HillTones(val sky: List<Long>, val hills: List<Long>)
private val HILLS = mapOf("hill_day" to HillTones(listOf(0xFFF0C9AE, 0xFFD98F94, 0xFF7D5C93), listOf(0xFF6D4A7D, 0xFF4A3464, 0xFF2C2347)), "hill_film" to HillTones(listOf(0xFF4A1D2A, 0xFF2A1220, 0xFF120A14), listOf(0xFF331524, 0xFF1F0E1A, 0xFF0D070D)), "hill_game" to HillTones(listOf(0xFF2B1A78, 0xFF7A2F9C, 0xFFEC6A7C), listOf(0xFF48206F, 0xFF2D1652, 0xFF180C33)),
    "hill_study" to HillTones(listOf(0xFFF7E7C6, 0xFFF2C58D, 0xFFDD8F6C), listOf(0xFFB0675A, 0xFF7D4651, 0xFF4D2F43)), "hill_work" to HillTones(listOf(0xFFCFE2EE, 0xFF8FB4CF, 0xFF547A9E), listOf(0xFF3E6184, 0xFF2B4767, 0xFF1B2F49)), "hill_fun" to HillTones(listOf(0xFFFFB36B, 0xFFF0647A, 0xFF7C3B9E), listOf(0xFF8C2F73, 0xFF5C2263, 0xFF32164A)))
private val RIDGES = listOf(listOf(.70f, .50f, .675f, .5875f, .45f, .625f), listOf(.80f, .675f, .825f, .7375f, .65f, .7625f), listOf(.9125f, .8125f, .925f, .8625f, .825f, .8875f))
/** [shift]: how far each layer has moved, in pixels. [behind] is drawn between the sky and the hills. */
fun DrawScope.hills(id: String, light: Boolean = true, shift: (Int) -> Float = { 0f }, behind: (DrawScope.() -> Unit)? = null) { val t = HILLS[id] ?: return; val w = size.width; val h = size.height
    drawRect(Brush.linearGradient(t.sky.map { Color(it) }, Offset.Zero, Offset(w * .5f, h))); drawCircle(Color(t.sky[0]), minOf(w, h) * .156f, Offset(w * .727f, h * .41f), .75f); behind?.invoke(this)
    RIDGES.forEachIndexed { i, y -> val x = shift(i); val p = Path().apply { moveTo(-w * .1f + x, h * y[0]); cubicTo(w * .13f + x, h * y[1], w * .28f + x, h * y[2], w * .46f + x, h * y[3]); cubicTo(w * .66f + x, h * (y[3] * 2 - y[2]).coerceAtLeast(.3f), w * .82f + x, h * y[4], w * 1.1f + x, h * y[5]); lineTo(w * 1.1f + x, h * 1.05f); lineTo(-w * .1f + x, h * 1.05f); close() }; drawPath(p, Color(t.hills[i])) }
    // White words need a darker sky, dark words a lighter ground
    val sky = Color(t.sky[0]).luminance(); if (!light && sky > .2f) drawRect(Brush.verticalGradient(listOf(Color(0x7A150C1E), Color(0x4D150C1E)))) else if (light) drawRect(Color.White.copy(alpha = if (sky > .2f) .28f else 0f)) }
/** The hills behind a page: each layer answers the tilt by its distance, and the clock may stand between them. Drawn again only while the tablet is tilted and once a minute. */
@Composable
fun HillScene(id: String, clock: Boolean) { val kit = CinematicThemeEngine.kit; val n = if (clock && kit.far) rememberTime() else null; val c = androidx.compose.ui.platform.LocalContext.current; val skin = CinematicThemeEngine.now; val day = androidx.compose.material3.MaterialTheme.colorScheme.background.luminance() > .5f
    val face = remember(skin) { android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.WHITE; alpha = 236; textAlign = android.graphics.Paint.Align.CENTER; typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL) } }
    Canvas(Modifier.fillMaxSize()) { val k = kit.depth / 100f; hills(id, day, { i -> size.width * Tilt.dx * (i + 1) * 1.1f * k }) { if (n != null) { face.textSize = minOf(size.width * .27f, size.height * .42f); drawContext.canvas.nativeCanvas.drawText("%02d:%02d".format(n.hour, n.minute), size.width / 2, size.height * .56f, face) } } } }

// ---- Atmosphere ----

fun moodName(m: Int) = listOf(say("As it is", "Asal"), say("Warm", "Hangat"), say("Cool", "Sejuk"), say("Night", "Malam"), say("Soft", "Lembut"), say("Cinema", "Pawagam"))[m]
/** Light laid over a finished wallpaper. The blurred copies for the glass get the same, so panes and picture never differ. */
fun DrawScope.moodOver(m: Int) { when (m) { 1 -> { drawRect(Color(0x66FF9440), blendMode = BlendMode.Overlay); drawRect(Color(0x14FF8A3C)) }; 2 -> { drawRect(Color(0x803B7BFF), blendMode = BlendMode.Overlay); drawRect(Color(0x1A2F6BE0)) }; 3 -> drawRect(Color(0x8A04060F)); 4 -> { drawRect(Color(0x80808080), blendMode = BlendMode.Saturation); drawRect(Color(0x1AFFFFFF)) }
    5 -> { drawRect(Color(0x73000000), blendMode = BlendMode.Overlay); drawRect(Brush.radialGradient(listOf(Color.Transparent, Color(0xA6000000)), center, maxOf(size.width, size.height) * .72f)) } } }
fun ImageBitmap.mooded(m: Int): ImageBitmap { if (m == 0) return this; val out = ImageBitmap(width, height); val s = androidx.compose.ui.geometry.Size(width.toFloat(), height.toFloat()); val from = asAndroidBitmap().let { if (it.config == android.graphics.Bitmap.Config.HARDWARE) it.copy(android.graphics.Bitmap.Config.ARGB_8888, false) else it }.asImageBitmap()
    androidx.compose.ui.graphics.drawscope.CanvasDrawScope().draw(androidx.compose.ui.unit.Density(1f), androidx.compose.ui.unit.LayoutDirection.Ltr, Canvas(out), s) { drawImage(from); moodOver(m) }; return out }
/** Counts how often the screen was opened, for a wallpaper that changes with it. */
object Turns { var opened by mutableIntStateOf(0); var slept = false }

// ---- Scenes ----

/** The way to another scene from anywhere in the launcher. */
object SceneDoor { var now by mutableStateOf(Ambience.DAILY); var go: (Ambience) -> Unit = {} }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SceneRow(ink: Color, modifier: Modifier = Modifier) = Row(modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) { Ambience.entries.forEach { s -> GlassChip(s.title, SceneDoor.now == s, s.icon) { if (SceneDoor.now != s) SceneDoor.go(s) } } }

@Composable
fun ScenesPage(h: SetHost) { val t = tintOf(Tone.FOLLOW); val now = SceneDoor.now
    SetGroup(say("Scenes", "Suasana"), SetKind.OWN, say("One press changes wallpaper, widgets, dock, order of the apps, colour and speed of movement. What you change afterwards is kept for that scene. Daily is your Home as it is now.", "Sekali tekan tukar kertas dinding, widget, dok, susunan app, warna dan kelajuan gerakan. Apa yang awak ubah selepas itu disimpan untuk suasana itu. Harian ialah Home awak seperti sekarang.")) {
        Ambience.entries.chunked(2).forEach { row -> Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), Arrangement.spacedBy(14.dp)) { row.forEach { s -> val on = s == now
            Column(Modifier.weight(1f).clip(RoundedCornerShape(24.dp)).background(t.ink.copy(alpha = .07f)).then(if (on) Modifier.border(2.5.dp, t.accent, RoundedCornerShape(24.dp)) else Modifier).clickable { if (!on) SceneDoor.go(s) }.semantics(mergeDescendants = true) { contentDescription = s.title }.padding(12.dp), Arrangement.spacedBy(10.dp)) {
                Box(Modifier.fillMaxWidth().height(110.dp).clip(RoundedCornerShape(16.dp))) { Canvas(Modifier.fillMaxSize()) { hills(s.wall, false) } }; Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) { LineIcon(s.icon, t.ink, 20.dp); Say(s.title, 16, t.ink, weight = FontWeight.SemiBold) } } } } } }
    SetGroup(say("On the Normal Home", "Di Home Normal"), null, say("Hold an empty place on Home; the scenes are in the row at the top.", "Tekan lama tempat kosong di Home; suasana ada pada barisan di atas.")) { PanelRow(say("Which Home", "Pilihan Home"), if (h.prefs.normal.on) "Home Normal" else say("Cinematic. Widgets, dock and order show on the Normal Home", "Cinematic. Widget, dok dan susunan dipapar di Home Normal")) { h.go("nhome") } }
}

// ---- Trying a theme ----

/** A theme that is only tried: without a word it goes back to the one before. */
object TryOn { var was by mutableStateOf<Skin?>(null); var ends = 0L }
@Composable
fun BoxScope.TrialBar(put: (Skin) -> Unit) { val was = TryOn.was ?: return; var left by remember(was) { mutableIntStateOf(20) }
    LaunchedEffect(was) { while (true) { left = ((TryOn.ends - android.os.SystemClock.elapsedRealtime() + 999) / 1000).toInt(); if (left <= 0) { TryOn.was = null; put(was); break }; delay(250) } }
    Row(Modifier.align(Alignment.BottomCenter).padding(bottom = 26.dp).clip(CircleShape).background(Color(0xF2141318)).border(1.dp, Color(0x33FFFFFF), CircleShape).padding(start = 22.dp, end = 10.dp, top = 9.dp, bottom = 9.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Say(say("Trying ", "Mencuba ") + CinematicThemeEngine.now.title + "  ·  ${left}s", 15, Color.White)
        @Composable fun key(n: String, main: Boolean, act: () -> Unit) = Box(Modifier.height(42.dp).clip(CircleShape).background(if (main) Color.White else Color(0x2EFFFFFF)).clickable(onClick = act).padding(horizontal = 18.dp), Alignment.Center) { Say(n, 15, if (main) Color(0xFF15151A) else Color.White) }
        key(say("Go back", "Balik asal"), false) { TryOn.was = null; put(was) }; key(say("Keep it", "Guna tema ini"), true) { TryOn.was = null } } }
