package com.cinematic.os

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.BatteryManager
import android.os.Debug
import android.provider.Settings
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.imageLoader
import java.text.DateFormat
import java.util.Date
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/*
 * The Performance Center: six pages of the settings. Everything shown here is read from the tablet while the page is open, or was really done by the engine.
 * What Android does not tell an ordinary app is said to be unavailable.
 */

private val E get() = CinematicPerformanceEngine
private val TEAL = Color(0xFF4FC3B0); private val SKY = Color(0xFF6FA8F5); private val GOLD = Color(0xFFE6B35A)
@Composable private fun ticks(ms: Long): Int { var t by remember { mutableIntStateOf(0) }; WhileVisible(ms) { while (true) { delay(ms); t++ } }; return t }
/** Measured again every few seconds while a page shows it. */
@Composable private fun rememberHz(): Float? { var hz by remember { mutableStateOf<Float?>(null) }; WhileVisible(Unit) { while (true) { measureHz()?.let { hz = it }; delay(2500) } }; return hz }
private fun hzText(f: Float?) = if (f == null || f <= 0f) notAvailable() else "${f.roundToInt()} Hz"
private fun whyText(w: RateWish) = when (w.why) {
    RateWish.Why.CHOSEN -> say("your choice", "pilihan anda"); RateWish.Why.TOUCH -> say("Auto: the launcher is in use", "Auto: launcher sedang digunakan"); RateWish.Why.REST -> say("Auto: nobody touches the screen", "Auto: skrin tidak disentuh")
    RateWish.Why.SAVER -> say("battery saver", "penjimat bateri"); RateWish.Why.MODE -> say("profile", "ikut profil"); RateWish.Why.LEFT_ALONE -> say("automatic rate is off", "kadar automatik dimatikan"); RateWish.Why.UNSUPPORTED -> say("this screen does not have the chosen rate", "skrin ini tiada kadar yang dipilih")
}
private fun wishText(w: RateWish) = if (w.hz == 0) say("Left to the tablet", "Diserah kepada tablet") else "${w.hz} Hz"
private fun rateName(hz: Int) = if (hz == 0) say("120Hz preferred", "Utamakan 120Hz") else "$hz Hz"
/** "Active" is only said of a rate that was measured. */
private fun rateWord(hz: Float?): String { val w = E.wish; return when (rateStatus(w, E.rates, hz, E.reported)) {
    RateStatus.ACTIVE -> "${w.hz}Hz Active"; RateStatus.FREE -> say("${hz!!.roundToInt()}Hz Active, chosen by the tablet", "${hz!!.roundToInt()}Hz Active, pilihan tablet"); RateStatus.ASKED -> "${w.hz}Hz Requested"
    RateStatus.LIMITED -> "System Limited"; RateStatus.UNSUPPORTED -> "Unsupported"; RateStatus.UNKNOWN -> say("Measuring…", "Mengukur…") } }
private fun scrollWord(p: PerfState) = if (p.glide == Glides.SMOOTH) say("Smooth", "Lancar") else say("Light", "Ringan") + if (E.config.scroll == 1) say(" for now", " buat sementara") else ""
private fun blurWord(p: PerfState) = when { p.blur == 0 || !p.glass -> say("Off for now", "Mati buat sementara"); p.glassy == 0 -> say("Light", "Ringan"); p.glassy == 2 -> say("High", "Tinggi"); else -> say("Balanced", "Seimbang") } + if (E.strained && p.glassy == 1) say(", lighter while scrolling", ", lebih ringan semasa skrol") else ""
@Composable private fun BlurQuality(h: SetHost) { PanelChoice(say("Blur quality", "Kualiti kabur"), listOf(say("Light", "Ringan"), say("Balanced", "Seimbang"), say("High", "Tinggi")), h.perf.glassy) { h.perf(h.perf.copy(glassy = it)) } }
@Composable private fun Smooth(h: SetHost) { PanelSwitch(say("Smooth scrolling", "Skrol lancar"), say("Lists slow down evenly. Off: Android's own way", "Senarai perlahan dengan sekata. Mati: cara asal Android"), h.perf.scroll == 1) { h.perf(h.perf.copy(scroll = if (it) 1 else 0)) } }

