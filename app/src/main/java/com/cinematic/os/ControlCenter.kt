package com.cinematic.os

import android.app.NotificationManager
import android.bluetooth.BluetoothManager
import android.content.ComponentName
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.MediaRouter
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.provider.MediaStore
import android.provider.Settings
import android.telephony.TelephonyManager
import android.view.PixelCopy
import android.widget.Toast
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.ui.input.pointer.PointerEventTimeoutCancellationException
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.style.TextAlign
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.layout.layoutId
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateOffsetAsState
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.datastore.preferences.core.edit
import kotlinx.coroutines.withContext

private fun toast(context: Context, text: String) = Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
private val SIGNAL = Color(0xFF2F7FE6)
private val GREEN get() = CinematicThemeEngine.good
private val SKY = Color(0xFF55A2FF)
/** Keys only HarmonyOS may switch; a press shows their state and the way to its page. */
private val SYSTEM_KEYS = setOf("plane", "location", "hotspot", "eye")
private val MINI_KEYS = SYSTEM_KEYS + setOf("dark", "rotate", "silent")

/** Text that grows with the panel, so the layout is the same on every screen. */
@Composable
private fun Words(text: String, part: Float, modifier: Modifier = Modifier, bold: Boolean = false, color: Color = Color.White, lines: Int = 1) {
    // Never smaller than comfortable reading size on a small panel
    val size = with(LocalDensity.current) { maxOf(LocalGlass.current.unit * part, 11.5.dp).toSp() }
    Text(text, modifier, color, size, fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal, lineHeight = size * 1.2f, maxLines = lines, overflow = TextOverflow.Ellipsis)
}

/** A round key. [pane] keys are glass of their own, the others sit on a pane. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Key(icon: String, name: String, size: Dp, on: Color? = null, tint: Color = Color.White, pane: Boolean = false, hold: (() -> Unit)? = null, click: () -> Unit) {
    val moves = LocalMoves.current
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) moves.press - .02f else 1f, moves.quick(), label = "press")
    // On and off flow into each other
    val face by animateColorAsState(on ?: Color.White.copy(alpha = .1f), moves.quick(), label = "face")
    val base = Modifier.size(size).graphicsLayer { scaleX = scale; scaleY = scale }
    val rim = Brush.linearGradient(listOf(Color.White.copy(alpha = .5f), Color.White.copy(alpha = .06f), Color.White.copy(alpha = .3f)))
    Box((if (pane && on == null) base.glassPane(size / 2) else base.clip(CircleShape).background(face).border(1.dp, rim, CircleShape))
        .combinedClickable(source, null, onLongClick = hold, onClick = click).semantics { contentDescription = name }, Alignment.Center) { GlassIcon(icon, size * .46f, tint) }
}

/** Drag anywhere on the bar. The value follows the finger, a tap jumps to that place, holding opens the details. */
@Composable
private fun GlassSlider(icon: String, name: String, value: Float, upright: Boolean, modifier: Modifier, hold: () -> Unit, number: Boolean = !upright, /** A bright fill */ solid: Boolean = false, change: (Float, Boolean) -> Unit) {
    val moves = LocalMoves.current
    val unit = LocalGlass.current.unit
    val now by rememberUpdatedState(value)
    val send by rememberUpdatedState { v: Float, done: Boolean -> change(v, done); if (done) SoundEngine.play(Fx.SLIDE) }
    val open by rememberUpdatedState(hold)
    var at by remember { mutableFloatStateOf(0f) }
    var held by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (held && moves.travels) 1.02f else 1f, moves.quick(), label = "hold")
    val shown by animateFloatAsState(value, if (moves.still) snap() else spring(Spring.DampingRatioNoBouncy, Spring.StiffnessHigh), label = "value")
    Box(modifier.graphicsLayer { scaleX = scale; scaleY = scale }.glassPane(unit / 2).semantics { contentDescription = "$name ${(value * 100).roundToInt()}%"; progressBarRangeInfo = ProgressBarRangeInfo(value.coerceIn(0f, 1f), 0f..1f); setProgress { v -> send(v.coerceIn(0f, 1f), true); true } }
        .pointerInput(upright) { detectTapGestures(onLongPress = { open() }) { send((if (upright) 1f - it.y / size.height else it.x / size.width).coerceIn(0f, 1f), true) } }
        .pointerInput(upright) {
            detectDragGestures(onDragStart = { held = true; at = now }, onDragEnd = { held = false; send(at, true) }, onDragCancel = { held = false; send(at, true) }) { c, d ->
                c.consume()
                at = (at + if (upright) -d.y / size.height else d.x / size.width).coerceIn(0f, 1f)
                send(at, false)
            }
        }.drawBehind {
            val fill = Color.White.copy(alpha = if (solid) .92f else .42f)
            if (upright) drawRect(fill, Offset(0f, size.height * (1 - shown)), androidx.compose.ui.geometry.Size(size.width, size.height * shown))
            else drawRect(fill, size = androidx.compose.ui.geometry.Size(size.width * shown, size.height))
        }) {
        GlassIcon(icon, if (solid) 28.dp else unit * .42f, if (solid && value > .2f) Color(0xFF3A4260) else Color.White, modifier = if (upright) Modifier.align(Alignment.BottomCenter).padding(bottom = unit * .29f) else Modifier.align(Alignment.CenterStart).padding(start = unit * .29f))
        if (number) Words("${(value * 100).roundToInt()}%", .19f, Modifier.align(Alignment.CenterEnd).padding(end = unit * .3f), bold = held)
    }
}

