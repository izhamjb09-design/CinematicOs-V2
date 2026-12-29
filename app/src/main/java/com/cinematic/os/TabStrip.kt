package com.cinematic.os

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

/** How the chosen tab is shown. */
val TAB_EFFECTS get() = listOf(say("Icons", "Ikon"), say("Glass", "Kaca"), say("Large words", "Tulisan besar"), "Neon")

private class TabLook(val icon: String, val one: Color, val two: Color)
private val looks = mapOf(
    "Home" to TabLook("home", Color(0xFF8AB4F8), Color(0xFF5F7DFF)), "Movies" to TabLook("film", Color(0xFFFF7A8A), Color(0xFFB14BFF)), "Kids" to TabLook("kid", Color(0xFFFFC14D), Color(0xFFFF7A4D)),
    "Music" to TabLook("music", Color(0xFF4FE0B0), Color(0xFF2F9FE0)), "Gaming" to TabLook("game", Color(0xFFA98BFF), Color(0xFFFF6AD0)), "Apps" to TabLook("apps", Color(0xFF6FD3FF), Color(0xFF4F8BFF)))

/**
 * The tabs. In every style the mark runs from tab to tab: its leading edge hurries and the other follows, so it stretches like a drop and
 * draws itself together again.
 */
@Composable
fun TabStrip(tabs: List<String>, tab: String, select: (String) -> Unit) {
    val colors = MaterialTheme.colorScheme
    // Six words do not fit beside each other on a phone: signs then, and the word of the chosen tab
    val style = if (onPhone()) 0 else LocalSys.current.tabs; val small = onPhone()
    val moves = LocalMoves.current
    val places = remember(style) { mutableStateMapOf<String, Pair<Float, Float>>() }
    val left = remember(style) { Animatable(0f) }
    val right = remember(style) { Animatable(0f) }
    var placed by remember(style) { mutableStateOf(false) }
    val goal = places[tab]; val work = rememberCoroutineScope(); val tabNow by rememberUpdatedState(tab); val pick by rememberUpdatedState(select)
    LaunchedEffect(goal, moves.level, style) {
        val (a, b) = goal ?: return@LaunchedEffect
        if (!placed || moves.still || !moves.travels) { left.snapTo(a); right.snapTo(b); placed = true; return@LaunchedEffect }
        val forward = (a + b) / 2 > (left.value + right.value) / 2
        val quick = spring<Float>(.82f, 900f); val slow = spring<Float>(.78f, 280f)
        launch { left.animateTo(a, if (forward) slow else quick) }
        launch { right.animateTo(b, if (forward) quick else slow) }
    }
    val look = looks[tab] ?: TabLook("apps", colors.primary, colors.primary)
    val one by animateColorAsState(look.one, tween(350), label = "tab colour")
    val two by animateColorAsState(look.two, tween(350), label = "tab colour 2")
    val ink = colors.onBackground
    val mark = CinematicThemeEngine.mark; val pill = mark ?: if (colors.background.luminance() < .5f) Color.White else ink
    val row: @Composable () -> Unit = {
        Row(Modifier.horizontalScroll(rememberScrollState(), flingBehavior = rememberGlide()).padding(if (style == 2) 0.dp else 4.dp).pointerInput(style) {
            // The mark itself can be pulled to another tab
            awaitEachGesture { val down = awaitFirstDown(requireUnconsumed = false); val a = minOf(left.value, right.value); val b = maxOf(left.value, right.value); if (!placed || down.position.x !in a..b) return@awaitEachGesture
                var x = a; val c = awaitHorizontalTouchSlopOrCancellation(down.id) { p, over -> p.consume(); x += over } ?: return@awaitEachGesture; val far = (places.values.maxOfOrNull { it.second } ?: b) - (b - a)
                fun put() { val v = x.coerceIn(0f, far.coerceAtLeast(0f)); work.launch { left.snapTo(v); right.snapTo(v + b - a) } }
                put(); horizontalDrag(c.id) { p -> x += p.positionChange().x; p.consume(); put() }
                val mid = x.coerceIn(0f, far.coerceAtLeast(0f)) + (b - a) / 2; val near = places.minByOrNull { (_, s) -> kotlin.math.abs((s.first + s.second) / 2 - mid) }?.key ?: return@awaitEachGesture
                if (near != tabNow) pick(near) else { val s = places.getValue(near); work.launch { left.animateTo(s.first, spring(.8f, 500f)) }; work.launch { right.animateTo(s.second, spring(.8f, 500f)) } } } }.drawBehind {
            if (!placed) return@drawBehind
            val x = minOf(left.value, right.value); val w = kotlin.math.abs(right.value - left.value); val h = size.height
            val round = CornerRadius(h / 2)
            when (style) {
                0 -> drawRoundRect(pill, Offset(x, 0f), Size(w, h), round)
                1 -> {
                    drawRoundRect(Brush.verticalGradient(if (mark != null) listOf(mark, mark) else if (pill == Color.White) listOf(Color(0x4DFFFFFF), Color(0x26FFFFFF)) else listOf(Color(0xE6FFFFFF), Color(0x99FFFFFF))), Offset(x, 0f), Size(w, h), round)
                    // The bright rim of a piece of glass
                    val line = 1.2.dp.toPx()
                    drawRoundRect(Brush.verticalGradient(listOf(Color(0xCCFFFFFF), Color(0x4DFFFFFF), Color(0x80FFFFFF))), Offset(x + line / 2, line / 2), Size((w - line).coerceAtLeast(1f), h - line), round, style = Stroke(line))
                }
                2 -> {
                    val high = 4.dp.toPx(); val inset = 6.dp.toPx(); val wide = (w - inset * 2).coerceAtLeast(high)
                    for (g in 3 downTo 1) { val s = g * 3.dp.toPx(); drawRoundRect(one.copy(alpha = .12f), Offset(x + inset - s, h - high - s), Size(wide + s * 2, high + s * 2), CornerRadius(high / 2 + s)) }
                    drawRoundRect(one, Offset(x + inset, h - high), Size(wide, high), CornerRadius(high / 2))
                }
                else -> {
                    for (g in 3 downTo 1) { val s = g * 2.5.dp.toPx(); drawRoundRect(one.copy(alpha = .13f), Offset(x - s, -s), Size(w + s * 2, h + s * 2), CornerRadius(h / 2 + s)) }
                    drawRoundRect(Brush.linearGradient(listOf(one, two), Offset(x, 0f), Offset(x + w, h)), Offset(x, 0f), Size(w, h), round)
                }
            }
        }, Arrangement.spacedBy(if (style == 2) 4.dp else 2.dp), Alignment.CenterVertically) {
            tabs.forEach { name -> key(name, style) {
                val on = tab == name
                val touch = remember { MutableInteractionSource() }
                val held by touch.collectIsPressedAsState()
                val press by animateFloatAsState(if (held) .93f else 1f, spring(.55f, 520f), label = "tab")
                val word by animateColorAsState(when { style == 0 -> if (!on) ink else if (mark != null) Color.White else if (pill == Color.White) Color(0xFF10141B) else colors.background; style == 3 && on -> Color(0xFF0B0F18); on -> ink; style == 2 -> ink.copy(alpha = .62f); else -> ink.copy(alpha = .84f) }, if (moves.still) tween(0) else tween(220), label = "ink")
                Row(Modifier.onGloballyPositioned { val a = it.positionInParent().x; places[name] = a to a + it.size.width }.clickable(touch, null) { select(name) }.semantics { selected = on; role = Role.Tab; if (style == 0) contentDescription = tr(name) }
                    .heightIn(min = 44.dp).padding(horizontal = when (style) { 0 -> if (small) 10.5.dp else 14.dp; 2 -> 6.dp; else -> 17.dp }).graphicsLayer { scaleX = press; scaleY = press }, verticalAlignment = Alignment.CenterVertically) {
                    when (style) {
                        0 -> {
                            LineIcon(looks[name]?.icon ?: "apps", word, 21.dp)
                            AnimatedVisibility(on, enter = if (moves.still) expandHorizontally(tween(0)) else expandHorizontally(spring(.85f, 420f)) + fadeIn(tween(220, 60)), exit = if (moves.still) shrinkHorizontally(tween(0)) else shrinkHorizontally(spring(1f, 500f)) + fadeOut(tween(120))) {
                                Text(tr(name), Modifier.padding(start = 9.dp, end = 4.dp), color = word, maxLines = 1, softWrap = false, style = MaterialTheme.typography.labelLarge)
                            }
                        }
                        2 -> {
                            val big by animateFloatAsState(if (on) 25f else 17f, if (moves.still) tween(0) else spring(.8f, 420f), label = "size")
                            Text(tr(name), color = word, fontSize = big.sp, lineHeight = 32.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium, maxLines = 1, softWrap = false)
                        }
                        else -> Text(tr(name), color = word, maxLines = 1, softWrap = false, style = MaterialTheme.typography.labelLarge)
                    }
                }
            } }
        }
    }
    if (style == 2) row()
    else if ((style == 1 || small) && !LocalLook.current.classic) Box(Modifier.frost(tintOf(Tone.FOLLOW), 26.dp)) { row() }
    else Surface(shape = CircleShape, color = colors.surface.copy(alpha = .68f), border = BorderStroke(1.dp, if (style == 1) ink.copy(alpha = .16f) else colors.outlineVariant)) { row() }
}
