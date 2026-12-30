package com.cinematic.os

import android.content.Context
import android.content.Intent
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import androidx.activity.OnBackPressedDispatcher
import androidx.activity.OnBackPressedDispatcherOwner
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.datastore.preferences.core.edit
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

/*
 * Control Center and notifications of CinematicOS over any other app. The strip at the top edge belongs to [EdgeGuard], which the person switches on in Android's
 * settings; without it Android gives no app the top edge. The panel is a window of that service, so it is there at once, also in the seconds after the Home key in
 * which Android lets no app open a screen, and the app below goes on: a film does not stop. Nothing of that app is read.
 */
object Over {
    private var front: OverWindow? = null; private var sheet: Sheet? = null
    private var side = Side.LEFT; private var pulled = 0f; private var ended = false
    /** A page of the launcher that was asked for from such a panel. */
    var want by mutableStateOf<String?>(null)
    /** The launcher itself is on the screen. */
    var home = false
    const val PAGE = "com.cinematic.os.PAGE"

    /** [under]: the app below shows itself without the bars of the tablet. */
    fun open(c: Context, s: Side, under: Boolean) { side = s; pulled = 0f; ended = false; sheet?.let { it.show(s); return }; front?.gone(); front = OverWindow(c, under).takeIf { it.show() }; busy = front != null }
    fun pull(dy: Float) { pulled += dy; sheet?.drag(dy) }
    /** The finger left. The swipe was long enough already, so the panel opens unless it was thrown back up. */
    fun let(v: Float) { ended = true; val s = sheet ?: return; if (v < -500f) s.shut() else s.to(1, v.coerceIn(0f, 1600f) / 216f) }
    fun begin(s: Sheet) { sheet = s; if (ended || s.calm) s.show(side) else { s.begin(side); s.drag(pulled) } }
    fun end(s: Sheet) { if (sheet === s) sheet = null }
    /** At once, as when another screen comes to the front or the tablet is locked. */
    fun shut() { front?.gone(); front = null; sheet = null; busy = false }
    /** A panel is open; the island over other apps makes room for it. */
    var busy by mutableStateOf(false); private set
}

/** Opens screens from a place that is none itself. */
private class FarContext(c: Context) : android.view.ContextThemeWrapper(c, R.style.Launch) { override fun startActivity(i: Intent) = super.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }

private class OverWindow(service: Context, private val bare: Boolean) : OnBackPressedDispatcherOwner {
    private val c = FarContext(service); private val life = OverOwner(); override val lifecycle get() = life.lifecycle; override val onBackPressedDispatcher = OnBackPressedDispatcher { leave() }
    private val windows = service.getSystemService(WindowManager::class.java); private var view: View? = null
    private fun leave() = Over.shut()
    /** Goes to a page of the launcher. */
    private fun page(p: String) { Over.want = p; c.startActivity(Intent(c, MainActivity::class.java).setAction(Over.PAGE)); leave() }
    fun gone() { val v = view ?: return; view = null; runCatching { windows.removeViewImmediate(v) }; life.end(); if (!Over.home && !FarIsle.on) CinematicPerformanceEngine.close() }
    fun show(): Boolean {
        val first = runBlocking { runCatching { c.store.data.first() }.getOrNull() } ?: return false
        malay = first[ENGLISH] ?: 0 == 0; Climate.load(first[AIR].orEmpty()); SoundEngine.use(SoundConfig.decode(first[SOUNDS].orEmpty())); CinematicPerformanceEngine.start(c.applicationContext); CinematicPerformanceEngine.open()
        val v = object : android.widget.FrameLayout(c) { override fun dispatchKeyEvent(e: KeyEvent): Boolean { if (e.keyCode != KeyEvent.KEYCODE_BACK) return super.dispatchKeyEvent(e); if (e.action == KeyEvent.ACTION_UP && !e.isCanceled) onBackPressedDispatcher.onBackPressed(); return true } }
        v.setViewTreeLifecycleOwner(life); v.setViewTreeSavedStateRegistryOwner(life)
        v.addView(ComposeView(c).apply { setContent { CompositionLocalProvider(LocalOnBackPressedDispatcherOwner provides this@OverWindow, LocalContext provides c) { Panels(first) } } })
        val at = WindowManager.LayoutParams(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY, WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_INSET_DECOR or WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED, android.graphics.PixelFormat.TRANSLUCENT)
        at.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES; if (android.os.Build.VERSION.SDK_INT >= 30) at.fitInsetsTypes = 0
        @Suppress("DEPRECATION") run { v.systemUiVisibility = View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or (if (bare) View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY else 0) }
        view = v; if (runCatching { windows.addView(v, at) }.isFailure) { view = null; life.end(); return false }; return true }