/** What the engine does at this moment, in a few words. */
@Composable
private fun statusText(): String {
    val c = E.config
    return when {
        E.signs.memory == MemStep.CRITICAL && c.auto && c.ram -> say("Memory very low: scenery paused", "Memori sangat rendah: kesan dihentikan")
        E.step == BatteryStep.STRONG -> say("Strong battery saver is working", "Penjimat bateri kuat sedang berjalan")
        E.step == BatteryStep.SAVE -> say("Battery saver is working", "Penjimat bateri sedang berjalan")
        !c.auto -> say("Automatic optimisation is off", "Pengoptimuman automatik dimatikan")
        E.signs.memory == MemStep.LOW && c.ram -> say("Memory low: cache cleared", "Memori rendah: cache dikosongkan")
        else -> say("Everything runs as you chose", "Semua berjalan ikut pilihan anda")
    }
}

/** A ring that fills up to [part]; with null it stays empty and the value says why. */
@Composable
private fun Ring(part: Float?, value: String, name: String, color: Color, modifier: Modifier) {
    val fill by animateFloatAsState((part ?: 0f).coerceIn(0f, 1f), tween(700), label = "ring")
    val ink = MaterialTheme.colorScheme.onBackground
    Column(modifier.semantics(true) { contentDescription = "$name $value" }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.widthIn(max = 148.dp).fillMaxWidth().aspectRatio(1f), Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val w = 11.dp.toPx(); val room = Size(size.width - w, size.height - w); val at = Offset(w / 2, w / 2)
                drawArc(ink.copy(alpha = .1f), 135f, 270f, false, at, room, style = Stroke(w, cap = StrokeCap.Round))
                if (fill > .004f) drawArc(color, 135f, 270f * fill, false, at, room, style = Stroke(w, cap = StrokeCap.Round))
            }
            Text(value, fontWeight = FontWeight.SemiBold, maxLines = 1, style = MaterialTheme.typography.headlineSmall.copy(fontFeatureSettings = "tnum"))
        }
        Text(name, color = ink.copy(alpha = .72f), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun EventRow(e: PerfEvent) = Row(Modifier.fillMaxWidth().rowLine().heightIn(min = 54.dp).padding(vertical = 12.dp), Arrangement.spacedBy(20.dp), Alignment.CenterVertically) {
    Text(e.text, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
    val at = Date(e.time)
    Text(if (System.currentTimeMillis() - e.time < 86_400_000) DateFormat.getTimeInstance(DateFormat.SHORT).format(at) else DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(at),
        color = MaterialTheme.colorScheme.onBackground.copy(alpha = .7f), maxLines = 1, style = MaterialTheme.typography.bodyMedium)
}

@Composable
fun PerfHome(h: SetHost) {
    val context = LocalContext.current
    val c = h.perf; val s = E.signs
    val t = ticks(4000); val hz = rememberHz()
    val m = remember(t) { memory(context) }; val p = LocalPerf.current; val own by produceState<Int?>(null, t) { value = withContext(Dispatchers.Default) { E.ownMemory() } }
    val used = (m.totalMem - m.availMem) / m.totalMem.coerceAtLeast(1).toFloat()
    val best = E.rates.maxOrNull() ?: 60
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(MaterialTheme.colorScheme.onBackground.copy(alpha = .05f)).padding(20.dp), Arrangement.spacedBy(18.dp)) {
        Ring(used, "${(used * 100).roundToInt()}%", say("RAM used", "RAM digunakan"), SKY, Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).clickable { h.go("perfram") })
        Ring(if (s.battery >= 0) s.battery / 100f else null, if (s.battery >= 0) "${s.battery}%" else "–", if (s.charging) say("Charging", "Mengecas") else say("Battery", "Bateri"), if (E.step == BatteryStep.NONE) TEAL else GOLD, Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).clickable { h.go("perfbat") })
        Ring(hz?.let { it / maxOf(best, 60) }, if (hz == null) "…" else "${hz.roundToInt()}", say("Hz measured now", "Hz diukur sekarang"), Color(0xFFB79AF2), Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).clickable { h.go("perfhz") })
    }
    Spacer(Modifier.height(18.dp))
    SetGroup(say("Now", "Sekarang"), SetKind.OWN) {
        SetValue(say("Status", "Status"), statusText())
        PanelRow(say("Profile", "Profil"), profileName(c.mode) + if (E.step != BatteryStep.NONE) say(", held back by the battery saver", ", ditahan oleh penjimat bateri") else "") { h.go("perfmode") }
        SetValue(say("Memory available", "Memori tersedia"), "${formatBytes(m.availMem)} / ${formatBytes(m.totalMem)}")
        SetValue(say("Battery temperature", "Suhu bateri"), E.heat?.let { "$it °C" } ?: notAvailable())
        SetValue(say("Scrolling", "Skrol"), scrollWord(p))
        SetValue(say("Blur", "Kabur"), blurWord(p))
        SetValue(say("CinematicOS memory", "Memori CinematicOS"), own?.let { "$it MB" } ?: "…")
        SetValue(say("Refresh rate", "Kadar segar semula"), rateWord(hz))
        SetValue(say("Asked for · measured", "Diminta · diukur"), wishText(E.wish) + " · " + if (hz == null) "…" else hzText(hz))
        if (E.scrolls > 0) SetValue(say("Last scroll", "Skrol terakhir"), E.missing.let { if (it == 0) say("no frame missing", "tiada bingkai tertinggal") else say("$it% of its frames missing", "$it% bingkai tertinggal") })
    }
    SetGroup(say("Quick controls", "Kawalan pantas"), SetKind.OWN, say("The same in all four themes. When the tablet does not keep up, scrolling leaves out fine glass edges and soft shadows for a while.", "Sama dalam keempat-empat tema. Bila tablet tak sempat, tepi kaca halus dan bayang lembut ditinggalkan seketika semasa skrol.")) {
        Smooth(h); BlurQuality(h)
        PanelChoice(say("Refresh rate", "Kadar segar semula"), HZ.map(::rateName), HZ.indexOf(c.hz)) { h.perf(c.copy(hz = HZ[it])) }
        PanelRow(say("Battery saver", "Penjimat bateri"), say("Starts at ${c.low}%", "Bermula pada ${c.low}%")) { h.go("perfbat") }
    }
    SetGroup(say("Automatic", "Automatik"), SetKind.OWN, say("Works by itself on what Android reports. Only CinematicOS is changed; other apps are never closed.", "Berjalan sendiri ikut laporan Android. Hanya CinematicOS diubah; app lain tidak pernah ditutup.")) {
        PanelSwitch(say("Automatic optimisation", "Pengoptimuman automatik"), say("Main switch", "Suis utama"), c.auto) { h.perf(c.copy(auto = it)) }
        if (c.auto) {
            PanelSwitch(say("Memory", "Memori"), say("Clears the launcher's cache when Android runs low", "Kosongkan cache launcher bila memori rendah"), c.ram) { h.perf(c.copy(ram = it)) }
            PanelSwitch(say("Battery", "Bateri"), say("Saver at ${c.low}%", "Penjimat pada ${c.low}%") + if (c.strongOn) say(", strong at ${c.strong}%", ", kuat pada ${c.strong}%") else "", c.battery) { h.perf(c.copy(battery = it)) }
            PanelSwitch(say("Refresh rate", "Kadar segar semula"), say("High while in use, left to the tablet at rest", "Tinggi semasa digunakan, ikut tablet semasa rehat"), c.rate) { h.perf(c.copy(rate = it)) }
            PanelSwitch(say("Rest", "Rehat"), say("Effects slow down after 40 seconds and stop after 3 minutes without a touch", "Kesan diperlahan selepas 40 saat dan berhenti selepas 3 minit tanpa sentuhan"), c.idle) { h.perf(c.copy(idle = it)) }
        }
    }
    SetGroup(say("Recent", "Terkini"), SetKind.OWN) {
        PerfLog.list.take(4).forEach { EventRow(it) }
        PanelRow(say("Optimisation history", "Sejarah pengoptimuman"), "${PerfLog.list.size}") { h.go("perflog") }
    }
    PerfReset(h)
}

