package com.cinematic.os

import android.app.NotificationManager
import android.bluetooth.BluetoothManager
import android.content.ComponentName
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.audiofx.AudioEffect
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
import android.view.PixelCopy
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private class Glass(val quality: GlassQuality, val tint: Color, val accent: Color)
private val LocalGlass = compositionLocalOf { Glass(GlassQuality.HIGH, Color(0xFF17294A), Color(0xFF8AB4F8)) }

private fun toast(context: Context, text: String) = Toast.makeText(context, text, Toast.LENGTH_SHORT).show()

/** A rounded floating pane: tint, a light-catching rim and, at High, an inner glow and reflection. */
private fun Modifier.glass(g: Glass, radius: Int = 26, lit: Boolean = false): Modifier {
    val shape = RoundedCornerShape(radius.dp)
    val base = when {
        lit -> g.accent
        g.quality == GlassQuality.LITE -> lerp(g.tint, Color.Black, .55f).copy(alpha = .96f)
        else -> lerp(g.tint, Color.Black, .45f).copy(alpha = .62f)
    }
    if (g.quality == GlassQuality.LITE) return clip(shape).background(base)
    val sheen = if (g.quality == GlassQuality.HIGH && !lit) .05f else 0f
    return clip(shape).background(base)
        .background(Brush.verticalGradient(listOf(Color.White.copy(alpha = sheen), Color.Transparent)))
        .border(1.dp, Color.White.copy(alpha = .10f), shape)
}

/** Press springs the pane inwards; the Material ripple shows where it was touched. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GlassTile(symbol: String, name: String, state: String, on: Boolean, modifier: Modifier = Modifier, click: () -> Unit) {
    val g = LocalGlass.current
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed && g.quality != GlassQuality.LITE) .97f else 1f,
        spring(Spring.DampingRatioNoBouncy, Spring.StiffnessMedium), label = "press")
    Column(modifier.graphicsLayer { scaleX = scale; scaleY = scale }.glass(g, 18, on)
        .clickable(source, androidx.compose.material3.ripple(), onClick = click).padding(14.dp).heightIn(min = 68.dp)) {
        val ink = if (on) Color(0xFF0C111D) else Color.White
        LineIcon(symbol, ink)
        Spacer(Modifier.height(8.dp))
        Text(name, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelLarge)
        Text(state, color = ink.copy(alpha = .7f), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun Pane(title: String, key: String, expanded: String, expand: (String) -> Unit, modifier: Modifier = Modifier,
                 content: @Composable ColumnScope.(Boolean) -> Unit) {
    val g = LocalGlass.current
    val open = key in expanded.split(",")
    val animate = if (g.quality == GlassQuality.LITE) Modifier else Modifier.animateContentSize(spring(Spring.DampingRatioNoBouncy, Spring.StiffnessMediumLow))
    Column(modifier.fillMaxWidth().glass(g).then(animate).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth().clickable { expand(key) }, Arrangement.SpaceBetween) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(if (open) "▴" else "▾")
        }
        content(open)
    }
}

/** Very small copy of the wallpaper stretched full screen: a soft blur that also works on Android 10. */
@Composable
private fun rememberBackdrop(wall: String, quality: GlassQuality): ImageBitmap? {
    val context = LocalContext.current
    val image by produceState<ImageBitmap?>(null, wall, quality) {
        value = if (wall.isEmpty() || quality == GlassQuality.LITE) null else withContext(Dispatchers.IO) {
            runCatching {
                val side = if (quality == GlassQuality.HIGH) 48 else 32
                ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, Uri.parse(wall))) { d, info, _ ->
                    d.setTargetSize(side, maxOf(1, side * info.size.height / info.size.width))
                }.asImageBitmap()
            }.getOrNull()
        }
    }
    return image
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

