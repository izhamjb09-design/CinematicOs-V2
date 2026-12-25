package com.cinematic.os

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.media.AudioManager
import android.os.Build
import android.provider.Settings
import android.text.format.DateFormat
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

@Composable
private fun Title(text: String) = Text(text, Modifier.padding(start = 14.dp, top = 20.dp, bottom = 6.dp), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleLarge)
@Composable
private fun Small(text: String) = Text(text, Modifier.padding(horizontal = 14.dp, vertical = 4.dp), color = MaterialTheme.colorScheme.onBackground.copy(alpha = .75f), style = MaterialTheme.typography.bodyMedium)
private fun note(c: Context, text: String) = Toast.makeText(c, text, Toast.LENGTH_SHORT).show()

/** Settings page: the containers, how to add an app from them, and what has been added. */
@Composable
fun ColumnScope.VirtualPage(apps: List<App>, hidden: Set<String>, hide: (App) -> Unit, open: (App) -> Unit, refresh: () -> Unit, tests: () -> Unit) {
    val context = LocalContext.current
    val hosts = VirtualAppBridge.hosts
    Small(say("Android does not list apps inside GBox and GSpace. They reach the launcher through a shortcut, which you make once per app.", "Android tidak menyenaraikan app di dalam GBox dan GSpace. App itu sampai ke launcher melalui shortcut, yang dibuat sekali bagi setiap app."))
    if (!VirtualAppBridge.home) PanelRow(say("Make CinematicOS the default launcher", "Jadikan CinematicOS launcher utama"), say("Android sends shortcuts only to the default launcher", "Android hanya menghantar shortcut kepada launcher utama"), "home", Color(0xFFE0803A)) { openHomeSetting(context) }
    listOf(Place.GBOX to GBOX, Place.GSPACE to GSPACE).forEach { (place, pkg) ->
        val h = hosts.find { it.place == place }
        PanelRow(place.label, if (h != null) say("Installed", "Dipasang") + (if (h.version.isEmpty()) "" else say(" · version ", " · versi ") + h.version) else say("Not installed. Opens AppGallery.", "Belum dipasang. Membuka AppGallery."), "icons", if (h != null) Color(0xFF3F8F5F) else Color(0xFF7A7F8A)) {
            if (h != null) VirtualAppBridge.open(context, h.pkg, h.name) else openStore(context, pkg)
        }
    }
    Title(say("How to add an app", "Cara menambah app"))
    Box(Modifier.padding(horizontal = 14.dp, vertical = 4.dp)) { ShortcutSteps(say("the app", "app itu")) }
    val added = apps.filter { isShortcut(it.pkg) }
    Title(say("Added apps", "App yang sudah ditambah") + if (added.isEmpty()) "" else " (${added.size})")
    if (added.isEmpty()) Small(say("None yet.", "Belum ada."))
    added.forEach { a ->
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).clickable { open(a) }.padding(horizontal = 14.dp, vertical = 8.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
            Image(a.icon, null, Modifier.size(44.dp).clip(RoundedCornerShape(11.dp)))
            Column(Modifier.weight(1f)) {
                Text(a.name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
                Text(hosts.find { it.pkg == ownerOf(a.pkg) }?.name ?: say("Shortcut of another app", "Shortcut app lain"), color = MaterialTheme.colorScheme.onBackground.copy(alpha = .7f), style = MaterialTheme.typography.bodyMedium)
            }
            if (a.pkg in VirtualAppBridge.loose) TextButton({ hide(a) }) { Text(if (a.pkg in hidden) say("Show", "Tunjuk") else say("Hide", "Sorok")) }
            else TextButton({ if (!VirtualAppBridge.remove(context, a.pkg)) note(context, say("Only the default launcher can remove it", "Hanya launcher utama boleh membuangnya")) }) { Text(say("Remove", "Buang")) }
        }
    }
    val offers = VirtualAppBridge.offers
    if (offers.isNotEmpty()) {
        Title(say("Also shown by GBox or GSpace", "Turut ditunjukkan oleh GBox atau GSpace"))
        offers.forEach { o -> PanelRow(o.name, hosts.find { it.pkg == o.owner }?.name.orEmpty(), end = { TextButton({ VirtualAppBridge.add(context, o) }) { Text(say("Add", "Tambah")) } }) { VirtualAppBridge.add(context, o) } }
    }
    Spacer(Modifier.height(10.dp))
    PanelRow(say("Look again", "Cari semula"), say("The list also updates by itself", "Senarai juga dikemas kini sendiri"), "restore", Color(0xFF2F8FD8)) { refresh(); note(context, say("List read again", "Senarai dibaca semula")) }
    PanelRow(say("Compatibility test", "Ujian keserasian"), say("What works on this tablet", "Apa yang berfungsi pada tablet ini"), "system", Color(0xFF8B5CF6), click = tests)
}

