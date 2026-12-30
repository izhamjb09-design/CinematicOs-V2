package com.cinematic.os

import android.annotation.SuppressLint
import android.app.NotificationManager
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

/** 0 off, 1 calm, 2 cinematic. Already 0 when Lite mode or reduced motion is in use. */
val LocalHomeAnim = compositionLocalOf { 0 }
/** Opens a page of the launcher's own settings panel. */
val LocalOpenPanel = staticCompositionLocalOf<(String) -> Unit> { {} }

/** Fades and lifts an item into place once, a little later for each following item. */
fun Modifier.appear(index: Int, since: Long = android.os.SystemClock.uptimeMillis()): Modifier = composed {
    // Only for what is there when a page opens; items met while scrolling have the scroll reveal
    val on = LocalHomeAnim.current > 0 && remember { android.os.SystemClock.uptimeMillis() - since < 700 }
    if (!on) return@composed this
    val shown = remember { Animatable(if (on) 0f else 1f) }
    LaunchedEffect(Unit) { if (shown.value < 1f) { delay(index.coerceAtMost(14) * 20L); shown.animateTo(1f, spring(.95f, 170f)) } }
    graphicsLayer { alpha = shown.value; translationY = (1f - shown.value) * 20.dp.toPx(); val s = .975f + .025f * shown.value; scaleX = s; scaleY = s }
}

private fun toast(context: Context, text: String) = Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
private fun system(context: Context, action: String, own: Boolean = false) = runCatching {
    context.startActivity(Intent(action).apply { if (own) data = Uri.parse("package:${context.packageName}") })
}.onFailure { toast(context, say("Not available on this device", "Tidak tersedia pada peranti ini")) }

// ---- Switches the launcher can really operate ----

class Quick(val icon: String, val name: String, val on: Boolean, val click: () -> Unit)
class QuickSet(val wifi: Quick, val bluetooth: Quick, val focus: Quick, val torch: Quick)

/** Bluetooth can be switched by an app up to Android 12. Later versions show a small question instead. */
@SuppressLint("MissingPermission")
@Suppress("DEPRECATION")
fun toggleBluetooth(context: Context, openPanel: (String) -> Unit) {
    val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter ?: return toast(context, say("No Bluetooth", "Tiada Bluetooth"))
    if (Build.VERSION.SDK_INT >= 31 && !bluetoothAllowed(context)) return openPanel("bt")
    val on = adapter.isEnabled
    val done = Build.VERSION.SDK_INT < 33 && runCatching { if (on) adapter.disable() else adapter.enable() }.getOrDefault(false)
    if (!done) if (!on) runCatching { context.startActivity(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)) } else system(context, Settings.ACTION_BLUETOOTH_SETTINGS)
}

@Composable
fun rememberQuick(): QuickSet {
    val context = LocalContext.current
    val openPanel = LocalOpenPanel.current
    var tick by remember { mutableIntStateOf(0) }
    var torch by remember { mutableStateOf(false) }
    WhileVisible(Unit) { while (true) { delay(1500); tick++ } }
    val camera = remember { context.getSystemService(CameraManager::class.java) }
    val flash = remember { runCatching { camera.cameraIdList.firstOrNull { camera.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true } }.getOrNull() }
    DisposableEffect(flash) {
        val callback = object : CameraManager.TorchCallback() { override fun onTorchModeChanged(id: String, on: Boolean) { if (id == flash) torch = on } }
        if (flash != null) camera.registerTorchCallback(callback, Handler(Looper.getMainLooper()))
        onDispose { if (flash != null) camera.unregisterTorchCallback(callback) }
    }
    tick
    val wifi = runCatching { context.applicationContext.getSystemService(WifiManager::class.java).isWifiEnabled }.getOrDefault(false)
    val bt = runCatching { context.getSystemService(BluetoothManager::class.java).adapter?.isEnabled }.getOrNull() == true
    val notes = context.getSystemService(NotificationManager::class.java)
    val dnd = notes.currentInterruptionFilter > NotificationManager.INTERRUPTION_FILTER_ALL
    return QuickSet(Quick("wifi", "Wi-Fi", wifi) { system(context, Settings.Panel.ACTION_WIFI) },
        Quick("bluetooth", "Bluetooth", bt) { toggleBluetooth(context, openPanel); tick++ },
        Quick("focus", tr("Do Not Disturb"), dnd) { toggleFocus(context); tick++ },
        Quick("torch", tr("Torch"), torch) { if (flash == null) toast(context, say("This tablet has no flashlight", "Tablet ini tiada lampu suluh")) else runCatching { camera.setTorchMode(flash, !torch) } })
}

