package com.cinematic.os

import android.app.AlarmManager
import android.app.KeyguardManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.BatteryManager
import android.provider.Settings
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import java.time.LocalDate
import java.time.LocalTime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

val HELP = stringPreferencesKey("helpers")
private val OFTEN = stringPreferencesKey("often")
private val AIRTIME = stringPreferencesKey("airtime")

/** Helpers that work quietly. All they know stays on the tablet. */
object Helpers {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    var now by mutableStateOf(HelpConfig()); private set
    var often by mutableStateOf(""); private set
    /** Minutes the aircond ran today, counted while the launcher is alive. */
    var airtime by mutableIntStateOf(0); private set
    private var airDay = ""; private var on = false; private var cool = 0; private var saved = false; private var told = -1
    fun start(c: Context) { if (on) return; on = true; val app = c.applicationContext
        scope.launch { app.store.data.map { it[HELP].orEmpty() }.distinctUntilChanged().collect { val was = now.times; now = HelpConfig.decode(it); if (was != now.times || was.isEmpty()) MoodClock.arm(app) } }
        scope.launch { val d = app.store.data.first(); often = d[OFTEN].orEmpty(); d[AIRTIME].orEmpty().split(" ").let { if (it.size == 2 && it[0] == LocalDate.now().toString()) { airDay = it[0]; airtime = it[1].toIntOrNull() ?: 0 } }; while (true) { delay(60_000); runCatching { minute(app) } } } }
    fun save(c: Context, next: HelpConfig) { now = next; scope.launch { c.applicationContext.store.edit { it[HELP] = next.encode() } } }
    fun opened(c: Context, pkg: String) { often = oftenAdd(often, pkg, LocalTime.now().hour); val t = often; scope.launch { c.applicationContext.store.edit { it[OFTEN] = t } } }
    private suspend fun minute(c: Context) { val s = Climate.state; val day = LocalDate.now().toString(); if (airDay != day) { airDay = day; airtime = 0 }
        // Only an aircond that is really connected counts and is changed
        if (ClimateLink.now == LinkNow.READY) { if (s.on) { airtime++; if (airtime % 5 == 0) c.store.edit { it[AIRTIME] = "$day $airtime" } } else saved = false
            cool = if (s.on && s.roomNow != AcState.NONE && s.roomNow <= s.degrees) cool + 1 else 0
            if (now.eco && cool >= 10 && !s.eco && !saved && !s.lock) { saved = true; Climate.change(c, s.copy(eco = true)) } }
        val b = c.getSystemService(BatteryManager::class.java); val level = b.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY); if (!b.isCharging) told = -1
        else if (now.charge > 0 && level >= now.charge && told != now.charge) { told = now.charge; tell(c, level) } }
    private fun tell(c: Context, level: Int) { val m = c.getSystemService(NotificationManager::class.java); m.createNotificationChannel(android.app.NotificationChannel("charge", say("Battery reminder", "Peringatan bateri"), NotificationManager.IMPORTANCE_HIGH))
        runCatching { m.notify(83, android.app.Notification.Builder(c, "charge").setSmallIcon(R.drawable.ic_mark_plain).setContentTitle(say("Battery at $level%", "Bateri sudah $level%")).setContentText(say("The charger can be taken out", "Pengecas boleh dicabut")).setAutoCancel(true).build()) } }
}
/** Scenes at a fixed time. The tablet's alarm clock wakes the launcher for it. */
object MoodClock {
    private fun intent(c: Context) = PendingIntent.getBroadcast(c, 72, Intent(c, MoodReceiver::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    fun next(times: Map<String, Int>, minute: Int) = times.values.minOfOrNull { Math.floorMod(it - minute - 1, 1440) + 1 }
    fun arm(c: Context) { val a = c.getSystemService(AlarmManager::class.java); val t = LocalTime.now(); val wait = next(Helpers.now.times, t.hour * 60 + t.minute); if (wait == null) a.cancel(intent(c)) else a.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, (System.currentTimeMillis() / 60_000 + wait) * 60_000, intent(c)) }
    suspend fun ring(c: Context) { val h = HelpConfig.decode(c.store.data.first()[HELP].orEmpty()); val t = LocalTime.now(); val m = t.hour * 60 + t.minute; ClimateLink.start(c)
        // Android may be some minutes late to save battery
        h.times.entries.filter { Math.floorMod(m - it.value, 1440) <= 12 }.maxByOrNull { -Math.floorMod(m - it.value, 1440) }?.let { e -> Mood.entries.find { it.name == e.key }?.let { var n = 0; while (ClimateLink.now != LinkNow.READY && ClimateLink.now != LinkNow.DEMO && n++ < 40) delay(300); Moods.run(c, it) } }; Helpers.start(c); arm(c) } }
class MoodReceiver : BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) { val end = goAsync(); CoroutineScope(SupervisorJob() + Dispatchers.Main).launch { try { MoodClock.ring(c.applicationContext) } finally { end.finish() } } } }