@Composable
private fun PerfReset(h: SetHost) = ResetRow(say("All settings of the Performance Center go back to how they were first: automatic on, smooth scrolling, balanced blur, 120Hz preferred, saver at 30% and 15%.", "Semua tetapan Pusat Prestasi kembali seperti asal: automatik hidup, skrol lancar, kabur seimbang, utamakan 120Hz, penjimat pada 30% dan 15%.")) { h.reset(PERF) }

@Composable
fun PerfMemory(h: SetHost) {
    val context = LocalContext.current; val c = h.perf
    val t = ticks(4000)
    var round by remember { mutableIntStateOf(0) }
    val m = remember(t, round) { memory(context) }
    // Counting the launcher's own memory takes a moment, so it is done beside the drawing
    val own by produceState<Debug.MemoryInfo?>(null, t, round) { value = withContext(Dispatchers.Default) { Debug.MemoryInfo().also { Debug.getMemoryInfo(it) } } }
    var result by remember { mutableStateOf<Pair<Int, Int>?>(null) }; var busy by remember { mutableStateOf(false) }
    val used = m.totalMem - m.availMem
    SetGroup(say("This tablet", "Tablet ini"), SetKind.ANDROID, say("Full memory is normal: Android keeps apps ready so that they open faster, and closes them itself.", "Memori yang penuh ialah normal: Android simpan app supaya cepat dibuka, dan menutupnya sendiri.")) {
        SetValue(say("Used", "Digunakan"), "${formatBytes(used)} / ${formatBytes(m.totalMem)} · ${used * 100 / m.totalMem.coerceAtLeast(1)}%")
        SetValue(say("Available", "Tersedia"), formatBytes(m.availMem))
        SetValue(say("Android calls it low below", "Android anggap rendah di bawah"), formatBytes(m.threshold))
        SetValue(say("State", "Keadaan"), when (E.signs.memory) { MemStep.OK -> say("Fine", "Baik"); MemStep.LOW -> say("Getting low", "Makin rendah"); MemStep.CRITICAL -> say("Very low", "Sangat rendah") })
    }
    SetGroup("CinematicOS", SetKind.OWN) {
        val r = Runtime.getRuntime()
        SetValue(say("All of the launcher", "Keseluruhan launcher"), own?.let { formatBytes(it.totalPss * 1024L) } ?: "…")
        SetValue(say("Program data", "Data program"), "${formatBytes(r.totalMemory() - r.freeMemory())} / ${formatBytes(r.maxMemory())}")
        SetValue(say("Graphics", "Grafik"), own?.getMemoryStat("summary.graphics")?.toLongOrNull()?.takeIf { it > 0 }?.let { formatBytes(it * 1024) } ?: notAvailable())
        context.imageLoader.memoryCache?.let { SetValue(say("Pictures kept ready", "Gambar yang disimpan"), "${formatBytes(it.size.toLong())} / ${formatBytes(it.maxSize.toLong())}") }
        PanelRow(say("Clear the launcher's cache now", "Kosongkan cache launcher sekarang"), when { busy -> say("Clearing and measuring…", "Mengosongkan dan mengukur…"); result != null -> say("${result!!.first} MB before, ${result!!.second} MB after", "${result!!.first} MB sebelum, ${result!!.second} MB selepas"); else -> say("Pictures and lists are loaded again when needed", "Gambar dan senarai dimuat semula bila perlu") }, end = {}) {
            if (!busy) { busy = true; E.free(1, true) { result = it; busy = false; round++ } }
        }
        PanelRow(say("Clear temporary files", "Kosongkan fail sementara"), remember(round) { formatBytes(tempSize(context)) }, end = {}) { clearTemp(context); round++ }
    }
    SetGroup(say("Automatic", "Automatik"), SetKind.OWN) {
        PanelSwitch(say("Automatic memory care", "Pengurusan RAM automatik"), if (c.auto) say("When Android reports low memory", "Bila Android lapor memori rendah") else say("The main switch is off", "Suis utama dimatikan"), c.ram && c.auto) { h.perf(c.copy(ram = it, auto = c.auto || it)) }
        PanelSwitch(say("Tell me", "Beritahu saya"), say("A short message when memory was freed or saving began", "Mesej pendek bila memori dibebaskan atau penjimatan bermula"), c.tell) { h.perf(c.copy(tell = it)) }
    }
}

