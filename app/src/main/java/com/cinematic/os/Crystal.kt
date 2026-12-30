package com.cinematic.os

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.FocusInteraction
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/*
 * The liquid glass itself. Android 10 and 11 cannot blur what lies behind a view, so the wallpaper is blurred once beforehand and every pane shows the part
 * of it that it covers. Nothing has to be blurred while something moves.
 */

val LocalLook = compositionLocalOf { GlassLook() }
/** The wallpaper behind this page, small and blurred. Null where nothing known lies behind. */
val LocalBehind = compositionLocalOf<ImageBitmap?> { null }
/** Something that moves lies behind: a film, a song, the Kids page. The glass stays thin there, so that it can be seen. */
val LocalAir = compositionLocalOf { false }

// ---- Wallpapers ----

enum class Part { FULL, SMALL, FRONT, SMALLFRONT }
object Walls {
    /** The pictures used last. Large ones live in the memory of the graphics chip. */
    private val kept = LinkedHashMap<String, ImageBitmap>(8, .75f, true)
    @Synchronized fun peek(key: String) = kept[key]
    @Synchronized private fun keep(key: String, b: ImageBitmap): ImageBitmap { kept[key] = b; val large = kept.keys.filter { it.endsWith("FULL") || it.endsWith("FRONT") && !it.endsWith("SMALLFRONT") }; if (large.size > 3) kept.remove(large.first()); val small = kept.keys.filter { it !in large }; if (small.size > 60) kept.remove(small.first()); return b }
    @Synchronized fun trim() { kept.keys.filter { !it.endsWith("SMALL") }.toList().forEach(kept::remove) }

    private fun hard(small: Boolean) = BitmapFactory.Options().apply { inScaled = false; if (!small) inPreferredConfig = Bitmap.Config.HARDWARE }
    fun read(c: Context, id: String, part: Part): ImageBitmap? {
        peek("$id|$part")?.let { return it }
        val small = part == Part.SMALL || part == Part.SMALLFRONT
        val b: Bitmap? = runCatching {
            when {
                id.startsWith("own:") -> if (part == Part.FRONT || part == Part.SMALLFRONT) null else ImageDecoder.decodeBitmap(ImageDecoder.createSource(c.contentResolver, Uri.parse(id.drop(4)))) { d, info, _ ->
                    val s = c.resources.displayMetrics; val k = if (small) 400f / info.size.width else maxOf(s.widthPixels.toFloat() / info.size.width, s.heightPixels.toFloat() / info.size.height)
                    if (k < 1f) d.setTargetSize((info.size.width * k).toInt().coerceAtLeast(1), (info.size.height * k).toInt().coerceAtLeast(1)); if (small) d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE }
                isRoom(id) && !small -> if (part == Part.FRONT) null else { val from = if (id == "room") ImageDecoder.createSource(c.resources, R.drawable.room) else ImageDecoder.createSource(c.assets, "walls/$id.jpg")
                    // The files are 3840 points wide. They are read as large as this screen shows them, with room for the tilt
                    ImageDecoder.decodeBitmap(from) { d, info, _ -> val s = c.resources.displayMetrics; val k = maxOf(maxOf(s.widthPixels, s.heightPixels).toFloat() / info.size.width, minOf(s.widthPixels, s.heightPixels).toFloat() / info.size.height) * 1.08f
                        if (k < 1f) d.setTargetSize((info.size.width * k).toInt(), (info.size.height * k).toInt()) } }
                id == "room" -> if (part == Part.SMALLFRONT) null else BitmapFactory.decodeResource(c.resources, R.drawable.room, hard(small).apply { inSampleSize = 8 })
                paper(id)?.painted != true || (part == Part.FRONT || part == Part.SMALLFRONT) && paper(id)?.front != true -> null
                else -> c.assets.open("walls/" + when (part) { Part.FULL -> "$id.jpg"; Part.SMALL -> "s_$id.jpg"; Part.FRONT -> "${id}_f.webp"; Part.SMALLFRONT -> "s_${id}_f.webp" }).use { BitmapFactory.decodeStream(it, null, hard(small)) }
            }
        }.getOrNull()
        return b?.asImageBitmap()?.let { keep("$id|$part", it) }
    }
    /** 200 points wide, blurred, with the veil that lies over the wallpaper of a page already in it. */
    fun soft(c: Context, id: String, blur: Int, veil: Int): ImageBitmap? {
        val key = "$id|soft|$blur|$veil"; peek(key)?.let { return it }
        return runCatching {
            val w = 200; val h = 125; val a = IntArray(w * h)
            val from = read(c, id, Part.SMALL)?.asAndroidBitmap()
            if (from != null) {
                // The middle of the picture, as a landscape screen shows it
                val s = maxOf(w.toFloat() / from.width, h.toFloat() / from.height); val part = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                android.graphics.Canvas(part).drawBitmap(from, android.graphics.Matrix().apply { setScale(s, s); postTranslate((w - from.width * s) / 2, (h - from.height * s) / 2) }, android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG)); part.getPixels(a, 0, w, 0, 0, w, h)
            } else { val rows = when (id) { "night" -> listOf(0x0C1330, 0x2B2C5A, 0x6A4A6B, 0x1A1426); "mist" -> listOf(0xCFD8DF, 0x8FA0AE, 0x4E6070, 0x26323C); else -> listOf(0x1C2A55, 0x10141F, 0x1A2348) }
                for (y in 0 until h) { val p = y * (rows.size - 1f) / (h - 1); val i = p.toInt().coerceAtMost(rows.size - 2); val v = blend(rows[i], rows[i + 1], p - i) or (0xFF shl 24); for (x in 0 until w) a[y * w + x] = v } }
            val b = IntArray(w * h); val r = blurOf(blur) / 2 + 1
            repeat(3) { blurPass(a, b, w, h, r); blurPass(b, a, h, w, r) }
            val k = (veil ushr 24) / 255f; if (k > 0f) for (i in a.indices) a[i] = blend(a[i] and 0xFFFFFF, veil and 0xFFFFFF, k) or (0xFF shl 24)
            keep(key, Bitmap.createBitmap(a, w, h, Bitmap.Config.ARGB_8888).asImageBitmap())
        }.getOrNull()
    }
}
@Composable
fun rememberPaper(id: String, part: Part): ImageBitmap? { val c = LocalContext.current; val first = remember(id, part) { Walls.peek("$id|$part") }
    val now = first ?: if (part == Part.SMALL && !id.startsWith("own:")) remember(id) { Walls.read(c.applicationContext, id, part) } else null // Small ones are read at once: a page never begins with an empty wall
    return produceState(now, id, part) { value = Walls.peek("$id|$part") ?: withContext(Dispatchers.IO) { Walls.read(c.applicationContext, id, part) } }.value }
