package com.cinematic.os

import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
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
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.ui.input.nestedscroll.nestedScroll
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
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*

private val allTabs = listOf("Home", "Movies", "Kids", "Music", "Gaming", "Apps")
private fun Prefs.isVideo(a: App) = a.pkg !in videoRemove && (a.real in movies || a.pkg in videoAdd || serviceOf(a) != null)
private val movies = setOf("com.netflix.mediaclient", "com.disney.disneyplus", "com.amazon.avod.thirdpartyclient",
    "com.google.android.youtube", "com.vuclip.viu", "com.iqiyi.i18n", "com.huawei.himovie", "com.huawei.himovie.overseas") + known.flatMap { it.pkgs }
val music = MUSIC_APPS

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

    private fun report(ok: Boolean, done: String) = SoundEngine.play(if (ok) Fx.SUCCESS else Fx.ERROR).also {
        Toast.makeText(this, if (ok) done else "That file could not be used", Toast.LENGTH_SHORT).show() }

    private val saveBackup = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) lifecycleScope.launch { report(runCatching { writeBackup(uri) }.isSuccess, "Settings saved") }
    }
    private val loadBackup = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) lifecycleScope.launch { report(runCatching { readBackup(uri) }.isSuccess, "Settings restored") }
    }

    /** Full screen. A swipe from the edge shows the system bars for a moment. */
    private fun hideBars() = WindowCompat.getInsetsController(window, window.decorView).run {
        systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (SystemBars.keepsBottom(this@MainActivity)) show(WindowInsetsCompat.Type.navigationBars())
        hide(SystemBars.hidden(this@MainActivity))
    }
    /**
     * Android always lets a swipe from the top edge reveal its bar, and no ordinary app may forbid it. Asking for
     * the bar and hiding it again ends that reveal at once, so this runs while the finger is still moving and once more after it.
     */
    private var edgeTouch = false
    private var edgeStart = 0f
    private var edgeAt = 0L
    private var edgeX = 0f
    private var edgeOpen = false
    /** Sensitivity from the settings; 0 leaves the top edge to the tablet. */
    private var edgeLevel = 2
    private fun guard() = EdgeGuard.attach(edgeLevel, window) { left -> edgeAt = android.os.SystemClock.uptimeMillis(); listOf(0L, 120L, 320L, 700L).forEach(::endRevealIn); edgeSwipe?.invoke(left) }
    private val hideAgain = Runnable { hideBars() }
    private val endReveal = Runnable {
        WindowCompat.getInsetsController(window, window.decorView).show(SystemBars.hidden(this))
        window.decorView.postDelayed(hideAgain, 32)
    }
    private fun endRevealIn(ms: Long) { window.decorView.postDelayed(endReveal, ms) }
    /** Back by a swipe from the left or right edge, for the times the tablet leaves that swipe to the launcher. */
    private val sideBack = SideBack()
    private var backAt = 0L
    private fun sideSwipe(event: android.view.MotionEvent): Boolean {
        val d = resources.displayMetrics.density
        val now = android.os.SystemClock.uptimeMillis()
        val took = sideBack.took
        when (event.actionMasked) {
            android.view.MotionEvent.ACTION_DOWN -> sideBack.down(event.rawX / d, event.rawY / d, window.decorView.width / d, now)
            android.view.MotionEvent.ACTION_POINTER_DOWN -> sideBack.stop()
            android.view.MotionEvent.ACTION_MOVE -> sideBack.move(event.rawX / d, event.rawY / d)
            android.view.MotionEvent.ACTION_UP -> { sideBack.move(event.rawX / d, event.rawY / d); if (sideBack.up(now) && now - backAt > 500) { backAt = now; onBackPressedDispatcher.onBackPressed() } }
            // The tablet has taken the swipe for its own Back
            android.view.MotionEvent.ACTION_CANCEL -> { val far = sideBack.took && sideBack.pull >= 12f; sideBack.stop()
                // Its Back follows at once. When none comes, because it sends none to a launcher, the swipe still counts here
                if (far) window.decorView.postDelayed({ val n = android.os.SystemClock.uptimeMillis(); if (vm.visible && backAt < now && n - backAt > 500) { backAt = n; onBackPressedDispatcher.onBackPressed() } }, 260) }
        }
        if (sideBack.took && !took) android.view.MotionEvent.obtain(event).let { it.action = android.view.MotionEvent.ACTION_CANCEL; super.dispatchTouchEvent(it); it.recycle() }
        return took || sideBack.took
    }
    /** One Back for one swipe, whoever saw it first. */
    override fun dispatchKeyEvent(event: android.view.KeyEvent): Boolean {
        if (event.keyCode == android.view.KeyEvent.KEYCODE_BACK) {
            val now = android.os.SystemClock.uptimeMillis()
            if (sideBack.last > 0 && now - sideBack.last < 400) return true
            // Straight to what is open. Compose would first use the key to leave the field or list that has the focus, once for each one around it
            if (event.action == android.view.KeyEvent.ACTION_UP && !event.isCanceled) { backAt = now; onBackPressedDispatcher.onBackPressed() }
            return true
        }
        return super.dispatchKeyEvent(event)
    }
    override fun dispatchTouchEvent(event: android.view.MotionEvent): Boolean {
        if (event.actionMasked == android.view.MotionEvent.ACTION_DOWN) { backFromApp = 0L; pressedAt = Offset(event.x, event.y) }
        if (pulling == null && sideSwipe(event)) return true
        when (event.actionMasked) {
            android.view.MotionEvent.ACTION_DOWN -> { val d = resources.displayMetrics.density; edgeTouch = edgeLevel > 0 && event.rawY < 40 * d; edgeStart = event.rawY; edgeX = event.rawX; edgeOpen = event.rawY < EdgeRule.band(edgeLevel) * d }
            // A second finger means something else, such as a zoom
            android.view.MotionEvent.ACTION_POINTER_DOWN -> edgeOpen = false
            android.view.MotionEvent.ACTION_MOVE -> {
                // Opened here, while the finger moves: Android may cancel the gesture once its own bar is involved
                val d = resources.displayMetrics.density
                if (edgeOpen) EdgeRule.side(edgeLevel, edgeX / d, edgeStart / d, (event.rawX - edgeX) / d, (event.rawY - edgeStart) / d, window.decorView.width / d, event.pointerCount, EdgeRule.start(edgeLevel))?.let { side -> edgeOpen = false
                    if (mayPull?.invoke(side) == true) { pulling = side; pullAt = edgeStart + EdgeRule.start(edgeLevel) * d; pullSpeed = android.view.VelocityTracker.obtain().also { it.addMovement(event) }; panels?.begin(side); panels?.drag((event.rawY - pullAt) / d); pullAt = event.rawY
                        android.view.MotionEvent.obtain(event).let { it.action = android.view.MotionEvent.ACTION_CANCEL; super.dispatchTouchEvent(it); it.recycle() } } }
                if (edgeTouch && event.rawY - edgeStart > 16 * resources.displayMetrics.density) {
                edgeTouch = false
                edgeAt = android.os.SystemClock.uptimeMillis()
                EdgeGuard.cover()
                listOf(0L, 120L, 320L, 700L).forEach(::endRevealIn)
                }
            }
        }
        if (follow(event)) return true
        return super.dispatchTouchEvent(event)
    }
    private var edgeSwipe: ((Boolean) -> Unit)? = null
    /** The panel that hangs on the finger since it came in from the top edge. */
    private var panels: Sheet? = null
    private var mayPull: ((Side) -> Boolean)? = null
    private var pulling: Side? = null
    private var pullAt = 0f
    private var pullSpeed: android.view.VelocityTracker? = null
    private fun follow(event: android.view.MotionEvent): Boolean { val side = pulling ?: return false; val d = resources.displayMetrics.density
        when (event.actionMasked) {
            android.view.MotionEvent.ACTION_MOVE -> { pullSpeed?.addMovement(event); panels?.drag((event.rawY - pullAt) / d); pullAt = event.rawY }
            android.view.MotionEvent.ACTION_UP -> { panels?.drag((event.rawY - pullAt) / d); pullSpeed?.run { addMovement(event); computeCurrentVelocity(1000); panels?.let(yVelocity / d); recycle() }; pullSpeed = null; pulling = null }
            // The tablet's own bar took the finger away: the panel opens as it would have
            android.view.MotionEvent.ACTION_CANCEL -> { pullSpeed?.recycle(); pullSpeed = null; pulling = null; panels?.show(side) }
        }
        return true }
    /** Closes the tablet's own notification panel if it opened from the launcher's top edge. Android 12 and later refuse this. */
    @Suppress("DEPRECATION")
    private fun closeSystemPanel() {
        if (android.os.Build.VERSION.SDK_INT <= 30) runCatching { sendBroadcast(Intent(Intent.ACTION_CLOSE_SYSTEM_DIALOGS)) }
    }
    override fun onWindowFocusChanged(focused: Boolean) {
        super.onWindowFocusChanged(focused)
        // Seen even while the bar is hidden
        androidx.core.view.ViewCompat.getRootWindowInsets(window.decorView)?.getInsetsIgnoringVisibility(WindowInsetsCompat.Type.navigationBars())?.let { SystemBars.bar = maxOf(it.bottom, it.left, it.right) / resources.displayMetrics.density }
        if (focused) hideBars()
        else if (android.os.SystemClock.uptimeMillis() - edgeAt < 2500) closeSystemPanel()
    }

    private fun isHome() = runCatching { packageManager.resolveActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), android.content.pm.PackageManager.MATCH_DEFAULT_ONLY)!!.activityInfo.packageName == packageName }.getOrDefault(false)

    /** The screen turns without being built again, so videos, lyrics and open pages go on. */
    private var lastMode = 0
    override fun onConfigurationChanged(config: android.content.res.Configuration) {
        super.onConfigurationChanged(config)
        // Night mode, also switched on by the battery saver, no longer builds the launcher anew, so an open panel stays open. Icons are read again.
        if (lastMode != config.uiMode) { lastMode = config.uiMode; vm.refresh() }
        hideBars(); listOf(400L, 1200L, 3000L).forEach { window.decorView.postDelayed(hideAgain, it) }
    }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        // Opened by its icon while it is also the tablet's Home app: Android would keep two launchers. The one behind the Home key goes on alone.
        if (state == null && !intent.hasCategory(Intent.CATEGORY_HOME) && isHome()) {
            finish(); overridePendingTransition(0, 0)
            startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).setPackage(packageName).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)); return
        }
        CinematicPerformanceEngine.start(this)
        CinematicPerformanceEngine.holder("icons") { if (it > 0) vm.trim() }
        lastMode = resources.configuration.uiMode
        WindowCompat.setDecorFitsSystemWindows(window, false)
        // The page also uses the strip beside the camera, where the bar with the clock lies
        window.attributes = window.attributes.apply { layoutInDisplayCutoutMode = android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES }
        // The gesture line lies on the launcher's own picture
        @Suppress("DEPRECATION") run { window.navigationBarColor = android.graphics.Color.TRANSPARENT; window.statusBarColor = android.graphics.Color.TRANSPARENT }
        // The bar at the top is asked for and hidden again when it is pulled; without this the window would paint it black for that moment
        window.isNavigationBarContrastEnforced = false; window.isStatusBarContrastEnforced = false
        hideBars()
        // Android 10 drops the request by itself, for one when the screen turns. It reports that here, so it is asked again.
        @Suppress("DEPRECATION")
        if (android.os.Build.VERSION.SDK_INT < 30) window.decorView.setOnSystemUiVisibilityChangeListener { seen ->
            val wanted = android.view.View.SYSTEM_UI_FLAG_FULLSCREEN or if (SystemBars.keepsBottom(this)) 0 else android.view.View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
            if (seen and wanted != wanted) window.decorView.postDelayed(hideAgain, 250)
        }
        if (PerfStats.firstFrameMs == null && state == null) window.decorView.post {
            PerfStats.firstFrameMs = android.os.SystemClock.elapsedRealtime() - android.os.Process.getStartElapsedRealtime()
        }
        SoundEngine.start(this); ClimateLink.start(this); AcClock.start(this); Helpers.start(this); Opening.start(this)
        val open = getSystemService(android.app.KeyguardManager::class.java)
        // Without a PIN the greeting needs no swipe on the tablet's lock first
        val moves = window.attributes.windowAnimations
        Opening.over = { on -> if (!on) { window.setWindowAnimations(R.style.Still); calmed = moves }; setShowWhenLocked(on && !open.isDeviceSecure); if (on && !vm.visible && Opening.lock == null) veil(0f) }; Opening.woke = { if (vm.visible) greet() }
        if (Opening.act == Act.READY) setShowWhenLocked(!open.isDeviceSecure)
        // The first picture is drawn when the saved choices are known, so no other theme flashes up before it
        val made = android.os.SystemClock.uptimeMillis(); val root = window.decorView
        root.viewTreeObserver.addOnPreDrawListener(object : android.view.ViewTreeObserver.OnPreDrawListener { override fun onPreDraw(): Boolean { val go = vm.prefs.value !== Prefs.FIRST || android.os.SystemClock.uptimeMillis() - made > 1500; if (go) root.viewTreeObserver.removeOnPreDrawListener(this) else root.postInvalidateDelayed(16); return go } })
        setContent(window.decorView.speedRecomposer(this)) {
            val prefs by vm.prefs.collectAsState(); if (prefs === Prefs.FIRST) return@setContent
            SideEffect { malay = prefs.english == 0; SoundEngine.use(prefs.sound) }
            // A new theme or wallpaper waits a moment, until a picture of the old one lies on top; that one then opens from the finger
            val want = prefs.glass to prefs.theme; var worn by remember { mutableStateOf<Pair<String, Int>?>(null) }; var spread by remember { mutableStateOf<Spread?>(null) }
            fun looks(p: Pair<String, Int>) = GlassLook.decode(p.first).let { l -> listOf(l.shade, l.wall, l.home, l.kind, l.style, l.scheme, l.skin, l.skins, p.second) }
            val calmLook = SysConfig.decode(prefs.sys).motion.let { it == Moving.OFF || it == Moving.REDUCED }
            val plain = worn == null || worn == want || calmLook || looks(want) == looks(worn!!); val dress = if (plain) want else worn!!
            if (plain) SideEffect { if (prefs !== Prefs.FIRST) worn = want } else LaunchedEffect(want) { shot(this@MainActivity, .6f) { b -> if (b != null && vm.visible) spread = Spread(b, if (pressedAt == Offset.Zero) Offset(window.decorView.width / 2f, window.decorView.height / 2f) else pressedAt); worn = want }; delay(400); worn = want }
            val theme = themes.getOrElse(dress.second) { themes[0] }
            val sys = remember(prefs.sys) { SysConfig.decode(prefs.sys) }
            SideEffect { MediaListener.keepPast = sys.past; if (SystemBars.choice != sys.foot) { SystemBars.choice = sys.foot; hideBars() }; if (edgeLevel != sys.edge) { edgeLevel = sys.edge; if (vm.visible) guard() }; if (prefs !== Prefs.FIRST) EdgeGuard.away(sys.away, sys.edge) }
            // A bedroom that was chosen follows the hour; any other wallpaper stays
            val bedNow by produceState(if (Helpers.now.room) java.time.LocalTime.now().let { roomAt(it.hour * 60 + it.minute) } else "", Helpers.now.room) { while (Helpers.now.room) { val n = java.time.LocalTime.now(); val m = n.hour * 60 + n.minute; value = roomAt(m); delay(roomLeft(m) * 60_000L - n.second * 1000L + 500) }; value = "" }
            val turn = Kits.of(prefs.kits, GlassLook.decode(dress.first).skin).turn; val hourNow by produceState(java.time.LocalDateTime.now(), turn) { while (turn in 1..2) { value = java.time.LocalDateTime.now(); delay(60_000L * (60 - value.minute)) } }
            val look = remember(dress.first, bedNow, turn, hourNow, Turns.opened) { GlassLook.decode(dress.first).worn().let { if (bedNow.isNotEmpty() && isRoom(it.home)) it.copy(homeNow = bedNow) else it }.let { l -> if (turn == 0 || l.wall.startsWith("own:")) l else l.copy(wall = turned((if (l.wall.startsWith("hill_")) HILL_PAPERS else papersOf(l.skin)).map { it.id }, l.wall, turn, hourNow.toLocalDate().toEpochDay(), hourNow.hour, Turns.opened)) } }
            val skin = look.skin; remember(skin, prefs.kits) { CinematicThemeEngine.wear(this@MainActivity, skin); CinematicThemeEngine.paint(Kits.of(prefs.kits, skin, prefs.normal)); skin }; LaunchedEffect(skin) { SoundEngine.wear(skin.ordinal) }; LaunchedEffect(skin, prefs === Prefs.FIRST) { if (prefs !== Prefs.FIRST) vm.dress(skin) }
            SoundEach(dress.second to look.skin, Fx.THEME); SoundEach(listOf(look.wall, look.home, prefs.wall), Fx.WALLPAPER); remember(skin, sys.radius) { Radius.part = sys.radius / 100f * CinematicThemeEngine.round; skin }
            val hour by produceState(java.time.LocalTime.now().hour, look.shade) { while (look.shade == Shade.TIME) { value = java.time.LocalTime.now().hour; delay(60_000) } }
            val bright = look.light(theme.light, hour, !androidx.compose.foundation.isSystemInDarkTheme())
            SideEffect { SpeedScale.scaleFactor = 100f / look.speed }
            val colours = if (skin != Skin.ORIGINAL) CinematicThemeEngine.scheme(skin, bright) else adapt(theme.shaded(bright), Vp(prefs.vp)).let { if (look.classic) it.classic(SCHEMES[look.scheme], bright) else it }.let { val own = if (look.accent != 0) Color(look.accent) else if (sys.accent > 0) Color(ACCENTS[sys.accent - 1]) else return@let it; val main = if (bright && own.luminance() > .35f) androidx.compose.ui.graphics.lerp(own, Color.Black, .45f) else own; it.copy(primary = main, onPrimary = if (main.luminance() > .3f) Color(0xFF0C1018) else Color.White) }
            val density = LocalDensity.current; SideEffect { MotionEngine.fit(density.density) }
            val mods = remember(prefs.mods) { ModConfig.decode(prefs.mods) }
            val lockOn = remember(prefs.lock) { LockConfig.decode(prefs.lock).on }
            LaunchedEffect(prefs === Prefs.FIRST, lockOn) { if (prefs !== Prefs.FIRST) { Climate.load(prefs.air); LockGate.follow(this@MainActivity, lockOn) } }
            MaterialTheme(colours, AppShapes, AppType) {
                CompositionLocalProvider(LocalLook provides look, LocalSys provides sys, LocalMods provides mods, LocalDensity provides androidx.compose.ui.unit.Density(density.density * sys.zoom / 100f * phoneSize(), density.fontScale * look.words / 100f), LocalIconPack provides prefs.icons, LocalSongWall provides prefs.songWall, LocalIconLook provides IconLook(prefs.iconRound, prefs.iconSize, prefs.cardForm, prefs.cardName),
                    LocalThemeTop provides if (skin != Skin.ORIGINAL) CinematicThemeEngine.ground(skin, bright) else if (Vp(prefs.vp).on("color.on")) Color(Vp(prefs.vp).color("color.b", 0xFF3B2A6B)) else theme.ground(bright)) {
                Surface(color = Color.Transparent, contentColor = MaterialTheme.colorScheme.onBackground) { OpeningClock(calmLook); OpeningScene(); Box(Modifier.openingHome()) { Launcher() }; OpeningOver(remember(prefs.lock) { LockConfig.decode(prefs.lock) }, prefs.city); SpreadLayer(spread) { spread = null } }
                }
            }
        }
    }

    // On a return the app list is only read again when Android reports that an app was added, updated or removed
    override fun onResume() { super.onResume(); SoundEngine.back(); if (goneAt > 0L) Diving.back++; if (leaving && goneAt > 0L) SoundEngine.play(Fx.APP_CLOSE); lastTouch = System.currentTimeMillis(); vm.visible = true; ClimateLink.back(); vm.refreshIfChanged(); if (goneAt > 0L && leaving) Depth.back++; PerfStats.watch(window); KidsSeen.back(this) { vm.visible }
        android.os.SystemClock.uptimeMillis().let { if (elsewhere(it)) backFromApp = it }; goneAt = 0L; leaving = false; guard(); greet(); if (calmed != 0) window.decorView.postDelayed({ if (calmed != 0 && !getSystemService(android.app.KeyguardManager::class.java).isKeyguardLocked) { window.setWindowAnimations(calmed); calmed = 0 } }, 1800) }
    /** The movement of the window as it was before the screen went dark. Until Home is back, its window comes without one. */
    private var calmed = 0
    /** The opening or the greeting, at once. The tablet's own lock is asked to go; Android shows its PIN when there is one. */
    private fun greet() { Opening.back(this); val lock = getSystemService(android.app.KeyguardManager::class.java); if (Opening.act != Act.NONE && lock.isKeyguardLocked && !lock.isDeviceSecure) lock.requestDismissKeyguard(this, null) }
    @Deprecated("Every way of opening something from this screen ends here") override fun startActivityForResult(intent: Intent, code: Int, options: Bundle?) { leave(); @Suppress("DEPRECATION") super.startActivityForResult(intent, code, options) }
    override fun onPause() { if (!leaving && !getSystemService(android.app.KeyguardManager::class.java).isDeviceSecure) shot(this, .5f) { LockGate.behind = it; LockGate.behindAt = android.os.SystemClock.elapsedRealtime() } else LockGate.behind = null; vm.visible = false; goneAt = android.os.SystemClock.uptimeMillis(); EdgeGuard.detach(); PerfStats.unwatch(window); super.onPause() }
    /** When the launcher last stopped being in front; 0 while it is. */
    private var goneAt = 0L
    /** Something was opened from here. */
    private var leaving = false
    private fun leave() { leaving = true; window.decorView.postDelayed({ if (goneAt == 0L) leaving = false }, 3000) }
    /**
     * Whether the person was somewhere else. A swipe up on the launcher itself may also cover it for a moment, with the tablet's own animation;
     * that is short and nothing was opened, so it does not count.
     */
    private fun elsewhere(now: Long) = leaving || goneAt > 0 && now - goneAt > 1500
    /** When the launcher came back from another app. The press that brought it back may arrive after that, on a busy tablet even seconds later. A touch ends the waiting. */
    private var backFromApp = 0L
    /**
     * The Home key or gesture. From another app, or with the settings or a panel open, it leads back to the tab that was used before; with nothing open
     * it leads to the Home tab. Android sends it here because this is the launcher.
     */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent); if (intent.action == Over.PAGE) { intent.getStringExtra("page")?.takeIf { p -> p in FAMILIES.flatMap { it.pages } || parentPage(p) != null }?.let { Over.want = it }; lastTouch = System.currentTimeMillis(); backFromApp = 0L; return }
        if (intent.action == Recents.SHOW || Recents.asked > 0 && android.os.SystemClock.uptimeMillis() - Recents.asked < 2500) { Recents.asked = 0L; lastTouch = System.currentTimeMillis(); backFromApp = 0L; if (Opening.act == Act.NONE) vm.asks.intValue++; EdgeGuard.listed(260); return }
        if (intent.action == Intent.ACTION_MAIN && intent.hasCategory(Intent.CATEGORY_HOME)) { Recents.home = android.os.SystemClock.uptimeMillis(); EdgeGuard.listed(0); lastTouch = System.currentTimeMillis(); 
            val now = android.os.SystemClock.uptimeMillis()
            vm.homeFrom = elsewhere(now) || backFromApp > 0 && now - backFromApp < 4000
            backFromApp = 0L; if (Opening.act != Act.NONE && Opening.act != Act.READY && Opening.act != Act.HOLD) Opening.leave(this)
            vm.homes.intValue++ }
    }
    /** The window still holds the picture from before the screen went dark. It stays unseen until the greeting has been drawn in its place. */
    private fun veil(part: Float) { if (window.attributes.alpha != part) window.attributes = window.attributes.apply { alpha = part } }
    private fun unveil(left: Int) { if (left == 0) veil(1f) else window.decorView.postOnAnimation { unveil(left - 1) } }
    override fun onStart() { super.onStart(); Opening.back(this); if (window.attributes.alpha < 1f) { unveil(3); window.decorView.postDelayed({ veil(1f) }, 400) }; Over.home = true; if (Turns.slept) { Turns.slept = false; Turns.opened++ }; EdgeGuard.isle(); CinematicPerformanceEngine.open(); VirtualAppBridge.uncovered(this) }
    override fun onStop() { if (!getSystemService(android.os.PowerManager::class.java).isInteractive) Turns.slept = true; Over.home = false; CinematicPerformanceEngine.close(); EdgeGuard.isle(); VirtualAppBridge.covered(this); super.onStop() }

    private fun start(intent: Intent?, launcher: ActivityResultLauncher<Intent>? = null) =
        runCatching { if (launcher == null) startActivity(intent!!) else launcher.launch(intent!!) }
        .onFailure { SoundEngine.play(Fx.ERROR); Toast.makeText(this, "This can't be opened on this device", Toast.LENGTH_SHORT).show() }

    private fun removable(pkg: String) = runCatching { packageManager.getApplicationInfo(pkg, 0).flags and (android.content.pm.ApplicationInfo.FLAG_SYSTEM or android.content.pm.ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0 }.getOrDefault(false)
    /** Where the finger went down last, in pixels of the window. */
    private var pressedAt = Offset.Zero
    private var asking: App? = null
    private val confirm = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r -> val a = asking; asking = null; if (a != null && r.resultCode == RESULT_OK) go(a) }
    /** A locked app opens only after Android confirmed the person. */
    private fun open(app: App) {
        if (app.pkg !in Helpers.now.locked) return go(app)
        val ask = lockQuestion(this, app.name); if (ask == null) { Toast.makeText(this, say("Set a screen lock on the tablet first", "Tetapkan kunci skrin tablet dahulu"), Toast.LENGTH_LONG).show(); return }
        asking = app; start(ask, confirm)
    }
    private fun go(app: App) {
        val look = GlassLook.decode(vm.prefs.value.glass)
        if (Diving.now != null) return; SoundEngine.play(Fx.APP_OPEN); if (app.pkg.startsWith(OWN_ENTRY)) { launch(app); return }
        if (!look.open || still || !vm.visible) { launch(app); return }
        val p = vm.prefs.value; val sort = sortOf(app.real, app.name, p.isGame(app), p.isVideo(app)); val w = window.decorView
        Diving.now = Dive(app, if (pressedAt == Offset.Zero) Offset(w.width / 2f, w.height / 2f) else pressedAt, loads(look.load, sort, app.inner.isNotEmpty()), sort, EdgeGuard.ready) { launch(app) }; EdgeGuard.dive()
    }
    private fun launch(app: App): Boolean {
        if (app.pkg.startsWith(OWN_ENTRY)) { val e = entriesOf(vm.prefs.value.entries).find { it.key == app.pkg } ?: return false; val ok = Entries.open(this, e, vm.apps.value) { a -> VirtualAppBridge.open(this, a.pkg, a.name) }; if (ok) leave() else { SoundEngine.play(Fx.ERROR); Toast.makeText(this, say("This could not be opened", "Ini tidak dapat dibuka"), Toast.LENGTH_SHORT).show() }; return ok }
        // The app starts first; the list of recent apps is saved once its window is up
        val ok = VirtualAppBridge.open(this, app.pkg, app.name); if (ok) { leave(); window.decorView.postDelayed({ vm.opened(app.pkg); Helpers.opened(this, app.pkg) }, 700) }; return ok
    }

    private fun pin(app: App) {
        val pinned = vm.prefs.value.pinned
        if (app.pkg !in pinned && pinned.count { p -> vm.apps.value.any { it.pkg == p } } >= DOCK_LIMIT)
            { SoundEngine.play(Fx.ERROR); Toast.makeText(this, say("The dock holds $DOCK_LIMIT apps. Remove one first.", "Dok hanya muat $DOCK_LIMIT aplikasi. Buang satu dahulu."), Toast.LENGTH_SHORT).show() }
        else { if (app.pkg !in pinned) SoundEngine.play(Fx.PIN); vm.togglePin(app.pkg) }
    }

    @Composable
    private fun Launcher() {
        val apps by vm.apps.collectAsState()
        val prefs by vm.prefs.collectAsState()
        // The Normal Home belongs to the iOS theme. It is the page the Home key leads to; the Cinematic Home then opens from its dock
        val normal = prefs.normal.on && LocalLook.current.skin in NORMAL_SKINS; val root = if (normal) "Normal" else "Home"
        remember(normal) { if (normal) vm.tab.value = "Normal" else if (vm.tab.value == "Normal") vm.tab.value = "Home"; 0 }
        var tab by vm.tab
        SideEffect { Opening.plain(this, normal) }
        BackHandler { tab = root }
        val sheetWork = rememberCoroutineScope(); val sheet = remember { Sheet(sheetWork) }; SideEffect { panels = sheet }
        val controlFlag = remember(sheet) { SheetFlag(sheet, Side.RIGHT) }; val alertFlag = remember(sheet) { SheetFlag(sheet, Side.LEFT) }
        var controls by controlFlag
        var alerts by alertFlag
        var system by rememberSaveable { mutableStateOf(false) }
        var connect by rememberSaveable { mutableStateOf(false) }
        var connectPage by remember { mutableStateOf<String?>(null) }
        // Which list the app picker is changing, "" when it is closed
        var picker by rememberSaveable { mutableStateOf("") }
        // "" closed, otherwise the page of the settings panel
        var menu by rememberSaveable { mutableStateOf("") }
        // Where the settings were opened: going back from there closes them
        var menuFirst by rememberSaveable { mutableStateOf("main") }
        val onNormal = tab == "Normal"
        val dressNow = LocalLook.current.skin; val kit = remember(prefs.kits, prefs.normalText, dressNow) { Kits.of(prefs.kits, dressNow, prefs.normal) }; val kitWidgets = kit.widgets ?: prefs.normalWidgets
        val widgets = remember(prefs.widgets, kitWidgets, kit.widgets, onNormal, dressNow) { if (!onNormal) decodeWidgets(prefs.widgets) else if (kit.widgets == "-" || kitWidgets.isEmpty() && dressNow == Skin.ONEUI) emptyList() else if (kitWidgets.isEmpty()) listOf(designed("analog", "glass"), designed("ring", "glass"), designed("player", "glass")) else decodeWidgets(kitWidgets) }
        val saveWidgets = { list: List<HomeWidget> -> if (onNormal) vm.update(KITS) { Kits.put(it, dressNow, kit.copy(widgets = if (list.isEmpty()) "-" else encodeWidgets(list))) } else vm.update(WIDGETS) { encodeWidgets(list) }; Unit }
        var widget by remember { mutableIntStateOf(-1) }
        // Look of the widget gallery, "" when it is closed
        var gallery by remember { mutableStateOf("") }
        val eq = remember(prefs.eq) { EqConfig.decode(prefs.eq) }
        LaunchedEffect(eq) { kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { EqEngine.apply(this@MainActivity, eq) } }
        LaunchedEffect(tab) { widget = -1; vm.keepTab() }
        val cc = remember(prefs.cc) { CcLayout.decode(prefs.cc) }
        // The picture behind the glass is taken just before the panel opens
        var screen by remember { mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null) }
        var timerOpen by remember { mutableStateOf(false) }
        val sys = LocalSys.current
        val mods = LocalMods.current
        // The lock screen in its editor
        var studio by rememberSaveable { mutableStateOf(false) }
        // What battery, memory and profile leave of the blur
        val allowed = CinematicPerformanceEngine.run { resolvePerf(config, signs, step) }
        SideEffect { CinematicPerformanceEngine.holder("panels") { if (sheet.side == null) screen = null } }
        val softNow = remember { mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null) }
        /** Where no blurred wallpaper is known, as over a film, a small picture of the page is taken for the glass. */
        fun shoot() { if (softNow.value == null) blurredScreen(this@MainActivity, if (allowed.glass) cc.quality else GlassQuality.LITE, minOf(sys.blur, allowed.blur)) { screen = it } }
        fun openPanel(side: Side, wait: Long = 0) { window.decorView.postDelayed({ if (sheet.side == null) shoot(); timerOpen = false; sheet.show(side) }, wait) }
        fun openControls(wait: Long = 0) = openPanel(Side.RIGHT, wait)
        fun openAlerts() = openPanel(Side.LEFT)
        fun openSettings(page: String) {
            if (menu.isNotEmpty()) { menu = page; return }
            if (controls || alerts) { controls = false; alerts = false; menuFirst = page; menu = page; return }
            menuFirst = page; menu = page
        }
        val swiped by rememberUpdatedState { left: Boolean -> if (pulling != null) Unit else if (left) openAlerts() else openControls() }
        val pulled by rememberUpdatedState { _: Side -> if (studio) false else { if (sheet.side == null) shoot(); timerOpen = false; true } }
        DisposableEffect(Unit) { edgeSwipe = { swiped(it) }; mayPull = { pulled(it) }; onDispose { edgeSwipe = null; mayPull = null } }
        LaunchedEffect(Over.want) { val w = Over.want ?: return@LaunchedEffect; Over.want = null; when (w) { "theater" -> { connectPage = "THEATER"; connect = true }; "hub" -> connect = true; "timer" -> timerOpen = true; "search" -> picker = "search"; "controls" -> openControls(350); else -> openSettings(w) } }
        val openPanelNow by rememberUpdatedState(::openSettings)
        val openPanel = remember { { page: String -> openPanelNow(page) } }
        val mine = remember(apps, prefs.entries) { if (prefs.entries.isEmpty()) emptyList() else { val by = apps.associateBy { it.pkg }; entriesOf(prefs.entries).mapNotNull { Entries.asApp(it, by) } } }; val shown = remember(apps, mine, prefs.hidden) { (apps + mine).filter { it.pkg !in prefs.hidden } }
        // YouTube opens in the app chosen for it. The address waits here while the person chooses.
        var tubeUrl by remember { mutableStateOf<String?>(null) }
        val tubeApp = apps.find { it.pkg == prefs.youtube }
        val tube = Tube(tubeApp?.name, { url -> if (tubeApp != null) openTube(this@MainActivity, tubeApp, url) else { tubeUrl = url; menu = ""; picker = "tube" } }, { tubeUrl = null; menu = ""; picker = "tube" })
        val openFilm = { app: App -> if (app.pkg == "com.google.android.youtube" && tubeApp != null) openTube(this@MainActivity, tubeApp, "") else open(app) }
        val tabs = if (prefs.kids == 1) allTabs else allTabs - "Kids"
        // The Kids tab shows a preview of YouTube Kids. A parent may choose that a press opens the app at once.
        val kidsApp = remember(apps, prefs.kidsApp, VirtualAppBridge.off) { findKids(apps, prefs.kidsApp) }
        val slide = remember { Animatable(0f) }
        val slides = rememberCoroutineScope()
        // The new page comes in from the side its tab lies on
        val calm = LocalMoves.current.let { it.still || !it.travels }; SideEffect { sheet.calm = calm }
        val pass = remember { Animatable(1f) }; var side by remember { mutableFloatStateOf(1f) }
        fun enter(from: String, to: String) { if (calm || from == to) return; side = if (tabs.indexOf(to) > tabs.indexOf(from)) 1f else -1f; slides.launch { slide.snapTo(0f); pass.snapTo(0f); pass.animateTo(1f, spring(.92f, 210f)) } }
        val goTo: (String) -> Unit = { name -> enter(tab, name); tab = name; if (name == "Kids" && prefs.kidsDirect == 1 && kidsApp != null) open(kidsApp) }
        LaunchedEffect(tabs) { if (tab !in tabs && tab != "Normal") tab = "Home" }
        LaunchedEffect(spoken) {
            if (spoken.isEmpty()) return@LaunchedEffect
            val words = spoken.trim()
            val page = tabs.find { it.equals(words.removePrefix("open ").removePrefix("Open "), true) }
            val app = shown.find { words.equals("open ${it.name}", true) || words.equals(it.name, true) }
            if (page != null) goTo(page) else if (app != null) open(app)
            else Toast.makeText(this@MainActivity, "No match for \"$words\"", Toast.LENGTH_SHORT).show()
            spoken = ""
        }
        val look = LocalLook.current
        val fx = remember { TouchFx() }
        val fxConfig = remember(prefs.touch) { FxConfig.decode(prefs.touch) }
        // Off while the keyboard is up, so typing in a field stays private and calm
        val typing = WindowInsets.ime.getBottom(LocalDensity.current) > 0
        var fxSettings by remember { mutableStateOf(false) }
        val vp = remember(prefs.vp) { Vp(prefs.vp) }
        var center by rememberSaveable { mutableStateOf(false) }
        val perfConfig = remember(prefs.perf) { PerfConfig.decode(prefs.perf) }
        // A full-screen panel hides the scenery, so it stops moving underneath
        var switcher by rememberSaveable { mutableStateOf(false) }
        val perf = rememberPerf(perfConfig, prefs !== Prefs.FIRST, !motionAllowed(), controls || connect || system || center || alerts || gallery.isNotEmpty() || menu.isNotEmpty() || SongNow.full || studio || switcher || Opening.act != Act.NONE)
        val effects = fxConfig.on && perf.touchEffects && !typing
        // Names of the open floating windows, comma separated
        var windows by rememberSaveable { mutableStateOf("") }
        var quickMenu by remember { mutableStateOf(false) }
        var touchAt by remember { mutableStateOf(Offset.Zero) }
        fun show(key: String) {
            center = false
            if (key == "tasks") switcher = true
            else if (key !in windows.split(",")) windows = "$windows,$key"
        }
        LaunchedEffect(sys.recents) { Recents.take(this@MainActivity, sys.recents) }
        SoundOn(controls, Fx.CONTROL_OPEN, Fx.CONTROL_CLOSE); SoundOn(alerts, Fx.NOTES_OPEN, Fx.NOTES_CLOSE); SoundOn(switcher, Fx.RECENT_OPEN, Fx.RECENT_CLOSE); SoundOn(picker == "search", Fx.DRAWER_OPEN, Fx.DRAWER_CLOSE); SoundOn(gallery.isNotEmpty(), Fx.DIALOG_OPEN, Fx.DIALOG_CLOSE)
        SoundEach(menu, Fx.NAV); SoundEach(tab, Fx.PAGE)
        // Waves only where a wallpaper of the pages lies behind, and never with reduced motion, in battery saver or on a weak tablet
        val perfNow = LocalPerf.current; val movesNow = LocalMoves.current; val wavy = (tab == "Normal" || tab == "Apps" || tab == "Gaming") && !perfNow.reducedMotion && !movesNow.still && movesNow.travels && perfNow.level != AnimLevel.LOW && !still
        SideEffect { Ripples.level = if (wavy) (if (kit.ripple < 0) rippleOf(dressNow) else kit.ripple) / 100f else 0f }
        val pieces = widgets.size to onNormal; val hadPieces = remember { arrayOf(pieces) }; LaunchedEffect(pieces) { val w = hadPieces[0]; hadPieces[0] = pieces; if (w.second == pieces.second && pieces.first > w.first) SoundEngine.play(Fx.PLACE) }
        val asks = vm.asks.intValue; var answered by remember { mutableIntStateOf(0) }
        LaunchedEffect(asks, Opening.act) { if (Opening.act != Act.NONE) return@LaunchedEffect; val early = android.os.SystemClock.uptimeMillis() - Recents.asked < 6000 && Recents.asked > 0; if (asks == answered && !early) return@LaunchedEffect; answered = asks; Recents.asked = 0L
            studio = false; menu = ""; picker = ""; gallery = ""; widget = -1; connect = false; connectPage = null; system = false; center = false; windows = ""; quickMenu = false; fxSettings = false; timerOpen = false; SongNow.full = false; if (sheet.side != null) sheet.shut(); switcher = true }
        val homes = vm.homes.intValue
        var homeSeen by remember { mutableIntStateOf(homes) }
        LaunchedEffect(homes) {
            if (homes == homeSeen) return@LaunchedEffect
            homeSeen = homes
            val open = vm.homeFrom || controls || alerts || menu.isNotEmpty() || picker.isNotEmpty() || gallery.isNotEmpty() || widget >= 0 || connect || system || center || switcher || windows.any { it != ',' } || quickMenu || fxSettings || timerOpen || SongNow.full || studio || Zane.awake; Zane.sleep()
            studio = false; controls = false; alerts = false; menu = ""; picker = ""; gallery = ""; widget = -1; connect = false; connectPage = null; system = false; center = false
            switcher = false; windows = ""; quickMenu = false; fxSettings = false; timerOpen = false; SongNow.full = false
            slide.snapTo(0f); if (!open) tab = root
        }
        val zaneText by remember { store.data.map { it[ZANE].orEmpty() }.distinctUntilChanged() }.collectAsState(""); val zaneMind = remember(zaneText) { ZaneMind.decode(zaneText) }; val zaneKeep: ((ZaneMind) -> ZaneMind) -> Unit = { f -> vm.update(ZANE) { f(ZaneMind.decode(it)).encode() } }
        fun hide(key: String) { windows = windows.split(",").filter { it != key }.joinToString(",") }
        val scene = weatherScene(vp)
        // Banner pictures are only loaded for the one icon pack that shows them
        LaunchedEffect(prefs.icons) { vm.setBanners(prefs.icons == 8) }
        CompositionLocalProvider(LocalPerf provides perf, LocalMoves provides remember(sys.motion, perf.level, perf.reducedMotion) { Moves(moving(sys, perf)) }, LocalOpenPanel provides openPanel, LocalTube provides tube,
            LocalHomeAnim provides if (perf.level == AnimLevel.LOW || perf.reducedMotion) 0 else prefs.homeAnim) { Pressed {
        // Inside, so the glow can see the performance level
        CompositionLocalProvider(LocalGlow provides rememberGlow(vp)) {
        WeatherLoader(vp, prefs.city)
        TimerAlarm()
        RestWatcher(perfConfig.auto && perfConfig.idle && Opening.act == Act.NONE) { lastTouch }
        RateKeeper(this@MainActivity); TiltKeeper()
        if (fxSettings) PanelTheme { TouchFxSettings(fxConfig, { vm.setTouch(it.encode()) }) { fxSettings = false } }
        Box(Modifier.fillMaxSize().hearsTouch().wakesWater().nestedScroll(MotionEngine).holdUp(!switcher) { switcher = true }.callsZane(zaneMind.hold && !Zane.awake && !controls && !alerts && !studio && !switcher && Opening.act == Act.NONE).watchTouches(fx, fxConfig, effects)
            .trackTouch(vp.on("depth.on")) { x, y -> touchAt = Offset(x, y) }) {

        // One bar at the top on phones and on the Normal Home. The Cinematic Home of a tablet keeps its own signs
        val plan = rememberTop(); val desked = onNormal && prefs.normal.desk && resources.configuration.smallestScreenWidthDp >= 600; val barred = !studio && (onNormal || resources.configuration.smallestScreenWidthDp < 600); val floats = false
        CompositionLocalProvider(LocalTop provides if (barred) plan.high.dp else 0.dp, LocalKit provides kit) {
        Wallpaper(prefs.wall)
        // The theme shade sits under the live layers so they stay visible
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(
            if (look.classic) MaterialTheme.colorScheme.background else if (look.skin != Skin.ORIGINAL) LocalThemeTop.current else if (vp.on("color.on")) Color(vp.color("color.b", 0xFF3B2A6B)) else LocalThemeTop.current,
            MaterialTheme.colorScheme.background).map { it.copy(alpha = if (prefs.wall.isEmpty()) 1f else .55f) })))
        if (prefs.wall.isEmpty() && !look.classic && look.skin != Skin.NOTHING) HomeLights(MaterialTheme.colorScheme.primary)
        DepthWallpaper(vp, { touchAt }, prefs.wall)
        if (scene != null) WeatherBackground(scene) else WeatherSky()
        AnimatedVisibility(tab == "Music" && prefs.songWide == 1, enter = fadeIn(tween(500)), exit = fadeOut(tween(300))) { if (sys.player == 8 && !look.classic) PosterBackdrop() else MusicTabWallpaper() }
        AnimatedVisibility(tab == "Home" && mods.room, enter = fadeIn(tween(500)), exit = fadeOut(tween(300))) { if (isRoom(look.home)) { RoomBackdrop(); RoomLife(); RoomAir() } else HomePaper(look.home) }
        AnimatedVisibility(tab == "Apps" || tab == "Gaming" || tab == "Normal", enter = fadeIn(tween(500)), exit = fadeOut(tween(300))) { WallPage(look.wall, id9 = tab == "Normal") {} }
        val streaming = remember(shown, prefs.videoAdd, prefs.videoRemove) { shown.filter(prefs::isVideo) }
        val streams = rememberStreams(this@MainActivity, tab == "Movies", prefs.movie, streaming)
        AnimatedVisibility(tab == "Movies", enter = fadeIn(tween(500)), exit = fadeOut(tween(300))) { Box(Modifier.tilted().drift(LocalPerf.current.moving && !LocalMoves.current.still, 46_000)) { FilmBackdrop(streams, prefs.stream, shown, tab == "Movies" && !controls && !perf.covered && menu.isEmpty() && picker.isEmpty()) } }
        val kids = rememberKidsPage(tab == "Kids", kidsApp)
        AnimatedVisibility(tab == "Kids" && kidsApp != null, enter = fadeIn(tween(500)), exit = fadeOut(tween(300))) { FilmBackdrop(kids.film, prefs.stream, shown, tab == "Kids" && !controls && !perf.covered && menu.isEmpty() && picker.isEmpty()) }
        AnimatedVisibility(tab == "Kids" && kidsApp == null, enter = fadeIn(tween(500)), exit = fadeOut(tween(300))) { KidsSky(Modifier.fillMaxSize()) }
        // Off unless the parent switched it on, or had already set up its player
        EdgeGlow()
        // Sideways swipes that no row, slider or website has used move to the next tab
        val turn: (Int, Float) -> Unit = { dir, width ->
            val next = if (dir == 0) null else tabs.getOrNull(tabs.indexOf(tab) + dir)
            slides.launch {
                if (next != null) { slide.animateTo(-dir * width * .16f, tween(130)); enter(tab, next); tab = next; slide.snapTo(0f) }
                slide.animateTo(0f, spring(Spring.DampingRatioNoBouncy, Spring.StiffnessMediumLow))
            }
        }
        val swipeTabs = Modifier.pointerInput(widget >= 0, tabs) {
            if (widget >= 0) return@pointerInput
            val speed = androidx.compose.ui.input.pointer.util.VelocityTracker()
            var moved = 0f
            detectHorizontalDragGestures(onDragStart = { moved = 0f; speed.resetTracking() }, onDragCancel = { turn(0, 0f) }, onDragEnd = {
                val v = speed.calculateVelocity().x
                val far = kotlin.math.abs(moved) > 110.dp.toPx() || (kotlin.math.abs(v) > 500.dp.toPx() && v * moved > 0)
                turn(if (!far) 0 else if (moved < 0) 1 else -1, size.width.toFloat())
            }) { c, d -> c.consume(); moved += d; speed.addPosition(c.uptimeMillis, c.position); slides.launch { slide.snapTo(moved * .55f) } }
        }
        val sliding = Modifier.passes(look.way("tab"), side) { pass.value }.graphicsLayer { translationX = slide.value; alpha = (1f - kotlin.math.abs(slide.value) / (size.width * .3f).coerceAtLeast(1f)).coerceIn(0f, 1f) }
        val facts = rememberAppFacts(shown, prefs.details == 1)
        val clearGlass = !look.classic && look.kind == GlassKind.CLEAR; val roomBehind = clearGlass && tab == "Home" && mods.room && isRoom(look.home); val paperBehind = if (!clearGlass || roomBehind) null else when (tab) { "Home" -> look.home.takeIf { mods.room }; "Apps", "Gaming", "Normal" -> look.wall; else -> null }
        val seen = if (roomBehind) roomPicture() else paperBehind?.let { rememberSharp(it) }; val sharp = remember(seen, roomBehind) { seen?.let { Behind(it, roomBehind) } }
        // The blurred wallpaper for all glass on this page. Films, songs and the Kids page change behind it, so there the glass is only thinner
        val paperNow = when (tab) { "Home" -> (if (isRoom(look.home)) look.bed else look.home).takeIf { mods.room }; "Apps", "Gaming", "Normal" -> look.wall; else -> null }; val dim = if (MaterialTheme.colorScheme.background.luminance() > .5f) Color(0x24FFFFFF) else Color(0x1F05071A)
        val soft = if (look.classic || paperNow == null) null else if (isRoom(paperNow)) roomSoft(paperNow) else rememberSoft(paperNow, dim); SideEffect { softNow.value = soft }
        CompositionLocalProvider(LocalAppFacts provides facts, LocalSharp provides sharp, LocalBehind provides soft, LocalAir provides (paperNow == null)) { Row(Modifier.fillMaxSize().graphicsLayer { alpha = if (floats) 1f else 1f - sheet.open }.standsBack(!calm).underTop()) {
            SideEffect { SceneDoor.go = { s -> Zane.due = s.id; val p9 = vm.prefs.value; val list = shown.filter { !it.pkg.startsWith(OWN_ENTRY) }
                val dock9 = s.kinds.flatMap { k -> list.filter { a -> (groupOf(a.category, p9.isGame(a), p9.isVideo(a), a.real in music).let { if (it == "other" && signOf(a.real) in setOf("mail", "calendar", "note", "globe", "folder", "calc", "book")) "work" else it }) == k }.sortedByDescending { it.pkg in p9.recent }.take(4) }.map { it.pkg }.distinct().take(5)
                SoundEngine.play(Fx.WALLPAPER); vm.scene(s) { p -> val worn = GlassLook.decode(p[GLASS].orEmpty()).worn(); val skin = worn.skin; val n = NormalConfig.decode(p[NORMAL].orEmpty()); val k = Kits.of(p[KITS].orEmpty(), skin, n)
                    p[NORMAL] = n.copy(dock = if (dock9.isEmpty()) n.dock else dock9 + n.dock.filter { it.startsWith("@") }, spots = n.spots.sortedBy { x -> if (x.id in dock9) 0 else 1 }, made = n.made).encode()
                    p[GLASS] = worn.copy(wall = s.wall, speed = s.speed, shade = if (s.light) Shade.LIGHT else if (s == Ambience.DAILY) worn.shade else Shade.DARK, accent = if (skin == Skin.ORIGINAL && s.hue != 0L) s.hue.toInt() else worn.accent).encode()
                    p[KITS] = Kits.put(p[KITS].orEmpty(), skin, k.copy(widgets = encodeWidgets(s.widgets.map { designed(it, "glass") }), hue = if (skin == Skin.ORIGINAL) k.hue else s.hue.toInt())) } } }
            val scene9 by remember { store.data.map { Scenes.decode(it[SCENES].orEmpty()).now }.distinctUntilChanged() }.collectAsState(Ambience.DAILY); LaunchedEffect(scene9) { SceneDoor.now = scene9 }
            if (tab == "Normal") NormalHome(prefs.normal, shown, facts, widgets, prefs.city, widget, vm.homes.intValue, { vm.homeFrom }, saveWidgets, { widget = it }, { a -> groupOf(a.category, prefs.isGame(a), prefs.isVideo(a), a.real in music) },
                NormalTools({ n -> vm.update(NORMAL) { n.encode() } }, ::open, { tab = "Home" }, { openSettings("main") }, { picker = "search" }, { openControls() }, { openAlerts() }, { a -> deeds(a, prefs) }, { gallery = "all" }, prefs.recent, remember(prefs.works, prefs.normalText) { DeskTools(Works.decode(prefs.works), { n -> val (w, c) = Works.decode(vm.prefs.value.works).to(n, vm.prefs.value.normal); vm.update(WORKS) { w.encode() }; vm.update(NORMAL) { c.encode() } }, { on -> vm.update(NORMAL) { NormalConfig.decode(it).copy(desk = on).encode() } }, if (Entries.windows(this@MainActivity)) ({ a -> if (Entries.window(this@MainActivity, a.pkg, (System.currentTimeMillis() / 1000).toInt())) vm.opened(a.pkg) }) else null, { x -> val live = vm.prefs.value; val list = live.recent.mapNotNull { r -> shown.find { it.pkg == r } }.filter { !it.pkg.startsWith(OWN_ENTRY) && !isShortcut(it.pkg) }; if (!Entries.tile(this@MainActivity, x, list) { a -> open(a); true }) Toast.makeText(this@MainActivity, say("Open a few apps first", "Buka beberapa app dulu"), Toast.LENGTH_SHORT).show() }) { if (!EdgeGuard.power()) { Toast.makeText(this@MainActivity, say("Needs CinematicOS in Accessibility", "Perlu CinematicOS dalam Kebolehcapaian"), Toast.LENGTH_SHORT).show(); start(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) } } }), Modifier.weight(1f))
            else Column(Modifier.weight(1f).fillMaxHeight().then(swipeTabs).imePadding().padding(start = 32.dp * (sys.space / 100f), end = 32.dp * (sys.space / 100f))) {
            TopBar(tabs, tab, goTo, { picker = "search" }, sys.edgeKeys, { openAlerts() }, { openControls() }) { openSettings("main") }
            val video = shown.filter(prefs::isVideo)
            val opened = remember(tab) { android.os.SystemClock.uptimeMillis() }
            val grid = key(tab) { rememberLazyGridState() }
            val gridNow by rememberUpdatedState(grid)
            QuietWhile { gridNow.isScrollInProgress }
            SideEffect { if (tab == "Home") Room.scroll = { if (grid.firstVisibleItemIndex == 0) grid.firstVisibleItemScrollOffset.toFloat() else 5000f } }
            SideEffect { if (tab == "Movies") streams.scroll = { if (grid.firstVisibleItemIndex == 0) grid.firstVisibleItemScrollOffset.toFloat() else 5000f } }
            var high by remember { mutableIntStateOf((resources.displayMetrics.heightPixels * .91f).toInt()) }
            // Home goes to the top of the page as well
            LaunchedEffect(vm.homes.intValue) { if (vm.homes.intValue > 0 && tab == "Home") grid.scrollToItem(0) }
            var group by rememberSaveable { mutableStateOf("") }
            // Room for the dock below the lists
            val foot = 28.dp
            if (tab == "Kids") KidsFront(KidsEntry(kidsApp, { kidsApp?.let(::open) }) { picker = "kidsapp" }, kids, foot, menu.isEmpty() && picker.isEmpty() && !perf.covered, { openSettings("kids") }, Modifier.fillMaxWidth().weight(1f).then(sliding))
            else LazyVerticalGrid(if (look.row > 0 && tab == "Apps" && resources.configuration.screenWidthDp > resources.configuration.screenHeightDp) GridCells.Fixed(look.row) else GridCells.Adaptive(when (prefs.icons) { 7 -> 140.dp; in 8..13 -> IconLook(form = prefs.cardForm).column; else -> 120.dp } * IconLook(size = prefs.iconSize).scale.coerceAtLeast(.85f)), sliding.fillMaxWidth().weight(1f).onSizeChanged { high = it.height }, state = grid, flingBehavior = rememberGlide(), verticalArrangement = Arrangement.spacedBy(12.dp * (sys.space / 100f)),
                contentPadding = PaddingValues(bottom = if (widget >= 0) 460.dp else foot, end = if (widget >= 0 && resources.configuration.screenWidthDp > resources.configuration.screenHeightDp) 400.dp else 0.dp)) {
                fun heading(text: String, large: Boolean = false) = item(span = { GridItemSpan(maxLineSpan) }) {
                    Text(tr(text), Modifier.reveal(), color = MaterialTheme.colorScheme.onBackground, style = MaterialTheme.typography.titleLarge)
                }
                fun section(title: String, list: List<App>, empty: String) {
                    heading(title)
                    if (list.isEmpty()) heading(empty)
                    else itemsIndexed(list, key = { _, it -> title + it.pkg }, contentType = { _, _ -> "app" }) { i, it -> Box(Modifier.reveal().appear(i, opened)) { Tile(it, prefs) } }
                }
                when (tab) {
                    "Home" -> {
                        item(span = { GridItemSpan(maxLineSpan) }) { ClimatePanel(mods.climate, with(LocalDensity.current) { high.toDp() }) }
                        item(span = { GridItemSpan(maxLineSpan) }) { GuardHint(false) }
                        if (Helpers.now.daily) item(span = { GridItemSpan(maxLineSpan) }) { Box(Modifier.reveal()) { DailyCard { openAlerts() } } }
                        item(span = { GridItemSpan(maxLineSpan) }) { Box(Modifier.reveal()) { HomeWidgets(widgets, prefs.city, widget, saveWidgets, { widget = it }) { gallery = "all" } } }
                        item(span = { GridItemSpan(maxLineSpan) }) { Box(Modifier.reveal()) { HomeCards(look, { n -> vm.update(GLASS) { n.encode() } }, ::openAlerts) } }
                        val favourites = shown.filter { it.pkg in prefs.fav }; if (favourites.isNotEmpty()) section(say("Favourites", "Kegemaran"), favourites, "")
                        val recent = prefs.recent.take(8).mapNotNull { p -> shown.find { it.pkg == p } }
                        if (recent.isNotEmpty()) section("Recently opened", recent, "")
                    }
                    "Movies" -> {
                        val keep = { title: String -> vm.toggle(WATCH, title); Unit }
                        // A chosen card moves into the hero and plays there, when the settings allow it
                        val pick = { c: Content ->
                            streams.alone = 0; FilmShelf.pick(this@MainActivity, c); streams.show(c)
                            slides.launch { grid.animateScrollToItem(0) }; Unit
                        }
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            // In view means: more than half of the player is on the screen and nothing lies over it
                            val near by remember { derivedStateOf { grid.firstVisibleItemIndex == 0 && grid.firstVisibleItemScrollOffset < 170 * resources.displayMetrics.density } }
                            StreamHero(streams, prefs.stream, shown, near && !controls && !perf.covered && menu.isEmpty() && picker.isEmpty(), with(LocalDensity.current) { high.toDp() }.let { h -> if (resources.configuration.screenHeightDp > resources.configuration.screenWidthDp) h * .6f else (h - foot).coerceAtLeast(360.dp) }, { s -> vm.update(MOVIE) { s.key } }, { picker = "video" }, prefs.watch, keep, openFilm)
                        }
                        item(span = { GridItemSpan(maxLineSpan) }) { FilmApps(streaming, streams.now?.source, openFilm) { picker = "video" } }
                        item(span = { GridItemSpan(maxLineSpan) }) { CategoryRow(streams.sources, prefs.stream.quality, streams.now?.key, prefs.watch, keep, pick) }
                        item(span = { GridItemSpan(maxLineSpan) }) { LibraryRows(prefs.stream.quality, streams.now?.key, prefs.watch, keep, pick) }
                        item(span = { GridItemSpan(maxLineSpan) }) { ShowBrowser(streams.sources, prefs.watch, shown, openFilm, pick) { vm.toggle(WATCH, it) } }
                    }
                    "Music" -> {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            MusicTab(shown.sortedByDescending { it.real in music }, prefs.player, prefs.lyrics == 1, with(LocalDensity.current) { high.toDp() } - foot, prefs.songWide == 1, { n -> vm.update(SYS) { sys.copy(player = n).encode() } }, vm::setPlayer, ::open)
                        }
                    }
                    "Gaming" -> {
                        item(span = { GridItemSpan(maxLineSpan) }) { ShopCards(apps) }
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            GamePosters(shown.filter(prefs::isGame), ::open)
                        }
                        section("Games", shown.filter(prefs::isGame), say("No games yet", "Belum ada permainan"))
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                AddButton(say("Add game", "Tambah permainan")) { picker = "game" }
                                if (Shops.now != null) AddButton(say("Open ", "Buka ") + shopName, "right") { Shops.open(this@MainActivity) }
                            }
                        }
                    }
                    else -> {
                        item(span = { GridItemSpan(maxLineSpan) }) { Box(Modifier.fillMaxWidth().graphicsLayer { val p = if (calm) 0f else (grid.firstVisibleItemScrollOffset / 90.dp.toPx()).coerceIn(0f, 1f).let { if (grid.firstVisibleItemIndex == 0) it else 1f }; translationY = p * size.height * .45f; val s = 1f - .12f * p; scaleX = s; scaleY = s; alpha = 1f - p }.padding(top = 4.dp), Alignment.Center) { val ink = tintOf(Tone.FOLLOW).ink; Row(Modifier.widthIn(max = 420.dp).fillMaxWidth().height(54.dp).crystal(27.dp).clickable { picker = "search" }.padding(horizontal = 20.dp), Arrangement.spacedBy(13.dp), Alignment.CenterVertically) { LineIcon("search", ink.copy(alpha = .8f), 20.dp); Say(tr("Search apps"), 16, ink.copy(alpha = .8f)) } } }
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (prefs.details == 1) {
                                    (listOf(say("Name", "Nama"), say("Newest", "Terbaharu")) + if (facts.usage) listOf(say("Most used today", "Paling kerap hari ini")) else emptyList()).forEachIndexed { i, name ->
                                        GlassChip(name, prefs.appSort == i) { vm.set(APP_SORT, i) }
                                    }
                                }
                                GlassChip(say("Refresh", "Segar semula"), icon = "restore") { vm.refresh(); Toast.makeText(this@MainActivity, say("List read again", "Senarai dibaca semula"), Toast.LENGTH_SHORT).show() }
                            }
                        }
                        val hourNow = java.time.LocalTime.now().hour; val frequent = if (Helpers.now.often && group.isEmpty()) oftenNow(Helpers.often, hourNow).mapNotNull { p -> shown.find { it.pkg == p } } else emptyList()
                        if (frequent.size > 1) section(say("Often used now", "Kerap guna waktu ini"), frequent, "")
                        fun kind(a: App) = groupOf(a.category, prefs.isGame(a), prefs.isVideo(a), a.real in music)
                        val kinds = shown.map(::kind).toSet()
                        if (Helpers.now.groups && kinds.size > 1) item(span = { GridItemSpan(maxLineSpan) }) { val names = listOf("" to tr("All"), "video" to say("Movies", "Filem"), "music" to say("Music", "Muzik"), "game" to say("Games", "Permainan"), "social" to say("Social", "Sosial"), "photo" to say("Photos", "Gambar"), "work" to say("Work", "Kerja"), "news" to say("News", "Berita"), "maps" to say("Maps", "Peta"), "other" to say("Others", "Lain-lain")).filter { it.first.isEmpty() || it.first in kinds }
                            val at = names.indexOfFirst { it.first == group }.coerceAtLeast(0); GlideChoice(names.map { it.second }, at, Modifier, tintOf(Tone.FOLLOW).ink, MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.onPrimary) { group = names[it].first } }
                        val shown = if (group.isEmpty()) shown else shown.filter { kind(it) == group }
                        section("Apps", when (if (prefs.details == 1) prefs.appSort else 0) {
                            1 -> shown.sortedByDescending { facts.apps[it.pkg]?.installed ?: 0L }
                            2 -> shown.sortedByDescending { facts.apps[it.pkg]?.today ?: 0L }
                            else -> shown
                        }, "No apps found")
                    }
                }
            }
        } } }
        if (picker.isNotEmpty() && picker != "search") PanelTheme {
            when (picker) {
                "video" -> AppPicker(say("Streaming apps", "Aplikasi strim"), shown, prefs::isVideo, { a -> val on = !prefs.isVideo(a); vm.setVideo(a.pkg, on); if (on) vm.update(MOVIE) { a.pkg } }) { picker = "" }
                "game" -> AppPicker(tr("Games"), shown, prefs::isGame, { vm.setGame(it.pkg, !prefs.isGame(it)) }) { picker = "" }
                "tube" -> AppPicker(say("App for YouTube · those that open videos come first", "App untuk YouTube · yang boleh buka video di atas sekali"), remember(shown) { tubeApps(this@MainActivity, shown) }, { it.pkg == prefs.youtube }, { app ->
                    vm.update(YOUTUBE_APP) { app.pkg }; picker = ""
                    if (tubeUrl != null) openTube(this@MainActivity, app, tubeUrl.orEmpty())
                }) { picker = "" }
                "kidsapp" -> AppPicker(say("Which one is YouTube Kids?", "Yang mana satu YouTube Kids?"), remember(apps) { kidsChoices(this@MainActivity, apps) }, { it.pkg == kidsApp?.pkg }, { app ->
                    vm.update(KIDS_APP) { if (app.pkg == it) "" else app.pkg }; picker = ""
                }) { picker = "" }
                "hidden" -> AppPicker(say("Hidden apps (tap to hide or show)", "Aplikasi tersembunyi (ketik untuk sorok atau tunjuk)"), apps, { it.pkg in prefs.hidden }, { vm.toggle(HIDDEN, it.pkg) }) { picker = "" }
                "dock" -> AppPicker(tr("Dock") + say(" (up to $DOCK_LIMIT apps)", " (maksimum $DOCK_LIMIT aplikasi)"), shown, { it.pkg in prefs.pinned }, { pin(it) }) { picker = "" }
                else -> AppPicker(say("Home preview", "Preview di Utama"), shown, { it.pkg in prefs.hero }, { vm.toggle(HERO, it.pkg) }) { picker = "" }
            }
        }
        HelloLayer(normal && prefs.normal.hello)
        // The search bar takes the place of the dock while it is open
        Passage(picker == "search", look.way("search")) { CompositionLocalProvider(LocalBehind provides soft, LocalSharp provides sharp, LocalAir provides (paperNow == null)) { PanelTheme { SearchDock(shown, { picker = ""; open(it) }) { picker = "" } } } }
        LaunchedEffect(tab) { if (tab != "Music") SongNow.full = false }
        AnimatedVisibility(SongNow.full && tab == "Music", enter = fadeIn(tween(420)), exit = fadeOut(tween(260))) { LyricsScreen { SongNow.full = false } }
        AnimatedVisibility(connect, enter = windowEnter(vp, perf.level == AnimLevel.LOW), exit = windowExit(vp, perf.level == AnimLevel.LOW)) {
            PanelTheme { ConnectivityHub(connectPage) { connect = false; connectPage = null } }
        }
        AnimatedVisibility(system, enter = windowEnter(vp, perf.level == AnimLevel.LOW), exit = windowExit(vp, perf.level == AnimLevel.LOW)) {
            PanelTheme { SystemCenter(shown) { system = false } }
        }
        if (listOf("notes", "tools", "clip", "pins", "tasks").any { vp.on("$it.on") }) {
            Box(Modifier.align(Alignment.BottomStart).windowInsetsPadding(WindowInsets.displayCutout).padding(16.dp)) {
                FilledTonalButton({ quickMenu = true }) { LineIcon("more") }
                DropdownMenu(quickMenu, { quickMenu = false }) {
                    listOf("notes" to say("Quick Notes", "Nota Pantas"), "tools" to say("Mini Tools", "Alatan Mini"),
                        "clip" to say("Clipboard", "Papan Klip"), "pins" to say("App Pins", "Aplikasi Disemat"),
                        "tasks" to say("Recent apps", "App terkini")).filter { vp.on("${it.first}.on") }.forEach { (key, name) ->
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
        AnimatedVisibility(switcher, enter = fadeIn(tween(200)), exit = fadeOut(tween(170))) {
            BackHandler { switcher = false }
            PanelTheme { RecentApps(shown, prefs.recent, vp.num("tasks.depth", 50), softNow.value, prefs.normal.dock.filter { !it.startsWith("@") }.ifEmpty { prefs.pinned.toList() }, { switcher = false; open(it) }) { switcher = false } }
        }
        AnimatedVisibility(center, enter = windowEnter(vp, perf.level == AnimLevel.LOW), exit = windowExit(vp, perf.level == AnimLevel.LOW)) {
            PanelTheme { VisualCenter(vp, prefs.wall, prefs.city, { value -> vm.update(VP) { value } }, vm::setCity,
                { pickWall.launch(arrayOf("image/*")) }, ::show) { center = false } }
        }
        if (widget >= 0) PanelTheme { WidgetEditor(widgets, widget, prefs.city, saveWidgets, vm::setCity) { widget = it } }
        if (gallery.isNotEmpty()) PanelTheme { WidgetGallery(gallery, prefs.city, { saveWidgets(widgets + it) }) { gallery = "" } }
        // The page stays drawn while the settings fade out
        var lastMenu by remember { mutableStateOf("main") }
        if (menu.isNotEmpty()) SideEffect { lastMenu = menu }
        Passage(menu.isNotEmpty(), look.way("settings"), 0f, pressedAt) { CompositionLocalProvider(LocalTop provides plan.high.dp) { PanelTheme {
            // Leaves the settings before another screen or a file picker opens
            fun leave(then: () -> Unit) { menu = ""; then() }
            val go: (String) -> Unit = { menu = it }
            val host = SetHost(vm, prefs, cc, perfConfig, apps, kidsApp, go, { what -> leave { when (what) {
                "wallpaper" -> pickWall.launch(arrayOf("image/*")); "center" -> center = true; "system" -> system = true; "hub" -> connect = true
                "controls" -> openControls(350); "zane" -> Zane.wake(); else -> picker = what
            } } }, ::open)
            SettingsApp(menu.ifEmpty { lastMenu }, menuFirst, go, { menu = "" }) { page ->
                when (page) {
                    "nhome" -> NormalPage(host); "icons" -> IconStudioPage(host); "entries" -> EntriesPage(host); "topline" -> TopPage(host); "dock" -> DockPage(host); "hue" -> HuePage(host); "charge" -> ChargePage(host); "scenes" -> ScenesPage(host); "zane" -> ZanePage(host, zaneMind, zaneKeep); "ostheme" -> OsThemePage(host); "opening" -> OpeningPage(host); "access" -> AccessPage(host)
                    "studio" -> StudioPage(host, LockConfig.decode(prefs.lock), { leave { studio = true } }) { leave { tab = "Home"; gallery = "all" } }; "appearance" -> AppearancePage(host); "motion" -> MotionPage(host); "wallpapers" -> WallpaperPage(host)
                    "climate" -> ClimatePage { leave { tab = "Home" } }; "lockscreen" -> LockPage(LockConfig.decode(prefs.lock), { n -> vm.update(LOCK) { n.encode() } }) { leave { studio = true } }; "island" -> IslandPage(mods) { n -> vm.update(MODS) { n.encode() } }
                    "helpers" -> HelpersPage(host); "personal" -> PersonalPage(host); "screen" -> ScreenPage(host); "audio" -> AudioPage(host); "alerts" -> AlertsPage(host); "senders" -> SendersPage(host)
                    "cc" -> ControlPage(host); "tiles" -> TilesPage(host); "net" -> NetPage(host); "links" -> LinksPage(host); "media" -> MediaPage(host); "programs" -> ProgramsPage(host)
                    "battery" -> BatteryPage(host); "perf" -> PerfHome(host); "perfram" -> PerfMemory(host); "perfbat" -> PerfBattery(host); "perfhz" -> PerfRate(host); "perfmode" -> PerfProfiles(host); "perflog" -> PerfHistory(host); "storage" -> StoragePage(host); "system" -> SystemPage(host); "safe" -> SafePage(host); "about" -> AboutPage(host)
                    else -> SetGroup { when (page) {
                    "past" -> PastPage(sys)
                    "look" -> {
                        val order = listOf(12, 13) + (8..11) + (0..7)
                        PanelChoice(say("Icon pack", "Pek ikon"), order.map { iconPacks[it] }, order.indexOf(prefs.icons)) { vm.set(ICONS, order[it]) }
                        IconShapeSettings(shown.sortedByDescending { it.real in movies || it.real in music }.take(4), LocalIconLook.current, isCardPack(prefs.icons),
                            { vm.set(ICON_ROUND, it) }, { vm.set(CARD_FORM, it) }) { vm.set(CARD_NAME, it) }
                        PanelChoice(say("Icon size", "Saiz ikon"), listOf(say("Small", "Kecil"), say("Medium", "Sederhana"), say("Large", "Besar")), prefs.iconSize) { vm.set(ICON_SIZE, it) }
                        PanelSwitch(say("Bedroom behind Home", "Bilik di belakang Utama"), say("Off shows your own wallpaper there", "Mati akan papar kertas dinding awak di situ"), mods.room) { on -> vm.update(MODS) { mods.copy(room = on).encode() } }
                        val rows = listOf(0, 5, 6, 7, 8); PanelChoice(say("Apps in a row", "App sebaris"), rows.map { if (it == 0) say("Automatic", "Automatik") else "$it" }, rows.indexOf(look.row)) { n -> vm.update(GLASS) { look.copy(row = rows[n]).encode() } }
                        PanelRow(say("Hidden apps", "App tersembunyi"), "${prefs.hidden.size}", "hide", Color(0xFF7A7F8A)) { leave { picker = "hidden" } }
                    }
                    "widgets" -> {
                        LOOKS.forEach { (id, k) -> PanelRow(say("${k.name} style", "Gaya ${k.name}"), say("${DESIGNS.size} designs", "${DESIGNS.size} reka bentuk"), "icons", Color(0xFF8B5CF6)) { leave { tab = "Home"; gallery = id } } }
                        PanelRow(say("Restore the first set", "Pulihkan set asal"), "", "restore", Color(0xFF7A7F8A)) { vm.update(WIDGETS) { "" } }
                    }
                    "modtheme" -> ModThemePage(mods) { n -> vm.update(MODS) { n.encode() } }
                    "sound" -> SoundPage()
                    "kids" -> KidsGuardPage(prefs.kids == 1, { vm.set(KIDS_TAB, if (it) 1 else 0) }, prefs.kidsDirect == 1, { vm.set(KIDS_DIRECT, if (it) 1 else 0) })
                    "virtual" -> VirtualPage(apps, prefs.hidden, { vm.toggle(HIDDEN, it.pkg) }, ::open, vm::refresh) { menu = "compat" }
                    "compat" -> CompatPage(apps, kidsApp, ::open)
                    "stream" -> {
                        fun bit(on: Boolean) = if (on) 1 else 0
                        StreamSettings(prefs.stream, StreamKeys({ vm.set(STREAM_ROTATE, bit(it)) }, { vm.set(STREAM_SECONDS, it) }, { vm.set(STREAM_SAVER, bit(it)) }, { vm.set(STREAM_PICTURE, it) }))
                    }
                    "sounds" -> SoundStudioPage(host)
                    "eq" -> EqualizerPage(eq) { next -> vm.update(EQ) { next.encode() } }
                    "display" -> { GuardHint(true); DisplayPage() }
                    "bt" -> BluetoothPage { leave { connectPage = "BLUETOOTH"; connect = true } }
                    "connect" -> {
                        val quick = rememberQuick()
                        PanelRow("Wi-Fi", if (quick.wifi.on) say("On · small system panel", "Hidup · panel kecil sistem") else say("Off · small system panel", "Mati · panel kecil sistem"), "wifi", Color(0xFF2F8FD8)) { quick.wifi.click() }
                        PanelRow("Bluetooth", if (quick.bluetooth.on) say("On", "Hidup") else say("Off", "Mati"), "bluetooth", Color(0xFF3B6FE0)) { menu = "bt" }
                        PanelRow(say("Connection hub", "Hab Sambungan"), say("QR, nearby devices, files", "QR, peranti berdekatan, fail"), "hub", Color(0xFF1FA39A)) { leave { connect = true } }
                        PanelRow(tr("Control Center"), say("Or swipe down on the top right", "Atau swipe dari atas kanan"), "sliders", Color(0xFF8B5CF6)) { leave { openControls(350) } }
                    }
                    "anim" -> {
                        PanelChoice(say("Home animation", "Animasi Utama"), listOf(say("Off", "Mati"), say("Calm", "Tenang"), say("Cinematic", "Sinematik")), prefs.homeAnim) { vm.set(HOME_ANIM, it) }
                        PanelRow(say("Performance Center", "Pusat Prestasi"), profileName(perfConfig.mode), "perf", Color(0xFFC8553D)) { menu = "perf" }
                    }
                    "touch" -> {
                        PanelRow(say("Touch effects", "Kesan sentuhan"), say("Ripple, particles, light", "Riak, zarah, cahaya"), "touch", Color(0xFF1FA39A)) { leave { fxSettings = true } }
                        PanelRow(say("Voice command", "Arahan suara"), say("Open an app by saying its name", "Buka app dengan menyebut namanya"), "voice", Color(0xFF2F8FD8)) {
                            leave { start(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM), listen) }
                        }
                    }
                    "saver" -> {
                        val minutes = listOf(0, 1, 2, 5)
                        PanelChoice(say("Starts after", "Mula selepas"), minutes.map { if (it == 0) say("Off", "Mati") else "$it min" }, minutes.indexOf(prefs.saverMin)) { vm.set(SAVER_MIN, minutes[it]) }
                        PanelChoice(say("Style", "Gaya"), savers.map(::tr), prefs.saverStyle) { vm.set(SAVER_STYLE, it) }
                        PanelSwitch(say("Clock while charging", "Jam semasa mengecas"), say("Shows when the charger is plugged in", "Dipaparkan bila pengecas dipasang"), prefs.chargeClock == 1) { vm.set(CHARGE_CLOCK, if (it) 1 else 0) }
                    }
                    "backup" -> {
                        PanelRow(tr("Back up settings"), say("Save to a file", "Simpan ke fail"), "files", Color(0xFF4C9A4F)) { leave { saveBackup.launch("cinematic-os-backup.json") } }
                        PanelRow(tr("Restore settings"), say("From a backup file", "Dari fail sandaran"), "restore", Color(0xFF2F8FD8)) { leave { loadBackup.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) } }
                    }
                    } }
                }
            }
        } } }
        AnimatedVisibility(studio, enter = fadeIn(tween(260)), exit = fadeOut(tween(200))) { LockStudio(remember(prefs.lock) { LockConfig.decode(prefs.lock) }, prefs.city, { n -> vm.update(LOCK) { n.encode() } }) { studio = false } }
        val lifted = menu.isNotEmpty() || picker == "search"
        LaunchedEffect(lifted, calm) { if (calm) Depth.step.snapTo(0f) else if (vm.visible) Depth.step.animateTo(if (lifted) 1f else 0f, spring(.86f, 260f)) }
        LaunchedEffect(Depth.back) { if (Depth.back > 0 && !calm) { Depth.step.snapTo(1.4f); Depth.step.animateTo(if (lifted) 1f else 0f, spring(.84f, 150f)) } }
        if (look.pop && !look.classic) MessageCard(look, controls || alerts || lifted || studio || SongNow.full || connect || system || center || Diving.now != null || widget >= 0)
        CompositionLocalProvider(LocalSharp provides sharp) { LiveIsland(if (look.pop && !look.classic) mods.copy(isles = mods.isles - Isle.NOTES) else mods, controls || alerts || studio || switcher || menu.isNotEmpty() && menu != "island" || gallery.isNotEmpty() || BigWidget.now != null || SongNow.full || connect || system || center || widget >= 0 || picker.isNotEmpty() || tab == "Music" || tab == "Kids", false) }
        PanelTheme { BigWidgetLayer() }; TrialBar { s -> vm.update(GLASS) { GlassLook.decode(it).worn().copy(skin = s).encode() } }
        if (ClimateLink.picking) PanelTheme { AircondPicker(apps, ::open) { menu = "climate" } }
        Beam(tab, !calm && perf.moving); SideArrow(sideBack); WaterDive()
        if (effects) TouchFxLayer(fx, if (perf.particles) fxConfig else fxConfig.copy(particles = false), Modifier.fillMaxSize())
        // Swipe down from the top edge: notifications on the left half, Control Center on the right half
        var pull by remember { mutableFloatStateOf(0f) }
        var pullX by remember { mutableFloatStateOf(0f) }
        Box(Modifier.align(Alignment.TopCenter).fillMaxWidth().height(24.dp).pointerInput(Unit) {
            detectVerticalDragGestures(onDragStart = { pull = 0f; pullX = it.x },
                onDragEnd = { when (EdgeRule.side(edgeLevel, pullX / density, 0f, 0f, pull / density, size.width / density)) { Side.LEFT -> swiped(true); Side.RIGHT -> swiped(false); null -> {} } }) { _, dy -> pull += dy }
        })
        // The Cinematic Home of a tablet has its own signs; its settings had none
        if ((barred || menu.isNotEmpty()) && !(desked && menu.isEmpty()) && !switcher && gallery.isEmpty() && !SongNow.full && !connect && !system && !center && widget < 0 && Opening.act == Act.NONE) TopLine(plan, MaterialTheme.colorScheme.onBackground, { openAlerts() }, { openControls() }, Modifier.align(Alignment.TopCenter).graphicsLayer { alpha = if (floats) 1f else 1f - sheet.open })
        PanelTheme { ZaneLayer(ZaneHands(this@MainActivity, shown, zaneMind, zaneKeep, ::open, { s -> vm.update(GLASS) { GlassLook.decode(it).worn().copy(skin = s).encode() } }, { t9 -> if (t9 in tabs) goTo(t9) },
            { k -> if (k == "cinematic") goTo("Home") else { vm.update(NORMAL) { NormalConfig.decode(it).copy(on = true, desk = k == "desk").encode() }; tab = "Normal" } },
            { k -> when (k) { "notes" -> openAlerts(); "controls" -> openControls(); "recents" -> switcher = true; else -> openSettings("main") } },
            { n -> val all = Works.decode(vm.prefs.value.works); all.names.find { it.equals(n, true) }?.also { to -> val (w, c) = all.to(to, vm.prefs.value.normal); vm.update(WORKS) { w.encode() }; vm.update(NORMAL) { c.encode() } } },
            { n -> val now = System.currentTimeMillis(); vm.update(NOTES) { encodeNotes(notes(it) + Note(now, n, vp.color("notes.color", 0xFF7AA2FF), false, now)) } }, { notes(vm.prefs.value.notes).map { it.text } })) }
        if (sheet.side != null) CompositionLocalProvider(LocalSharp provides sharp) { PanelTheme { if (sheet.side == Side.RIGHT) ControlCenter(sheet, soft, cc, { c -> vm.update(CC) { c.encode() } }, screen, { connectPage = "THEATER"; connect = true }, { openAlerts() }, { connect = true }, { timerOpen = true }, { picker = "search" }) { sheet.shut() }
            else NotificationShade(sheet, soft, cc, screen, { c -> vm.update(SYS) { c.encode() } }, ::openSettings) { sheet.shut() } } }
        if (timerOpen) { BackHandler { timerOpen = false }; PanelTheme { FloatingWindow(say("Timer", "Pemasa"), 1, { timerOpen = false }) { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { Stopwatch(true) } } } }
        Screensaver(if (SongNow.full && SongNow.playing) 0 else prefs.saverMin, prefs.saverStyle, prefs.chargeClock == 1, prefs.wall, { lastTouch }) { lastTouch = System.currentTimeMillis() }
        }
        }
        }
        } }
    }

    @Composable
    private fun AddButton(label: String, icon: String = "plus", click: () -> Unit) = GlassChip(label, icon = icon, press = click)

    /** What the menu of an app offers on the Normal Home. */
    private fun deeds(app: App, prefs: Prefs) = if (app.pkg.startsWith(OWN_ENTRY)) listOf(Deed(say("Remove", "Padam"), "close", true) { vm.update(ENTRIES) { t -> entriesText(entriesOf(t).filter { it.key != app.pkg }) } }) else listOfNotNull(Deed(tr("App details"), "info") { start(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ownerOf(app.pkg)}"))) },
        Deed(if (app.pkg in prefs.hidden) tr("Unhide") else tr("Hide"), "hide") { vm.toggle(HIDDEN, app.pkg) },
        if (!isShortcut(app.pkg) && removable(app.pkg)) Deed(say("Uninstall", "Nyahpasang"), "close", true) { start(Intent(Intent.ACTION_DELETE, Uri.parse("package:${app.pkg}"))) } else null)

    @OptIn(ExperimentalFoundationApi::class)
    @Composable
    private fun Tile(app: App, prefs: Prefs) {
        var menu by remember { mutableStateOf(false) }
        Box {
            val source = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
            val held by source.collectIsPressedAsState()
            val lift by animateFloatAsState(if (held && LocalHomeAnim.current > 0) 1.07f else 1f, spring(Spring.DampingRatioNoBouncy, Spring.StiffnessMedium), label = "lift")
            Column(Modifier.graphicsLayer { scaleX = lift; scaleY = lift }.fillMaxWidth().clip(RoundedCornerShape(20.dp))
                .combinedClickable(source, androidx.compose.material3.ripple(), onClick = {
                    open(app)
                }, onLongClick = { menu = true })
                .padding(if (isCardPack(prefs.icons)) 6.dp else 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.ambient()) { AppIcon(app, if (isCardPack(prefs.icons)) app.name else null, 72.dp * LocalIconLook.current.scale) }
                if (!isCardPack(prefs.icons) || prefs.cardName == 0 || (prefs.cardName == 1 && prefs.cardForm == 2)) Text(app.name, Modifier.padding(top = 7.dp), color = MaterialTheme.colorScheme.onBackground.copy(alpha = .92f), style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val line = LocalAppFacts.current.apps[app.pkg]?.line().orEmpty()
                if (line.isNotEmpty()) Text(line, Modifier.padding(top = 1.dp), color = MaterialTheme.colorScheme.onBackground.copy(alpha = .6f), style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            val panel = LocalOpenPanel.current
            OriginMenu(menu, app, { menu = false }, listOfNotNull(
                Deed(say("Open", "Buka"), "open") { open(app) },
                Deed(if (app.pkg in prefs.fav) tr("Remove favourite") else tr("Add favourite"), "star4") { vm.toggle(FAV, app.pkg) },
                Deed(if (app.pkg in prefs.pinned) tr("Unpin from Home") else tr("Pin to Home"), "home") { pin(app) },
                Deed(if (prefs.isGame(app)) tr("Remove from games") else tr("Add to games"), "game") { vm.setGame(app.pkg, !prefs.isGame(app)) },
                Deed(say("Change the icons", "Tukar ikon"), "apps") { panel("look") },
                Deed(tr("App details"), "info") { start(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ownerOf(app.pkg)}"))) },
                Deed(if (app.pkg in prefs.hidden) tr("Unhide") else tr("Hide"), "hide") { vm.toggle(HIDDEN, app.pkg) },
                if (isShortcut(app.pkg)) (if (app.pkg !in VirtualAppBridge.loose) Deed(say("Remove from launcher", "Buang dari launcher"), "close", true) { if (!VirtualAppBridge.remove(this@MainActivity, app.pkg)) Toast.makeText(this@MainActivity, say("Only the default launcher can remove it", "Hanya launcher utama boleh membuangnya"), Toast.LENGTH_SHORT).show() } else null)
                // Android itself asks before it removes anything
                else if (removable(app.pkg)) Deed(say("Uninstall", "Nyahpasang"), "close", true) { start(Intent(Intent.ACTION_DELETE, Uri.parse("package:${app.pkg}"))) } else null))
        }
    }
}