@Composable
private fun Line(icon: String, name: String, state: String, on: Color? = null, click: () -> Unit) {
    val u = LocalGlass.current.unit
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(u * .3f)).clickable(onClick = click).padding(u * .06f), Arrangement.spacedBy(u * .16f), Alignment.CenterVertically) {
        Box(Modifier.size(u * .62f).clip(CircleShape).background(on ?: Color.White.copy(alpha = .14f)), Alignment.Center) { GlassIcon(icon, u * .3f) }
        Column(Modifier.weight(1f)) {
            Words(name, .18f, bold = true)
            if (state.isNotEmpty()) Words(state, .145f, color = Color.White.copy(alpha = .72f))
        }
        GlassIcon("right", u * .2f, Color.White.copy(alpha = .6f))
    }
}

internal class Tool(val icon: String, val name: String, val on: Color?, val state: String, val able: Boolean = true)
fun tileIcon(id: String) = when (id) { "hotspot" -> "hub"; "silent" -> "mute"; "eye" -> "sun"; "dark" -> "focus"; else -> id }
fun tileName(id: String) = when (id) {
    "wifi" -> "Wi-Fi"; "bluetooth" -> "Bluetooth"; "plane" -> say("Airplane mode", "Mod pesawat"); "rotate" -> say("Auto-rotate", "Auto putar"); "cast" -> say("Screen cast", "Siaran skrin"); "torch" -> say("Flashlight", "Lampu suluh")
    "camera" -> say("Camera", "Kamera"); "bell" -> say("Notifications", "Notifikasi"); "timer" -> say("Timer", "Pemasa"); "record" -> say("Screen recording", "Rakam skrin"); "screenshot" -> say("Screenshot", "Tangkap skrin")
    "focus" -> say("Do Not Disturb", "Jangan Ganggu"); "battery" -> say("Battery saver", "Penjimat bateri"); "location" -> say("Location", "Lokasi"); "hotspot" -> "Hotspot"; "silent" -> say("Silent", "Senyap"); "eye" -> say("Eye comfort", "Selesa mata"); "dark" -> say("Dark mode", "Mod gelap"); else -> "Equalizer"
}

/** Everything the panel shows that can change outside the launcher, in one line of text. */
private fun panelPrint(c: Context): String {
    fun <T> read(f: () -> T): Any? = runCatching(f).getOrNull()
    val audio = c.getSystemService(AudioManager::class.java); val notes = c.getSystemService(NotificationManager::class.java); val r = c.contentResolver
    val net = read { c.getSystemService(ConnectivityManager::class.java).let { m -> m.getNetworkCapabilities(m.activeNetwork)?.let { "${it.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)}${it.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)}" } } }
    // Songs report their own changes; only the running time has to be drawn again
    val song = if (Players.list.orEmpty().any { it.playing }) android.os.SystemClock.elapsedRealtime() / 700 else 0L
    return listOf(read { c.applicationContext.getSystemService(WifiManager::class.java).isWifiEnabled }, read { c.getSystemService(BluetoothManager::class.java).adapter?.isEnabled }, net,
        read { c.getSystemService(TelephonyManager::class.java).simState }, read { Settings.Global.getInt(r, Settings.Global.AIRPLANE_MODE_ON, 0) }, read { Settings.System.getInt(r, Settings.System.ACCELEROMETER_ROTATION, 0) },
        read { Settings.System.getInt(r, Settings.System.SCREEN_BRIGHTNESS_MODE, 0) }, read { Settings.System.getInt(r, Settings.System.SCREEN_BRIGHTNESS, 0) }, read { Settings.System.canWrite(c) }, notes.currentInterruptionFilter, notes.isNotificationPolicyAccessGranted,
        read { c.getSystemService(PowerManager::class.java).isPowerSaveMode }, read { c.getSystemService(android.location.LocationManager::class.java).isLocationEnabled }, read { Settings.Secure.getString(r, "enabled_notification_listeners") },
        listOf(AudioManager.STREAM_MUSIC, AudioManager.STREAM_NOTIFICATION, AudioManager.STREAM_ALARM, AudioManager.STREAM_RING).map { read { audio.getStreamVolume(it) } }, read { audio.isStreamMute(AudioManager.STREAM_MUSIC) }, read { audio.ringerMode },
        read { audioOutputs(c).joinToString { it.name } }, read { audio.isBluetoothA2dpOn }, ToolClock.timerEnd > 0, song).joinToString(";")
}