@Composable
fun PerfBattery(h: SetHost) {
    val context = LocalContext.current; val c = h.perf; val s = E.signs
    val t = ticks(5000)
    val b = remember(t, malay) { battery(context) }
    val flow = remember(t) { context.getSystemService(BatteryManager::class.java).getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW).takeIf { it != Int.MIN_VALUE && it != 0 } }
    val lit by produceState<Long?>(null, t / 12) { value = withContext(Dispatchers.IO) { screenOnToday(context) } }
    SetGroup(say("Now", "Sekarang"), SetKind.ANDROID) {
        SetValue(say("Charge", "Cas"), (if (s.battery >= 0) "${s.battery}%" else notAvailable()) + if (s.charging) say(" · charging", " · mengecas") else "")
        SetValue(say("Temperature", "Suhu"), E.heat?.let { "$it °C" } ?: notAvailable())
        SetValue(say("Voltage", "Voltan"), b.voltage?.let { "$it mV" } ?: notAvailable())
        // Makers use different units, so only the bare figure of a plausible size is shown
        SetValue(say("Current", "Arus"), flow?.let { val ma = if (kotlin.math.abs(it) > 20_000) it / 1000 else it; "$ma mA" } ?: notAvailable())
        if (hasUsageAccess(context)) SetValue(say("Screen on today", "Skrin hidup hari ini"), lit?.let { say("${it / 60} h ${it % 60} min", "${it / 60} j ${it % 60} min") } ?: notAvailable())
        else PanelLink(say("Screen on today", "Skrin hidup hari ini"), say("Allow usage access to see it", "Benarkan akses penggunaan untuk melihatnya")) { runCatching { context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) } }
        PanelLink(say("Use per app", "Penggunaan setiap app"), say("Only Android itself may read this", "Hanya Android sendiri boleh membacanya")) { runCatching { context.startActivity(Intent(Intent.ACTION_POWER_USAGE_SUMMARY)) } }
    }
    SetGroup(say("Automatic saving", "Penjimatan automatik"), SetKind.OWN, say("Saving means less work for CinematicOS. It does not change the battery itself. Your own choices stay saved and come back.", "Penjimatan bermakna CinematicOS buat kurang kerja. Bateri itu sendiri tidak berubah. Pilihan anda kekal disimpan dan akan kembali.")) {
        val saves = listOf(SaverChoice.OFF, SaverChoice.ON, SaverChoice.AUTO)
        PanelChoice(say("Battery saver", "Penjimat bateri"), listOf(say("Off", "Mati"), say("Always", "Sentiasa"), say("Automatic", "Automatik")), saves.indexOf(c.saver)) { h.perf(c.copy(saver = saves[it])) }
        if (c.saver == SaverChoice.AUTO) {
            if (!c.auto || !c.battery) PanelSwitch(say("Automatic saving is off", "Penjimatan automatik dimatikan"), say("Press to switch it on", "Tekan untuk hidupkan"), false) { h.perf(c.copy(auto = true, battery = true)) }
            SetSlider(say("Saver starts at", "Penjimat bermula pada"), c.low, 10..60) { h.perf(c.copy(low = it, strong = c.strong.coerceAtMost(it - 5))) }
        }
        PanelSwitch(say("Strong saver", "Penjimat kuat"), say("Leaves out everything that is not needed", "Tinggalkan semua yang tidak perlu"), c.strongOn) { h.perf(c.copy(strongOn = it)) }
        if (c.strongOn) SetSlider(say("Strong saver starts at", "Penjimat kuat bermula pada"), c.strong, 5..30) { h.perf(c.copy(strong = it.coerceAtMost(c.low - 5))) }
        PanelChoice(say("While charging", "Semasa mengecas"), listOf(say("Back to my profile", "Kembali ke profil saya"), say("Keep saving", "Terus berjimat")), if (c.chargeFree) 0 else 1) { h.perf(c.copy(chargeFree = it == 0)) }
        PanelSwitch(say("Fewer visual effects", "Kurangkan kesan visual"), say("Blur, moving scenery and long animations go while saving", "Kabur, latar bergerak dan animasi panjang dimatikan semasa berjimat"), c.visual) { h.perf(c.copy(visual = it)) }
    }
    SetGroup(say("Tablet", "Tablet"), SetKind.ANDROID) {
        PanelLink(say("Android battery saver", "Penjimat bateri Android"), if (s.powerSave) say("On", "Hidup") else say("Off", "Mati")) { runCatching { context.startActivity(Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS)) } }
        PanelLink(say("App launch on Huawei", "Pelancaran app pada Huawei"), say("Settings > Battery > App launch: set CinematicOS to manual and allow all three, so the tablet does not close it", "Tetapan > Bateri > Pelancaran app: pilih urus manual untuk CinematicOS dan benarkan ketiga-tiganya, supaya tablet tidak menutupnya")) { runCatching { context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:${context.packageName}"))) } }
    }
}

