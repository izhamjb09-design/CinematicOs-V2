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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        setShowWhenLocked(true)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        @Suppress("DEPRECATION") run { window.navigationBarColor = android.graphics.Color.TRANSPARENT; window.statusBarColor = android.graphics.Color.TRANSPARENT }
        val first = kotlinx.coroutines.runBlocking { runCatching { store.data.first() }.getOrNull() }
        Climate.load(first?.get(AIR).orEmpty()); ClimateLink.start(this)
        val cfg = LockConfig.decode(first?.get(LOCK).orEmpty()); val mods = ModConfig.decode(first?.get(MODS).orEmpty()); val sys = SysConfig.decode(first?.get(SYS).orEmpty())
        malay = first?.get(ENGLISH) ?: 0 == 0
        val theme = themes.getOrElse(first?.get(THEME) ?: 0) { themes[0] }; val city = first?.get(WX_CITY).orEmpty(); val player = first?.get(PLAYER).orEmpty()
        setContent {
            BackHandler { }
            MaterialTheme(theme.scheme().calm(theme.top).let { if (sys.accent == 0) it else it.copy(primary = Color(ACCENTS[sys.accent - 1])) }, AppShapes, AppType) {
                CompositionLocalProvider(LocalMods provides mods, LocalSys provides sys) { LockFace(cfg, city, ::cut) { open {} } }
            }
        }
    }
    override fun onWindowFocusChanged(on: Boolean) { super.onWindowFocusChanged(on); if (on) WindowCompat.getInsetsController(window, window.decorView).run { systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE; hide(WindowInsetsCompat.Type.systemBars()) } }
    /** Android opens its own lock; [then] follows only when it was opened. */
    private fun open(then: () -> Unit) {
        val guard = getSystemService(KeyguardManager::class.java)
        if (!guard.isKeyguardLocked) { finish(); overridePendingTransition(0, android.R.anim.fade_out); then(); return }
        guard.requestDismissKeyguard(this, object : KeyguardManager.KeyguardDismissCallback() { override fun onDismissSucceeded() { finish(); then() } })
    }
    private fun cut(k: LockCut) { when (k) {
        // Android has a camera for the lock screen, which shows no pictures from before
        LockCut.CAMERA -> runCatching { startActivity(Intent(if (getSystemService(KeyguardManager::class.java).isKeyguardLocked) android.provider.MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA_SECURE else android.provider.MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)) }.onFailure { Toast.makeText(this, say("No camera app answers", "Tiada app kamera menjawab"), Toast.LENGTH_SHORT).show() }
        LockCut.MUSIC -> open { runCatching { musicSessions(applicationContext)?.firstOrNull()?.sessionActivity?.send() ?: startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
        LockCut.CLIMATE -> Climate.power(this)
        else -> {}
    } }
}

private val nightStars = List(70) { val r = kotlin.random.Random(it * 31 + 7); Triple(r.nextFloat(), r.nextFloat() * .55f, .5f + r.nextFloat()) }
@Composable
fun LockWall(back: LockBack, picture: String, moves: Boolean, modifier: Modifier = Modifier) {
    val live = moves && LocalPerf.current.moving; val drift = remember { Animatable(0f) }; val t = tintOf(Tone.DARK)
    WhileVisible(live) { while (live) { drift.animateTo(1f, tween(26_000, easing = FastOutSlowInEasing)); drift.animateTo(0f, tween(26_000, easing = FastOutSlowInEasing)) } }
    val m = modifier.fillMaxSize().graphicsLayer { val k = if (live) drift.value else 0f; scaleX = 1.03f + .08f * k; scaleY = scaleX; translationX = -size.width * .015f * k; translationY = -size.height * .012f * k }
    if (back == LockBack.OWN && picture.isNotEmpty()) AsyncImage(picture, null, m, contentScale = ContentScale.Crop)
    // The room has the light of the temperature here too
    else if (back == LockBack.ROOM || back == LockBack.OWN) { val s = Climate.state; val on = s.on && s.tinted; val chill = if (on) roomChill(s.share()) else 0f; val warm = if (on) roomWarmth(s.share()) else 0f
        Box(m) { Image(ImageBitmap.imageResource(R.drawable.room), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            roomShade(R.drawable.room_cold, chill > 0f)?.let { if (chill > 0f) Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alpha = chill) }; roomShade(R.drawable.room_hot, warm > 0f)?.let { if (warm > 0f) Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alpha = warm) } } }
    else Canvas(m) { when (back) {
        LockBack.NIGHT -> { drawRect(Brush.verticalGradient(listOf(Color(0xFF0C1330), Color(0xFF2B2C5A), Color(0xFF6A4A6B), Color(0xFF1A1426)))); nightStars.forEach { (x, y, r) -> drawCircle(Color.White.copy(alpha = .75f), r * size.minDimension / 720f, Offset(x * size.width, y * size.height)) }; val o = Offset(size.width * .57f, size.height * .21f); drawCircle(Color(0x30FDF3D7), size.minDimension * .085f, o); drawCircle(Color(0xFFFDF3D7), size.minDimension * .05f, o) }
        LockBack.MIST -> drawRect(Brush.verticalGradient(0f to Color(0xFFCFD8DF), .45f to Color(0xFF8FA0AE), .7f to Color(0xFF4E6070), 1f to Color(0xFF26323C)))
        else -> { drawRect(Color(0xFF0A0C14)); drawRect(Brush.radialGradient(listOf(t.strong, Color.Transparent), Offset(size.width * .15f, size.height * .1f), size.width * .75f)); drawRect(Brush.radialGradient(listOf(t.deep, Color.Transparent), Offset(size.width * .9f, size.height * .95f), size.width * .7f)) }
    } }
}