/** Wallpapers that are drawn from colours, so they follow the theme at once. */
val DRAWN = setOf("theme", "oneui", "dots", "liquid") + PAPERS.map { it.id }.filter { it.startsWith("one_") || it.startsWith("not_") || it.startsWith("ios_") || it.startsWith("cin_") || it.startsWith("hill_") }
/** What a drawn wallpaper is drawn with. The one in the colours of the theme is always deep, because the clock of the lock screen stands on it in white. */
private class Paint9(val light: Boolean, val ground: Color, val accent: Color)
@Composable
private fun rememberPaint(id: String): Paint9 { val s = MaterialTheme.colorScheme; val top = LocalThemeTop.current; val light = s.background.luminance() > .5f
    return remember(id, light, top, s.primary) { if (id != "theme") Paint9(light, top, s.primary) else if (top.luminance() > .4f) Paint9(false, lerp(s.primary, Color.Black, .55f), lerp(s.primary, Color.White, .35f)) else Paint9(false, top, s.primary) } }
private fun DrawScope.drawn(id: String, p: Paint9) = if (id == "theme") themePaper(p.ground, p.accent, p.light) else skinPaper(id, p.light)
/** The wallpaper as it is, for the edge of clear glass. A drawn one is drawn into a picture once. */
@Composable
fun rememberSharp(id: String): ImageBitmap? { val m = CinematicThemeEngine.kit.mood; val b = sharpOf9(id); return remember(b, m) { b?.mooded(m) } }
@Composable
private fun sharpOf9(id: String): ImageBitmap? { if (id !in DRAWN) return rememberPaper(id, Part.FULL); val p = rememberPaint(id); val skin = CinematicThemeEngine.now; val v = LocalView.current.rootView; val d = LocalContext.current.resources.displayMetrics; val wide = (if (v.width > 0) v.width else d.widthPixels) / 2; val high = (if (v.height > 0) v.height else d.heightPixels) / 2
    return remember(id, p, skin, wide, high) { ImageBitmap(wide, high).also { b -> androidx.compose.ui.graphics.drawscope.CanvasDrawScope().draw(androidx.compose.ui.unit.Density(d.density / 2), androidx.compose.ui.unit.LayoutDirection.Ltr, Canvas(b), Size(wide.toFloat(), high.toFloat())) { drawn(id, p) } } } }