@Composable
fun PerfRate(h: SetHost) {
    val context = LocalContext.current; val c = h.perf
    val hz = rememberHz()
    val has = E.rates
    fun there(r: Int) = r == 0 || has.any { it in r - 1..r + 1 }
    SetGroup(say("Refresh rate", "Kadar segar semula"), SetKind.OWN, say("This is a request for CinematicOS's own window. The tablet decides, and other apps keep their own rate.", "Ini permintaan untuk tetingkap CinematicOS sahaja. Tablet yang membuat keputusan, dan app lain kekal dengan kadarnya sendiri.")) {
        PanelChoice(say("Wanted", "Pilihan"), HZ.map { rateName(it) + if (there(it)) "" else say(" · not on this screen", " · tiada pada skrin ini") }, HZ.indexOf(c.hz)) { h.perf(c.copy(hz = HZ[it])) }
        SetValue(say("What it means", "Maksudnya"), when (c.hz) { 0 -> say("Highest while you touch, the tablet's own choice at rest", "Tertinggi semasa disentuh, pilihan tablet semasa rehat"); 60 -> say("Battery saving", "Jimat bateri"); 90 -> say("Balanced", "Seimbang"); else -> say("Smoothest", "Paling lancar") })
    }
    SetGroup(say("Three different things", "Tiga perkara berbeza"), SetKind.OWN) {
        SetValue(say("1. You chose", "1. Anda pilih"), rateName(c.hz))
        SetValue(say("2. CinematicOS asks for", "2. CinematicOS minta"), wishText(E.wish) + " · " + whyText(E.wish))
        SetValue("Status", rateWord(hz))
        SetValue(say("3. The screen really runs at", "3. Skrin sebenarnya berjalan pada"), if (hz == null) say("Measuring…", "Mengukur…") else say("${hzText(hz)}, measured", "${hzText(hz)}, diukur"))
        if (hz != null && E.wish.hz > 0 && hz < E.wish.hz - 6) SetValue(say("Not granted", "Tidak diberi"), say("The tablet keeps a lower rate. Check its own display setting below.", "Tablet kekalkan kadar lebih rendah. Semak tetapan paparannya di bawah."))
    }
    SetGroup(say("Screen", "Skrin"), SetKind.ANDROID) {
        SetValue(say("Rates of this screen", "Kadar yang ada pada skrin ini"), if (has.isEmpty()) notAvailable() else has.joinToString(" · ") { "$it Hz" })
        SetValue(say("Android reports", "Android melaporkan"), hzText(E.reported))
        SetValue(say("Requests since the start", "Permintaan sejak bermula"), "${E.changes}")
        PanelLink(say("The tablet's display settings", "Tetapan paparan tablet"), say("Screen refresh rate: choose High or Dynamic there", "Kadar segar semula skrin: pilih Tinggi atau Dinamik di situ")) { runCatching { context.startActivity(Intent(Settings.ACTION_DISPLAY_SETTINGS)) } }
    }
    FrameGroup()
}

