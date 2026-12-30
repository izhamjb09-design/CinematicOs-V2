package com.cinematic.os

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/*
 * Clear glass: what lies behind a pane stays in sight, and only its thick edge bends the picture. Nothing is blurred for it. The edge shows the same part of the
 * wallpaper once more, a little larger, and fades towards the inside.
 */

/** The sharp picture behind the page. [home]: the bedroom, which moves up when the page is scrolled. */
class Behind(val picture: ImageBitmap, val home: Boolean)
val LocalSharp = compositionLocalOf<Behind?> { null }

private const val BEND = 1.3f
/** Rings from the edge inwards: how wide, and how strong each one adds to those outside it. */
private val RINGS = floatArrayOf(1f, .26f, .62f, .36f, .3f, .55f)

private fun ring(size: Size, radius: Float, width: Float) = Path().apply { fillType = PathFillType.EvenOdd; addRoundRect(RoundRect(0f, 0f, size.width, size.height, CornerRadius(radius)))
    val r = (radius - width).coerceAtLeast(0f); if (size.width > width * 2 && size.height > width * 2) addRoundRect(RoundRect(width, width, size.width - width, size.height - width, CornerRadius(r))) }

/**
 * The rounded edge of thick clear glass, for iOS 27. The nearer to the rim, the further inside the pane lies what is seen there, so lines of the wallpaper turn
 * round before they reach it. Drawn as a fine net over the edge only; the middle is the page itself. Works from Android 10 on, without a shader of its own.
 */
