package com.cinematic.os

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import kotlin.math.abs

/**
 * A swipe inwards from the left or right edge of the launcher's own window. Tablets normally answer it themselves and tell the launcher "Back"; then the
 * touch is cancelled and nothing happens here. Some do not while an app fills the whole screen: they pass the touch on, and this makes it Back all the same.
 * It sees only touches that Android gives to this window, and leaves the tablet's own gestures alone. All lengths in dp.
 */
class SideBack {
    private var x0 = 0f; private var y0 = 0f; private var at = 0L; private var way = 0
    /** The swipe is one of these; nothing below it may use the rest of it. */
    var took = false
        private set
    /** When the last one was finished. */
    var last = 0L
        private set
    /** For the arrow: how far the finger came, from which side and at which height. */
    var pull by mutableFloatStateOf(0f)
        private set
    var fromRight by mutableStateOf(false)
        private set
    var height by mutableFloatStateOf(0f)
        private set

    fun down(x: Float, y: Float, width: Float, now: Long) {
        stop()
        // Not at the very top, where the panels open
        way = if (y < 56f) 0 else if (x <= EDGE) 1 else if (x >= width - EDGE) -1 else 0
        x0 = x; y0 = y; at = now
    }
    fun move(x: Float, y: Float) {
        if (way == 0) return
        val dx = (x - x0) * way; val dy = abs(y - y0)
        if (!took) { if (dy > 14f && dy > dx) { way = 0; return }; if (dx > 16f && dx > dy * 1.3f) { took = true; fromRight = way < 0; height = y } }
        if (took) pull = dx.coerceAtLeast(0f)
    }
    /** True when the finger went far enough. Pushing it back to the edge before letting go changes one's mind. */
    fun up(now: Long): Boolean { val back = took && pull >= FAR && now - at < 2500; stop(); if (back) last = now; return back }
    fun stop() { way = 0; took = false; pull = 0f }

    companion object { const val EDGE = 24f; const val FAR = 40f }
}

/** A small arrow at the edge while the finger pulls. */
@Composable
fun SideArrow(back: SideBack) {
    val on by remember { derivedStateOf { back.pull > 0f } }
    if (!on) return
    Canvas(Modifier.fillMaxSize()) {
        val part = (back.pull / SideBack.FAR).coerceIn(0f, 1f)
        val r = 24.dp.toPx(); val away = -r + part * (r + 22.dp.toPx())
        val c = Offset(if (back.fromRight) size.width - away else away, (back.height.dp.toPx()).coerceIn(r, size.height - r))
        drawCircle(Color(0xE6202531), r, c); drawCircle(Color.White.copy(alpha = .3f), r, c, style = Stroke(1.dp.toPx()))
        val w = 5.dp.toPx(); val h = 9.dp.toPx()
        drawPath(Path().apply { moveTo(c.x + w * .6f, c.y - h); lineTo(c.x - w, c.y); lineTo(c.x + w * .6f, c.y + h) }, Color.White.copy(alpha = if (part >= 1f) 1f else .45f), style = Stroke(2.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}