/** Messages that were cleared wait five seconds before Android really removes them. */
object Cleared { var keys by mutableStateOf<Set<String>>(emptySet()); private set; private var job: Job? = null; private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    fun clear(list: List<String>) { if (list.isNotEmpty()) SoundEngine.play(Fx.DISMISS); if (!Helpers.now.undo) { list.forEach { MediaListener.service?.cancelNotification(it) }; return }; job?.cancel(); val all = keys + list; keys = all; job = scope.launch { delay(5000); all.forEach { MediaListener.service?.cancelNotification(it) }; delay(400); keys = emptySet() } }
    fun undo() { job?.cancel(); keys = emptySet() } }
@Composable
fun UndoBar(modifier: Modifier = Modifier) { val n = Cleared.keys.size; if (n == 0) return
    Row(modifier.fillMaxWidth().thinGlass(27.dp, true).padding(start = 22.dp, end = 6.dp, top = 6.dp, bottom = 6.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Say(say("$n cleared", "$n dibuang"), 15, Color.White, Modifier.weight(1f), FontWeight.SemiBold); Box(Modifier.height(42.dp).clip(CircleShape).background(Color.White).clickable { Cleared.undo() }.padding(horizontal = 22.dp), Alignment.Center) { Say(say("Undo", "Batal"), 15, Color(0xFF1B1E2A), weight = FontWeight.SemiBold) } } }

/** The day at a glance, above the other cards of Home. */
@Composable
fun DailyCard(notes: () -> Unit) { val c = LocalContext.current; val t = tintOf(Tone.FOLLOW); val now = rememberTime(); val h = now.hour; val s = Climate.state; val open = LocalOpenPanel.current
    val hello = when (h) { in 5..11 -> say("Good morning", "Selamat pagi"); in 12..13 -> say("Good afternoon", "Selamat tengah hari"); in 14..18 -> say("Good afternoon", "Selamat petang"); else -> say("Good evening", "Selamat malam") }
    val alarm = remember(now.minute) { runCatching { c.getSystemService(AlarmManager::class.java).nextAlarmClock?.triggerTime }.getOrNull()?.takeIf { it - System.currentTimeMillis() < 86_400_000 }?.let { java.time.Instant.ofEpochMilli(it).atZone(java.time.ZoneId.systemDefault()).toLocalTime() } }
    val count = MediaListener.active.count { it.isClearable && it.key !in Cleared.keys }; val battery = remember(now.minute) { c.getSystemService(BatteryManager::class.java).getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) }
    Column(Modifier.fillMaxWidth().crystal(28.dp).padding(horizontal = 22.dp, vertical = 18.dp), Arrangement.spacedBy(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) { Say(hello, 22, t.ink, Modifier.weight(1f), FontWeight.SemiBold); Say(now.format(java.time.format.DateTimeFormatter.ofPattern("EEEE, d MMMM", if (malay) java.util.Locale("ms", "MY") else java.util.Locale.ENGLISH)), 15, t.soft) }
        FlowRowOf { @Composable fun fact(icon: String, text: String, press: (() -> Unit)? = null) = Row(Modifier.clip(CircleShape).background(t.ink.copy(alpha = .1f)).then(if (press != null) Modifier.clickable(onClick = press) else Modifier).padding(horizontal = 15.dp, vertical = 10.dp), Arrangement.spacedBy(9.dp), Alignment.CenterVertically) { ModIcon(icon, 19.dp, t.ink); Say(text, 14, t.ink) }
            currentWeather?.let { w -> fact(skyIcon(w.code, w.day), "${Math.round(w.temperature)}° ${skyName(w.code)}") }
            fact("snow", if (s.on) "Aircond ${s.degrees}°" else say("Aircond off", "Aircond tutup")) { open("climate") }
            fact("bell", if (count == 0) say("No new messages", "Tiada mesej baharu") else say("$count messages", "$count mesej"), notes)
            if (alarm != null) fact("clock", say("Alarm %02d:%02d", "Penggera %02d:%02d").format(alarm.hour, alarm.minute)); fact("battery", "$battery%") { open("battery") } } } }