private class Check(val name: String, val grade: Grade, val why: String)

private fun Grade.word() = when (this) { Grade.SUPPORTED -> say("Supported", "Disokong"); Grade.PARTLY -> say("Partially supported", "Separa disokong"); Grade.NOT_SUPPORTED -> say("Not supported", "Tidak disokong"); Grade.NOT_TESTED -> say("Not tested", "Belum diuji") }
private fun Grade.color() = when (this) { Grade.SUPPORTED -> Color(0xFF2E8B57); Grade.PARTLY -> Color(0xFFB7791F); Grade.NOT_SUPPORTED -> Color(0xFFC0392B); Grade.NOT_TESTED -> Color(0xFF6B7280) }
private fun partWord(p: String) = when (p) { "title" -> say("title", "tajuk"); "artist" -> say("artist", "artis"); "art" -> say("picture", "gambar album"); "length" -> say("length", "tempoh"); "position" -> say("progress", "kedudukan masa"); "play" -> say("play and pause", "main dan jeda"); "next" -> say("next", "seterusnya"); else -> say("previous", "sebelumnya") }

/** Every line comes from something this tablet has just answered or has shown before with the same app version. */
private fun checks(c: Context, apps: List<App>, kids: App?): List<Check> {
    val hosts = VirtualAppBridge.hosts; val home = VirtualAppBridge.home
    val native = apps.count { !isShortcut(it.pkg) }
    val inside = apps.filter { a -> isShortcut(a.pkg) && hosts.any { it.pkg == ownerOf(a.pkg) } }
    fun day(t: Long) = DateFormat.format("d/M HH:mm", t).toString()
    fun app(name: String, a: App?): Check {
        val t = a?.let { VirtualAppBridge.trial(c, it.pkg) }
        val where = a?.let { hosts.find { h -> h.pkg == ownerOf(it.pkg) }?.name ?: "Android" }.orEmpty()
        // An app the person pointed at is used, but nothing proves that it is the one named here
        val sure = a == null || a.real == if (name == "YouTube Kids") YT_KIDS else YT_MUSIC
        val grade = gradeApp(a != null, t?.opened, hosts.isNotEmpty(), true)
        return Check(name, if (!sure && grade == Grade.SUPPORTED) Grade.PARTLY else grade, (if (sure) "" else say("Your own choice: ${a?.name}. The launcher cannot confirm that it is $name. ", "Pilihan anda sendiri: ${a?.name}. Launcher tidak dapat mengesahkan ia $name. ")) + when {
            a == null && hosts.isEmpty() -> say("Not on this tablet, and there is no GBox or GSpace.", "Tiada dalam tablet, dan tiada GBox atau GSpace.")
            a == null -> say("No shortcut received yet. Whether it is inside ${hosts.joinToString { it.name }} cannot be seen from outside.", "Belum menerima shortcut. Sama ada ia di dalam ${hosts.joinToString { it.name }} tidak dapat dilihat dari luar.")
            t == null -> say("Found in $where, not opened from here yet.", "Dijumpai di $where, belum pernah dibuka dari sini.")
            t.opened == true -> say("Found in $where. Its window opened on ", "Dijumpai di $where. Tetingkapnya terbuka pada ") + day(t.time) + "."
            t.opened == false -> say("Found in $where, but opening failed: ", "Dijumpai di $where, tetapi gagal dibuka: ") + t.detail.ifEmpty { t.state }
            else -> say("Found in $where. Android accepted the start, but no window was seen.", "Dijumpai di $where. Android menerima arahan, tetapi tetingkapnya tidak kelihatan.")
        })
    }
    val music = apps.filter { it.real == YT_MUSIC }.minByOrNull { if (isShortcut(it.pkg)) 1 else 0 }
    val sessions = musicSessions(c)
    val loud = c.getSystemService(AudioManager::class.java).isMusicActive && sessions.orEmpty().none { it.playbackState?.state == android.media.session.PlaybackState.STATE_PLAYING }
    fun media(name: String, pkg: String): Check {
        val noted = hostNotes().any { it.packageName == pkg } && sessions.orEmpty().none { it.packageName == pkg }
        val parts = VirtualAppBridge.parts(c, pkg)
        val grade = if (noted && parts == null) Grade.PARTLY else gradeMedia(sessions != null, parts, loud)
        val missing = MEDIA_PARTS.filter { it !in parts.orEmpty() }
        return Check(name, grade, when {
            sessions == null -> say("Notification access is off, so nothing can be received.", "Akses notifikasi belum dibenarkan, jadi tiada apa yang diterima.")
            noted && parts == null -> say("Only its notification is shared: title, picture and its own buttons.", "Hanya notifikasinya dikongsi: tajuk, gambar dan butangnya sendiri.")
            parts == null && loud -> say("Sound is playing, but no app reports it to Android.", "Bunyi sedang dimainkan, tetapi tiada app melaporkannya kepada Android.")
            parts == null -> say("Play one song in it, then come back here.", "Mainkan satu lagu di dalamnya, kemudian kembali ke sini.")
            missing.isEmpty() -> say("Received: everything the music tab needs.", "Diterima: semua yang diperlukan tab Muzik.")
            else -> say("Received: ", "Diterima: ") + parts.joinToString { partWord(it) } + say(". Missing: ", ". Tiada: ") + missing.joinToString { partWord(it) } + "."
        })
    }
    return buildList {
        listOf(Place.GBOX, Place.GSPACE).forEach { p ->
            val h = hosts.find { it.place == p }
            add(Check(say("${p.label} on this tablet", "${p.label} dalam tablet ini"), if (h != null) Grade.SUPPORTED else Grade.NOT_SUPPORTED, if (h != null) say("Installed", "Dipasang") + (if (h.version.isEmpty()) "." else say(", version ", ", versi ") + h.version + ".") else say("Not installed.", "Belum dipasang.")))
        }
        add(Check(say("Finding Android apps", "Mengesan app Android"), if (native > 0) Grade.SUPPORTED else Grade.NOT_SUPPORTED, say("$native apps found.", "$native app dijumpai.")))
        add(Check(say("Finding apps in GBox and GSpace", "Mengesan app dalam GBox dan GSpace"), gradeFinding(hosts.isNotEmpty(), home, inside.size), when {
            hosts.isEmpty() -> say("GBox and GSpace are not installed.", "GBox dan GSpace belum dipasang.")
            !home -> say("CinematicOS is not the default launcher, so Android does not let it look.", "CinematicOS bukan launcher utama, jadi Android tidak membenarkannya melihat.")
            inside.isEmpty() -> say("No shortcut received yet.", "Belum menerima shortcut.")
            else -> say("${inside.size} received. Only apps with a shortcut can be seen; the rest stay hidden inside.", "${inside.size} diterima. Hanya app yang ada shortcut boleh dilihat; yang lain kekal tersembunyi di dalam.")
        }))
        hosts.forEach { h ->
            val done = VirtualAppBridge.trials(c, h.pkg)
            add(Check(say("Opening apps in ${h.name}", "Membuka app dalam ${h.name}"), if (done.isNotEmpty() && done.all { it.opened == null }) Grade.PARTLY else gradeStart(done.mapNotNull { it.opened }),
                if (done.isEmpty()) say("Not tried yet with this version.", "Belum dicuba dengan versi ini.") else done.sortedByDescending { it.time }.take(4).joinToString { t -> t.name + if (t.opened == true) " ✓" else if (t.opened == false) " ✗" else " ?" }))
        }
        add(app("YouTube Kids", kids))
        add(app("YouTube Music", music))
        hosts.forEach { h -> add(media(say("Song information from ${h.name}", "Maklumat lagu dari ${h.name}"), h.pkg)) }
        if (music != null && !isShortcut(music.pkg)) add(media(say("Song information from YouTube Music", "Maklumat lagu dari YouTube Music"), YT_MUSIC))
    }
}

