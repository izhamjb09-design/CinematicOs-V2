package com.cinematic.os

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.delay

/** Held upright, as wide as a phone. Parts that stand side by side on a tablet lie one below the other here. */
@Composable fun onPhone() = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp < 600
/** Everything is drawn a little smaller on a phone, whichever way it is held, so that a page is not full after two or three parts. A tablet keeps its size. */
@Composable fun phoneSize() = if (androidx.compose.ui.platform.LocalConfiguration.current.smallestScreenWidthDp < 600) .84f else 1f

/** Tabs in one quiet bar on the left, search and settings on the right. */
@Composable
fun TopBar(tabs: List<String>, tab: String, select: (String) -> Unit, search: () -> Unit, keys: Boolean, notifications: () -> Unit, controls: () -> Unit, settings: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    var pull by remember { mutableFloatStateOf(0f) }
    var startX by remember { mutableFloatStateOf(0f) }
    val level by rememberUpdatedState(LocalSys.current.edge)
    // Swiping down on the left half opens notifications, on the right half the Control Center
    // On a phone held upright the tabs get a line of their own
    val slim = onPhone()
    Column { Row(Modifier.fillMaxWidth().pointerInput(Unit) {
        detectVerticalDragGestures(onDragStart = { pull = 0f; startX = it.x }, onDragEnd = { when (EdgeRule.side(level, startX / density, 0f, 0f, pull / density, size.width / density)) { Side.LEFT -> notifications(); Side.RIGHT -> controls(); null -> {} } }) { _, dy -> pull += dy }
    }.padding(top = 12.dp, bottom = if (slim) 8.dp else 12.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) {
            if (!slim) TabStrip(tabs, tab, select) else if (LocalTop.current == 0.dp) Row { StatusText(controls) }
        }
        if (!slim && LocalTop.current == 0.dp)
        StatusText(controls)
        val names = mapOf("search" to tr("Search apps"), "settings" to tr("Settings"), "bell" to tr("Notifications"), "sliders" to tr("Control Center"))
        // Only when chosen in the settings: the other way in, for tablets that keep the swipe to themselves
        (listOf("search" to search) + (if (keys) listOf("bell" to notifications, "sliders" to controls) else emptyList()) + listOf("settings" to settings)).forEach { (icon, click) ->
            Box(Modifier.size(46.dp).frost(tintOf(Tone.FOLLOW), 16.dp).clickable(onClick = click).semantics { contentDescription = names.getValue(icon); role = androidx.compose.ui.semantics.Role.Button }, Alignment.Center) { LineIcon(icon, colors.onBackground) }
        }
    }
    if (slim) Box(Modifier.padding(bottom = 10.dp)) { TabStrip(tabs, tab, select) } }
}

@Composable
private fun rememberNow(): LocalDateTime {
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    WhileVisible(Unit) { while (true) { now = LocalDateTime.now(); delay(60_000L - System.currentTimeMillis() % 60_000 + 40) } }
    return now
}

/** Time, Wi-Fi and battery, because the system bar is hidden. */
@Composable
private fun StatusText(open: () -> Unit) {
    val now = rememberNow()
    StatusMarks(now.format(DateTimeFormatter.ofPattern("HH:mm")), MaterialTheme.colorScheme.onBackground, Modifier.then(if (LocalAir.current) Modifier.frost(tintOf(Tone.FOLLOW), 20.dp) else Modifier.clip(RoundedCornerShape(16.dp))).clickable(onClickLabel = tr("Control Center"), onClick = open).padding(horizontal = 10.dp, vertical = 9.dp))
}

/** A dialog is its own window and would bring the system bars back, so it hides them too. */
@Composable
fun KeepFullScreen() {
    val view = androidx.compose.ui.platform.LocalView.current
    val window = (view.parent as? androidx.compose.ui.window.DialogWindowProvider)?.window ?: return
    LaunchedEffect(window) {
        androidx.core.view.WindowCompat.getInsetsController(window, window.decorView).run {
            systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(SystemBars.hidden(view.context))
        }
    }
}