@OptIn(ExperimentalLayoutApi::class)
@Composable private fun FlowRowOf(content: @Composable () -> Unit) = FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) { content() }

/** The answer of the search itself, above the apps it found. */
@Composable
fun ReplyRow(q: String, done: () -> Unit) { val r = remember(q) { reply(q) } ?: return; val c = LocalContext.current; val scope = rememberCoroutineScope(); val s = Climate.state; val ink = MaterialTheme.colorScheme.onBackground
    val (icon, text, press) = when (r) { is SearchReply.Degrees -> Triple("snow", if (r.to in s.low..s.high) say("Set the aircond to ${r.to}°", "Tetapkan aircond ke ${r.to}°") else say("The aircond takes ${s.low}° to ${s.high}°", "Aircond terima ${s.low}° hingga ${s.high}°"), if (r.to in s.low..s.high && !s.lock) ({ Climate.change(c, s.copy(on = true, degrees = r.to)) }) else null)
        is SearchReply.Power -> Triple("power", if (r.on) say("Turn the aircond on", "Pasang aircond") else say("Turn the aircond off", "Tutup aircond"), ({ if (s.on != r.on) Climate.power(c) }))
        is SearchReply.Sum -> Triple("calc", "= " + r.text, ({ c.getSystemService(android.content.ClipboardManager::class.java).setPrimaryClip(android.content.ClipData.newPlainText("CinematicOS", r.text)); android.widget.Toast.makeText(c, say("Copied", "Disalin"), android.widget.Toast.LENGTH_SHORT).show() }))
        is SearchReply.Do -> { val m = Mood.valueOf(r.scene); Triple(m.icon, say("Scene: ", "Scene: ") + m.title, ({ scope.launch { Moods.run(c.applicationContext, m) }; Unit })) } }
    Row(Modifier.fillMaxWidth().padding(bottom = 10.dp).heightIn(min = 58.dp).clip(RoundedCornerShape(20.dp)).background(MaterialTheme.colorScheme.primary.copy(alpha = .2f)).clickable(enabled = press != null) { press?.invoke(); if (r !is SearchReply.Do) done() }.padding(horizontal = 18.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) { if (icon == "calc") Unit else ModIcon(icon, 24.dp, ink); Say(text, if (r is SearchReply.Sum) 24 else 17, ink, Modifier.weight(1f), FontWeight.SemiBold); if (r is SearchReply.Sum) Say(say("Press to copy", "Ketik untuk salin"), 13, ink.copy(alpha = .7f)) } }

/** Asks for the finger or the PIN before a locked app opens. Android shows the question and tells only yes or no. */
fun lockQuestion(c: Context, name: String): Intent? { val k = c.getSystemService(KeyguardManager::class.java); @Suppress("DEPRECATION") return if (k.isDeviceSecure) k.createConfirmDeviceCredentialIntent(name, say("Confirm to open this app", "Sahkan untuk buka app ini")) else null }

private class Fixable(val name: String, val why: String, val ok: Boolean, val fix: Intent)
@Composable
fun HelpersPage(h: SetHost) { val c = LocalContext.current; val x = Helpers.now; fun save(n: HelpConfig) { Helpers.save(c, n) }; var tick by remember { mutableIntStateOf(0) }; WhileVisible(Unit) { while (true) { delay(1500); tick++ } }
    SetGroup(say("On Home and in Apps", "Di Utama dan Apps"), SetKind.OWN) {
        PanelSwitch(say("Card of the day", "Kad harian"), say("Date, weather, aircond, messages, alarm", "Tarikh, cuaca, aircond, mesej, penggera"), x.daily) { save(x.copy(daily = it)) }
        PanelSwitch(say("The bedroom follows the time of day", "Bilik ikut masa"), say("Day, sunset 18:30, night 19:45, lights low 22:30", "Siang, senja 18:30, malam 19:45, lampu malap 22:30"), x.room) { save(x.copy(room = it)) }
        PanelSwitch(say("Often used now", "Kerap guna waktu ini"), say("Learns from what is opened here. Stays on the tablet", "Belajar dari app yang dibuka di sini. Kekal dalam tablet"), x.often) { save(x.copy(often = it)) }
        PanelSwitch(say("Groups of apps", "Kumpulan app"), say("Movies, music, games and more above the list", "Filem, muzik, permainan dan lain-lain di atas senarai"), x.groups) { save(x.copy(groups = it)) }
        PanelSwitch(say("Undo cleared messages", "Batal buang notifikasi"), say("Five seconds to bring them back", "Lima saat untuk kembalikan semula"), x.undo) { save(x.copy(undo = it)) }
        SetValue(say("The search answers", "Carian yang menjawab"), say("Try: aircond 21, 15% * 80, 5 km to mi, sleep", "Cuba: aircond 21, 15% * 80, 5 km ke batu, tidur")) }
    SetGroup(say("Scenes by the clock", "Scene ikut jam"), SetKind.OWN, say("Android may start them some minutes late to save battery.", "Android mungkin lambat beberapa minit untuk jimat bateri.")) { Mood.entries.forEach { m -> val at = x.times[m.name]
        PanelRow(m.title, if (at == null) say("No time", "Tiada masa") else "%02d:%02d".format(at / 60, at % 60), end = { SquashSwitch(at != null) { on -> save(x.copy(times = if (on) x.times + (m.name to (when (m) { Mood.FILM -> 20 * 60 + 30; Mood.SLEEP -> 23 * 60; Mood.MORNING -> 7 * 60; Mood.AWAY -> 8 * 60 })) else x.times - m.name)) } }) { val v = at ?: 1200; android.app.TimePickerDialog(c, { _, a, b -> save(x.copy(times = x.times + (m.name to a * 60 + b))) }, v / 60, v % 60, true).show() } } }
    SetGroup("Aircond", SetKind.OWN, say("Counted while CinematicOS is running. Eco needs an aircond that is connected and reports the temperature of the room.", "Dikira semasa CinematicOS berjalan. Eco perlukan aircond yang bersambung dan melaporkan suhu bilik.")) {
        PanelSwitch(say("Eco once the room is cool", "Eco bila bilik dah sejuk"), say("After ten minutes at the chosen temperature", "Selepas sepuluh minit pada suhu pilihan"), x.eco) { save(x.copy(eco = it)) }; SetValue(say("Running today", "Berjalan hari ini"), if (ClimateLink.now == LinkNow.READY) say("%d h %02d min", "%d jam %02d min").format(Helpers.airtime / 60, Helpers.airtime % 60) else say("No aircond connected", "Tiada aircond disambung")) }
    SetGroup(say("Battery", "Bateri"), SetKind.OWN, say("Android gives no way to stop charging, so this only reminds. The Performance Center already lightens the effects when the battery is low.", "Android tidak benarkan app hentikan cas, jadi ini hanya peringatan. Pusat Prestasi sudah ringankan kesan bila bateri rendah.")) { val all = listOf(0, 80, 90, 100); PanelChoice(say("Remind me when it reaches", "Ingatkan bila sampai"), all.map { if (it == 0) say("Never", "Tidak perlu") else "$it%" }, all.indexOf(x.charge)) { save(x.copy(charge = all[it])) } }
    SetGroup(say("Lock apps", "Kunci app"), SetKind.OWN, say("Asks for the finger or PIN of the tablet when the app is opened from CinematicOS. It can still be opened from elsewhere, such as the list of recent apps.", "Minta cap jari atau PIN tablet bila app dibuka dari CinematicOS. App masih boleh dibuka dari tempat lain, contohnya senarai app terkini.")) {
        val safe = remember(tick) { c.getSystemService(KeyguardManager::class.java).isDeviceSecure }; var more by remember { mutableStateOf(false) }
        if (!safe) PanelRow(say("Set a screen lock first", "Tetapkan kunci skrin dahulu"), say("Without a PIN there is nothing to ask for", "Tanpa PIN, tiada apa untuk disahkan")) { runCatching { c.startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS)) } }
        else { h.apps.filter { more || it.pkg in x.locked }.forEach { a -> PanelSwitch(a.name, "", a.pkg in x.locked) { save(x.copy(locked = if (it) x.locked + a.pkg else x.locked - a.pkg)) } }; PanelRow(if (more) say("Show only the locked ones", "Tunjuk yang dikunci sahaja") else say("Choose apps", "Pilih app"), "${x.locked.size}") { more = !more } } }
    val checks = remember(tick) { val own = { a: String -> Intent(a, android.net.Uri.parse("package:" + c.packageName)) }; listOf(
        Fixable(say("Notifications", "Notifikasi"), say("Panel, music, message card", "Panel, muzik, kad mesej"), MediaListener.service != null, Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)), Fixable(say("Change settings", "Ubah tetapan"), say("Brightness and rotation", "Kecerahan dan pusingan"), Settings.System.canWrite(c), own(Settings.ACTION_MANAGE_WRITE_SETTINGS)),
        Fixable(say("Do Not Disturb", "Jangan Ganggu"), say("Silent mode and scenes", "Mod senyap dan scene"), c.getSystemService(NotificationManager::class.java).isNotificationPolicyAccessGranted, Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)), Fixable(say("Accessibility", "Kebolehcapaian"), say("Swipes from the top, drop over apps", "Swipe dari atas, titisan atas app"), EdgeGuard.enabled(c), Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)),
        Fixable(say("Use of apps", "Penggunaan app"), say("Most used today", "Paling kerap hari ini"), hasUsageAccess(c), Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)), Fixable(say("Default launcher", "Launcher utama"), say("Home button opens CinematicOS", "Butang Home buka CinematicOS"), VirtualAppBridge.home, Intent(Settings.ACTION_HOME_SETTINGS))) }
    SetGroup(say("System check", "Semakan sistem"), SetKind.ANDROID, say("${checks.count { it.ok }} of ${checks.size} are fine", "${checks.count { it.ok }} daripada ${checks.size} dah betul")) { checks.forEach { k -> PanelRow(k.name, k.why, end = { if (k.ok) LineIcon("check", Color(0xFF3FBF6A), 22.dp) else Box(Modifier.height(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary).padding(horizontal = 18.dp), Alignment.Center) { Say(say("Fix", "Betulkan"), 14, MaterialTheme.colorScheme.onPrimary, weight = FontWeight.SemiBold) } }) { runCatching { c.startActivity(k.fix) } } } }
}
