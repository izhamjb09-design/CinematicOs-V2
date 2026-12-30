package com.cinematic.os

import android.app.Activity
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.BroadcastReceiver
import android.content.ComponentCallbacks2
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.hardware.display.DisplayManager
import android.os.BatteryManager
import android.os.Debug
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.PowerManager
import android.view.Display
import android.view.FrameMetrics
import android.view.Window
import android.widget.Toast
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import coil.Coil
import coil.ImageLoader
import coil.disk.DiskCache
import coil.imageLoader
import coil.memory.MemoryCache
import kotlin.concurrent.thread
import kotlin.math.roundToInt
import org.json.JSONArray

val LocalPerf = compositionLocalOf { PerfState() }

/** Real timings collected while the launcher runs. Nothing is estimated. */
object PerfStats {
    /** Milliseconds from process start to the first frame, or null if not captured. */
    var firstFrameMs: Long? = null
    var appListMs: Long? = null
    var iconsReused = 0
    var iconsLoaded = 0
    /** Every frame costs a little to note down, so they are measured only while this is on. */
    var on by mutableStateOf(false)
        private set
    private val frames = ArrayDeque<Double>()
    private var thread: HandlerThread? = null
    private var listener: Window.OnFrameMetricsAvailableListener? = null

    fun measure(window: Window, wanted: Boolean) { on = wanted; if (wanted) { resetFrames(); watch(window) } else unwatch(window) }
    fun watch(window: Window) {
        if (!on || listener != null) return
        val t = HandlerThread("frame-stats").also { it.start(); thread = it }
        listener = Window.OnFrameMetricsAvailableListener { _, metrics, _ ->
            val ms = metrics.getMetric(FrameMetrics.TOTAL_DURATION) / 1_000_000.0
            synchronized(frames) { frames.addLast(ms); if (frames.size > 1200) frames.removeFirst() }
        }.also { window.addOnFrameMetricsAvailableListener(it, Handler(t.looper)) }
    }
    fun unwatch(window: Window) {
        listener?.let { runCatching { window.removeOnFrameMetricsAvailableListener(it) } }
        thread?.quitSafely(); listener = null; thread = null
    }
    fun frames(): List<Double> = synchronized(frames) { frames.toList() }
    fun resetFrames() = synchronized(frames) { frames.clear() }
}

/** One thing the engine really did or noticed. Kept as numbers, so the list reads in the language in use. */
class PerfEvent(val time: Long, val code: Int, val a: Int, val b: Int, val times: Int = 1) {
    val text get() = when (code) {
        START -> say("Launcher started. Saved profile restored: ", "Launcher bermula. Profil tersimpan dipulihkan: ") + profileName(PerfMode.entries.getOrElse(a) { PerfMode.CINEMATIC })
        PROFILE -> say("Profile chosen: ", "Profil dipilih: ") + profileName(PerfMode.entries.getOrElse(a) { PerfMode.CINEMATIC })
        SAVE -> if (a >= 0) say("Battery saver on at $a%", "Penjimat bateri hidup pada $a%") else say("Battery saver on", "Penjimat bateri hidup")
        STRONG -> say("Strong battery saver on at $a%", "Penjimat bateri kuat hidup pada $a%")
        END -> say("Your profile is back", "Profil anda kembali") + if (b == 1) say(": charging", ": sedang mengecas") else if (a >= 0) say(": battery at $a%", ": bateri $a%") else ""
        MEMORY -> when (a) { 1 -> say("Android's memory is getting low", "Memori tablet makin rendah"); 2 -> say("Android's memory is very low. Moving scenery paused.", "Memori tablet sangat rendah. Kesan bergerak dihentikan."); else -> say("Memory is fine again", "Memori kembali normal") }
        FREED -> say("Launcher cache cleared: $a MB before, $b MB after", "Cache launcher dikosongkan: $a MB sebelum, $b MB selepas")
        RATE -> if (a == 0) say("Refresh rate left to the tablet", "Kadar segar semula diserah kepada tablet") else say("Asked the screen for $a Hz", "Minta skrin guna $a Hz")
        OFF -> say("Screen off: animations and listeners stopped", "Skrin padam: animasi dan pendengar dihentikan")
        STILL -> say("Decorative animations paused", "Animasi hiasan dihentikan")
        BLUR -> if (a == 0) say("Blur switched off for now", "Kabur dimatikan buat sementara") else say("Blur quality reduced", "Kualiti kabur dikurangkan")
        WIDGETS -> say("Widgets and weather now update $a times less often", "Widget dan cuaca kini dikemas kini $a kali lebih jarang")
        STRAIN -> if (a >= 0) say("Scrolling was short of $a% of its frames: lighter glass while pages move", "Skrol kekurangan $a% bingkai: kaca lebih ringan semasa halaman bergerak") else say("Scrolling is steady again: full glass is back", "Skrol kembali stabil: kaca penuh kembali")
        ON -> say("Screen on: profile and updates resumed", "Skrin hidup: profil dan kemas kini disambung")
        else -> ""
    } + if (times > 1) " (×$times)" else ""
    companion object { const val START = 1; const val PROFILE = 2; const val SAVE = 3; const val STRONG = 4; const val END = 5; const val MEMORY = 6; const val FREED = 7; const val RATE = 8; const val OFF = 9; const val ON = 10; const val STILL = 11; const val BLUR = 12; const val WIDGETS = 13; const val STRAIN = 14 }
}

