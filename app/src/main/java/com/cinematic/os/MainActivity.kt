package com.cinematic.os

import android.content.Intent
import android.content.pm.ApplicationInfo
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.activity.result.ActivityResultLauncher
import android.speech.RecognizerIntent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.*
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*

private val tabs = listOf("Home", "Movies", "Music", "Gaming", "Apps")
private fun Prefs.isVideo(a: App) = a.pkg !in videoRemove && (a.pkg in movies || a.pkg in videoAdd)
private val movies = setOf("com.netflix.mediaclient", "com.disney.disneyplus", "com.amazon.avod.thirdpartyclient",
    "com.google.android.youtube", "com.vuclip.viu", "com.iqiyi.i18n", "com.huawei.himovie", "com.huawei.himovie.overseas")
private val music = setOf("com.spotify.music", "com.google.android.apps.youtube.music", "com.huawei.music",
    "com.android.mediacenter", "com.tencent.ibg.joox", "com.apple.android.music", "com.soundcloud.android")

class MainActivity : ComponentActivity() {
    private val vm: LauncherViewModel by viewModels()

    private val pickWall = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) runCatching {
            contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            vm.setWall(uri.toString())
        }
    }

    private var lastTouch by mutableLongStateOf(System.currentTimeMillis())
    override fun onUserInteraction() { super.onUserInteraction(); lastTouch = System.currentTimeMillis() }

    private var spoken by mutableStateOf("")
    private val listen = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        spoken = it.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull().orEmpty()
    }

    private fun report(ok: Boolean, done: String) =
        Toast.makeText(this, if (ok) done else "That file could not be used", Toast.LENGTH_SHORT).show()

    private val saveBackup = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) lifecycleScope.launch { report(runCatching { writeBackup(uri) }.isSuccess, "Settings saved") }
    }
    private val loadBackup = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) lifecycleScope.launch { report(runCatching { readBackup(uri) }.isSuccess, "Settings restored") }
    }

    /** Full screen. A swipe from the edge shows the system bars for a moment. */
    private fun hideBars() = WindowCompat.getInsetsController(window, window.decorView).run {
        systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        hide(WindowInsetsCompat.Type.systemBars())
    }
    override fun onWindowFocusChanged(focused: Boolean) { super.onWindowFocusChanged(focused); if (focused) hideBars() }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        hideBars()
        if (PerfStats.firstFrameMs == null && state == null) window.decorView.post {
            PerfStats.firstFrameMs = android.os.SystemClock.elapsedRealtime() - android.os.Process.getStartElapsedRealtime()
        }
        setContent {
            val prefs by vm.prefs.collectAsState()
            SideEffect { malay = prefs.english == 0 }
            val theme = themes.getOrElse(prefs.theme) { themes[0] }
            MaterialTheme(adapt(theme.scheme().calm(theme.top), Vp(prefs.vp)), AppShapes, AppType) {
                CompositionLocalProvider(LocalIconPack provides prefs.icons, LocalIconLook provides IconLook(prefs.iconShape, prefs.iconSize),
                    LocalThemeTop provides if (Vp(prefs.vp).on("color.on")) Color(Vp(prefs.vp).color("color.b", 0xFF3B2A6B)) else theme.top) {
                Surface(color = Color.Transparent, contentColor = MaterialTheme.colorScheme.onBackground) { Launcher() }
                }
            }
        }
    }

    // Re-scan on every return, so installs and removals show up
    override fun onResume() { super.onResume(); lastTouch = System.currentTimeMillis(); vm.refresh(); PerfStats.watch(window) }
    override fun onPause() { PerfStats.unwatch(window); super.onPause() }
    override fun onTrimMemory(level: Int) { super.onTrimMemory(level); if (level >= TRIM_MEMORY_RUNNING_LOW) vm.trim() }

    private fun start(intent: Intent?, launcher: ActivityResultLauncher<Intent>? = null) =
        runCatching { if (launcher == null) startActivity(intent!!) else launcher.launch(intent!!) }
        .onFailure { Toast.makeText(this, "This can't be opened on this device", Toast.LENGTH_SHORT).show() }

    private fun open(app: App) {
        start(packageManager.getLaunchIntentForPackage(app.pkg)).onSuccess { vm.opened(app.pkg) }
    }

    private fun pin(app: App) {
        val pinned = vm.prefs.value.pinned
        if (app.pkg !in pinned && pinned.count { p -> vm.apps.value.any { it.pkg == p } } >= DOCK_LIMIT)
            Toast.makeText(this, say("The dock holds $DOCK_LIMIT apps. Remove one first.", "Dok hanya muat $DOCK_LIMIT aplikasi. Buang satu dahulu."), Toast.LENGTH_SHORT).show()
        else vm.togglePin(app.pkg)
    }

    @Composable
    private fun Launcher() {
        val apps by vm.apps.collectAsState()
        val prefs by vm.prefs.collectAsState()
        var tab by vm.tab
        var query by rememberSaveable { mutableStateOf("") }
        BackHandler { tab = "Home" }
        var controls by remember { mutableStateOf(false) }
        var alerts by remember { mutableStateOf(false) }
        var system by rememberSaveable { mutableStateOf(false) }
        var connect by rememberSaveable { mutableStateOf(false) }
        var connectPage by remember { mutableStateOf<String?>(null) }
        // Which list the app picker is changing, "" when it is closed
        var picker by rememberSaveable { mutableStateOf("") }
        // "" closed, otherwise the page of the settings grid
        var menu by rememberSaveable { mutableStateOf("") }
        var filter by rememberSaveable { mutableStateOf("All") }
        var recentFirst by rememberSaveable { mutableStateOf(false) }
        var showHidden by rememberSaveable { mutableStateOf(false) }
        val shown = remember(apps, prefs.hidden) { apps.filter { it.pkg !in prefs.hidden } }
        LaunchedEffect(spoken) {
            if (spoken.isEmpty()) return@LaunchedEffect
            val words = spoken.trim()
            val page = tabs.find { it.equals(words.removePrefix("open ").removePrefix("Open "), true) }
            val app = shown.find { words.equals("open ${it.name}", true) || words.equals(it.name, true) }
            if (page != null) tab = page else if (app != null) open(app)
            else Toast.makeText(this@MainActivity, "No match for \"$words\"", Toast.LENGTH_SHORT).show()
            spoken = ""
        }
        val fx = remember { TouchFx() }
        val fxConfig = remember(prefs.touch) { FxConfig.decode(prefs.touch) }
        // Off while the keyboard is up, so typing in a field stays private and calm
        val typing = WindowInsets.ime.getBottom(LocalDensity.current) > 0
        var fxSettings by remember { mutableStateOf(false) }
        val vp = remember(prefs.vp) { Vp(prefs.vp) }
        var center by rememberSaveable { mutableStateOf(false) }
        var performance by rememberSaveable { mutableStateOf(false) }
        val perfConfig = remember(prefs.perf) { PerfConfig.decode(prefs.perf) }
        // A full-screen panel hides the scenery, so it stops moving underneath
        val perf = rememberPerf(perfConfig, !motionAllowed(), connect || system || center || performance || controls || alerts)
        val effects = fxConfig.on && perf.touchEffects && !typing
        val savePerf: (PerfConfig) -> Unit = { c -> vm.update(PERF) { c.encode() } }
        var switcher by rememberSaveable { mutableStateOf(false) }
        // Names of the open floating windows, comma separated
        var windows by rememberSaveable { mutableStateOf("") }
        var quickMenu by remember { mutableStateOf(false) }
        var touchAt by remember { mutableStateOf(Offset.Zero) }
        fun show(key: String) {
            center = false
            if (key == "tasks") switcher = true
            else if (key !in windows.split(",")) windows = "$windows,$key"
        }
        fun hide(key: String) { windows = windows.split(",").filter { it != key }.joinToString(",") }
        val scene = weatherScene(vp)
        // Banner pictures are only loaded for the one icon pack that shows them
        LaunchedEffect(prefs.icons) { vm.setBanners(prefs.icons == 8) }
        CompositionLocalProvider(LocalPerf provides perf) {
        // Inside, so the glow can see the performance level
        CompositionLocalProvider(LocalGlow provides rememberGlow(vp)) {
        WeatherLoader(vp, prefs.city)
        TimerAlarm()
        if (fxSettings) PanelTheme { TouchFxSettings(fxConfig, { vm.setTouch(it.encode()) }) { fxSettings = false } }
        Box(Modifier.fillMaxSize().watchTouches(fx, fxConfig, effects)
            .trackTouch(vp.on("depth.on")) { x, y -> touchAt = Offset(x, y) }) {

        Wallpaper(prefs.wall)
        // The theme shade sits under the live layers so they stay visible
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(
            if (vp.on("color.on")) Color(vp.color("color.b", 0xFF3B2A6B)) else themes.getOrElse(prefs.theme) { themes[0] }.top,
            MaterialTheme.colorScheme.background).map { it.copy(alpha = if (prefs.wall.isEmpty()) 1f else .55f) })))
        DepthWallpaper(vp, { touchAt }, prefs.wall)
        if (scene != null) WeatherBackground(scene) else WeatherSky()
        EdgeGlow()
        val site = if (tab == "Movies" && shown.any { it.pkg == prefs.movie && prefs.isVideo(it) }) sites[prefs.movie] else null
        Column(Modifier.fillMaxSize()
            .windowInsetsPadding(WindowInsets.displayCutout).imePadding().padding(horizontal = 32.dp)) {
            TopBar(tabs, tab, { tab = it }, { tab = "Apps" }, { alerts = true }, { controls = true }) { menu = "main" }
            val video = shown.filter(prefs::isVideo)
            if (tab == "Movies") SourceBar(video, if (site == null) "" else prefs.movie, { pkg -> vm.update(MOVIE) { pkg } }, ::open) { picker = "video" }
            // The chosen service fills the whole tab
            if (site != null) SiteView(prefs.movie, site, Modifier.fillMaxWidth().weight(1f))
            else LazyVerticalGrid(GridCells.Adaptive(when (prefs.icons) { 7 -> 140.dp; 8 -> 144.dp; else -> 120.dp } * IconLook(size = prefs.iconSize).scale.coerceAtLeast(.85f)), verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(bottom = 120.dp)) {
                fun heading(text: String) = item(span = { GridItemSpan(maxLineSpan) }) {
                    Text(tr(text), color = MaterialTheme.colorScheme.onBackground, style = MaterialTheme.typography.titleLarge)
                }
                fun section(title: String, list: List<App>, empty: String) {
                    heading(title)
                    if (list.isEmpty()) heading(empty)
                    else items(list, key = { title + it.pkg }) { Tile(it, prefs) }
                }
                when (tab) {
                    "Home" -> {
                        val last = prefs.recent.firstNotNullOfOrNull { p -> shown.find { it.pkg == p } }
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            val chosen = shown.filter { it.pkg in prefs.hero }.ifEmpty { shown.filter(prefs::isVideo).take(4) }.ifEmpty { listOfNotNull(last) }
                            LivePreview(chosen, { it.pkg in music || it.category == ApplicationInfo.CATEGORY_AUDIO }, ::open,
                                { app -> vm.update(MOVIE) { app.pkg }; if (!prefs.isVideo(app)) vm.setVideo(app.pkg, true); tab = "Movies" }) { picker = "hero" }
                        }
                        item(span = { GridItemSpan(maxLineSpan) }) { HomeWidgets(prefs.city, vm::setCity) }
                        val fav = shown.filter { it.pkg in prefs.fav }
                        val pinned = shown.filter { it.pkg in prefs.pinned }
                        val recent = prefs.recent.mapNotNull { p -> shown.find { it.pkg == p } }
                        if (fav.isNotEmpty()) section("Favourites", fav, "")
                        if (pinned.isNotEmpty()) section("Pinned", pinned, "")
                        if (recent.isNotEmpty()) section("Recently opened", recent, "")
                        if (fav.isEmpty() && pinned.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) {
                            Text(say("Tip: long-press an app in Apps to pin it or add a favourite.",
                                "Petua: tekan lama aplikasi di tab Aplikasi untuk semat atau jadikan kegemaran."),
                                color = MaterialTheme.colorScheme.onBackground.copy(alpha = .7f))
                        }
                    }
                    "Movies" -> {
                        item(span = { GridItemSpan(maxLineSpan) }) { ShowBrowser(prefs.watch) { vm.toggle(WATCH, it) } }
                        section("Your streaming apps", shown.filter(prefs::isVideo), "No supported apps found")
                    }
                    "Music" -> {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            MediaControls(shown.sortedByDescending { it.pkg in music }, prefs.player, vm::setPlayer, ::open)
                        }
                        item(span = { GridItemSpan(maxLineSpan) }) { MusicBrowser(prefs.player, apps) }
                    }
                    "Gaming" -> {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            GamePosters(shown.filter(prefs::isGame), prefs.gamePosters, { vm.toggle(GPOSTERS, it) }, ::open)
                        }
                        item(span = { GridItemSpan(maxLineSpan) }) { GamePanel() }
                        section("Games", shown.filter(prefs::isGame), say("No games yet", "Belum ada permainan"))
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                AddButton(say("Add game", "Tambah permainan")) { picker = "game" }
                                AddButton(tr("Open AppGallery"), "right") {
                                    start(packageManager.getLaunchIntentForPackage("com.huawei.appmarket")
                                        ?: Intent(Intent.ACTION_VIEW, Uri.parse("https://appgallery.huawei.com")))
                                }
                            }
                        }
                    }
                    else -> {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            SearchField(query, { query = it }, tr("Search apps"))
                        }
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf("All", "Games", "Video", "Music", "Other").forEach { FilterChip(filter == it, { filter = it }, { Text(tr(it)) }) }
                                FilterChip(recentFirst, { recentFirst = !recentFirst }, { Text(tr("Recent first")) })
                                FilterChip(showHidden, { showHidden = !showHidden }, { Text(tr("Show hidden")) })
                            }
                        }
                        val list = (if (showHidden) apps else shown).filter {
                            it.name.contains(query, true) && (filter == "All" || filter == when {
                                prefs.isGame(it) -> "Games"
                                it.category == ApplicationInfo.CATEGORY_VIDEO -> "Video"
                                it.category == ApplicationInfo.CATEGORY_AUDIO -> "Music"
                                else -> "Other"
                            })
                        }
                        section("Apps", if (recentFirst) list.sortedBy {
                            prefs.recent.indexOf(it.pkg).let { i -> if (i < 0) Int.MAX_VALUE else i }
                        } else list, "No apps found")
                    }
                }
            }
        }
        if (picker.isNotEmpty()) PanelTheme {
            when (picker) {
                "video" -> AppPicker(say("Streaming apps", "Aplikasi strim"), shown, prefs::isVideo, { vm.setVideo(it.pkg, !prefs.isVideo(it)) }) { picker = "" }
                "game" -> AppPicker(tr("Games"), shown, prefs::isGame, { vm.setGame(it.pkg, !prefs.isGame(it)) }) { picker = "" }
                "dock" -> AppPicker(tr("Dock") + say(" (up to $DOCK_LIMIT apps)", " (maksimum $DOCK_LIMIT aplikasi)"), shown, { it.pkg in prefs.pinned }, { pin(it) }) { picker = "" }
                else -> AppPicker(say("Home preview", "Preview di Utama"), shown, { it.pkg in prefs.hero }, { vm.toggle(HERO, it.pkg) }) { picker = "" }
            }
        }
        if (menu.isNotEmpty()) PanelTheme {
            fun onOff(on: Boolean) = if (on) say("On", "Hidup") else say("Off", "Mati")
            val items = when (menu) {
                "theme" -> themes.mapIndexed { i, t -> MenuItem("theme", t.name, if (i == prefs.theme) say("Selected", "Dipilih") else "") { vm.set(THEME, i) } }
                else -> listOfNotNull(
                    MenuItem("sliders", tr("Control Center")) { controls = true },
                    MenuItem("theme", tr("Theme"), themes.getOrElse(prefs.theme) { themes[0] }.name, true) { menu = "theme" },
                    MenuItem("icons", tr("Icons"), say("Shape, size", "Bentuk, saiz"), true) { menu = "icons" },
                    MenuItem("show", tr("Dock"), "${shown.count { it.pkg in prefs.pinned }.coerceAtMost(DOCK_LIMIT)}/$DOCK_LIMIT") { picker = "dock" },
                    MenuItem("wallpaper", tr("Wallpaper")) { pickWall.launch(arrayOf("image/*")) },
                    if (prefs.wall.isEmpty()) null else MenuItem("restore", tr("Reset wallpaper")) { vm.setWall("") },
                    MenuItem("visual", say("Visual", "Visual"), say("Productivity", "Produktiviti")) { center = true },
                    MenuItem("touch", say("Touch", "Sentuhan")) { fxSettings = true },
                    MenuItem("system", say("System", "Sistem")) { system = true },
                    MenuItem("hub", say("Connect", "Sambungan")) { connect = true },
                    MenuItem("perf", say("Performance", "Prestasi")) { performance = true },
                    MenuItem("battery", "Lite", onOff(perfConfig.mode == PerfMode.LITE), true) {
                        savePerf(perfConfig.copy(mode = if (perfConfig.mode == PerfMode.LITE) PerfMode.CINEMATIC else PerfMode.LITE, anim = null))
                    },
                    MenuItem("voice", tr("Voice")) {
                        start(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM), listen)
                    },
                    MenuItem("focus", "Screensaver", if (prefs.saverMin == 0) say("Off", "Mati") else "${prefs.saverMin} min", true) {
                        vm.set(SAVER_MIN, when (prefs.saverMin) { 0 -> 1; 1 -> 2; 2 -> 5; else -> 0 })
                    },
                    MenuItem("screenshot", say("Saver style", "Gaya saver"), savers[prefs.saverStyle], true) { vm.set(SAVER_STYLE, (prefs.saverStyle + 1) % savers.size) },
                    MenuItem("record", say("Charging clock", "Jam mengecas"), onOff(prefs.chargeClock == 1), true) { vm.set(CHARGE_CLOCK, 1 - prefs.chargeClock) },
                    MenuItem("files", tr("Back up settings")) { saveBackup.launch("cinematic-os-backup.json") },
                    MenuItem("restore", tr("Restore settings")) { loadBackup.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) },
                    MenuItem("language", tr("Language"), if (prefs.english == 0) "Bahasa Melayu" else "English", true) { vm.set(ENGLISH, 1 - prefs.english) },
                    MenuItem("settings", say("Android settings", "Tetapan Android")) { start(Intent(Settings.ACTION_SETTINGS)) },
                    MenuItem("home", tr("Set as launcher")) { start(Intent(Settings.ACTION_HOME_SETTINGS)) })
            }
            val title = when (menu) { "theme" -> tr("Theme"); else -> tr("Settings") }
            // Picking a theme or icon pack closes the whole menu
            if (menu == "icons") IconSettings(shown.sortedByDescending { it.pkg in movies || it.pkg in music }, prefs.icons, IconLook(prefs.iconShape, prefs.iconSize),
                { vm.set(ICONS, it) }, { vm.set(ICON_SHAPE, it) }, { vm.set(ICON_SIZE, it) }) { menu = "" }
            else SettingsMenu(title, items) { menu = "" }
        }
        if (site == null) Dock(shown.filter { it.pkg in prefs.pinned }.ifEmpty { prefs.recent.mapNotNull { p -> shown.find { it.pkg == p } }.take(DOCK_LIMIT) }, shown.count { it.pkg in prefs.pinned } < DOCK_LIMIT, { picker = "dock" }, ::open)
        AnimatedVisibility(connect, enter = windowEnter(vp, perf.level == AnimLevel.LOW), exit = windowExit(vp, perf.level == AnimLevel.LOW)) {
            PanelTheme { ConnectivityHub(connectPage) { connect = false; connectPage = null } }
        }
        AnimatedVisibility(system, enter = windowEnter(vp, perf.level == AnimLevel.LOW), exit = windowExit(vp, perf.level == AnimLevel.LOW)) {
            PanelTheme { SystemCenter(shown) { system = false } }
        }
        if (listOf("notes", "tools", "clip", "pins", "tasks").any { vp.on("$it.on") }) {
            Box(Modifier.align(Alignment.BottomStart).systemBarsPadding().padding(16.dp)) {
                FilledTonalButton({ quickMenu = true }) { LineIcon("more") }
                DropdownMenu(quickMenu, { quickMenu = false }) {
                    listOf("notes" to say("Quick Notes", "Nota Pantas"), "tools" to say("Mini Tools", "Alatan Mini"),
                        "clip" to say("Clipboard", "Papan Klip"), "pins" to say("App Pins", "Aplikasi Disemat"),
                        "tasks" to say("Task Switcher", "Penukar Tugas")).filter { vp.on("${it.first}.on") }.forEach { (key, name) ->
                        DropdownMenuItem({ Text(name) }, { quickMenu = false; show(key) })
                    }
                }
            }
        }
        listOf("notes", "tools", "clip", "pins").forEachIndexed { index, key ->
            androidx.compose.runtime.key(key) {
                // The animation preview may open a window even while its module is off
                AnimatedVisibility(key in windows.split(",") && (vp.on("$key.on") || (key == "tools" && vp.on("motion.on"))),
                    enter = windowEnter(vp, perf.level == AnimLevel.LOW), exit = windowExit(vp, perf.level == AnimLevel.LOW)) {
                    PanelTheme { FloatingWindow(when (key) {
                        "notes" -> say("Quick Notes", "Nota Pantas"); "tools" -> say("Mini Tools", "Alatan Mini")
                        "clip" -> say("Clipboard", "Papan Klip"); else -> say("App Pins", "Aplikasi Disemat")
                    }, index, { hide(key) }) {
                        when (key) {
                            "notes" -> NotesPanel(prefs.notes, vp.color("notes.color", 0xFF7AA2FF)) { vm.update(NOTES, it) }
                            "tools" -> MiniTools()
                            "clip" -> ClipboardPanel(prefs.clips) { vm.update(CLIPS, it) }
                            else -> PinPanel(prefs.pins, apps, { vm.update(PIN_PANEL, it) }) { hide(key); open(it) }
                        }
                    } }
                }
            }
        }
        AnimatedVisibility(switcher && vp.on("tasks.on"), enter = windowEnter(vp, perf.level == AnimLevel.LOW), exit = windowExit(vp, perf.level == AnimLevel.LOW)) {
            BackHandler { switcher = false }
            PanelTheme { TaskSwitcher(prefs.recent.mapNotNull { p -> shown.find { it.pkg == p } }, vp.num("tasks.depth", 50),
                { switcher = false; open(it) },
                { pkg -> vm.update(RECENT) { old -> old.split(",").filter { it != pkg }.joinToString(",") } },
                { vm.update(RECENT) { "" } }, { switcher = false }) }
        }
        AnimatedVisibility(center, enter = windowEnter(vp, perf.level == AnimLevel.LOW), exit = windowExit(vp, perf.level == AnimLevel.LOW)) {
            PanelTheme { VisualCenter(vp, prefs.wall, prefs.city, { value -> vm.update(VP) { value } }, vm::setCity,
                { pickWall.launch(arrayOf("image/*")) }, ::show) { center = false } }
        }
        if (effects) TouchFxLayer(fx, if (perf.particles) fxConfig else fxConfig.copy(particles = false), Modifier.fillMaxSize())
        // Swipe down from the top edge: notifications on the left half, Control Center on the right half
        var pull by remember { mutableFloatStateOf(0f) }
        var pullLeft by remember { mutableStateOf(false) }
        Box(Modifier.align(Alignment.TopCenter).fillMaxWidth().height(24.dp).pointerInput(Unit) {
            detectVerticalDragGestures(onDragStart = { pull = 0f; pullLeft = it.x < size.width / 2 },
                onDragEnd = { if (pull > 60f) { if (pullLeft) alerts = true else controls = true } }) { _, dy -> pull += dy }
        })
        val cc = remember(prefs.cc) { CcLayout.decode(prefs.cc) }
        val calm = cc.quality == GlassQuality.LITE || perf.level == AnimLevel.LOW
        AnimatedVisibility(controls,
            enter = if (calm) fadeIn(tween(100)) else fadeIn(tween(200)) + slideInVertically(spring(Spring.DampingRatioNoBouncy, Spring.StiffnessMedium)) { -it / 6 },
            exit = if (calm) fadeOut(tween(80)) else fadeOut(tween(180)) + slideOutVertically(tween(220)) { -it / 8 }) {
            PanelTheme { ControlCenter(cc, { c -> vm.update(CC) { c.encode() } }, prefs.wall,
                { connectPage = "THEATER"; connect = true }) { controls = false } }
        }
        AnimatedVisibility(alerts,
            enter = if (calm) fadeIn(tween(100)) else fadeIn(tween(200)) + slideInVertically(tween(240)) { -it / 6 },
            exit = if (calm) fadeOut(tween(80)) else fadeOut(tween(180)) + slideOutVertically(tween(220)) { -it / 8 }) {
            PanelTheme { NotificationPanel { alerts = false } }
        }
        AnimatedVisibility(performance, enter = windowEnter(vp, perf.level == AnimLevel.LOW), exit = windowExit(vp, perf.level == AnimLevel.LOW)) {
            PanelTheme { PerformanceScreen(perfConfig, savePerf) { performance = false } }
        }
        Screensaver(prefs.saverMin, prefs.saverStyle, prefs.chargeClock == 1, prefs.wall, { lastTouch }) { lastTouch = System.currentTimeMillis() }
        }
        }
        }
    }

    @Composable
    private fun AddButton(label: String, icon: String = "plus", click: () -> Unit) = FilledTonalButton(click) {
        LineIcon(icon, size = 18.dp)
        Spacer(Modifier.width(8.dp))
        Text(label)
    }

    @OptIn(ExperimentalFoundationApi::class)
    @Composable
    private fun Tile(app: App, prefs: Prefs) {
        var menu by remember { mutableStateOf(false) }
        val flip = remember { Animatable(0f) }
        val scope = rememberCoroutineScope()
        val perf = LocalPerf.current
        Box(Modifier.graphicsLayer {
            rotationY = flip.value * 75f
            scaleX = 1f + flip.value * .35f
            scaleY = 1f + flip.value * .35f
            alpha = 1f - flip.value * .5f
            cameraDistance = 12f * density
        }) {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
                .combinedClickable(onClick = {
                    if (perf.level == AnimLevel.LOW || perf.reducedMotion) open(app)
                    else if (!flip.isRunning) scope.launch { flip.animateTo(1f, tween(220)); open(app); delay(700); flip.snapTo(0f) }
                }, onLongClick = { menu = true })
                .padding(if (prefs.icons == 8) 6.dp else 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.ambient()) { AppIcon(app, if (prefs.icons == 8) app.name else null, 72.dp * LocalIconLook.current.scale) }
                if (LocalIconPack.current != 8) Text(app.name, color = MaterialTheme.colorScheme.onBackground, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            DropdownMenu(menu, { menu = false }) {
                fun act(f: () -> Unit) = { menu = false; f() }
                DropdownMenuItem({ Text(if (app.pkg in prefs.pinned) tr("Unpin from Home") else tr("Pin to Home")) },
                    act { pin(app) })
                DropdownMenuItem({ Text(if (prefs.isGame(app)) tr("Remove from games") else tr("Add to games")) },
                    act { vm.setGame(app.pkg, !prefs.isGame(app)) })
                DropdownMenuItem({ Text(if (app.pkg in prefs.fav) tr("Remove favourite") else tr("Add favourite")) },
                    act { vm.toggle(FAV, app.pkg) })
                DropdownMenuItem({ Text(if (app.pkg in prefs.hidden) tr("Unhide") else tr("Hide")) },
                    act { vm.toggle(HIDDEN, app.pkg) })
                DropdownMenuItem({ Text(tr("App details")) }, act {
                    start(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${app.pkg}")))
                })
            }
        }
    }
}
