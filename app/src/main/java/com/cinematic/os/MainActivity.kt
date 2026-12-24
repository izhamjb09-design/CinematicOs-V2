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
private val movies = setOf("com.netflix.mediaclient", "com.disney.disneyplus", "com.amazon.avod.thirdpartyclient",
    "com.google.android.youtube", "com.vuclip.viu", "com.iqiyi.i18n", "com.huawei.himovie", "com.huawei.himovie.overseas")
private val music = setOf("com.spotify.music", "com.google.android.apps.youtube.music", "com.huawei.music",
    "com.android.mediacenter", "com.apple.android.music", "com.soundcloud.android")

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

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        if (PerfStats.firstFrameMs == null && state == null) window.decorView.post {
            PerfStats.firstFrameMs = android.os.SystemClock.elapsedRealtime() - android.os.Process.getStartElapsedRealtime()
        }
        setContent {
            val prefs by vm.prefs.collectAsState()
            SideEffect { malay = prefs.english == 0 }
            val theme = themes.getOrElse(prefs.theme) { themes[0] }
            MaterialTheme(adapt(theme.scheme().calm(theme.top), Vp(prefs.vp)), AppShapes, AppType) {
                CompositionLocalProvider(LocalIconPack provides prefs.icons, 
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

    @Composable
    private fun Launcher() {
        val apps by vm.apps.collectAsState()
        val prefs by vm.prefs.collectAsState()
        var tab by rememberSaveable { mutableStateOf("Home") }
        var query by rememberSaveable { mutableStateOf("") }
        BackHandler { tab = "Home" }
        var controls by remember { mutableStateOf(false) }
        var system by rememberSaveable { mutableStateOf(false) }
        var connect by rememberSaveable { mutableStateOf(false) }
        var connectPage by remember { mutableStateOf<String?>(null) }
        var moreMenu by remember { mutableStateOf(false) }
        var iconMenu by remember { mutableStateOf(false) }
        var themeMenu by remember { mutableStateOf(false) }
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
        val perf = rememberPerf(perfConfig, !motionAllowed(), connect || system || center || performance || controls)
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
        Column(Modifier.fillMaxSize()
            .systemBarsPadding().padding(horizontal = 32.dp)) {
            Row(Modifier.padding(vertical = 12.dp).horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                tabs.forEach { FilterChip(tab == it, { tab = it }, { Text(tr(it)) }, colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primary, selectedLabelColor = MaterialTheme.colorScheme.onPrimary)) }
                val quiet = MaterialTheme.colorScheme.onBackground.copy(alpha = .78f)
                MaterialTheme(MaterialTheme.colorScheme.copy(primary = quiet), AppShapes, AppType) {
                Box {
                    TextButton({ themeMenu = true }) { Text(tr("Theme")) }
                    DropdownMenu(themeMenu, { themeMenu = false }) {
                        themes.forEachIndexed { i, t ->
                            DropdownMenuItem({ Text(t.name) }, { vm.set(THEME, i); themeMenu = false })
                        }
                    }
                }
                TextButton({ start(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM), listen) }) { Text(tr("Voice")) }
                TextButton({ vm.set(SAVER_MIN, when (prefs.saverMin) { 0 -> 1; 1 -> 2; 2 -> 5; else -> 0 }) }) {
                    Text(if (prefs.saverMin == 0) "Screensaver off" else "Screensaver ${prefs.saverMin} min")
                }
                TextButton({ vm.set(SAVER_STYLE, (prefs.saverStyle + 1) % savers.size) }) { Text(savers[prefs.saverStyle]) }
                TextButton({ vm.set(ENGLISH, 1 - prefs.english) }) { Text(if (prefs.english == 0) "English" else "Bahasa Melayu") }
                TextButton({ center = true }) { Text(say("Visual & Productivity", "Visual & Produktiviti")) }
                TextButton({ fxSettings = true }) { Text(say("Touch", "Sentuhan")) }
                TextButton({ system = true }) { Text(say("System", "Sistem")) }
                TextButton({ connect = true }) { Text(say("Connect", "Sambungan")) }
                TextButton({ performance = true }) { Text(say("Performance", "Prestasi")) }
                FilterChip(perfConfig.mode == PerfMode.LITE, { savePerf(perfConfig.copy(mode = if (perfConfig.mode == PerfMode.LITE) PerfMode.CINEMATIC else PerfMode.LITE, anim = null)) }, { Text("Lite") })
                TextButton({ controls = true }) { Text(tr("Controls")) }
                Box {
                    TextButton({ iconMenu = true }) { Text(tr("Icons")) }
                    DropdownMenu(iconMenu, { iconMenu = false }) {
                        iconPacks.forEachIndexed { i, name ->
                            DropdownMenuItem({ Text(if (i == prefs.icons) "$name (selected)" else name) },
                                { vm.set(ICONS, i); iconMenu = false })
                        }
                    }
                }
                Box {
                    TextButton({ moreMenu = true }) { Text(tr("Ambient and backup")) }
                    DropdownMenu(moreMenu, { moreMenu = false }) {
                        DropdownMenuItem({ Text(if (prefs.chargeClock == 1) "Clock when charging: on" else "Clock when charging: off") },
                            { vm.set(CHARGE_CLOCK, 1 - prefs.chargeClock) })
                        DropdownMenuItem({ Text("Use clock as screensaver") },
                            { vm.set(SAVER_STYLE, savers.indexOf("Clock")); moreMenu = false })
                        DropdownMenuItem({ Text("Back up settings") },
                            { moreMenu = false; saveBackup.launch("cinematic-os-backup.json") })
                        DropdownMenuItem({ Text("Restore settings") },
                            { moreMenu = false; loadBackup.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) })
                    }
                }
                TextButton({ pickWall.launch(arrayOf("image/*")) }) { Text(tr("Wallpaper")) }
                if (prefs.wall.isNotEmpty()) TextButton({ vm.setWall("") }) { Text(tr("Reset wallpaper")) }
                TextButton({ start(Intent(Settings.ACTION_SETTINGS)) }) { Text(tr("Settings")) }
                TextButton({ start(Intent(Settings.ACTION_HOME_SETTINGS)) }) { Text(tr("Set as launcher")) }
                }
            }
            LazyVerticalGrid(GridCells.Adaptive(when (prefs.icons) { 7 -> 140.dp; 8 -> 160.dp; else -> 120.dp }), verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(bottom = 120.dp)) {
                fun heading(text: String) = item(span = { GridItemSpan(maxLineSpan) }) {
                    Text(text, color = MaterialTheme.colorScheme.onBackground, style = MaterialTheme.typography.titleLarge)
                }
                fun section(title: String, list: List<App>, empty: String) {
                    heading(title)
                    if (list.isEmpty()) heading(empty)
                    else items(list, key = { title + it.pkg }) { Tile(it, prefs) }
                }
                when (tab) {
                    "Home" -> {
                        item(span = { GridItemSpan(maxLineSpan) }) { Hero(shown, prefs) }
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf("Wi-Fi" to Settings.ACTION_WIFI_SETTINGS, "Bluetooth" to Settings.ACTION_BLUETOOTH_SETTINGS,
                                    "Sound" to Settings.ACTION_SOUND_SETTINGS, "Display" to Settings.ACTION_DISPLAY_SETTINGS,
                                    "Battery saver" to Settings.ACTION_BATTERY_SAVER_SETTINGS)
                                    .forEach { (name, action) -> OutlinedButton({ start(Intent(action)) }) { Text(name) } }
                            }
                        }
                        item(span = { GridItemSpan(maxLineSpan) }) { WeatherCard(prefs.city, vm::setCity) }
                        section("Favourites", shown.filter { it.pkg in prefs.fav }, "Long-press an app to add a favourite")
                        section("Pinned", shown.filter { it.pkg in prefs.pinned }, "Long-press an app to pin it")
                        section("Recently opened", prefs.recent.mapNotNull { p -> shown.find { it.pkg == p } }, "Nothing opened yet")
                    }
                    "Movies" -> {
                        item(span = { GridItemSpan(maxLineSpan) }) { Watchlist(prefs.watch) { vm.toggle(WATCH, it) } }
                        section("Your streaming apps", shown.filter { it.pkg in movies }, "No supported apps found")
                    }
                    "Music" -> {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            MediaControls(shown.sortedByDescending { it.pkg in music }, prefs.player, vm::setPlayer, ::open)
                        }
                        section("Your music apps", shown.filter { it.pkg in music }, "No supported apps found")
                    }
                    "Gaming" -> {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            GamePosters(shown.filter(prefs::isGame), prefs.gamePosters, { vm.toggle(GPOSTERS, it) }, ::open)
                        }
                        item(span = { GridItemSpan(maxLineSpan) }) { GamePanel() }
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            Button({ start(Intent(Intent.ACTION_VIEW, Uri.parse("appmarket://details?id=com.huawei.appmarket"))) }) {
                                Text("Open AppGallery")
                            }
                        }
                        section("Games", shown.filter(prefs::isGame), "Long-press an app in Apps to add it")
                    }
                    else -> {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(),
                                label = { Text(tr("Search apps")) }, singleLine = true)
                        }
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf("All", "Games", "Video", "Music", "Other").forEach { FilterChip(filter == it, { filter = it }, { Text(it) }) }
                                FilterChip(recentFirst, { recentFirst = !recentFirst }, { Text("Recent first") })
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
        Dock(shown.filter { it.pkg in prefs.pinned }, prefs.side, { vm.set(SIDE, (prefs.side + 1) % 3) }, ::open)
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
        // Swipe down from the top edge opens the Control Center
        var pull by remember { mutableFloatStateOf(0f) }
        Box(Modifier.align(Alignment.TopCenter).fillMaxWidth().height(20.dp).pointerInput(Unit) {
            detectVerticalDragGestures(onDragStart = { pull = 0f }, onDragEnd = { if (pull > 60f) controls = true }) { _, dy -> pull += dy }
        })
        val cc = remember(prefs.cc) { CcLayout.decode(prefs.cc) }
        val calm = cc.quality == GlassQuality.LITE || perf.level == AnimLevel.LOW
        AnimatedVisibility(controls,
            enter = if (calm) fadeIn(tween(100)) else fadeIn(tween(200)) + slideInVertically(spring(Spring.DampingRatioNoBouncy, Spring.StiffnessMedium)) { -it / 6 },
            exit = if (calm) fadeOut(tween(80)) else fadeOut(tween(180)) + slideOutVertically(tween(220)) { -it / 8 }) {
            PanelTheme { ControlCenter(cc, { c -> vm.update(CC) { c.encode() } }, prefs.wall,
                { connectPage = "THEATER"; connect = true }) { controls = false } }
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
    private fun Hero(apps: List<App>, prefs: Prefs) {
        val last = prefs.recent.firstNotNullOfOrNull { p -> apps.find { it.pkg == p } }
        Column(Modifier.fillMaxWidth().height(220.dp).clip(RoundedCornerShape(28.dp))
            .background(Brush.horizontalGradient(listOf(MaterialTheme.colorScheme.primary.copy(alpha = .4f), Color.Transparent)))
            .padding(32.dp), verticalArrangement = Arrangement.Bottom) {
            Text(last?.name ?: "Cinematic OS", color = MaterialTheme.colorScheme.onBackground, style = MaterialTheme.typography.displaySmall)
            if (last != null) Button({ open(last) }) { Text("Open again") }
        }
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
                .padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.ambient()) { AppIcon(app, null, 72.dp) }
                if (LocalIconPack.current != 8) Text(app.name, color = MaterialTheme.colorScheme.onBackground, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            DropdownMenu(menu, { menu = false }) {
                fun act(f: () -> Unit) = { menu = false; f() }
                DropdownMenuItem({ Text(if (app.pkg in prefs.pinned) "Unpin from Home" else "Pin to Home") },
                    act { vm.togglePin(app.pkg) })
                DropdownMenuItem({ Text(if (prefs.isGame(app)) "Remove from games" else "Add to games") },
                    act { vm.setGame(app.pkg, !prefs.isGame(app)) })
                DropdownMenuItem({ Text(if (app.pkg in prefs.fav) "Remove favourite" else "Add favourite") },
                    act { vm.toggle(FAV, app.pkg) })
                DropdownMenuItem({ Text(if (app.pkg in prefs.hidden) "Unhide" else "Hide") },
                    act { vm.toggle(HIDDEN, app.pkg) })
                DropdownMenuItem({ Text("App details") }, act {
                    start(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${app.pkg}")))
                })
            }
        }
    }
}