/** How long the launcher really takes to draw. Measuring is switched on by hand, because it costs a little itself. */
@Composable
private fun FrameGroup() {
    val activity = LocalContext.current as Activity
    val budget = 1000.0 / E.reported.coerceAtLeast(30f)
    // Taken when the page opens, so it describes the screens used before it
    var frames by remember { mutableStateOf(summariseFrames(PerfStats.frames(), budget)) }
    SetGroup(say("Smoothness", "Kelancaran"), SetKind.OWN, say("Switch it on, use the other tabs for a while, then come back here.", "Hidupkan, guna tab lain seketika, kemudian kembali ke sini.")) {
        PanelSwitch(say("Measure drawing time", "Ukur masa lukisan"), if (PerfStats.on) say("Measuring", "Sedang mengukur") else say("Off", "Mati"), PerfStats.on) { PerfStats.measure(activity.window, it); frames = null }
        SetValue(say("Pictures drawn", "Bingkai dilukis"), frames?.let { say("${it.count}, half of them within ${"%.1f".format(it.medianMs)} ms", "${it.count}, separuh dalam ${"%.1f".format(it.medianMs)} ms") } ?: say("Not enough yet", "Belum cukup"))
        SetValue(say("Slower than ${"%.1f".format(budget)} ms", "Lebih lambat daripada ${"%.1f".format(budget)} ms"), frames?.let { "${it.slowPercent}%" } ?: "–")
        SetValue(say("Start to first picture", "Mula hingga gambar pertama"), PerfStats.firstFrameMs?.let { "$it ms" } ?: notAvailable())
        SetValue(say("Reading the app list", "Membaca senarai app"), PerfStats.appListMs?.let { "$it ms" } ?: notAvailable())
    }
}

