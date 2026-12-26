package com.cinematic.os

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Where the row of posters stands. Every poster has a place of its own that never changes, and only [at] moves. So a poster that slid in simply
 * stays where it is: nothing jumps back and is drawn anew, which is what makes a picture blink.
 */
class Reel(private val scope: CoroutineScope) {
    /** The place in sight, in posters. Read while drawing only. */
    val at = Animatable(0f)
    /** The place of the poster in the middle. */
    var base by mutableIntStateOf(0)
    var step by mutableFloatStateOf(1000f)
    var held by mutableStateOf(false)
    private var busy = false
    fun drag(pixels: Float) { if (!busy) scope.launch { at.snapTo(base - pixels / step) } }
    /** Slides to a neighbour, [to] 1 or -1, and lets [turn] make it the middle one; 0 goes back. */
    fun settle(to: Int, calm: Boolean, turn: (Int) -> Unit) {
        if (busy) return
        if (to == 0) { scope.launch { at.animateTo(base.toFloat(), spring(.9f, 500f)) }; return }
        busy = true
        val goal = base + to
        scope.launch {
            try { if (!calm) at.animateTo(goal.toFloat(), tween((460 * abs(goal - at.value)).toInt().coerceIn(170, 460), easing = FastOutSlowInEasing)) }
            finally { turn(to); base = goal; at.snapTo(goal.toFloat()); busy = false }
        }
    }
}
@Composable
fun rememberReel(): Reel { val scope = rememberCoroutineScope(); return remember { Reel(scope) } }

/**
 * Sideways drags inside this area move the posters. It takes them before the player, the buttons and the tabs see them;
 * presses and scrolling up and down go through untouched.
 */
fun Modifier.posterDrag(reel: Reel, on: Boolean, calm: Boolean, turn: (Int) -> Unit): Modifier = composed {
    val latest by rememberUpdatedState(turn)
    if (!on) return@composed this
    semantics {
        customActions = listOf(CustomAccessibilityAction(say("Next poster", "Poster seterusnya")) { reel.settle(1, calm) { latest(it) }; true },
            CustomAccessibilityAction(say("Previous poster", "Poster sebelumnya")) { reel.settle(-1, calm) { latest(it) }; true })
    }.pointerInput(reel, calm) {
        awaitEachGesture {
            val down = awaitFirstDown(false, PointerEventPass.Initial)
            val speed = VelocityTracker()
            speed.addPosition(down.uptimeMillis, down.position)
            var from = 0f
            var moved = 0f
            var mine = false
            try {
                while (true) {
                    val c = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id } ?: break
                    val d = c.position - down.position
                    val slop = viewConfiguration.touchSlop
                    if (!mine) {
                        if (abs(d.y) > slop && abs(d.y) >= abs(d.x)) break
                        // Measured from the first touch: on a busy tablet a whole swipe may arrive as one step, or only with the finger's last sign
                        if (abs(d.x) > slop) { mine = true; from = down.position.x + if (d.x > 0) slop else -slop; reel.held = true }
                    }
                    if (mine) { c.consume(); speed.addPosition(c.uptimeMillis, c.position); moved = c.position.x - from; reel.drag(moved) }
                    if (!c.pressed) break
                }
            } finally {
                if (mine) {
                    reel.held = false
                    val v = speed.calculateVelocity().x
                    val far = abs(moved) > minOf(reel.step * .18f, 110.dp.toPx()) || abs(v) > 500.dp.toPx() && v * moved > 0
                    reel.settle(if (!far) 0 else if (moved < 0) 1 else -1, calm) { latest(it) }
                }
            }
        }
    }
}

/** A press that did not move. A swipe never counts, not even when the tablet was too busy to report the way in between. */
fun Modifier.posterTap(label: String, tap: () -> Unit): Modifier = composed {
    val latest by rememberUpdatedState(tap)
    semantics { onClick(label) { latest(); true } }.pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown()
            while (true) {
                val c = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                if (c.isConsumed || (c.position - down.position).getDistance() > viewConfiguration.touchSlop) break
                if (!c.pressed) { if (c.uptimeMillis - down.uptimeMillis < 800) { c.consume(); latest() }; break }
            }
        }
    }
}

/** The words over the posters step aside with them. */
@Composable
fun Modifier.followReel(reel: Reel): Modifier {
    val base = reel.base
    return graphicsLayer { val p = base - reel.at.value; translationX = p * size.width * .22f; alpha = (1f - abs(p) * 3f).coerceIn(0f, 1f) }
}

/**
 * The poster in the middle and the two beside it. A poster that is chosen in another way, for one from the row below, fades in over the last one.
 */
@Composable
fun <T : Any> PosterReel(reel: Reel, before: T?, now: T, after: T?, id: (T) -> String, modifier: Modifier, show: @Composable (T, Boolean) -> Unit) {
    val base = reel.base
    val name = id(now)
    val last = remember { arrayOfNulls<Any>(2) }
    // The one that was here until now, when no slide brought the new one
    val under = remember(name) {
        @Suppress("UNCHECKED_CAST") val old = last[0] as T?
        val still = if (old != null && last[1] == base && id(old) != name) old else null
        last[0] = now; last[1] = base
        still
    }
    SideEffect { last[1] = base }
    val fade = remember(name) { Animatable(if (under == null) 1f else 0f) }
    LaunchedEffect(name) { if (fade.value < 1f) fade.animateTo(1f, tween(620)) }
    val covered by remember(name) { derivedStateOf { fade.value >= 1f } }
    // With two posters the same one lies on both sides
    val both = before != null && after != null && id(before) == id(after)
    Box(modifier.clipToBounds().onSizeChanged { reel.step = it.width.toFloat() }) {
        val rows = listOfNotNull(under?.takeIf { !covered }?.let { 0 to it }, before?.takeIf { !both && id(it) != name }?.let { -1 to it }, 0 to now, after?.takeIf { id(it) != name }?.let { 1 to it }).distinctBy { id(it.second) }
        rows.forEach { (place, item) ->
            key(id(item)) {
                Box(Modifier.fillMaxSize().graphicsLayer {
                    val away = reel.at.value - base
                    val x = (if (both && place == 1 && away < 0) -1 else place) - away
                    translationX = x * size.width
                    alpha = if (abs(x) >= 1f) 0f else if (item === now) fade.value else 1f
                }) { show(item, item === now) }
            }
        }
    }
}

/** Which poster is on: dots, or numbers when there are many. */
@Composable
fun ReelDots(count: Int, at: Int) {
    if (count !in 2..500 || at < 0) return
    if (count > 16) Text("${at + 1} / $count", color = Color.White.copy(alpha = .8f), style = MaterialTheme.typography.labelMedium)
    else Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        repeat(count) { i -> Box(Modifier.size(if (i == at) 18.dp else 6.dp, 6.dp).clip(CircleShape).background(Color.White.copy(alpha = if (i == at) 1f else .4f))) }
    }
}