/** The last things that happened, on this tablet only. */
object PerfLog {
    var list by mutableStateOf<List<PerfEvent>>(emptyList())
        private set
    private var changed = false
    private var app: Context? = null
    private val main = Handler(Looper.getMainLooper())
    private val write = Runnable { app?.let(::save) }
    private fun file(c: Context) = c.getSharedPreferences("performance", Context.MODE_PRIVATE)
    fun open(c: Context) {
        app = c.applicationContext
        list = runCatching { val a = JSONArray(file(c).getString("log", "[]")); List(a.length()) { i -> a.getJSONArray(i).let { PerfEvent(it.getLong(0), it.getInt(1), it.getInt(2), it.getInt(3), it.optInt(4, 1)) } } }.getOrDefault(emptyList())
    }
    fun add(code: Int, a: Int = 0, b: Int = 0) {
        // The screen goes on and off all day: such pairs are counted instead of filling the list
        val old = if (code == PerfEvent.OFF || code == PerfEvent.ON) list.take(4).firstOrNull { it.code == code && System.currentTimeMillis() - it.time < 6 * 3_600_000L } else null
        list = (listOf(PerfEvent(System.currentTimeMillis(), code, a, b, (old?.times ?: 0) + 1)) + list.filter { it !== old }).take(80)
        changed = true
        main.removeCallbacks(write); main.postDelayed(write, 3000)
    }
    /** Entries that come together are written once. */
    fun save(c: Context) {
        main.removeCallbacks(write)
        if (!changed) return
        changed = false
        file(c).edit().putString("log", JSONArray(list.map { JSONArray(listOf(it.time, it.code, it.a, it.b, it.times)) }).toString()).apply()
    }
    fun clear(c: Context) { list = emptyList(); changed = true; save(c) }
}

fun profileName(m: PerfMode) = when (m) { PerfMode.CINEMATIC -> say("Smooth", "Lancar"); PerfMode.BALANCED -> say("Balanced", "Seimbang"); PerfMode.LITE -> say("Battery Saver", "Penjimat Bateri"); PerfMode.CUSTOM -> say("Custom", "Tersuai") }

/**
 * The one place that decides how much the launcher does. It joins memory, battery, refresh rate, visual effects and updates, and works from what Android
 * reports: there is no service and no timer that keeps running. Its listeners exist once and only while the launcher is on the screen;
 * Android's memory calls cost nothing until Android makes them. Only the launcher's own resources are touched, never another app.
 */