@Composable
fun rememberSoft(id: String, veil: Color): ImageBitmap? { val m = CinematicThemeEngine.kit.mood; val b = softOf9(id, veil); return remember(b, m) { b?.mooded(m) } }
@Composable
private fun softOf9(id: String, veil: Color): ImageBitmap? { if (id in DRAWN) { val p = rememberPaint(id); val skin = CinematicThemeEngine.now
        return remember(id, p, skin) { ImageBitmap(200, 125).also { b -> androidx.compose.ui.graphics.drawscope.CanvasDrawScope().draw(androidx.compose.ui.unit.Density(1f), androidx.compose.ui.unit.LayoutDirection.Ltr, Canvas(b), Size(200f, 125f)) { drawn(id, p) } } } }
    return softOf(id, veil) }
@Composable
private fun softOf(id: String, veil: Color): ImageBitmap? { val c = LocalContext.current; val blur = LocalLook.current.blur; val v = veil.toArgb()
    return produceState(remember(id, blur, v) { Walls.peek("$id|soft|$blur|$v") ?: if (id.startsWith("own:")) null else Walls.soft(c.applicationContext, id, blur, v) }, id, blur, v) { value = withContext(Dispatchers.Default) { Walls.soft(c.applicationContext, id, blur, v) } }.value }

/** One wallpaper, filling its frame. [small] for the choices, where a small picture is enough. */
@Composable
fun PaperPicture(id: String, modifier: Modifier = Modifier, small: Boolean = false) {
    val known = paper(id); val t = tintOf(Tone.DARK)
    if (id in DRAWN) { val p = rememberPaint(id); Canvas(modifier.fillMaxSize()) { drawn(id, p) } }
    else if (known != null && !known.painted && id != "room") Canvas(modifier.fillMaxSize()) { plainPaper(id, t) }
    else { val less = rememberPaper(id, Part.SMALL); val full = if (small) null else rememberPaper(id, Part.FULL)
        (full ?: less)?.let { Image(it, null, modifier.fillMaxSize(), contentScale = ContentScale.Crop, filterQuality = FilterQuality.Medium) } ?: Box(modifier.fillMaxSize().background(Color(0xFF12151F))) }
}
private val stars = List(70) { val r = kotlin.random.Random(it * 31 + 7); Triple(r.nextFloat(), r.nextFloat() * .55f, .5f + r.nextFloat()) }
fun DrawScope.plainPaper(id: String, t: Tint) = when (id) {
    "night" -> { drawRect(Brush.verticalGradient(listOf(Color(0xFF0C1330), Color(0xFF2B2C5A), Color(0xFF6A4A6B), Color(0xFF1A1426)))); stars.forEach { (x, y, r) -> drawCircle(Color.White.copy(alpha = .75f), r * size.minDimension / 720f, Offset(x * size.width, y * size.height)) }
        val o = Offset(size.width * .57f, size.height * .21f); drawCircle(Color(0x30FDF3D7), size.minDimension * .085f, o); drawCircle(Color(0xFFFDF3D7), size.minDimension * .05f, o) }
    "mist" -> drawRect(Brush.verticalGradient(0f to Color(0xFFCFD8DF), .45f to Color(0xFF8FA0AE), .7f to Color(0xFF4E6070), 1f to Color(0xFF26323C)))
    else -> { drawRect(Color(0xFF0A0C14)); drawRect(Brush.radialGradient(listOf(t.strong, Color.Transparent), Offset(size.width * .15f, size.height * .1f), size.width * .75f)); drawRect(Brush.radialGradient(listOf(t.deep, Color.Transparent), Offset(size.width * .9f, size.height * .95f), size.width * .7f)) }
}

/** Whether the living background may move now. */
@Composable
fun alive(): Boolean = LocalLook.current.live > 0 && !LocalLook.current.classic && LocalPerf.current.moving && !still
/** Goes softly there and back between 0 and 1. */
fun wave(v: Float) = .5f - .5f * cos(v * 2 * PI.toFloat())
/**
 * Where the drifting wallpaper of the page in front stands now, so that the bent edge of the glass shows the very place behind it. It goes in steps of about a pixel:
 * the panes are drawn again about once a second for it, not with every picture.
 */
object Drift { private val pages = mutableStateListOf<State<Float>>()
    private val step by derivedStateOf { pages.lastOrNull()?.let { kotlin.math.round(it.value * 64f) / 64f } }
    val more get() = step?.let { .03f + .05f * it } ?: 0f; val dx get() = step?.let { -.02f * it } ?: 0f; val dy get() = step?.let { .012f * it } ?: 0f
    fun add(s: State<Float>) { pages += s }
    fun drop(s: State<Float>) { pages -= s } }