fun toggleFocus(context: Context) {
    val notes = context.getSystemService(NotificationManager::class.java)
    if (!notes.isNotificationPolicyAccessGranted) system(context, Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
    else notes.setInterruptionFilter(if (notes.currentInterruptionFilter > NotificationManager.INTERRUPTION_FILTER_ALL) NotificationManager.INTERRUPTION_FILTER_ALL else NotificationManager.INTERRUPTION_FILTER_PRIORITY)
}

// ---- Parts of every settings page ----

@Composable
fun PanelRow(title: String, note: String = "", icon: String? = null, color: Color = Color.Gray, end: @Composable () -> Unit = { LineIcon("right", LocalContentColor.current.copy(alpha = .7f), 18.dp) }, click: () -> Unit) {
    val plain = LocalPlainRows.current
    val space = LocalSys.current.space / 100f
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed && !plain) .97f else 1f, label = "row")
    val base = if (plain) Modifier.fillMaxWidth().rowLine().clickable(source, ripple(), onClick = click).heightIn(min = 66.dp * space).padding(vertical = 11.dp * space)
        else Modifier.reveal().fillMaxWidth().graphicsLayer { scaleX = scale; scaleY = scale }.clip(RoundedCornerShape(18.dp)).background(if (pressed) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent)
            .clickable(source, ripple(), onClick = click).heightIn(min = 64.dp * space).padding(horizontal = 14.dp, vertical = 9.dp * space)
    Row(base, Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
        if (icon != null && !plain) Box(Modifier.size(44.dp).clip(CircleShape).background(color), Alignment.Center) { LineIcon(icon, Color.White) }
        Column(Modifier.weight(1f)) {
            Text(title, style = if (plain) MaterialTheme.typography.bodyLarge else MaterialTheme.typography.titleMedium)
            if (note.isNotEmpty()) Text(note, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onBackground.copy(alpha = .7f), maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        end()
    }
}

@Composable
fun PanelSwitch(title: String, note: String = "", on: Boolean, change: (Boolean) -> Unit) = PanelRow(title, note, end = { SquashSwitch(on) }) { SoundEngine.play(if (on) Fx.OFF else Fx.ON); change(!on) }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PanelChoice(title: String, names: List<String>, chosen: Int, pick: (Int) -> Unit) {
    val plain = LocalPlainRows.current
    val ink = MaterialTheme.colorScheme.onBackground
    // Three and more choices stand in one pill, so that a page stays easy to take in
    if (names.size > 2 && plain && LocalLook.current.skin == Skin.ONEUI) return OneChoice(title, names, chosen, pick)
    if (names.size > 2) { Row(Modifier.fillMaxWidth().rowLine().padding(horizontal = if (plain) 0.dp else 14.dp, vertical = 9.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) { Text(title, Modifier.weight(1f), style = if (plain) MaterialTheme.typography.bodyLarge else MaterialTheme.typography.titleMedium); PillChoice(title, names, chosen, pick) }; return }
    // On or off is a switch; two other choices share one pill
    val yes = setOf("On", "Hidup", "Yes", "Ya"); val no = setOf("Off", "Mati", "Tutup", "No", "Tidak")
    if (names.size == 2 && names.any { it in no }) { val off = names.indexOfFirst { it in no }; return PanelSwitch(if (names[1 - off] in yes) title else title + ": " + names[1 - off], "", chosen != off) { pick(if (it) 1 - off else off) } }
    if (names.size == 2 && names.all { it.length < 22 }) { Row(Modifier.fillMaxWidth().rowLine().padding(horizontal = if (plain) 0.dp else 14.dp, vertical = 9.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) { Text(title, Modifier.weight(1f), style = if (plain) MaterialTheme.typography.bodyLarge else MaterialTheme.typography.titleMedium); GlideChoice(names, chosen, Modifier.width(300.dp), ink, MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.onPrimary, pick) }; return }
    Column(Modifier.fillMaxWidth().rowLine().padding(horizontal = if (plain) 0.dp else 14.dp, vertical = if (plain) 13.dp else 8.dp), verticalArrangement = Arrangement.spacedBy(if (plain) 11.dp else 8.dp)) {
        Text(title, style = if (plain) MaterialTheme.typography.bodyLarge else MaterialTheme.typography.titleMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            names.forEachIndexed { i, name ->
                val on = i == chosen
                val shape = RoundedCornerShape(if (plain) 11.dp else 14.dp)
                val look = if (plain) (if (on) Modifier.background(MaterialTheme.colorScheme.primary.copy(alpha = .32f)) else Modifier.border(1.dp, ink.copy(alpha = .28f), shape)) else Modifier.background(if (on) MaterialTheme.colorScheme.primary else ink.copy(alpha = .1f))
                Box(Modifier.clip(shape).then(look).clickable { pick(i) }.semantics { selected = on }.heightIn(min = if (plain) 42.dp else 46.dp).padding(horizontal = 16.dp), Alignment.Center) {
                    Text(name, color = if (on && !plain) MaterialTheme.colorScheme.onPrimary else ink, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

/** Tall slider with its icon inside, used for volume and brightness. */
@Composable
fun FatSlider(icon: String, label: String, value: Float, enabled: Boolean = true, change: (Float) -> Unit) {
    if (LocalPlainRows.current) return PlainSlider(label, "${(value * 100).roundToInt()}%", value.coerceIn(0f, 1f), 0f..1f, enabled, {}, change)
    val latest by rememberUpdatedState(change)
    val fill = MaterialTheme.colorScheme.primary
    Box(Modifier.fillMaxWidth().height(58.dp).clip(RoundedCornerShape(20.dp)).background(LocalContentColor.current.copy(alpha = .13f))
        .semantics { contentDescription = "$label ${(value * 100).roundToInt()}%" }
        .pointerInput(enabled) { if (enabled) detectTapGestures { latest((it.x / size.width).coerceIn(0f, 1f)) } }
        .pointerInput(enabled) { if (enabled) detectHorizontalDragGestures { c, _ -> c.consume(); latest((c.position.x / size.width).coerceIn(0f, 1f)) } }, Alignment.CenterStart) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(value.coerceIn(.0f, 1f)).background(if (enabled) fill else fill.copy(alpha = .3f)))
        Row(Modifier.padding(horizontal = 18.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            val ink = if (fill.luminance() > .3f && enabled) Color(0xFF111318) else LocalContentColor.current
            LineIcon(icon, if (value > .1f) ink else LocalContentColor.current)
            Text(label, color = if (value > .28f) ink else LocalContentColor.current, style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
private fun rememberPoll(): Int { var t by remember { mutableIntStateOf(0) }; WhileVisible(Unit) { while (true) { delay(1200); t++ } }; return t }

/** Volume of every sound type, silent mode and the way to the equalizer. */
@Composable
fun ColumnScope.SoundPage() {
    val context = LocalContext.current
    val audio = remember { context.getSystemService(AudioManager::class.java) }
    val panel = LocalOpenPanel.current
    val poll = rememberPoll()
    var local by remember { mutableIntStateOf(0) }
    Column(verticalArrangement = Arrangement.spacedBy(if (LocalPlainRows.current) 0.dp else 10.dp)) {
        listOf(Triple(AudioManager.STREAM_MUSIC, "music", say("Media", "Media")), Triple(AudioManager.STREAM_RING, "bell", say("Ringtone", "Nada dering")),
            Triple(AudioManager.STREAM_NOTIFICATION, "bell", say("Notifications", "Notifikasi")), Triple(AudioManager.STREAM_ALARM, "focus", say("Alarm", "Penggera"))).forEach { (stream, icon, name) ->
            val max = audio.getStreamMaxVolume(stream).coerceAtLeast(1)
            val level = remember(poll, local) { audio.getStreamVolume(stream) / max.toFloat() }
            FatSlider(icon, name, level, !audio.isVolumeFixed) {
                runCatching { audio.setStreamVolume(stream, (it * max).roundToInt(), 0) }.onFailure { toast(context, say("Do Not Disturb is blocking this", "Mod Jangan Ganggu menyekat perubahan ini")) }
                local++
            }
        }
    }
    val mode = remember(poll, local) { audio.ringerMode }
    PanelChoice(say("Sound mode", "Mod bunyi"), listOf(say("Sound", "Bunyi"), say("Vibrate", "Getar"), say("Silent", "Senyap")), when (mode) { AudioManager.RINGER_MODE_NORMAL -> 0; AudioManager.RINGER_MODE_VIBRATE -> 1; else -> 2 }) {
        runCatching { audio.ringerMode = listOf(AudioManager.RINGER_MODE_NORMAL, AudioManager.RINGER_MODE_VIBRATE, AudioManager.RINGER_MODE_SILENT)[it] }
            .onFailure { system(context, Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS) }
        local++
    }
    PanelRow("Equalizer", say("Bands, bass and presets", "Jalur bunyi, bass dan pratetap"), "eq", Color(0xFF8B5CF6)) { panel("eq") }
    val outputs = remember(poll) { audioOutputs(context).joinToString(", ") { it.name }.ifEmpty { say("Tablet speakers", "Pembesar suara tablet") } }
    PanelRow(say("Playing through", "Bunyi keluar di"), outputs, "out", Color(0xFF2F8FD8)) { panel("bt") }
}

@Composable
fun ColumnScope.EqualizerPage(config: EqConfig, save: (EqConfig) -> Unit) {
    LaunchedEffect(Unit) { kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { EqEngine.probe() } }
    val ready = EqEngine.available
    val bands = EqEngine.bands
    val range = EqEngine.range
    fun levels() = List(bands.size) { config.levels.getOrNull(it) ?: 0 }
    if (ready == false) Text(say("This tablet does not let the launcher shape its shared sound yet. Start a song in your music app, then come back: apps that share their audio session can still be equalized.",
        "Tablet ini belum membenarkan launcher mengubah bunyi keseluruhan. Mainkan lagu dalam app muzik, kemudian kembali ke sini: app yang berkongsi sesi audio masih boleh diubah."), Modifier.padding(14.dp))
    PanelSwitch("Equalizer", if (ready == true) say("Works while CinematicOS is running", "Berfungsi selagi CinematicOS berjalan") else "", config.on) { save(config.copy(on = it, levels = levels())) }
    if (bands.isEmpty()) return
    val shapes = listOf(say("Flat", "Rata") to listOf(0f, 0f, 0f, 0f, 0f), "Bass" to listOf(.6f, .4f, 0f, 0f, 0f), "Vocal" to listOf(-.2f, 0f, .4f, .35f, 0f),
        "Rock" to listOf(.4f, .2f, -.1f, .25f, .4f), "Pop" to listOf(-.1f, .2f, .35f, .2f, -.1f), "Treble" to listOf(0f, 0f, .1f, .35f, .5f))
    fun shape(s: List<Float>) = List(bands.size) { i -> val at = if (bands.size == 1) 0f else i * 4f / (bands.size - 1); val a = at.toInt().coerceAtMost(3); ((s[a] + (s[a + 1] - s[a]) * (at - a)) * range.last).roundToInt() }
    PanelChoice(say("Presets", "Pratetap"), shapes.map { it.first }, shapes.indexOfFirst { shape(it.second) == levels() }) { save(config.copy(on = true, levels = shape(shapes[it].second))) }
    Row(Modifier.fillMaxWidth().height(240.dp).padding(14.dp), Arrangement.SpaceEvenly) {
        bands.forEachIndexed { i, band ->
            var level by remember(config.levels) { mutableFloatStateOf(levels()[i].toFloat()) }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("%+d".format((level / 100).roundToInt()), style = MaterialTheme.typography.labelMedium)
                val fill = MaterialTheme.colorScheme.primary
                Box(Modifier.weight(1f).width(38.dp).clip(RoundedCornerShape(19.dp)).background(MaterialTheme.colorScheme.onBackground.copy(alpha = .12f))
                    .semantics { contentDescription = "${band.hertz} Hz" }
                    .pointerInput(range, config) {
                        fun at(y: Float) { level = range.last - (y / size.height).coerceIn(0f, 1f) * (range.last - range.first) }
                        fun keep() = save(config.copy(on = true, levels = levels().also { }.toMutableList().also { it[i] = level.roundToInt() }))
                        detectTapGestures { at(it.y); keep() }
                    }
                    .pointerInput(range, config) {
                        detectVerticalDragGestures(onDragEnd = { save(config.copy(on = true, levels = levels().toMutableList().also { it[i] = level.roundToInt() })) }) { c, _ ->
                            c.consume(); level = range.last - (c.position.y / size.height).coerceIn(0f, 1f) * (range.last - range.first)
                        }
                    }, Alignment.BottomCenter) {
                    Box(Modifier.fillMaxWidth().fillMaxHeight(((level - range.first) / (range.last - range.first)).coerceIn(.04f, 1f)).background(if (config.on) fill else fill.copy(alpha = .35f)))
                }
                Text(if (band.hertz >= 1000) "${band.hertz / 1000}k" else "${band.hertz}", style = MaterialTheme.typography.labelMedium)
            }
        }
    }
    Box(Modifier.padding(horizontal = 14.dp)) {
        var bass by remember(config.bass) { mutableFloatStateOf(config.bass / 1000f) }
        FatSlider("music", "Bass", bass) { bass = it; save(config.copy(on = true, bass = (it * 1000).roundToInt(), levels = levels())) }
    }
}

@Composable
fun ColumnScope.DisplayPage() {
    val context = LocalContext.current
    val activity = context as ComponentActivity
    val resolver = context.contentResolver
    val poll = rememberPoll()
    var local by remember { mutableIntStateOf(0) }
    val allowed = remember(poll) { Settings.System.canWrite(context) }
    fun read(key: String, other: Int) = Settings.System.getInt(resolver, key, other)
    fun write(key: String, value: Int) { if (allowed) runCatching { Settings.System.putInt(resolver, key, value) } else system(context, Settings.ACTION_MANAGE_WRITE_SETTINGS, true); local++ }
    if (!allowed) PanelRow(say("Allow changes once", "Benarkan sekali sahaja"), say("Android asks for this before a launcher may change brightness, rotation and sleep", "Android perlukan izin ini sebelum launcher boleh ubah kecerahan, pusingan dan masa tidur"), "settings", Color(0xFFE0803A)) { system(context, Settings.ACTION_MANAGE_WRITE_SETTINGS, true) }
    val light = remember(poll, local) { read(Settings.System.SCREEN_BRIGHTNESS, 128) / 255f }
    var shown by remember(light) { mutableFloatStateOf(light) }
    Box(Modifier.padding(horizontal = if (LocalPlainRows.current) 0.dp else 14.dp, vertical = if (LocalPlainRows.current) 0.dp else 6.dp)) {
        FatSlider("settings", say("Brightness", "Kecerahan"), shown) {
            shown = it.coerceAtLeast(.03f)
            if (allowed) { write(Settings.System.SCREEN_BRIGHTNESS_MODE, 0); write(Settings.System.SCREEN_BRIGHTNESS, (shown * 255).toInt()) }
            else activity.window.attributes = activity.window.attributes.apply { screenBrightness = shown }
        }
    }
    val auto = remember(poll, local) { read(Settings.System.SCREEN_BRIGHTNESS_MODE, 0) == 1 }
    val turn = remember(poll, local) { read(Settings.System.ACCELEROMETER_ROTATION, 0) == 1 }
    PanelSwitch(say("Automatic brightness", "Kecerahan automatik"), "", auto) { write(Settings.System.SCREEN_BRIGHTNESS_MODE, if (it) 1 else 0) }
    PanelSwitch(tr("Auto-rotate"), "", turn) { write(Settings.System.ACCELEROMETER_ROTATION, if (it) 1 else 0) }
    val times = listOf(30_000, 60_000, 120_000, 300_000, 600_000, 1_800_000)
    val sleep = remember(poll, local) { read(Settings.System.SCREEN_OFF_TIMEOUT, 60_000) }
    PanelChoice(say("Screen sleeps after", "Skrin tidur selepas"), times.map { if (it < 60_000) "${it / 1000} s" else "${it / 60_000} min" }, times.indexOf(sleep)) { write(Settings.System.SCREEN_OFF_TIMEOUT, times[it]) }
}

@SuppressLint("MissingPermission")
@Composable
fun ColumnScope.BluetoothPage(openHub: () -> Unit) {
    val context = LocalContext.current
    val panel = LocalOpenPanel.current
    val poll = rememberPoll()
    val on = remember(poll) { runCatching { context.getSystemService(BluetoothManager::class.java).adapter?.isEnabled }.getOrNull() }
    if (on == null) { Text(say("This tablet has no Bluetooth", "Tablet ini tiada Bluetooth"), Modifier.padding(14.dp)); return }
    PanelSwitch("Bluetooth", if (on) say("On", "Hidup") else say("Off", "Mati"), on) { if (!bluetoothAllowed(context) && Build.VERSION.SDK_INT >= 31) openHub() else toggleBluetooth(context, panel) }
    val paired = remember(poll) { runCatching { bondedDevices(context) }.getOrDefault(emptyList()) }
    paired.forEach { d -> PanelRow(runCatching { d.name }.getOrNull() ?: d.address, say("Paired", "Dipasangkan"), "bluetooth", Color(0xFF2F8FD8), end = {}) { openHub() } }
    PanelRow(say("Search, battery and names", "Cari, bateri dan nama"), say("Bluetooth center", "Pusat Bluetooth"), "nearby", Color(0xFF1FA39A)) { openHub() }
}

/** The one switch that keeps the tablet's own bar away. Only the person can turn it on, in Android's settings. */
@Composable
fun GuardHint(always: Boolean) {
    val context = LocalContext.current
    val memory = remember { context.getSharedPreferences("hints", Context.MODE_PRIVATE) }
    var on by remember { mutableStateOf(EdgeGuard.enabled(context)) }
    var hidden by remember { mutableStateOf(memory.getBoolean("guard", false)) }
    WhileVisible(Unit) { while (true) { on = EdgeGuard.enabled(context); delay(5000) } }
    fun open() { system(context, Settings.ACTION_ACCESSIBILITY_SETTINGS) }
    if (always) PanelRow(say("Block the tablet's notification bar", "Sekat bar notifikasi asal"), if (on) say("On", "Hidup") else say("Off. Turn on CinematicOS in Accessibility", "Mati. Hidupkan CinematicOS dalam Kebolehcapaian"), "bell", Color(0xFFD8475C)) { open() }
    else if (!on && !hidden) Surface(shape = RoundedCornerShape(Radius.medium), color = MaterialTheme.colorScheme.surface.copy(alpha = .7f), contentColor = MaterialTheme.colorScheme.onBackground) {
        Column(Modifier.fillMaxWidth().padding(18.dp), Arrangement.spacedBy(10.dp)) {
            Text(say("Tablet's own bar still coming down?", "Bar asal tablet masih turun?"), style = MaterialTheme.typography.titleMedium)
            Text(say("Android needs your permission once. Open Accessibility, choose \"CinematicOS: sekat bar notifikasi\" under installed services, and turn it on. It cannot read your screen.",
                "Android perlukan izin anda sekali sahaja. Buka Kebolehcapaian, pilih \"CinematicOS: sekat bar notifikasi\" di bahagian perkhidmatan dipasang, dan hidupkan. Ia tidak boleh membaca skrin anda."))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button({ open() }) { Text(say("Open settings", "Buka tetapan")) }
                TextButton({ hidden = true; memory.edit().putBoolean("guard", true).apply() }) { Text(say("Not now", "Tidak perlu")) }
            }
        }
    }
}
