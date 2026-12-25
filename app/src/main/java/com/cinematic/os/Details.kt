package com.cinematic.os

import android.app.ActivityManager
import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.provider.AlarmClock
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

// Everything here is read from the tablet. What Android does not tell is left out, never guessed.

private const val DAY = 86_400_000L
private val locale get() = if (malay) Locale("ms") else Locale.ENGLISH

fun ago(time: Long, now: Long = System.currentTimeMillis()): String {
    val m = (now - time).coerceAtLeast(0) / 60_000
    return when {
        m < 2 -> say("just now", "baru tadi"); m < 60 -> say("$m min ago", "$m min lalu"); m < 1440 -> say("${m / 60} h ago", "${m / 60} jam lalu")
        m < 1440 * 30 -> say("${m / 1440} days ago", "${m / 1440} hari lalu"); else -> say("${m / 43200} months ago", "${m / 43200} bulan lalu")
    }
}

// ---- Apps ----

/** [today] and [last] are 0 without usage access. */
class AppFact(val installed: Long, val updated: Long, val version: String, val kind: String, val today: Long, val last: Long) {
    /** The most useful single line about the app now. */
    fun line() = when {
        today >= 60_000 -> formatDuration(today) + say(" today", " hari ini")
        last > 0 -> say("Used ", "Diguna ") + ago(last)
        kind.isNotEmpty() -> kind
        System.currentTimeMillis() - updated < 30 * DAY -> say("Updated ", "Kemas kini ") + ago(updated)
        version.isNotEmpty() -> say("Version ", "Versi ") + version.take(12)
        else -> ""
    }
}
class AppFacts(val apps: Map<String, AppFact> = emptyMap(), val usage: Boolean = false) {
    val today get() = apps.values.sumOf { it.today }
}
val LocalAppFacts = compositionLocalOf { AppFacts() }

@Composable
fun rememberAppFacts(list: List<App>, on: Boolean): AppFacts {
    val context = LocalContext.current
    var facts by remember { mutableStateOf(AppFacts()) }
    if (on) WhileVisible(list) {
        while (true) {
            facts = withContext(Dispatchers.IO) {
                val pm = context.packageManager
                val allowed = hasUsageAccess(context)
                val used = if (allowed) runCatching { readUsage(context, dayStarts()) }.getOrDefault(emptyMap()) else emptyMap()
                AppFacts(list.mapNotNull { a ->
                    runCatching { pm.getPackageInfo(a.pkg, 0) }.getOrNull()?.let { p ->
                        val kind = if (a.category == ApplicationInfo.CATEGORY_UNDEFINED) "" else ApplicationInfo.getCategoryTitle(context, a.category)?.toString().orEmpty()
                        a.pkg to AppFact(p.firstInstallTime, p.lastUpdateTime, p.versionName.orEmpty(), kind, used[a.pkg]?.perDay?.lastOrNull() ?: 0L, used[a.pkg]?.lastUsed ?: 0L)
                    }
                }.toMap(), allowed)
            }
            delay(180_000)
        }
    }
    return if (on) facts else AppFacts()
}

// ---- Cards with facts about the tablet ----

class Fact(val icon: String, val title: String, val value: String, val detail: String = "", val part: Float? = null, val click: (() -> Unit)? = null)

private fun open(context: Context, action: String) {
    if (runCatching { context.startActivity(Intent(action)) }.isFailure) Toast.makeText(context, say("Not available on this device", "Tidak tersedia pada peranti ini"), Toast.LENGTH_SHORT).show()
}