/** A slow drift, done by moving the finished picture only. [glass]: panes stand in front of this picture. */
@Composable
fun Modifier.drift(on: Boolean, millis: Int = 92_000, glass: Boolean = false): Modifier { val loop = rememberSlowLoop(millis, on); val stand = remember(loop) { derivedStateOf { loop?.value?.let(::wave) ?: 0f } }
    if (glass) DisposableEffect(stand) { Drift.add(stand); onDispose { Drift.drop(stand) } }
    return graphicsLayer { val k = stand.value; val more = Tilt.room - 1f; scaleX = 1.03f + more + .05f * k; scaleY = scaleX; translationX = size.width * (Tilt.dx - .02f * k); translationY = size.height * (Tilt.dy + .012f * k) } }

private fun veil(light: Boolean) = if (light) Color(0x70FFFFFF) else Color(0x3D05071A)
/** A page on the wallpaper: the picture, a veil that keeps words readable, slow light, and the blurred copy for all glass on it. */
@Composable
fun WallPage(id: String, modifier: Modifier = Modifier, /** Dark also under the light theme */ night: Boolean = false, /** The clock may stand in the picture */ id9: Boolean = false, content: @Composable BoxScope.() -> Unit) {
    if (LocalLook.current.classic) { Box(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) { CompositionLocalProvider(LocalBehind provides null) { content() } }; return }
    val light = !night && MaterialTheme.colorScheme.background.luminance() > .5f; val v = if (night) Color(0x1F15121A) else if (id in DRAWN) Color.Transparent else veil(light); val go = alive() && !night; val lively = LocalLook.current.live == 2
    Box(modifier.fillMaxSize().clipToSize().background(if (night) Color(0xFF564F4B) else MaterialTheme.colorScheme.background)) {
        val part = LocalLook.current.through / 100f; Box(Modifier.fillMaxSize().drift(go, if (lively) 46_000 else 92_000, true)) { if (id.startsWith("hill_")) HillScene(id, id9) else PaperPicture(id); val mood = CinematicThemeEngine.kit.mood; if (mood > 0) androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) { moodOver(mood) }; if (Ripples.waves.isNotEmpty()) RippleLayer(rememberSharp(id), light) }; if (part < 1f) Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background.copy(alpha = 1f - part))); Box(Modifier.fillMaxSize().background(v)); if (go) Lights(lively, light)
        val sharp = if (LocalLook.current.kind == GlassKind.CLEAR) rememberSharp(id) else null
        CompositionLocalProvider(LocalAir provides false, LocalBehind provides rememberSoft(id, v), LocalSharp provides remember(sharp) { sharp?.let { Behind(it, false) } }) { SheenClock(); content() }
    }
}
private fun Modifier.clipToSize() = clip(RectangleShape)
@Composable
private fun Lights(lively: Boolean, light: Boolean) { val loop = rememberSlowLoop(if (lively) 34_000 else 68_000, true) ?: return; val a = tintOf(Tone.DARK).accent; val o = if (light) .13f else .2f
    Canvas(Modifier.fillMaxSize()) { val v = loop.value * 2 * PI.toFloat(); val r = size.width * .27f
        listOf(Triple(a, .2f + .22f * sin(v), .1f + .2f * cos(v)), Triple(Color(0xFFFF9AD8), .8f - .2f * cos(v), .7f + .2f * sin(v * 2)), Triple(Color(0xFF8F7BFF), .5f + .25f * sin(v + 2f), .95f - .2f * cos(v + 1f))).forEach { (c, x, y) -> val at = Offset(x * size.width, y * size.height)
            drawCircle(Brush.radialGradient(listOf(c.copy(alpha = o), Color.Transparent), at, r), r, at, blendMode = BlendMode.Plus) } } }

// ---- The glass ----

/** A light that crosses the panes now and then; below 0 while it rests, so that nothing is drawn for it. */
private object Sheen { var at by mutableFloatStateOf(-1f) }
@Composable
fun SheenClock() { val go = alive(); val rest = if (LocalLook.current.live == 2) 5_000L else 11_000L
    WhileVisible(go) { try { while (go) { delay(rest); val from = android.os.SystemClock.uptimeMillis(); while (true) { val k = (android.os.SystemClock.uptimeMillis() - from) / 3200f; if (k >= 1f) break; Sheen.at = k; beat(33) }; Sheen.at = -1f } } finally { Sheen.at = -1f } } }

