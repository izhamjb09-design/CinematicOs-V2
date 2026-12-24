package com.cinematic.os

import android.app.ActivityManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Debug
import android.os.Handler
import android.os.HandlerThread
import android.os.PowerManager
import android.view.FrameMetrics
import android.view.Window
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.delay

val LocalPerf = compositionLocalOf { PerfState() }

/** Real timings collected while the launcher runs. Nothing is estimated. */
object PerfStats {
    /** Milliseconds from process start to the first frame, or null if not captured. */
    var firstFrameMs: Long? = null
    var appListMs: Long? = null
    var iconsReused = 0
    var iconsLoaded = 0
    private val frames = ArrayDeque<Double>()
    private var thread: HandlerThread? = null
    private var listener: Window.OnFrameMetricsAvailableListener? = null

    fun watch(window: Window) {
        if (listener != null) return
        val t = HandlerThread("frame-stats").also { it.start(); thread = it }
        listener = Window.OnFrameMetricsAvailableListener { _, metrics, _ ->
            val ms = metrics.getMetric(FrameMetrics.TOTAL_DURATION) / 1_000_000.0
            synchronized(frames) { frames.addLast(ms); if (frames.size > 600) frames.removeFirst() }
        }.also { window.addOnFrameMetricsAvailableListener(it, Handler(t.looper)) }
    }

    fun unwatch(window: Window) {
        listener?.let { runCatching { window.removeOnFrameMetricsAvailableListener(it) } }
        thread?.quitSafely(); listener = null; thread = null
    }

    fun frames(): List<Double> = synchronized(frames) { frames.toList() }
    fun resetFrames() = synchronized(frames) { frames.clear() }
}

/** Battery level and Android power saver, updated by system broadcasts instead of polling. */
@Composable
fun rememberPerf(config: PerfConfig, reducedMotion: Boolean, covered: Boolean): PerfState {
    val context = LocalContext.current
    var battery by remember { mutableIntStateOf(-1) }
    var charging by remember { mutableStateOf(false) }
    var powerSave by remember { mutableStateOf(false) }
    DisposableEffect(Unit) {
        val power = context.getSystemService(PowerManager::class.java)
        fun read(i: Intent?) {
            if (i?.action == Intent.ACTION_BATTERY_CHANGED) {
                val level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
                val scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
                battery = if (level < 0 || scale <= 0) -1 else level * 100 / scale
                charging = i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
            }
            powerSave = power.isPowerSaveMode
        }
        val receiver = object : BroadcastReceiver() { override fun onReceive(c: Context, intent: Intent) = read(intent) }
        val filter = IntentFilter(Intent.ACTION_BATTERY_CHANGED).apply { addAction(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED) }
        read(ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED))
        onDispose { context.unregisterReceiver(receiver) }
    }
    return resolvePerf(config, reducedMotion, battery, charging, powerSave, covered)
}

/** Removes only CinematicOS's own temporary files. User files and app data are not touched. */
private fun clearTemp(context: Context): Long {
    var freed = 0L
    context.cacheDir.walkBottomUp().forEach {
        // The connectivity server keeps partial uploads here while it runs
        if (it != context.cacheDir && !(Hub.server != null && it.path.contains("/hub"))) {
            val size = if (it.isFile) it.length() else 0
            if (it.delete()) freed += size
        }
    }
    return freed
}

private fun tempSize(context: Context) = context.cacheDir.walkTopDown().filter { it.isFile }.sumOf { it.length() }

