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
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.layout.layout
import androidx.compose.ui.input.nestedscroll.nestedScroll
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
/** Round in Nothing OS, as the launcher has them everywhere else. */
private fun noteShape(r: androidx.compose.ui.unit.Dp) = if (CinematicThemeEngine.now == Skin.NOTHING) CircleShape else RoundedCornerShape(r)
private fun go(c: Context, i: Intent, other: Intent? = null) {
    if (runCatching { c.startActivity(i) }.isFailure && (other == null || runCatching { c.startActivity(other) }.isFailure)) Toast.makeText(c, say("Not available on this device", "Tidak tersedia pada peranti ini"), Toast.LENGTH_SHORT).show()
}
fun appNoteSettings(pkg: String) = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, pkg)
/** Android keeps a list of past notifications of its own from Android 11 on. Null where it has none. */
fun androidHistory(c: Context): Intent? = Intent("android.settings.NOTIFICATION_HISTORY").takeIf { it.resolveActivity(c.packageManager) != null }

/** Everything an app put into this message, in the order it is read. Android's Notification API gives no more than this. */
fun wholeText(n: Notification): String { val x = n.extras; val parts = ArrayList<String>()
    fun add(v: CharSequence?) { val s = v?.toString()?.trim().orEmpty(); if (s.isNotEmpty() && parts.none { it.contains(s) }) { parts.removeAll { s.contains(it) }; parts += s } }
    @Suppress("DEPRECATION") val talk = runCatching { Notification.MessagingStyle.Message.getMessagesFromBundleArray(x.getParcelableArray(Notification.EXTRA_MESSAGES)) }.getOrNull().orEmpty()
    if (talk.isNotEmpty()) return talk.joinToString("\n\n") { m -> listOfNotNull(m.senderPerson?.name?.toString(), m.text?.toString()).joinToString(": ") }
    add(x.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: x.getCharSequence(Notification.EXTRA_TEXT)); x.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)?.let { add(it.joinToString("\n")) }; add(x.getCharSequence(Notification.EXTRA_SUMMARY_TEXT)); add(x.getCharSequence(Notification.EXTRA_SUB_TEXT))
    return parts.joinToString("\n\n") }

/**
 * Notifications from the left. Compact: the time, the date and the newest messages. Pulled further: more room, everything can be cleared, and the history.
 * Nothing is stored: cleared messages stay in memory only, and only when the history is on.
 */