object CinematicPerformanceEngine {
    private var app: Context? = null
    private val main = Handler(Looper.getMainLooper())
    var config by mutableStateOf(PerfConfig())
        private set
    var signs by mutableStateOf(PerfSigns())
        private set
    var step by mutableStateOf(BatteryStep.NONE)
        private set
    /** What all screens follow at this moment. */
    var state = PerfState(); internal set
    /** The last scrolls were short of frames, so glass is lighter while a page moves. */
    var strained by mutableStateOf(false)
        private set
    /** Frames missing in the last scroll, in percent, and how many scrolls were measured since the start. */
    var missing by mutableStateOf<Int?>(null)
        private set
    var scrolls by mutableIntStateOf(0)
        private set
    private val judge = StrainJudge()
    /** A scroll ended. [short]: the frames that were missing in it, counted while it ran; null when it was too short to tell. */
    fun scrolled(short: Int?) { if (short == null) return; missing = short; scrolls++; if (config.auto && judge.add(short)) { strained = judge.strained; PerfLog.add(PerfEvent.STRAIN, if (strained) short else -1) } else if (!config.auto && strained) { strained = false } }
    /** Writes down what is really different now for the screens. */
    private fun note(a: PerfState, b: PerfState) {
        if (a.moving && !b.moving) PerfLog.add(PerfEvent.STILL)
        if (b.blur < a.blur) PerfLog.add(PerfEvent.BLUR, b.blur)
        if (b.updateFactor > a.updateFactor) PerfLog.add(PerfEvent.WIDGETS, b.updateFactor)
    }
    /** In degrees, null when the tablet does not say. */
    var heat by mutableStateOf<Float?>(null)
        private set
    private var loaded = false
    private var shown = false
    private var dark = false

    /** Things of other parts that can be given up. 0: the launcher left the screen, 1: memory is low, 2: very low. */
    private val holders = LinkedHashMap<String, (Int) -> Unit>()
    fun holder(name: String, free: (Int) -> Unit) { holders[name] = free }

    // ---- Start and lifecycle ----

    fun start(c: Context) {
        if (app != null) return
        val a = c.applicationContext
        app = a
        PerfLog.open(a)
        // One loader for all pictures, with firm limits instead of a quarter of the memory
        Coil.setImageLoader(ImageLoader.Builder(a).memoryCache { MemoryCache.Builder(a).maxSizePercent(.16).build() }.diskCache { DiskCache.Builder().directory(a.cacheDir.resolve("image_cache")).maxSizeBytes(160L shl 20).build() }.build())
        a.registerComponentCallbacks(object : ComponentCallbacks2 {
            override fun onConfigurationChanged(config: Configuration) = Unit
            @Deprecated("Android still calls it") override fun onLowMemory() = pressure(MemStep.CRITICAL)
            override fun onTrimMemory(level: Int) = when {
                level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND -> { SoundEngine.release(); IconPacks.release(); release(if (level >= ComponentCallbacks2.TRIM_MEMORY_COMPLETE) 2 else 1, false) }
                level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN -> release(0, false)
                level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL -> pressure(MemStep.CRITICAL)
                level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW -> pressure(MemStep.LOW)
                else -> check()
            }
        })
    }
    /** The saved settings, also after every change of them. */
    fun use(c: PerfConfig, fromDisk: Boolean) {
        if (c != config) { config = c; think() }
        if (fromDisk && !loaded) { loaded = true; PerfLog.add(PerfEvent.START, c.mode.ordinal) }
    }
    fun chosen(m: PerfMode) = PerfLog.add(PerfEvent.PROFILE, m.ordinal)

