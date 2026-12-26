package com.cinematic.os

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.media.AudioManager
import android.os.Build
import android.provider.Settings
import android.text.format.DateFormat
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.core.graphics.drawable.toBitmap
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
    listOf(Place.GBOX to GBOX, Place.GSPACE to GSPACE).forEach { (place, pkg) ->
        val h = hosts.find { it.place == place }
        PanelRow(place.label, if (h != null) say("Installed", "Dipasang") + (if (h.version.isEmpty()) "" else say(" · version ", " · versi ") + h.version) else say("Not installed. Opens AppGallery.", "Belum dipasang. Membuka AppGallery."), "icons", if (h != null) Color(0xFF3F8F5F) else Color(0xFF7A7F8A)) {
            if (h != null) VirtualAppBridge.open(context, h.pkg, h.name) else openStore(context, pkg)
        }
    }
    ShortcutHealth(apps)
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
                Text(sourceOf(a) + " · " + wayWord(VirtualAppBridge.ways[a.pkg]), color = MaterialTheme.colorScheme.onBackground.copy(alpha = .7f), style = MaterialTheme.typography.bodyMedium)
            }
            if (a.pkg in VirtualAppBridge.loose) TextButton({ hide(a) }) { Text(if (a.pkg in hidden) say("Show", "Tunjuk") else say("Hide", "Sorok")) }
            else TextButton({ if (!VirtualAppBridge.remove(context, a.pkg)) note(context, say("Only the default launcher can remove it", "Hanya launcher utama boleh membuangnya")) }) { Text(say("Remove", "Buang")) }
        }
    }
    OwnShortcut()
    val offers = VirtualAppBridge.offers
    if (offers.isNotEmpty()) {
        Title(say("Also shown by GBox or GSpace", "Turut ditunjukkan oleh GBox atau GSpace"))
        offers.forEach { o -> PanelRow(o.name, hosts.find { it.pkg == o.owner }?.name.orEmpty(), end = { TextButton({ VirtualAppBridge.add(context, o) }) { Text(say("Add", "Tambah")) } }) { VirtualAppBridge.add(context, o) } }
    }
    Spacer(Modifier.height(10.dp))
    PanelRow(say("Look again", "Cari semula"), say("The list also updates by itself", "Senarai juga dikemas kini sendiri"), "restore", Color(0xFF2F8FD8)) { refresh(); note(context, say("List read again", "Senarai dibaca semula")) }
    PanelRow(say("Compatibility test", "Ujian keserasian"), say("What works on this tablet", "Apa yang berfungsi pada tablet ini"), "system", Color(0xFF8B5CF6), click = tests)
}

/** The app that made the shortcut, by its own name. */
@Composable
private fun sourceOf(a: App): String { val c = LocalContext.current; return remember(a) { ownerName(c, a.pkg) } }
private fun ownerName(c: Context, key: String) = ownerOf(key).let { p -> VirtualAppBridge.hosts.find { it.pkg == p }?.name ?: runCatching { c.packageManager.getApplicationLabel(c.packageManager.getApplicationInfo(p, 0)).toString() }.getOrDefault(p) }
private fun wayWord(w: Way?) = when (w) {
    Way.PINNED -> say("Android shortcut", "shortcut Android"); Way.LEGACY -> say("older shortcut", "shortcut cara lama")
    Way.ENTRY -> say("second icon of the app", "ikon kedua app itu"); Way.MENU -> say("from its own menu", "daripada menunya sendiri"); null -> "Android"
}
private fun seenWord(s: VirtualAppBridge.Seen) = "${s.name} · " + DateFormat.format("d/M HH:mm", s.time) + if (s.way == "pin") "" else if (s.way == "old") say(" · older way", " · cara lama") else say(" · refused", " · ditolak")

