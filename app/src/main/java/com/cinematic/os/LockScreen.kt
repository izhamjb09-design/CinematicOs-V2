package com.cinematic.os

import android.app.Activity
import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import coil.compose.AsyncImage
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * A screen of the launcher that lies in front of the tablet's own lock, with Android's own call for it. The lock itself stays as it is: a swipe up asks
 * Android to open it, and only Android sees the PIN, the password or the finger.
 */
object LockGate {
    private var heard: BroadcastReceiver? = null
    /** The tab that was open when the screen went dark, kept in memory only. It lies behind the lock face, so it is never taken on a tablet with a PIN. */
    var behind: ImageBitmap? = null; var behindAt = 0L
    fun under(): ImageBitmap? = behind?.takeIf { android.os.SystemClock.elapsedRealtime() - behindAt < 4000 }
    /** Follows the setting. Listens to the screen going dark only while the lock screen is switched on. */
    fun follow(c: Context, on: Boolean) {
        val app = c.applicationContext
        if (on && heard == null) heard = object : BroadcastReceiver() { override fun onReceive(x: Context, i: Intent) {
            // Android refuses this quietly when the launcher is not allowed to open a screen from behind another app
            runCatching { app.startActivity(Intent(app, LockActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION or Intent.FLAG_ACTIVITY_NO_USER_ACTION)) }
        } }.also { app.registerReceiver(it, IntentFilter(Intent.ACTION_SCREEN_OFF)) }
        else if (!on) heard?.let { runCatching { app.unregisterReceiver(it) }; heard = null }
    }
}