/** Technical text for a bug report. Names of songs, videos and accounts are not in it. */
private fun report(c: Context, list: List<Check>, apps: List<App>): String = buildString {
    val v = runCatching { c.packageManager.getPackageInfo(c.packageName, 0).versionName }.getOrNull()
    appendLine("CinematicOS $v · ${Build.MANUFACTURER} ${Build.MODEL} · Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}) · ${Build.DISPLAY}")
    list.forEach { appendLine("[${it.grade}] ${it.name}: ${it.why}") }
    appendLine("home=${VirtualAppBridge.home} hosts=" + VirtualAppBridge.hosts.joinToString { "${it.pkg}/${it.version}" })
    apps.filter { isShortcut(it.pkg) }.forEach { appendLine("shortcut ${ownerOf(it.pkg)} id=${shortcutId(it.pkg)} name=${it.name} app=${it.inner.ifEmpty { "?" }}") }
    VirtualAppBridge.offers.forEach { appendLine("offer ${it.owner} id=${it.id} name=${it.name}") }
    musicSessions(c)?.forEach { m -> appendLine("session ${m.packageName}" + (runCatching { " tag=${m.tag}" }.getOrDefault("")) + " parts=${mediaParts(m).joinToString("+")}") } ?: appendLine("sessions: no access")
    hostNotes().forEach { n -> appendLine("note ${n.packageName} buttons=${n.notification.actions?.size ?: 0} token=${n.notification.extras.containsKey(android.app.Notification.EXTRA_MEDIA_SESSION)}") }
}