    @OptIn(ExperimentalLayoutApi::class)
    @Composable
    private fun Panels(first: androidx.datastore.preferences.core.Preferences) { val scope = rememberCoroutineScope(); fun save(key: androidx.datastore.preferences.core.Preferences.Key<String>, text: String) { scope.launch { c.store.edit { it[key] = text } } }
            val p by c.store.data.collectAsState(first); val sys = remember(p[SYS]) { SysConfig.decode(p[SYS].orEmpty()) }; val mods = remember(p[MODS]) { ModConfig.decode(p[MODS].orEmpty()) }; val cc = remember(p[CC]) { CcLayout.decode(p[CC].orEmpty()) }
            val look = remember(p[GLASS]) { GlassLook.decode(p[GLASS].orEmpty()).worn() }; val skin = look.skin; remember(skin, sys.radius, p[KITS]) { CinematicThemeEngine.wear(c, skin); CinematicThemeEngine.paint(Kits.of(p[KITS].orEmpty(), skin)); SoundEngine.wear(skin.ordinal); MediaListener.keepPast = sys.past; Radius.part = sys.radius / 100f * CinematicThemeEngine.round; skin }
            val theme = themes.getOrElse(p[THEME] ?: 0) { themes[0] }; val vp = Vp(p[VP].orEmpty()); val bright = look.light(theme.light, java.time.LocalTime.now().hour, !isSystemInDarkTheme())
            val colours = farColours(p, look, sys, bright)
            val perf = rememberPerf(remember(p[PERF]) { PerfConfig.decode(p[PERF].orEmpty()) }, true, !motionAllowed(), true); val sheet = remember { Sheet(scope) }; val d = LocalDensity.current; val moves = remember(sys.motion, perf.level, perf.reducedMotion) { Moves(moving(sys, perf)) }
            SideEffect { sheet.calm = moves.still }
            DisposableEffect(sheet) { sheet.calm = moves.still; Over.begin(sheet); onDispose { Over.end(sheet) } }
            LaunchedEffect(sheet) { ClimateLink.start(c); var was = false; snapshotFlow { sheet.side }.collect { if (it != null) was = true else if (was) leave() } }
            val bar = WindowInsets.statusBarsIgnoringVisibility.asPaddingValues().calculateTopPadding()
            MaterialTheme(colours, AppShapes, AppType) {
                CompositionLocalProvider(LocalLook provides look, LocalSys provides sys, LocalMods provides mods, LocalDensity provides Density(d.density * sys.zoom / 100f * phoneSize(), d.fontScale * look.words / 100f), LocalThemeTop provides if (skin != Skin.ORIGINAL) CinematicThemeEngine.ground(skin, bright) else theme.ground(bright),
                    LocalPerf provides perf, LocalMoves provides moves, LocalOpenPanel provides ::page, LocalContentColor provides colours.onBackground, LocalTop provides maxOf(bar, 8.dp)) { Pressed {
                    // The page behind belongs to another app and cannot be blurred, so the glass takes the wallpaper of the theme for its ground
                    val soft = if (look.classic) null else rememberSoft(if (look.wall == "own" || look.wall.isEmpty()) PANEL_PAPER else look.wall, if (bright) Color(0x24FFFFFF) else Color(0x1F05071A))
                    if (soft != null) Canvas(Modifier.fillMaxSize().graphicsLayer { alpha = sheet.open * (if (skin == Skin.ONEUI) .93f else .84f) }) { screenPicture(soft, Offset.Zero, size.width, size.height); if (!bright) drawRect(Color.Black.copy(alpha = .25f)) }
                    PanelTheme { when (sheet.side) {
                        Side.RIGHT -> ControlCenter(sheet, soft, cc, { save(CC, it.encode()) }, null, { page("theater") }, { sheet.show(Side.LEFT) }, { page("hub") }, { page("timer") }, { page("search") }) { sheet.shut() }
                        Side.LEFT -> NotificationShade(sheet, soft, cc, null, { save(SYS, it.encode()) }, ::page) { sheet.shut() }
                        null -> {} } } } } } }
}