@Composable
fun rememberPane(t: Tint, kind: GlassKind = LocalLook.current.kind): Pane { val l = LocalLook.current; return remember(t, kind, l.body, l.shine, l.skin) { skinPane(l.skin, t.light) ?:  pane(kind, t.light, l.body, l.shine, t.accent.toArgb() and 0xFFFFFF, t.strong.toArgb() and 0xFFFFFF, t.deep.toArgb() and 0xFFFFFF) } }
fun Pane.brush() = Brush.linearGradient(listOf(Color(a), Color(b), Color(c)))
/** The light on the rim: bright at the top left, fainter at the bottom right, as on a thick piece of glass. */
fun DrawScope.rim(p: Pane, radius: Float) {
    val r = CornerRadius(minOf(radius, size.minDimension / 2)); val one = 1.dp.toPx()
    drawRoundRect(Color(p.line or (0xFF shl 24)).copy(alpha = p.edge * .62f), Offset(one / 2, one / 2), Size(size.width - one, size.height - one), r, Stroke(one))
    val w = 1.7.dp.toPx(); val i = one + w / 2; if (p.shine > 0f && size.minDimension > 4 * i) drawRoundRect(Brush.linearGradient(0f to Color.White.copy(alpha = .62f * p.shine), .34f to Color.White.copy(alpha = .06f * p.shine), .7f to Color.White.copy(alpha = .02f), 1f to Color.White.copy(alpha = .34f * p.shine)), Offset(i, i), Size(size.width - 2 * i, size.height - 2 * i), CornerRadius((r.x - i).coerceAtLeast(0f)), style = Stroke(w))
}
/** A picture that fills the whole screen, drawn from inside a part of it at [where]. */
fun DrawScope.screenPicture(b: ImageBitmap, where: Offset, w: Float, h: Float, alpha: Float = 1f) { val s = maxOf(w / b.width, h / b.height) * Tilt.room
    drawImage(b, dstOffset = IntOffset(((w - b.width * s) / 2 - where.x + w * Tilt.dx).toInt(), ((h - b.height * s) / 2 - where.y + h * Tilt.dy).toInt()), dstSize = IntSize((b.width * s).toInt() + 1, (b.height * s).toInt() + 1), alpha = alpha, filterQuality = FilterQuality.Medium) }

/** The Classic theme: a plain card with a quiet edge. */
fun Modifier.plainCard(look: GlassLook, light: Boolean, radius: Dp): Modifier { val c = SCHEMES[look.scheme].of(light); val shape = RoundedCornerShape(minOf(radius, 20.dp)); return softShadow(look.shadow / 2, radius).clip(shape).background(Color(c[1] or (0xFF shl 24))).border(1.dp, Color(c[2] or (0xFF shl 24)), shape) }
/** Falls below the pane only: glass would show a shadow under itself. */
fun Modifier.softShadow(percent: Int, radius: Dp): Modifier = if (percent == 0) this else drawBehind { val a = percent / 100f * .3f; val r = radius.toPx(); val w = 3.dp.toPx()
    // One wide ring is enough while the page flies past
    if (MotionEngine.lean) { drawRoundRect(Color.Black.copy(alpha = a * .5f), Offset(-w, 0f), Size(size.width + w * 2, size.height + w), CornerRadius(r + w), Stroke(w * 2)); return@drawBehind }
    // Rings that begin at the edge, so that nothing has to be cut out below the glass
    for (i in 0 until 4) { val g = w * i + w / 2; drawRoundRect(Color.Black.copy(alpha = a * (1f - i / 4f) * .8f), Offset(-g * .6f, -g * .1f), Size(size.width + g * 1.2f, size.height + g * 1.1f), CornerRadius(r + g), Stroke(w)) } }