private const val DEEP = 9
private fun DrawScope.melt(b: Behind, mesh: Melt, where: Offset, w: Float, h: Float, most: Float) {
    val p = b.picture; val s = maxOf(w / p.width, h / p.height) * (Tilt.room + Drift.more); var x = (w - p.width * s) / 2 + w * (Tilt.dx + Drift.dx); var y = (h - p.height * s) / 2 + h * (Tilt.dy + Drift.dy); var sx = s; var sy = s; var part = 1f
    if (b.home) { val at = Room.place(p.width, p.height, w, h); x = at[0]; y = at[1] - Room.scroll().coerceAtMost(h * 3) * .3f; sx = at[2] / p.width; sy = at[3] / p.height; part = 1f - Room.part(density) }
    part *= most; if (part <= .02f) return; val maxX = p.width - 1f; val maxY = p.height - 1f
    for (i in 0 until mesh.from.size / 2) { mesh.seen[i * 2] = ((mesh.from[i * 2] + where.x - x) / sx).coerceIn(0f, maxX); mesh.seen[i * 2 + 1] = ((mesh.from[i * 2 + 1] + where.y - y) / sy).coerceIn(0f, maxY) }
    val paint = mesh.paint(p); val c = drawContext.canvas.nativeCanvas
    for (k in 0 until DEEP) { paint.alpha = (255 * part * (1f - (k / DEEP.toFloat()).let { it * it * it })).toInt(); c.drawVertices(android.graphics.Canvas.VertexMode.TRIANGLE_STRIP, mesh.at.size, mesh.at, 0, mesh.seen, 0, null, 0, mesh.order, k * mesh.strip, mesh.strip, paint) }
}
/** The net for one size of pane. */
private class Melt(size: Size, radius: Float, width: Float) {
    private val round = 10; private val n = 4 * (round + 1); val strip = (n + 1) * 2; val at = FloatArray(n * (DEEP + 1) * 2); val from = FloatArray(at.size); val seen = FloatArray(at.size); val order = ShortArray(strip * DEEP); private var kept: ImageBitmap? = null; private val brush = android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG)
    fun paint(p: ImageBitmap) = brush.also { if (kept !== p) { kept = p; it.shader = android.graphics.BitmapShader(p.asAndroidBitmap(), android.graphics.Shader.TileMode.CLAMP, android.graphics.Shader.TileMode.CLAMP) } }
    init { val r = radius.coerceAtLeast(1f)
        for (i in 0 until n) { val corner = i / (round + 1); val a = ((corner + (i % (round + 1)) / round.toFloat()) * Math.PI / 2).toFloat(); val nx = kotlin.math.cos(a); val ny = kotlin.math.sin(a)
            val cx = if (corner == 0 || corner == 3) size.width - r else r; val cy = if (corner < 2) size.height - r else r
            for (k in 0..DEEP) { val u = k / DEEP.toFloat(); val d = width * u * u; val bow = 1f - d / width; val into = d + width * 1.5f * (1f - kotlin.math.sqrt((1f - bow * bow).coerceAtLeast(0f))); val j = (k * n + i) * 2
                at[j] = cx + nx * (r - d); at[j + 1] = cy + ny * (r - d); from[j] = cx + nx * (r - into); from[j + 1] = cy + ny * (r - into) } }
        for (k in 0 until DEEP) for (i in 0..n) { order[k * strip + i * 2] = (k * n + i % n).toShort(); order[k * strip + i * 2 + 1] = ((k + 1) * n + i % n).toShort() } }
}
/** Draws the bent edge. [where] is the pane's place on the screen of [w] by [h]. */
private fun DrawScope.bend(b: Behind, rings: List<Pair<Path, Float>>, where: Offset, w: Float, h: Float, fine: Float) {
    val p = b.picture; val s = maxOf(w / p.width, h / p.height) * (Tilt.room + Drift.more); var x: Float; var y: Float; var iw = p.width * s; var ih = p.height * s; var part = fine
    if (b.home) { val at = Room.place(p.width, p.height, w, h); x = at[0]; y = at[1] - Room.scroll().coerceAtMost(h * 3) * .3f; iw = at[2]; ih = at[3]; part = fine * (1f - Room.part(density) * .5f) } else { x = (w - iw) / 2 + w * (Tilt.dx + Drift.dx); y = (h - ih) / 2 + h * (Tilt.dy + Drift.dy) }
    val cx = size.width / 2; val cy = size.height / 2; x = cx + (x - where.x - cx) * BEND; y = cy + (y - where.y - cy) * BEND
    rings.forEach { (path, a) -> clipPath(path) { drawImage(p, dstOffset = IntOffset(x.toInt(), y.toInt()), dstSize = IntSize((iw * BEND).toInt() + 1, (ih * BEND).toInt() + 1), alpha = a * part, filterQuality = FilterQuality.Low) } }
}
/** The thick edge of a clear pane; stands below its light. Does nothing where the picture behind is not known. */
fun Modifier.lens(radius: Dp, width: Dp = 14.dp): Modifier = composed { LocalSharp.current?.let { lensOn(it, radius, width) } ?: this }
/** The same over a picture that is known already. */
fun Modifier.lensOn(b: Behind, radius: Dp, width: Dp = 14.dp): Modifier = composed {
    if (!LocalPerf.current.glass || LocalPerf.current.level == AnimLevel.LOW) return@composed this
    // Dark words stand on light glass, so the wall shows only faintly in its edge there
    val most = if (MaterialTheme.colorScheme.background.luminance() > .5f) .22f else 1f; var where by remember { mutableStateOf(Offset.Unspecified) }; val screen = LocalView.current.rootView
    onGloballyPositioned { where = it.positionInRoot() }.drawWithCache {
        if (CinematicThemeEngine.now == Skin.IOS) { val r = minOf(radius.toPx(), size.minDimension / 2); val net = Melt(size, r, minOf(width.toPx() * 1.7f, r, size.minDimension * .46f).coerceAtLeast(1f)); return@drawWithCache onDrawBehind { if (MotionEngine.fine > 0f && where != Offset.Unspecified) melt(b, net, where, screen.width.toFloat(), screen.height.toFloat(), most * MotionEngine.fine) } }
        val e = minOf(width.toPx(), size.minDimension * .3f); val r = minOf(radius.toPx(), size.minDimension / 2); val rings = List(3) { ring(size, r, e * RINGS[it * 2]) to RINGS[it * 2 + 1] }
        onDrawBehind { if (MotionEngine.fine > 0f && where != Offset.Unspecified) bend(b, rings, where, screen.width.toFloat(), screen.height.toFloat(), MotionEngine.fine) }
    }
}
/** The light on clear glass: a fine line all around, bright at the top left and at the bottom right. */
fun DrawScope.clearRim(radius: Float, light: Boolean, shine: Float = 1f) { val r = minOf(radius, size.minDimension / 2); val one = 1.dp.toPx()
    if (CinematicThemeEngine.now == Skin.IOS) { fun line(inset: Float, wide: Float, brush: Brush) = drawRoundRect(brush, Offset(inset, inset), Size(size.width - 2 * inset, size.height - 2 * inset), CornerRadius((r - inset).coerceAtLeast(0f)), style = Stroke(wide))
        // A dark hair line, a bright one that is strongest above and below, and a soft glow inside it
        line(one * .3f, one * .6f, SolidColor(Color.Black.copy(alpha = if (light) .14f else .34f))); line(one * 3f, one * 4f, Brush.verticalGradient(listOf(Color.White.copy(alpha = .10f), Color.White.copy(alpha = .02f), Color.White.copy(alpha = .08f))))
        line(one * 1.1f, one, Brush.linearGradient(0f to Color.White.copy(alpha = .34f + .42f * shine), .22f to Color.White.copy(alpha = .5f), .5f to Color.White.copy(alpha = .16f), .78f to Color.White.copy(alpha = .3f), 1f to Color.White.copy(alpha = .28f + .4f * shine))); return }
    drawRoundRect(Color.Black.copy(alpha = if (light) .10f else .22f), size = size, cornerRadius = CornerRadius(r), style = Stroke(one * .7f))
    drawRoundRect(Brush.linearGradient(0f to Color.White.copy(alpha = .30f + .45f * shine), .3f to Color.White.copy(alpha = .22f), .7f to Color.White.copy(alpha = .16f), 1f to Color.White.copy(alpha = .18f + .32f * shine)), Offset(one, one), Size(size.width - 2 * one, size.height - 2 * one), CornerRadius((r - one).coerceAtLeast(0f)), style = Stroke(1.25.dp.toPx())) }

