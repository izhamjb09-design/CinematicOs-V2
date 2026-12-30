package com.cinematic.os

import android.Manifest
import android.app.KeyguardManager
import android.app.NotificationManager
import android.app.admin.DevicePolicyManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.camera2.CameraManager
import android.location.LocationManager
import android.media.AudioManager
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.Preferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * The pages of the settings app. Every switch here changes something at once: CinematicOS's own choices are kept in its DataStore,
 * Android's own are read from Android each time and written with Android's permission. What this tablet lacks is said, not shown as a switch.
 */
class SetHost(private val vm: LauncherViewModel, val prefs: Prefs, val cc: CcLayout, val perf: PerfConfig, val apps: List<App>, val kids: App?, val go: (String) -> Unit, val leave: (String) -> Unit, val open: (App) -> Unit) {
    fun sys(c: SysConfig) = vm.update(SYS) { c.encode() }
    fun glass(l: GlassLook) = vm.update(GLASS) { l.encode() }
    fun cc(c: CcLayout) = vm.update(CC) { c.encode() }
    fun sound(c: SoundConfig) = vm.update(SOUNDS) { c.encode() }
    fun entries(l: List<Entry>) = vm.update(ENTRIES) { entriesText(l) }
    fun works(w: Works) = vm.update(WORKS) { w.encode() }
    fun work(name: String) { val (w, c) = Works.decode(prefs.works).to(name, prefs.normal); works(w); normal(c) }
    val kit get() = Kits.of(prefs.kits, CinematicThemeEngine.now, prefs.normal)
    fun kit(k: Kit) = CinematicThemeEngine.now.let { s -> vm.update(KITS) { Kits.put(it, s, k) } }
    fun freshKit(which: Skin?) { vm.update(KITS) { if (which == null) "" else Kits.drop(it, which) } }
    fun charge(c: ChargeLook) = vm.update(CHARGE) { c.encode() }
    fun mods(c: ModConfig) = vm.update(MODS) { c.encode() }
    fun normal(c: NormalConfig) = vm.update(NORMAL) { c.encode() }
    fun perf(c: PerfConfig) = vm.update(PERF) { c.encode() }
    fun set(key: Preferences.Key<Int>, value: Int) = vm.set(key, value)
    fun reset(vararg keys: Preferences.Key<*>) = vm.reset(keys.toList())
    fun wall(uri: String) = vm.setWall(uri)
    fun player(pkg: String) = vm.setPlayer(pkg)
    fun refresh() = vm.refresh()
}

private fun say(c: Context, text: String) = Toast.makeText(c, text, Toast.LENGTH_SHORT).show()
private fun to(c: Context, action: String, own: Boolean = false) { if (runCatching { c.startActivity(Intent(action).apply { if (own) data = Uri.parse("package:${c.packageName}") }) }.isFailure) say(c, say("Not available on this device", "Tidak tersedia pada peranti ini")) }
private val BLUE = Color(0xFF2F8FD8); private val GREEN = Color(0xFF3F8F5F); private val GREY = Color(0xFF7A7F8A); private val RED = Color(0xFFD8475C); private val VIOLET = Color(0xFF8B5CF6); private val AMBER = Color(0xFFB7791F)
/** Read again while the page is in view, so a change made in Android shows on return. */
@Composable
private fun poll(ms: Long = 1500): Int { var t by remember { mutableIntStateOf(0) }; WhileVisible(Unit) { while (true) { t++; delay(ms) } }; return t }

