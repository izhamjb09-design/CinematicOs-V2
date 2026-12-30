package com.cinematic.os

import android.app.Activity
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.concurrent.thread

/** One pass of a box blur along rows; the result is turned on its side, so two passes blur both ways. */
internal fun blurPass(src: IntArray, out: IntArray, w: Int, h: Int, r: Int) {
    val n = r * 2 + 1
    for (y in 0 until h) {
        val row = y * w
        var a = 0; var b = 0; var c = 0
        for (x in -r..r) { val p = src[row + (if (x < 0) 0 else if (x >= w) w - 1 else x)]; a += p shr 16 and 255; b += p shr 8 and 255; c += p and 255 }
        for (x in 0 until w) {
            out[x * h + y] = (255 shl 24) or (a / n shl 16) or (b / n shl 8) or (c / n)
            val add = src[row + (if (x + r + 1 >= w) w - 1 else x + r + 1)]
            val drop = src[row + (if (x - r < 0) 0 else x - r)]
            a += (add shr 16 and 255) - (drop shr 16 and 255); b += (add shr 8 and 255) - (drop shr 8 and 255); c += (add and 255) - (drop and 255)
        }
    }
}

/**
 * A small, softly blurred picture of the launcher as it looks now, kept in memory only while the panel is used.
 * [done] is called at once with the plain small picture, so the panel opens without waiting, and again with the blurred one.
 */
fun blurredScreen(activity: Activity, quality: GlassQuality, blur: Int, done: (ImageBitmap?) -> Unit) {
    val view = activity.window.decorView
    val main = Handler(Looper.getMainLooper())
    val part = if (quality == GlassQuality.HIGH) 7 else 10
    val w = view.width / part
    val h = view.height / part
    // Lite and "blur off" show plain dark panes, so nothing has to be pictured or calculated
    if (quality == GlassQuality.LITE || blur == 0 || w < 8 || h < 8) return done(null)
    runCatching {
        val small = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        PixelCopy.request(activity.window, small, { result ->
            if (result != PixelCopy.SUCCESS) done(null)
            else {
                done(small.asImageBitmap())
                thread {
                    runCatching {
                        val a = IntArray(w * h).also { small.getPixels(it, 0, w, 0, 0, w, h) }
                        val b = IntArray(w * h)
                        val r = blur.coerceIn(1, 3)
                        repeat(if (r == 1) 1 else 2) { blurPass(a, b, w, h, r); blurPass(b, a, h, w, r) }
                        Bitmap.createBitmap(a, w, h, Bitmap.Config.ARGB_8888).asImageBitmap()
                    }.onSuccess { main.post { done(it) } }
                }
            }
        }, main)
    }.onFailure { done(null) }
}

class Glass(val quality: GlassQuality, val opacity: Int, private val picture: State<ImageBitmap?>, private val place: MutableState<LayoutCoordinates?>, val unit: Dp) {
    val screen get() = picture.value
    var root by place
}
val LocalGlass = compositionLocalOf<Glass> { error("no glass") }

private fun DrawScope.behind(g: Glass, at: Offset, zoom: Float) {
    val root = g.root ?: return
    val image = g.screen ?: return
    withTransform({ translate(-at.x, -at.y); scale(zoom, zoom, at + center) }) {
        drawImage(image, dstSize = IntSize(root.size.width, root.size.height), filterQuality = FilterQuality.Low)
    }
}