private fun batteryFact(context: Context): Fact? {
    val b = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) ?: return null
    val level = b.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) * 100 / b.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
    val state = b.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
    val heat = b.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) / 10f
    val left = if (state == BatteryManager.BATTERY_STATUS_CHARGING) context.getSystemService(BatteryManager::class.java).computeChargeTimeRemaining() else -1L
    val text = when {
        state == BatteryManager.BATTERY_STATUS_FULL -> say("Full", "Penuh")
        left > 0 -> say("Full in ", "Penuh dalam ") + formatDuration(left)
        state == BatteryManager.BATTERY_STATUS_CHARGING -> say("Charging", "Mengecas")
        else -> say("On battery", "Guna bateri")
    }
    return Fact("battery", say("Battery", "Bateri"), "$level%", text + if (heat > 0) " · %.0f°C".format(heat) else "", level / 100f) { open(context, Intent.ACTION_POWER_USAGE_SUMMARY) }
}
private fun memory(context: Context, click: () -> Unit): Fact {
    val m = ActivityManager.MemoryInfo().also { context.getSystemService(ActivityManager::class.java).getMemoryInfo(it) }
    return Fact("system", say("Memory", "Memori"), formatBytes(m.availMem) + say(" free", " kosong"), say("of ", "daripada ") + formatBytes(m.totalMem), 1f - m.availMem / m.totalMem.coerceAtLeast(1).toFloat(), click)
}
private fun network(context: Context): Fact {
    val net = context.getSystemService(ConnectivityManager::class.java).let { it.getNetworkCapabilities(it.activeNetwork) }
    val kind = when {
        net == null -> say("Offline", "Luar talian"); net.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
        net.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> say("Mobile data", "Data mudah alih"); else -> say("Connected", "Tersambung")
    }
    val state = if (net == null) say("No connection", "Tiada sambungan") else if (net.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)) say("Internet works", "Internet berfungsi") else say("No internet", "Tiada internet")
    return Fact("hub", say("Network", "Rangkaian"), kind, state) { open(context, Settings.Panel.ACTION_INTERNET_CONNECTIVITY) }
}
private fun usage(context: Context, facts: AppFacts, apps: List<App>): Fact =
    if (!facts.usage) Fact("perf", say("Used today", "Guna hari ini"), say("Allow", "Beri izin"), say("Needs usage access", "Perlu akses penggunaan")) { open(context, Settings.ACTION_USAGE_ACCESS_SETTINGS) }
    else {
        val top = facts.apps.maxByOrNull { it.value.today }?.takeIf { it.value.today >= 60_000 }
        Fact("perf", say("Used today", "Guna hari ini"), formatDuration(facts.today), top?.let { t -> say("Most: ", "Paling lama: ") + apps.find { it.pkg == t.key }?.name.orEmpty() }.orEmpty()) { open(context, Settings.ACTION_USAGE_ACCESS_SETTINGS) }
    }

@Composable
private fun rememberInfos(vararg keys: Any?, seconds: Long = 10, read: (Context) -> List<Fact>): List<Fact> {
    val context = LocalContext.current
    val latest by rememberUpdatedState(read)
    var list by remember { mutableStateOf<List<Fact>>(emptyList()) }
    WhileVisible(keys.toList()) { while (true) { list = withContext(Dispatchers.IO) { latest(context) }; delay(seconds * 1000) } }
    return list
}

