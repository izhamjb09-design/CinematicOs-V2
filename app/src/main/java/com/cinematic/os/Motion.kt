package com.cinematic.os

import android.app.Activity
import androidx.compose.animation.core.AnimationState
import androidx.compose.animation.core.animateDecay
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.foundation.gestures.FlingBehavior
import androidx.compose.foundation.gestures.ScrollScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import kotlin.math.abs

/** A long, soft glide after the finger lets go. */
private class Glide : FlingBehavior {
    private val decay = exponentialDecay<Float>(frictionMultiplier = .62f, absVelocityThreshold = 4f)
    override suspend fun ScrollScope.performFling(initialVelocity: Float): Float {
        if (abs(initialVelocity) < 1f) return initialVelocity
        var left = initialVelocity
        var last = 0f
        AnimationState(0f, initialVelocity).animateDecay(decay) {
            val step = value - last
            val used = scrollBy(step)
            last = value
            left = velocity
            // The end of the list was reached
            if (abs(step - used) > .5f) cancelAnimation()
        }
        return left
    }
}

@Composable
fun rememberGlide(): FlingBehavior = remember { Glide() }

/** True while a page scrolls. Moving scenery behind it waits, so every frame goes to the list. */
var scrolling by mutableStateOf(false)
    private set

/** Nobody has touched the launcher for a while: scenery draws fewer pictures and the screen leaves its fastest rate. */
var resting by mutableStateOf(false)

/** Wait between two pictures of moving scenery. */
fun PerfState.pause() = if (resting) maxOf(frameMillis, 50L) else frameMillis

@Composable
fun RestWatcher(touched: () -> Long) {
    val at = touched()
    LaunchedEffect(at) { resting = false; kotlinx.coroutines.delay(40_000); resting = true }
    DisposableEffect(Unit) { onDispose { resting = false } }
}

/** A value from 0 to 1 that repeats, drawn about 30 times a second instead of at the screen's full rate. */
@Composable
fun rememberSlowLoop(millis: Int, on: Boolean): State<Float>? {
    if (!on) return null
    val perf = LocalPerf.current
    val value = remember { mutableFloatStateOf(0f) }
    WhileVisible(millis) { while (true) { kotlinx.coroutines.delay(perf.pause()); value.floatValue = (android.os.SystemClock.uptimeMillis() % millis) / millis.toFloat() } }
    return value
}

@Composable
fun QuietWhile(moving: () -> Boolean) {
    LaunchedEffect(Unit) { snapshotFlow { moving() }.collect { scrolling = it } }
    DisposableEffect(Unit) { onDispose { scrolling = false } }
}

fun Modifier.smoothScroll(): Modifier = composed {
    val state = rememberScrollState()
    QuietWhile { state.isScrollInProgress }
    verticalScroll(state, flingBehavior = rememberGlide())
}

/**
 * Scroll reveal: an item rises, grows and fades in while it comes up from the bottom of the screen, following the finger.
 * The position is only read while drawing, so scrolling does not rebuild anything.
 */
fun Modifier.reveal(): Modifier = composed {
    val perf = LocalPerf.current
    if (LocalHomeAnim.current == 0 || perf.level == AnimLevel.LOW || perf.reducedMotion) return@composed this
    val part = remember { mutableFloatStateOf(1f) }
    val travel = with(LocalDensity.current) { 150.dp.toPx() }
    onGloballyPositioned { me ->
        val top = me.positionInRoot().y
        val p = ((me.findRootCoordinates().size.height - top) / minOf(travel, me.size.height * .8f + travel * .4f)).coerceIn(0f, 1f)
        if (abs(p - part.floatValue) > .002f || p == 1f || p == 0f) part.floatValue = p
    }.graphicsLayer {
        val p = part.floatValue
        val eased = 1f - (1f - p) * (1f - p)
        alpha = eased
        translationY = (1f - eased) * 64.dp.toPx()
        scaleX = .9f + eased * .1f
        scaleY = scaleX
    }
}

/** Asks for the smoothest picture rate the screen has (120 a second on the MatePad 11), unless effects are reduced. */
@Composable
fun SmoothDisplay(activity: Activity) {
    val perf = LocalPerf.current
    val calm = perf.level == AnimLevel.LOW || resting
    LaunchedEffect(calm) {
        @Suppress("DEPRECATION") val display = activity.windowManager.defaultDisplay
        val now = display.mode
        val best = display.supportedModes.filter { it.physicalWidth == now.physicalWidth && it.physicalHeight == now.physicalHeight }.maxByOrNull { it.refreshRate }
        activity.window.attributes = activity.window.attributes.apply { preferredDisplayModeId = if (calm || best == null) 0 else best.modeId }
    }
}
