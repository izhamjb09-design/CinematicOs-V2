package com.cinematic.os

import android.app.Notification
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.service.notification.StatusBarNotification
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/*
 * The bar at the top of the launcher: the clock and the signs of new messages on the left, Bluetooth, Wi-Fi and battery on the right. The tablet's own bar is
 * hidden inside the launcher, so there is one bar only. Its height, its letters and the number of signs follow the screen and the place of the camera.
 */

/** Height of the bar, 0 where there is none. */
val LocalTop = compositionLocalOf { 0.dp }

@Composable
fun rememberTop(): TopPlan { val d = LocalDensity.current; val dir = LocalLayoutDirection.current; val size = LocalConfiguration.current; val i = WindowInsets.displayCutout; val view = LocalView.current
    val top = i.getTop(d); val l = i.getLeft(d, dir); val r = i.getRight(d, dir)
    return remember(d.density, size.screenWidthDp, size.screenHeightDp, top, l, r, view.width, view.height) { val k = d.density; val raw = view.resources.displayMetrics; val w = (if (view.width > 0) view.width.toFloat() else raw.widthPixels.toFloat()) / k; val h = (if (view.height > 0) view.height.toFloat() else raw.heightPixels.toFloat()) / k
        val cuts = view.rootWindowInsets?.displayCutout?.boundingRects.orEmpty().map { Cut(it.left / k, it.top / k, it.right / k, it.bottom / k) }; topPlan(w, h, top / k, l / k, r / k, cuts) } }
/** Room for the camera, and at the top for the bar where there is one. */
@Composable
fun Modifier.underTop(): Modifier { val bar = LocalTop.current; if (bar == 0.dp) return windowInsetsPadding(WindowInsets.displayCutout)
    return padding(top = bar).windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)) }

/** Whether Bluetooth is on. Android tells every change. */
@Composable
private fun rememberBlue(): Boolean { val c = LocalContext.current; fun ask() = runCatching { c.getSystemService(BluetoothManager::class.java).adapter?.isEnabled == true }.getOrDefault(false)
    var on by remember { mutableStateOf(ask()) }
    DisposableEffect(Unit) { val r = object : BroadcastReceiver() { override fun onReceive(x: Context, i: Intent) { on = ask() } }
        val ok = runCatching { c.registerReceiver(r, IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED)) }.isSuccess; onDispose { if (ok) runCatching { c.unregisterReceiver(r) } } }
    return on }

/** The small sign the app itself gave its message, as Android's own bar shows it. */
@Composable
private fun NoteSign(n: StatusBarNotification, ink: Color, size: Dp) { val c = LocalContext.current
    val sign by produceState<ImageBitmap?>(null, n.packageName, n.notification.smallIcon) { value = withContext(Dispatchers.IO) { runCatching { n.notification.smallIcon?.loadDrawable(c)?.toBitmap(48, 48)?.asImageBitmap() }.getOrNull() } }
    val s = sign; if (s != null) Image(s, null, Modifier.size(size), colorFilter = ColorFilter.tint(ink)) else Spacer(Modifier.size(size)) }

@Composable
fun TopLine(plan: TopPlan, ink: Color, alerts: () -> Unit, controls: () -> Unit, modifier: Modifier = Modifier) { val c = LocalContext.current; val sys = LocalSys.current; val k = plan.scale; val time = rememberTime(); val s = CinematicPerformanceEngine.signs; val left by rememberUpdatedState(alerts); val right by rememberUpdatedState(controls); val level by rememberUpdatedState(sys.edge)
    // One sign for each app, the newest first. What runs all the time and what is muted stays out, as in the panel
    val all = MediaListener.active.filter { n -> n.packageName !in sys.muted && n.packageName != c.packageName && n.key !in Cleared.keys && n.notification.flags and (Notification.FLAG_GROUP_SUMMARY or Notification.FLAG_FOREGROUND_SERVICE) == 0 }.sortedByDescending { it.postTime }.distinctBy { it.packageName }
    val most = plan.signs(44f, if (plan.scale > 1.1f) 8 else 5); val show = if (all.size > most) all.take((most - 1).coerceAtLeast(0)) else all
    val opens = say("Notifications", "Notifikasi"); val quick = tr("Control Center")
    Row(modifier.fillMaxWidth().height(plan.high.dp).pointerInput(Unit) { var pull = 0f; var x = 0f
        detectVerticalDragGestures(onDragStart = { pull = 0f; x = it.x }, onDragEnd = { when (EdgeRule.side(level, x / density, 0f, 0f, pull / density, size.width / density)) { Side.LEFT -> left(); Side.RIGHT -> right(); null -> {} } }) { _, dy -> pull += dy } }
        .padding(start = plan.start.dp, end = plan.end.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Row(Modifier.fillMaxHeight().clickable(remember { MutableInteractionSource() }, null, onClickLabel = opens) { EdgeRule.at = 0f; left() }.semantics(mergeDescendants = true) { contentDescription = opens }, Arrangement.spacedBy((6 * k).dp), Alignment.CenterVertically) {
            Say(String.format("%02d:%02d", time.hour, time.minute), 14.5f * k, ink, weight = FontWeight.SemiBold)
            show.forEach { key(it.key) { NoteSign(it, ink, (15 * k).dp) } }
            if (all.size > show.size) Box(Modifier.size((4 * k).dp).clip(CircleShape).background(ink.copy(alpha = .8f))) }
        Row(Modifier.fillMaxHeight().clickable(remember { MutableInteractionSource() }, null, onClickLabel = quick) { right() }.semantics(mergeDescendants = true) { contentDescription = quick }, Arrangement.spacedBy((7 * k).dp), Alignment.CenterVertically) {
            if (rememberBlue()) LineIcon("bluetooth", ink, (15 * k).dp); WifiMark(rememberWifi(), ink); if (s.battery in 0..100) BatteryPill(s.battery, s.charging, ink) }
    } }
