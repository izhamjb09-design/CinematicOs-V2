package com.cinematic.os

import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.activity.ComponentActivity
import kotlinx.coroutines.delay

/** Runs work only while the launcher is in the foreground and this screen is shown. */
@Composable
fun WhileVisible(key: Any?, block: suspend () -> Unit) {
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(key) { lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { block() } }
}

@Composable
fun SystemCenter(apps: List<App>, close: () -> Unit) {
    var module by rememberSaveable { mutableIntStateOf(0) }
    var query by rememberSaveable { mutableStateOf("") }
    var refresh by remember { mutableIntStateOf(0) }
    BackHandler(onBack = close)
    val names = listOf(say("Dashboard", "Papan pemuka"), say("App usage", "Penggunaan aplikasi"),
        say("Storage", "Storan"), say("Network", "Rangkaian"), say("Device", "Peranti"))
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background.copy(alpha = .76f),
        contentColor = MaterialTheme.colorScheme.onBackground) {
        Column(Modifier.windowInsetsPadding(WindowInsets.displayCutout).padding(horizontal = 24.dp)) {
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(say("System Center", "Pusat Sistem"), Modifier.weight(1f), style = MaterialTheme.typography.headlineMedium)
                TextButton({ refresh++ }) { Text(say("Refresh all", "Muat semula")) }
                TextButton(close) { Text(tr("Close")) }
            }
            OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), singleLine = true,
                label = { Text(say("Search system information", "Cari maklumat sistem")) })
            Row(Modifier.padding(vertical = 8.dp).horizontalScroll(rememberScrollState(), flingBehavior = rememberGlide()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                names.forEachIndexed { i, name -> FilterChip(module == i && query.isBlank(), { module = i; query = "" }, { Text(name) }) }
            }
            if (query.isNotBlank()) SearchResults(query.trim(), refresh)
            else Crossfade(module, label = "module") {
                when (it) {
                    0 -> DashboardScreen(refresh)
                    1 -> UsageScreen(apps, refresh)
                    2 -> StorageScreen(refresh)
                    3 -> NetworkScreen(refresh)
                    else -> DeviceScreen(refresh)
                }
            }
        }
    }
}

@Composable
fun CardGrid(content: LazyGridScope.() -> Unit) {
    LazyVerticalGrid(GridCells.Adaptive(300.dp), Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(bottom = 24.dp), content = content, flingBehavior = rememberGlide())
}

fun LazyGridScope.wide(content: @Composable () -> Unit) = item(span = { GridItemSpan(maxLineSpan) }) { content() }

@Composable
fun InfoCard(title: String, rows: List<Info>, copy: Boolean = false) {
    val clipboard = LocalClipboardManager.current
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                if (copy) TextButton({ clipboard.setText(AnnotatedString(title + "\n" + rows.joinToString("\n") { "${it.label}: ${it.value}" })) }) {
                    Text(say("Copy", "Salin"))
                }
            }
            rows.forEach {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(it.label, Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(it.value, Modifier.weight(1f))
                }
            }
        }
    }
}

/** A null fraction means the value can't be read; nothing is drawn in its place. */
@Composable
fun Ring(title: String, fraction: Float?, detail: String) {
    val shown by animateFloatAsState(fraction ?: 0f, tween(700), label = "ring")
    val accent = MaterialTheme.colorScheme.primary
    val track = MaterialTheme.colorScheme.surfaceVariant
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Box(Modifier.padding(12.dp).size(128.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize()) {
                    val width = 12.dp.toPx()
                    val box = Size(size.width - width, size.height - width)
                    val at = Offset(width / 2, width / 2)
                    drawArc(track, -90f, 360f, false, at, box, style = Stroke(width))
                    if (fraction != null) drawArc(accent, -90f, 360f * shown.coerceIn(0f, 1f), false, at, box, style = Stroke(width, cap = StrokeCap.Round))
                }
                Text(if (fraction == null) "—" else "${(fraction * 100).toInt()}%", style = MaterialTheme.typography.headlineSmall)
            }
            Text(detail, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun DashboardScreen(refresh: Int) {
    val context = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    var systemCpu by remember { mutableStateOf<Float?>(null) }
    var ownCpu by remember { mutableStateOf<Float?>(null) }
    WhileVisible(refresh) {
        var ticks = cpuTicks()
        var own = android.os.Process.getElapsedCpuTime()
        var at = android.os.SystemClock.elapsedRealtime()
        while (true) {
            tick++
            delay(2000)
            val next = cpuTicks()
            val previous = ticks
            systemCpu = if (next != null && previous != null && next.second > previous.second)
                1f - (next.first - previous.first).toFloat() / (next.second - previous.second) else null
            ticks = next
            val ownNext = android.os.Process.getElapsedCpuTime()
            val atNext = android.os.SystemClock.elapsedRealtime()
            ownCpu = (ownNext - own).toFloat() / ((atNext - at) * Runtime.getRuntime().availableProcessors())
            own = ownNext
            at = atNext
        }
    }
    val rows = remember(tick, malay) { dashboardRows(context) }
    val memory = remember(tick) { memory(context) }
    val battery = remember(tick, malay) { battery(context) }
    CardGrid {
        item { Ring("CPU", systemCpu, if (systemCpu == null) say("Whole-device CPU: Not Available", "CPU seluruh peranti: Tidak Tersedia") else say("Whole device", "Seluruh peranti")) }
        item { Ring(say("This launcher's CPU", "CPU launcher ini"), ownCpu, say("Cinematic OS only", "Cinematic OS sahaja")) }
        item { Ring("RAM", 1f - memory.availMem.toFloat() / memory.totalMem, "${formatBytes(memory.availMem)} ${say("available", "tersedia")}") }
        item {
            Ring(say("Battery", "Bateri"), battery.percent?.let { it / 100f }, when (battery.charging) {
                true -> say("Charging or full", "Mengecas atau penuh")
                false -> say("Not charging", "Tidak mengecas")
                null -> notAvailable()
            })
        }
        wide { InfoCard(say("System status", "Status sistem"), rows) }
        wide {
            InfoCard(say("Permissions", "Kebenaran"), listOf(
                Info(say("Usage access", "Akses penggunaan"), if (hasUsageAccess(context)) "✓" else say("Not granted", "Belum diberi")),
                Info(say("Media access", "Akses media"), if (hasMediaAccess(context)) "✓" else say("Not granted", "Belum diberi"))))
        }
    }
}

@Composable
private fun DeviceScreen(refresh: Int) {
    val context = LocalContext.current
    val cards = remember(refresh, malay) { deviceCards(context) }
    CardGrid { cards.forEach { (title, rows) -> item { InfoCard(title, rows, copy = true) } } }
}

@Composable
private fun SearchResults(query: String, refresh: Int) {
    val context = LocalContext.current
    val all = remember(refresh, malay) {
        listOf(say("Dashboard", "Papan pemuka") to dashboardRows(context), say("Network", "Rangkaian") to networkRows(context)) + deviceCards(context)
    }
    val found = all.map { (title, rows) -> title to rows.filter { title.contains(query, true) || it.label.contains(query, true) || it.value.contains(query, true) } }
        .filter { it.second.isNotEmpty() }
    CardGrid {
        if (found.isEmpty()) wide { Text(say("No matching information.", "Tiada maklumat sepadan.")) }
        found.forEach { (title, rows) -> item { InfoCard(title, rows, copy = true) } }
    }
}