class LockActivity : ComponentActivity() {
    /** The screen was dark long enough for the greeting: no lock face, only the ground on which the greeting begins. */
    private var passes by mutableStateOf(false)
    override fun onStart() { passes = Opening.greets(); androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications(); super.onStart(); if (window.attributes.alpha < 1f) { unveil(3); window.decorView.postDelayed({ veil(1f) }, 400) } }
    /** The window still holds the lock face from before the screen went dark. It stays unseen until the ground of the greeting is drawn. */
    private fun veil(part: Float) { if (window.attributes.alpha != part) window.attributes = window.attributes.apply { alpha = part } }
    private fun unveil(left: Int) { if (left == 0) veil(1f) else window.decorView.postOnAnimation { unveil(left - 1) } }
    private val room: () -> Unit = { passes = true; veil(0f) }
    override fun onDestroy() { if (Opening.lock === room) Opening.lock = null; super.onDestroy() }
    private var turn by mutableIntStateOf(0)
    override fun onResume() { super.onResume(); turn++; through(0); if (passes) window.decorView.postDelayed({ passes = false }, 2500) /* Whatever the tablet answers, nobody is left without a lock face to swipe */ }
    /** Goes on to the launcher by itself. A PIN, pattern or password is still asked for by Android. */
    private fun through(turn: Int) { if (!passes || isFinishing || turn > 40) return; if (getSystemService(android.os.PowerManager::class.java).isInteractive) open { } else window.decorView.postDelayed({ through(turn + 1) }, 50) }
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        setShowWhenLocked(true)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        @Suppress("DEPRECATION") run { window.navigationBarColor = android.graphics.Color.TRANSPARENT; window.statusBarColor = android.graphics.Color.TRANSPARENT }
        val first = kotlinx.coroutines.runBlocking { runCatching { store.data.first() }.getOrNull() }
        Climate.load(first?.get(AIR).orEmpty()); ClimateLink.start(this)
        val cfg = LockConfig.decode(first?.get(LOCK).orEmpty()); val mods = ModConfig.decode(first?.get(MODS).orEmpty()); val sys = SysConfig.decode(first?.get(SYS).orEmpty())
        malay = first?.get(ENGLISH) ?: 0 == 0
        val glass = GlassLook.decode(first?.get(GLASS).orEmpty()).worn(); CinematicThemeEngine.wear(this, glass.skin); CinematicThemeEngine.paint(Kits.of(first?.get(KITS).orEmpty(), glass.skin)); Charging.follow(this); val theme = themes.getOrElse(first?.get(THEME) ?: 0) { themes[0] }; val city = first?.get(WX_CITY).orEmpty(); val player = first?.get(PLAYER).orEmpty()
        val secure = getSystemService(KeyguardManager::class.java).isDeviceSecure; val under = if (secure) null else LockGate.under(); seamless = under != null; passes = Opening.greets(); Opening.lock = room
        setContent { val kit = remember { Kits.of(first?.get(KITS).orEmpty(), glass.skin) }
            BackHandler { }
            MaterialTheme(if (glass.skin != Skin.ORIGINAL) CinematicThemeEngine.scheme(glass.skin, false) else theme.scheme().calm(theme.top).let { if (sys.accent == 0) it else it.copy(primary = Color(ACCENTS[sys.accent - 1])) }, AppShapes, AppType) {
                CompositionLocalProvider(LocalMods provides mods, LocalSys provides sys, LocalLook provides glass, LocalKit provides kit, LocalMoves provides remember { Moves(sys.motion) }, LocalThemeTop provides if (glass.skin != Skin.ORIGINAL) CinematicThemeEngine.ground(glass.skin, false) else theme.top) { if (passes) { val p = Opening.paint; val top = LocalThemeTop.current; val main = MaterialTheme.colorScheme.primary; androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) { themePaper(p?.first ?: top, p?.second ?: main, p?.third ?: false) }
                    // The clock already stands where the greeting has it
                    BoxWithConstraints(Modifier.fillMaxSize()) { val wide = maxWidth > maxHeight; LockTime(if (p?.third == true) cfg.copy(look = cfg.look.copy(ink = 0xFF171B26.toInt(), made = if (cfg.look.made == LockInk.GLASS) LockInk.SOLID else cfg.look.made)) else cfg, wide, Modifier.fillMaxSize().padding(horizontal = if (wide) 56.dp else 36.dp).padding(top = 60.dp, bottom = 190.dp)) } } else Box(Modifier.fillMaxSize()) { LockFace(cfg, city, ::cut, under = under, note = { n -> open { openNotification(applicationContext, n) } }) { open { } }; if (secure && (cfg.face == 2 || cfg.face == 1 && knowsFace(applicationContext))) FaceIsland(turn) } }
            }
        }
    }
    override fun onWindowFocusChanged(on: Boolean) { super.onWindowFocusChanged(on); if (on) WindowCompat.getInsetsController(window, window.decorView).run { systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE; hide(WindowInsetsCompat.Type.systemBars()) } }
    private var seamless = false
    /** Android opens its own lock; [then] follows only when it was opened. */
    private fun open(then: () -> Unit) {
        val guard = getSystemService(KeyguardManager::class.java)
        if (!guard.isKeyguardLocked) { then(); finish(); overridePendingTransition(0, if (seamless || passes) 0 else android.R.anim.fade_out); return }
        guard.requestDismissKeyguard(this, object : KeyguardManager.KeyguardDismissCallback() { override fun onDismissSucceeded() { then(); finish()
            // Behind the lock face lies Home already. Any movement of the windows here would show it coming in a second time
            overridePendingTransition(0, if (seamless || passes) 0 else android.R.anim.fade_out) }; override fun onDismissCancelled() { passes = false } })
    }
    private fun cut(k: LockCut) { when (k) {
        // Android has a camera for the lock screen, which shows no pictures from before
        LockCut.CAMERA -> runCatching { startActivity(Intent(if (getSystemService(KeyguardManager::class.java).isKeyguardLocked) android.provider.MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA_SECURE else android.provider.MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)) }.onFailure { Toast.makeText(this, say("No camera app answers", "Tiada app kamera menjawab"), Toast.LENGTH_SHORT).show() }
        LockCut.MUSIC -> open { runCatching { musicSessions(applicationContext)?.firstOrNull()?.sessionActivity?.send() ?: startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
        LockCut.CLIMATE -> Climate.power(this)
        else -> {}
    } }
}

/** The wallpaper of the lock screen. The bedroom keeps its own colours. */
@Composable
fun LockWall(id: String, picture: String, moves: Boolean, modifier: Modifier = Modifier, small: Boolean = false) {
    val m = if (small) modifier.fillMaxSize() else modifier.fillMaxSize().drift(moves && LocalPerf.current.moving, 52_000)
    if (id == "own" && picture.isNotEmpty()) AsyncImage(picture, null, m, contentScale = ContentScale.Crop)
    else if (isRoom(id) || id == "own") { val room = if (id == "own") "room" else id; if (small) PaperPicture(room, m, true) else Image(roomPicture(room), null, m, contentScale = ContentScale.Crop) }
    else PaperPicture(id, m, small)
}
/** The nearest part of the picture once more, before the clock. It drifts together with the wallpaper, because both follow the same time. */
@Composable
private fun LockFront(id: String, moves: Boolean, small: Boolean = false) { if (paper(id)?.front != true) return; val b = rememberPaper(id, if (small) Part.SMALLFRONT else Part.FRONT) ?: return
    val m = if (small) Modifier.fillMaxSize() else Modifier.fillMaxSize().drift(moves && LocalPerf.current.moving, 52_000)
    Image(b, null, m.graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent { drawContent(); drawRect(lockShade, blendMode = BlendMode.SrcAtop) }, contentScale = ContentScale.Crop, filterQuality = FilterQuality.Medium) }
private val lockShade = Brush.verticalGradient(0f to Color(0x66000000), .34f to Color.Transparent, .6f to Color.Transparent, 1f to Color(0x99000000))
@Composable
internal fun LockTime(cfg: LockConfig, wide: Boolean, modifier: Modifier, /** Told how high the clock is, in pixels */ high: ((Int) -> Unit)? = null) { val look = cfg.look; val x = look.place % 3; val y = look.place / 3; val now = rememberTime(); val locale = if (malay) Locale("ms", "MY") else Locale.ENGLISH
    val ink = Color(look.ink).let { if (it.alpha == 0f) Color.White else it }; val accent = Color(look.accent).let { if (it.alpha == 0f) tintOf(Tone.DARK).accent else it }
    // A narrow place, such as beside the editor, gets a smaller clock instead of a cut one
    BoxWithConstraints(modifier) { val fit = (maxWidth / 900.dp).coerceIn(.3f, 1f); CompositionLocalProvider(LocalLetter provides Letter(rememberFont(look.font, look.weight), look.size / 100f * (FONT_SIZE[look.font] ?: 1f) * fit, ink, accent)) {
        Column(Modifier.fillMaxSize().graphicsLayer { translationY = look.drop.dp.toPx() }, listOf(Arrangement.Top, Arrangement.Center, Arrangement.Bottom)[y], listOf(Alignment.Start, Alignment.CenterHorizontally, Alignment.End)[x]) { Column(if (high != null) Modifier.onSizeChanged { high(it.height) } else Modifier, horizontalAlignment = listOf(Alignment.Start, Alignment.CenterHorizontally, Alignment.End)[x]) { FaceClock(look, now, locale, true, listOf(TextAlign.Start, TextAlign.Center, TextAlign.End)[x]) } } } } }
/** A small picture of a look, for the choices. */
@Composable
fun LockMini(look: LockLook, picture: String, modifier: Modifier) = Box(modifier.clipToBounds(), Alignment.Center) { LockWall(look.paper, picture, false, small = true); Box(Modifier.fillMaxSize().background(Color(0x26000000)))
    BoxWithConstraints(Modifier.fillMaxSize(), Alignment.Center) { val k = maxWidth.value / 900f; LockTime(LockConfig(look = look.copy(drop = 0, place = 4)), true, Modifier.requiredSize(900.dp, 900.dp * (maxHeight / maxWidth)).graphicsLayer { scaleX = k; scaleY = k }) }
    if (look.depth) LockFront(look.paper, false, true) }

/** The whole lock screen, the same in the editor and in front of the lock. */
@Composable
fun LockFace(cfg: LockConfig, city: String, cut: (LockCut) -> Unit, hold: (() -> Unit)? = null, /** Room taken by the editor at the right */ inset: androidx.compose.ui.unit.Dp = 0.dp, /** The tab that waits behind */ under: ImageBitmap? = null, note: (android.service.notification.StatusBarNotification) -> Unit = {}, open: () -> Unit) { val skin9 = CinematicThemeEngine.now
    val look = cfg.look; val t = tintOf(LocalMods.current.lock.let { if (it == Tone.LIGHT) it else Tone.DARK }); val accent = Color(look.accent).let { if (it.alpha == 0f) tintOf(Tone.DARK).accent else it }
    val now = rememberTime(); val x = look.place % 3
    WeatherUpdates(city)
    val pull = remember { Animatable(0f) }; val scope = rememberCoroutineScope(); val go by rememberUpdatedState(open); val held by rememberUpdatedState(hold)
    val speed = remember { androidx.compose.ui.input.pointer.util.VelocityTracker() }
    // Each identity leaves in its own way: One UI comes nearer and fades, Nothing OS falls apart into dots, the others are lifted off
    fun away() = (-pull.value / 900f).coerceIn(0f, 1f)
    Box(Modifier.fillMaxSize().background(Color.Black).semantics { contentDescription = say("CinematicOS lock screen", "Skrin kunci CinematicOS") }
        .pointerInput(Unit) { detectTapGestures(onLongPress = { held?.invoke() }) }
        .pointerInput(Unit) { detectVerticalDragGestures(onDragEnd = { val v = speed.calculateVelocity().y; scope.launch { if (pull.value < -110.dp.toPx() || v < -900.dp.toPx() && pull.value < -20.dp.toPx()) { pull.animateTo(-size.height.toFloat(), spring(.92f, 300f), v); go(); kotlinx.coroutines.delay(1200) }; pull.animateTo(0f, spring(.72f, 260f)) } }, onDragCancel = { scope.launch { pull.animateTo(0f) } }) { c, d -> c.consume(); speed.addPosition(c.uptimeMillis, c.position); scope.launch { pull.snapTo((pull.value + d).coerceIn(-size.height.toFloat(), 0f)) } } }) {
        // The tab behind comes nearer while the face is lifted off it
        if (under != null) Image(under, null, Modifier.fillMaxSize().graphicsLayer { val p = (-pull.value / size.height).coerceIn(0f, 1f); val s = .84f + .16f * p; scaleX = s; scaleY = s; alpha = .35f + .65f * p; rotationX = 9f * (1f - p); cameraDistance = 14f }, contentScale = ContentScale.FillBounds)
        Box(Modifier.fillMaxSize().then(when (skin9) { Skin.ONEUI -> Modifier.graphicsLayer { val q = away(); scaleX = 1f + .16f * q; scaleY = scaleX; alpha = (1f - q * 1.7f).coerceIn(0f, 1f) }; Skin.NOTHING -> Modifier.sieved { 1f - away() * 1.3f }; else -> Modifier })) {
        Box(Modifier.fillMaxSize().then(if (under == null && skin9 != Skin.IOS || skin9 == Skin.ONEUI || skin9 == Skin.NOTHING) Modifier else Modifier.graphicsLayer { translationY = pull.value; val p = (-pull.value / size.height).coerceIn(0f, 1f); if (p > 0f) { clip = true; shape = RoundedCornerShape((44 * minOf(1f, p * 5f)).dp) } })) { LockWall(look.paper, cfg.picture, cfg.moves); Box(Modifier.fillMaxSize().background(lockShade)) }
        if (look.depth) Box(Modifier.fillMaxSize().graphicsLayer { translationY = if (under != null) pull.value else 0f; alpha = (1f + pull.value / size.height * 3f).coerceIn(0f, 1f) }) { LockFront(look.paper, cfg.moves) }
        // The panes take the glass of the launcher, or one of their own
        val shared = LocalLook.current; val own = if (cfg.glass == 0) shared.copy(style = Style.GLASS) else shared.copy(style = Style.GLASS, kind = GlassKind.entries[cfg.glass - 1])
        CompositionLocalProvider(LocalLook provides own, LocalBehind provides rememberSoft(if (look.paper == "own") (if (cfg.picture.isEmpty()) "room" else "own:" + cfg.picture) else look.paper, Color(0x33000000))) {
        BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.displayCutout).padding(end = inset).graphicsLayer { if (skin9 == Skin.IOS && under == null) translationY = pull.value else if (skin9 != Skin.ONEUI) translationY = pull.value * .3f; if (skin9 != Skin.NOTHING) alpha = 1f + pull.value / size.height * 1.4f }) {
            val wide = maxWidth + inset > maxHeight; Row(Modifier.align(Alignment.TopEnd).padding(horizontal = if (wide) 30.dp else 22.dp, vertical = 14.dp)) { Signs(Color.White, 18.dp, blue = rememberBlue()) }
            LockBody(cfg, wide, inset == 0.dp, cut, note) { go() }
        }
        }
    }}
}
fun cutName(k: LockCut) = when (k) { LockCut.TORCH -> tr("Torch"); LockCut.CAMERA -> say("Camera", "Kamera"); LockCut.MUSIC -> say("Music", "Muzik"); LockCut.CLIMATE -> "Aircond"; LockCut.NONE -> say("None", "Tiada") }