@Composable
fun HomeDetails(apps: List<App>, notifications: () -> Unit, system: () -> Unit) {
    val facts = LocalAppFacts.current
    val alerts = MediaListener.active
    InfoCards(rememberInfos(facts, alerts.size, malay) { c ->
        val now = LocalDateTime.now()
        val hello = when (now.hour) { in 5..11 -> say("Good morning", "Selamat pagi"); in 12..13 -> say("Good afternoon", "Selamat tengah hari"); in 14..18 -> say("Good afternoon", "Selamat petang"); else -> say("Good evening", "Selamat malam") }
        val alarm = c.getSystemService(AlarmManager::class.java).nextAlarmClock?.triggerTime?.let { LocalDateTime.ofInstant(Instant.ofEpochMilli(it), ZoneId.systemDefault()) }
        val space = internalSpace(c)
        listOfNotNull(
            Fact("calendar", hello, now.format(DateTimeFormatter.ofPattern("d MMMM", locale)), now.format(DateTimeFormatter.ofPattern("EEEE, yyyy", locale))),
            Fact("timer", say("Next alarm", "Penggera seterusnya"), alarm?.format(DateTimeFormatter.ofPattern("HH:mm")) ?: say("None", "Tiada"), alarm?.format(DateTimeFormatter.ofPattern("EEEE", locale)) ?: say("Tap to set one", "Ketik untuk tetapkan")) { open(c, AlarmClock.ACTION_SHOW_ALARMS) },
            batteryFact(c),
            Fact("files", say("Storage", "Storan"), formatBytes(space.free) + say(" free", " kosong"), say("of ", "daripada ") + formatBytes(space.total), 1f - space.free / space.total.coerceAtLeast(1).toFloat()) { open(c, Settings.ACTION_INTERNAL_STORAGE_SETTINGS) },
            memory(c, system), network(c),
            if (MediaListener.service == null) Fact("bell", say("Notifications", "Notifikasi"), say("Allow", "Beri izin"), say("Needs notification access", "Perlu akses notifikasi")) { open(c, Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS) }
            else Fact("bell", say("Notifications", "Notifikasi"), "${alerts.size}", alerts.map { it.packageName }.distinct().mapNotNull { p -> apps.find { it.pkg == p }?.name }.take(3).joinToString(", ").ifEmpty { if (alerts.isEmpty()) say("Nothing new", "Tiada yang baharu") else say("From the system", "Daripada sistem") }, click = notifications),
            usage(c, facts, apps))
    })
}

@Composable
fun AppsDetails(apps: List<App>) {
    val facts = LocalAppFacts.current
    InfoCards(rememberInfos(facts, apps.size, malay, seconds = 60) { c ->
        val week = System.currentTimeMillis() - 7 * DAY
        fun name(pkg: String?) = apps.find { it.pkg == pkg }?.name.orEmpty()
        val fresh = facts.apps.filter { it.value.installed > week }
        val updated = facts.apps.filter { it.value.updated > week && it.value.installed <= week }
        listOf(
            Fact("icons", say("All apps", "Semua app"), "${apps.size}", apps.groupingBy { facts.apps[it.pkg]?.kind.orEmpty() }.eachCount().filterKeys { it.isNotEmpty() }.maxByOrNull { it.value }?.let { "${it.key}: ${it.value}" }.orEmpty()),
            Fact("plus", say("New this week", "Baharu minggu ini"), "${fresh.size}", name(fresh.maxByOrNull { it.value.installed }?.key)),
            Fact("restore", say("Updated this week", "Kemas kini minggu ini"), "${updated.size}", name(updated.maxByOrNull { it.value.updated }?.key)),
            usage(c, facts, apps))
    })
}

@Composable
fun GameDetails(games: List<App>, system: () -> Unit) {
    val facts = LocalAppFacts.current
    InfoCards(rememberInfos(facts, games.size, malay) { c ->
        val time = games.sumOf { facts.apps[it.pkg]?.today ?: 0L }
        listOfNotNull(Fact("game", say("Your games", "Permainan anda"), "${games.size}", if (facts.usage) say("Played today: ", "Main hari ini: ") + formatDuration(time) else ""), batteryFact(c), memory(c, system), network(c))
    })
}