@Composable
fun NotificationShade(ctl: Sheet, soft: ImageBitmap?, layout: CcLayout, screen: ImageBitmap?, save: (SysConfig) -> Unit, settings: (String) -> Unit, close: () -> Unit) {
    val context = LocalContext.current
    val sys = LocalSys.current
    var past by remember { mutableStateOf(false) }
    var reading by remember { mutableStateOf<StatusBarNotification?>(null) }
    fun back() { if (reading != null) reading = null else if (past) past = false else close() }
    BackHandler(ctl.goal > 0) { back() }; val one = LocalLook.current.skin == Skin.ONEUI
    PanelSheet(ctl, layout, screen, soft, { back() }) { glass ->
        val u = glass.unit; val room = maxHeight; val far = maxWidth
        val scroll = androidx.compose.ui.platform.LocalDensity.current.density.let { d -> remember(d) { SheetScroll(ctl, d) } }
        val quiet = remember { MutableInteractionSource() }
        CompositionLocalProvider(LocalContentColor provides Color.White, LocalPanelCards provides one) {
            Column(if (one) { val w = minOf(440.dp, far); val spot = remember { val a = EdgeRule.at / EdgeRule.split; if (a < .34f) 0f else if (a < .78f) .5f else .86f }; Modifier.padding(start = (far - w) * spot).width(w).heightIn(max = room).graphicsLayer { alpha = (ctl.open * 2.4f).coerceAtMost(1f); val z = .9f + .1f * ctl.open.coerceAtMost(1f); scaleX = z; scaleY = z; transformOrigin = androidx.compose.ui.graphics.TransformOrigin(.5f, 0f) }.onePanel().clickable(quiet, null) {}.pullsSheet(ctl).nestedScroll(scroll).padding(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 12.dp) } else Modifier.layout { m, c -> val q = ctl.grown; val w = (404.dp + (minOf(640.dp, far) - 404.dp) * q).coerceAtMost(far).roundToPx(); val h = (room * (.66f + .34f * q)).roundToPx(); val b = m.measure(c.copy(minWidth = w, maxWidth = w, minHeight = 0, maxHeight = h)); layout(b.width, b.height) { b.place(0, 0) } }
                .graphicsLayer { alpha = (ctl.open * 3f).coerceAtMost(1f) }.clickable(quiet, null) {}.pullsSheet(ctl).nestedScroll(scroll), Arrangement.spacedBy(12.dp)) {
                val connected = MediaListener.service != null; val time = rememberTime()
                Row(Modifier.falls(ctl, 0).fillMaxWidth().padding(horizontal = 8.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) { SheetText("%02d:%02d".format(time.hour, time.minute), if (one) 36f else 60f, weight = FontWeight.Light); SheetText(time.format(java.time.format.DateTimeFormatter.ofPattern("EEEE, d MMMM", if (malay) java.util.Locale("ms", "MY") else java.util.Locale.ENGLISH)), 16f, color = SHEET_SOFT) }
                    if (one) { SheetRound("restore", say("History", "Sejarah"), past) { past = !past }; SheetRound("settings", say("Notification settings", "Tetapan notifikasi")) { settings("alerts") } }
                    else WhenGrown(ctl) {
                        val clear = @Composable { if (!past && connected && MediaListener.active.any { it.isClearable && it.packageName !in sys.muted && it.key !in Cleared.keys }) SheetPill(tr("Clear all")) { Cleared.clear(MediaListener.active.filter { it.isClearable && it.packageName !in sys.muted }.map { it.key }) } }
                        val rounds = @Composable { SheetRound("restore", say("History", "Sejarah"), past) { past = !past }; SheetRound("settings", say("Notification settings", "Tetapan notifikasi")) { settings("alerts") } }
                        // On a phone held upright the clock needs the room
                        if (far < 480.dp) Column(verticalArrangement = Arrangement.spacedBy(8.dp), horizontalAlignment = Alignment.End) { Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { rounds() }; clear() } else { clear(); rounds() }
                    }
                }
                if (sys.shadeMedia) Box(Modifier.falls(ctl, 1)) { ShadeMedia(u) }
                if (!connected) Column(Modifier.fillMaxWidth().glassPane(28.dp).padding(18.dp), Arrangement.spacedBy(10.dp)) {
                    Text(say("Notifications need your permission", "Notifikasi perlukan izin anda"), fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleMedium)
                    Text(say("Allow notification access for Cinematic OS so they can be shown here. They stay on this tablet.", "Benarkan akses notifikasi untuk Cinematic OS supaya ia boleh dipaparkan di sini. Ia kekal dalam tablet ini."), color = SOFT)
                    SheetPill(tr("Allow access")) { go(context, Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
                } else ShadeList(ctl, sys, past, save, { reading = it }, settings, close)
                if (one) { if (!past && connected && MediaListener.active.any { it.isClearable && it.packageName !in sys.muted && it.key !in Cleared.keys }) Row(Modifier.fillMaxWidth(), Arrangement.Center) { SheetPill(say("Clear", "Kosongkan")) { Cleared.clear(MediaListener.active.filter { it.isClearable && it.packageName !in sys.muted }.map { it.key }) } } }
                else SheetGrip(ctl, Modifier.height(26.dp))
            }
            ReadWhole(reading, { reading = null }) { n -> reading = null; if (openNotification(context, n)) close() }
        }
    }
}

/** The cards fall into place one after another, and go up again in turn. It follows the finger, because it reads how far the panel is pulled. */
private fun Modifier.falls(ctl: Sheet, turn: Int) = graphicsLayer { val i = turn.coerceAtMost(7); val p = ((ctl.open * 1.7f) - i * .1f).coerceIn(0f, 1f); if (p >= 1f) return@graphicsLayer; val a = (1f - p).let { it * it * it }; translationY = -a * (56 + i * 30).dp.toPx(); val z = 1f - .1f * a; scaleX = z; scaleY = z; alpha = (p * 1.8f).coerceAtMost(1f); transformOrigin = androidx.compose.ui.graphics.TransformOrigin(.5f, 0f) }

/** The whole text of one message in a glass window. */
@Composable
private fun BoxScope.ReadWhole(n: StatusBarNotification?, close: () -> Unit, open: (StatusBarNotification) -> Unit) {
    var last by remember { mutableStateOf(n) }; if (n != null) last = n; val moves = LocalMoves.current; val k by animateFloatAsState(if (n != null) 1f else 0f, if (n != null) moves.soft() else moves.quick(), label = "read"); if (k <= .01f && n == null) return; val m = last ?: return
    val context = LocalContext.current; val from = senderOf(context, m); val quiet = remember { MutableInteractionSource() }; val title = m.notification.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
    val picture = remember(m.key, m.postTime) { @Suppress("DEPRECATION") runCatching { m.notification.extras.getParcelable<Bitmap>(Notification.EXTRA_PICTURE)?.asImageBitmap() }.getOrNull() }
    Box(Modifier.matchParentSize().drawBehind { val e = 200.dp.toPx(); drawRect(Color.Black.copy(alpha = .34f * k.coerceIn(0f, 1f)), androidx.compose.ui.geometry.Offset(-e, -e), androidx.compose.ui.geometry.Size(size.width + 2 * e, size.height + 2 * e)) }.clickable(quiet, null) { close() })
    Column(Modifier.align(Alignment.Center).padding(16.dp).widthIn(max = 600.dp).fillMaxWidth().graphicsLayer { alpha = k.coerceIn(0f, 1f); val z = .9f + .1f * k; scaleX = z; scaleY = z }.glassPane(32.dp).background(Color(0x8C1B1E2A)).clickable(quiet, null) {}.padding(24.dp), Arrangement.spacedBy(16.dp)) {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) { from.icon?.let { Image(it, null, Modifier.size(48.dp).clip(noteShape(14.dp)), colorFilter = CinematicThemeEngine.grey) }; Column(Modifier.weight(1f)) { SheetText(from.name, 17f, weight = FontWeight.SemiBold); SheetText(DateFormat.getDateFormat(context).format(Date(m.postTime)) + ", " + DateFormat.getTimeFormat(context).format(Date(m.postTime)), 13.5f, color = SHEET_SOFT, weight = FontWeight.Normal) }; SheetRound("close", tr("Close")) { close() } }
        Column(Modifier.fillMaxWidth().weight(1f, false).verticalScroll(rememberScrollState(), flingBehavior = rememberGlide()), Arrangement.spacedBy(12.dp)) {
            if (title.isNotEmpty()) Text(title, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleLarge)
            Text(wholeText(m.notification).ifEmpty { say("The app sent no text.", "App ini tidak menghantar teks.") }, style = MaterialTheme.typography.bodyLarge)
            picture?.let { Image(it, null, Modifier.fillMaxWidth().heightIn(max = 320.dp).clip(RoundedCornerShape(18.dp)), contentScale = ContentScale.Fit) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { SheetPill(tr("Close")) { close() }; SheetPill(say("Open ", "Buka ") + from.name) { open(m) } }
    }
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
private fun ColumnScope.ShadeList(ctl: Sheet, sys: SysConfig, past: Boolean, save: (SysConfig) -> Unit, read: (StatusBarNotification) -> Unit, settings: (String) -> Unit, close: () -> Unit) {
    val large by remember { derivedStateOf { ctl.grown > .5f } }
    val context = LocalContext.current
    val moves = LocalMoves.current
    val locked = remember { runCatching { context.getSystemService(KeyguardManager::class.java).isDeviceLocked }.getOrDefault(false) }
    var filter by remember { mutableStateOf("all") }
    val all = MediaListener.active.filter { it.packageName !in sys.muted && it.key !in Cleared.keys }
    val list = all.filter { n -> filter == "all" || senderOf(context, n).system == (filter == "system") }
    val groups = remember(list, sys.group) { grouped(list, sys.group, { it.packageName }, { it.key }, { it.postTime }) }
    val open = remember { mutableStateMapOf<String, Boolean>() }
    if (past) return PastList(sys, settings)
    UndoBar()
    AnimatedVisibility(large) { Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf("all" to tr("All"), "apps" to tr("Apps"), "system" to say("System", "Sistem")).forEach { (key, name) -> Pill(name, filter == key) { filter = key } } } }
    LaunchedEffect(large) { if (!large) filter = "all" }
    if (list.isEmpty()) Text(tr("No notifications."), Modifier.padding(vertical = 10.dp), color = SOFT)
    LazyColumn(Modifier.weight(1f, false).clip(RoundedCornerShape(26.dp)), verticalArrangement = Arrangement.spacedBy(9.dp), flingBehavior = rememberGlide()) {
        var turn = 2
        groups.forEach { (id, items) -> val at = turn; turn += if (open["g$id"] == true) items.size + 1 else if (items.size > 1) 2 else 1
            val whole = items.size == 1 || open["g$id"] == true
            if (items.size > 1) item(key = "g$id") {
                val from = senderOf(context, items.first())
                Row((if (moves.travels) Modifier.animateItem().falls(ctl, at) else Modifier).fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable { open["g$id"] = !whole }.padding(horizontal = 6.dp, vertical = 4.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                    from.icon?.let { Image(it, null, Modifier.size(26.dp).clip(noteShape(7.dp)), colorFilter = CinematicThemeEngine.grey) }
                    Text(from.name, Modifier.weight(1f), fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(if (whole) say("Fold", "Lipat") else say("${items.size} messages", "${items.size} mesej"), color = SOFT, style = MaterialTheme.typography.labelLarge)
                    if (items.any { it.isClearable }) SmallKey("close", say("Clear this group", "Buang kumpulan ini")) { Cleared.clear(items.filter { it.isClearable }.map { it.key }) }
                }
            }
            items(if (whole) items else items.take(1), key = { it.key }) { n ->
                NoteItem(n, sys, locked, large, { read(n) }, open[n.key] == true, if (moves.travels) Modifier.animateItem().falls(ctl, at + (if (items.size > 1) 1 else 0) + (if (whole) items.indexOf(n) else 0)) else Modifier, { open[n.key] = open[n.key] != true }, { save(sys.copy(muted = sys.muted + n.packageName)) }, close)
            }
        }
    }
}

@Composable
private fun Pill(text: String, on: Boolean, click: () -> Unit) = Box(Modifier.clip(CircleShape).background(if (on) CinematicThemeEngine.face else Color.White.copy(alpha = .15f)).clickable(onClick = click).padding(horizontal = 14.dp, vertical = 8.dp)) {
    Text(text, color = if (on) (if (CinematicThemeEngine.face == Color.White) Color(0xFF1B1E2A) else Color.White) else Color.White, maxLines = 1, style = MaterialTheme.typography.labelLarge)
}
@Composable
private fun SmallKey(icon: String, name: String, turn: Float = 0f, click: () -> Unit) = Box(Modifier.size(34.dp).clip(CircleShape).clickable(onClick = click).semantics { contentDescription = name }, Alignment.Center) { Box(Modifier.rotate(turn)) { LineIcon(icon, Color.White, 16.dp) } }

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
private fun NoteItem(n: StatusBarNotification, sys: SysConfig, locked: Boolean, large: Boolean, read: () -> Unit, open: Boolean, modifier: Modifier, toggle: () -> Unit, mute: () -> Unit, close: () -> Unit) {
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
    Box(modifier) {
        Column(Modifier.graphicsLayer { translationX = shift.value; alpha = (1f - abs(shift.value) / (size.width * .7f)).coerceIn(0f, 1f) }.fillMaxWidth().glassPane(26.dp)
            .combinedClickable(onLongClick = { menu = true }) { if (hidden) toggle() else if (openNotification(context, n)) close() }
            .pointerInput(n.key, n.isClearable) {
                if (n.isClearable) detectHorizontalDragGestures(onDragEnd = {
                    if (abs(shift.value) > size.width * .32f) { Cleared.clear(listOf(n.key)); scope.launch { delay(900); shift.snapTo(0f) } } else scope.launch { shift.animateTo(0f, moves.quick()) }
                }, onDragCancel = { scope.launch { shift.animateTo(0f, moves.quick()) } }) { c, d -> c.consume(); scope.launch { shift.snapTo(shift.value + d) } }
            }.then(if (moves.travels) Modifier.animateContentSize(moves.quick()) else Modifier).padding(horizontal = 16.dp, vertical = 13.dp), Arrangement.spacedBy(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                from.icon?.let { Image(it, null, Modifier.size(44.dp).clip(noteShape(13.dp)), colorFilter = CinematicThemeEngine.grey) }
                Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
                    Text(from.name + " · " + ago(n.postTime), color = if (CinematicThemeEngine.now == Skin.NOTHING) Color(0xFFFF4A50) else SOFT, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelMedium)
                    if (hidden) Text(say("Text hidden", "Kandungan disorok") + if (locked) "" else say(" · press to show", " · ketik untuk lihat"), style = MaterialTheme.typography.bodyMedium)
                    else {
                        if (title.isNotEmpty()) Text(title, fontWeight = FontWeight.SemiBold, maxLines = if (open) 3 else 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge)
                        if (text.isNotEmpty()) Text(text, maxLines = if (open) 14 else if (large) 4 else 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                    }
                }
                if (!hidden && !open) remember(n.key, n.postTime) { runCatching { n.notification.getLargeIcon()?.loadDrawable(context)?.let { d -> android.graphics.Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888).also { b -> d.setBounds(0, 0, 96, 96); d.draw(android.graphics.Canvas(b)) }.asImageBitmap() } }.getOrNull() }?.let { Image(it, null, Modifier.size(56.dp).clip(RoundedCornerShape(14.dp)), contentScale = ContentScale.Crop) }
                if (!hidden) SmallKey("hide", if (open) say("Show less", "Tutup kandungan") else say("Show more", "Buka kandungan"), arrow, toggle)
                if (n.isClearable) SmallKey("close", tr("Remove")) { scope.launch { if (moves.travels) shift.animateTo(900.dp.value * context.resources.displayMetrics.density * .6f, tween(210)); Cleared.clear(listOf(n.key)); delay(900); shift.snapTo(0f) } }
            }
            if (!hidden && (large || open) && remember(n.key, n.postTime) { wholeText(n.notification).isNotEmpty() }) Box(Modifier.padding(start = 56.dp)) { Pill(say("Read Full Content", "Baca kandungan penuh"), false, read) }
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
    LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp), flingBehavior = rememberGlide()) {
        items(list) { p ->
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color.White.copy(alpha = .07f)).padding(10.dp), Arrangement.spacedBy(10.dp)) {
                p.from.icon?.let { Image(it, null, Modifier.size(28.dp).clip(noteShape(8.dp)), colorFilter = CinematicThemeEngine.grey) }
                Column(Modifier.weight(1f)) {
                    Text(p.from.name + " · " + ago(p.time), color = SOFT, maxLines = 1, style = MaterialTheme.typography.labelMedium)
                    if (sys.hide == 2) Text(say("Text hidden", "Kandungan disorok"), style = MaterialTheme.typography.bodyMedium)
                    else Text(listOf(p.title, p.text).filter { it.isNotEmpty() }.joinToString(" · "), maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}
