package com.cinematic.os

import android.content.Context
import android.os.Vibrator
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.gestures.detectVerticalDragGestures

/** CinematicOS Liquid System: what the notification shade, the Control Center and Settings have in common. */

val LocalSys = compositionLocalOf { SysConfig() }

/** One set of movements for all three. Every panel, tile, slider and page takes its timing from here. */
class Moves(val level: Moving) {
    val still get() = level == Moving.OFF
    /** Movement across the screen. Without it things only fade. */
    val travels get() = level == Moving.FULL || level == Moving.LIGHT
    fun <T> quick(): FiniteAnimationSpec<T> = when (level) { Moving.OFF -> snap(); Moving.REDUCED -> tween(110); Moving.LIGHT -> tween(130); Moving.FULL -> spring(Spring.DampingRatioNoBouncy, Spring.StiffnessMedium) }
    fun <T> soft(): FiniteAnimationSpec<T> = when (level) { Moving.OFF -> snap(); Moving.REDUCED -> tween(140); Moving.LIGHT -> tween(190, easing = FastOutSlowInEasing); Moving.FULL -> spring(Spring.DampingRatioLowBouncy, Spring.StiffnessMediumLow) }
    /** How much a key gives way under the finger. */
    val press get() = when (level) { Moving.FULL -> .92f; Moving.LIGHT -> .96f; else -> 1f }

    fun open(side: Side): EnterTransition = when (level) {
        Moving.OFF -> EnterTransition.None
        Moving.REDUCED -> fadeIn(tween(140))
        Moving.LIGHT -> fadeIn(tween(140)) + slideInVertically(tween(200, easing = FastOutSlowInEasing)) { -it / 24 }
        Moving.FULL -> fadeIn(tween(170)) + scaleIn(spring(.78f, Spring.StiffnessMediumLow), .86f, TransformOrigin(if (side == Side.LEFT) 0f else 1f, 0f))
    }
    fun close(side: Side): ExitTransition = when (level) {
        Moving.OFF -> ExitTransition.None
        Moving.REDUCED -> fadeOut(tween(110))
        Moving.LIGHT -> fadeOut(tween(120))
        Moving.FULL -> fadeOut(tween(160)) + scaleOut(tween(190), .92f, TransformOrigin(if (side == Side.LEFT) 0f else 1f, 0f))
    }
    fun screenIn(): EnterTransition = when (level) { Moving.OFF -> EnterTransition.None; Moving.REDUCED -> fadeIn(tween(140)); Moving.LIGHT -> fadeIn(tween(160)); Moving.FULL -> fadeIn(tween(200)) + scaleIn(tween(260, easing = FastOutSlowInEasing), .97f) }
    fun screenOut(): ExitTransition = when (level) { Moving.OFF -> ExitTransition.None; else -> fadeOut(tween(130)) }
    /** From one settings page to another. [deeper]: into a page, otherwise back. */
    fun page(deeper: Boolean): ContentTransform = when (level) {
        Moving.OFF -> EnterTransition.None togetherWith ExitTransition.None
        Moving.REDUCED -> fadeIn(tween(130)) togetherWith fadeOut(tween(90))
        else -> { val way = if (deeper) 1 else -1; val ms = if (level == Moving.FULL) 260 else 180
            (slideInHorizontally(tween(ms, easing = FastOutSlowInEasing)) { it * way / 9 } + fadeIn(tween(ms))) togetherWith (slideOutHorizontally(tween(ms)) { -it * way / 14 } + fadeOut(tween(ms / 2))) }
    }
}
val LocalMoves = compositionLocalOf { Moves(Moving.FULL) }

/** The person's choice, made calmer by the battery saver, Lite mode or Android's own "remove animations". */
fun moving(sys: SysConfig, perf: PerfState): Moving = when {
    sys.motion == Moving.OFF -> Moving.OFF
    perf.reducedMotion || sys.motion == Moving.REDUCED -> Moving.REDUCED
    perf.level == AnimLevel.LOW || sys.motion == Moving.LIGHT -> Moving.LIGHT
    else -> Moving.FULL
}

fun canVibrate(c: Context) = runCatching { @Suppress("DEPRECATION") (c.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator).hasVibrator() }.getOrDefault(false)
/** A short tick for keys and tiles, when it is switched on and the device has a motor. */
@Composable
fun rememberTick(): () -> Unit {
    val haptic = LocalHapticFeedback.current
    val context = LocalContext.current
    val on = LocalSys.current.haptic && remember { canVibrate(context) }
    return remember(on) { { if (on) haptic.performHapticFeedback(HapticFeedbackType.LongPress) } }
}

/** Size of the Control Center's keys on this screen. The shade uses the same, so both have one scale. */
fun panelUnit(wide: Dp, tall: Dp): Dp = minOf(wide * (if (wide < 600.dp) .92f else if (tall > wide) .56f else .325f) / 6.04f, tall * .86f / 8.8f)

val LocalPanelFoot = compositionLocalOf { 0.dp }
/** The dimmed layer both panels lie on. A press beside them or a push upwards closes. [content] is drawn at the top on its own side.
 *  [tall] is its height in key sizes: a little too tall and everything gets slightly smaller, so nothing is cut off at the bottom. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PanelSheet(side: Side, layout: CcLayout, screen: ImageBitmap?, back: () -> Unit, close: () -> Unit, tall: Float = 0f, content: @Composable BoxWithConstraintsScope.(Glass) -> Unit) = BoxWithConstraints(Modifier.fillMaxSize()) {
    // Android keeps the strip of its hidden navigation bar to itself, so nothing to press may lie there
    val foot = WindowInsets.navigationBarsIgnoringVisibility.asPaddingValues().calculateBottomPadding()
    val u = panelUnit(maxWidth, maxHeight).let { if (tall > 0) minOf(it, maxOf(it * .84f, (maxHeight - foot - 34.dp) / tall)) else it }
    val perf = LocalPerf.current
    val picture = rememberUpdatedState(screen)
    val place = remember { mutableStateOf<LayoutCoordinates?>(null) }
    val glass = remember(layout.quality, layout.opacity, u, perf.level, perf.glass) { Glass(if (perf.level == AnimLevel.LOW || !perf.glass) GlassQuality.LITE else layout.quality, layout.opacity, picture, place, u) }
    var pulled by remember { mutableFloatStateOf(0f) }
    CompositionLocalProvider(LocalGlass provides glass, LocalPanelFoot provides foot) {
        Box(Modifier.fillMaxSize().onGloballyPositioned { glass.root = it }.drawBehind { val whole = picture.value
                // The page behind goes out of focus as a whole, so that words without a pane of their own stay readable
                if (layout.grid && whole != null) drawImage(whole, dstSize = androidx.compose.ui.unit.IntSize(size.width.toInt(), size.height.toInt()), filterQuality = androidx.compose.ui.graphics.FilterQuality.Medium)
                drawRect(Color.Black.copy(alpha = if (!layout.grid) .24f else if (whole != null) .3f else .62f)) }.clickable(remember { MutableInteractionSource() }, null) { back() }
            .pointerInput(Unit) { detectVerticalDragGestures(onDragStart = { pulled = 0f }, onDragEnd = { if (pulled < -60f) close() }) { _, dy -> pulled += dy } }
            .windowInsetsPadding(WindowInsets.displayCutout).padding(16.dp), if (side == Side.LEFT) Alignment.TopStart else Alignment.TopEnd) { this@BoxWithConstraints.content(glass) }
    }
}