@Composable
private fun ProfileCard(m: PerfMode, about: String, icon: String, color: Color, on: Boolean, modifier: Modifier, pick: () -> Unit) {
    val ink = MaterialTheme.colorScheme.onBackground
    Column(modifier.clip(RoundedCornerShape(22.dp)).background(if (on) color.copy(alpha = .2f) else ink.copy(alpha = .05f)).border(if (on) 2.dp else 1.dp, if (on) color else ink.copy(alpha = .1f), RoundedCornerShape(22.dp)).clickable(onClick = pick).semantics { selected = on }.padding(18.dp), Arrangement.spacedBy(8.dp)) {
        Box(Modifier.size(42.dp).clip(CircleShape).background(color.copy(alpha = .26f)), Alignment.Center) { LineIcon(icon, color, 21.dp) }
        Text(profileName(m), fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleMedium)
        Text(about, color = ink.copy(alpha = .72f), style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
fun PerfProfiles(h: SetHost) {
    val c = h.perf
    fun pick(m: PerfMode) { if (m != c.mode) { h.perf(c.copy(mode = m, anim = if (m == PerfMode.CUSTOM) c.anim else null)); E.chosen(m) } }
    @Composable fun card(m: PerfMode, modifier: Modifier) = when (m) {
        PerfMode.BALANCED -> ProfileCard(m, say("Fewer moving effects, normal updates, rate on Auto.", "Kurang kesan bergerak, kemas kini biasa, kadar Auto."), "sliders", SKY, c.mode == m, modifier) { pick(m) }
        PerfMode.LITE -> ProfileCard(m, say("No blur, short animations, updates less often, 60 Hz.", "Tanpa kabur, animasi pendek, kemas kini jarang, 60 Hz."), "battery", TEAL, c.mode == m, modifier) { pick(m) }
        PerfMode.CINEMATIC -> ProfileCard(m, say("All effects and the highest rate while you touch.", "Semua kesan dan kadar tertinggi semasa disentuh."), "perf", Color(0xFFB79AF2), c.mode == m, modifier) { pick(m) }
        PerfMode.CUSTOM -> ProfileCard(m, say("You set every part below.", "Anda tetapkan setiap bahagian di bawah."), "settings", GOLD, c.mode == m, modifier) { pick(m) }
    }
    BoxWithConstraints(Modifier.fillMaxWidth().padding(bottom = 24.dp)) {
        val rows = listOf(PerfMode.BALANCED, PerfMode.LITE, PerfMode.CINEMATIC, PerfMode.CUSTOM).chunked(if (maxWidth > 720.dp) 4 else 2)
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { rows.forEach { r -> Row(Modifier.height(IntrinsicSize.Max), Arrangement.spacedBy(12.dp)) { r.forEach { card(it, Modifier.weight(1f).fillMaxHeight()) } } } }
    }
    if (E.step != BatteryStep.NONE) SetGroup { SetValue(say("Held back now", "Ditahan sekarang"), say("The battery saver is working. Your profile comes back by itself.", "Penjimat bateri sedang berjalan. Profil anda kembali sendiri.")) }
    if (c.mode == PerfMode.CUSTOM) SetGroup(profileName(PerfMode.CUSTOM), SetKind.OWN) {
        Smooth(h); BlurQuality(h)
        PanelChoice(say("Refresh rate", "Kadar segar semula"), HZ.map(::rateName), HZ.indexOf(c.hz)) { h.perf(c.copy(hz = HZ[it])) }
        val levels = listOf(AnimLevel.LOW, AnimLevel.MEDIUM, AnimLevel.HIGH)
        PanelChoice(say("Animation", "Animasi"), listOf(say("Little", "Sedikit"), say("Medium", "Sederhana"), say("Full", "Penuh")), levels.indexOf(c.anim ?: AnimLevel.HIGH)) { h.perf(c.copy(anim = levels[it])) }
        PanelChoice(say("Most blur", "Had kabur"), listOf(say("Off", "Mati"), say("Light", "Ringan"), say("Medium", "Sederhana"), say("Strong", "Kuat")), c.blur) { h.perf(c.copy(blur = it)) }
        PanelSwitch(say("Glass effects", "Kesan kaca"), say("Control Center and notification panel", "Control Center dan panel notifikasi"), c.glass) { h.perf(c.copy(glass = it)) }
        PanelChoice(say("Weather and widget updates", "Kemas kini cuaca dan widget"), listOf(say("Normal", "Biasa"), say("Seldom", "Jarang")), if (c.widgets == 2) 1 else 0) { h.perf(c.copy(widgets = if (it == 1) 2 else 1)) }
        PanelChoice(say("Moving wallpaper", "Latar bergerak"), listOf(say("Normal", "Biasa"), say("Fewer pictures", "Kurang bingkai")), if (c.wall == 2) 1 else 0) { h.perf(c.copy(wall = if (it == 1) 2 else 1)) }
        PanelSwitch(say("Load further posters by itself", "Muat poster tambahan sendiri"), say("Extra scenes in Movies and Kids", "Adegan tambahan dalam Filem dan Kids"), c.background) { h.perf(c.copy(background = it)) }
        SetSlider(say("Battery saver starts at", "Penjimat bateri bermula pada"), c.low, 10..60) { h.perf(c.copy(low = it, strong = c.strong.coerceAtMost(it - 5))) }
    }
    PerfReset(h)
}

@Composable
fun PerfHistory(h: SetHost) {
    val context: Context = LocalContext.current
    SetGroup(say("What the engine did", "Apa yang enjin buat"), SetKind.OWN, say("Kept on this tablet only, the last 80 entries.", "Disimpan pada tablet ini sahaja, 80 rekod terakhir.")) {
        if (PerfLog.list.isEmpty()) Text(say("Nothing yet.", "Belum ada apa-apa."), Modifier.padding(vertical = 14.dp))
        PerfLog.list.forEach { EventRow(it) }
    }
    if (PerfLog.list.isNotEmpty()) PanelRow(say("Clear the history", "Kosongkan sejarah"), "", "restore", Color(0xFF7A7F8A), end = {}) { PerfLog.clear(context) }
}
