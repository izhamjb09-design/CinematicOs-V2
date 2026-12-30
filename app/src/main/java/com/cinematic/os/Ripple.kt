package com.cinematic.os

import android.graphics.Bitmap
import android.os.SystemClock
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.dp
import kotlin.math.sqrt

/*
 * Liquid ripple: a press sends a wave through the wallpaper. Only the picture behind is bent, never icons or words, so everything stays easy to read. The picture is
 * drawn once more as a net whose knots are moved, only around the finger and only while a wave runs. This works from Android 10 on, without shaders.
 */
object Ripples {
    class Wave(val at: Offset, val strong: Float) { val start = SystemClock.uptimeMillis() }
    /** 0 off. Set from the theme, the settings and the state of the tablet. */
    var level = 0f
    val waves = mutableStateListOf<Wave>()
    fun drop(at: Offset, strong: Float) { if (level <= 0f) return; val n = SystemClock.uptimeMillis(); waves.removeAll { n - it.start > RIPPLE_LIFE * 1000 }; if (waves.size >= 3) waves.removeAt(0); waves += Wave(at, strong * level) }
    fun still() = waves.clear()
}
/** Listens to every press without taking it. The wave begins under the finger; letting go sends a smaller one after it, a swipe none. */
fun Modifier.wakesWater(): Modifier = pointerInput(Unit) { awaitEachGesture { val d = awaitFirstDown(false, PointerEventPass.Initial); if (Ripples.level <= 0f) return@awaitEachGesture; Ripples.drop(d.position, 1f)
    while (true) { val e = awaitPointerEvent(PointerEventPass.Initial); val p = e.changes.firstOrNull { it.id == d.id } ?: break; if ((p.position - d.position).getDistance() > viewConfiguration.touchSlop * 2 || e.changes.size > 1) break; if (!p.pressed) { if (p.uptimeMillis - d.uptimeMillis > 130) Ripples.drop(p.position, .55f); break } } } }

/** The bent part of the wallpaper [picture]. It lies directly on the wallpaper and has the same size and movement. */
@Composable
fun RippleLayer(picture: ImageBitmap?, light: Boolean) { val waves = Ripples.waves; if (picture == null || waves.isEmpty()) return
    var now by remember { mutableLongStateOf(SystemClock.uptimeMillis()) }; val place = remember { arrayOfNulls<LayoutCoordinates>(1) }
    LaunchedEffect(Unit) { while (Ripples.waves.isNotEmpty()) { withFrameNanos { }; now = SystemClock.uptimeMillis(); Ripples.waves.removeAll { now - it.start > RIPPLE_LIFE * 1000 } } }
    val net = remember { FloatArray((ACROSS + 1) * (DOWN + 1) * 2) }; val bitmap: Bitmap = remember(picture) { picture.asAndroidBitmap() }
    Canvas(Modifier.fillMaxSize().onGloballyPositioned { place[0] = it }) { val t0 = now; val w = size.width; val h = size.height; val reach = 190.dp.toPx(); val one = 1.dp.toPx(); val at = place[0]?.takeIf { it.isAttached }
        // The wallpaper drifts slowly; asked now, the place under the finger is right also then
        val run = waves.map { Triple(at?.windowToLocal(it.at) ?: it.at, (t0 - it.start) / 1000f, it.strong) }.filter { it.second in 0f..RIPPLE_LIFE }; if (run.isEmpty()) return@Canvas
        val s = maxOf(w / bitmap.width, h / bitmap.height); val bw = bitmap.width * s; val bh = bitmap.height * s; val x0 = (w - bw) / 2; val y0 = (h - bh) / 2; var i = 0
        for (r in 0..DOWN) for (c in 0..ACROSS) { val x = x0 + bw * c / ACROSS; val y = y0 + bh * r / DOWN; var mx = 0f; var my = 0f
            for ((p, t, k) in run) { val dx = x - p.x; val dy = y - p.y; if (dx > reach || dx < -reach || dy > reach || dy < -reach) continue; val far = sqrt(dx * dx + dy * dy); if (far < 1f) continue; val m = rippleShift(far / one, t, reach / one, k) * one; mx += dx / far * m; my += dy / far * m }
            net[i++] = x + mx; net[i++] = y + my }
        drawIntoCanvas { cv -> val n = cv.nativeCanvas; val save = n.save(); val clip = android.graphics.Path(); run.forEach { (p, _, _) -> clip.addCircle(p.x, p.y, reach, android.graphics.Path.Direction.CW) }; n.clipPath(clip); n.drawBitmapMesh(bitmap, ACROSS, DOWN, net, 0, null, 0, PAINT); n.restoreToCount(save) }
        // A thin light on the crest makes the wave readable on calm pictures
        run.forEach { (p, t, k) -> val q = t / RIPPLE_LIFE; val front = reach * .92f * (1f - (1f - q) * (1f - q)); val a = (1f - q) * (1f - q) * .16f * k; drawCircle((if (light) Color(0xFF30406A) else Color.White).copy(alpha = a.coerceIn(0f, 1f)), front, p, style = Stroke((7f * (1f - q) + 1f) * one)); drawCircle(Color.White.copy(alpha = (a * .8f).coerceIn(0f, 1f)), front * .84f, p, style = Stroke(1.2f * one)) } } }
private const val ACROSS = 72
private const val DOWN = 45
private val PAINT = android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG or android.graphics.Paint.ANTI_ALIAS_FLAG)
