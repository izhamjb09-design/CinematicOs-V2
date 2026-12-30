package com.cinematic.os

import android.os.SystemClock
import android.view.Choreographer
import androidx.compose.animation.core.*
import androidx.compose.foundation.gestures.FlingBehavior
import androidx.compose.foundation.gestures.ScrollScope
import androidx.compose.foundation.gestures.ScrollableDefaults
import androidx.compose.runtime.*
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.platform.LocalDensity
import kotlin.math.abs
import kotlinx.coroutines.withContext

/*
 * How things move, and how much is drawn while they do. One part of the Cinematic Performance Engine, which decides; nothing here runs unless a page moves.
 */

/** Follows every list inside the launcher at once, from the finger and from the run after it. */
object MotionEngine : NestedScrollConnection {
    /** Something scrolls at this moment. */
    var live by mutableStateOf(false); private set
    /** It scrolls so fast that nobody sees the finer glass: bent edges and soft shadows wait until it is slower. */
    var lean by mutableStateOf(false); private set
    /** How much of the bent edge is drawn, 0 to 1. It goes and comes over some pictures, never at once. */
    var fine by mutableFloatStateOf(1f); private set
    private val pace = ScrollPace(); private val watch = FrameWatch()
    private var density = 1f; private var last = 0L; private var running = false
    fun fit(d: Float) { density = d }
    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset { val way = abs(available.x) + abs(available.y); if (way > 0f) moved(way); return Offset.Zero }
    private fun moved(px: Float) { val now = SystemClock.uptimeMillis(); val e = CinematicPerformanceEngine; last = now; if (!live) { live = true; pace.begin(now); watch.begin() }
        val next = leanWhile(e.state, pace.add(px / density, now), true, e.strained); if (next != lean) lean = next
        if (!running) { running = true; Choreographer.getInstance().postFrameCallback(beat) } }
    private fun soften(): Boolean { val to = if (lean) 0f else 1f; if (fine != to) fine = if (abs(fine - to) < .13f) to else fine + (if (to > fine) .12f else -.12f); return fine != to }
    /** Runs only from the first to the last movement: notices the end, and counts pictures that came late. */
    private val beat = object : Choreographer.FrameCallback { override fun doFrame(t: Long) { if (live) watch.frame(t); val going = soften()
        if (live && SystemClock.uptimeMillis() - last > 110) { live = false; lean = false; CinematicPerformanceEngine.scrolled(watch.end()); Choreographer.getInstance().postFrameCallback(this) }
        else if (!live && !going) running = false else Choreographer.getInstance().postFrameCallback(this) } }
}

/** How a list runs on after the finger lets go. */
object ScrollPhysicsController {
    /** Its length does not depend on the animation speed or on Android's own animation switch: it is a movement of the hand, not a decoration. */
    private object Plain : MotionDurationScale { override val scaleFactor get() = 1f }
    class Glide(private val decay: DecayAnimationSpec<Float>, private val most: Float) : FlingBehavior {
        override suspend fun ScrollScope.performFling(initialVelocity: Float): Float { if (abs(initialVelocity) <= 1f) return initialVelocity
            return withContext(Plain) { var left = initialVelocity; var before = 0f
                AnimationState(0f, initialVelocity.coerceIn(-most, most)).animateDecay(decay) { val step = value - before; val used = scrollBy(step); before = value; left = velocity; if (abs(step - used) > .5f) cancelAnimation() }; left } }
    }
}
/** The one way every list of the launcher runs on. Smooth: slows down evenly until it stands. Light: Android's own, shorter run. */
@Composable
fun rememberGlide(): FlingBehavior { val state = LocalPerf.current; val d = LocalDensity.current
    return if (state.glide == Glides.LIGHT) ScrollableDefaults.flingBehavior() else remember(d) { ScrollPhysicsController.Glide(exponentialDecay(GLIDE_DRAG, GLIDE_END * d.density), GLIDE_MOST * d.density) } }