@Composable
fun PerformanceScreen(config: PerfConfig, save: (PerfConfig) -> Unit, close: () -> Unit) {
    val context = LocalContext.current
    val perf = LocalPerf.current
    val budget = 1000.0 / (LocalView.current.display?.refreshRate ?: 60f)
    // Taken when the screen opens, so it describes the launcher before this dashboard
    var frames by remember { mutableStateOf(summariseFrames(PerfStats.frames(), budget)) }
    var round by remember { mutableIntStateOf(0) }
    var memory by remember { mutableStateOf("") }
    var cache by remember { mutableLongStateOf(tempSize(context)) }
    BackHandler(onBack = close)
    LaunchedEffect(round) {
        while (true) {
            val system = ActivityManager.MemoryInfo().also { context.getSystemService(ActivityManager::class.java).getMemoryInfo(it) }
            val own = Debug.MemoryInfo().also { Debug.getMemoryInfo(it) }
            memory = say("This launcher: ", "Launcher ini: ") + sizeText(own.totalPss * 1024L) + "\n" +
                say("Device free: ", "Memori kosong peranti: ") + "${sizeText(system.availMem)} / ${sizeText(system.totalMem)}" +
                if (system.lowMemory) say("\nAndroid reports low memory", "\nAndroid melaporkan memori rendah") else ""
            delay(5000L * perf.updateFactor)
        }
    }
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background.copy(alpha = .96f)) {
        Column(Modifier.windowInsetsPadding(WindowInsets.displayCutout).padding(20.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                Text(say("Performance Optimizer", "Pengoptimum Prestasi"), style = MaterialTheme.typography.headlineSmall)
                TextButton(close) { Text(say("Close", "Tutup")) }
            }
            @Composable fun <T> choice(title: String, options: List<Pair<T, String>>, current: T, pick: (T) -> Unit) = HubCard {
                Heading(title)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { options.forEach { (v, n) -> FilterChip(v == current, { pick(v) }, { Text(n) }) } }
            }
            choice(say("Profile", "Profil"), listOf(PerfMode.CINEMATIC to "Cinematic", PerfMode.BALANCED to "Balanced", PerfMode.LITE to "Lite"),
                config.mode) { save(config.copy(mode = it, anim = null)) }
            choice(say("Animation level", "Tahap animasi"), listOf<Pair<AnimLevel?, String>>(null to say("Profile", "Ikut profil"),
                AnimLevel.HIGH to "High", AnimLevel.MEDIUM to "Medium", AnimLevel.LOW to "Low"), config.anim) { save(config.copy(anim = it)) }
            choice(say("Battery saver", "Penjimat bateri"), listOf(SaverChoice.OFF to say("Off", "Mati"), SaverChoice.ON to say("On", "Hidup"),
                SaverChoice.AUTO to say("Automatic", "Automatik")), config.saver) { save(config.copy(saver = it)) }
            HubCard {
                Heading(say("Status now", "Status sekarang"))
                Text(say("Effects: ", "Kesan: ") + perf.level.name + (if (perf.saving) say(" · battery saving", " · menjimat bateri") else "") +
                    (if (perf.reducedMotion) say(" · system animations off", " · animasi sistem dimatikan") else ""))
                Text(say("Automatic turns on at 20% battery or with Android Battery Saver.", "Automatik hidup pada bateri 20% atau apabila Penjimat Bateri Android aktif."),
                    style = MaterialTheme.typography.bodySmall)
            }
            HubCard {
                Heading(say("Measured", "Diukur"))
                val none = say("Not available", "Tidak tersedia")
                Text(say("Start to first frame: ", "Mula hingga bingkai pertama: ") + (PerfStats.firstFrameMs?.let { "$it ms" } ?: none))
                Text(say("Loading app list: ", "Memuat senarai aplikasi: ") + (PerfStats.appListMs?.let { "$it ms" } ?: none) +
                    " (${PerfStats.iconsLoaded} " + say("icons loaded", "ikon dimuat") + ", ${PerfStats.iconsReused} " + say("reused", "diguna semula") + ")")
                Text(frames?.let { say("Recent frames: ${it.count}, median ${"%.1f".format(it.medianMs)} ms, ${it.slowPercent}% over ${"%.1f".format(budget)} ms",
                    "Bingkai terkini: ${it.count}, median ${"%.1f".format(it.medianMs)} ms, ${it.slowPercent}% melebihi ${"%.1f".format(budget)} ms") }
                    ?: say("Frame timing: not enough frames yet", "Masa bingkai: belum cukup bingkai"))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton({ PerfStats.resetFrames(); frames = null }) { Text(say("Restart frame measurement", "Mula ukur semula")) }
                    TextButton({ frames = summariseFrames(PerfStats.frames(), budget) }) { Text(say("Update", "Kemas kini")) }
                }
                Text(say("Frames are only drawn when something changes, so this is render time, not a constant FPS figure.",
                    "Bingkai hanya dilukis apabila ada perubahan, jadi ini masa lukisan, bukan angka FPS tetap."), style = MaterialTheme.typography.bodySmall)
            }
            HubCard {
                Heading(say("Memory", "Memori"))
                Text(memory)
                Text(say("Temporary files: ", "Fail sementara: ") + sizeText(cache))
                Button({ clearTemp(context); cache = tempSize(context); round++ }) { Text(say("Clear temporary files", "Kosongkan fail sementara")) }
                Text(say("Only CinematicOS temporary files. Your files, settings and other apps are not touched.",
                    "Hanya fail sementara CinematicOS. Fail anda, tetapan dan aplikasi lain tidak disentuh."), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