/** Puts the choices of one page back. Asks first. */
@Composable
internal fun ResetRow(what: String, reset: () -> Unit) {
    var ask by remember { mutableStateOf(false) }
    PanelRow(say("Back to the original settings", "Pulihkan tetapan asal"), what, "restore", GREY) { ask = true }
    if (ask) AlertDialog({ ask = false }, confirmButton = { TextButton({ ask = false; reset() }) { Text(say("Restore", "Pulihkan")) } }, dismissButton = { TextButton({ ask = false }) { Text(say("Cancel", "Batal")) } },
        title = { Text(say("Back to the original settings?", "Pulihkan tetapan asal?")) }, text = { Text(what) })
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PersonalPage(h: SetHost) {
    val sys = LocalSys.current
    SetGroup(tr("Theme"), SetKind.OWN) {
        PanelChoice(say("Colours", "Warna"), themes.map { it.name }, h.prefs.theme) { h.set(THEME, it) }
        Column(Modifier.padding(horizontal = 0.dp, vertical = 8.dp), Arrangement.spacedBy(10.dp)) {
            Text(say("Accent colour", "Warna aksen"), style = MaterialTheme.typography.titleMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                (listOf(themes.getOrElse(h.prefs.theme) { themes[0] }.accent) + ACCENTS.map { Color(it) }).forEachIndexed { i, c ->
                    Box(Modifier.size(42.dp).clip(CircleShape).background(c).then(if (i == sys.accent) Modifier.border(3.dp, MaterialTheme.colorScheme.onBackground, CircleShape) else Modifier).clickable { h.sys(sys.copy(accent = i)) }
                        .semantics { contentDescription = if (i == 0) say("Accent of the theme", "Aksen ikut tema") else say("Accent $i", "Aksen $i") }, Alignment.Center) { if (i == 0) Text("A", color = Color(0xFF10141C)) }
                }
            }
        }
    }
    SetGroup(say("Liquid glass", "Kaca cecair"), SetKind.OWN, say("Used by the Control Center, the notification panel and the media card.", "Digunakan oleh Control Center, panel notifikasi dan kad media.")) { GlassChoices(h) }
    SetGroup(say("Shape and spacing", "Bentuk dan jarak"), SetKind.OWN) {
        SetSlider(say("Corner radius", "Bucu bulat"), sys.radius, 50..150) { h.sys(sys.copy(radius = it)) }
        val steps = listOf(80, 100, 125)
        PanelChoice(say("Density", "Kerapatan"), listOf(say("Compact", "Padat"), say("Normal", "Biasa"), say("Roomy", "Lapang")), steps.indexOf(sys.space)) { h.sys(sys.copy(space = steps[it])) }
    }
    SetGroup(say("Home screen", "Skrin Utama"), SetKind.OWN) {
        PanelRow(tr("Wallpaper"), say("Choose a picture", "Pilih gambar"), "wallpaper", BLUE) { h.leave("wallpaper") }
        if (h.prefs.wall.isNotEmpty()) PanelRow(tr("Reset wallpaper"), "", "restore", GREY) { h.wall("") }
        PanelRow(say("Icons, home and dock", "Ikon, Utama dan dok"), say("Icon pack, shape, size, dock", "Pek ikon, bentuk, saiz, dok"), "icons", VIOLET) { h.go("look") }
        PanelRow(say("App for the Kids tab", "App untuk tab Kids"), h.kids?.name ?: say("Not found yet", "Belum dijumpai")) { h.leave("kidsapp") }
        PanelRow("Widget", say("${DESIGNS.size} designs in ${LOOKS.size} styles", "${DESIGNS.size} reka bentuk, ${LOOKS.size} gaya"), "calendar", AMBER) { h.go("widgets") }
        PanelRow(say("Theme of modules", "Tema modul"), say("Aircond, widgets, Live Island, lock screen", "Aircond, widget, Live Island, skrin kunci"), "theme", RED) { h.go("modtheme") }
        PanelRow("Screensaver", say("Time, style, charging clock", "Masa, gaya, jam mengecas"), "focus", Color(0xFF5B6EE1)) { h.go("saver") }
        PanelRow(say("Visual and productivity", "Visual dan produktiviti"), say("Notes, tools, clipboard, effects", "Nota, alatan, papan klip, kesan"), "sliders", RED) { h.leave("center") }
    }
    SetGroup(say("Animation", "Animasi"), SetKind.OWN) {
        PanelChoice(say("Style of the tabs", "Gaya tab"), TAB_EFFECTS, sys.tabs) { h.sys(sys.copy(tabs = it)) }
        PanelChoice(say("Style of the music controls", "Gaya kawalan muzik"), PLAYER_STYLES, sys.player) { h.sys(sys.copy(player = it)) }
        MotionChoices(h)
    }
    ResetRow(say("Theme, accent, glass, corners, density and animation go back to how they were first. Wallpaper and icons stay.", "Tema, aksen, kaca, bucu, kerapatan dan animasi kembali seperti asal. Kertas dinding dan ikon kekal.")) {
        val d = SysConfig(); h.reset(THEME, HOME_ANIM); h.sys(sys.copy(accent = d.accent, radius = d.radius, space = d.space, motion = d.motion, blur = d.blur, tabs = d.tabs)); h.cc(h.cc.copy(quality = GlassQuality.HIGH, opacity = CcLayout().opacity))
    }
}

@Composable
private fun GlassChoices(h: SetHost) {
    val sys = LocalSys.current
    val q = listOf(GlassQuality.HIGH, GlassQuality.MEDIUM, GlassQuality.LITE)
    PanelChoice(say("Glass quality", "Kualiti kaca"), listOf(say("High", "Tinggi"), say("Medium", "Sederhana"), "Lite"), q.indexOf(h.cc.quality)) { h.cc(h.cc.copy(quality = q[it])) }
    SetSlider(say("Glass intensity", "Kelegapan kaca"), h.cc.opacity, 4..45) { h.cc(h.cc.copy(opacity = it)) }
    if (h.cc.quality == GlassQuality.LITE) SetValue(say("Blur", "Kabur"), say("Off in Lite", "Mati dalam Lite"))
    else PanelChoice(say("Blur", "Kabur"), listOf(say("Off", "Mati"), say("Light", "Ringan"), say("Medium", "Sederhana"), say("Strong", "Kuat")), sys.blur) { h.sys(sys.copy(blur = it)) }
}
@Composable
private fun MotionChoices(h: SetHost) {
    val sys = LocalSys.current; val perf = LocalPerf.current
    PanelChoice(say("Panels, tiles and pages", "Panel, jubin dan halaman"), listOf(say("Full", "Penuh"), say("Light", "Ringan"), say("Reduced", "Dikurangkan"), say("Off", "Mati")), sys.motion.ordinal) { h.sys(sys.copy(motion = Moving.entries[it])) }
    PanelChoice(say("Home animation", "Animasi Utama"), listOf(say("Off", "Mati"), say("Calm", "Tenang"), say("Cinematic", "Sinematik")), h.prefs.homeAnim) { h.set(HOME_ANIM, it) }
    val now = moving(sys, perf)
    if (now != sys.motion) SetValue(say("In use now", "Digunakan sekarang"), (when (now) { Moving.REDUCED -> say("Reduced", "Dikurangkan"); Moving.LIGHT -> say("Light", "Ringan"); else -> say("Off", "Mati") }) + say(", because of the battery saver, Lite mode or Android's own setting", ", kerana penjimat bateri, mod Lite atau tetapan Android"))
}

@Composable
fun ScreenPage(h: SetHost) {
    val sys = LocalSys.current; val context = LocalContext.current
    poll()
    val can = Settings.System.canWrite(context)
    SetGroup(say("Tablet screen", "Skrin tablet"), if (can) SetKind.ANDROID else SetKind.PERMIT, if (can) "" else say("Without the permission only the launcher's own brightness changes.", "Tanpa izin ini, hanya kecerahan launcher sendiri yang berubah.")) { DisplayPage() }
    SetGroup(say("Tablet's own bar", "Bar asal tablet"), if (EdgeGuard.enabled(context)) SetKind.OWN else SetKind.PERMIT) { GuardHint(true) }
    SetGroup(say("Interface size", "Saiz antara muka"), SetKind.OWN, say("Only CinematicOS. Android's own font and display size stay as they are.", "Hanya CinematicOS. Saiz teks dan paparan Android sendiri kekal.")) { SetSlider(say("Size of everything", "Saiz keseluruhan"), sys.zoom, 85..120) { h.sys(sys.copy(zoom = it)) } }
    SetGroup(say("Animation", "Animasi"), SetKind.OWN) { MotionChoices(h) }
    ResetRow(say("Interface size and animation go back to how they were first. Android's own settings are not changed.", "Saiz antara muka dan animasi kembali seperti asal. Tetapan Android tidak diubah.")) { h.sys(sys.copy(zoom = 100, motion = Moving.FULL)); h.reset(HOME_ANIM) }
    SetGroup(say("Gestures", "Gerak isyarat"), SetKind.OWN, say("Android ignores the first Back or Home swipe while its bottom bar is hidden. With gestures that bar is only a thin line, so it normally stays.",
        "Android abaikan swipe Back atau Home yang pertama bila bar bawahnya disorok. Dengan gerak isyarat, bar itu hanya garis nipis, jadi biasanya ia dibiarkan.")) {
        PanelChoice(say("The tablet's bottom bar", "Bar bawah tablet"), listOf(say("Automatic", "Automatik"), say("Stays", "Kekal"), say("Hidden", "Sorok")), sys.foot) { h.sys(sys.copy(foot = it)) }
    }
}
@Composable
fun AudioPage(h: SetHost) {
    val sys = LocalSys.current; val context = LocalContext.current
    val t = poll(); var local by remember { mutableIntStateOf(0) }
    val can = Settings.System.canWrite(context)
    SetGroup(say("Volume", "Kelantangan"), SetKind.ANDROID) { SoundPage() }
    SetGroup(say("Interface sounds", "Bunyi antara muka"), SetKind.OWN) { PanelRow("Sound Studio", if (h.prefs.sound.on) say("Four sound sets, one for each theme", "Empat set bunyi, satu bagi setiap tema") else say("Off", "Mati"), "volume", MaterialTheme.colorScheme.primary) { h.go("sounds") } }
    SetGroup(say("Music", "Muzik"), SetKind.OWN) { PanelRow(say("Player, lyrics and album picture", "Pemain, lirik dan gambar album"), h.apps.find { it.pkg == h.prefs.player }?.name ?: say("Auto: whatever plays", "Auto: apa yang dimainkan")) { h.go("media") } }
    // Android's own chooser; the answer is written with Android's permission
    var type by remember { mutableIntStateOf(RingtoneManager.TYPE_NOTIFICATION) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val data = r.data
        if (r.resultCode == android.app.Activity.RESULT_OK && data != null) {
            @Suppress("DEPRECATION") val uri = data.getParcelableExtra<Uri>(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
            if (runCatching { RingtoneManager.setActualDefaultRingtoneUri(context, type, uri) }.isFailure) say(context, say("Android did not allow this change", "Android tidak membenarkan perubahan ini"))
            local++
        }
    }
    SetGroup(say("System sounds", "Bunyi sistem"), if (can) SetKind.ANDROID else SetKind.PERMIT, if (can) "" else say("Press a sound to give the permission first.", "Ketik satu bunyi untuk beri izin dahulu.")) {
        listOf(RingtoneManager.TYPE_NOTIFICATION to say("Notification tone", "Nada notifikasi"), RingtoneManager.TYPE_ALARM to say("Alarm tone", "Nada penggera"), RingtoneManager.TYPE_RINGTONE to say("Ringtone", "Nada dering")).forEach { (kind, name) ->
            val now by produceState("", local, kind) { value = withContext(Dispatchers.IO) { runCatching { RingtoneManager.getActualDefaultRingtoneUri(context, kind)?.let { RingtoneManager.getRingtone(context, it)?.getTitle(context) } }.getOrNull() ?: say("Silent", "Senyap") } }
            PanelRow(name, now, "bell", AMBER) {
                if (!can) to(context, Settings.ACTION_MANAGE_WRITE_SETTINGS, true)
                else { type = kind; if (runCatching { pick.launch(Intent(RingtoneManager.ACTION_RINGTONE_PICKER).putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, kind).putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, true).putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, RingtoneManager.getActualDefaultRingtoneUri(context, kind))) }.isFailure) to(context, Settings.ACTION_SOUND_SETTINGS) }
            }
        }
        val touch = remember(t, local) { Settings.System.getInt(context.contentResolver, Settings.System.SOUND_EFFECTS_ENABLED, 0) == 1 }
        PanelSwitch(say("Touch sounds", "Bunyi sentuhan"), say("For the whole tablet", "Untuk seluruh tablet"), touch) {
            if (!can) to(context, Settings.ACTION_MANAGE_WRITE_SETTINGS, true) else runCatching { Settings.System.putInt(context.contentResolver, Settings.System.SOUND_EFFECTS_ENABLED, if (it) 1 else 0) }.onFailure { say(context, say("Android did not allow this change", "Android tidak membenarkan perubahan ini")) }
            local++
        }
    }
    val motor = remember { canVibrate(context) }
    SetGroup(say("Touch", "Sentuhan"), if (motor) SetKind.OWN else null) {
        if (motor) PanelSwitch(say("Vibration on tiles", "Getaran pada jubin"), say("Control Center and its tiles", "Control Center dan jubinnya"), sys.haptic) { h.sys(sys.copy(haptic = it)) }
        else Row(Modifier.fillMaxWidth().rowLine().padding(vertical = 16.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) { Text(say("Vibration: this tablet has no motor", "Getaran: tablet ini tiada motor getar"), Modifier.weight(1f)); KindTag(SetKind.NONE) }
        PanelRow(say("Touch and voice", "Sentuhan dan suara"), say("Touch effects, voice commands", "Kesan sentuhan, arahan suara"), "touch", Color(0xFF1FA39A)) { h.go("touch") }
    }
}