/** Clear glass: the blurred launcher behind it, bent at the rim, with a light edge. */
@Composable
fun Modifier.glassPane(radius: Dp): Modifier {
    if (LocalPanelCards.current) return clip(RoundedCornerShape(radius)).background(Color.White.copy(alpha = .11f))
    if (LocalLook.current.skin.let { it == Skin.ONEUI || it == Skin.NOTHING }) return crystal(radius / Radius.part, Tone.DARK)
    if (LocalSharp.current != null || LocalBehind.current != null) return crystal(radius / Radius.part, Tone.DARK, GlassKind.CLEAR.takeIf { LocalLook.current.kind == GlassKind.CLEAR })
    val g = LocalGlass.current
    var at by remember { mutableStateOf(Offset.Zero) }
    val shape = RoundedCornerShape(radius)
    if (g.quality == GlassQuality.LITE || g.screen == null)
        return clip(shape).drawBehind { drawRect(Color(0xFF1C2026).copy(alpha = (.84f + g.opacity / 300f).coerceAtMost(.99f))) }.border(1.dp, Color.White.copy(alpha = .1f), shape)
    val high = g.quality == GlassQuality.HIGH
    return onGloballyPositioned { me -> g.root?.let { if (it.isAttached && me.isAttached) at = it.localPositionOf(me, Offset.Zero) } }
        .clip(shape).drawBehind {
            if (high) {
                // The rim shows a squeezed picture, as the curved edge of real glass does
                behind(g, at, .8f)
                val e = 5.dp.toPx()
                val r = (radius.toPx() - e).coerceAtLeast(0f)
                clipPath(Path().apply { addRoundRect(RoundRect(Rect(e, e, size.width - e, size.height - e), CornerRadius(r, r))) }) { behind(g, at, 1.05f) }
            } else behind(g, at, 1f)
            drawRect(Color(0xFF15171B).copy(alpha = .14f + g.opacity / 100f))
            drawRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = .16f), Color.White.copy(alpha = .05f))))
            if (high) drawRect(Brush.radialGradient(listOf(Color.White.copy(alpha = .14f), Color.Transparent), Offset(size.width * .2f, 0f), maxOf(size.minDimension, 1f)))
        }.border(if (high) 1.2.dp else 1.dp, Brush.linearGradient(listOf(Color.White.copy(alpha = .62f), Color.White.copy(alpha = .1f), Color.White.copy(alpha = .08f), Color.White.copy(alpha = .42f))), shape)
}