@Composable
fun ColumnScope.CompatPage(apps: List<App>, kids: App?, open: (App) -> Unit) {
    val context = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    // Only while this page is in view
    WhileVisible(Unit) { while (true) { delay(2500); tick++ } }
    val list = remember(apps, kids, tick, VirtualAppBridge.hosts, VirtualAppBridge.home, VirtualAppBridge.offers) { checks(context, apps, kids) }
    Small(say("\"Supported\" appears only after this tablet has really done it. After an update of the app, the line is tested again.", "\"Disokong\" hanya keluar selepas tablet ini benar-benar melakukannya. Selepas app itu dikemas kini, baris itu diuji semula."))
    list.forEach { r ->
        Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp), Arrangement.spacedBy(4.dp)) {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                Text(r.name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                Text(r.grade.word(), Modifier.background(r.grade.color(), CircleShape).padding(horizontal = 12.dp, vertical = 5.dp), color = Color.White, fontWeight = FontWeight.Bold, maxLines = 1, style = MaterialTheme.typography.labelMedium)
            }
            Text(r.why, color = MaterialTheme.colorScheme.onBackground.copy(alpha = .75f), style = MaterialTheme.typography.bodyMedium)
        }
    }
    Spacer(Modifier.height(8.dp))
    if (kids != null) PanelRow(say("Test YouTube Kids", "Uji YouTube Kids"), say("Opens the app. Come back here to see the result.", "Membuka app itu. Kembali ke sini untuk melihat keputusan."), "play", Color(0xFFE0A93A)) { open(kids) }
    if (musicSessions(context) == null) PanelRow(say("Allow notification access", "Benarkan akses notifikasi"), say("Needed for songs and their controls", "Diperlukan untuk lagu dan kawalannya"), "music", Color(0xFF2F8FD8)) { runCatching { context.startActivity(android.content.Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) } }
    PanelRow(say("Copy the report", "Salin laporan"), say("App names and versions, no songs or accounts", "Nama dan versi app, tanpa lagu atau akaun"), "clipboard", Color(0xFF4C9A4F)) {
        context.getSystemService(ClipboardManager::class.java).let { board ->
            val text = runCatching { report(context, list, apps) }.getOrElse { "CinematicOS: $it" }
            note(context, if (runCatching { board.setPrimaryClip(ClipData.newPlainText("CinematicOS", text)) }.isSuccess) say("Copied", "Sudah disalin") else say("Could not copy", "Tidak dapat menyalin"))
        }
    }
}