/** The colours the launcher itself wears, for its windows over other apps. */
@Composable
private fun farColours(p: androidx.datastore.preferences.core.Preferences, look: GlassLook, sys: SysConfig, bright: Boolean): androidx.compose.material3.ColorScheme { val skin = look.skin; val theme = themes.getOrElse(p[THEME] ?: 0) { themes[0] }; val vp = Vp(p[VP].orEmpty())
    return if (skin != Skin.ORIGINAL) CinematicThemeEngine.scheme(skin, bright) else adapt(theme.shaded(bright), vp).let { if (look.classic) it.classic(SCHEMES[look.scheme], bright) else it }.let { val own = if (look.accent != 0) Color(look.accent) else if (sys.accent > 0) Color(ACCENTS[sys.accent - 1]) else return@let it; val main = if (bright && own.luminance() > .35f) lerp(own, Color.Black, .45f) else own; it.copy(primary = main, onPrimary = if (main.luminance() > .3f) Color(0xFF0C1018) else Color.White) } }

internal val FAR_ROOM = 10.dp
/**
 * The Live Island over other apps: a window of [EdgeGuard] no larger than the island itself, so every other place of the screen belongs to the app below. It takes no
 * keys and no focus. While there is nothing to show it lets all touches through.
 */
class FarIsle(private val service: Context) {
    companion object { /** Windows of this kind that stand now. */ internal var count = 0; val on get() = count > 0 }
    /** A press landed beside it: the open island closes. */
    var left by mutableStateOf(false)
    private val c = FarContext(service); private val life = OverOwner(); private val windows = service.getSystemService(WindowManager::class.java); private var view: View? = null; private var seen = false; private var side = 1
    private val at = WindowManager.LayoutParams(WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY, QUIET, android.graphics.PixelFormat.TRANSLUCENT)
    private fun page(p: String) { Over.want = p; c.startActivity(Intent(c, MainActivity::class.java).setAction(Over.PAGE)) }
    fun show(yes: Boolean) { val v = view ?: return; if (yes == seen) return; seen = yes; at.flags = if (yes) LIVE else QUIET; v.visibility = if (yes) View.VISIBLE else View.INVISIBLE; runCatching { windows.updateViewLayout(v, at) } }
    private fun place(m: ModConfig) { val g = android.view.Gravity.TOP or when (m.side) { 0 -> android.view.Gravity.LEFT; 2 -> android.view.Gravity.RIGHT; else -> android.view.Gravity.CENTER_HORIZONTAL }; val d = service.resources.displayMetrics.density
        // At a side it lies below the clock and the signs of the tablet, in the middle beside them
        val y = ((if (m.side == 1) 0 else 30) * d).toInt(); if (g == at.gravity && y == at.y) return; at.gravity = g; at.y = y; view?.let { runCatching { windows.updateViewLayout(it, at) } } }
    fun open(): Boolean { val first = runBlocking { runCatching { c.store.data.first() }.getOrNull() } ?: return false
        malay = first[ENGLISH] ?: 0 == 0; Climate.load(first[AIR].orEmpty()); CinematicPerformanceEngine.start(c.applicationContext); CinematicPerformanceEngine.open()
        val v = object : android.widget.FrameLayout(c) { override fun dispatchTouchEvent(e: android.view.MotionEvent): Boolean { if (e.actionMasked == android.view.MotionEvent.ACTION_OUTSIDE) { this@FarIsle.left = true; return false }; return super.dispatchTouchEvent(e) } }
        v.setViewTreeLifecycleOwner(life); v.setViewTreeSavedStateRegistryOwner(life); v.addView(ComposeView(c).apply { setContent { CompositionLocalProvider(LocalContext provides c) { Body(first) } } }); v.visibility = View.INVISIBLE
        at.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES; if (android.os.Build.VERSION.SDK_INT >= 30) at.fitInsetsTypes = 0; place(ModConfig.decode(first[MODS].orEmpty()))
        view = v; if (runCatching { windows.addView(v, at) }.isFailure) { view = null; life.end(); return false }; count++; return true }
    fun gone() { val v = view ?: return; view = null; count--; runCatching { windows.removeViewImmediate(v) }; life.end(); if (!Over.home && !Over.busy && !on) CinematicPerformanceEngine.close() }

