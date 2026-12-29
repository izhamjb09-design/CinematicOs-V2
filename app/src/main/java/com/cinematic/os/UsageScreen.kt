package com.cinematic.os

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Suppress("DEPRECATION")
fun hasUsageAccess(context: Context): Boolean =
    context.getSystemService(AppOpsManager::class.java)
        .unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, android.os.Process.myUid(), context.packageName) == AppOpsManager.MODE_ALLOWED

internal fun dayStarts(): List<Long> = (6 downTo 0).map { back ->
    Calendar.getInstance().apply {
        add(Calendar.DAY_OF_YEAR, -back)
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis
}

internal fun readUsage(context: Context, days: List<Long>): Map<String, AppUsage> {
    val now = System.currentTimeMillis()
    val events = context.getSystemService(UsageStatsManager::class.java).queryEvents(days.first() - 3 * 3_600_000L, now)
    val event = UsageEvents.Event()
    val list = ArrayList<UsageEvent>()
    while (events.hasNextEvent()) {
        events.getNextEvent(event)
        // 1 resumed, 2 paused, 23 stopped, 16 screen off, 26 shutdown
        val kind = when (event.eventType) {
            1 -> Kind.RESUME
            2, 23 -> Kind.PAUSE
            16, 26 -> Kind.ALL_OFF
            else -> continue
        }
        list.add(UsageEvent(event.packageName.orEmpty(), event.className.orEmpty(), event.timeStamp, kind))
    }
    return summarize(list, days, now)
}

@Composable
fun UsageScreen(apps: List<App>, refresh: Int) {
    val context = LocalContext.current
    var granted by remember { mutableStateOf(hasUsageAccess(context)) }
    var data by remember { mutableStateOf<Result<Map<String, AppUsage>>?>(null) }
    var weekly by rememberSaveable { mutableStateOf(false) }
    var sort by rememberSaveable { mutableIntStateOf(0) }
    var search by rememberSaveable { mutableStateOf("") }
    val days = remember(refresh) { dayStarts() }
    // Re-runs on return from Settings, because the effect restarts on resume
    WhileVisible(refresh) {
        granted = hasUsageAccess(context)
        data = if (granted) withContext(Dispatchers.IO) { runCatching { readUsage(context, days) } } else null
    }
    if (!granted) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(say("Usage access is off", "Akses penggunaan belum dibenarkan"), style = MaterialTheme.typography.titleLarge)
            Text(say("Android only shares app usage time after you allow it. The figures stay on this tablet.",
                "Android hanya berkongsi masa penggunaan selepas anda benarkan. Data kekal dalam tablet ini."))
            Button({ runCatching { context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) } }) {
                Text(say("Open usage access settings", "Buka tetapan akses penggunaan"))
            }
        }
        return
    }
    val result = data
    if (result == null) { CircularProgressIndicator(); return }
    val usage = result.getOrNull()
    if (usage == null) { Text(say("Usage data could not be read. Tap Refresh all.", "Data penggunaan gagal dibaca. Tekan Muat semula.")); return }

    fun time(pkg: String) = usage[pkg]?.let { if (weekly) it.total else it.perDay.last() } ?: 0L
    fun opens(pkg: String) = usage[pkg]?.opens ?: 0
    val listed = apps.filter { it.name.contains(search.trim(), true) }.let { list ->
        when (sort) {
            0 -> list.sortedByDescending { time(it.pkg) }
            1 -> list.sortedByDescending { opens(it.pkg) }
            2 -> list.sortedByDescending { usage[it.pkg]?.lastUsed ?: 0L }
            else -> list.sortedBy { it.name.lowercase() }
        }
    }
    val totals = days.indices.map { i -> apps.sumOf { usage[it.pkg]?.perDay?.get(i) ?: 0L } }
    val top = apps.maxOfOrNull { time(it.pkg) }?.coerceAtLeast(1L) ?: 1L
    val dayName = SimpleDateFormat("EEE", Locale(if (malay) "ms" else "en"))

    LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 24.dp), flingBehavior = rememberGlide()) {
        item {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text("${say("Today", "Hari ini")}: ${formatDuration(totals.last())}   ·   ${say("7 days", "7 hari")}: ${formatDuration(totals.sum())}",
                        style = MaterialTheme.typography.titleMedium)
                    Row(Modifier.fillMaxWidth().height(140.dp).padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
                        val max = totals.max().coerceAtLeast(1L)
                        totals.forEachIndexed { i, total ->
                            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                                Box(Modifier.fillMaxWidth().height((90 * total / max).toInt().dp).clip(RoundedCornerShape(6.dp))
                                    .background(MaterialTheme.colorScheme.primary))
                                Text(dayName.format(Date(days[i])), style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                    Text(say("Android keeps detailed history for a limited time, so older days may be incomplete.",
                        "Android menyimpan sejarah terperinci untuk tempoh terhad, jadi hari lama mungkin tidak lengkap."),
                        style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        item {
            OutlinedTextField(search, { search = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text(say("Search apps", "Cari aplikasi")) })
            Row(Modifier.horizontalScroll(rememberScrollState(), flingBehavior = rememberGlide()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(!weekly, { weekly = false }, { Text(say("Today", "Hari ini")) })
                FilterChip(weekly, { weekly = true }, { Text(say("7 days", "7 hari")) })
                listOf(say("Longest used", "Paling lama"), say("Most opened (7 days)", "Paling kerap (7 hari)"),
                    say("Last used", "Terakhir diguna"), say("Name", "Nama")).forEachIndexed { i, label ->
                    FilterChip(sort == i, { sort = i }, { Text(label) })
                }
            }
        }
        if (usage.isEmpty()) item { Text(say("Android has not recorded any usage yet.", "Android belum merekodkan sebarang penggunaan.")) }
        if (listed.isEmpty()) item { Text(say("No apps match.", "Tiada aplikasi sepadan.")) }
        items(listed, key = { it.pkg }) { app ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                AppIcon(app, null, 40.dp)
                Column(Modifier.weight(1f)) {
                    Text(app.name)
                    LinearProgressIndicator(progress = { time(app.pkg).toFloat() / top }, modifier = Modifier.fillMaxWidth())
                    val last = usage[app.pkg]?.lastUsed
                    Text(if (last == null) say("No usage recorded in this period", "Tiada penggunaan direkodkan")
                        else "${say("Last used", "Terakhir")}: ${DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(last))} · ${opens(app.pkg)}× ${say("in 7 days", "dalam 7 hari")}",
                        style = MaterialTheme.typography.bodySmall)
                }
                Text(if (time(app.pkg) == 0L) "—" else formatDuration(time(app.pkg)))
            }
        }
    }
}
