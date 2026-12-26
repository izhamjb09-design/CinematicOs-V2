package com.cinematic.os

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/** How the chosen tab is marked. */
val TAB_EFFECTS get() = listOf(say("Glide", "Luncur"), say("Glow", "Cahaya"), say("Line", "Garis"))

/**
 * The tabs in one quiet bar. The mark runs from tab to tab: its leading edge hurries and the other follows, so it stretches like a drop
 * and draws itself together again. Everything is drawn from two numbers, so nothing is laid out while it moves.
 */
@Composable
fun TabStrip(tabs: List<String>, tab: String, select: (String) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val effect = LocalSys.current.tabs
    val moves = LocalMoves.current
    val places = remember { mutableStateMapOf<String, Pair<Float, Float>>() }
    val left = remember { Animatable(0f) }
    val right = remember { Animatable(0f) }
    var placed by remember { mutableStateOf(false) }
    val goal = places[tab]
    LaunchedEffect(goal, moves.level) {
        val (a, b) = goal ?: return@LaunchedEffect
        if (!placed || moves.still || !moves.travels) { left.snapTo(a); right.snapTo(b); placed = true; return@LaunchedEffect }
        val forward = a > left.value
        val quick = spring<Float>(.82f, 900f); val slow = spring<Float>(.78f, 260f)
        launch { left.animateTo(a, if (forward) slow else quick) }
        launch { right.animateTo(b, if (forward) quick else slow) }
    }
    val lead = colors.primary
    Surface(shape = RoundedCornerShape(Radius.medium), color = colors.surface.copy(alpha = .68f), border = BorderStroke(1.dp, colors.outlineVariant)) {
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(4.dp).drawBehind {
            if (!placed) return@drawBehind
            val x = minOf(left.value, right.value); val w = kotlin.math.abs(right.value - left.value)
            when (effect) {
                1 -> {
                    // A soft light below the word, wider while it travels
                    val middle = Offset(x + w / 2, size.height * .62f); val r = w * .62f
                    drawCircle(Brush.radialGradient(listOf(lead.copy(alpha = .55f), lead.copy(alpha = .16f), Color.Transparent), middle, r.coerceAtLeast(1f)), r.coerceAtLeast(1f), middle)
                }
                2 -> { val h = 3.dp.toPx(); val inset = 16.dp.toPx(); drawRoundRect(lead, Offset(x + inset, size.height - h - 3.dp.toPx()), Size((w - inset * 2).coerceAtLeast(h), h), CornerRadius(h / 2)) }
                else -> {
                    val r = CornerRadius(minOf(14.dp.toPx(), size.height / 2))
                    drawRoundRect(lead, Offset(x, 0f), Size(w, size.height), r)
                    // A lighter rim on top, as on a drop of liquid
                    drawRoundRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = .28f), Color.Transparent), 0f, size.height * .6f), Offset(x, 0f), Size(w, size.height), r)
                }
            }
        }, Arrangement.spacedBy(2.dp)) {
            tabs.forEach { name -> key(name) {
                val on = tab == name
                val touch = remember { MutableInteractionSource() }
                val held by touch.collectIsPressedAsState()
                val size by animateFloatAsState(if (held) .93f else if (on && effect == 1) 1.06f else 1f, spring(.55f, 520f), label = "tab")
                val ink by animateColorAsState(if (!on) colors.onBackground.copy(alpha = if (effect == 0) 1f else .74f) else if (effect == 0) colors.onPrimary else if (effect == 1) colors.onBackground else lead, if (moves.still) tween(0) else tween(220), label = "ink")
                Box(Modifier.onGloballyPositioned { val a = it.positionInParent().x; places[name] = a to a + it.size.width }.clickable(touch, null) { select(name) }.semantics { selected = on; role = Role.Tab }
                    .padding(horizontal = 16.dp, vertical = 10.dp).graphicsLayer { scaleX = size; scaleY = size }) { Text(tr(name), color = ink, style = MaterialTheme.typography.labelLarge) }
            } }
        }
    }
}