@Composable
private fun InfoCards(list: List<Fact>) {
    val colors = MaterialTheme.colorScheme
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val columns = if (maxWidth >= 760.dp) 4 else 2
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            list.chunked(columns).forEach { row ->
                Row(Modifier.reveal(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { info ->
                        Surface(onClick = { info.click?.invoke() }, enabled = info.click != null, modifier = Modifier.weight(1f).height(92.dp), shape = RoundedCornerShape(Radius.medium),
                            color = colors.surface.copy(alpha = .58f), contentColor = colors.onBackground, border = androidx.compose.foundation.BorderStroke(1.dp, colors.outlineVariant.copy(alpha = .6f))) {
                            Row(Modifier.padding(horizontal = 14.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                                Box(Modifier.size(40.dp).clip(CircleShape).background(colors.primary.copy(alpha = .2f)), Alignment.Center) { LineIcon(info.icon, colors.primary, 20.dp) }
                                Column(Modifier.weight(1f), Arrangement.spacedBy(1.dp)) {
                                    Text(info.title, color = colors.onBackground.copy(alpha = .68f), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelMedium)
                                    Text(info.value, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
                                    if (info.detail.isNotEmpty()) Text(info.detail, color = colors.onBackground.copy(alpha = .68f), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelSmall)
                                    info.part?.let { p ->
                                        Box(Modifier.padding(top = 4.dp).fillMaxWidth().height(4.dp).clip(CircleShape).background(colors.onBackground.copy(alpha = .14f))) {
                                            Box(Modifier.fillMaxHeight().fillMaxWidth(p.coerceIn(0f, 1f)).background(colors.primary))
                                        }
                                    }
                                }
                            }
                        }
                    }
                    repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

// ---- Shows and games ----

private val genres = mapOf("Comedy" to "Komedi", "Romance" to "Romantik", "Action" to "Aksi", "Adventure" to "Pengembaraan", "Fantasy" to "Fantasi", "Family" to "Keluarga", "Crime" to "Jenayah", "History" to "Sejarah", "Music" to "Muzik", "Mystery" to "Misteri", "Science-Fiction" to "Fiksyen Sains", "Horror" to "Seram", "Sports" to "Sukan", "Children" to "Kanak-kanak", "War" to "Perang", "Medical" to "Perubatan", "Thriller" to "Thriller", "Supernatural" to "Ghaib")
fun genreName(g: String) = say(g, genres[g] ?: g)

/** Small labels in one line. */
@Composable
fun FactRow(facts: List<String>, onPicture: Boolean = false) {
    if (facts.isEmpty()) return
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        facts.take(6).forEach {
            Text(it, Modifier.clip(CircleShape).background(if (onPicture) Color.White.copy(alpha = .17f) else MaterialTheme.colorScheme.onBackground.copy(alpha = .1f)).padding(horizontal = 10.dp, vertical = 4.dp), maxLines = 1, style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
fun ShowDetails(show: Show, saved: Boolean, app: App?, toggle: () -> Unit, open: (App) -> Unit, close: () -> Unit) = Dialog(close, DialogProperties(usePlatformDefaultWidth = false)) {
    KeepFullScreen()
    Surface(Modifier.padding(24.dp).widthIn(max = 820.dp).fillMaxWidth(), shape = RoundedCornerShape(Radius.large), color = MaterialTheme.colorScheme.surface, contentColor = MaterialTheme.colorScheme.onBackground) {
        Row(Modifier.height(IntrinsicSize.Min).heightIn(min = 340.dp, max = 460.dp)) {
            AsyncImage(show.image, null, Modifier.width(250.dp).fillMaxHeight().background(MaterialTheme.colorScheme.surfaceVariant), contentScale = ContentScale.Crop)
            Column(Modifier.weight(1f).padding(24.dp), Arrangement.spacedBy(12.dp)) {
                Text(show.title, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.headlineSmall)
                FactRow(show.facts().take(4))
                Text(listOf(show.channel, show.detail, show.episode, show.date).filter { it.isNotEmpty() }.joinToString(" · "), style = MaterialTheme.typography.labelLarge)
                Column(Modifier.weight(1f, false).smoothScroll()) { Text(show.about.ifEmpty { say("No description from TVmaze.", "Tiada sinopsis daripada TVmaze.") }) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (app != null) Button({ close(); open(app) }) { Text(say("Open ", "Buka ") + app.name) }
                    FilledTonalButton(toggle) { LineIcon(if (saved) "check" else "plus", size = 16.dp); Spacer(Modifier.width(8.dp)); Text(if (saved) say("In watchlist", "Dalam senarai tonton") else say("Add to watchlist", "Tambah ke senarai tonton")) }
                    TextButton(close) { Text(say("Close", "Tutup")) }
                }
                Text("TVmaze.com", style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}