/** Where a shortcut can get stuck, in the order it travels. Every line is read from the tablet. */
@Composable
private fun ColumnScope.ShortcutHealth(apps: List<App>) {
    val context = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    WhileVisible(Unit) { while (true) { tick++; delay(1500) } }
    val home = remember(tick) { VirtualAppBridge.homeApp(context) }
    val self = remember(tick) { VirtualAppBridge.selfResult(context) }
    val last = remember(tick, apps) { VirtualAppBridge.lastSeen(context) }
    Title(say("If a shortcut does not appear", "Kalau shortcut tak keluar"))
    PanelRow(say("1. Default launcher", "1. Launcher utama"), if (VirtualAppBridge.home) say("CinematicOS. Correct.", "CinematicOS. Betul.") else home.ifEmpty { say("none chosen", "belum dipilih") } + say(". Shortcuts go there, not here.", ". Shortcut pergi ke situ, bukan ke sini."), "home", if (VirtualAppBridge.home) Color(0xFF3F8F5F) else Color(0xFFC0392B)) { openHomeSetting(context) }
    PanelRow(say("2. Test the way", "2. Uji laluan shortcut"), when (self) {
        true -> say("Passed. Requests reach CinematicOS.", "Lulus. Permintaan sampai ke CinematicOS.")
        false -> say("Failed. This system does not hand shortcut requests to CinematicOS.", "Gagal. Sistem ini tidak menyerahkan permintaan shortcut kepada CinematicOS.")
        null -> say("Press to send a test request", "Tekan untuk menghantar permintaan ujian")
    }, "system", when (self) { true -> Color(0xFF3F8F5F); false -> Color(0xFFC0392B); null -> Color(0xFF8B5CF6) }) {
        if (!VirtualAppBridge.selfTest(context)) note(context, say("Android refused the test request", "Android menolak permintaan ujian"))
    }
    VirtualAppBridge.hosts.forEach { h ->
        PanelRow(say("3. Permission of ", "3. Izin ") + h.name, say("In its app settings: Permissions, all permissions, \"Create home screen shortcuts\" on", "Dalam tetapan app itu: Permissions, semua izin, hidupkan \"Create home screen shortcuts\""), "icons", Color(0xFF2F8FD8)) {
            runCatching { context.startActivity(android.content.Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:${h.pkg}"))) }
        }
    }
    Small(say("Last request received: ", "Permintaan terakhir diterima: ") + (last?.let(::seenWord) ?: say("none", "tiada")))
    Small(say("Shortcuts already on Huawei's home screen stay there; Android shows them to no other launcher. Remove them there and make them again.", "Shortcut yang sudah ada di skrin utama Huawei kekal di situ; Android tidak menunjukkannya kepada launcher lain. Buang di situ dan buat semula."))
}

/** Apps that offer shortcuts of their own, such as Shortcut Maker. The person picks inside that app. */
@Composable
private fun ColumnScope.OwnShortcut() {
    val context = LocalContext.current
    var open by remember { mutableStateOf(false) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val data = r.data
        if (data != null) note(context, when (takeShortcut(context, data)) { null -> say("This app gave no usable shortcut", "App itu tidak memberi shortcut yang boleh digunakan"); else -> say("Added", "Sudah ditambah") })
    }
    PanelRow(say("Add a shortcut yourself", "Tambah shortcut sendiri"), say("From an app that can make them", "Daripada app yang boleh membuatnya"), "icons", Color(0xFFB7791F)) { open = !open }
    if (open) {
        val pm = context.packageManager
        val makers = remember { pm.queryIntentActivities(android.content.Intent(android.content.Intent.ACTION_CREATE_SHORTCUT), 0).filter { it.activityInfo.exported && it.activityInfo.packageName != context.packageName }.sortedBy { it.loadLabel(pm).toString().lowercase() } }
        if (makers.isEmpty()) Small(say("No app on this tablet offers this. Shortcut Maker does, for example.", "Tiada app dalam tablet ini menawarkannya. Shortcut Maker, contohnya, boleh."))
        makers.forEach { m -> PanelRow(remember(m) { m.loadLabel(pm).toString() }, remember(m) { m.activityInfo.applicationInfo.loadLabel(pm).toString() }) {
            runCatching { pick.launch(android.content.Intent(android.content.Intent.ACTION_CREATE_SHORTCUT).setClassName(m.activityInfo.packageName, m.activityInfo.name)) }.onFailure { note(context, say("This app did not open", "App itu tidak dapat dibuka")) }
        } }
    }
}
/** The answer of a shortcut picker: Android's own request, or the older extras. Returns its name, or null. */
private fun takeShortcut(c: Context, data: android.content.Intent): String? {
    val l = c.getSystemService(android.content.pm.LauncherApps::class.java)
    val request = runCatching { l.getPinItemRequest(data) }.getOrNull()
    val info = request?.shortcutInfo
    if (request != null && info != null) {
        val name = (info.shortLabel ?: info.longLabel ?: info.id).toString()
        val icon = runCatching { l.getShortcutIconDrawable(info, 480)?.toBitmap(288, 288) }.getOrNull()
        if (!runCatching { request.accept() }.getOrDefault(false)) return null
        VirtualAppBridge.accepted(c, info, name, icon); return name
    }
    val old = VirtualAppBridge.readOld(c, data).first ?: return null
    VirtualAppBridge.addOld(c, old); return old.name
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
        val self = VirtualAppBridge.selfResult(c); val last = VirtualAppBridge.lastSeen(c)
        add(Check(say("Shortcut requests reach CinematicOS", "Permintaan shortcut sampai ke CinematicOS"), gradeWay(home, self, last != null && home), when {
            !home -> say("Not the default launcher. Shortcuts go to ", "Bukan launcher utama. Shortcut pergi ke ") + VirtualAppBridge.homeApp(c).ifEmpty { "Android" } + "."
            last != null -> say("Last one: ", "Yang terakhir: ") + seenWord(last) + "."
            self == true -> say("The test request arrived. None from another app yet.", "Permintaan ujian sampai. Belum ada daripada app lain.")
            self == false -> say("The test request did not arrive. This system keeps them for its own launcher.", "Permintaan ujian tidak sampai. Sistem ini menyimpannya untuk launchernya sendiri.")
            else -> say("Not tried. Use \"Test the way\" on the page before.", "Belum dicuba. Guna \"Uji laluan shortcut\" di halaman sebelum ini.")
        }))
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
    appendLine("home app=${VirtualAppBridge.homeApp(c).ifEmpty { "-" }} self test=${VirtualAppBridge.selfResult(c)} last request=" + (VirtualAppBridge.lastSeen(c)?.let { "${it.way} ${it.owner} ${DateFormat.format("d/M HH:mm", it.time)}" } ?: "-"))
    apps.filter { isShortcut(it.pkg) }.forEach { val t = VirtualAppBridge.trial(c, it.pkg); appendLine("shortcut ${ownerOf(it.pkg)} way=${VirtualAppBridge.ways[it.pkg]} id=${shortcutId(it.pkg).filter { ch -> ch >= ' ' }} name=${it.name} app=${it.inner.ifEmpty { "?" }} target=${VirtualAppBridge.targetReady(c, it.pkg)} start=${t?.state ?: "-"} opened=${t?.opened ?: "-"} ${t?.detail.orEmpty()}") }
    // Public facts from the containers' own manifests: which screens other apps may open at all
    VirtualAppBridge.hosts.forEach { h -> runCatching {
        val p = c.packageManager.getPackageInfo(h.pkg, android.content.pm.PackageManager.GET_ACTIVITIES or android.content.pm.PackageManager.GET_PERMISSIONS)
        appendLine("${h.pkg} target=${p.applicationInfo?.targetSdkVersion} shortcut permission=" + p.requestedPermissions.orEmpty().filter { "SHORTCUT" in it.uppercase() }.joinToString { it.substringAfterLast('.') }.ifEmpty { "-" })
        appendLine("  open screens: " + p.activities.orEmpty().filter { it.exported }.take(40).joinToString { it.name.removePrefix(h.pkg) })
    } }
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
    // Each shortcut on its own: where it is from, whether its target is there, and what happened when it was opened
    val inside = apps.filter { isShortcut(it.pkg) }
    if (inside.isNotEmpty()) {
        Title(say("Each shortcut", "Setiap shortcut"))
        Small(say("Press one to test it, then come back here.", "Tekan satu untuk mengujinya, kemudian kembali ke sini."))
        inside.forEach { a ->
            val t = remember(a, tick) { VirtualAppBridge.trial(context, a.pkg) }
            val ready = remember(a, tick) { VirtualAppBridge.targetReady(context, a.pkg) }
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).clickable { open(a) }.padding(horizontal = 14.dp, vertical = 8.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                Image(a.icon, null, Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)))
                Column(Modifier.weight(1f)) {
                    Text(a.name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
                    Text(say("Source: ", "Sumber: ") + sourceOf(a) + " (" + wayWord(VirtualAppBridge.ways[a.pkg]) + ") · " + when (ready) { true -> say("target there", "sasaran ada"); false -> say("target missing", "sasaran tiada"); null -> say("target cannot be checked", "sasaran tak dapat disemak") },
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = .75f), style = MaterialTheme.typography.bodyMedium)
                }
                val g = when (t?.opened) { true -> Grade.SUPPORTED; false -> Grade.NOT_SUPPORTED; null -> if (t == null) Grade.NOT_TESTED else Grade.PARTLY }
                Text(when (g) { Grade.SUPPORTED -> say("Opened", "Terbuka"); Grade.NOT_SUPPORTED -> say("Failed", "Gagal"); Grade.PARTLY -> say("Not seen", "Tak kelihatan"); else -> g.word() }, Modifier.background(g.color(), CircleShape).padding(horizontal = 12.dp, vertical = 5.dp), color = Color.White, fontWeight = FontWeight.Bold, maxLines = 1, style = MaterialTheme.typography.labelMedium)
            }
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
