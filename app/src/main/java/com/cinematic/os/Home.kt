package com.cinematic.os

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
fun TopBar(tabs: List<String>, tab: String, select: (String) -> Unit, search: () -> Unit, controls: () -> Unit, settings: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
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
        listOf("search" to search, "sliders" to controls, "settings" to settings).forEach { (icon, click) ->
            Surface(click, Modifier.size(46.dp), shape = RoundedCornerShape(Radius.medium), color = colors.surface.copy(alpha = .68f),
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

/** Large banner: a drawn night harbour, a greeting and the app opened last. */
@Composable
fun HeroBanner(last: App?, openLast: () -> Unit, changeWallpaper: () -> Unit) {
    val hour = rememberNow().hour
    val greeting = when {
        hour < 12 -> say("Good morning", "Selamat pagi")
        hour < 18 -> say("Good afternoon", "Selamat petang")
        else -> say("Good evening", "Selamat malam")
    }
    Box(Modifier.fillMaxWidth().height(300.dp).clip(RoundedCornerShape(Radius.large))) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            drawRect(Brush.verticalGradient(listOf(Color(0xFF06111F), Color(0xFF12405C))))
            drawCircle(Color(0x33FFD9A0), h * .34f, Offset(w * .72f, h * .25f))
            drawCircle(Color(0xFFFFD9A0), h * .21f, Offset(w * .72f, h * .25f))
            val heights = listOf(.46f, .34f, .30f, .52f, .40f, .24f, .42f, .33f, .50f, .28f, .46f, .36f)
            val step = w / heights.size
            heights.forEachIndexed { i, part ->
                drawRect(Color(0xFF03070E), Offset(i * step + 8f, h * (1 - part)), Size(step - 16f, h * part))
                drawRect(Color(0xAAE8C27A), Offset(i * step + step * .3f, h * (1 - part) + h * .12f), Size(10f, 10f))
            }
        }
        Surface(Modifier.align(Alignment.BottomStart).padding(20.dp), shape = RoundedCornerShape(Radius.medium),
            color = Color(0xB30B0E14), contentColor = Color.White) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(greeting, style = MaterialTheme.typography.displaySmall)
                Text(if (last == null) "Cinematic OS" else say("Last opened: ", "Terakhir dibuka: ") + last.name,
                    color = Color.White.copy(alpha = .8f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val colors = ButtonDefaults.buttonColors(containerColor = Color.White.copy(alpha = .14f), contentColor = Color.White)
                    if (last != null) Button(openLast, colors = colors) { Text(tr("Open again")) }
                    Button(changeWallpaper, colors = colors) { Text(tr("Wallpaper")) }
                }
            }
        }
    }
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

/** Weather, clock and shortcuts side by side on a wide screen, stacked on a narrow one. */
@Composable
fun HomeWidgets(city: String, saveCity: (String) -> Unit, go: (String) -> Unit) {
    val shortcuts: @Composable (Modifier) -> Unit = { modifier ->
        HomeCard(modifier) {
            Text(say("Shortcuts", "Pintasan"), style = MaterialTheme.typography.labelMedium)
            listOf("Wi-Fi" to android.provider.Settings.ACTION_WIFI_SETTINGS, "Bluetooth" to android.provider.Settings.ACTION_BLUETOOTH_SETTINGS,
                "Sound" to android.provider.Settings.ACTION_SOUND_SETTINGS, "Display" to android.provider.Settings.ACTION_DISPLAY_SETTINGS,
                "Battery saver" to android.provider.Settings.ACTION_BATTERY_SAVER_SETTINGS).chunked(2).forEach { pair ->
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    pair.forEach { (name, action) ->
                        FilledTonalButton({ go(action) }, Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 8.dp)) {
                            Text(tr(name), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if (maxWidth >= 720.dp) Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            HomeCard(Modifier.weight(1.5f)) { WeatherCard(city, saveCity) }
            ClockCard(Modifier.weight(1f))
            shortcuts(Modifier.weight(1.3f))
        } else Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            HomeCard(Modifier.fillMaxWidth()) { WeatherCard(city, saveCity) }
            ClockCard(Modifier.fillMaxWidth())
            shortcuts(Modifier.fillMaxWidth())
        }
    }
}

/** Everything that used to be a long row of toolbar buttons, as one grid. */
@Composable
fun SettingsMenu(title: String, items: List<MenuItem>, close: () -> Unit) {
    Dialog(close, DialogProperties(usePlatformDefaultWidth = false)) {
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