/** The whole lock screen, the same in the editor and in front of the lock. */
@Composable
fun LockFace(cfg: LockConfig, city: String, cut: (LockCut) -> Unit, hold: (() -> Unit)? = null, /** Room taken by the editor at the right */ inset: androidx.compose.ui.unit.Dp = 0.dp, open: () -> Unit) {
    val look = cfg.look; val t = tintOf(LocalMods.current.lock.let { if (it == Tone.LIGHT) it else Tone.DARK }); val ink = Color(look.ink).let { if (it.alpha == 0f) Color.White else it }; val accent = Color(look.accent).let { if (it.alpha == 0f) tintOf(Tone.DARK).accent else it }
    val locale = if (malay) Locale("ms", "MY") else Locale.ENGLISH; val now = rememberTime(); val x = look.place % 3; val y = look.place / 3
    WeatherUpdates(city)
    val pull = remember { Animatable(0f) }; val scope = rememberCoroutineScope(); val go by rememberUpdatedState(open); val held by rememberUpdatedState(hold)
    Box(Modifier.fillMaxSize().background(Color.Black).semantics { contentDescription = say("CinematicOS lock screen", "Skrin kunci CinematicOS") }
        .pointerInput(Unit) { detectTapGestures(onLongPress = { held?.invoke() }) }
        .pointerInput(Unit) { detectVerticalDragGestures(onDragEnd = { scope.launch { if (pull.value < -90.dp.toPx()) go(); pull.animateTo(0f) } }, onDragCancel = { scope.launch { pull.animateTo(0f) } }) { c, d -> c.consume(); scope.launch { pull.snapTo((pull.value + d).coerceIn(-size.height.toFloat(), 0f)) } } }) {
        LockWall(look.back, cfg.picture, cfg.moves)
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color(0x66000000), .34f to Color.Transparent, .6f to Color.Transparent, 1f to Color(0x99000000))))
        BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.displayCutout).padding(end = inset).graphicsLayer { translationY = pull.value * .4f; alpha = 1f + pull.value / size.height * 1.4f }) {
            val wide = maxWidth + inset > maxHeight; val edge = if (wide) 56.dp else 36.dp
            Row(Modifier.fillMaxWidth().padding(horizontal = edge, vertical = 22.dp), Arrangement.SpaceBetween) { Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { ModIcon("locked", 17.dp, Color.White.copy(alpha = .8f)); Say(say("CinematicOS lock screen", "Skrin kunci CinematicOS"), 14, Color.White.copy(alpha = .8f)) }; StatusMarks(now.format(DateTimeFormatter.ofPattern("HH:mm")), Color.White) }
            CompositionLocalProvider(LocalLetter provides Letter(rememberFont(look.font, look.weight), look.size / 100f * (FONT_SIZE[look.font] ?: 1f), ink, accent)) {
                val side = listOf(Alignment.Start, Alignment.CenterHorizontally, Alignment.End)[x]; val text = listOf(TextAlign.Start, TextAlign.Center, TextAlign.End)[x]
                Column(Modifier.fillMaxSize().padding(horizontal = edge).padding(top = 60.dp, bottom = 190.dp), listOf(Arrangement.Top, Arrangement.Center, Arrangement.Bottom)[y], side) {
                    val date = now.format(DateTimeFormatter.ofPattern("EEEE, d MMMM", locale))
                    when (look.clock) {
                        LockClock.DIGITAL -> { Big(24, date); Big(if (wide) 168 else 150, now.format(DateTimeFormatter.ofPattern("HH:mm")), line = 1f) }
                        LockClock.STACKED -> { Big(160, now.format(DateTimeFormatter.ofPattern("HH")), line = .92f); Big(160, now.format(DateTimeFormatter.ofPattern("mm")), color = accent, line = .92f); Big(24, date) }
                        LockClock.ANALOG -> { Dial(true, ink, accent, Modifier.size((290 * look.size / 100).dp)); Spacer(Modifier.height(10.dp)); Big(24, date) }
                        LockClock.WORDS -> { Big(24, date); Big(82, spokenTime(now.hour, now.minute, malay), Modifier.widthIn(max = 720.dp), lines = 4, line = 1.04f, align = text) }
                        LockClock.SMALL -> { Big(66, now.format(DateTimeFormatter.ofPattern("HH:mm")), line = 1f); Big(17, date) }
                    }
                }
            }
            if (cfg.notes > 0 && inset == 0.dp) { val hide = LocalSys.current.hide; val c = LocalContext.current; val muted = LocalSys.current.muted
                // Android's own choice for messages on a locked screen counts as well
                val open = remember { !c.getSystemService(KeyguardManager::class.java).isDeviceSecure || runCatching { android.provider.Settings.Secure.getInt(c.contentResolver, "lock_screen_allow_private_notifications", 1) }.getOrDefault(0) == 1 }
                val list = MediaListener.active.filter { n -> n.notification.flags and (android.app.Notification.FLAG_ONGOING_EVENT or android.app.Notification.FLAG_FOREGROUND_SERVICE or android.app.Notification.FLAG_GROUP_SUMMARY) == 0 && n.packageName !in muted && n.notification.visibility != android.app.Notification.VISIBILITY_SECRET && !n.notification.extras.containsKey(android.app.Notification.EXTRA_MEDIA_SESSION) }
                Column((if (!wide) Modifier.align(Alignment.Center).fillMaxWidth().padding(horizontal = edge) else Modifier.align(if (x == 2) Alignment.TopStart else Alignment.TopEnd).padding(horizontal = edge).padding(top = 86.dp).width(330.dp)), Arrangement.spacedBy(10.dp)) {
                    list.take(3).forEach { n -> val from = remember(n.key) { senderOf(c, n) }; val secret = cfg.notes == 2 || hide == 2 || !open && n.notification.visibility != android.app.Notification.VISIBILITY_PUBLIC
                        Column(Modifier.fillMaxWidth().glass(t).padding(horizontal = 16.dp, vertical = 12.dp)) { Say(if (secret) from.name else n.notification.extras.getCharSequence("android.title")?.toString().orEmpty().ifEmpty { from.name }, 15, t.ink, weight = FontWeight.SemiBold); Say(if (secret) say("1 new message", "1 mesej baharu") else n.notification.extras.getCharSequence("android.text")?.toString().orEmpty(), 14, t.ink, lines = 2) } }
                    if (list.size > 3) Say(say("${list.size - 3} more", "${list.size - 3} lagi"), 14, Color.White, Modifier.padding(start = 6.dp))
                } }
            Row(Modifier.align(Alignment.BottomStart).padding(horizontal = edge).padding(bottom = 104.dp).fillMaxWidth().horizontalScroll(rememberScrollState()), Arrangement.spacedBy(12.dp)) { cfg.parts.sorted().forEach { Part(it, t) } }
            listOf(cfg.left to Alignment.BottomStart, cfg.right to Alignment.BottomEnd).forEach { (k, at) -> if (k != LockCut.NONE) { val quick = if (k == LockCut.TORCH) rememberQuick().torch else null
                Box(Modifier.align(at).padding(horizontal = edge, vertical = 26.dp).size(58.dp).clip(CircleShape).background(if (quick?.on == true) accent else Color(0x990D1018)).clickable { if (quick != null) quick.click() else cut(k) }.semantics { contentDescription = cutName(k) }, Alignment.Center) { ModIcon(when (k) { LockCut.TORCH -> "torch"; LockCut.CAMERA -> "camera"; LockCut.MUSIC -> "music"; else -> "snow" }, 27.dp, if (quick?.on == true) Color(0xFF14161D) else Color.White) } } }
            Column(Modifier.align(Alignment.BottomCenter).padding(bottom = 22.dp).clip(RoundedCornerShape(20.dp)).clickable { go() }.padding(horizontal = 40.dp, vertical = 8.dp), Arrangement.spacedBy(9.dp), Alignment.CenterHorizontally) { Box(Modifier.size(132.dp, 5.dp).clip(CircleShape).background(Color(0xCCFFFFFF))); Say(say("Swipe up to open", "Leret ke atas untuk buka"), 14, Color(0xE6FFFFFF)) }
        }
    }
}
private fun Modifier.glass(t: Tint) = clip(RoundedCornerShape(24.dp)).background(Brush.linearGradient(if (t.light) listOf(Color(0xE0FFFFFF), Color(0xC0F4EFE8)) else listOf(Color(0x8C6A6775), Color(0xB32A2833), Color(0xB31D1B24)))).border(1.dp, if (t.light) Color(0xD9FFFFFF) else Color(0x4DFFFFFF), RoundedCornerShape(24.dp))
@Composable
private fun Part(p: LockPart, t: Tint) {
    val c = LocalContext.current
    @Composable fun card(icon: @Composable () -> Unit, a: String, b: String, more: @Composable () -> Unit = {}) = Row(Modifier.glass(t).heightIn(min = 66.dp).padding(horizontal = 18.dp, vertical = 11.dp), Arrangement.spacedBy(13.dp), Alignment.CenterVertically) { icon(); Column { Say(a, 17, t.ink, Modifier.widthIn(max = 220.dp), FontWeight.SemiBold); if (b.isNotEmpty()) Say(b, 14, t.ink, Modifier.widthIn(max = 220.dp)) }; more() }
    when (p) {
        LockPart.WEATHER -> currentWeather?.let { w -> card({ ModIcon(skyIcon(w.code, w.day), 36.dp, t.ink, 1.5f) }, "${Math.round(w.temperature)}° ${skyName(w.code)}", w.place) }
        LockPart.BATTERY -> { val b = rememberCharge(); card({ LineIcon("battery", t.ink, 30.dp) }, "${b.percent ?: "?"}%", if (b.charging == true) say("Charging", "Mengecas") else say("On battery", "Guna bateri")) }
        LockPart.MUSIC -> rememberNowPlaying()?.let { s -> card({ CoverArt(s, Modifier.size(42.dp).clip(RoundedCornerShape(12.dp)), t.ink) }, s.title, s.artist) { Row { listOf(Triple("prev", say("Previous", "Sebelumnya")) { s.previous() }, Triple(if (s.playing) "pause" else "play", if (s.playing) say("Pause", "Jeda") else say("Play", "Main")) { s.toggle() }, Triple("next", say("Next", "Seterusnya")) { s.next() }).forEach { (i, n, f) -> Box(Modifier.size(42.dp).clip(CircleShape).clickable { f() }.semantics { contentDescription = n }, Alignment.Center) { LineIcon(i, t.ink, 23.dp) } } } } }
        LockPart.BLUETOOTH -> { val q = rememberQuick().bluetooth; card({ LineIcon("bluetooth", t.ink, 28.dp) }, "Bluetooth", if (q.on) say("On", "Hidup") else say("Off", "Mati")) }
        LockPart.CLIMATE -> { val s = Climate.state; card({ ModIcon(modeIcon(s.mode), 32.dp, t.ink, 1.6f) }, if (s.on) "${s.degrees}° ${modeName(s.mode)}" else say("Aircond off", "Aircond tutup"), Climate.note.ifEmpty { ClimateLink.short }) }
    }
}
fun cutName(k: LockCut) = when (k) { LockCut.TORCH -> tr("Torch"); LockCut.CAMERA -> say("Camera", "Kamera"); LockCut.MUSIC -> say("Music", "Muzik"); LockCut.CLIMATE -> "Aircond"; LockCut.NONE -> say("None", "Tiada") }

