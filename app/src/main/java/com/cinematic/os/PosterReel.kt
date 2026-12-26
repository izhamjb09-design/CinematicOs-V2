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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** How far the posters lie from their resting place, in pixels. Read while drawing only. */
class Reel(private val scope: CoroutineScope) {
    val x = Animatable(0f)
    var step by mutableFloatStateOf(1000f)
    var held by mutableStateOf(false)
    private var busy = false
    fun drag(to: Float) { scope.launch { x.snapTo(to) } }
    /** Slides to a neighbour, [to] 1 or -1, and lets [turn] make it the middle one; 0 goes back. */
    fun settle(to: Int, calm: Boolean, turn: (Int) -> Unit) {
        if (busy) return
        if (to == 0) { scope.launch { x.animateTo(0f, spring(.9f, 500f)) }; return }
        busy = true
        scope.launch {
            try { if (!calm) x.animateTo(-to * step, tween((300 * (1f - abs(x.value) / step)).toInt().coerceIn(120, 300), easing = FastOutSlowInEasing)); turn(to) }
            finally { busy = false; x.snapTo(0f) }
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
                    val far = abs(moved) > reel.step * .18f || abs(v) > 500.dp.toPx() && v * moved > 0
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

/** The words beside the posters step aside with them. */
fun Modifier.followReel(reel: Reel) = graphicsLayer { val p = reel.x.value / reel.step; translationX = p * size.width * .22f; alpha = (1f - abs(p) * 1.5f).coerceIn(0f, 1f) }

/** The poster in the middle and, while it moves, the two beside it. The same picture stays alive when it becomes the middle one, so nothing blinks. */
@Composable
fun <T : Any> PosterReel(reel: Reel, before: T?, now: T, after: T?, id: (T) -> String, modifier: Modifier, show: @Composable (T, Boolean) -> Unit) {
    val gap = with(LocalDensity.current) { 18.dp.toPx() }
    // With two posters the same one lies on both sides
    val both = before != null && after != null && id(before) == id(after)
    Box(modifier.clipToBounds().onSizeChanged { reel.step = it.width + gap }) {
        listOfNotNull(before?.takeIf { !both && id(it) != id(now) }?.let { -1 to it }, 0 to now, after?.takeIf { id(it) != id(now) }?.let { 1 to it }).forEach { (place, item) ->
            key(id(item)) {
                Box(Modifier.fillMaxSize().graphicsLayer {
                    val x = reel.x.value
                    val at = if (both && place == 1 && x > 0) -1 else place
                    translationX = at * reel.step + x
                    if (at != 0 && x == 0f) alpha = 0f
                }) { show(item, place == 0) }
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