@Composable
fun AlertsPage(h: SetHost) {
    val sys = LocalSys.current; val context = LocalContext.current
    poll()
    val on = MediaListener.service != null
    SetGroup(say("Access", "Akses"), if (on) SetKind.ANDROID else SetKind.PERMIT) {
        PanelRow(say("Notification access", "Akses notifikasi"), if (on) say("Allowed. Everything stays on this tablet.", "Dibenarkan. Semuanya kekal dalam tablet ini.") else say("Not allowed yet, so the panel stays empty", "Belum dibenarkan, jadi panel kekal kosong"), "bell", if (on) GREEN else AMBER) { to(context, Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS) }
        PanelRow(say("Android's notification settings", "Tetapan notifikasi Android"), say("Which apps may send any", "App mana yang boleh menghantar"), "settings", GREY) { to(context, "android.settings.NOTIFICATION_SETTINGS") }
    }
    SetGroup(say("Notification panel", "Panel notifikasi"), SetKind.OWN) {
        PanelSwitch(say("Group by app", "Kumpulkan ikut app"), say("Messages of one app lie together", "Mesej daripada satu app disatukan"), sys.group) { h.sys(sys.copy(group = it)) }
        PanelSwitch(say("Show the playing song", "Papar lagu yang dimainkan"), say("Media card above the notifications", "Kad media di atas notifikasi"), sys.shadeMedia) { h.sys(sys.copy(shadeMedia = it)) }
        PanelRow(say("Apps in the panel", "App dalam panel"), if (sys.muted.isEmpty()) say("All are shown", "Semua dipaparkan") else say("${sys.muted.size} hidden", "${sys.muted.size} disorok"), "icons", VIOLET) { h.go("senders") }
    }
    SetGroup(say("Privacy", "Privasi"), SetKind.OWN, say("On a locked tablet private text is always hidden.", "Pada tablet yang berkunci, kandungan peribadi sentiasa disorok.")) {
        PanelChoice(say("Text of notifications", "Kandungan notifikasi"), listOf(say("Show", "Papar"), say("Hide private ones", "Sorok yang peribadi"), say("Hide all until pressed", "Sorok semua sehingga diketik")), sys.hide) { h.sys(sys.copy(hide = it)) }
        PanelSwitch(say("Notification history", "Sejarah notifikasi"), say("In memory only, never saved. Empty after a restart.", "Dalam memori sahaja, tidak disimpan. Kosong selepas dimulakan semula."), sys.past) { h.sys(sys.copy(past = it)) }
        PanelRow(say("Open the history", "Buka sejarah"), "${MediaListener.past.size}", "restore", BLUE) { h.go("past") }
    }
    ResetRow(say("The choices on this page go back to how they were first. Android's own settings are not changed.", "Pilihan di halaman ini kembali seperti asal. Tetapan Android tidak diubah.")) { val d = SysConfig(); h.sys(sys.copy(group = d.group, shadeMedia = d.shadeMedia, hide = d.hide, past = d.past, muted = d.muted)) }
}

@Composable
fun SendersPage(h: SetHost) {
    val sys = LocalSys.current; val context = LocalContext.current
    // Apps with a notification now, some time ago, or already hidden come first; the others follow by name
    val first = (MediaListener.active.map { it.packageName } + MediaListener.past.map { it.pkg } + sys.muted).distinct()
    val list = remember(first, h.apps) { first.mapNotNull { p -> h.apps.find { it.pkg == p } } + h.apps.filter { it.pkg !in first && !isShortcut(it.pkg) } }
    val other = first.filter { p -> h.apps.none { it.pkg == p } }
    SetGroup(say("Shown in the panel", "Dipapar dalam panel"), SetKind.OWN, say("Off only hides them here. The arrow opens the app's own notification settings in Android.", "Mati hanya menyoroknya di sini. Anak panah membuka tetapan notifikasi app itu dalam Android.")) {
        fun turn(p: String) = h.sys(sys.copy(muted = if (p in sys.muted) sys.muted - p else sys.muted + p))
        @Composable fun row(p: String, name: String, icon: androidx.compose.ui.graphics.ImageBitmap?) = Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable { turn(p) }.padding(horizontal = 12.dp, vertical = 7.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
            if (icon != null) Image(icon, null, Modifier.size(38.dp).clip(RoundedCornerShape(10.dp)))
            Text(name, Modifier.weight(1f), maxLines = 1)
            SquashSwitch(p !in sys.muted) { turn(p) }
            IconButton({ runCatching { context.startActivity(appNoteSettings(p)) } }, Modifier.semantics { contentDescription = say("Android settings of ", "Tetapan Android untuk ") + name }) { LineIcon("right", size = 18.dp) }
        }
        other.forEach { p -> val s = senderOf(context, p); row(p, s.name, s.icon) }
        list.forEach { row(it.pkg, it.name, it.icon) }
    }
}

