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
private val GREEN = Color(0xFF34C759)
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
    val send by rememberUpdatedState(change)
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

/** Tiles of one height in rows. A press works the tile, holding opens its settings, holding and dragging moves it while the others make room. */
@Composable
internal fun TileGrid(tiles: List<Pair<String, Tool>>, layout: CcLayout, full: Dp, u: Dp, gap: Dp, /** Round keys with their names below */ round: Dp? = null, press: (String) -> Unit, long: (String) -> Unit, keep: (CcLayout) -> Unit) {
    val moves = LocalMoves.current
    // The touch code below lives as long as the tile, so it calls through these. Never pass ::act here: two references to one local function
    // count as equal, and the first one, with its old values, would stay
    val act by rememberUpdatedState(press); val hold by rememberUpdatedState(long); val save by rememberUpdatedState(keep)
    val ids = tiles.map { it.first }
    var dragId by remember { mutableStateOf<String?>(null) }
    var pressed by remember { mutableStateOf<String?>(null) }
    var moved by remember { mutableStateOf(Offset.Zero) }
    var target by remember { mutableIntStateOf(0) }
    val cell = (full - gap * (layout.columns - 1)) / layout.columns
    val rest = cells(ids, layout.wide, layout.columns)
    val order = dragId?.takeIf { it in ids }?.let { d -> ids.toMutableList().apply { remove(d); add(target.coerceIn(0, size), d) } } ?: ids
    val now = cells(order, layout.wide, layout.columns).associateBy { it.id }
    val stepX = with(LocalDensity.current) { (cell + gap).toPx() }; val stepY = with(LocalDensity.current) { (u + gap).toPx() }
    val restNow by rememberUpdatedState(rest); val layoutNow by rememberUpdatedState(layout); val idsNow by rememberUpdatedState(ids)
    val rows = (now.values.maxOfOrNull { it.row } ?: -1) + 1
    if (rows == 0) return
    Box(Modifier.width(full).height(u * rows + gap * (rows - 1))) {
        tiles.forEach { (id, t) -> key(id) {
            val c = now.getValue(id); val from = rest.first { it.id == id }
            val x by animateDpAsState((cell + gap) * c.column, moves.soft(), label = "x"); val y by animateDpAsState((u + gap) * c.row, moves.soft(), label = "y")
            val wide by animateDpAsState(cell * c.span + gap * (c.span - 1), moves.quick(), label = "wide")
            val lift by animateFloatAsState(if (dragId == id) 1.08f else if (pressed == id) moves.press else 1f, moves.quick(), label = "lift")
            val face by animateColorAsState(t.on ?: Color.Transparent, moves.quick(), label = "face")
            val ink = if (!t.able) Color.White.copy(alpha = .45f) else if (t.on != null && t.on.luminance() > .5f) Color(0xFF16181D) else Color.White
            Box(Modifier.zIndex(if (dragId == id) 1f else 0f).offset { if (dragId == id) IntOffset((from.column * stepX + moved.x).roundToInt(), (from.row * stepY + moved.y).roundToInt()) else IntOffset(x.roundToPx(), y.roundToPx()) }
                .size(wide, u).graphicsLayer { scaleX = lift; scaleY = lift }.then(if (round != null) Modifier else Modifier.glassPane(u * .32f).drawBehind { drawRect(face) })
                .pointerInput(id) {
                    awaitEachGesture {
                        val down = awaitFirstDown(); pressed = id
                        var late = false
                        val up = try { withTimeout(viewConfiguration.longPressTimeoutMillis) { waitForUpOrCancellation() } } catch (e: PointerEventTimeoutCancellationException) { late = true; null }
                        if (!late) { pressed = null; if (up != null) { up.consume(); act(id) } }
                        else {
                            // Held: still means settings, moving means a new place
                            moved = Offset.Zero; var far = false
                            val done = drag(down.id) { ch ->
                                moved += ch.positionChange(); ch.consume()
                                if (!far && moved.getDistance() > viewConfiguration.touchSlop) { far = true; target = idsNow.indexOf(id); dragId = id }
                                if (far) restNow.firstOrNull { it.id == id }?.let { r -> target = cellTarget(restNow, r.column + r.span / 2f + moved.x / stepX, r.row + .5f + moved.y / stepY) }
                            }
                            // The lift of the finger belongs to the tile, not to the panel behind it
                            currentEvent.changes.forEach { it.consume() }
                            pressed = null
                            if (far) { if (done) save(layoutNow.move(id, target, idsNow)); dragId = null } else if (done) hold(id)
                        }
                    }
                }.semantics(mergeDescendants = true) { contentDescription = t.name + if (t.state.isEmpty()) "" else ", " + t.state; role = Role.Button; onClick { act(id); true }; onLongClick { hold(id); true } }) {
                if (round != null) Column(Modifier.fillMaxSize(), Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally) {
                    val lit = t.on != null; Box(Modifier.size(round).glassPane(round / 2).then(if (lit) Modifier.background(Color.White) else Modifier), Alignment.Center) { GlassIcon(t.icon, round * .42f, if (lit) Color(0xFF3D3633) else if (t.able) Color.White else Color.White.copy(alpha = .45f)) }
                    Text(t.name, color = Color.White.copy(alpha = if (t.able) 1f else .5f), fontSize = with(LocalDensity.current) { 13.dp.toSp() }, lineHeight = with(LocalDensity.current) { 15.dp.toSp() }, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
                } else if (c.span > 1) Row(Modifier.fillMaxSize().padding(horizontal = u * .2f), Arrangement.spacedBy(u * .16f), Alignment.CenterVertically) {
                    GlassIcon(t.icon, u * .4f, ink)
                    Column(Modifier.weight(1f)) { Words(t.name, .18f, bold = true, color = ink); if (t.state.isNotEmpty()) Words(t.state, .145f, color = ink.copy(alpha = ink.alpha * .8f)) }
                } else Column(Modifier.fillMaxSize().padding(horizontal = u * .06f), Arrangement.Center, Alignment.CenterHorizontally) {
                    GlassIcon(t.icon, u * .36f, ink)
                    Text(t.name, Modifier.padding(top = u * .07f), ink, with(LocalDensity.current) { maxOf(u * .145f, 10.5.dp).toSp() }, textAlign = TextAlign.Center, lineHeight = with(LocalDensity.current) { maxOf(u * .165f, 12.dp).toSp() }, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        } }
    }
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
fun ControlCenter(layout: CcLayout, save: (CcLayout) -> Unit, screen: ImageBitmap?, openTheater: () -> Unit, notifications: () -> Unit, hub: () -> Unit, timer: () -> Unit, close: () -> Unit) {
    val context = LocalContext.current
    val openPanel = LocalOpenPanel.current
    val activity = context as ComponentActivity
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
    val minis = remember { Minis() }; BackHandler { if (minis.open != null) minis.open = null else if (page.isEmpty()) close() else page = "" }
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
    val record = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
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
    val ownLight = activity.window.attributes.screenBrightness
    val bright = lightDrag ?: if (!canWrite && ownLight >= 0) ownLight else Settings.System.getInt(resolver, Settings.System.SCREEN_BRIGHTNESS, 128) / 255f
    fun light(v: Float, done: Boolean) {
        val b = v.coerceIn(.02f, 1f)
        lightDrag = if (done) null else b
        if (Settings.System.canWrite(context)) runCatching {
            Settings.System.putInt(resolver, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
            Settings.System.putInt(resolver, Settings.System.SCREEN_BRIGHTNESS, (b * 255).roundToInt().coerceAtLeast(1))
        } else activity.window.attributes = activity.window.attributes.apply { screenBrightness = b }
        if (done) tick++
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
            "dark" -> saving.launch { context.applicationContext.store.edit { it[GLASS] = GlassLook.decode(it[GLASS].orEmpty()).copy(shade = if (darkNow) Shade.LIGHT else Shade.DARK).encode() } }
            "silent" -> if (!alerts.isNotificationPolicyAccessGranted) { toast(context, say("Android needs your permission first", "Android perlukan izin anda dahulu")); go(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS) } else runCatching { audio.ringerMode = if (audio.ringerMode == AudioManager.RINGER_MODE_SILENT) AudioManager.RINGER_MODE_NORMAL else AudioManager.RINGER_MODE_SILENT }
            "rotate" -> if (Settings.System.canWrite(context)) Settings.System.putInt(resolver, Settings.System.ACCELEROMETER_ROTATION, if (Settings.System.getInt(resolver, Settings.System.ACCELEROMETER_ROTATION, 0) == 1) 0 else 1) else { toast(context, say("Android needs your permission first", "Android perlukan izin anda dahulu")); go(Settings.ACTION_MANAGE_WRITE_SETTINGS, true) }
            "cast" -> go(Settings.ACTION_CAST_SETTINGS)
            "torch" -> if (flashId == null) toast(context, say("This tablet has no flashlight", "Tablet ini tiada lampu suluh")) else if (runCatching { camera.setTorchMode(flashId, !torch) }.isFailure) toast(context, say("The camera is in use", "Kamera sedang digunakan"))
            "camera" -> if (!go(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA))) toast(context, unknown)
            "bell" -> { close(); notifications() }
            "timer" -> { close(); timer() }
            "record" -> if (ScreenRecorder.running) ScreenRecorder.stop(context)
                else runCatching { record.launch(context.getSystemService(android.media.projection.MediaProjectionManager::class.java).createScreenCaptureIntent()) }.onFailure { toast(context, unknown) }
            "screenshot" -> { close(); Handler(Looper.getMainLooper()).postDelayed({ captureLauncher(activity) }, 600) }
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

    var sheet by remember { mutableStateOf(androidx.compose.ui.geometry.Rect.Zero) }
        // The large panel has sizes of its own and scrolls where there is no room
    val tall = 0f
    PanelSheet(Side.RIGHT, layout, screen, { if (minis.open != null) minis.open = null else if (page.isEmpty()) { if (!layout.grid) close() } else page = "" }, close, tall) { glass ->
        // A slim column at the right edge
        val u = glass.unit
        val gap = u * .26f
        val full = if (layout.grid) minOf(572.dp, maxWidth - 32.dp) else u * 5 + gap * 4
        val four = u * 4 + gap * 3
        val pageWide = full
        val pageTall = minOf(maxHeight * .86f, maxHeight - 32.dp - LocalPanelFoot.current)
        val roomTall = maxHeight - 32.dp - LocalPanelFoot.current
        val big = u * 2 + gap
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
            Box(contentAlignment = Alignment.TopEnd) {
                val wide by animateFloatAsState(if (page.isEmpty()) 0f else 1f, if (moves.still) snap() else moves.soft(), label = "page").let { a -> remember(a) { derivedStateOf { a.value.coerceIn(0f, 1f) } } }
                val shown = layout.visible
                if (wide < .99f) Column(Modifier.graphicsLayer { alpha = 1 - wide; scaleX = 1 - wide * .05f; scaleY = scaleX }.then(Modifier), Arrangement.spacedBy(gap), Alignment.CenterHorizontally) {
                    if (layout.grid) {
                        val clock = rememberTime(); val soft = Color.White.copy(alpha = .8f); val upright = this@PanelSheet.maxHeight > this@PanelSheet.maxWidth
                        @Composable fun line(text: String, size: Int, modifier: Modifier = Modifier, color: Color = Color.White, weight: FontWeight = FontWeight.Medium) = Text(text, modifier, color, with(LocalDensity.current) { size.dp.toSp() }, fontWeight = weight, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        @Composable fun music(m: Modifier, side: Boolean) = Box(m.glassPane(40.dp)) {
                            Column(Modifier.fillMaxSize().combinedClickable(quiet, null, onLongClick = { page = "media" }) { if (listener) page = "media" else go(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS) }.padding(24.dp), Arrangement.SpaceBetween) {
                                val words: @Composable (Modifier) -> Unit = { w -> Column(w) { line(song, 23, weight = FontWeight.SemiBold); line(artist, 16, color = soft) } }
                                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(16.dp)) { cover(if (side) 92.dp else 148.dp); if (side) words(Modifier.weight(1f)) else Spacer(Modifier.weight(1f)); Key("airplay", say("Sound output", "Output bunyi"), 44.dp) { chooseOutput() } }
                                if (!side) words(Modifier.fillMaxWidth()); keys(30.dp) } }
                        @Composable fun link(id: String, m: Modifier, more: () -> Unit) { val k = tool(id); Box(m.then(minis.mark(id)).glassPane(36.dp).combinedClickable(quiet, null, onLongClick = { more() }) { act(id) }.semantics(mergeDescendants = true) { contentDescription = k.name + ", " + k.state }) {
                            Column(Modifier.fillMaxSize().padding(20.dp), Arrangement.SpaceBetween) { Box(Modifier.size(62.dp).clip(CircleShape).background(if (k.on != null) Color.White else Color.White.copy(alpha = .15f)), Alignment.Center) { GlassIcon(id, 27.dp, if (k.on != null) Color(0xFF3D3633) else Color.White) }; Column { line(k.name, 18, weight = FontWeight.SemiBold); line(k.state, 15, color = soft) } }
                            Box(Modifier.align(Alignment.TopEnd).padding(10.dp).size(46.dp).clip(CircleShape).clickable { more() }.semantics { contentDescription = k.name + say(", more", ", lagi") }, Alignment.Center) { GlassIcon("right", 18.dp, soft) } } }
                        @Composable fun lightBar(m: Modifier) = FillBar("sun", say("Brightness", "Kecerahan"), bright, m.then(minis.mark("br")), { minis.open = "br" }) { v, done -> light(v, done) }
                        @Composable fun soundBar(m: Modifier) = FillBar(if (volume <= 0f) "mute" else "volume", say("Volume", "Kelantangan"), volume, m.then(minis.mark("snd")), { minis.open = "snd" }) { v, done -> loud(v, done) }
                        @Composable fun low(icon: String, id: String, name: String, m: Modifier, press: () -> Unit) = Row(m.then(minis.mark(id)).glassPane(28.dp).clickable { press() }.padding(horizontal = 20.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { GlassIcon(icon, 22.dp); line(name, 16, Modifier.weight(1f)); GlassIcon("right", 16.dp, soft) }
                        val round = shown.filter { it !in OWN_PLACE }
                        @Composable fun tiles(columns: Int, wide: Dp, tall: Dp, size: Dp) = TileGrid(round.map { it to tool(it) }, layout.copy(columns = columns, wide = emptySet()), wide, tall, 6.dp, size, { id -> if (id in SYSTEM_KEYS) minis.open = id else act(id) }, { id -> if (id in MINI_KEYS) minis.open = if (id == "silent") "snd" else id else hold(id) }) { n -> save(layout.copy(order = n.order)) }
                        Box(Modifier.size(this@PanelSheet.maxWidth - 32.dp, roomTall).onGloballyPositioned { sheet = it.boundsInRoot() }) {
                        Column(Modifier.fillMaxSize().padding(start = 14.dp, end = 14.dp, bottom = 8.dp).then(if (upright) Modifier.smoothScroll() else Modifier), Arrangement.spacedBy(18.dp)) {
                            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) { line("%02d:%02d".format(clock.hour, clock.minute), if (upright) 60 else 66, weight = FontWeight.Light); line(clock.format(java.time.format.DateTimeFormatter.ofPattern("EEE, d MMM", if (malay) java.util.Locale("ms", "MY") else java.util.Locale.ENGLISH)), 17) }
                                Key("edit", say("Customise Control Center", "Ubah suai Control Center"), 50.dp, pane = true) { page = "edit" }; Key("gear", tr("Settings"), 50.dp, pane = true) { openPanel("main") }; Key("close", say("Close", "Tutup"), 50.dp, pane = true) { close() }
                            }
                            if (!canWrite) Row(Modifier.fillMaxWidth().glassPane(20.dp).clickable { go(Settings.ACTION_MANAGE_WRITE_SETTINGS, true) }.padding(horizontal = 18.dp, vertical = 9.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { line(say("Press to let brightness work on the whole tablet", "Ketik supaya kecerahan berfungsi untuk seluruh tablet"), 13, Modifier.weight(1f)); GlassIcon("right", 15.dp) }
                            val nearby = say("Nearby devices", "Peranti berdekatan"); val saver = say("Battery saver", "Penjimat bateri")
                            if (upright) { val half = Modifier.weight(1f)
                                Row(Modifier.fillMaxWidth().height(210.dp), Arrangement.spacedBy(18.dp)) { music(Modifier.weight(2f).fillMaxHeight(), true); Row(Modifier.weight(2f).fillMaxHeight(), Arrangement.spacedBy(14.dp)) { link("wifi", half.fillMaxHeight()) { wifiPanel() }; link("bluetooth", half.fillMaxHeight()) { minis.open = "bluetooth" } } }
                                BoxWithConstraints(Modifier.fillMaxWidth()) { tiles(6, maxWidth, 96.dp, 58.dp) }
                                lightBar(Modifier.fillMaxWidth().height(86.dp)); soundBar(Modifier.fillMaxWidth().height(86.dp)); SceneKeys(Modifier.fillMaxWidth(), 112.dp) { tick++ }
                                Row(Modifier.fillMaxWidth().height(124.dp), Arrangement.spacedBy(18.dp)) { ClimateCard(half.fillMaxHeight()); Column(half, Arrangement.spacedBy(12.dp)) { low("hub", "hub", nearby, half.fillMaxWidth()) { close(); hub() }; low("battery", "battery", saver, half.fillMaxWidth()) { minis.open = "battery" } } }
                            } else Row(Modifier.fillMaxWidth().weight(1f), Arrangement.spacedBy(20.dp)) {
                                Column(Modifier.width(360.dp), Arrangement.spacedBy(18.dp)) { music(Modifier.fillMaxWidth().weight(1f), false); ClimateCard(Modifier.fillMaxWidth().height(122.dp)) }
                                Column(Modifier.weight(1f), Arrangement.spacedBy(18.dp)) { Row(Modifier.fillMaxWidth().weight(1f), Arrangement.spacedBy(18.dp)) { link("wifi", Modifier.weight(1f).fillMaxHeight()) { wifiPanel() }; link("bluetooth", Modifier.weight(1f).fillMaxHeight()) { minis.open = "bluetooth" } }
                                    lightBar(Modifier.fillMaxWidth().height(86.dp)); soundBar(Modifier.fillMaxWidth().height(86.dp)); SceneKeys(Modifier.fillMaxWidth(), 122.dp) { tick++ } }
                                Column(Modifier.width(320.dp), Arrangement.spacedBy(18.dp)) { Box(Modifier.fillMaxWidth().weight(1f).smoothScroll()) { tiles(3, 320.dp, 106.dp, 64.dp) }
                                    Column(Modifier.fillMaxWidth().height(122.dp), Arrangement.spacedBy(12.dp)) { low("hub", "hub", nearby, Modifier.fillMaxWidth().weight(1f)) { close(); hub() }; low("battery", "battery", saver, Modifier.fillMaxWidth().weight(1f)) { minis.open = "battery" } } }
                            }
                        }
                        MiniWindow(minis, sheet, tick, { a -> when (a) { "theme" -> openPanel("theme"); "hotspot" -> hotspot(); else -> go(a, a == Settings.ACTION_MANAGE_WRITE_SETTINGS) } }, { toggleBluetooth(context, openPanel); tick++ }, bright, { v, done -> light(v, done) }, { q -> if (q.startsWith("name:")) tool(q.drop(5)).name else tool(q).state }) { tick++ }
                        }
                    } else {
                    // Media, the largest pane
                    Box(Modifier.size(full, u * if (layout.grid) 2.5f else 2.75f).glassPane(u * .58f)) {
                    // The song's own picture shines through the glass
                    val songId = "art${now.look}"
                    if (player != null && sys.coverGlow && LocalSongWall.current > 0) SongWallpaper(songId, art, playing, Modifier.matchParentSize().graphicsLayer { alpha = .78f }, onTop = true)
                    Column(Modifier.fillMaxSize().combinedClickable(quiet, null, onLongClick = { page = "media" }) { if (listener) page = "media" else go(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS) }.padding(u * .26f), Arrangement.SpaceBetween) {
                        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(u * .22f), Alignment.CenterVertically) {
                            cover(u * 1.15f)
                            Column(Modifier.weight(1f)) { Words(song, .27f, bold = true); Words(artist, .2f, color = Color.White.copy(alpha = .82f)) }
                            Key("airplay", say("Sound output", "Output bunyi"), u * .68f) { chooseOutput() }
                        }
                        var seek by remember { mutableStateOf<Float?>(null) }
                        val part = seek ?: if (length > 0) position / length.toFloat() else 0f
                        fun send() { seek?.let { player?.transportControls?.seekTo((it * length).toLong()) }; seek = null; tick++ }
                        val latestSend by rememberUpdatedState<() -> Unit>({ send() })
                        Box(Modifier.fillMaxWidth().height(u * .3f).pointerInput(length > 0) { if (length > 0) detectTapGestures { seek = (it.x / size.width).coerceIn(0f, 1f); latestSend() } }
                            .pointerInput(length > 0) { if (length > 0) detectHorizontalDragGestures(onDragEnd = { latestSend() }, onDragCancel = { seek = null }) { c, _ -> c.consume(); seek = (c.position.x / size.width).coerceIn(0f, 1f) } }, Alignment.CenterStart) {
                            Box(Modifier.fillMaxWidth().height(u * .08f).clip(CircleShape).background(Color.White.copy(alpha = .22f))) { Box(Modifier.fillMaxHeight().fillMaxWidth(part.coerceIn(0f, 1f)).background(Color.White)) }
                        }
                        keys(u * .4f)
                    }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                        Column(verticalArrangement = Arrangement.spacedBy(gap)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                                // Connectivity
                                val cell = u * .8f
                                Column(Modifier.size(big).glassPane(u * .58f).combinedClickable(quiet, null, onLongClick = { page = "net" }) { page = "net" }.padding(u * .2f), Arrangement.SpaceBetween) {
                                    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                                        Key("plane", say("Airplane mode ", "Mod pesawat ") + onOff(airplane), cell, Color(0xFFFF9F0A).takeIf { airplane }, hold = { page = "net" }) { go(Settings.ACTION_AIRPLANE_MODE_SETTINGS) }
                                        Key("wifi", "Wi-Fi " + onOff(wifi), cell, BLUE.takeIf { wifi == true }, hold = { page = "net" }) { wifiPanel() }
                                    }
                                    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                                        Key("bluetooth", "Bluetooth " + onOff(bluetooth), cell, BLUE.takeIf { bluetooth == true }, hold = { page = "net" }) { toggleBluetooth(context, openPanel); tick++ }
                                        Column(Modifier.size(cell).clip(RoundedCornerShape(u * .2f)).clickable { page = "net" }.semantics { contentDescription = say("More connections", "Lagi sambungan") }, Arrangement.SpaceBetween) {
                                            @Composable fun mini(icon: String, on: Color?) = Box(Modifier.size(u * .37f).clip(CircleShape).background(on ?: Color.White.copy(alpha = .12f)).border(1.dp, Color.White.copy(alpha = .22f), CircleShape), Alignment.Center) { GlassIcon(icon, u * .2f) }
                                            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { mini("cell", GREEN.takeIf { mobile }); mini("hub", null) }
                                            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { mini("link", null); mini("globe", BLUE.takeIf { internet }) }
                                        }
                                    }
                                }
                                // Device: the light card on the right
                                Box(Modifier.size(big).clip(RoundedCornerShape(u * .58f)).background(Color(0xFFF1F2F4)).drawBehind {
                                    val c = Offset(size.width / 2, size.height * .42f)
                                    listOf(.32f, .46f, .6f, .76f).forEach { drawCircle(Color(0xFF9FB4D0).copy(alpha = .42f - it * .3f), size.width * it, c, style = androidx.compose.ui.graphics.drawscope.Stroke(1.5.dp.toPx())) }
                                }.border(1.5.dp, Color.White, RoundedCornerShape(u * .58f)).combinedClickable(quiet, null, onLongClick = { page = "device" }) { page = "device" }) {
                                    Box(Modifier.align(Alignment.TopCenter).padding(top = u * .56f).size(u * .74f).clip(CircleShape).background(BLUE), Alignment.Center) { GlassIcon(if (wireless) "headphones" else if (output == say("Tablet speaker", "Speaker tablet")) "tablet" else "speaker", u * .4f) }
                                    Column(Modifier.align(Alignment.BottomCenter).padding(u * .08f).fillMaxWidth().clip(RoundedCornerShape(u * .5f)).background(Color(0xFF7D8087).copy(alpha = .9f)).padding(horizontal = u * .2f, vertical = u * .08f)) {
                                        Words(output, .18f, bold = true)
                                        Words(if (wireless) say("Connected by Bluetooth", "Bersambung Bluetooth") else say("Sound plays here", "Bunyi keluar di sini"), .145f)
                                    }
                                }
                            }
                            // Tools: hold and drag to change the order, slide for the rest
                            val latest by rememberUpdatedState(layout)
                            var dragId by remember { mutableStateOf<String?>(null) }
                            var drag by remember { mutableFloatStateOf(0f) }
                            val step = with(LocalDensity.current) { (u + gap).toPx() }
                            val slim = shown.filter { it !in NET_TILES }
                            Row(Modifier.width(four).horizontalScroll(rememberScrollState(), dragId == null), Arrangement.spacedBy(gap)) {
                                slim.forEach { id ->
                                    key(id) {
                                        val t = tool(id); val on = t.on
                                        val lift by animateFloatAsState(if (dragId == id) 1.12f else 1f, label = "lift")
                                        Box(Modifier.zIndex(if (dragId == id) 1f else 0f).offset { IntOffset(if (dragId == id) drag.roundToInt() else 0, 0) }.graphicsLayer { scaleX = lift; scaleY = lift }
                                            .pointerInput(id) {
                                                detectDragGesturesAfterLongPress(onDragStart = { dragId = id; drag = 0f }, onDrag = { c, d -> c.consume(); drag += d.x }, onDragCancel = { dragId = null },
                                                    onDragEnd = { val now = latest.visible.filter { it !in NET_TILES }; if (kotlin.math.abs(drag) < step * .3f) hold(id) else save(latest.move(id, rowTarget(now.indexOf(id), drag, step, now.size), now)); dragId = null })
                                            }) { Key(t.icon, t.name, u, on, if (on != null && on != BLUE) Color(0xFF1B1D22) else Color.White, pane = true) { act(id) } }
                                    }
                                }
                            }
                            GlassSlider("sun", say("Brightness", "Kecerahan"), bright, false, Modifier.size(four, u), { openPanel("display") }, change = { v, done -> light(v, done) })
                        }
                        GlassSlider(if (volume <= 0f) "mute" else "volume", say("Volume", "Kelantangan"), volume, true, Modifier.size(u, u * 4 + gap * 3), { page = "volume" }, change = { v, done -> loud(v, done) })
                    }
                    Row(Modifier.glassPane(u * .25f).clickable { page = "edit" }.padding(horizontal = u * .22f, vertical = u * .12f), Arrangement.spacedBy(u * .1f), Alignment.CenterVertically) {
                        GlassIcon("sliders", u * .2f); Words(say("Customise", "Ubah suai"), .16f)
                    }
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
                        else -> {
                            @Composable fun <T> chips(list: List<Pair<T, String>>, now: T, pick: (T) -> Unit) = Row(horizontalArrangement = Arrangement.spacedBy(u * .1f)) {
                                list.forEach { (v, name) -> Box(Modifier.weight(1f).clip(RoundedCornerShape(u * .25f)).background(if (now == v) BLUE else Color.White.copy(alpha = .12f)).clickable { pick(v) }.padding(u * .14f), Alignment.Center) { Words(name, .16f) } }
                            }
                            Words(say("Panel", "Panel"), .17f)
                            chips(listOf(false to say("Compact", "Padat"), true to say("Expanded", "Luas")), layout.grid) { save(layout.copy(grid = it)) }
                            Words(say("Glass quality", "Kualiti kaca"), .17f, Modifier.padding(top = u * .1f))
                            chips(listOf(GlassQuality.HIGH to say("High", "Tinggi"), GlassQuality.MEDIUM to say("Medium", "Sederhana"), GlassQuality.LITE to "Lite"), layout.quality) { save(layout.copy(quality = it)) }
                            Words(say("Glass tint", "Kelegapan kaca"), .17f, Modifier.padding(top = u * .1f))
                            Slider(layout.opacity.toFloat(), { save(layout.copy(opacity = it.roundToInt())) }, valueRange = 4f..45f, colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = Color.White, inactiveTrackColor = Color.White.copy(alpha = .25f)))
                            Words(say("Tools (tap to show or hide, hold one in the panel to move it)", "Alat (ketik untuk papar atau sorok, tekan lama dalam panel untuk pindah)"), .17f, lines = 2)
                            layout.order.filter { it !in if (layout.grid) OWN_PLACE else NET_TILES }.chunked(5).forEach { row ->
                                Row(horizontalArrangement = Arrangement.spacedBy(gap * .8f)) {
                                    row.forEach { id ->
                                        val shown = id !in layout.hidden
                                        Column(Modifier.width(u * .84f).graphicsLayer { alpha = if (shown) 1f else .4f }, horizontalAlignment = Alignment.CenterHorizontally) {
                                            Key(tool(id).icon, tool(id).name, u * .66f, BLUE.takeIf { shown }) { save(layout.toggle(id)) }
                                            Words(tool(id).name, .12f, Modifier.padding(top = u * .05f))
                                        }
                                    }
                                }
                            }
                            Line("sliders", say("All panel settings", "Semua tetapan panel"), say("Sizes, blur, gestures", "Saiz, kabur, gerak isyarat")) { openPanel("cc") }
                            fun allowed(ok: Boolean) = if (ok) say("Allowed", "Dibenarkan") else say("Not allowed", "Belum dibenarkan")
                            Line("bell", say("Notification access", "Akses notifikasi"), allowed(listener)) { go(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS) }
                            Line("sun", say("Change brightness and rotation", "Ubah kecerahan dan pusingan"), allowed(canWrite)) { go(Settings.ACTION_MANAGE_WRITE_SETTINGS, true) }
                            Line("focus", say("Do Not Disturb access", "Akses Jangan Ganggu"), allowed(alerts.isNotificationPolicyAccessGranted)) { go(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS) }
                        }
                    }
                }
            }
        }
    }
}
