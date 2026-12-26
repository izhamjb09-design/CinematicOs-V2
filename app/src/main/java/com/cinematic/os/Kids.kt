package com.cinematic.os

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlin.math.sin
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/* The look of the Kids tab: its colours, buttons and the sky drawn when YouTube Kids has no picture to show. */

val KIDS_INK = Color(0xFF10182F)
val KIDS_SUN = Color(0xFFFFD27A)

@Composable
fun KidsButton(text: String, main: Boolean, click: () -> Unit) {
    val touch = remember { MutableInteractionSource() }
    val size by animateFloatAsState(if (touch.collectIsPressedAsState().value) .95f else 1f, spring(.5f, 600f), label = "press")
    Surface(click, Modifier.graphicsLayer { scaleX = size; scaleY = size }, shape = CircleShape, color = if (main) KIDS_SUN else Color.White.copy(alpha = .16f), contentColor = if (main) KIDS_INK else Color.White,
        border = if (main) null else BorderStroke(1.dp, Color.White.copy(alpha = .34f)), interactionSource = touch) {
        Text(text, Modifier.padding(horizontal = 24.dp, vertical = 16.dp), fontWeight = FontWeight.Bold, maxLines = 1, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
fun KidsSky(modifier: Modifier) {
    val perf = LocalPerf.current
    val time = remember { mutableFloatStateOf(0f) }
    if (perf.moving && LocalHomeAnim.current > 0) WhileVisible(Unit) {
        var last = android.os.SystemClock.uptimeMillis()
        while (true) { delay(perf.pause()); val now = android.os.SystemClock.uptimeMillis(); time.floatValue += (now - last).coerceAtMost(100) / 1000f; last = now }
    }
    Canvas(modifier) {
        val t = time.floatValue; val w = size.width; val h = size.height
        drawRect(Brush.verticalGradient(listOf(Color(0xFF131B4A), Color(0xFF2C3C94), Color(0xFF5D63C6))))
        for (i in 0 until 30) {
            val x = (i * 0.6180340f) % 1f * w; val y = (i * 0.3819660f + .07f) % 1f * h * .62f
            drawCircle(Color.White.copy(alpha = .35f + .3f * sin(t * .9f + i * 1.7f)), (1.1f + i % 3 * .7f).dp.toPx(), Offset(x, y))
        }
        // Moon
        val r = h * .29f; val m = Offset(w * .8f, h * .5f + sin(t * .7f) * 5.dp.toPx())
        drawCircle(Brush.radialGradient(0f to KIDS_SUN.copy(alpha = .34f), .62f to KIDS_SUN.copy(alpha = .26f), 1f to Color.Transparent, center = m, radius = r * 1.6f), r * 1.6f, m); drawCircle(KIDS_SUN, r, m)
        drawCircle(Color(0xFFF2BC5E), r * .13f, m + Offset(-r * .52f, -r * .5f)); drawCircle(Color(0xFFF2BC5E), r * .09f, m + Offset(r * .6f, -r * .38f))
        val lid = if (t % 5.2f < .16f) .12f else 1f
        for (side in listOf(-1f, 1f)) {
            drawOval(KIDS_INK, m + Offset(side * r * .34f - r * .075f, -r * .02f - r * .11f * lid), Size(r * .15f, r * .22f * lid))
            drawCircle(Color(0xFFFF9C86).copy(alpha = .75f), r * .13f, m + Offset(side * r * .58f, r * .26f))
        }
        drawArc(KIDS_INK, 20f, 140f, false, m + Offset(-r * .24f, r * .02f), Size(r * .48f, r * .38f), style = Stroke(r * .06f, cap = StrokeCap.Round))
        balloon(Offset(w * .615f, h * .27f + sin(t * .55f + 1f) * 8.dp.toPx()), h * .115f)
        // Hills
        fun hill(color: Color, a: Float, b: Float, c: Float) = drawPath(Path().apply { moveTo(0f, h * a); cubicTo(w * .28f, h * (a - .2f), w * .42f, h * (b + .12f), w * .66f, h * b); cubicTo(w * .82f, h * (b - .08f), w * .92f, h * c, w, h * c); lineTo(w, h); lineTo(0f, h); close() }, color)
        hill(Color(0xFF2A7F9E), .92f, .84f, .78f); hill(Color(0xFF2FB39B), 1.02f, .93f, .86f)
        for (i in 0..2) {
            val wide = h * (.34f - i * .06f); val span = w + wide * 2
            cloud(Offset((w * (.52f + i * .27f) + t * (5f - i).dp.toPx()) % span - wide, h * (.16f + i * .2f)), wide, Color.White.copy(alpha = .9f - i * .2f))
        }
        // Keeps the words readable
        drawRect(Brush.horizontalGradient(listOf(Color(0xFF0C1236).copy(alpha = .78f), Color(0xFF0C1236).copy(alpha = .45f), Color.Transparent), endX = w * .64f))
    }
}
private fun DrawScope.cloud(at: Offset, w: Float, color: Color) {
    // One outline, so the overlaps of a see-through cloud do not show
    val p = Path().apply {
        moveTo(at.x + w * .16f, at.y + w * .36f)
        cubicTo(at.x - w * .06f, at.y + w * .36f, at.x - w * .04f, at.y + w * .12f, at.x + w * .17f, at.y + w * .15f)
        cubicTo(at.x + w * .22f, at.y - w * .1f, at.x + w * .55f, at.y - w * .1f, at.x + w * .62f, at.y + w * .08f)
        cubicTo(at.x + w * .8f, at.y - w * .01f, at.x + w * .92f, at.y + w * .1f, at.x + w * .88f, at.y + w * .18f)
        cubicTo(at.x + w * 1.06f, at.y + w * .2f, at.x + w * 1.02f, at.y + w * .36f, at.x + w * .86f, at.y + w * .36f); close()
    }
    drawPath(p, color)
}
private fun DrawScope.balloon(at: Offset, r: Float) {
    val coral = Color(0xFFFF8F7A)
    drawLine(Color.White.copy(alpha = .7f), at + Offset(-r * .42f, r * .8f), at + Offset(-r * .2f, r * 1.6f), r * .05f); drawLine(Color.White.copy(alpha = .7f), at + Offset(r * .42f, r * .8f), at + Offset(r * .2f, r * 1.6f), r * .05f)
    val skin = Path().apply { moveTo(at.x - r, at.y - r * .1f); cubicTo(at.x - r, at.y - r * 1.4f, at.x + r, at.y - r * 1.4f, at.x + r, at.y - r * .1f); cubicTo(at.x + r, at.y + r * .5f, at.x + r * .5f, at.y + r * .8f, at.x + r * .42f, at.y + r); lineTo(at.x - r * .42f, at.y + r); cubicTo(at.x - r * .5f, at.y + r * .8f, at.x - r, at.y + r * .5f, at.x - r, at.y - r * .1f); close() }
    drawPath(skin, coral)
    drawOval(Color(0xFFFFE3C2), at + Offset(-r * .36f, -r * 1.07f), Size(r * .72f, r * 2.05f))
    drawRoundRect(Color(0xFFC98A5A), at + Offset(-r * .28f, r * 1.55f), Size(r * .56f, r * .42f), CornerRadius(r * .1f))
}