// ---- White marks made from the icons of the apps ----

private object Marks { val kept = LinkedHashMap<String, ImageBitmap>(64, .75f, true)
    @Synchronized fun peek(k: String) = kept[k]
    @Synchronized fun keep(k: String, b: ImageBitmap): ImageBitmap { kept[k] = b; if (kept.size > 160) kept.remove(kept.keys.first()); return b }
    /** The sign of an icon in white. The ground of the icon goes; its lighter and darker parts stay apart as more and less white. */
    fun make(from: ImageBitmap): ImageBitmap { val n = 144; val src = from.asAndroidBitmap().let { if (it.config == Bitmap.Config.HARDWARE) it.copy(Bitmap.Config.ARGB_8888, false) else it }; val k = minOf(n.toFloat() / src.width, n.toFloat() / src.height)
        val w = (src.width * k).toInt().coerceAtLeast(1); val h = (src.height * k).toInt().coerceAtLeast(1); val b = Bitmap.createScaledBitmap(src, w, h, true); val a = IntArray(w * h); b.getPixels(a, 0, w, 0, 0, w, h)
        return Bitmap.createBitmap(whiteMark(a, w, h), w, h, Bitmap.Config.ARGB_8888).asImageBitmap() } }
@Composable
fun rememberMark(app: App): ImageBitmap? { val key = app.pkg + app.icon.hashCode()
    return produceState(remember(key) { Marks.peek(key) }, key) { value = Marks.peek(key) ?: withContext(Dispatchers.Default) { runCatching { Marks.keep(key, Marks.make(app.logo ?: app.icon)) }.getOrNull() } }.value }

/** An app as a clear pane with its sign in white. */
@Composable
fun ClearIcon(app: App, width: Dp, height: Dp, radius: Dp, modifier: Modifier = Modifier) { val mark = rememberMark(app); val light = tintOf(Tone.FOLLOW).light
    Box(modifier.size(width, height).softShadow(LocalLook.current.shadow, radius).lens(radius, 9.dp), Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) { val r = minOf(radius.toPx(), size.minDimension / 2); drawRoundRect(Brush.linearGradient(if (light) listOf(Color(0x7AFFFFFF), Color(0x40FFFFFF), Color(0x5CFFFFFF)) else listOf(Color(0x33FFFFFF), Color(0x12FFFFFF), Color(0x24FFFFFF))), cornerRadius = CornerRadius(r)); clearRim(r, light) }
        if (mark != null) Canvas(Modifier.size(height * .62f)) { val s = minOf(size.width / mark.width, size.height / mark.height); val w = (mark.width * s).toInt(); val h = (mark.height * s).toInt(); val x = ((size.width - w) / 2).toInt(); val y = ((size.height - h) / 2).toInt()
            // A thin dark line and a soft shadow keep it readable on bright pictures
            if (!light) for ((dx, dy, o) in SHADE) drawImage(mark, dstOffset = IntOffset(x + (dx.dp.toPx()).toInt(), y + (dy.dp.toPx()).toInt()), dstSize = IntSize(w, h), alpha = o, colorFilter = BLACK)
            drawImage(mark, dstOffset = IntOffset(x, y), dstSize = IntSize(w, h), colorFilter = if (light) INKED else null, filterQuality = FilterQuality.Medium) } } }
private val SHADE = listOf(Triple(0f, 2f, .16f), Triple(0f, 1f, .22f), Triple(.6f, 0f, .16f), Triple(-.6f, 0f, .16f))
private val INKED = ColorFilter.tint(Color(0xFF2B2F3D))
private val BLACK = ColorFilter.tint(Color.Black)

// ---- Thin glass over moving pictures ----