/** The lock screen as it will be, with the settings beside it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LockStudio(cfg: LockConfig, city: String, save: (LockConfig) -> Unit, close: () -> Unit) {
    val c = LocalContext.current; var edit by remember { mutableStateOf(true) }; val look = cfg.look
    fun set(next: LockLook) = save(cfg.copy(look = next))
    val picture = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) runCatching { c.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION); save(cfg.copy(picture = uri.toString(), look = look.copy(back = LockBack.OWN, wall = ""))) } }
    BackHandler { close() }
    Box(Modifier.fillMaxSize()) {
        val screen = androidx.compose.ui.platform.LocalConfiguration.current
        LockFace(cfg, city, {}, { edit = true }, if (edit && screen.screenWidthDp > screen.screenHeightDp) 420.dp else 0.dp) { close() }
        if (edit) PanelTheme { SideSheet(say("Edit lock screen", "Ubah skrin kunci"), close, foot = { OutlinedButton({ edit = false }, Modifier.weight(1f)) { Text(say("See it whole", "Lihat penuh")) }; Button(close, Modifier.weight(1f)) { Text(say("Done", "Selesai")) } }) {
            Opt(say("Your themes", "Tema awak")) { LazyRow(horizontalArrangement = Arrangement.spacedBy(9.dp), flingBehavior = rememberGlide()) {
                itemsIndexed(LOCK_THEMES.map { it.name to it.look } + cfg.saved.mapIndexed { i, k -> say("Look ${i + 1}", "Gaya ${i + 1}") to k }) { i, (name, k) -> Column(Modifier.width(112.dp).clip(RoundedCornerShape(16.dp)).combined({ set(k) }) { if (i >= LOCK_THEMES.size) save(cfg.copy(saved = cfg.saved.filterIndexed { j, _ -> j != i - LOCK_THEMES.size })) }, Arrangement.spacedBy(5.dp), Alignment.CenterHorizontally) {
                    LockMini(k, cfg.picture, Modifier.size(110.dp, 72.dp).clip(RoundedCornerShape(16.dp)).then(if (k == look) Modifier.border(2.5.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(16.dp)) else Modifier))
                    Text(name, maxLines = 1, style = MaterialTheme.typography.labelSmall) } }
                item { Column(Modifier.width(86.dp).clip(RoundedCornerShape(14.dp)).clickable { save(cfg.copy(saved = (cfg.saved + look).takeLast(12))); Toast.makeText(c, say("Saved. Hold it to remove it.", "Disimpan. Tekan lama untuk buang."), Toast.LENGTH_SHORT).show() }, Arrangement.spacedBy(5.dp), Alignment.CenterHorizontally) { Box(Modifier.size(84.dp, 56.dp).clip(RoundedCornerShape(15.dp)).background(LocalContentColor.current.copy(alpha = .1f)), Alignment.Center) { LineIcon("plus") }; Text(say("Save this", "Simpan ini"), style = MaterialTheme.typography.labelSmall) } } } }
            Opt(say("Clock", "Jam")) { LazyRow(horizontalArrangement = Arrangement.spacedBy(9.dp), flingBehavior = rememberGlide()) { itemsIndexed(LockClock.entries) { _, k -> Column(Modifier.width(112.dp).clip(RoundedCornerShape(16.dp)).clickable { set(look.copy(clock = k)) }, Arrangement.spacedBy(5.dp), Alignment.CenterHorizontally) {
                LockMini(look.copy(clock = k, size = 100, depth = false), cfg.picture, Modifier.size(110.dp, 72.dp).clip(RoundedCornerShape(16.dp)).then(if (k == look.clock) Modifier.border(2.5.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(16.dp)) else Modifier)); Text(clockName(k), maxLines = 1, style = MaterialTheme.typography.labelSmall) } } } }
            Opt(say("Digits made of", "Bahan angka")) { Picks(LockInk.entries.map { it to inkName(it) }, look.made) { set(look.copy(made = it)) } }
            Opt(say("Glass of the panes", "Kaca panel")) { Picks(listOf(0 to say("As the launcher", "Ikut launcher"), 1 to "Frosted", 2 to "Clear", 3 to "Tinted"), cfg.glass) { save(cfg.copy(glass = it)) } }
            if (paper(look.paper)?.front == true) Opt(say("Depth", "Kedalaman")) { Picks(listOf(true to say("Picture before the clock", "Gambar di depan jam"), false to say("Off", "Tutup")), look.depth) { set(look.copy(depth = it)) } }
            Opt("Font") { Fonts(look.font) { set(look.copy(font = it)) } }
            Slide(say("Clock size", "Saiz jam"), look.size, 50..160) { set(look.copy(size = it)) }
            Slide(say("Thickness", "Ketebalan"), look.weight, 100..900, "") { set(look.copy(weight = it / 20 * 20)) }
            Opt(say("Clock colour", "Warna jam")) { Colours(INKS.drop(1), look.ink) { set(look.copy(ink = it)) } }
            Opt(say("Accent colour", "Warna aksen")) { Colours(INKS, look.accent) { set(look.copy(accent = it)) } }
            Opt(say("Position", "Kedudukan")) { Column(verticalArrangement = Arrangement.spacedBy(6.dp)) { repeat(3) { r -> Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { repeat(3) { k -> val i = r * 3 + k; Box(Modifier.size(56.dp, 44.dp).clip(RoundedCornerShape(11.dp)).background(if (look.place == i) MaterialTheme.colorScheme.primary else LocalContentColor.current.copy(alpha = .1f)).clickable { set(look.copy(place = i)) }.semantics { contentDescription = say("Place ", "Tempat ") + (i + 1) }) } } } } }
            Slide(say("Move up or down", "Alih atas atau bawah"), look.drop, -120..300, " dp") { set(look.copy(drop = it)) }
            Opt(say("Wallpaper", "Kertas dinding")) { WallChoice(look.paper.let { if (it == "own") "own:" + cfg.picture else it }, { picture.launch(arrayOf("image/*")) }) { set(look.copy(wall = it, back = LockBack.ROOM)) } }
            Opt(say("Wallpaper movement", "Gerakan kertas dinding")) { Picks(listOf(true to say("Slow", "Perlahan"), false to say("Still", "Diam")), cfg.moves) { save(cfg.copy(moves = it)) } }
            Opt("Widget") { FlowRow(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) { LockPart.entries.forEach { p -> Pill(p in cfg.parts, { save(cfg.copy(parts = if (p in cfg.parts) cfg.parts - p else cfg.parts + p)) }) { Text(when (p) { LockPart.WEATHER -> say("Weather", "Cuaca"); LockPart.BATTERY -> say("Battery", "Bateri"); LockPart.MUSIC -> say("Music", "Muzik"); LockPart.BLUETOOTH -> "Bluetooth"; LockPart.DAY -> say("Date", "Tarikh"); LockPart.ALARM -> say("Alarm", "Penggera"); else -> "Aircond" }, style = MaterialTheme.typography.labelLarge) } } } }
            Opt(say("Notifications", "Notifikasi")) { Picks(noteChoices, cfg.notes) { save(cfg.copy(notes = it)) } }
            LockWays(cfg, save)
            Opt(say("Left shortcut", "Pintasan kiri")) { Picks(LockCut.entries.map { it to cutName(it) }, cfg.left) { save(cfg.copy(left = it)) } }
            Opt(say("Right shortcut", "Pintasan kanan")) { Picks(LockCut.entries.map { it to cutName(it) }, cfg.right) { save(cfg.copy(right = it)) } }
        } }
    }
}
val noteChoices get() = listOf(1 to say("Show", "Papar"), 2 to say("Hide the words", "Sorok kandungan"), 0 to say("None", "Tiada"))
@OptIn(ExperimentalFoundationApi::class)
private fun Modifier.combined(click: () -> Unit, hold: () -> Unit) = combinedClickable(onLongClick = hold, onClick = click)

/** Whether the lock screen may come up while another app is in front: Android allows it for an app whose accessibility service runs. */
fun lockReaches(c: Context) = EdgeGuard.enabled(c)