@Composable
fun ControlCenter(layout: CcLayout, save: (CcLayout) -> Unit, wall: String, openTheater: () -> Unit, close: () -> Unit) {
    val context = LocalContext.current
    val activity = context as ComponentActivity
    val audio = remember { context.getSystemService(AudioManager::class.java) }
    val notifications = remember { context.getSystemService(NotificationManager::class.java) }
    val camera = remember { context.getSystemService(CameraManager::class.java) }
    val perf = LocalPerf.current
    var tick by remember { mutableIntStateOf(0) }
    var torch by remember { mutableStateOf(false) }
    var expanded by rememberSaveable { mutableStateOf("") }
    var editing by rememberSaveable { mutableStateOf(false) }
    var explain by remember { mutableStateOf(false) }
    BackHandler { if (editing) editing = false else close() }
    WhileVisible(perf.updateFactor) { while (true) { delay(800L * perf.updateFactor); tick++ } }

    val quality = if (perf.level == AnimLevel.LOW) GlassQuality.LITE else layout.quality
    val theme = LocalThemeTop.current
    // Tint follows the wallpaper when there is one, otherwise the theme
    val tint by produceState(theme, wall, theme) { value = if (wall.isEmpty()) theme else coloursFrom(context, wall)?.let { Color(it.second) } ?: theme }
    val backdrop = rememberBackdrop(wall, quality)
    val glass = Glass(quality, tint, MaterialTheme.colorScheme.primary)

    fun go(intent: Intent) = runCatching { context.startActivity(intent) }
        .onFailure { toast(context, say("Not available on this device", "Tidak tersedia pada peranti ini")) }
    fun go(action: String, own: Boolean = false) =
        go(Intent(action).apply { if (own) data = Uri.parse("package:${context.packageName}") })
    fun expand(key: String) {
        val list = expanded.split(",").filter { it.isNotEmpty() }
        expanded = (if (key in list) list - key else list + key).joinToString(",")
    }

    // tick re-reads system state, so changes made elsewhere show up
    tick
    val resolver = context.contentResolver
    val unknown = say("Not available", "Tidak tersedia")
    fun onOff(v: Boolean?) = if (v == null) unknown else if (v) say("On", "Hidup") else say("Off", "Mati")
    val canWrite = Settings.System.canWrite(context)
    val wifi = runCatching { context.applicationContext.getSystemService(WifiManager::class.java).isWifiEnabled }.getOrNull()
    val bluetooth = runCatching { context.getSystemService(BluetoothManager::class.java).adapter?.isEnabled }.getOrNull()
    val airplane = Settings.Global.getInt(resolver, Settings.Global.AIRPLANE_MODE_ON, 0) == 1
    val net = context.getSystemService(ConnectivityManager::class.java).let { cm -> cm.getNetworkCapabilities(cm.activeNetwork) }
    val network = when {
        net == null -> say("No network", "Tiada rangkaian")
        else -> (if (net.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) "Wi-Fi" else if (net.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) say("Mobile data", "Data mudah alih") else say("Network", "Rangkaian")) +
            if (net.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)) say(" · internet available", " · internet tersedia") else say(" · no internet confirmed", " · internet tidak disahkan")
    }
    val autoLight = Settings.System.getInt(resolver, Settings.System.SCREEN_BRIGHTNESS_MODE, 0) == Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC
    val dark = LocalConfiguration.current.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
    val rotate = Settings.System.getInt(resolver, Settings.System.ACCELEROMETER_ROTATION, 0) == 1
    val dnd = notifications.currentInterruptionFilter.let { it != NotificationManager.INTERRUPTION_FILTER_ALL && it != NotificationManager.INTERRUPTION_FILTER_UNKNOWN }
    val saverOn = context.getSystemService(PowerManager::class.java).isPowerSaveMode
    val muted = audio.isStreamMute(AudioManager.STREAM_MUSIC)
    val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).toFloat()
    var volume by remember(tick) { mutableFloatStateOf(audio.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat()) }
    var brightness by remember(autoLight) { mutableFloatStateOf(Settings.System.getInt(resolver, Settings.System.SCREEN_BRIGHTNESS, 128) / 255f) }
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
    val player = runCatching {
        context.getSystemService(MediaSessionManager::class.java).getActiveSessions(ComponentName(context, MediaListener::class.java)).firstOrNull()
    }.getOrNull()

    fun tileInfo(id: String): Triple<String, String, Pair<String, Boolean>> = when (id) {
        "focus" -> Triple("focus", say("Focus", "Fokus"), onOff(dnd) to dnd)
        "record" -> Triple("record", say("Screen record", "Rakam skrin"), say("System only", "Guna sistem") to false)
        "screenshot" -> Triple("screenshot", say("Screenshot", "Tangkap skrin"), say("Launcher only", "Launcher sahaja") to false)
        "cast" -> Triple("cast", say("Screen cast", "Siaran skrin"), say("Open settings", "Buka tetapan") to false)
        "torch" -> Triple("torch", say("Flashlight", "Lampu suluh"), (if (flashId == null) unknown else onOff(torch)) to torch)
        else -> Triple("battery", say("Battery saver", "Penjimat bateri"), onOff(saverOn) to saverOn)
    }
    fun act(id: String) {
        when (id) {
            "focus" -> if (notifications.isNotificationPolicyAccessGranted) notifications.setInterruptionFilter(
                if (dnd) NotificationManager.INTERRUPTION_FILTER_ALL else NotificationManager.INTERRUPTION_FILTER_PRIORITY)
            else go(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
            "record" -> explain = true
            "screenshot" -> { close(); Handler(Looper.getMainLooper()).postDelayed({ captureLauncher(activity) }, 600) }
            "cast" -> go(Settings.ACTION_CAST_SETTINGS)
            "torch" -> if (flashId == null) toast(context, unknown) else runCatching { camera.setTorchMode(flashId, !torch) }.onFailure { toast(context, unknown) }
            else -> go(Settings.ACTION_BATTERY_SAVER_SETTINGS)
        }
        tick++
    }

    val connectivity: @Composable () -> Unit = {
        Pane(say("Connectivity", "Sambungan"), "net", expanded, ::expand) { open ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GlassTile("wifi", "Wi-Fi", onOff(wifi), wifi == true, Modifier.weight(1f)) { go(Settings.Panel.ACTION_WIFI) }
                GlassTile("bluetooth", "Bluetooth", onOff(bluetooth), bluetooth == true, Modifier.weight(1f)) { go(Settings.ACTION_BLUETOOTH_SETTINGS) }
                GlassTile("plane", say("Airplane", "Pesawat"), onOff(airplane), airplane, Modifier.weight(1f)) { go(Settings.ACTION_AIRPLANE_MODE_SETTINGS) }
            }
            Text(network)
            if (open) {
                Text(say("Android only lets you switch these in its own settings.", "Android hanya membenarkan suis ini diubah dalam tetapannya."), style = MaterialTheme.typography.bodySmall)
                TextButton({ go(Settings.Panel.ACTION_INTERNET_CONNECTIVITY) }) { Text(say("Internet panel", "Panel internet")) }
            }
        }
    }
    val media: @Composable () -> Unit = {
        Pane(say("Media", "Media"), "media", expanded, ::expand) { open ->
            val data = player?.metadata
            val state = player?.playbackState
            val playing = state?.state == PlaybackState.STATE_PLAYING
            val art = data?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART) ?: data?.getBitmap(MediaMetadata.METADATA_KEY_ART)
            val length = data?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L
            val position = if (state == null) 0L else (state.position + if (playing) ((SystemClock.elapsedRealtime() - state.lastPositionUpdateTime) * state.playbackSpeed).toLong() else 0L)
                .coerceIn(0L, maxOf(length, 0L))
            var seek by remember { mutableStateOf<Float?>(null) }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                val size = if (open) 120.dp else 64.dp
                if (art != null) Image(art.asImageBitmap(), say("Album artwork", "Kulit album"), Modifier.size(size).clip(RoundedCornerShape(16.dp)), contentScale = ContentScale.Crop)
                else Box(Modifier.size(size).glass(glass, 12), Alignment.Center) { LineIcon("music") }
                Column(Modifier.weight(1f)) {
                    Text(data?.getString(MediaMetadata.METADATA_KEY_TITLE) ?: say("Nothing playing", "Tiada lagu dimainkan"), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(data?.getString(MediaMetadata.METADATA_KEY_ARTIST).orEmpty(), maxLines = 1, style = MaterialTheme.typography.bodySmall)
                }
            }
            Slider(seek ?: position.toFloat(), { seek = it }, enabled = length > 0, valueRange = 0f..maxOf(length, 1L).toFloat(),
                onValueChangeFinished = { seek?.let { player?.transportControls?.seekTo(it.toLong()) }; seek = null })
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly) {
                TextButton({ player?.transportControls?.skipToPrevious() }, enabled = player != null) { LineIcon("prev") }
                FilledTonalButton({ if (playing) player?.transportControls?.pause() else player?.transportControls?.play() }, enabled = player != null) { LineIcon(if (playing) "pause" else "play") }
                TextButton({ player?.transportControls?.skipToNext() }, enabled = player != null) { LineIcon("next") }
            }
            if (!listener) TextButton({ go(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS) }) { Text(say("Allow Notification access for media controls", "Benarkan akses Notifikasi untuk kawalan media")) }
        }
    }
    val display: @Composable () -> Unit = {
        Pane(say("Display", "Paparan"), "display", expanded, ::expand) { open ->
            Text(say("Brightness", "Kecerahan"))
            Slider(brightness, {
                brightness = it
                if (canWrite) {
                    Settings.System.putInt(resolver, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
                    Settings.System.putInt(resolver, Settings.System.SCREEN_BRIGHTNESS, (it * 255).toInt())
                } else activity.window.attributes = activity.window.attributes.apply { screenBrightness = it }
            }, valueRange = 0.05f..1f)
            if (!canWrite) TextButton({ go(Settings.ACTION_MANAGE_WRITE_SETTINGS, true) }) { Text(say("Allow system brightness and rotation", "Benarkan kecerahan dan pusingan sistem")) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                fun write(key: String, value: Int) { if (canWrite) { Settings.System.putInt(resolver, key, value); tick++ } else go(Settings.ACTION_MANAGE_WRITE_SETTINGS, true) }
                GlassTile("auto", say("Auto light", "Auto cerah"), onOff(autoLight), autoLight, Modifier.weight(1f)) { write(Settings.System.SCREEN_BRIGHTNESS_MODE, if (autoLight) 0 else 1) }
                GlassTile("dark", say("Dark mode", "Mod gelap"), onOff(dark), dark, Modifier.weight(1f)) { go(Settings.ACTION_DISPLAY_SETTINGS) }
                GlassTile("rotate", say("Rotation", "Pusingan"), onOff(rotate), rotate, Modifier.weight(1f)) { write(Settings.System.ACCELEROMETER_ROTATION, if (rotate) 0 else 1) }
            }
            if (open) TextButton({ go(Settings.ACTION_DISPLAY_SETTINGS) }) { Text(say("Display settings", "Tetapan paparan")) }
        }
    }
    val sound: @Composable () -> Unit = {
        Pane(say("Audio", "Audio"), "audio", expanded, ::expand) { open ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(say("Volume", "Kelantangan"), Modifier.weight(1f))
                TextButton({ runCatching { audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_TOGGLE_MUTE, 0) }; tick++ }) {
                    Text(if (muted) say("Unmute", "Bunyikan") else say("Mute", "Senyap"))
                }
            }
            Slider(volume, { volume = it; runCatching { audio.setStreamVolume(AudioManager.STREAM_MUSIC, it.roundToInt(), 0) } }, valueRange = 0f..max, enabled = !audio.isVolumeFixed)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GlassTile("out", say("Output", "Output"), say("Choose", "Pilih"), false, Modifier.weight(1f)) { go("android.settings.panel.action.VOLUME") }
                GlassTile("eq", "Equalizer", say("System", "Sistem"), false, Modifier.weight(1f)) {
                    go(Intent(AudioEffect.ACTION_DISPLAY_AUDIO_EFFECT_CONTROL_PANEL).putExtra(AudioEffect.EXTRA_PACKAGE_NAME, context.packageName).putExtra(AudioEffect.EXTRA_AUDIO_SESSION, 0))
                }
                GlassTile("music", "Home Theater", say("Audio center", "Pusat audio"), false, Modifier.weight(1f)) { close(); openTheater() }
            }
            if (open) audioOutputs(context).forEach { Text("${it.link.name} · ${it.name}", style = MaterialTheme.typography.bodySmall) }
        }
    }
    val quick: @Composable () -> Unit = {
        val columns = 3
        var cellW by remember { mutableIntStateOf(0) }
        var cellH by remember { mutableIntStateOf(0) }
        var dragId by remember { mutableStateOf<String?>(null) }
        var drag by remember { mutableStateOf(Offset.Zero) }
        Pane(say("Quick actions", "Tindakan pantas"), "quick", expanded, ::expand) {
            val latest by rememberUpdatedState(layout)
            Text(if (editing) say("Hold and drag to move. Tap to hide or show.", "Tekan lama dan seret untuk pindah. Ketik untuk sembunyi atau papar.")
                else say("Hold a tile to rearrange.", "Tekan lama jubin untuk susun."), style = MaterialTheme.typography.bodySmall)
            val ids = if (editing) layout.visible + layout.order.filter { it in layout.hidden } else layout.visible
            ids.chunked(columns).forEach { row ->
                Row(Modifier.zIndex(if (dragId in row) 1f else 0f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { id ->
                        key(id) {
                            val (symbol, name, state) = tileInfo(id)
                            val movable = id !in layout.hidden
                            Box(Modifier.weight(1f).zIndex(if (dragId == id) 1f else 0f).onSizeChanged { cellW = it.width; cellH = it.height }
                                .offset { if (dragId == id) IntOffset(drag.x.roundToInt(), drag.y.roundToInt()) else IntOffset.Zero }
                                .pointerInput(id, movable) {
                                    if (movable) detectDragGesturesAfterLongPress(
                                        onDragStart = { editing = true; dragId = id; drag = Offset.Zero },
                                        onDrag = { change, amount -> change.consume(); drag += amount },
                                        onDragEnd = {
                                            val now = latest
                                            save(now.move(id, dragTarget(now.visible.indexOf(id), drag.x, drag.y, cellW.toFloat(), cellH.toFloat(), columns, now.visible.size)))
                                            dragId = null
                                        },
                                        onDragCancel = { dragId = null })
                                }) {
                                GlassTile(symbol, name, if (editing) (if (movable) say("Shown", "Dipapar") else say("Hidden", "Disembunyi")) else state.first,
                                    !editing && state.second, Modifier.fillMaxWidth()) { if (editing) save(layout.toggle(id)) else act(id) }
                            }
                        }
                    }
                    repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
            TextButton({ editing = !editing }) { Text(if (editing) say("Done", "Selesai") else say("Edit tiles", "Edit jubin")) }
        }
    }
    val more: @Composable () -> Unit = {
        Pane(say("Settings and permissions", "Tetapan dan kebenaran"), "more", expanded, ::expand) { open ->
            Text(say("Glass quality", "Kualiti kaca"))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GlassQuality.entries.forEach { q -> FilterChip(layout.quality == q, { save(layout.copy(quality = q)) }, { Text(q.name.lowercase().replaceFirstChar { it.uppercase() }) }) }
            }
            if (perf.level == AnimLevel.LOW) Text(say("Lite glass is in use because of Lite Mode or battery saving.", "Kaca Lite digunakan kerana Mod Lite atau penjimatan bateri."), style = MaterialTheme.typography.bodySmall)
            if (open) {
                @Composable fun link(label: String, action: String, status: String = "", own: Boolean = false) =
                    TextButton({ go(action, own) }, Modifier.fillMaxWidth()) { Text(label, Modifier.weight(1f)); Text(status) }
                fun allowed(ok: Boolean) = if (ok) say("Allowed", "Dibenarkan") else say("Not allowed", "Tidak dibenarkan")
                link(say("Notification access", "Akses notifikasi"), Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS, allowed(listener))
                link(say("Do Not Disturb access", "Akses Jangan Ganggu"), Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS, allowed(notifications.isNotificationPolicyAccessGranted))
                link(say("Modify settings", "Ubah tetapan"), Settings.ACTION_MANAGE_WRITE_SETTINGS, allowed(canWrite), true)
                listOf("Default launcher" to Settings.ACTION_HOME_SETTINGS, "Wi-Fi" to Settings.ACTION_WIFI_SETTINGS, "Bluetooth" to Settings.ACTION_BLUETOOTH_SETTINGS,
                    "Display" to Settings.ACTION_DISPLAY_SETTINGS, "Sound" to Settings.ACTION_SOUND_SETTINGS, "Battery saver" to Settings.ACTION_BATTERY_SAVER_SETTINGS,
                    "Apps" to Settings.ACTION_APPLICATION_SETTINGS, "Storage" to Settings.ACTION_INTERNAL_STORAGE_SETTINGS,
                    "Date and time" to Settings.ACTION_DATE_SETTINGS, "All settings" to Settings.ACTION_SETTINGS).forEach { (label, action) -> link(label, action) }
                link("Cinematic OS app details", Settings.ACTION_APPLICATION_DETAILS_SETTINGS, own = true)
            }
        }
    }

    CompositionLocalProvider(LocalGlass provides glass, LocalContentColor provides Color.White) {
        Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(lerp(tint, Color.Black, .35f), Color(0xFF05070D))))
            .clickable(remember { MutableInteractionSource() }, null, onClick = close)) {
            if (backdrop != null) Image(backdrop, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alpha = .75f, filterQuality = FilterQuality.Low)
            BoxWithConstraints(Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = 20.dp)
                // Taps between panes must not close the panel
                .clickable(remember { MutableInteractionSource() }, null) {}) {
                val wide = maxWidth > 700.dp
                Column(Modifier.widthIn(max = 980.dp).align(Alignment.TopCenter).fillMaxSize()) {
                    // Swipe up on the header to close
                    var pulled by remember { mutableFloatStateOf(0f) }
                    Row(Modifier.fillMaxWidth().pointerInput(Unit) {
                        detectVerticalDragGestures(onDragStart = { pulled = 0f }, onDragEnd = { if (pulled < -60f) close() }) { _, dy -> pulled += dy }
                    }.padding(vertical = 14.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                        Text(say("Control Center", "Pusat Kawalan"), style = MaterialTheme.typography.headlineSmall)
                        TextButton(close) { Text(tr("Close"), color = Color.White) }
                    }
                    Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
                        if (wide) Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            Column(Modifier.weight(1f), Arrangement.spacedBy(14.dp)) { connectivity(); display(); quick() }
                            Column(Modifier.weight(1f), Arrangement.spacedBy(14.dp)) { media(); sound(); more() }
                        } else Column(verticalArrangement = Arrangement.spacedBy(14.dp)) { connectivity(); media(); display(); sound(); quick(); more() }
                    }
                }
            }
        }
    }
    if (explain) AlertDialog({ explain = false },
        title = { Text(say("Screen recording", "Rakaman skrin")) },
        text = { Text(say("CinematicOS does not record the screen. Use the tablet's own screen recorder from the system quick settings.",
            "CinematicOS tidak merakam skrin. Guna perakam skrin tablet daripada tetapan pantas sistem.")) },
        confirmButton = { TextButton({ explain = false }) { Text("OK") } })
}
