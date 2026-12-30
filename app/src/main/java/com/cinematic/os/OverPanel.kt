package com.cinematic.os

import android.content.Context
import android.content.Intent
import android.graphics.Color as Paint
import android.os.Bundle
import android.view.VelocityTracker
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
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
import androidx.core.view.WindowCompat
import androidx.datastore.preferences.core.edit
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

/*
 * Control Center and notifications of CinematicOS over any other app. The strip at the top edge belongs to [EdgeGuard], which the person switches on in Android's
 * settings; without it Android gives no app the top edge. The app below stays where it is and is seen through; nothing of it is read.
 */
object Over {
    /** The panel that is wanted, and how far the finger has pulled it since, in dp. */
    var side = Side.LEFT; private var pulled = 0f; private var ended = false; private var speed = 0f
    /** The panel in front of another app, when there is one. */
    var sheet: Sheet? = null; private set
    /** A page of the launcher that was asked for from such a panel. */
    var want by mutableStateOf<String?>(null)
    /** The launcher itself is on the screen. */
    var home = false
    const val PAGE = "com.cinematic.os.PAGE"

    fun open(c: Context, s: Side) { side = s; pulled = 0f; ended = false; speed = 0f
        if (sheet != null) { sheet?.show(s); return }
        runCatching { c.startActivity(Intent(c, OverActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION or Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS)) } }
    fun pull(dy: Float) { pulled += dy; sheet?.drag(dy) }
    /** The finger left. The swipe was long enough already, so the panel opens unless it was thrown back up. */
    fun let(v: Float) { ended = true; speed = v; sheet?.let { it.let(maxOf(v, if (v < -500f) v else 600f)) } }
    fun begin(s: Sheet) { sheet = s; if (ended || s.calm) { s.show(side) } else { s.begin(side); s.drag(pulled) } }
    fun end(s: Sheet) { if (sheet === s) sheet = null }
}

class OverActivity : ComponentActivity() {
    override fun onStart() { super.onStart(); CinematicPerformanceEngine.start(this); CinematicPerformanceEngine.open(); ClimateLink.start(this) }
    override fun onStop() { if (!Over.home) CinematicPerformanceEngine.close(); super.onStop(); if (!isChangingConfigurations) finish() }
    override fun finish() { super.finish(); overridePendingTransition(0, 0) }
    /** Goes to a page of the launcher. */
    private fun page(p: String) { Over.want = p; startActivity(Intent(this, MainActivity::class.java).setAction(Over.PAGE).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); finish() }
    private fun save(key: androidx.datastore.preferences.core.Preferences.Key<String>, text: String) { lifecycleScope.launch { store.edit { it[key] = text } } }
    @OptIn(ExperimentalLayoutApi::class)
    override fun onCreate(state: Bundle?) { super.onCreate(state)
        WindowCompat.setDecorFitsSystemWindows(window, false); window.addFlags(WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS)
        @Suppress("DEPRECATION") run { window.navigationBarColor = Paint.TRANSPARENT; window.statusBarColor = Paint.TRANSPARENT }
        val first = runBlocking { runCatching { store.data.first() }.getOrNull() } ?: return finish()
        malay = first[ENGLISH] ?: 0 == 0; Climate.load(first[AIR].orEmpty()); SoundEngine.use(SoundConfig.decode(first[SOUNDS].orEmpty()))
        setContent { val p by store.data.collectAsState(first); val sys = remember(p[SYS]) { SysConfig.decode(p[SYS].orEmpty()) }; val mods = remember(p[MODS]) { ModConfig.decode(p[MODS].orEmpty()) }; val cc = remember(p[CC]) { CcLayout.decode(p[CC].orEmpty()) }
            val look = remember(p[GLASS]) { GlassLook.decode(p[GLASS].orEmpty()).worn() }; val skin = look.skin; remember(skin, sys.radius) { CinematicThemeEngine.wear(this, skin); SoundEngine.wear(skin.ordinal); MediaListener.keepPast = sys.past; Radius.part = sys.radius / 100f * CinematicThemeEngine.round; skin }
            val theme = themes.getOrElse(p[THEME] ?: 0) { themes[0] }; val vp = Vp(p[VP].orEmpty()); val bright = look.light(theme.light, java.time.LocalTime.now().hour, !isSystemInDarkTheme())
            val colours = if (skin != Skin.ORIGINAL) CinematicThemeEngine.scheme(skin, bright) else adapt(theme.shaded(bright), vp).let { if (look.classic) it.classic(SCHEMES[look.scheme], bright) else it }.let { val own = if (look.accent != 0) Color(look.accent) else if (sys.accent > 0) Color(ACCENTS[sys.accent - 1]) else return@let it; val main = if (bright && own.luminance() > .35f) lerp(own, Color.Black, .45f) else own; it.copy(primary = main, onPrimary = if (main.luminance() > .3f) Color(0xFF0C1018) else Color.White) }
            val perf = rememberPerf(remember(p[PERF]) { PerfConfig.decode(p[PERF].orEmpty()) }, true, !motionAllowed(), true); val scope = rememberCoroutineScope(); val sheet = remember { Sheet(scope) }; val d = LocalDensity.current; val moves = remember(sys.motion, perf.level, perf.reducedMotion) { Moves(moving(sys, perf)) }
            SideEffect { sheet.calm = moves.still }
            DisposableEffect(sheet) { sheet.calm = moves.still; Over.begin(sheet); onDispose { Over.end(sheet) } }
            LaunchedEffect(sheet) { snapshotFlow { sheet.side }.collect { if (it == null) finish() } }
            val bar = WindowInsets.statusBarsIgnoringVisibility.asPaddingValues().calculateTopPadding()
            MaterialTheme(colours, AppShapes, AppType) {
                CompositionLocalProvider(LocalLook provides look, LocalSys provides sys, LocalMods provides mods, LocalDensity provides Density(d.density * sys.zoom / 100f * phoneSize(), d.fontScale * look.words / 100f), LocalThemeTop provides if (skin != Skin.ORIGINAL) CinematicThemeEngine.ground(skin, bright) else theme.ground(bright),
                    LocalPerf provides perf, LocalMoves provides moves, LocalOpenPanel provides ::page, LocalContentColor provides colours.onBackground, LocalTop provides maxOf(bar, 8.dp)) { Pressed {
                    // The page behind belongs to another app and cannot be blurred, so the glass takes the wallpaper of the theme for its ground
                    val soft = if (look.classic) null else rememberSoft(if (look.wall == "own" || look.wall.isEmpty()) PANEL_PAPER else look.wall, if (bright) Color(0x24FFFFFF) else Color(0x1F05071A))
                    if (soft != null) Canvas(Modifier.fillMaxSize().graphicsLayer { alpha = sheet.open * (if (skin == Skin.ONEUI) .9f else .34f) }) { screenPicture(soft, Offset.Zero, size.width, size.height); if (!bright) drawRect(Color.Black.copy(alpha = .25f)) }
                    PanelTheme { when (sheet.side) {
                        Side.RIGHT -> ControlCenter(sheet, soft, cc, { save(CC, it.encode()) }, null, { page("theater") }, { sheet.show(Side.LEFT) }, { page("hub") }, { page("timer") }, { page("search") }) { sheet.shut() }
                        Side.LEFT -> NotificationShade(sheet, soft, cc, null, { save(SYS, it.encode()) }, ::page) { sheet.shut() }
                        null -> {} } } } } } } }
}
