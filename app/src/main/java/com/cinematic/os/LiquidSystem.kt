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
import androidx.compose.ui.graphics.graphicsLayer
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
/** The layer both panels lie on. A press beside them closes, up and down moves the panel with the finger. [soft]: the blurred wallpaper of this page, where it is known;
 *  elsewhere the glass shows [screen], a blurred picture taken as the panel opens. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PanelSheet(sheet: Sheet, layout: CcLayout, screen: ImageBitmap?, soft: ImageBitmap?, back: () -> Unit, content: @Composable BoxWithConstraintsScope.(Glass) -> Unit) = Box(Modifier.fillMaxSize()) {
    // Android keeps the strip of its hidden navigation bar to itself, so nothing to press may lie there
    val foot = WindowInsets.navigationBarsIgnoringVisibility.asPaddingValues().calculateBottomPadding()
    val size = androidx.compose.ui.platform.LocalConfiguration.current; val u = phoneSize().let { k -> panelUnit((size.screenWidthDp / k).dp, (size.screenHeightDp / k).dp) }
    val perf = LocalPerf.current; val one = LocalLook.current.skin == Skin.ONEUI
    val picture = rememberUpdatedState(screen)
    val place = remember { mutableStateOf<LayoutCoordinates?>(null) }
    val glass = remember(layout.quality, layout.opacity, u, perf.level, perf.glass) { Glass(if (perf.level == AnimLevel.LOW || !perf.glass) GlassQuality.LITE else layout.quality, layout.opacity, picture, place, u) }
    CompositionLocalProvider(LocalGlass provides glass, LocalPanelFoot provides foot, LocalLook provides LocalLook.current.let { l -> remember(l) { l.copy(shadow = 0) } }, LocalBehind provides soft.takeIf { glass.quality != GlassQuality.LITE }) {
        Box(Modifier.fillMaxSize().onGloballyPositioned { glass.root = it }.drawBehind { drawRect(Color.Black.copy(alpha = .24f * sheet.open)) }.clickable(remember { MutableInteractionSource() }, null) { back() }.pullsSheet(sheet)
            .underTop().padding(start = if (one) 8.dp else 16.dp, end = if (one) 8.dp else 16.dp, top = if (LocalTop.current > 0.dp) 4.dp else 16.dp, bottom = maxOf(foot, 12.dp)).graphicsLayer { translationY = (sheet.open - 1f) * 60.dp.toPx() }) { BoxWithConstraints(Modifier.fillMaxSize()) { content(glass) } }
    }
}
const val PANEL_PAPER = "mocha"