/** Saves a picture of the launcher window only. Android does not let an app capture other apps this way. */
private fun captureLauncher(activity: ComponentActivity) {
    val view = activity.window.decorView
    if (view.width == 0) return
    val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
    val main = Handler(Looper.getMainLooper())
    PixelCopy.request(activity.window, bitmap, { result ->
        val saved = result == PixelCopy.SUCCESS && runCatching {
            val resolver = activity.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, "CinematicOS_${System.currentTimeMillis()}.png")
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/CinematicOS")
            }
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)!!
            resolver.openOutputStream(uri)!!.use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }.getOrDefault(false)
        toast(activity, if (saved) say("Saved to Pictures/CinematicOS", "Disimpan ke Pictures/CinematicOS") else say("Screenshot failed", "Tangkapan skrin gagal"))
    }, main)
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ControlCenter(ctl: Sheet, soft: ImageBitmap?, layout: CcLayout, save: (CcLayout) -> Unit, screen: ImageBitmap?, openTheater: () -> Unit, notifications: () -> Unit, hub: () -> Unit, timer: () -> Unit, search: () -> Unit, close: () -> Unit) { val skinNow = LocalLook.current.skin
    val context = LocalContext.current
    val openPanel = LocalOpenPanel.current
    // Over another app there is no activity of the launcher, only the strip of [EdgeGuard]
    val activity = context as? ComponentActivity
    val audio = remember { context.getSystemService(AudioManager::class.java) }
    val alerts = remember { context.getSystemService(NotificationManager::class.java) }
    val camera = remember { context.getSystemService(CameraManager::class.java) }
    val perf = LocalPerf.current
    val sys = LocalSys.current
    val moves = LocalMoves.current
    val tap = rememberTick()
    val BLUE = if (sys.accent > 0) lerp(Color(ACCENTS[sys.accent - 1]), Color.Black, .38f) else SIGNAL
    var tick by remember { mutableIntStateOf(0) }
    var torch by remember { mutableStateOf(false) }
    // "" is the panel itself; otherwise the pane that is opened wide
    var page by rememberSaveable { mutableStateOf("") }
    val minis = remember { Minis() }; var edit by remember { mutableStateOf(false) }
    fun back() { if (minis.open != null) minis.open = null else if (page.isNotEmpty()) page = "" else if (edit) edit = false else close() }
    BackHandler(ctl.goal > 0) { back() }
    LaunchedEffect(ctl.goal) { if (ctl.goal < 2) edit = false }
    // Looks at the tablet away from the drawing thread, and draws again only when something on this panel changed
    WhileVisible(perf.updateFactor) {
        var last = ""
        while (true) {
            val now = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { panelPrint(context) }
            if (now != last) { last = now; tick++ }
            delay(800L * perf.updateFactor)
        }
    }

    fun go(intent: Intent) = runCatching { context.startActivity(intent) }.isSuccess
    fun go(action: String, own: Boolean = false) {
        if (!go(Intent(action).apply { if (own) data = Uri.parse("package:${context.packageName}") })) toast(context, say("Not available on this device", "Tidak tersedia pada peranti ini"))
    }
    val record = if (activity == null) null else rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        result.data?.let { ScreenRecorder.start(context.applicationContext, result.resultCode, it); close() }
    }

    // tick re-reads the tablet's real state, so changes made elsewhere show up
    tick
    val resolver = context.contentResolver
    val unknown = say("Not available", "Tidak tersedia")
    fun onOff(v: Boolean?) = if (v == null) unknown else if (v) say("On", "Hidup") else say("Off", "Mati")
    val canWrite = Settings.System.canWrite(context)
    val wifi = runCatching { context.applicationContext.getSystemService(WifiManager::class.java).isWifiEnabled }.getOrNull()
    val bluetooth = runCatching { context.getSystemService(BluetoothManager::class.java).adapter?.isEnabled }.getOrNull()
    val airplane = Settings.Global.getInt(resolver, Settings.Global.AIRPLANE_MODE_ON, 0) == 1
    val net = context.getSystemService(ConnectivityManager::class.java).let { cm -> cm.getNetworkCapabilities(cm.activeNetwork) }
    val internet = net?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
    val sim = runCatching { context.getSystemService(TelephonyManager::class.java).simState == TelephonyManager.SIM_STATE_READY }.getOrDefault(false)
    val mobile = net?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true
    val rotate = Settings.System.getInt(resolver, Settings.System.ACCELEROMETER_ROTATION, 0) == 1
    val dnd = alerts.currentInterruptionFilter.let { it != NotificationManager.INTERRUPTION_FILTER_ALL && it != NotificationManager.INTERRUPTION_FILTER_UNKNOWN }
    val saverOn = context.getSystemService(PowerManager::class.java).isPowerSaveMode
    val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).toFloat()
    val realVolume = if (audio.isStreamMute(AudioManager.STREAM_MUSIC)) 0f else audio.getStreamVolume(AudioManager.STREAM_MUSIC) / max
    var volumeDrag by remember { mutableStateOf<Float?>(null) }
    val volume = volumeDrag ?: realVolume
    fun loud(v: Float, done: Boolean) {
        volumeDrag = if (done) null else v
        runCatching {
            if (v > 0 && audio.isStreamMute(AudioManager.STREAM_MUSIC)) audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_UNMUTE, 0)
            audio.setStreamVolume(AudioManager.STREAM_MUSIC, (v * max).roundToInt(), 0)
        }
        if (done) { if (audio.isVolumeFixed) toast(context, say("This output has a fixed volume", "Output ini mempunyai kelantangan tetap")); tick++ }
    }
    val autoLight = Settings.System.getInt(resolver, Settings.System.SCREEN_BRIGHTNESS_MODE, 0) == 1
    var lightDrag by remember { mutableStateOf<Float?>(null) }
    // Without Android's permission only this window is changed
    val ownLight = activity?.window?.attributes?.screenBrightness ?: -1f
    val bright = lightDrag ?: if (!canWrite && ownLight >= 0) ownLight else Settings.System.getInt(resolver, Settings.System.SCREEN_BRIGHTNESS, 128) / 255f
    var told by rememberSaveable { mutableStateOf(false) }
    fun light(v: Float, done: Boolean) {
        val b = v.coerceIn(.02f, 1f)
        lightDrag = if (done) null else b
        if (Settings.System.canWrite(context)) runCatching {
            Settings.System.putInt(resolver, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
            Settings.System.putInt(resolver, Settings.System.SCREEN_BRIGHTNESS, (b * 255).roundToInt().coerceAtLeast(1))
        } else if (activity != null) activity.window.attributes = activity.window.attributes.apply { screenBrightness = b } else if (done) { context.startActivity(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, android.net.Uri.parse("package:" + context.packageName)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); close() }
        if (done) { if (!Settings.System.canWrite(context) && !told) { told = true; toast(context, say("Only inside CinematicOS. Hold the bar to allow it for the whole tablet.", "Dalam CinematicOS sahaja. Tekan lama bar untuk benarkan seluruh tablet.")) }; tick++ }
    }
    val flashId = remember {
        runCatching { camera.cameraIdList.firstOrNull { camera.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true } }.getOrNull()
    }
    DisposableEffect(flashId) {
        val callback = object : CameraManager.TorchCallback() {
            override fun onTorchModeChanged(cameraId: String, enabled: Boolean) { if (cameraId == flashId) torch = enabled }
        }
        camera.registerTorchCallback(callback, Handler(Looper.getMainLooper()))
        onDispose { camera.unregisterTorchCallback(callback) }
    }
    val listener = Settings.Secure.getString(resolver, "enabled_notification_listeners").orEmpty().contains(context.packageName + "/")
    val now = rememberPlaying()
    val player = now.player
    val said = now.said
    // The route Android itself uses for media at this moment
    val route = runCatching { context.getSystemService(MediaRouter::class.java).getSelectedRoute(MediaRouter.ROUTE_TYPE_LIVE_AUDIO) }.getOrNull()
    val wireless = route?.deviceType == MediaRouter.RouteInfo.DEVICE_TYPE_BLUETOOTH || audio.isBluetoothA2dpOn
    val outputs = audioOutputs(context)
    val output = if (wireless) outputs.firstOrNull { it.link == Link.BLUETOOTH }?.name ?: route?.name?.toString().orEmpty() else say("Tablet speaker", "Speaker tablet").takeIf { outputs.none { o -> o.link == Link.WIRED || o.link == Link.USB } } ?: route?.name?.toString().orEmpty()
    fun chooseOutput() {
        if (!go(Intent("com.android.settings.panel.action.MEDIA_OUTPUT").putExtra("com.android.settings.panel.extra.PACKAGE_NAME", player?.packageName ?: context.packageName))) { openPanel("sound") }
    }
    fun wifiPanel() = go(Settings.Panel.ACTION_WIFI)
    fun hotspot() { if (!go(Intent().setClassName("com.android.settings", "com.android.settings.TetherSettings"))) go(Settings.ACTION_WIRELESS_SETTINGS) }

    val place = runCatching { context.getSystemService(android.location.LocationManager::class.java).isLocationEnabled }.getOrNull()
    val zen = alerts.isNotificationPolicyAccessGranted
    val darkNow = MaterialTheme.colorScheme.background.luminance() < .5f; val saving = rememberCoroutineScope()
    val permit = say("Needs permission", "Perlu izin")
    val opens = say("Opens settings", "Buka tetapan")
    val none = say("Not on this tablet", "Tiada pada tablet ini")
    /** The state comes from the tablet. A tile Android lets nobody switch says that it opens the settings. */
    fun tool(id: String): Tool {
        val on = Color.White.copy(alpha = .92f)
        fun made(lit: Color?, state: String, able: Boolean = true) = Tool(tileIcon(id), tileName(id), lit, state, able)
        return when (id) {
            "wifi" -> made(BLUE.takeIf { wifi == true }, onOff(wifi), wifi != null)
            "bluetooth" -> made(BLUE.takeIf { bluetooth == true }, onOff(bluetooth), bluetooth != null)
            "plane" -> made(Color(0xFFFF9F0A).takeIf { airplane }, onOff(airplane))
            "rotate" -> made(on.takeIf { rotate }, if (!canWrite) permit else onOff(rotate))
            "cast" -> made(null, opens)
            "torch" -> made(on.takeIf { torch }, if (flashId == null) none else onOff(torch), flashId != null)
            "camera" -> made(null, say("Open", "Buka"), context.packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_CAMERA_ANY))
            "bell" -> made(null, "${MediaListener.active.size}")
            "timer" -> made(on.takeIf { ToolClock.timerEnd > 0 }, onOff(ToolClock.timerEnd > 0))
            "record" -> made(Color(0xFFE5484D).takeIf { ScreenRecorder.running }, if (ScreenRecorder.running) say("Recording", "Sedang merakam") else say("Ready", "Sedia"))
            "screenshot" -> made(null, say("Launcher only", "Launcher sahaja"))
            "focus" -> made(on.takeIf { dnd }, if (!zen) permit else onOff(dnd))
            "battery" -> made(on.takeIf { saverOn }, onOff(saverOn))
            "location" -> made(BLUE.takeIf { place == true }, onOff(place), place != null)
            "hotspot" -> made(null, opens)
            "eye" -> made(null, opens)
            "dark" -> made(on.takeIf { darkNow }, onOff(darkNow))
            "silent" -> made(on.takeIf { audio.ringerMode == AudioManager.RINGER_MODE_SILENT }, if (!zen) permit else onOff(audio.ringerMode == AudioManager.RINGER_MODE_SILENT))
            else -> made(null, "")
        }
    }
    fun act(id: String) {
        tap()
        when (id) {
            "wifi" -> wifiPanel()
            "bluetooth" -> toggleBluetooth(context, openPanel)
            "plane" -> go(Settings.ACTION_AIRPLANE_MODE_SETTINGS)
            "location" -> go(Settings.ACTION_LOCATION_SOURCE_SETTINGS)
            "hotspot" -> hotspot()
            "eye" -> go(Settings.ACTION_DISPLAY_SETTINGS)
            "dark" -> saving.launch { context.applicationContext.store.edit { it[GLASS] = GlassLook.decode(it[GLASS].orEmpty()).toned(if (darkNow) Shade.LIGHT else Shade.DARK).encode() } }
            "silent" -> if (!alerts.isNotificationPolicyAccessGranted) { toast(context, say("Android needs your permission first", "Android perlukan izin anda dahulu")); go(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS) } else runCatching { audio.ringerMode = if (audio.ringerMode == AudioManager.RINGER_MODE_SILENT) AudioManager.RINGER_MODE_NORMAL else AudioManager.RINGER_MODE_SILENT }
            "rotate" -> if (Settings.System.canWrite(context)) Settings.System.putInt(resolver, Settings.System.ACCELEROMETER_ROTATION, if (Settings.System.getInt(resolver, Settings.System.ACCELEROMETER_ROTATION, 0) == 1) 0 else 1) else { toast(context, say("Android needs your permission first", "Android perlukan izin anda dahulu")); go(Settings.ACTION_MANAGE_WRITE_SETTINGS, true) }
            "cast" -> go(Settings.ACTION_CAST_SETTINGS)
            "torch" -> if (flashId == null) toast(context, say("This tablet has no flashlight", "Tablet ini tiada lampu suluh")) else if (runCatching { camera.setTorchMode(flashId, !torch) }.isFailure) toast(context, say("The camera is in use", "Kamera sedang digunakan"))
            "camera" -> if (!go(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA))) toast(context, unknown)
            "bell" -> { close(); notifications() }
            "timer" -> { close(); timer() }
            "record" -> if (ScreenRecorder.running) ScreenRecorder.stop(context)
                else if (record == null) openPanel("controls") else runCatching { record.launch(context.getSystemService(android.media.projection.MediaProjectionManager::class.java).createScreenCaptureIntent()) }.onFailure { toast(context, unknown) }
            "screenshot" -> { close(); Handler(Looper.getMainLooper()).postDelayed({ if (activity != null) captureLauncher(activity) else EdgeGuard.picture() }, 600) }
            "focus" -> if (alerts.isNotificationPolicyAccessGranted) alerts.setInterruptionFilter(if (alerts.currentInterruptionFilter == NotificationManager.INTERRUPTION_FILTER_ALL) NotificationManager.INTERRUPTION_FILTER_PRIORITY else NotificationManager.INTERRUPTION_FILTER_ALL)
                else { toast(context, say("Android needs your permission first", "Android perlukan izin anda dahulu")); go(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS) }
            "battery" -> go(Settings.ACTION_BATTERY_SAVER_SETTINGS)
            else -> openPanel("eq")
        }
        tick++
    }
    /** Holding a tile: the settings that belong to it. */
    fun hold(id: String) {
        tap()
        when (id) {
            "wifi" -> go(Settings.ACTION_WIFI_SETTINGS)
            "bluetooth" -> openPanel("bt")
            "plane" -> go(Settings.ACTION_AIRPLANE_MODE_SETTINGS)
            "rotate" -> openPanel("display")
            "focus" -> if (!go(Intent("android.settings.ZEN_MODE_SETTINGS"))) go(Settings.ACTION_SOUND_SETTINGS)
            "battery" -> go(Settings.ACTION_BATTERY_SAVER_SETTINGS)
            "location" -> go(Settings.ACTION_LOCATION_SOURCE_SETTINGS)
            "hotspot" -> hotspot()
            "cast" -> go(Settings.ACTION_CAST_SETTINGS)
            "bell" -> openPanel("alerts")
            "eq" -> openPanel("eq")
            "camera" -> openPanel("safe")
            else -> openPanel("tiles")
        }
    }

    var area by remember { mutableStateOf(androidx.compose.ui.geometry.Rect.Zero) }
    PanelSheet(ctl, layout, screen, soft, { back() }) { glass ->
        val u = glass.unit; val room = maxHeight; val far = maxWidth
        val pageWide = minOf(far, u * 6.04f); val pageTall = room * .92f
        val quiet = remember { MutableInteractionSource() }

        val playing = now.running; val art = now.art; val length = now.length; val position = now.position
        val song = now.title ?: say("Nothing playing", "Tiada lagu")
        val artist = now.artist ?: if (listener) "" else say("Tap to allow access", "Ketik untuk beri akses")
        val cover: @Composable (Dp) -> Unit = { size ->
            Box(Modifier.size(size).clip(RoundedCornerShape(size * .22f)).background(Color.White.copy(alpha = .14f)), Alignment.Center) {
                if (art != null) Image(remember(art) { art.asImageBitmap() }, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) else GlassIcon("music", size * .42f)
            }
        }
        val keys: @Composable (Dp) -> Unit = { size ->
            val dim = if (player == null) Color.White.copy(alpha = .4f) else Color.White
            if (said != null && said.keys.isNotEmpty()) NoteKeys(said, size) else Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly, Alignment.CenterVertically) {
                listOf(Triple("prev", say("Previous", "Sebelum"), { player?.transportControls?.skipToPrevious(); Unit }),
                    Triple(if (playing) "pause" else "play", if (playing) say("Pause", "Jeda") else say("Play", "Main"), { if (playing) MusicWake.pause(player) else MusicWake.play(context, player, null) }),
                    Triple("next", say("Next", "Seterusnya"), { player?.transportControls?.skipToNext(); Unit })).forEach { (icon, name, click) ->
                    Box(Modifier.size(size * 1.5f).clip(CircleShape).clickable(enabled = player != null || icon == "play" && MusicWake.last(context) != null) { click(); tick++ }.semantics { contentDescription = name }, Alignment.Center) { GlassIcon(icon, size, dim) }
                }
            }
        }

        CompositionLocalProvider(LocalContentColor provides Color.White) {
            Box(Modifier.fillMaxSize().onGloballyPositioned { area = it.boundsInRoot() }, Alignment.TopEnd) {
                val wide by animateFloatAsState(if (page.isEmpty() || skinNow == Skin.ONEUI && page == "volume") 0f else 1f, if (moves.still) snap() else moves.soft(), label = "page").let { a -> remember(a) { derivedStateOf { a.value.coerceIn(0f, 1f) } } }
                val spare = layout.visible.filter { it !in OWN_PLACE }
                // The key under the finger, how far it was pulled and the place it would take
                var held by remember { mutableStateOf<String?>(null) }; var grab by remember { mutableStateOf(Offset.Zero) }; var moved by remember { mutableStateOf(Offset.Zero) }; var target by remember { mutableIntStateOf(0) }
                val order = held?.takeIf { it in spare }?.let { h -> spare.toMutableList().apply { remove(h); add(target.coerceIn(0, size), h) } } ?: spare
                val plan = remember(order, edit) { sheetPlan(order, edit) }
                val places = HashMap<String, State<Offset>>()
                order.forEach { k -> key(k) { val s = plan.seats.getValue("k-$k").large; val glide = animateOffsetAsState(Offset(s.x, s.y), moves.soft(), label = "seat"); val hand = rememberUpdatedState(grab + moved); places["k-$k"] = if (held == k) hand else glide } }
                val fit = minOf(1f, room.value / (sheetPlan(spare, false).largeTall + 28f), far.value / SheetPlan.LARGE)
                fun press(id: String) { if (id in SYSTEM_KEYS) minis.open = id else act(id) }
                fun long(id: String) { if (id in MINI_KEYS || id == "battery") minis.open = if (id == "silent") "snd" else id else hold(id) }
                fun drag(id: String, by: Offset, done: Boolean) {
                    if (held != id) { if (done || held != null) return; val s = plan.seats.getValue("k-$id").large; grab = Offset(s.x, s.y); target = spare.indexOf(id); held = id }
                    if (!done) { moved = by; target = keySlot(grab.x + by.x + KEY_ROUND / 2, grab.y + by.y + KEY_ROUND / 2, spare.size); return }
                    val s = plan.seats.getValue("k-$id").large; val end = layout.move(id, target, spare)
                    saving.launch { animate(Offset.VectorConverter, moved, Offset(s.x, s.y) - grab, animationSpec = moves.quick()) { v, _ -> moved = v }; save(end); held = null; moved = Offset.Zero }
                }
                if (skinNow == Skin.ONEUI && page == "volume") OneVolume(Modifier.padding(top = 40.dp, end = 10.dp), output, { tick++ }, { openPanel("sound") }) { page = "" }
                else if (skinNow == Skin.ONEUI) { if (wide < .99f) { val w = minOf(440.dp, far)
                    fun autoLight() { if (!Settings.System.canWrite(context)) { toast(context, say("Android needs your permission first", "Android perlukan izin anda dahulu")); go(Settings.ACTION_MANAGE_WRITE_SETTINGS, true) } else runCatching { Settings.System.putInt(resolver, Settings.System.SCREEN_BRIGHTNESS_MODE, if (autoLight) 0 else 1) }; tick++ }
                    // A little smaller where the tablet is low, so that every row is in sight
                    val low = (room.value / 716f).coerceIn(.86f, 1f); CompositionLocalProvider(LocalDensity provides androidx.compose.ui.unit.Density(LocalDensity.current.density * low, LocalDensity.current.fontScale)) { OneQuick(ctl, Modifier.width(w / low).heightIn(max = room / low).graphicsLayer { alpha = 1 - wide }, layout, QuickDeeds(::tool, ::press, ::long, minis::mark, { page = "net" }, { minis.open = "bluetooth" }, ::light, ::autoLight, ::loud, { page = "volume" }, ::chooseOutput, { act("cast") }, { close(); hub() }, { openPanel("main") }, { if (!EdgeGuard.power()) { toast(context, say("Needs CinematicOS in Accessibility", "Perlu CinematicOS dalam Kebolehcapaian")); go(Settings.ACTION_ACCESSIBILITY_SETTINGS) } }, save) { tick++ }, edit, { edit = it }, remember(tick) { battery(context) }, (wifi == true) to onOff(wifi), (bluetooth == true) to onOff(bluetooth), bright, autoLight, volume) {
                        if (player != null || said != null) Box(Modifier.fillMaxWidth().height(152.dp)) { SongTile(ctl, Modifier, { Box(Modifier.fillMaxSize().clip(RoundedCornerShape(16.dp)).background(Color.White.copy(alpha = .14f)), Alignment.Center) { if (art != null) Image(remember(art) { art.asImageBitmap() }, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) else GlassIcon("music", 24.dp) } }, song, artist, if (length > 0) position / length.toFloat() else 0f, { page = "media" }) { keys(25.dp) } }
                        else OneSilent({ page = "media" }, ::chooseOutput) } } } }
                else if (wide < .99f) CompositionLocalProvider(LocalDensity provides androidx.compose.ui.unit.Density(LocalDensity.current.density * fit, LocalDensity.current.fontScale)) {
                    val part = LocalDensity.current.density
                    SheetParts(ctl, plan, places, held?.let { "k-$it" }, Modifier.graphicsLayer { alpha = 1 - wide; scaleX = 1 - wide * .05f; scaleY = scaleX }.pullsSheet(ctl)) {
                        Row(Modifier.layoutId("head").padding(horizontal = 6.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                            val charge = remember(tick) { battery(context).percent }
                            GlassIcon("wifi", 17.dp, if (internet) Color.White else SHEET_SOFT); SheetText(if (internet) say("Online", "Tersambung") else if (wifi == true) say("No internet", "Tiada internet") else say("Offline", "Luar talian"), 14f)
                            if (bluetooth == true) GlassIcon("bluetooth", 16.dp); if (charge != null) SheetText("$charge%", 14f, Modifier.padding(start = 4.dp), SHEET_SOFT)
                            Spacer(Modifier.weight(1f))
                            WhenGrown(ctl) { if (edit) SheetPill(say("Done", "Siap")) { edit = false } else { SheetRound("edit", say("Change the shortcuts", "Ubah pintasan")) { edit = true }; SheetRound("settings", say("Control Center settings", "Tetapan Control Center")) { openPanel("cc") } } }
                        }
                        LinkTile(ctl, "wifi", "Wi-Fi", onOff(wifi), wifi == true, Modifier.layoutId("wifi").then(minis.mark("wifi")), { act("wifi") }) { page = "net" }
                        LinkTile(ctl, "bluetooth", "Bluetooth", onOff(bluetooth), bluetooth == true, Modifier.layoutId("bluetooth").then(minis.mark("bluetooth")), { act("bluetooth") }) { minis.open = "bluetooth" }
                        SongTile(ctl, Modifier.layoutId("media"), { Box(Modifier.fillMaxSize().clip(RoundedCornerShape(16.dp)).background(Color.White.copy(alpha = .14f)), Alignment.Center) { if (art != null) Image(remember(art) { art.asImageBitmap() }, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) else GlassIcon("music", 24.dp) } },
                            song, artist, if (length > 0) position / length.toFloat() else 0f, { if (listener) page = "media" else go(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS) }) { keys(27.dp) }
                        StandBar("sun", say("Brightness", "Kecerahan"), bright, Modifier.layoutId("br").then(minis.mark("br")), { minis.open = "br" }) { v, done -> light(v, done) }
                        StandBar(if (volume <= 0f) "mute" else "volume", say("Volume", "Kelantangan"), volume, Modifier.layoutId("snd").then(minis.mark("snd")), { minis.open = "snd" }) { v, done -> loud(v, done) }
                        order.forEach { id -> key(id) { val k = tool(id)
                            SheetKey(ctl, k.icon, k.name, k.on != null, k.able, edit, Modifier.layoutId("k-$id").then(minis.mark(id)), { if (!edit) press(id) else if (spare.size > 4) save(layout.toggle(id)) else toast(context, say("At least four shortcuts stay", "Sekurang-kurangnya empat pintasan kekal")) }, { long(id) }) { by, done -> drag(id, by / part, done) } } }
                        if (edit) Row(Modifier.layoutId("tray").glassPane(28.dp).horizontalScroll(rememberScrollState(), flingBehavior = rememberGlide()).padding(horizontal = 16.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
                            val rest = layout.order.filter { it in layout.hidden && it !in OWN_PLACE }
                            if (rest.isEmpty()) SheetText(say("Every shortcut is shown", "Semua pintasan sudah dipapar"), 14f, color = SHEET_SOFT)
                            rest.forEach { id -> val k = tool(id); Column(Modifier.width(72.dp).clickable { save(layout.toggle(id).let { n -> n.move(id, n.visible.size) }) }.semantics(mergeDescendants = true) { contentDescription = say("Add ", "Tambah ") + k.name }, Arrangement.spacedBy(5.dp), Alignment.CenterHorizontally) {
                                Box { Box(Modifier.size(54.dp).clip(CircleShape).background(Color.White.copy(alpha = .16f)), Alignment.Center) { GlassIcon(k.icon, 23.dp) }; Box(Modifier.align(Alignment.TopEnd).size(20.dp).clip(CircleShape).background(Color.White), Alignment.Center) { LineIcon("plus", Color(0xFF20232C), 13.dp) } }
                                SheetText(k.name, 11.5f, align = TextAlign.Center) } }
                        } else { AirTile(Modifier.layoutId("air")); MoodRow(Modifier.layoutId("moods")) { tick++ } }
                        SheetGrip(ctl, Modifier.layoutId("grip"))
                    }
                }

                var last by remember { mutableStateOf(page) }
                if (page.isNotEmpty()) last = page
                if (wide > .01f) Column(Modifier.graphicsLayer { alpha = wide; scaleX = .86f + wide * .14f; scaleY = scaleX }.width(pageWide).heightIn(max = pageTall)
                    .glassPane(u * .58f).background(Color(0xFF15171B).copy(alpha = .3f)).clickable(quiet, null) {}.smoothScroll().padding(u * .32f), Arrangement.spacedBy(u * .1f)) {
                    Row(Modifier.fillMaxWidth().padding(bottom = u * .08f), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                        Words(when (last) { "net" -> say("Connections", "Sambungan"); "media" -> say("Now playing", "Sedang dimainkan"); "device" -> say("Sound and devices", "Bunyi dan peranti"); "volume" -> say("Volume", "Kelantangan"); else -> say("Customise Control Center", "Ubah suai Control Center") }, .26f, Modifier.weight(1f), bold = true)
                        Key("close", say("Close", "Tutup"), u * .5f) { page = "" }
                    }
                    when (last) {
                        "net" -> {
                            Line("wifi", "Wi-Fi", onOff(wifi) + say(" · opens Android's small panel", " · buka panel kecil Android"), BLUE.takeIf { wifi == true }) { wifiPanel() }
                            Line("bluetooth", "Bluetooth", onOff(bluetooth), BLUE.takeIf { bluetooth == true }) { toggleBluetooth(context, openPanel); tick++ }
                            Line("plane", say("Airplane mode", "Mod pesawat"), onOff(airplane) + say(" · opens settings", " · buka tetapan"), Color(0xFFFF9F0A).takeIf { airplane }) { go(Settings.ACTION_AIRPLANE_MODE_SETTINGS) }
                            Line("cell", say("Mobile data", "Data mudah alih"), if (!sim) say("No SIM", "Tiada SIM") else if (mobile) say("In use", "Sedang digunakan") else say("SIM ready", "SIM sedia"), GREEN.takeIf { mobile }) { go(Settings.ACTION_DATA_ROAMING_SETTINGS) }
                            Line("link", "Hotspot", say("Opens settings", "Buka tetapan")) { hotspot() }
                            Line("globe", "Internet", if (internet) say("Connected", "Tersambung") else say("Not confirmed", "Tidak disahkan"), BLUE.takeIf { internet }) { go(Settings.Panel.ACTION_INTERNET_CONNECTIVITY) }
                            Line("hub", say("Nearby devices and files", "Peranti berdekatan dan fail"), say("Connection hub", "Hab Sambungan")) { close(); hub() }
                            Words(say("Android lets only the system switch Wi-Fi, mobile data and airplane mode.", "Android hanya benarkan sistem menukar Wi-Fi, data dan mod pesawat."), .14f, Modifier.padding(top = u * .08f), color = Color.White.copy(alpha = .65f), lines = 2)
                        }
                        "media" -> {
                            Row(horizontalArrangement = Arrangement.spacedBy(u * .3f), verticalAlignment = Alignment.CenterVertically) {
                                cover(u * 1.9f)
                                Column(Modifier.weight(1f)) {
                                    Words(song, .28f, bold = true, lines = 2); Words(artist, .2f, color = Color.White.copy(alpha = .8f))
                                    var seek by remember { mutableStateOf<Float?>(null) }
                                    Slider(seek ?: position.toFloat(), { seek = it }, enabled = length > 0, valueRange = 0f..maxOf(length, 1L).toFloat(), onValueChangeFinished = { seek?.let { player?.transportControls?.seekTo(it.toLong()) }; seek = null },
                                        colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = Color.White, inactiveTrackColor = Color.White.copy(alpha = .25f)))
                                    keys(u * .4f)
                                }
                            }
                            Line("airplay", say("Sound output", "Output bunyi"), output) { chooseOutput() }
                            Line("eq", "Equalizer", "") { openPanel("eq") }
                            Line("volume", say("All volumes", "Semua kelantangan"), "") { page = "volume" }
                        }
                        "volume" -> {
                            // The four sounds Android lets an app change. Each keeps its own level.
                            listOf(Triple(AudioManager.STREAM_MUSIC, "music", say("Media", "Media")), Triple(AudioManager.STREAM_NOTIFICATION, "bell", say("Notifications", "Notifikasi")), Triple(AudioManager.STREAM_ALARM, "timer", say("Alarm", "Penggera")), Triple(AudioManager.STREAM_RING, "bell", say("Ringtone", "Nada dering"))).forEach { (stream, icon, name) ->
                                val top = audio.getStreamMaxVolume(stream).coerceAtLeast(1)
                                var held by remember(stream) { mutableStateOf<Float?>(null) }
                                Words(name, .17f, Modifier.padding(top = u * .06f))
                                GlassSlider(icon, name, held ?: (audio.getStreamVolume(stream) / top.toFloat()), false, Modifier.fillMaxWidth().height(u * .82f), {}) { v, done ->
                                    held = if (done) null else v
                                    val ok = !audio.isVolumeFixed && runCatching { audio.setStreamVolume(stream, (v * top).roundToInt(), 0) }.isSuccess
                                    if (done) { if (!ok) toast(context, say("Android does not allow this now. Do Not Disturb may be on.", "Android tidak membenarkannya sekarang. Jangan Ganggu mungkin hidup.")); tick++ }
                                }
                            }
                            Line("airplay", say("Sound output", "Output bunyi"), output) { chooseOutput() }
                            Line("eq", say("Sound mode and equalizer", "Mod bunyi dan equalizer"), say("Opens settings", "Buka tetapan")) { openPanel("sound") }
                        }
                        "device" -> {
                            Line(if (wireless) "headphones" else "tablet", output, say("Sound plays here", "Bunyi keluar di sini"), BLUE) { chooseOutput() }
                            outputs.filter { it.name != output && !(it.link == Link.SPEAKER && !wireless) }.forEach { Line("speaker", if (it.link == Link.SPEAKER) say("Tablet speaker", "Speaker tablet") else it.name, say("Available · tap to switch", "Sedia · ketik untuk tukar")) { chooseOutput() } }
                            Line("bluetooth", say("Paired devices", "Peranti dipasangkan"), "Bluetooth " + onOff(bluetooth), BLUE.takeIf { bluetooth == true }) { openPanel("bt") }
                            Line("volume", "Home Theater", say("Audio center", "Pusat audio")) { close(); openTheater() }
                        }
                    }
                }
                Box(Modifier.matchParentSize()) { MiniWindow(minis, area, tick, { a -> when (a) { "theme" -> openPanel("theme"); "hotspot" -> hotspot(); else -> go(a, a == Settings.ACTION_MANAGE_WRITE_SETTINGS) } }, { toggleBluetooth(context, openPanel); tick++ }, bright, { v, done -> light(v, done) }, { q -> if (q.startsWith("name:")) tool(q.drop(5)).name else tool(q).state }) { tick++ } }
            }
        }
    }
}