    private val power = object : BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) = read(c, i) }
    private val screens = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(id: Int) = Unit
        override fun onDisplayRemoved(id: Int) = Unit
        override fun onDisplayChanged(id: Int) { if (id == Display.DEFAULT_DISPLAY) rate() }
    }
    /** The launcher comes onto the screen. */
    fun open() {
        val c = app ?: return
        if (shown) return
        shown = true
        val filter = IntentFilter(Intent.ACTION_BATTERY_CHANGED).apply { addAction(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED) }
        read(c, ContextCompat.registerReceiver(c, power, filter, ContextCompat.RECEIVER_NOT_EXPORTED))
        c.getSystemService(DisplayManager::class.java).registerDisplayListener(screens, main)
        rate(); check()
        if (dark) { dark = false; PerfLog.add(PerfEvent.ON) }
    }
    /** It leaves the screen, or the screen goes dark. */
    fun close() {
        val c = app ?: return
        if (!shown) return
        shown = false
        runCatching { c.unregisterReceiver(power) }
        c.getSystemService(DisplayManager::class.java).unregisterDisplayListener(screens)
        main.removeCallbacks(again)
        if (!c.getSystemService(PowerManager::class.java).isInteractive) { dark = true; PerfLog.add(PerfEvent.OFF) }
        PerfLog.save(c)
    }

    // ---- Battery ----

    private fun read(c: Context, i: Intent?) {
        var s = signs.copy(powerSave = c.getSystemService(PowerManager::class.java).isPowerSaveMode)
        if (i?.action == Intent.ACTION_BATTERY_CHANGED) {
            val level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1); val scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
            s = s.copy(battery = if (level < 0 || scale <= 0) -1 else level * 100 / scale, charging = i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0)
            heat = i.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE).takeIf { it != Int.MIN_VALUE && it != 0 }?.let { it / 10f }
        }
        if (s != signs) { signs = s; think() }
    }
    private fun think() {
        val next = batteryStep(config, signs, step)
        if (next == step) return
        val before = step; val was = resolvePerf(config, signs, before)
        step = next
        note(was, resolvePerf(config, signs, next))
        when (next) {
            BatteryStep.STRONG -> PerfLog.add(PerfEvent.STRONG, signs.battery)
            BatteryStep.SAVE -> if (before == BatteryStep.NONE) PerfLog.add(PerfEvent.SAVE, signs.battery)
            BatteryStep.NONE -> PerfLog.add(PerfEvent.END, signs.battery, if (signs.charging) 1 else 0)
        }
        tell()
    }
    private fun tell() { val c = app ?: return; if (config.tell && shown) PerfLog.list.firstOrNull()?.let { Toast.makeText(c, it.text, Toast.LENGTH_SHORT).show() } }

    // ---- Memory ----

    private val again = Runnable { check() }
    /** Asks Android how much memory is left. Called when something changed, and again after a while only as long as it is low. */
    fun check() {
        val c = app ?: return
        val m = memory(c); val r = Runtime.getRuntime()
        // The heap counts only when it cannot grow any more; before that a full heap is normal
        val full = r.totalMemory() >= r.maxMemory() * 95 / 100
        pressure(memStep(m.lowMemory, m.availMem, m.threshold, if (full) r.totalMemory() - r.freeMemory() else 0L, r.maxMemory()))
    }
    private fun pressure(m: MemStep) {
        main.removeCallbacks(again)
        if (m != MemStep.OK && shown) main.postDelayed(again, 20_000)
        if (m == signs.memory) return
        val worse = m > signs.memory
        val was = resolvePerf(config, signs, step)
        signs = signs.copy(memory = m)
        if (worse) note(was, resolvePerf(config, signs, step))
        if (!config.auto || !config.ram) return
        PerfLog.add(PerfEvent.MEMORY, m.ordinal)
        if (worse) release(if (m == MemStep.CRITICAL) 2 else 1, true)
    }
    /** Gives up what the launcher keeps only to be faster. [note] writes down the memory really measured before and after. */
    private fun release(depth: Int, note: Boolean) { if (config.auto && config.ram) free(depth, note) {} }
    /** The same by hand. [done] gets the megabytes before and after, on the main thread. */
    fun free(depth: Int, note: Boolean, done: (Pair<Int, Int>) -> Unit) {
        val c = app ?: return
        fun give() {
            holders.values.forEach { it(depth) }
            Arts.trim()
            if (depth > 0) { c.imageLoader.memoryCache?.clear(); Feeds.forget() }
        }
        if (!note) { give(); return }
        thread(name = "free-memory") {
            val before = ownMemory()
            main.post(::give)
            Thread.sleep(250); Runtime.getRuntime().gc(); Thread.sleep(400)
            val after = ownMemory()
            main.post { PerfLog.add(PerfEvent.FREED, before, after); if (config.tell) tell(); done(before to after) }
        }
    }
    /** All memory this app holds, in megabytes, as Android counts it. Takes some milliseconds, so not on the drawing thread. */
    fun ownMemory(): Int = Debug.MemoryInfo().also { Debug.getMemoryInfo(it) }.totalPss / 1024

    // ---- Refresh rate ----

    /** Rates this screen has at the size in use. */
    var rates by mutableStateOf<List<Int>>(emptyList())
        private set
    /** What was last asked of the screen, and why. */
    var wish by mutableStateOf(RateWish(0, RateWish.Why.LEFT_ALONE))
        private set
    /** What Android says the screen runs at. */
    var reported by mutableFloatStateOf(0f)
        private set
    /** How often the request changed since the start. */
    var changes by mutableIntStateOf(0)
        private set
    private fun screen() = app?.getSystemService(DisplayManager::class.java)?.getDisplay(Display.DEFAULT_DISPLAY)
    private fun modes(d: Display) = d.mode.let { now -> d.supportedModes.filter { it.physicalWidth == now.physicalWidth && it.physicalHeight == now.physicalHeight } }
    private fun rate() { val d = screen() ?: return; reported = d.refreshRate; modes(d).map { it.refreshRate.roundToInt() }.distinct().sorted().let { if (it != rates) rates = it } }
    /** Only a request for the launcher's own window. The tablet may refuse it, so what really runs is measured separately. */
    fun ask(activity: Activity, w: RateWish) {
        val d = screen() ?: return
        val id = if (w.hz == 0) 0 else modes(d).minByOrNull { kotlin.math.abs(it.refreshRate - w.hz) }?.modeId ?: 0
        val hz = if (id == 0) 0f else modes(d).first { it.modeId == id }.refreshRate
        val a = activity.window.attributes
        if (a.preferredDisplayModeId != id || a.preferredRefreshRate != hz) {
            activity.window.attributes = a.apply { preferredDisplayModeId = id; preferredRefreshRate = hz }
            changes++
            // Touch and rest come and go; only decisions are written down
            if (w.why != RateWish.Why.REST && w.why != RateWish.Why.TOUCH && w.hz != wish.hz) PerfLog.add(PerfEvent.RATE, w.hz, w.why.ordinal)
        }
        wish = w
    }
}