/** The lock screen as it will be, with the settings beside it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LockStudio(cfg: LockConfig, city: String, save: (LockConfig) -> Unit, close: () -> Unit) {
    val c = LocalContext.current; var edit by remember { mutableStateOf(true) }; val look = cfg.look
    fun set(next: LockLook) = save(cfg.copy(look = next))
    val picture = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) runCatching { c.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION); save(cfg.copy(picture = uri.toString(), look = look.copy(back = LockBack.OWN))) } }
    BackHandler { close() }
    Box(Modifier.fillMaxSize()) {
        val screen = androidx.compose.ui.platform.LocalConfiguration.current
        LockFace(cfg, city, {}, { edit = true }, if (edit && screen.screenWidthDp > screen.screenHeightDp) 420.dp else 0.dp) { close() }
        if (edit) PanelTheme { SideSheet(say("Edit lock screen", "Ubah skrin kunci"), close, foot = { OutlinedButton({ edit = false }, Modifier.weight(1f)) { Text(say("See it whole", "Lihat penuh")) }; Button(close, Modifier.weight(1f)) { Text(say("Done", "Selesai")) } }) {
            Opt(say("Your themes", "Tema awak")) { LazyRow(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                val names = listOf(say("Bedroom", "Bilik"), say("Night", "Malam"), say("Mist", "Kabus"), say("Colours", "Warna"))
                itemsIndexed(LOCK_THEMES + cfg.saved) { i, k -> Column(Modifier.width(86.dp).clip(RoundedCornerShape(14.dp)).combined({ set(k) }) { if (i >= LOCK_THEMES.size) save(cfg.copy(saved = cfg.saved.filterIndexed { j, _ -> j != i - LOCK_THEMES.size })) }, Arrangement.spacedBy(5.dp), Alignment.CenterHorizontally) {
                    Box(Modifier.size(84.dp, 56.dp).clip(RoundedCornerShape(15.dp)).then(if (k == look) Modifier.border(2.5.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(15.dp)) else Modifier), Alignment.Center) { LockWall(k.back, cfg.picture, false); Text("12:45", color = Color(k.ink), style = TextStyle(fontFamily = rememberFont(k.font, k.weight), fontSize = (20 * (FONT_SIZE[k.font] ?: 1f)).sp)) }
                    Text(names.getOrNull(i) ?: say("Look ${i - 3}", "Gaya ${i - 3}"), style = MaterialTheme.typography.labelSmall) } }
                item { Column(Modifier.width(86.dp).clip(RoundedCornerShape(14.dp)).clickable { save(cfg.copy(saved = (cfg.saved + look).takeLast(12))); Toast.makeText(c, say("Saved. Hold it to remove it.", "Disimpan. Tekan lama untuk buang."), Toast.LENGTH_SHORT).show() }, Arrangement.spacedBy(5.dp), Alignment.CenterHorizontally) { Box(Modifier.size(84.dp, 56.dp).clip(RoundedCornerShape(15.dp)).background(LocalContentColor.current.copy(alpha = .1f)), Alignment.Center) { LineIcon("plus") }; Text(say("Save this", "Simpan ini"), style = MaterialTheme.typography.labelSmall) } } } }
            Opt(say("Clock", "Jam")) { Picks(listOf(LockClock.DIGITAL to "Digital", LockClock.STACKED to say("Stacked", "Bertingkat"), LockClock.ANALOG to "Analog", LockClock.WORDS to say("In words", "Perkataan"), LockClock.SMALL to say("Small", "Kecil")), look.clock) { set(look.copy(clock = it)) } }
            Opt("Font") { Fonts(look.font) { set(look.copy(font = it)) } }
            Slide(say("Clock size", "Saiz jam"), look.size, 50..140) { set(look.copy(size = it)) }
            Opt(say("Thickness", "Ketebalan")) { Picks(WEIGHTS.map { it.first to say(it.second.first, it.second.second) }, look.weight) { set(look.copy(weight = it)) } }
            Opt(say("Clock colour", "Warna jam")) { Colours(INKS.drop(1), look.ink) { set(look.copy(ink = it)) } }
            Opt(say("Accent colour", "Warna aksen")) { Colours(INKS, look.accent) { set(look.copy(accent = it)) } }
            Opt(say("Position", "Kedudukan")) { Column(verticalArrangement = Arrangement.spacedBy(6.dp)) { repeat(3) { r -> Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { repeat(3) { k -> val i = r * 3 + k; Box(Modifier.size(56.dp, 44.dp).clip(RoundedCornerShape(11.dp)).background(if (look.place == i) MaterialTheme.colorScheme.primary else LocalContentColor.current.copy(alpha = .1f)).clickable { set(look.copy(place = i)) }.semantics { contentDescription = say("Place ", "Tempat ") + (i + 1) }) } } } } }
            Opt(say("Wallpaper", "Kertas dinding")) { Picks(listOf(LockBack.ROOM to say("Bedroom", "Bilik"), LockBack.NIGHT to say("Night", "Malam"), LockBack.MIST to say("Mist", "Kabus"), LockBack.THEME to say("Theme colours", "Warna tema"), LockBack.OWN to say("Your picture", "Gambar awak")), look.back) { if (it == LockBack.OWN) picture.launch(arrayOf("image/*")) else set(look.copy(back = it)) } }
            Opt(say("Wallpaper movement", "Gerakan kertas dinding")) { Picks(listOf(true to say("Slow", "Perlahan"), false to say("Still", "Diam")), cfg.moves) { save(cfg.copy(moves = it)) } }
            Opt("Widget") { FlowRow(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) { LockPart.entries.forEach { p -> Pill(p in cfg.parts, { save(cfg.copy(parts = if (p in cfg.parts) cfg.parts - p else cfg.parts + p)) }) { Text(when (p) { LockPart.WEATHER -> say("Weather", "Cuaca"); LockPart.BATTERY -> say("Battery", "Bateri"); LockPart.MUSIC -> say("Music", "Muzik"); LockPart.BLUETOOTH -> "Bluetooth"; else -> "Aircond" }, style = MaterialTheme.typography.labelLarge) } } } }
            Opt(say("Notifications", "Notifikasi")) { Picks(noteChoices, cfg.notes) { save(cfg.copy(notes = it)) } }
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