/** Filled part and drawn lines of each control symbol, on a 24 by 24 field. */
private val SOLID = mapOf(
    "plane" to ("M8 3v2l5 8H3.500L1.500 10.500H0L1.500 14 0 17.500h1.500L3.500 15H13l-5 8v2h2l6.500-10H22a1.500 1.500 0 0 0 0-3h-5.500L10 2z" to ""),
    "wifi" to ("M1 9l2 2c4.970-4.970 13.030-4.970 18 0l2-2C16.930 2.930 7.080 2.930 1 9zM9 17l3 3 3-3c-1.650-1.660-4.340-1.660-6 0zM5 13l2 2c2.760-2.760 7.240-2.760 10 0l2-2C15.140 9.140 8.870 9.140 5 13z" to ""),
    "bluetooth" to ("" to "M7 7.500l10 9-5 4.500V3l5 4.500-10 9"),
    "cell" to ("M3 15h3v5H3zM8 12h3v8H8zM13 8h3v12h-3zM18 4h3v16h-3z" to ""),
    "hub" to ("M12 10a2 2 0 1 0 .01 0z" to "M8.500 15.500a5 5 0 1 1 7 0M5.700 18.300a9 9 0 1 1 12.600 0M12 14v6"),
    "link" to ("" to "M10 14a4 4 0 0 1 0-5.700l2-2a4 4 0 0 1 5.700 5.700l-1 1M14 10a4 4 0 0 1 0 5.700l-2 2A4 4 0 0 1 6.300 12l1-1"),
    "globe" to ("" to "M12 3a9 9 0 1 0 .01 0M3 12h18M12 3c3.500 3.500 3.500 14.500 0 18M12 3c-3.500 3.500-3.500 14.500 0 18"),
    "airplay" to ("M12 14l5 6H7z" to "M7.500 15.500a6 6 0 1 1 9 0M5 18a9.500 9.500 0 1 1 14 0"),
    "play" to ("M6 3.500l15 8.500-15 8.500z" to ""), "pause" to ("M6 4h4v16H6zM14 4h4v16h-4z" to ""),
    "prev" to ("M12 5.500v13L1.500 12zM22.500 5.500v13L12 12z" to ""), "next" to ("M1.500 5.500L12 12 1.500 18.500zM12 5.500L22.500 12 12 18.500z" to ""),
    "rotate" to ("M8.500 11.500h7V16h-7z" to "M10 11.500v-1a2 2 0 0 1 4 0v1M20.500 14A9 9 0 1 1 20 8M22 6.500l-1.800 3-3-1.500"),
    "cast" to ("M8 9h14v11H8z" to "M5 15H2V4h15v2"),
    "torch" to ("M7 2h10v3H7zM7 6.500h10l-2.500 4V22h-5V10.500zM12 12a1.100 1.700 0 1 0 .01 0z" to ""),
    "camera" to ("M9 3L7.200 5H4c-1.100 0-2 .9-2 2v11c0 1.100.9 2 2 2h16c1.100 0 2-.9 2-2V7c0-1.100-.9-2-2-2h-3.200L15 3zM12 7.500a5 5 0 1 0 .01 0zM12 9.500a3 3 0 1 1-.01 0z" to ""),
    "bell" to ("M12 22c1.300 0 2.300-.9 2.300-2H9.700c0 1.100 1 2 2.300 2zM18.500 15.500V10.500c0-3.300-2-6-5-6.700V3.500a1.500 1.500 0 0 0-3 0v.3c-3 .7-5 3.400-5 6.700v5L3.500 18v.7h17V18z" to ""),
    "timer" to ("M8 8l5.500 3.500a1.600 1.600 0 0 1-2.200 2.200z" to "M12 3.500v0a8.700 8.700 0 1 1-7 4"),
    "record" to ("M12 7.500a4.500 4.500 0 1 0 .01 0z" to "M12 3a9 9 0 1 0 .01 0"),
    "screenshot" to ("M12 9a3 3 0 1 0 .01 0z" to "M4 8V4h4M16 4h4v4M20 16v4h-4M8 20H4v-4"),
    "edit" to ("" to "M4 20l1-4.500L16 4.500a2 2 0 0 1 2.800 0l.7.700a2 2 0 0 1 0 2.800L8.500 19z"), "gear" to ("" to "M12 8.800a3.200 3.200 0 1 0 .01 0M12 2.800v2.700M12 18.500v2.700M2.800 12h2.700M18.500 12h2.700M5.500 5.500l1.900 1.900M16.600 16.600l1.900 1.900M18.500 5.500l-1.900 1.900M7.400 16.600l-1.900 1.900"),
    "focus" to ("M20.500 14.500A9 9 0 1 1 9.500 3.500a7 7 0 0 0 11 11z" to ""),
    "battery" to ("M5 9.500h7v5H5z" to "M3 7.500h15v9H3zM21 11v2"),
    "location" to ("M12 2C8 2 5 5 5 9c0 5 7 13 7 13s7-8 7-13c0-4-3-7-7-7zM12 6.500a2.500 2.500 0 1 0 .01 0z" to ""), "auto" to ("" to "M6 19l6-14 6 14M8.300 14h7.400"),
    "eq" to ("" to "M6 4v16M12 4v16M18 4v16M4 14h4M10 8h4M16 16h4"),
    "sun" to ("M12 7.500a4.500 4.500 0 1 0 .01 0z" to "M12 2v1.500M12 20.500V22M2 12h1.500M20.500 12H22M5 5l1 1M18 18l1 1M5 19l1-1M18 6l1-1"),
    "volume" to ("M3 9v6h4l5.500 5V4L7 9zM15 8a4.500 4.500 0 0 1 0 8z" to "M16.500 4.500a8.500 8.500 0 0 1 0 15"),
    "mute" to ("M3 9v6h4l5.500 5V4L7 9z" to "M4 3l16 18"),
    "music" to ("M9 17.500a3 2.500 0 1 1-6 0 3 2.500 0 0 1 6 0zM21 15.500a3 2.500 0 1 1-6 0 3 2.500 0 0 1 6 0zM7.500 5L21 2.500v4L7.500 9z" to "M8.300 17V6M20.300 15V3.500"),
    "speaker" to ("M12 10.500a4 4 0 1 0 .01 0zM12 5a1.300 1.300 0 1 0 .01 0z" to "M6 2h12v20H6z"),
    "tablet" to ("" to "M3 5h18v14H3zM10.500 16.500h3"),
    "headphones" to ("M3 13h4.500v7H5a2 2 0 0 1-2-2zM16.500 13H21v5a2 2 0 0 1-2 2h-2.500z" to "M3.500 14v-2a8.500 8.500 0 0 1 17 0v2"),
    "right" to ("" to "M9 6l6 6-6 6"), "sliders" to ("" to "M4 8h10M18 8h2M16 6v4M4 16h2M10 16h10M8 14v4"), "close" to ("" to "M6 6l12 12M18 6L6 18"))

@Composable
fun GlassIcon(name: String, size: Dp, tint: Color = Color.White, modifier: Modifier = Modifier) {
    val paths = remember(name) {
        val (fill, line) = SOLID.getValue(name)
        fun parse(d: String) = if (d.isEmpty()) null else PathParser().parsePathString(d).toPath().apply { fillType = PathFillType.EvenOdd }
        parse(fill) to parse(line)
    }
    Canvas(modifier.size(size)) {
        scale(this.size.width / 24f, Offset.Zero) {
            paths.first?.let { drawPath(it, tint) }
            paths.second?.let { drawPath(it, tint, style = Stroke(1.9f, cap = StrokeCap.Round, join = StrokeJoin.Round)) }
        }
    }
}