    @OptIn(ExperimentalLayoutApi::class)
    @Composable
    private fun Body(first: androidx.datastore.preferences.core.Preferences) = FarTheme(c, first, ::page) { mods, _ -> SideEffect { place(mods) }
        // A film or a game fills the screen: what plays there itself is not announced over it
        val filled = Bars.hidden; val shown = if (filled) mods.copy(isles = mods.isles - Isle.MUSIC, stay = false) else mods
        Box { LiveIsland(if (shown.look == 1) shown.copy(look = 0) else shown, Over.busy || filled && !mods.full, false, this@FarIsle) } }
}
/** The look of the launcher around [content] in a small window of the service. */
@Composable
fun FarTheme(c: Context, first: androidx.datastore.preferences.core.Preferences, page: (String) -> Unit, content: @Composable (ModConfig, SysConfig) -> Unit) { val p by c.store.data.collectAsState(first); val sys = remember(p[SYS]) { SysConfig.decode(p[SYS].orEmpty()) }; val mods = remember(p[MODS]) { ModConfig.decode(p[MODS].orEmpty()) }
    val look = remember(p[GLASS]) { GlassLook.decode(p[GLASS].orEmpty()).worn() }; val skin = look.skin; val kit = remember(skin, p[KITS]) { CinematicThemeEngine.wear(c, skin); Kits.of(p[KITS].orEmpty(), skin).also(CinematicThemeEngine::paint) }; val theme = themes.getOrElse(p[THEME] ?: 0) { themes[0] }
    val bright = look.light(theme.light, java.time.LocalTime.now().hour, !isSystemInDarkTheme()); val colours = farColours(p, look, sys, bright); val d = LocalDensity.current
    val perf = rememberPerf(remember(p[PERF]) { PerfConfig.decode(p[PERF].orEmpty()) }, true, !motionAllowed(), true); val moves = remember(sys.motion, perf.level, perf.reducedMotion) { Moves(moving(sys, perf)) }
    MaterialTheme(colours, AppShapes, AppType) { CompositionLocalProvider(LocalLook provides look, LocalSys provides sys, LocalMods provides mods, LocalKit provides kit, LocalDensity provides Density(d.density * sys.zoom / 100f * phoneSize(), d.fontScale * look.words / 100f), LocalThemeTop provides if (skin != Skin.ORIGINAL) CinematicThemeEngine.ground(skin, bright) else theme.ground(bright),
        LocalPerf provides perf, LocalMoves provides moves, LocalOpenPanel provides page, LocalContentColor provides colours.onBackground) { content(mods, sys) } } }
private const val LIVE = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED
private const val QUIET = LIVE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE

/**
 * The launcher's own bar over that of the tablet in other apps. It takes no touch and lies only as high as the bar below. While something records or films it goes away, so that
 * the tablet's own green sign for that is always seen; it also goes when an app hides the bars.
 */
class FarBar(private val service: Context) {
    private val c = FarContext(service); private val life = OverOwner(); private val windows = service.getSystemService(WindowManager::class.java); private var view: View? = null
    fun open(): Boolean { val first = runBlocking { runCatching { c.store.data.first() }.getOrNull() } ?: return false; malay = first[ENGLISH] ?: 0 == 0; CinematicPerformanceEngine.start(c.applicationContext); CinematicPerformanceEngine.open()
        val v = android.widget.FrameLayout(c); v.setViewTreeLifecycleOwner(life); v.setViewTreeSavedStateRegistryOwner(life); v.addView(ComposeView(c).apply { setContent { CompositionLocalProvider(LocalContext provides c) { Body(first) } } })
        val id = service.resources.getIdentifier("status_bar_height", "dimen", "android"); val high = maxOf(if (id > 0) service.resources.getDimensionPixelSize(id) else 0, (24 * service.resources.displayMetrics.density).toInt())
        val at = WindowManager.LayoutParams(WindowManager.LayoutParams.MATCH_PARENT, high, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED, android.graphics.PixelFormat.TRANSLUCENT)
        at.gravity = android.view.Gravity.TOP; at.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES; if (android.os.Build.VERSION.SDK_INT >= 30) at.fitInsetsTypes = 0
        view = v; if (runCatching { windows.addView(v, at) }.isFailure) { view = null; life.end(); return false }; FarIsle.count++; return true }
    fun gone() { val v = view ?: return; view = null; FarIsle.count--; runCatching { windows.removeViewImmediate(v) }; life.end(); if (!Over.home && !Over.busy && !FarIsle.on) CinematicPerformanceEngine.close() }
    @OptIn(ExperimentalLayoutApi::class)
    @Composable
    private fun Body(first: androidx.datastore.preferences.core.Preferences) = FarTheme(c, first, {}) { mods, _ -> val watched = rememberWatched(); val bright = when (mods.barTone) { 0 -> false; 1 -> true; else -> MaterialTheme.colorScheme.background.luminance() > .5f }
        if (watched || Over.busy || Bars.hidden) return@FarTheme
        val ground = when (mods.barTone) { 0 -> Color.Black; 1 -> Color(0xFFF7F7F9); else -> LocalThemeTop.current.copy(alpha = 1f) }
        BoxWithConstraints(Modifier.fillMaxSize().background(ground)) { val plan = rememberTop(); TopLine(plan.copy(high = maxHeight.value, scale = minOf(plan.scale, maxHeight.value / 24f)), if (bright) Color(0xFF15171C) else Color.White, {}, {}) } } }
