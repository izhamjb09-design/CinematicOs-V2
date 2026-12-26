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
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.delay

/** Tabs in one quiet bar on the left, search and settings on the right. */
@Composable
fun TopBar(tabs: List<String>, tab: String, select: (String) -> Unit, search: () -> Unit, keys: Boolean, notifications: () -> Unit, controls: () -> Unit, settings: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    var pull by remember { mutableFloatStateOf(0f) }
    var startX by remember { mutableFloatStateOf(0f) }
    val level by rememberUpdatedState(LocalSys.current.edge)
    // Swiping down on the left half opens notifications, on the right half the Control Center
    Row(Modifier.fillMaxWidth().pointerInput(Unit) {
        detectVerticalDragGestures(onDragStart = { pull = 0f; startX = it.x }, onDragEnd = { when (EdgeRule.side(level, startX / density, 0f, 0f, pull / density, size.width / density)) { Side.LEFT -> notifications(); Side.RIGHT -> controls(); null -> {} } }) { _, dy -> pull += dy }
    }.padding(vertical = 12.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) {
            Surface(shape = RoundedCornerShape(Radius.medium), color = colors.surface.copy(alpha = .68f),
                border = BorderStroke(1.dp, colors.outlineVariant)) {
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(4.dp), Arrangement.spacedBy(2.dp)) {
                    tabs.forEach {
                        val on = tab == it
                        Box(Modifier.clip(RoundedCornerShape(14.dp)).background(if (on) colors.primary else Color.Transparent)
                            .clickable { select(it) }.padding(horizontal = 16.dp, vertical = 10.dp)) {
                            Text(tr(it), color = if (on) colors.onPrimary else colors.onBackground, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        }
        StatusText()
        val names = mapOf("search" to tr("Search apps"), "settings" to tr("Settings"), "bell" to tr("Notifications"), "sliders" to tr("Control Center"))
        // Only when chosen in the settings: the other way in, for tablets that keep the swipe to themselves
        (listOf("search" to search) + (if (keys) listOf("bell" to notifications, "sliders" to controls) else emptyList()) + listOf("settings" to settings)).forEach { (icon, click) ->
            Surface(click, Modifier.size(46.dp).semantics { contentDescription = names.getValue(icon) }, shape = RoundedCornerShape(Radius.medium), color = colors.surface.copy(alpha = .68f),
                contentColor = colors.onBackground, border = BorderStroke(1.dp, colors.outlineVariant)) {
                Box(contentAlignment = Alignment.Center) { LineIcon(icon) }
            }
        }
    }
}

@Composable
private fun rememberNow(): LocalDateTime {
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    WhileVisible(Unit) { while (true) { now = LocalDateTime.now(); delay(10_000) } }
    return now
}

/** Time and battery, because the system bar is hidden. */
@Composable
private fun StatusText() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val now = rememberNow()
    val battery = remember(now) {
        context.getSystemService(android.os.BatteryManager::class.java).getIntProperty(android.os.BatteryManager.BATTERY_PROPERTY_CAPACITY)
    }
    Text(now.format(DateTimeFormatter.ofPattern("HH:mm")) + if (battery in 0..100) "  ·  $battery%" else "",
        Modifier.padding(horizontal = 6.dp), color = MaterialTheme.colorScheme.onBackground, style = MaterialTheme.typography.labelLarge)
}

/** A dialog is its own window and would bring the system bars back, so it hides them too. */
@Composable
fun KeepFullScreen() {
    val view = androidx.compose.ui.platform.LocalView.current
    val window = (view.parent as? androidx.compose.ui.window.DialogWindowProvider)?.window ?: return
    LaunchedEffect(window) {
        androidx.core.view.WindowCompat.getInsetsController(window, window.decorView).run {
            systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(androidx.core.view.WindowInsetsCompat.Type.systemBars())
        }
    }
}