/** A pane of the chosen glass over the wallpaper of the page. [sheen]: the passing light crosses it. */
fun Modifier.crystal(size: Dp, tone: Tone = Tone.FOLLOW, kind: GlassKind? = null, sheen: Boolean = false): Modifier = composed {
    val radius = size * Radius.part; val look = LocalLook.current; val t = tintOf(tone)
    if (look.classic) return@composed plainCard(look, t.light, radius)
    val ground = MaterialTheme.colorScheme.background; val p = rememberPane(t, kind ?: LocalLook.current.kind); val soft = LocalBehind.current; val screen = LocalView.current.rootView
    var where by remember { mutableStateOf(Offset.Zero) }; val shape = RoundedCornerShape(radius); val brush = remember(p) { p.brush() }; val show = p.blurred && soft != null; val clear = (kind ?: look.kind) == GlassKind.CLEAR; val air = LocalAir.current
    (if (show || sheen) Modifier.onGloballyPositioned { val p = it.positionInRoot(); if (!scrolling || (p - where).getDistanceSquared() > GLASS_STEP) where = p } else Modifier).softShadow(look.shadow, radius).clip(shape).drawBehind {
        if (show) { screenPicture(soft!!, where, screen.width.toFloat(), screen.height.toFloat()); if (look.through < 100) drawRect(ground.copy(alpha = 1f - look.through / 100f)) } else if (clear) drawRect(if (t.light) Color(0x2EFFFFFF) else if (look.skin == Skin.IOS) Color(0x1F14121A) else if (sheen) Color(0x6612121E) else Color(0x38121018)) else if (soft == null && air) drawRect(if (t.light) Color(0x59F4F1EE) else Color(0x4D141722)) else if (soft == null) drawRect(if (t.light) Color(0xB8F4F1EE) else Color(0xB81B1E2C))
        drawRect(brush)
    }.then(if (clear) Modifier.lens(radius) else Modifier).drawWithContent { drawContent(); if (clear) clearRim(radius.toPx(), t.light, p.shine) else rim(p, radius.toPx())
        if (sheen && Sheen.at >= 0f) { val x = (Sheen.at * 1.5f - .25f) * screen.width - where.x; val w = 90.dp.toPx(); if (x > -w && x < this.size.width + w) drawRect(Brush.linearGradient(listOf(Color.Transparent, Color.White.copy(alpha = .13f), Color.Transparent), Offset(x - w, 0f), Offset(x + w, w * .5f))) } }
}

// ---- Under the finger ----

/** Light spreads from the finger inside the piece that is pressed, and its content gives way a little. */
object PressLight : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode = PressNode(interactionSource)
    override fun equals(other: Any?) = other === this
    override fun hashCode() = 71
}
private class PressNode(private val source: InteractionSource) : Modifier.Node(), DrawModifierNode, CompositionLocalConsumerModifierNode {
    private val grow = Animatable(0f); private val glow = Animatable(0f); private val give = Animatable(0f); private var at = Offset.Zero; private var focused = false
    override fun onAttach() { coroutineScope.launch { source.interactions.collect { i -> when (i) {
        is PressInteraction.Press -> { at = i.pressPosition; launch { glow.snapTo(1f) }; launch { grow.snapTo(.12f); grow.animateTo(1f, tween(460, easing = LinearOutSlowInEasing)) }; launch { give.animateTo(1f, tween(90)) } }
        is PressInteraction.Release, is PressInteraction.Cancel -> { launch { glow.animateTo(0f, tween(480)) }; launch { give.animateTo(0f, spring(.42f, 380f)) } }
        is FocusInteraction.Focus -> { focused = true; invalidateDraw() }; is FocusInteraction.Unfocus -> { focused = false; invalidateDraw() } } } } }
    override fun ContentDrawScope.draw() {
        val s = 1f - .035f * give.value; if (s != 1f) scale(s) { this@draw.drawContent() } else drawContent()
        val g = glow.value; val ink = if (currentValueOf(LocalContentColor).luminance() > .5f) Color.White else Color(0xFF3E7BE0)
        if (focused) drawRect(ink.copy(alpha = .12f))
        if (g > 0f) { val r = (maxOf(size.maxDimension * .8f, 90.dp.toPx()) * grow.value).coerceAtLeast(1f)
            drawRect(Brush.radialGradient(0f to ink.copy(alpha = .4f * g), .45f to ink.copy(alpha = .15f * g), 1f to Color.Transparent, center = at, radius = r)); drawCircle(ink.copy(alpha = .5f * g * (1f - grow.value)), r * .8f, at, style = Stroke(1.5.dp.toPx())) }
    }
}
/** Has to stand inside every MaterialTheme, which brings its own ripple. */
@Composable
fun Pressed(content: @Composable () -> Unit) = CompositionLocalProvider(LocalIndication provides if (LocalLook.current.touch && LocalPerf.current.touchEffects) PressLight else LocalIndication.current, content = content)

// ---- Edges that fade while a page scrolls ----