/**
 * Whether the app in front hides the bars of the tablet. A window of the service lies above those bars and is therefore told nothing about them, but Android answers when it is
 * asked about the screen. It is asked only while the island or the bar stands over another app.
 */
object Bars { var hidden by mutableStateOf(false); private set
    fun look(c: Context) { if (android.os.Build.VERSION.SDK_INT < 30) return; val now = runCatching { !c.getSystemService(WindowManager::class.java).currentWindowMetrics.windowInsets.isVisible(android.view.WindowInsets.Type.statusBars()) }.getOrDefault(false); if (now != hidden) { hidden = now; android.util.Log.i("CinematicOS", "bars hidden $now") } } }
/** Whether a microphone or a camera is in use now. Android tells both without a permission, but not which app it is. */
@Composable
private fun rememberWatched(): Boolean { val c = LocalContext.current; var mic by remember { mutableStateOf(false) }; val films = remember { mutableStateListOf<String>() }
    DisposableEffect(Unit) { val a = c.getSystemService(android.media.AudioManager::class.java); val m = c.getSystemService(android.hardware.camera2.CameraManager::class.java); val ear = object : android.media.AudioManager.AudioRecordingCallback() { override fun onRecordingConfigChanged(l: MutableList<android.media.AudioRecordingConfiguration>?) { mic = !l.isNullOrEmpty() } }
        val eye = object : android.hardware.camera2.CameraManager.AvailabilityCallback() { override fun onCameraUnavailable(id: String) { if (id !in films) films += id }; override fun onCameraAvailable(id: String) { films -= id } }
        mic = runCatching { a.activeRecordingConfigurations.isNotEmpty() }.getOrDefault(false); runCatching { a.registerAudioRecordingCallback(ear, null) }; runCatching { m.registerAvailabilityCallback(eye, android.os.Handler(android.os.Looper.getMainLooper())) }
        onDispose { runCatching { a.unregisterAudioRecordingCallback(ear) }; runCatching { m.unregisterAvailabilityCallback(eye) } } }
    return mic || films.isNotEmpty() }

/** Lies over the tablet's own list of recent apps from the moment it is noticed until the launcher's own list stands. It comes softly, because a quick swipe Home may pass that list too, and takes no touch. */
class ListCover(private val service: Context) { private val life = OverOwner(); private val windows = service.getSystemService(WindowManager::class.java); private var view: View? = null; private var out by mutableStateOf(false)
    fun leave() { out = true }
    fun gone() { val v = view ?: return; view = null; runCatching { windows.removeViewImmediate(v) }; life.end() }
    fun open(): Boolean { val first = runBlocking { runCatching { service.store.data.first() }.getOrNull() } ?: return false; val v = android.widget.FrameLayout(service); v.setViewTreeLifecycleOwner(life); v.setViewTreeSavedStateRegistryOwner(life)
        v.addView(ComposeView(service).apply { setContent { CompositionLocalProvider(LocalContext provides service) { FarTheme(service, first, {}) { _, _ -> val look = LocalLook.current; val k = remember { Animatable(0f) }; val soft = if (look.classic) null else rememberSoft(look.wall, Color(0x1F05071A)); val ground = LocalThemeTop.current
            LaunchedEffect(out) { if (!out) k.animateTo(1f, tween(150, 70)) else { k.animateTo(0f, tween(170)); view?.post { gone() } } }
            Canvas(Modifier.fillMaxSize().graphicsLayer { alpha = k.value }) { drawRect(ground.copy(alpha = 1f)); if (soft != null) screenPicture(soft, Offset.Zero, size.width, size.height); drawRect(Color.Black.copy(alpha = .25f)) } } } } })
        val at = WindowManager.LayoutParams(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED, android.graphics.PixelFormat.TRANSLUCENT)
        at.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES; if (android.os.Build.VERSION.SDK_INT >= 30) at.fitInsetsTypes = 0
        view = v; if (runCatching { windows.addView(v, at) }.isFailure) { view = null; life.end(); return false }; return true } }