@Composable
fun ControlPage(h: SetHost) {
    val sys = LocalSys.current; val c = h.cc
    SetGroup(say("Layout", "Susun atur"), SetKind.OWN) {
        PanelRow(say("Tiles", "Jubin"), say("${c.visible.size} shown · order, size, add, remove", "${c.visible.size} dipapar · susunan, saiz, tambah, buang"), "icons", Color(0xFF3B6FE0)) { h.go("tiles") }
        PanelRow(say("Open the Control Center", "Buka Control Center"), say("See the result", "Lihat hasilnya"), "sliders", VIOLET) { h.leave("controls") }
    }
    SetGroup(say("Glass", "Kaca"), SetKind.OWN) { GlassChoices(h) }
    SetGroup(say("Swipe from the top edge", "Swipe dari tepi atas"), SetKind.OWN, say("Left half: notifications. Right half: Control Center. The tablet's own system gestures are not changed.", "Separuh kiri: notifikasi. Separuh kanan: Control Center. Gerak isyarat sistem tablet tidak diubah.")) {
        PanelChoice(say("Sensitivity", "Kepekaan"), listOf(say("Off", "Mati"), say("Firm", "Kemas"), say("Normal", "Biasa"), say("Light", "Ringan")), sys.edge) { h.sys(sys.copy(edge = it, edgeKeys = sys.edgeKeys || it == 0)) }
        PanelSwitch(say("In other apps too", "Dalam app lain juga"), if (EdgeGuard.enabled(LocalContext.current)) say("Swiping from the top left or right opens these panels instead of the tablet's own", "Swipe dari atas kiri atau kanan membuka panel ini, bukan panel asal") else say("Needs CinematicOS in Accessibility", "Perlu CinematicOS dalam Kebolehcapaian"), sys.away) { h.sys(sys.copy(away = it)) }
        val m9 = LocalMods.current; if (sys.away) { PanelSwitch(say("Our bar instead of the tablet's", "Bar kita ganti bar asal tablet"), say("In other apps. The tablet's bar comes back while a microphone or camera is in use", "Dalam app lain. Bar asal muncul semula bila mikrofon atau kamera digunakan"), m9.bar) { h.mods(m9.copy(bar = it)) }
            if (m9.bar) PanelChoice(say("Ground of that bar", "Warna latar bar itu"), listOf(say("Black", "Hitam"), say("Light", "Cerah"), say("Theme", "Ikut tema")), m9.barTone) { h.mods(m9.copy(barTone = it)) } }
        PanelSwitch(say("Buttons in the top bar", "Butang di bar atas"), say("Another way in, if swipes do not reach the launcher", "Cara lain, kalau swipe tidak sampai ke launcher"), sys.edgeKeys) { h.sys(sys.copy(edgeKeys = it || sys.edge == 0)) }
        GuardHint(true)
    }
    SetGroup(say("Media card", "Kad media"), SetKind.OWN) {
        PanelSwitch(say("Song colours behind the card", "Warna lagu di belakang kad"), say("From the real album picture", "Daripada gambar album sebenar"), sys.coverGlow) { h.sys(sys.copy(coverGlow = it)) }
        PanelRow(say("Music player settings", "Tetapan pemain muzik"), "", "music", VIOLET) { h.go("media") }
    }
    ResetRow(say("Layout, tiles, glass, gestures and media card go back to how they were first.", "Susun atur, jubin, kaca, gerak isyarat dan kad media kembali seperti asal.")) { val d = SysConfig(); h.reset(CC); h.sys(sys.copy(blur = d.blur, edge = d.edge, edgeKeys = d.edgeKeys, coverGlow = d.coverGlow)) }
}

