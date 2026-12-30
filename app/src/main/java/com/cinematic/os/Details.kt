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
    var readAt by remember(list) { mutableLongStateOf(0L) }
    if (on) WhileVisible(list) {
        while (true) {
            // Coming back from an app shows Home first; the figures follow, and not again within three minutes
            val wait = if (readAt == 0L) 400L else maxOf(1500L, 180_000 - (android.os.SystemClock.elapsedRealtime() - readAt))
            delay(wait)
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
            readAt = android.os.SystemClock.elapsedRealtime()
        }
    }
    return if (on) facts else AppFacts()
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
fun ShowDetails(show: Show, saved: Boolean, app: App?, toggle: () -> Unit, open: (App) -> Unit, close: () -> Unit) = Dialog(close, DialogProperties(usePlatformDefaultWidth = false)) { WindowSound()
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