/** The state all screens follow. [covered]: a full-screen panel hides the scenery, so it stops moving underneath. */
@Composable
fun rememberPerf(config: PerfConfig, fromDisk: Boolean, reducedMotion: Boolean, covered: Boolean): PerfState {
    val e = CinematicPerformanceEngine
    LaunchedEffect(config, fromDisk) { e.use(config, fromDisk) }
    val signs = e.signs; val step = e.step
    return remember(config, signs, step, reducedMotion, covered, still) { resolvePerf(config, signs.copy(reducedMotion = reducedMotion, covered = covered || still, resting = still), step) }.also { SideEffect { e.state = it } }
}

/** Asks the screen for the rate that suits what is going on. */
@Composable
fun RateKeeper(activity: Activity) {
    val e = CinematicPerformanceEngine
    val wish = wishRate(e.config, LocalPerf.current, e.rates, resting)
    LaunchedEffect(wish, e.rates) { e.ask(activity, wish) }
}

/** The pace at which the screen really takes pictures now, measured from its own beat. Null when it could not be measured. */
suspend fun measureHz(): Float? {
    val beats = ArrayList<Long>(50)
    repeat(48) { withFrameNanos { beats += it } }
    val gaps = beats.zipWithNext { a, b -> b - a }.filter { it > 1_000_000 }.sorted()
    // The shortest regular gap is one beat; longer ones are pictures that came late
    return gaps.getOrNull(gaps.size / 4)?.let { 1e9f / it }
}

/** Minutes the screen was on today. Null without the usage permission, or when Android keeps no such list. */
fun screenOnToday(c: Context): Long? {
    if (!hasUsageAccess(c)) return null
    return runCatching {
        val from = java.time.LocalDate.now().atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli(); val now = System.currentTimeMillis()
        val list = c.getSystemService(UsageStatsManager::class.java).queryEvents(from, now); val e = UsageEvents.Event()
        var sum = 0L; var since = 0L; var seen = false
        while (list.hasNextEvent()) {
            list.getNextEvent(e)
            if (e.eventType == UsageEvents.Event.SCREEN_INTERACTIVE) { since = e.timeStamp; seen = true }
            else if (e.eventType == UsageEvents.Event.SCREEN_NON_INTERACTIVE) { sum += e.timeStamp - if (since > 0) since else if (!seen) from else e.timeStamp; since = 0; seen = true }
        }
        if (!seen) null else (sum + if (since > 0) now - since else 0L) / 60_000
    }.getOrNull()
}

/** Removes only CinematicOS's own temporary files. User files and app data are not touched. */
internal fun clearTemp(context: Context): Long {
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

internal fun tempSize(context: Context) = context.cacheDir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
