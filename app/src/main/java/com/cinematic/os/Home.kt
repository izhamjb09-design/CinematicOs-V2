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

/** One entry of the settings grid. */
class MenuItem(val icon: String, val label: String, val state: String = "", val keepOpen: Boolean = false, val click: () -> Unit)

@Composable
fun HomeCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Surface(modifier, shape = RoundedCornerShape(Radius.medium), color = MaterialTheme.colorScheme.surface.copy(alpha = .68f),
        contentColor = MaterialTheme.colorScheme.onBackground, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp), content = content)
    }
}

/** Tabs in one quiet bar on the left, three round buttons on the right. */
@Composable
fun TopBar(tabs: List<String>, tab: String, select: (String) -> Unit, search: () -> Unit, notifications: () -> Unit, controls: () -> Unit, settings: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    var pull by remember { mutableFloatStateOf(0f) }
    var left by remember { mutableStateOf(false) }
    // Swiping down on the left half opens notifications, on the right half the Control Center
    Row(Modifier.fillMaxWidth().pointerInput(Unit) {
        detectVerticalDragGestures(onDragStart = { pull = 0f; left = it.x < size.width / 2 }, onDragEnd = { if (pull > 60f) { if (left) notifications() else controls() } }) { _, dy -> pull += dy }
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
        val names = mapOf("search" to tr("Search apps"), "bell" to tr("Notifications"), "sliders" to tr("Control Center"), "settings" to tr("Settings"))
        listOf("search" to search, "bell" to notifications, "sliders" to controls, "settings" to settings).forEach { (icon, click) ->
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

@Composable
fun ClockCard(modifier: Modifier) {
    val now = rememberNow()
    val locale = if (malay) Locale("ms", "MY") else Locale.ENGLISH
    HomeCard(modifier) {
        Text(tr("Clock"), style = MaterialTheme.typography.labelMedium)
        Text(now.format(DateTimeFormatter.ofPattern("HH:mm")), style = MaterialTheme.typography.displaySmall)
        Text(now.format(DateTimeFormatter.ofPattern("EEE, d MMM yyyy", locale)))
    }
}

/** Weather and clock side by side on a wide screen, stacked on a narrow one. */
@Composable
fun HomeWidgets(city: String, saveCity: (String) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if (maxWidth >= 600.dp) Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            HomeCard(Modifier.weight(1.5f).fillMaxHeight()) { WeatherCard(city, saveCity) }
            ClockCard(Modifier.weight(1f).fillMaxHeight())
        } else Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            HomeCard(Modifier.fillMaxWidth()) { WeatherCard(city, saveCity) }
            ClockCard(Modifier.fillMaxWidth())
        }
    }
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

/** Everything that used to be a long row of toolbar buttons, as one grid. */
@Composable
fun SettingsMenu(title: String, items: List<MenuItem>, close: () -> Unit) {
    Dialog(close, DialogProperties(usePlatformDefaultWidth = false)) {
        KeepFullScreen()
        Surface(Modifier.padding(24.dp).widthIn(max = 720.dp).fillMaxWidth(), shape = RoundedCornerShape(Radius.large),
            color = MaterialTheme.colorScheme.surface, contentColor = MaterialTheme.colorScheme.onBackground,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                    Text(title, style = MaterialTheme.typography.titleLarge)
                    TextButton(close) { Text(tr("Close")) }
                }
                LazyVerticalGrid(GridCells.Adaptive(136.dp), Modifier.heightIn(max = 520.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(items) { item ->
                        Surface({ if (!item.keepOpen) close(); item.click() }, shape = RoundedCornerShape(Radius.medium),
                            color = MaterialTheme.colorScheme.surfaceVariant) {
                            Column(Modifier.fillMaxWidth().heightIn(min = 96.dp).padding(10.dp),
                                Arrangement.spacedBy(6.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
                                LineIcon(item.icon)
                                Text(item.label, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (item.state.isNotEmpty()) Text(item.state, style = MaterialTheme.typography.labelSmall, maxLines = 1,
                                    overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }
    }
}