@Composable
fun TilesPage(h: SetHost) {
    val c = h.cc
    val order = (c.visible + c.order.filter { it in c.hidden }).filter { it !in OWN_PLACE }
    SetGroup(say("Shown first, hidden ones below", "Yang dipapar di atas, yang disorok di bawah"), SetKind.OWN, say("In the panel itself: hold a tile and drag it to move it. Hold without moving to open its settings.", "Dalam panel itu sendiri: tekan lama dan seret jubin untuk pindah. Tekan lama tanpa gerak untuk buka tetapannya.")) {
        order.forEach { id ->
            val on = id !in c.hidden
            Row(Modifier.fillMaxWidth().rowLine().padding(vertical = 7.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                Box(Modifier.size(42.dp).clip(CircleShape).background(if (on) Color(0xFF2F7FE6) else MaterialTheme.colorScheme.onBackground.copy(alpha = .14f)), Alignment.Center) { GlassIcon(tileIcon(id), 20.dp) }
                Text(tileName(id), Modifier.weight(1f), maxLines = 1, style = MaterialTheme.typography.titleMedium)
                if (on) {
                    val at = c.visible.indexOf(id); val first = c.visible.indexOfFirst { it !in OWN_PLACE }
                    IconButton({ h.cc(c.move(id, at - 1)) }, Modifier.semantics { contentDescription = say("Move up ", "Naikkan ") + tileName(id) }, enabled = at > first) { LineIcon("show", size = 18.dp) }
                    IconButton({ h.cc(c.move(id, at + 1)) }, Modifier.semantics { contentDescription = say("Move down ", "Turunkan ") + tileName(id) }, enabled = at < c.visible.size - 1) { LineIcon("hide", size = 18.dp) }
                }
                SquashSwitch(on, Modifier.semantics { contentDescription = tileName(id) }) { if (it || c.visible.count { v -> v !in OWN_PLACE } > 4) h.cc(c.toggle(id)) }
            }
        }
    }
}

@Composable
fun NetPage(h: SetHost) {
    val context = LocalContext.current
    val t = poll(3000); val quick = rememberQuick()
    fun onOff(v: Boolean) = if (v) say("On", "Hidup") else say("Off", "Mati")
    SetGroup(say("Connections", "Sambungan"), SetKind.ANDROID, say("Android lets only the system itself switch these, so each one opens Android's own panel or page.", "Android hanya membenarkan sistem sendiri menukar suis ini, jadi setiap satu membuka panel atau halaman Android.")) {
        PanelLink("Wi-Fi", onOff(quick.wifi.on)) { quick.wifi.click() }
        PanelLink(say("Mobile data", "Data mudah alih"), if (runCatching { context.getSystemService(android.telephony.TelephonyManager::class.java).simState == android.telephony.TelephonyManager.SIM_STATE_READY }.getOrDefault(false)) say("SIM ready", "SIM sedia") else say("No SIM", "Tiada SIM")) { to(context, Settings.ACTION_DATA_ROAMING_SETTINGS) }
        PanelLink(say("Airplane mode", "Mod pesawat"), onOff(Settings.Global.getInt(context.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0) == 1)) { to(context, Settings.ACTION_AIRPLANE_MODE_SETTINGS) }
        PanelLink("Hotspot", say("Share this tablet's internet", "Kongsi internet tablet ini")) { if (runCatching { context.startActivity(Intent().setClassName("com.android.settings", "com.android.settings.TetherSettings")) }.isFailure) to(context, Settings.ACTION_WIRELESS_SETTINGS) }
        PanelLink("VPN") { to(context, Settings.ACTION_VPN_SETTINGS) }
    }
    val rows = remember(t, malay) { runCatching { networkRows(context) }.getOrDefault(emptyList()) }
    if (rows.isNotEmpty()) SetGroup(say("Network now", "Rangkaian sekarang"), SetKind.ANDROID) { rows.take(9).forEach { SetValue(it.label, it.value) } }
}
@Composable
fun LinksPage(h: SetHost) {
    val context = LocalContext.current
    val t = poll(3000); val quick = rememberQuick()
    val adapter = runCatching { context.getSystemService(android.bluetooth.BluetoothManager::class.java).adapter }.getOrNull()
    SetGroup("Bluetooth", SetKind.ANDROID) {
        if (adapter == null) SetValue("Bluetooth", say("Not on this tablet", "Tiada pada tablet ini")) else {
            PanelRow("Bluetooth", if (quick.bluetooth.on) say("On", "Hidup") else say("Off", "Mati")) { h.go("bt") }
            val known = remember(t) { runCatching { bondedDevices(context).map { d -> d.name ?: d.address } }.getOrNull() }
            SetValue(say("Paired devices", "Peranti dipasangkan"), if (!bluetoothAllowed(context)) say("Needs permission", "Perlu izin") else known?.joinToString(", ")?.ifEmpty { say("None", "Tiada") } ?: notAvailable())
        }
        PanelLink(say("Android's Bluetooth page", "Halaman Bluetooth Android"), say("Pair a new device", "Pasangkan peranti baharu")) { to(context, Settings.ACTION_BLUETOOTH_SETTINGS) }
    }
    SetGroup(say("Sound comes out of", "Bunyi keluar di"), SetKind.ANDROID) {
        val out = remember(t) { audioOutputs(context) }
        PanelLink(say("Sound output", "Output bunyi"), out.joinToString(", ") { if (it.link == Link.SPEAKER) say("Tablet speaker", "Speaker tablet") else it.name }.ifEmpty { notAvailable() }) {
            if (runCatching { context.startActivity(Intent("com.android.settings.panel.action.MEDIA_OUTPUT").putExtra("com.android.settings.panel.extra.PACKAGE_NAME", context.packageName)) }.isFailure) h.go("bt")
        }
        PanelLink(say("Screen cast", "Siaran skrin"), say("To a TV or display", "Ke TV atau paparan")) { to(context, Settings.ACTION_CAST_SETTINGS) }
    }
    SetGroup(say("Between devices", "Antara peranti"), SetKind.OWN) { PanelRow(say("Connection hub", "Hab Sambungan"), say("QR, nearby devices, files", "QR, peranti berdekatan, fail")) { h.leave("hub") } }
}

@Composable
fun MediaPage(h: SetHost) {
    val sys = LocalSys.current; val context = LocalContext.current
    poll(2500)
    val on = musicSessions(context) != null
    SetGroup(say("Music Hub", "Hab Muzik"), if (on) SetKind.OWN else SetKind.PERMIT) {
        if (!on) PanelRow(tr("Allow access"), say("Android shares the playing song only with notification access", "Android hanya berkongsi lagu yang dimainkan melalui akses notifikasi"), "bell", AMBER) { to(context, Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS) }
        val players = remember(h.apps) { musicApps(context, h.apps) }
        PanelChoice(say("Music app", "App muzik"), listOf(say("Auto: whatever plays", "Auto: apa yang dimainkan")) + players.map { it.name }, players.indexOfFirst { it.pkg == h.prefs.player } + 1) { h.player(if (it == 0) "" else players[it - 1].pkg) }
        PanelChoice(say("Style of the controls", "Gaya kawalan"), PLAYER_STYLES, sys.player) { h.sys(sys.copy(player = it)) }
    }
    SetGroup(say("Album picture", "Gambar album"), SetKind.OWN) {
        PanelChoice(say("Music control background", "Latar kawalan muzik"), listOf(say("Off", "Mati"), say("Flowing colours", "Warna mengalir"), say("Moving cover", "Kulit album bergerak")), h.prefs.songWall) { h.set(SONG_WALL, it) }
        if (h.prefs.songWall > 0) PanelSwitch(say("Fill the whole Music tab", "Penuhi seluruh tab Muzik"), "", h.prefs.songWide == 1) { h.set(SONG_WIDE, if (it) 1 else 0) }
        PanelSwitch(say("Song colours in the Control Center", "Warna lagu dalam Control Center"), "", sys.coverGlow) { h.sys(sys.copy(coverGlow = it)) }
    }
    SetGroup(say("Lyrics", "Lirik"), SetKind.OWN, say("Your own LRC files are added below the lyrics in the Music tab.", "Fail LRC anda sendiri ditambah di bawah lirik dalam tab Muzik.")) {
        PanelSwitch(say("Song lyrics", "Lirik lagu"), say("Song and artist names are sent to lrclib.net to find the words", "Nama lagu dan artis dihantar ke lrclib.net untuk mencari lirik"), h.prefs.lyrics == 1) { h.set(LYRICS, if (it) 1 else 0) }
    }
    SetGroup(say("Sound output", "Output bunyi"), SetKind.ANDROID) {
        PanelRow(say("Choose where sound plays", "Pilih tempat bunyi keluar"), audioOutputs(context).joinToString(", ") { it.name }.ifEmpty { say("Tablet speaker", "Speaker tablet") }, "out", BLUE) {
            if (runCatching { context.startActivity(Intent("com.android.settings.panel.action.MEDIA_OUTPUT").putExtra("com.android.settings.panel.extra.PACKAGE_NAME", context.packageName)) }.isFailure) h.go("bt")
        }
        PanelRow("Equalizer", say("Bands, bass and presets", "Jalur bunyi, bass dan pratetap"), "eq", VIOLET) { h.go("eq") }
    }
}

@Composable
fun ProgramsPage(h: SetHost) {
    val context = LocalContext.current
    poll(3000)
    val shorts = h.apps.count { isShortcut(it.pkg) }
    SetGroup(say("App list", "Senarai app"), SetKind.OWN) {
        PanelChoice(say("Order", "Susunan"), listOf(say("Name", "Nama"), say("Newest", "Terbaharu"), say("Most used today", "Paling kerap hari ini")), h.prefs.appSort) { h.set(APP_SORT, it); if (it > 0) h.set(DETAILS, 1) }
        PanelSwitch(say("Full details", "Butiran lengkap"), say("App use below the icons, new apps and sorting", "Penggunaan app di bawah ikon, app baru dan susunan"), h.prefs.details == 1) { h.set(DETAILS, if (it) 1 else 0) }
        PanelRow(say("Hidden apps", "App tersembunyi"), "${h.prefs.hidden.size}", "hide", GREY) { h.leave("hidden") }
        PanelRow(say("Streaming apps", "Aplikasi strim"), say("Shown in the Movies tab", "Dipapar dalam tab Filem"), "play", RED) { h.leave("video") }
        PanelRow(say("Posters in the Movies tab", "Poster dalam tab Filem"), say("Change by themselves, quality, data", "Tukar sendiri, kualiti, data")) { h.go("stream") }
        PanelRow(say("Refresh", "Segar semula"), say("${h.apps.size} in the list", "${h.apps.size} dalam senarai"), "restore", BLUE) { h.refresh(); say(context, say("List read again", "Senarai dibaca semula")) }
    }
    SetGroup(say("Installed apps", "App dipasang"), SetKind.ANDROID) { PanelRow(say("Manage in Android", "Urus dalam Android"), say("Remove, permissions, storage", "Nyahpasang, izin, storan"), "settings", GREY) { to(context, Settings.ACTION_MANAGE_APPLICATIONS_SETTINGS) } }
    SetGroup(say("GBox and GSpace", "GBox dan GSpace"), SetKind.OWN) {
        val hosts = VirtualAppBridge.hosts
        PanelRow(say("GBox and GSpace apps", "App GBox dan GSpace"), (if (hosts.isEmpty()) say("Neither is installed", "Kedua-duanya belum dipasang") else hosts.joinToString { it.name } + say(" installed", " dipasang")) + say(" · $shorts shortcuts", " · $shorts shortcut"), "icons", Color(0xFF2B7A9B)) { h.go("virtual") }
        PanelRow(say("Compatibility test", "Ujian keserasian"), say("What works on this tablet", "Apa yang berfungsi pada tablet ini"), "system", VIOLET) { h.go("compat") }
    }
    SetGroup("YouTube Kids", SetKind.OWN) {
        val k = h.kids
        SetValue("YouTube Kids", if (k == null) say("Not found yet", "Belum dijumpai") else when (VirtualAppBridge.trial(context, k.pkg)?.opened) { true -> say("Found and opened on this tablet", "Dijumpai dan pernah terbuka pada tablet ini"); false -> say("Found, but opening failed", "Dijumpai, tetapi gagal dibuka"); null -> say("Found, not opened from here yet", "Dijumpai, belum dibuka dari sini") })
        PanelRow(say("Kids tab", "Tab Kids"), say("Parent's PIN and what was watched", "PIN penjaga dan yang baru ditonton")) { h.go("kids") }
    }
    SetGroup(say("Default apps", "App lalai"), SetKind.OWN) {
        PanelLink(say("Default launcher", "Launcher utama"), if (VirtualAppBridge.home) "CinematicOS" else say("Another launcher", "Launcher lain")) { to(context, Settings.ACTION_HOME_SETTINGS) }
        PanelRow(say("App for YouTube", "App untuk YouTube"), h.apps.find { it.pkg == h.prefs.youtube }?.name ?: say("Not chosen", "Belum dipilih")) { h.leave("tube") }
        PanelRow(say("Music app", "App muzik"), h.apps.find { it.pkg == h.prefs.player }?.name ?: say("Auto: whatever plays", "Auto: apa yang dimainkan")) { h.go("media") }
    }
}

@Composable
fun BatteryPage(h: SetHost) {
    val context = LocalContext.current
    val t = poll(4000)
    val b = remember(t, malay) { battery(context) }
    SetGroup(say("Now", "Sekarang"), SetKind.ANDROID) {
        SetValue(say("Charge", "Cas"), (b.percent?.let { "$it%" } ?: notAvailable()) + if (b.charging == true) say(" · charging", " · mengecas") else "")
        SetValue(say("Temperature", "Suhu"), b.temperature?.let { "$it °C" } ?: notAvailable())
        SetValue(say("Health", "Kesihatan"), b.health ?: notAvailable())
        PanelLink(say("Battery saver", "Penjimat bateri"), if (context.getSystemService(android.os.PowerManager::class.java).isPowerSaveMode) say("On", "Hidup") else say("Off", "Mati")) { to(context, Settings.ACTION_BATTERY_SAVER_SETTINGS) }
        PanelLink(say("Battery use", "Penggunaan bateri"), say("Which apps used it", "App yang menggunakannya")) { to(context, Intent.ACTION_POWER_USAGE_SUMMARY) }
    }
    SetGroup(say("Launcher effects", "Kesan launcher"), SetKind.OWN, say("The battery saver calms the effects when the battery is low or Android's saver is on.", "Penjimat bateri mengurangkan kesan apabila bateri rendah atau penjimat Android hidup.")) {
        PanelRow(say("Performance Center", "Pusat Prestasi"), profileName(h.perf.mode) + " · " + (if (h.perf.auto) say("automatic on", "automatik hidup") else say("automatic off", "automatik mati")), "perf", RED) { h.go("perf") }
        PanelRow(say("Automatic battery saver", "Penjimat bateri automatik"), if (h.perf.saver == SaverChoice.AUTO && h.perf.auto && h.perf.battery) say("Starts at ${h.perf.low}%", "Bermula pada ${h.perf.low}%") else say("Off", "Mati")) { h.go("perfbat") }
        PanelChoice(say("Home animation", "Animasi Utama"), listOf(say("Off", "Mati"), say("Calm", "Tenang"), say("Cinematic", "Sinematik")), h.prefs.homeAnim) { h.set(HOME_ANIM, it) }
    }
}
@Composable
fun StoragePage(h: SetHost) {
    val context = LocalContext.current
    val t = poll(5000); var cleared by remember { mutableIntStateOf(0) }
    val space = remember(t) { internalSpace(context) }; val m = remember(t) { memory(context) }
    SetGroup(say("Tablet storage", "Storan tablet"), SetKind.ANDROID) {
        val used = (space.total - space.free).coerceAtLeast(0L); val part = if (space.total > 0) used / space.total.toFloat() else 0f
        Column(Modifier.fillMaxWidth().rowLine().padding(vertical = 14.dp), Arrangement.spacedBy(12.dp)) {
            Text(say("${formatBytes(used)} used of ${formatBytes(space.total)}", "${formatBytes(used)} digunakan daripada ${formatBytes(space.total)}"), style = MaterialTheme.typography.titleLarge)
            Box(Modifier.fillMaxWidth().height(14.dp).clip(CircleShape).background(MaterialTheme.colorScheme.onBackground.copy(alpha = .13f))) { Box(Modifier.fillMaxHeight().fillMaxWidth(part.coerceIn(0f, 1f)).background(MaterialTheme.colorScheme.primary)) }
            Text(say("${formatBytes(space.free)} free", "${formatBytes(space.free)} kosong"), color = MaterialTheme.colorScheme.onBackground.copy(alpha = .7f), style = MaterialTheme.typography.bodyMedium)
        }
        PanelLink(say("Manage storage", "Urus storan"), say("Apps, pictures and files", "App, gambar dan fail")) { to(context, Settings.ACTION_INTERNAL_STORAGE_SETTINGS) }
    }
    SetGroup(say("Memory", "Memori"), SetKind.ANDROID) { SetValue(say("Free", "Kosong"), "${formatBytes(m.availMem)} / ${formatBytes(m.totalMem)}") }
    SetGroup("CinematicOS", SetKind.OWN, say("Android lets no app clear another app's cache.", "Android tidak membenarkan app membersihkan cache app lain.")) {
        PanelRow(say("Clear temporary files", "Kosongkan fail sementara"), remember(cleared, t) { formatBytes(tempSize(context)) }, end = {}) { val n = clearTemp(context); cleared++; say(context, say("Freed ", "Dikosongkan ") + formatBytes(n)) }
        PanelRow(say("System center", "Pusat Sistem"), say("Large folders, app use, network", "Folder besar, guna app, rangkaian")) { h.leave("system") }
    }
}

@Composable
fun SafePage(h: SetHost) {
    val context = LocalContext.current; poll()
    fun has(p: String) = context.checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED
    fun word(ok: Boolean) = if (ok) say("Allowed", "Dibenarkan") else say("Not allowed", "Belum dibenarkan")
    SetGroup(say("Special access", "Akses khas"), SetKind.ANDROID, say("Press one to change it in Android.", "Ketik satu untuk mengubahnya dalam Android.")) {
        listOf(Triple(say("Notifications: panel and music", "Notifikasi: panel dan muzik"), MediaListener.service != null, Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS), Triple(say("Change system settings: brightness, rotation, tones", "Ubah tetapan sistem: kecerahan, pusingan, nada"), Settings.System.canWrite(context), Settings.ACTION_MANAGE_WRITE_SETTINGS),
            Triple(say("Do Not Disturb", "Jangan Ganggu"), context.getSystemService(NotificationManager::class.java).isNotificationPolicyAccessGranted, Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS), Triple(say("App use: most used apps", "Penggunaan app: app paling kerap"), hasUsageAccess(context), Settings.ACTION_USAGE_ACCESS_SETTINGS),
            Triple(say("Accessibility: keep the tablet's bar away", "Kebolehcapaian: sekat bar asal"), EdgeGuard.enabled(context), Settings.ACTION_ACCESSIBILITY_SETTINGS)).forEach { (name, ok, action) -> PanelRow(name, word(ok), "lock", if (ok) GREEN else GREY) { to(context, action, action == Settings.ACTION_MANAGE_WRITE_SETTINGS) } }
    }
    SetGroup(say("App permissions", "Izin app"), SetKind.ANDROID) {
        SetValue(say("Camera (QR codes, flashlight)", "Kamera (kod QR, lampu suluh)"), word(has(Manifest.permission.CAMERA)))
        SetValue(say("Photos, videos and music", "Foto, video dan muzik"), word(hasMediaAccess(context)))
        SetValue(say("Bluetooth devices", "Peranti Bluetooth"), word(bluetoothAllowed(context)))
        SetValue(say("Microphone, contacts, messages", "Mikrofon, kenalan, mesej"), say("Never asked for", "Tidak pernah diminta"))
        PanelRow(say("Change in Android", "Ubah dalam Android"), "", "settings", GREY) { to(context, Settings.ACTION_APPLICATION_DETAILS_SETTINGS, true) }
    }
    // Both come from Android and tell that something is in use, not by which app
    val mic = runCatching { context.getSystemService(AudioManager::class.java).activeRecordingConfigurations.size }.getOrNull()
    var busy by remember { mutableStateOf<Set<String>?>(null) }
    DisposableEffect(Unit) {
        val m = context.getSystemService(CameraManager::class.java)
        val watch = object : CameraManager.AvailabilityCallback() { override fun onCameraAvailable(id: String) { busy = busy.orEmpty() - id }; override fun onCameraUnavailable(id: String) { busy = busy.orEmpty() + id } }
        val ok = runCatching { m.registerAvailabilityCallback(watch, Handler(Looper.getMainLooper())) }.isSuccess
        onDispose { if (ok) runCatching { m.unregisterAvailabilityCallback(watch) } }
    }
    SetGroup(say("In use right now", "Sedang digunakan sekarang"), SetKind.ANDROID, say("Android does not say which app it is.", "Android tidak memberitahu app yang mana.")) {
        SetValue(say("Microphone", "Mikrofon"), mic?.let { if (it > 0) say("In use", "Sedang digunakan") else say("Not in use", "Tidak digunakan") } ?: notAvailable())
        SetValue(say("Camera", "Kamera"), busy?.let { if (it.isNotEmpty()) say("In use", "Sedang digunakan") else say("Not in use", "Tidak digunakan") } ?: notAvailable())
        SetValue(say("Location", "Lokasi"), runCatching { if (context.getSystemService(LocationManager::class.java).isLocationEnabled) say("On", "Hidup") else say("Off", "Mati") }.getOrDefault(notAvailable()))
    }
    SetGroup(say("Security status", "Status keselamatan"), SetKind.ANDROID) {
        SetValue(say("Screen lock", "Kunci skrin"), if (context.getSystemService(KeyguardManager::class.java).isDeviceSecure) say("Set", "Ditetapkan") else say("None. Anyone can open this tablet.", "Tiada. Sesiapa boleh membuka tablet ini."))
        SetValue(say("Security patch", "Tampung keselamatan"), Build.VERSION.SECURITY_PATCH.ifEmpty { notAvailable() })
        SetValue(say("Storage encryption", "Penyulitan storan"), when (runCatching { context.getSystemService(DevicePolicyManager::class.java).storageEncryptionStatus }.getOrNull()) { DevicePolicyManager.ENCRYPTION_STATUS_ACTIVE, DevicePolicyManager.ENCRYPTION_STATUS_ACTIVE_PER_USER -> say("On", "Hidup"); DevicePolicyManager.ENCRYPTION_STATUS_ACTIVE_DEFAULT_KEY -> say("On, without your own lock", "Hidup, tanpa kunci anda sendiri"); DevicePolicyManager.ENCRYPTION_STATUS_INACTIVE -> say("Off", "Mati"); else -> notAvailable() })
        SetValue(say("USB debugging", "Nyahpepijat USB"), if (Settings.Global.getInt(context.contentResolver, Settings.Global.ADB_ENABLED, 0) == 1) say("On", "Hidup") else say("Off", "Mati"))
        PanelRow(say("Android's security page", "Halaman keselamatan Android"), "", "lock", GREY) { to(context, Settings.ACTION_SECURITY_SETTINGS) }
    }
    SetGroup(say("What leaves the tablet", "Apa yang keluar dari tablet"), SetKind.OWN, say("No account, no tracking, no notifications and no clipboard.", "Tiada akaun, tiada penjejakan, tiada notifikasi dan tiada papan klip.")) {
        SetValue("lrclib.net", if (h.prefs.lyrics == 1) say("Song and artist name, for lyrics", "Nama lagu dan artis, untuk lirik") else say("Nothing, lyrics are off", "Tiada, lirik dimatikan"))
        SetValue("itunes.apple.com", say("Search words for songs and app posters", "Kata carian lagu dan poster app"))
        SetValue("api.tvmaze.com", say("Search words for films and series", "Kata carian filem dan siri"))
        SetValue("youtube.com", say("Pictures and lists of official channels, for the Movies and Kids posters", "Gambar dan senarai saluran rasmi, untuk poster Filem dan Kids"))
        SetValue("open-meteo.com", if (h.prefs.city.isEmpty()) say("Nothing, no city chosen", "Tiada, bandar belum dipilih") else say("Your chosen city", "Bandar yang anda pilih"))
    }
}

@Composable
fun SystemPage(h: SetHost) {
    val context = LocalContext.current; poll()
    SetGroup(say("Language and time", "Bahasa dan masa"), SetKind.OWN) {
        PanelChoice(say("Language of CinematicOS", "Bahasa CinematicOS"), listOf("Bahasa Melayu", "English"), h.prefs.english) { h.set(ENGLISH, it) }
        PanelLink(say("Date and time", "Tarikh dan masa"), android.text.format.DateFormat.getMediumDateFormat(context).format(java.util.Date()) + " · " + android.text.format.DateFormat.getTimeFormat(context).format(java.util.Date())) { to(context, Settings.ACTION_DATE_SETTINGS) }
        PanelLink(say("Tablet language and keyboard", "Bahasa dan papan kekunci tablet")) { to(context, Settings.ACTION_LOCALE_SETTINGS) }
    }
    SetGroup(say("Launcher", "Launcher"), SetKind.ANDROID) {
        PanelLink(say("Default launcher", "Launcher utama"), if (VirtualAppBridge.home) "CinematicOS" else say("Another launcher", "Launcher lain")) { to(context, Settings.ACTION_HOME_SETTINGS) }
        PanelLink(say("Android settings", "Tetapan Android"), say("For anything not found here", "Untuk perkara yang tiada di sini")) { to(context, Settings.ACTION_SETTINGS) }
    }
    SetGroup(say("Backup", "Sandaran"), SetKind.OWN) { PanelRow(say("Back up and restore", "Simpan dan pulihkan"), say("Settings, dock and widgets in one file", "Tetapan, dok dan widget dalam satu fail")) { h.go("backup") } }
    ResetRow(say("Look, panels, tiles, gestures, notifications, animation and media choices go back to how they were first. Your apps, dock, widgets, notes, wallpaper and Kids settings stay.", "Rupa, panel, jubin, gerak isyarat, notifikasi, animasi dan pilihan media kembali seperti asal. App, dok, widget, nota, kertas dinding dan tetapan Kids kekal.")) {
        h.reset(SYS, CC, PERF, THEME, HOME_ANIM, SONG_WALL, SONG_WIDE, LYRICS, DETAILS, APP_SORT, ICON_SIZE, ICON_ROUND, CARD_FORM, CARD_NAME, SAVER_MIN, SAVER_STYLE, CHARGE_CLOCK)
    }
}

@Composable
fun AboutPage(h: SetHost) {
    val context = LocalContext.current
    val info = remember { runCatching { context.packageManager.getPackageInfo(context.packageName, 0) }.getOrNull() }
    SetGroup("CinematicOS", SetKind.OWN) {
        SetValue(say("Version", "Versi"), info?.versionName ?: notAvailable())
        SetValue(say("Build number", "Nombor binaan"), info?.longVersionCode?.toString() ?: notAvailable())
        SetValue(say("Installed", "Dipasang"), info?.lastUpdateTime?.let { android.text.format.DateFormat.format("d/M/yyyy HH:mm", it).toString() } ?: notAvailable())
    }
    SetGroup(say("Update Center", "Pusat Kemas Kini"), SetKind.OWN, say("CinematicOS does not look for updates by itself. The button opens the page of its builds in the browser.", "CinematicOS tidak mencari kemas kini sendiri. Butang ini membuka halaman binaannya dalam pelayar.")) {
        SetValue(say("New in 2.12", "Baharu dalam 2.12"), say("Heavy liquid, colours for each theme and the player, charging ring, Live Island over other apps, scenes, wallpaper studio, large widgets", "Cecair berat, warna setiap tema dan panel muzik, gelang mengecas, Live Island atas app lain, suasana, studio kertas dinding, widget besar"))
        PanelRow(say("Open the page of the builds", "Buka halaman binaan"), "github.com") { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/izhamjb09-design/CinematicOs-V2/actions"))) } } }
    SetGroup(say("Modules", "Modul"), SetKind.OWN, say("Read now.", "Dibaca sekarang.")) { val p = LocalPerf.current; fun on(b: Boolean) = if (b) say("On", "Hidup") else say("Off", "Mati")
        SetValue(say("Theme engine", "Enjin tema"), CinematicThemeEngine.now.title); SetValue(say("Motion engine", "Enjin gerakan"), if (p.reducedMotion) say("Reduced", "Dikurangkan") else p.level.name.lowercase().replaceFirstChar(Char::uppercase)); SetValue(say("Sound engine", "Enjin bunyi"), on(h.prefs.sound.on)); SetValue(say("Waves in the wallpaper", "Riak kertas dinding"), if (Ripples.level > 0f) "${(Ripples.level * 100).toInt()}%" else on(false))
        SetValue(say("Windows of free size", "Tetingkap saiz bebas"), if (Entries.windows(context)) say("The tablet has them", "Disokong tablet") else say("Not offered by this tablet", "Tidak disediakan oleh tablet ini")); SetValue(say("Side by side, recent apps, power menu", "Sebelah-menyebelah, app terkini, menu kuasa"), if (EdgeGuard.ready) on(true) else say("Needs Accessibility", "Perlu Kebolehcapaian")) }
    val cards = remember(malay) { deviceCards(context) }
    SetGroup(cards[0].first, SetKind.ANDROID) { cards[0].second.dropLast(1).forEach { SetValue(it.label, it.value) }; cards[1].second.forEach { SetValue(it.label, it.value) }; SetValue(say("System build", "Binaan sistem"), Build.DISPLAY) }
    SetGroup(say("System compatibility", "Keserasian sistem"), SetKind.ANDROID, say("Read from this tablet now.", "Dibaca daripada tablet ini sekarang.")) {
        fun yes(ok: Boolean, no: String) = if (ok) say("Works", "Berfungsi") else no
        val permit = say("Needs permission", "Perlu izin")
        SetValue(say("Default launcher", "Launcher utama"), yes(VirtualAppBridge.home, say("Another launcher", "Launcher lain")))
        SetValue(say("Notification panel", "Panel notifikasi"), yes(MediaListener.service != null, permit))
        SetValue(say("Brightness and rotation", "Kecerahan dan pusingan"), yes(Settings.System.canWrite(context), permit))
        SetValue(say("Do Not Disturb", "Jangan Ganggu"), yes(context.getSystemService(NotificationManager::class.java).isNotificationPolicyAccessGranted, permit))
        SetValue(say("Keeping the tablet's bar away", "Sekat bar asal"), yes(EdgeGuard.enabled(context), permit))
        SetValue(say("Flashlight", "Lampu suluh"), if (context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_FLASH)) say("On this tablet", "Ada pada tablet ini") else say("Not on this tablet", "Tiada pada tablet ini"))
        SetValue(say("Wi-Fi, airplane mode, hotspot", "Wi-Fi, mod pesawat, hotspot"), say("Android's panel only", "Melalui panel Android sahaja"))
        PanelRow(say("Measured speed", "Kelajuan yang diukur"), say("Real frame times and opening time", "Masa bingkai dan masa buka sebenar")) { h.go("perfhz") }
        PanelRow(say("Compatibility test", "Ujian keserasian"), say("GBox, GSpace, YouTube Kids, music", "GBox, GSpace, YouTube Kids, muzik"), "system", VIOLET) { h.go("compat") }
        PanelRow(say("System center", "Pusat Sistem"), say("Sensors, storage, network, app use", "Penderia, storan, rangkaian, guna app"), "perf", GREY) { h.leave("system") }
    }
    SetGroup(say("Credits", "Penghargaan")) {
        SetValue(say("Lyrics", "Lirik"), "LRCLIB"); SetValue(say("Films and series", "Filem dan siri"), "TVmaze (CC BY-SA)"); SetValue(say("Song search and app posters", "Carian lagu dan poster app"), "Apple iTunes Search"); SetValue(say("Weather", "Cuaca"), "Open-Meteo (CC BY)")
        SetValue(say("Built with", "Dibina dengan"), "Kotlin, Jetpack Compose, DataStore, Coil")
    }
}