/** Glass over a film, a song or the Kids page. Nothing known lies behind that could be blurred, so it stays thin and is shaped by its light alone. */
fun Modifier.thinGlass(radius: Dp, on: Boolean = false): Modifier = clip(RoundedCornerShape(radius)).drawWithCache { val r = minOf(radius.toPx(), size.minDimension / 2); val fill = Brush.linearGradient(if (on) listOf(Color(0x80FFFFFF), Color(0x52FFFFFF)) else listOf(Color(0x3DFFFFFF), Color(0x1FFFFFFF))); val skin = CinematicThemeEngine.now
    if (skin == Skin.ONEUI || skin == Skin.NOTHING) { val ground = if (on) CinematicThemeEngine.face else if (skin == Skin.NOTHING) Color(0xE60E0E0E) else Color(0xA8192338); val line = if (skin == Skin.NOTHING) .26f else .06f; val w = 1.dp.toPx()
        onDrawWithContent { drawRect(ground); drawContent(); drawRoundRect(Color.White.copy(alpha = line), Offset(w / 2, w / 2), Size(size.width - w, size.height - w), CornerRadius(r), style = Stroke(w)) } }
    else onDrawWithContent { drawRect(Color(0x240F1220)); drawRect(fill); drawContent(); clearRim(r, false, .8f) } }
/** A choice or an action on glass, for pages with a wallpaper or a film behind. */
@Composable
fun GlassChip(text: String, on: Boolean = false, icon: String? = null, press: () -> Unit) { val t = tintOf(Tone.FOLLOW); val classic = LocalLook.current.classic; val main = MaterialTheme.colorScheme.primary
    Row(Modifier.height(44.dp).crystal(22.dp).drawBehind { if (on) drawRect(if (classic) main.copy(alpha = .3f) else if (CinematicThemeEngine.mark != null) CinematicThemeEngine.face else if (t.light) Color(0xB3FFFFFF) else Color(0x4DFFFFFF)) }.clickable(onClick = press).semantics { selected = on; role = Role.Button }.padding(horizontal = 18.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { if (icon != null) LineIcon(icon, t.ink, 17.dp); Say(text, 15, t.ink, weight = if (on) FontWeight.SemiBold else FontWeight.Medium) } }

// ---- The name of a movie app, in its own colour ----

private val APP_INK = mapOf("Netflix" to 0xFFFF5A62, "Viu" to 0xFFFFC93A, "iQIYI" to 0xFF3FE07A, "bilibili" to 0xFF4FCDF5, "YouTube" to 0xFFFF6060)
/** Colours of the best-known services; for every other app the strongest colour of its own icon. */
@Composable
fun appInk(name: String, app: App?): Color = if (CinematicThemeEngine.now == Skin.NOTHING) Color.White else APP_INK.entries.firstOrNull { it.key.equals(name, true) }?.let { Color(it.value) } ?: if (app == null) Color.White else remember(app.pkg, app.icon) { runCatching { val b = app.icon.asAndroidBitmap().let { if (it.config == Bitmap.Config.HARDWARE) it.copy(Bitmap.Config.ARGB_8888, false) else it }; val s = Bitmap.createScaledBitmap(b, 32, 32, true); val a = IntArray(1024); s.getPixels(a, 0, 32, 0, 0, 32, 32); Color(strongColour(a)) }.getOrDefault(Color.White) }
/** The ground of the movie app button. It goes with the style of the tabs above: 0 icons, 1 glass, 2 large words, 3 neon. */
fun Modifier.pillGround(style: Int, ink: Color): Modifier = when (style) {
    0 -> clip(RoundedCornerShape(24.dp)).drawWithContent { drawRect(Color(0xE012151F)); drawContent(); drawRoundRect(Color.White.copy(alpha = .26f), cornerRadius = CornerRadius(size.height / 2), style = Stroke(1.dp.toPx())) }
    2 -> this
    3 -> drawBehind { for (g in 3 downTo 1) { val s = g * 2.5.dp.toPx(); drawRoundRect(ink.copy(alpha = .1f), Offset(-s, -s), Size(size.width + 2 * s, size.height + 2 * s), CornerRadius(size.height / 2 + s)) } }.clip(RoundedCornerShape(24.dp)).drawWithContent { drawRect(Color(0xE00B0E1A)); drawContent(); drawRoundRect(ink, Offset(1.dp.toPx(), 1.dp.toPx()), Size(size.width - 2.dp.toPx(), size.height - 2.dp.toPx()), CornerRadius(size.height / 2), style = Stroke(2.dp.toPx())) }
    else -> thinGlass(24.dp) }