/** [before] and [after] say how far the page can still go in each direction, in pixels. */
fun Modifier.fadeEdges(before: () -> Float, after: () -> Float, zone: Dp = 40.dp): Modifier = composed {
    if (!LocalLook.current.fade) this else drawWithContent { val z = minOf(zone.toPx(), size.height / 3); val a = fadePart(before(), z); val b = fadePart(after(), z); val h = size.height
        // Only the two narrow edges are drawn into a picture of their own. The page between them goes straight to the screen, which is what makes it light to scroll
        clipRect(0f, if (a > 0f) z else 0f, size.width, if (b > 0f) h - z else h) { this@drawWithContent.drawContent() }
        fun edge(from: Float, colours: List<Color>) { val c = drawContext.canvas; c.saveLayer(androidx.compose.ui.geometry.Rect(0f, from, size.width, from + z), Paint()); clipRect(0f, from, size.width, from + z) { this@drawWithContent.drawContent() }
            drawRect(Brush.verticalGradient(colours, from, from + z), Offset(0f, from), Size(size.width, z), blendMode = BlendMode.DstIn); c.restore() }
        if (a > 0f) edge(0f, listOf(Color.Black.copy(alpha = 1f - a), Color.Black)); if (b > 0f) edge(h - z, listOf(Color.Black, Color.Black.copy(alpha = 1f - b))) }
}

// ---- The bedroom lives a little ----

private val motes = List(16) { val r = kotlin.random.Random(it * 17 + 3); floatArrayOf(r.nextFloat(), .3f + r.nextFloat() * .55f, .5f + r.nextFloat(), r.nextFloat(), 1f + r.nextFloat() * 1.4f) }
/** The two lamps breathe and a little dust floats in their light. Stands still with everything else, and stops while the page is scrolled away. */
@Composable
fun RoomLife() { if (!alive()) return; val home = LocalLook.current.bed; val loop = rememberSlowLoop(24_000, true) ?: return
    Canvas(Modifier.fillMaxSize()) { val p = Room.part(density); if (p >= 1f) return@Canvas; val at = Room.place(1920, 1205, size.width, size.height); val up = Room.scroll() * .3f; val v = loop.value; val k = (1f - p) * (if (Climate.state.on || Climate.chill == 0f) 1f else .6f)
        if (home == "room" || home == "r_cosy") listOf(.189f to 0f, .639f to .4f).forEach { (x, d) -> val o = Offset(at[0] + at[2] * x, at[1] + at[3] * .45f - up); val b = wave((v * 4 + d) % 1f); val r = at[2] * (.10f + .018f * b); val c = Color(0xFFFFCF8A)
            drawCircle(Brush.radialGradient(listOf(c.copy(alpha = (.2f + .12f * b) * k), Color.Transparent), o, r), r, o, blendMode = BlendMode.Plus) }
        motes.forEach { m -> val q = (v * (if (m[2] > 1f) 2 else 1) + m[3]) % 1f; val a = sin(q * PI.toFloat()) * .55f * k; drawCircle(Color(0xFFFFF1D6).copy(alpha = a), m[4].dp.toPx(), Offset((m[0] + q * .05f) * size.width, (m[1] - q * .2f) * size.height - up)) } } }

/** Ice ferns for one corner of 430 by 300: spines with shorter side branches. Made once. */
private val FERN: Path by lazy { Path().apply { var s = 7L; fun r(): Float { s = s * 16807 % 2147483647; return s / 2147483647f }
    fun go(x: Float, y: Float, a: Float, l: Float, n: Int) { val ex = x + kotlin.math.cos(a) * l; val ey = y + sin(a) * l; moveTo(x, y); lineTo(ex, ey)
        if (n > 0) for (i in 1..8) { val p = i / 9f; val q = l * .36f * (1 - p * .75f) * (.8f + r() * .4f); for (e in intArrayOf(-1, 1)) go(x + (ex - x) * p, y + (ey - y) * p, a + e * (.92f + r() * .2f), q, n - 1) } }
    listOf(floatArrayOf(0f, 0f, .62f, 250f), floatArrayOf(0f, 0f, .16f, 300f), floatArrayOf(0f, 0f, 1.3f, 190f), floatArrayOf(130f, 0f, .95f, 130f), floatArrayOf(260f, 0f, 1.15f, 90f), floatArrayOf(0f, 110f, .4f, 130f), floatArrayOf(0f, 205f, .25f, 80f)).forEach { go(it[0], it[1], it[2], it[3], 2) } } }
