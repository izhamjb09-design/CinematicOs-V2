package com.cinematic.os

import android.app.KeyguardManager
import android.app.Notification
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.provider.Settings
import android.service.notification.StatusBarNotification
import android.text.format.DateFormat
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Date
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val SOFT = Color.White.copy(alpha = .72f)
private fun go(c: Context, i: Intent, other: Intent? = null) {
    if (runCatching { c.startActivity(i) }.isFailure && (other == null || runCatching { c.startActivity(other) }.isFailure)) Toast.makeText(c, say("Not available on this device", "Tidak tersedia pada peranti ini"), Toast.LENGTH_SHORT).show()
}
fun appNoteSettings(pkg: String) = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, pkg)
/** Android keeps a list of past notifications of its own from Android 11 on. Null where it has none. */
fun androidHistory(c: Context): Intent? = Intent("android.settings.NOTIFICATION_HISTORY").takeIf { it.resolveActivity(c.packageManager) != null }

/**
 * Left half of the split panels: clock, battery, the playing song and every notification Android shares with the launcher.
 * Nothing is stored: cleared messages stay in memory only, and only when the history is on.
 */
@Composable
fun NotificationShade(layout: CcLayout, screen: ImageBitmap?, save: (SysConfig) -> Unit, controls: () -> Unit, settings: (String) -> Unit, close: () -> Unit) {
    val context = LocalContext.current
    val sys = LocalSys.current
    val moves = LocalMoves.current
    var past by remember { mutableStateOf(false) }
    BackHandler { if (past) past = false else close() }
    PanelSheet(Side.LEFT, layout, screen, close, close) { glass ->
        val u = glass.unit
        val wide = if (maxWidth < 600.dp) maxWidth - 32.dp else if (maxHeight > maxWidth) maxWidth * .62f else (maxWidth * .4f).coerceIn(400.dp, 560.dp)
        val quiet = remember { MutableInteractionSource() }
        CompositionLocalProvider(LocalContentColor provides Color.White) {
        Column(Modifier.width(wide).heightIn(max = maxHeight - 32.dp - LocalPanelFoot.current).clickable(quiet, null) {}, Arrangement.spacedBy(14.dp)) {
            ShadeClock(u, controls) { settings("alerts") }
            if (sys.shadeMedia) ShadeMedia(u)
            val connected = MediaListener.service != null
            Column(Modifier.fillMaxWidth().glassPane(u * .5f).padding(14.dp), Arrangement.spacedBy(10.dp)) {
                if (!connected) {
                    Text(say("Notifications need your permission", "Notifikasi perlukan izin anda"), fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleMedium)
                    Text(say("Allow notification access for Cinematic OS so they can be shown here. They stay on this tablet.", "Benarkan akses notifikasi untuk Cinematic OS supaya ia boleh dipaparkan di sini. Ia kekal dalam tablet ini."), color = SOFT)
                    Button({ go(context, Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }) { Text(tr("Allow access")) }
                } else ShadeList(sys, past, { past = it }, save, settings, close)
            }
        } }
    }
}

/** The notifications beside the controls, in one screen. */
@Composable
fun ShadeSide(u: androidx.compose.ui.unit.Dp, high: androidx.compose.ui.unit.Dp, save: (SysConfig) -> Unit, settings: (String) -> Unit, close: () -> Unit) { val sys = LocalSys.current; var past by remember { mutableStateOf(false) }; val context = LocalContext.current
    BackHandler(past) { past = false }
    Column(Modifier.fillMaxWidth().heightIn(max = high), Arrangement.spacedBy(14.dp)) { ShadeClock(u, null) { settings("alerts") }
        Column(Modifier.fillMaxWidth().glassPane(u * .5f).padding(14.dp), Arrangement.spacedBy(10.dp)) {
            if (MediaListener.service == null) { Text(say("Notifications need your permission", "Notifikasi perlukan izin anda"), fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleMedium); Button({ go(context, Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }) { Text(tr("Allow access")) } }
            else ShadeList(sys, past, { past = it }, save, settings, close) } } }

@Composable
private fun ShadeClock(u: androidx.compose.ui.unit.Dp, controls: (() -> Unit)?, settings: () -> Unit) {
    val context = LocalContext.current
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    // Wakes up once a minute, exactly when the clock changes
    WhileVisible(Unit) { while (true) { now = System.currentTimeMillis(); delay(60_000 - now % 60_000 + 20) } }
    val battery = remember(now) { battery(context) }
    Row(Modifier.fillMaxWidth().glassPane(u * .5f).padding(horizontal = 22.dp, vertical = 14.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(DateFormat.getTimeFormat(context).format(Date(now)), fontSize = 54.sp, lineHeight = 58.sp, fontWeight = FontWeight.Light, maxLines = 1)
            Text(java.text.SimpleDateFormat("EEEE, d MMMM", if (malay) java.util.Locale("ms") else java.util.Locale.ENGLISH).format(Date(now)), color = SOFT, style = MaterialTheme.typography.titleMedium, maxLines = 1)
            battery.percent?.let { p -> Row(Modifier.padding(top = 4.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
                BatteryMark(p, battery.charging == true)
                Text("$p%" + if (battery.charging == true) say(" · charging", " · mengecas") else "", style = MaterialTheme.typography.labelLarge)
            } }
        }
        RoundKey("settings", say("Notification settings", "Tetapan notifikasi"), settings)
        if (controls != null) RoundKey("sliders", tr("Control Center"), controls)
    }
}
@Composable
private fun RoundKey(icon: String, name: String, click: () -> Unit) = Box(Modifier.size(46.dp).clip(CircleShape).background(Color.White.copy(alpha = .13f)).clickable(onClick = click).semantics { contentDescription = name }, Alignment.Center) { LineIcon(icon, Color.White, 20.dp) }
@Composable
private fun BatteryMark(percent: Int, charging: Boolean) = Canvas(Modifier.size(28.dp, 14.dp)) {
    val r = androidx.compose.ui.geometry.CornerRadius(4.dp.toPx()); val w = size.width - 3.dp.toPx()
    drawRoundRect(Color.White.copy(alpha = .7f), size = androidx.compose.ui.geometry.Size(w, size.height), cornerRadius = r, style = androidx.compose.ui.graphics.drawscope.Stroke(1.4.dp.toPx()))
    val e = 2.6.dp.toPx()
    drawRoundRect(if (charging) Color(0xFF5FCB8A) else if (percent <= 20) Color(0xFFE8776B) else Color.White, androidx.compose.ui.geometry.Offset(e, e), androidx.compose.ui.geometry.Size((w - 2 * e) * percent / 100f, size.height - 2 * e), androidx.compose.ui.geometry.CornerRadius(2.dp.toPx()))
    drawRoundRect(Color.White.copy(alpha = .7f), androidx.compose.ui.geometry.Offset(w + 1.dp.toPx(), size.height * .3f), androidx.compose.ui.geometry.Size(2.dp.toPx(), size.height * .4f), r)
}

/** The playing song. Only there while an app really shares one. */
@Composable
private fun ShadeMedia(u: androidx.compose.ui.unit.Dp) {
    var tick by remember { mutableIntStateOf(0) }
    val perf = LocalPerf.current
    WhileVisible(Unit) { while (true) { delay(1000L * perf.updateFactor); tick++ } }
    tick
    val now = rememberPlaying()
    if (!now.any || now.title == null) return
    val context = LocalContext.current
    val keys = now.player?.transportControls
    Row(Modifier.fillMaxWidth().glassPane(u * .5f).padding(14.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
        Box(Modifier.size(62.dp).clip(RoundedCornerShape(15.dp)).background(Color.White.copy(alpha = .14f)), Alignment.Center) {
            if (now.art != null) Image(remember(now.art) { now.art.asImageBitmap() }, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) else GlassIcon("music", 26.dp)
        }
        Column(Modifier.weight(1f), Arrangement.spacedBy(3.dp)) {
            Text(now.title, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
            if (!now.artist.isNullOrEmpty()) Text(now.artist, color = SOFT, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
            if (now.length > 0) Box(Modifier.padding(top = 5.dp).fillMaxWidth().height(4.dp).clip(CircleShape).background(Color.White.copy(alpha = .22f))) { Box(Modifier.fillMaxHeight().fillMaxWidth(now.part).background(Color.White)) }
        }
        if (keys != null) listOf(Triple("prev", say("Previous", "Sebelum"), { keys.skipToPrevious() }), Triple(if (now.running) "pause" else "play", if (now.running) say("Pause", "Jeda") else say("Play", "Main"), { if (now.running) MusicWake.pause(now.player) else MusicWake.play(context, now.player, null) }),
            Triple("next", say("Next", "Seterusnya"), { keys.skipToNext() })).forEach { (icon, name, click) ->
            Box(Modifier.size(42.dp).clip(CircleShape).clickable { click(); tick++ }.semantics { contentDescription = name }, Alignment.Center) { GlassIcon(icon, 21.dp) }
        } else now.said?.let { Box(Modifier.width(150.dp)) { NoteKeys(it, 21.dp) } }
    }
}

@Composable
private fun ShadeList(sys: SysConfig, past: Boolean, showPast: (Boolean) -> Unit, save: (SysConfig) -> Unit, settings: (String) -> Unit, close: () -> Unit) {
    val context = LocalContext.current
    val moves = LocalMoves.current
    val locked = remember { runCatching { context.getSystemService(KeyguardManager::class.java).isDeviceLocked }.getOrDefault(false) }
    var filter by remember { mutableStateOf("all") }
    val all = MediaListener.active.filter { it.packageName !in sys.muted }
    val list = all.filter { n -> filter == "all" || senderOf(context, n).system == (filter == "system") }
    val groups = remember(list, sys.group) { grouped(list, sys.group, { it.packageName }, { it.key }, { it.postTime }) }
    val open = remember { mutableStateMapOf<String, Boolean>() }
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        Text(if (past) say("Cleared earlier", "Yang sudah dibuang") else tr("Notifications"), Modifier.weight(1f), fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleMedium)
        if (!past && all.any { it.isClearable }) Pill(tr("Clear all"), false) { MediaListener.service?.cancelAllNotifications() }
        Pill(if (past) say("Back", "Kembali") else say("History", "Sejarah"), past) { showPast(!past) }
    }
    if (past) return PastList(sys, settings)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf("all" to tr("All"), "apps" to tr("Apps"), "system" to say("System", "Sistem")).forEach { (key, name) -> Pill(name, filter == key) { filter = key } } }
    if (list.isEmpty()) Text(tr("No notifications."), Modifier.padding(vertical = 10.dp), color = SOFT)
    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        groups.forEach { (id, items) ->
            val whole = items.size == 1 || open["g$id"] == true
            if (items.size > 1) item(key = "g$id") {
                val from = senderOf(context, items.first())
                Row((if (moves.travels) Modifier.animateItem() else Modifier).fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable { open["g$id"] = !whole }.padding(horizontal = 6.dp, vertical = 4.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                    from.icon?.let { Image(it, null, Modifier.size(26.dp).clip(RoundedCornerShape(7.dp))) }
                    Text(from.name, Modifier.weight(1f), fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(if (whole) say("Fold", "Lipat") else say("${items.size} messages", "${items.size} mesej"), color = SOFT, style = MaterialTheme.typography.labelLarge)
                    if (items.any { it.isClearable }) SmallKey("close", say("Clear this group", "Buang kumpulan ini")) { items.filter { it.isClearable }.forEach { MediaListener.service?.cancelNotification(it.key) } }
                }
            }
            items(if (whole) items else items.take(1), key = { it.key }) { n ->
                NoteItem(n, sys, locked, open[n.key] == true, if (moves.travels) Modifier.animateItem() else Modifier, { open[n.key] = open[n.key] != true }, { save(sys.copy(muted = sys.muted + n.packageName)) }, close)
            }
        }
    }
}

@Composable
private fun Pill(text: String, on: Boolean, click: () -> Unit) = Box(Modifier.clip(CircleShape).background(if (on) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = .13f)).clickable(onClick = click).padding(horizontal = 14.dp, vertical = 8.dp)) {
    Text(text, color = if (on) MaterialTheme.colorScheme.onPrimary else Color.White, maxLines = 1, style = MaterialTheme.typography.labelLarge)
}
@Composable
private fun SmallKey(icon: String, name: String, turn: Float = 0f, click: () -> Unit) = Box(Modifier.size(34.dp).clip(CircleShape).clickable(onClick = click).semantics { contentDescription = name }, Alignment.Center) { Box(Modifier.rotate(turn)) { LineIcon(icon, Color.White, 16.dp) } }

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
private fun NoteItem(n: StatusBarNotification, sys: SysConfig, locked: Boolean, open: Boolean, modifier: Modifier, toggle: () -> Unit, mute: () -> Unit, close: () -> Unit) {
    val context = LocalContext.current
    val moves = LocalMoves.current
    val from = senderOf(context, n)
    val x = n.notification.extras
    val hidden = textHidden(sys.hide, n.notification.visibility, locked) && (locked || !open)
    val title = x.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
    val text = (x.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: x.getCharSequence(Notification.EXTRA_TEXT) ?: x.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)?.joinToString("\n"))?.toString().orEmpty()
    val picture = remember(n.key, n.postTime, open) { if (open) @Suppress("DEPRECATION") runCatching { x.getParcelable<Bitmap>(Notification.EXTRA_PICTURE)?.asImageBitmap() }.getOrNull() else null }
    val shift = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val arrow by animateFloatAsState(if (open) 180f else 0f, moves.quick(), label = "arrow")
    var menu by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(Radius.medium)
    Box(modifier) {
        Column(Modifier.graphicsLayer { translationX = shift.value; alpha = (1f - abs(shift.value) / (size.width * .7f)).coerceIn(0f, 1f) }.fillMaxWidth().clip(shape).background(Color.White.copy(alpha = .1f)).border(1.dp, Color.White.copy(alpha = .07f), shape)
            .combinedClickable(onLongClick = { menu = true }) { if (hidden) toggle() else if (openNotification(context, n)) close() }
            .pointerInput(n.key, n.isClearable) {
                if (n.isClearable) detectHorizontalDragGestures(onDragEnd = {
                    if (abs(shift.value) > size.width * .32f) { MediaListener.service?.cancelNotification(n.key); scope.launch { delay(900); shift.snapTo(0f) } } else scope.launch { shift.animateTo(0f, moves.quick()) }
                }, onDragCancel = { scope.launch { shift.animateTo(0f, moves.quick()) } }) { c, d -> c.consume(); scope.launch { shift.snapTo(shift.value + d) } }
            }.then(if (moves.travels) Modifier.animateContentSize(moves.quick()) else Modifier).padding(12.dp), Arrangement.spacedBy(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                from.icon?.let { Image(it, null, Modifier.size(38.dp).clip(RoundedCornerShape(10.dp))) }
                Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
                    Text(from.name + " · " + ago(n.postTime), color = SOFT, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelMedium)
                    if (hidden) Text(say("Text hidden", "Kandungan disorok") + if (locked) "" else say(" · press to show", " · ketik untuk lihat"), style = MaterialTheme.typography.bodyMedium)
                    else {
                        if (title.isNotEmpty()) Text(title, fontWeight = FontWeight.SemiBold, maxLines = if (open) 3 else 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge)
                        if (text.isNotEmpty()) Text(text, maxLines = if (open) 14 else 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                    }
                }
                if (!hidden) SmallKey("hide", if (open) say("Show less", "Tutup kandungan") else say("Show more", "Buka kandungan"), arrow, toggle)
                if (n.isClearable) SmallKey("close", tr("Remove")) { MediaListener.service?.cancelNotification(n.key) }
            }
            if (open && !hidden) {
                picture?.let { Image(it, null, Modifier.fillMaxWidth().heightIn(max = 200.dp).clip(RoundedCornerShape(14.dp)), contentScale = ContentScale.Crop) }
                // Buttons that ask for typed text open the app instead
                val keys = n.notification.actions.orEmpty().filter { it.actionIntent != null && !it.title.isNullOrBlank() }.take(3)
                if (keys.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    keys.forEach { a -> Pill(a.title.toString(), false) { if (a.remoteInputs.isNullOrEmpty()) runCatching { a.actionIntent.send() } else if (openNotification(context, n)) close() } }
                }
            }
        }
        DropdownMenu(menu, { menu = false }) {
            DropdownMenuItem({ Text(say("Hide this app from the panel", "Sorok app ini dari panel")) }, { menu = false; mute() })
            DropdownMenuItem({ Text(say("Its Android notification settings", "Tetapan notifikasi Android app ini")) }, { menu = false; go(context, appNoteSettings(n.packageName)); close() })
        }
    }
}

@Composable
fun ColumnScope.PastPage(sys: SysConfig) {
    val context = LocalContext.current
    val list = MediaListener.past.filter { it.pkg !in sys.muted }
    if (!sys.past) Text(say("The history is off. It can be switched on under Notifications.", "Sejarah dimatikan. Ia boleh dihidupkan di bawah Notifikasi."), Modifier.padding(14.dp))
    else if (list.isEmpty()) Text(say("Nothing yet. Cleared messages appear here until the tablet restarts.", "Belum ada. Mesej yang dibuang akan keluar di sini sehingga tablet dimulakan semula."), Modifier.padding(14.dp))
    androidHistory(context)?.let { i -> PanelRow(say("Android's own history", "Sejarah Android sendiri"), "", "restore", Color(0xFF2F8FD8)) { go(context, i) } }
    list.forEach { p -> PanelRow(p.from.name + " · " + ago(p.time), if (sys.hide == 2) say("Text hidden", "Kandungan disorok") else listOf(p.title, p.text).filter { it.isNotEmpty() }.joinToString(" · "), end = {}) {} }
}

/** Messages that went away since the launcher started listening. */
@Composable
fun PastList(sys: SysConfig, settings: (String) -> Unit) {
    val context = LocalContext.current
    val list = MediaListener.past.filter { it.pkg !in sys.muted }
    if (!sys.past) { Text(say("The history is off.", "Sejarah dimatikan."), color = SOFT); Pill(tr("Settings"), false) { settings("alerts") }; return }
    if (list.isEmpty()) Text(say("Nothing yet. Cleared messages appear here until the tablet restarts.", "Belum ada. Mesej yang dibuang akan keluar di sini sehingga tablet dimulakan semula."), color = SOFT)
    androidHistory(context)?.let { i -> Pill(say("Android's own history", "Sejarah Android sendiri"), false) { go(context, i) } }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        items(list) { p ->
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color.White.copy(alpha = .07f)).padding(10.dp), Arrangement.spacedBy(10.dp)) {
                p.from.icon?.let { Image(it, null, Modifier.size(28.dp).clip(RoundedCornerShape(8.dp))) }
                Column(Modifier.weight(1f)) {
                    Text(p.from.name + " · " + ago(p.time), color = SOFT, maxLines = 1, style = MaterialTheme.typography.labelMedium)
                    if (sys.hide == 2) Text(say("Text hidden", "Kandungan disorok"), style = MaterialTheme.typography.bodyMedium)
                    else Text(listOf(p.title, p.text).filter { it.isNotEmpty() }.joinToString(" · "), maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}