/** The ferns drawn into one small picture, so that only a picture is drawn while they are in sight. */
private fun frostCorner(d: Float): ImageBitmap { val w = (330 * d).toInt(); val h = (230 * d).toInt(); val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); val c = android.graphics.Canvas(b); val k = w / 430f
    val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { style = android.graphics.Paint.Style.STROKE; strokeWidth = 1.1f; strokeCap = android.graphics.Paint.Cap.ROUND; color = 0xFFF4FBFF.toInt() }
    c.save(); c.scale(k, k); c.drawPath(FERN.asAndroidPath(), p); c.restore()
    // Fades away from the corner
    val m = android.graphics.Paint().apply { xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.DST_IN); shader = android.graphics.RadialGradient(0f, 0f, 1f, intArrayOf(-1, -1, 0), floatArrayOf(0f, .12f, .92f), android.graphics.Shader.TileMode.CLAMP).apply { setLocalMatrix(android.graphics.Matrix().apply { setScale(w.toFloat(), h.toFloat()) }) } }
    c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), m); return b.asImageBitmap() }
private val flakes = List(26) { val r = kotlin.random.Random(it * 13 + 5); floatArrayOf(r.nextFloat(), r.nextFloat(), 1f + r.nextFloat() * 1.7f, .4f + r.nextFloat() * .4f, 1f + r.nextInt(2)) }
/** Cold and warmth of the aircond on a bedroom whose colours stay as they are: thin ice in the corners and a little snow, or light steam from below. */
@Composable
fun RoomAir() { val any by remember { androidx.compose.runtime.derivedStateOf { if (Climate.chill > .01f) 1 else if (Climate.warm > .01f) 2 else 0 } }; if (any == 0) return
    val d = androidx.compose.ui.platform.LocalDensity.current.density
    val ice = if (any == 1) produceState<ImageBitmap?>(null, d) { value = withContext(Dispatchers.Default) { frostCorner(d) } }.value else null
    val loop = if (alive()) rememberSlowLoop(14_000, true) else null
    Canvas(Modifier.fillMaxSize()) { val left = 1f - Room.part(density); if (left <= 0f) return@Canvas; val v = loop?.value; val w = size.width; val h = size.height
        if (any == 1) { val k = Climate.chill * left
            drawRect(Brush.radialGradient(.58f to Color.Transparent, 1f to Color(0xFFE9F6FF).copy(alpha = .26f * k), center = center, radius = maxOf(w, h) * .62f))
            if (ice != null) for (i in 0..3) scale(if (i % 2 == 0) 1f else -1f, if (i < 2) 1f else -1f, center) { drawImage(ice, alpha = .42f * k) }
            if (v != null) flakes.forEach { f -> val y = (f[1] + v * f[4]) % 1f; drawCircle(Color.White.copy(alpha = f[3] * k), f[2].dp.toPx(), Offset((f[0] + sin((y + f[0]) * 6.28f) * .012f) * w, y * (h + 20f) - 10f)) } }
        else if (v != null) { val k = Climate.warm * left; for (i in 0..7) { val q = (v * 2 + i * .137f) % 1f; val a = sin(q * PI.toFloat()) * .2f * k; if (a <= .004f) continue; val r = h * (.17f + .1f * q); val o = Offset(w * (.05f + i * .13f + q * .03f), h * (1.12f - q * .46f))
            scale(.5f, 1.35f, o) { drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = a), Color.Transparent), o, r), r, o) } } } } }

/** All wallpapers to choose from, and a picture of the person's own. */
@Composable
fun WallChoice(now: String, own: (() -> Unit)?, list: List<Paper> = PAPERS, pick: (String) -> Unit) = androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp), flingBehavior = rememberGlide()) {
    val o = if (own == null) 0 else 1; items(list.size + o) { i -> val line = Modifier.border(2.5.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(16.dp)); val p = list.getOrNull(i - o); val on = if (p == null) now.startsWith("own:") && now.length > 4 else p.id == now
        androidx.compose.foundation.layout.Column(Modifier.clip(RoundedCornerShape(16.dp)).clickable { if (p == null) own?.invoke() else pick(p.id) }, androidx.compose.foundation.layout.Arrangement.spacedBy(5.dp), androidx.compose.ui.Alignment.CenterHorizontally) {
            Box(Modifier.size(124.dp, 78.dp).clip(RoundedCornerShape(16.dp)).then(if (on) line else Modifier), androidx.compose.ui.Alignment.Center) { if (p != null) PaperPicture(p.id, small = true) else { if (on) PaperPicture(now, small = true) else Box(Modifier.fillMaxSize().background(LocalContentColor.current.copy(alpha = .1f))); LineIcon("plus") } }
            androidx.compose.material3.Text(p?.name ?: say("Your picture", "Gambar awak"), style = MaterialTheme.typography.labelSmall) } } }

/** While a page scrolls, glass follows its blurred ground in steps of 16 pixels, squared here. The ground is so soft that they are not seen, and most panes need no new drawing. */
internal const val GLASS_STEP = 256f
