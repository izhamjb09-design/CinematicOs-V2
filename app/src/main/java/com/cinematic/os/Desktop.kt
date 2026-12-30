package com.cinematic.os

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/*
 * The desktop: the Normal Home with a taskbar over the whole width and a start menu. Icons, folders, widgets and workspaces are the same as on the Normal Home. It
 * opens apps the way the tablet does; windows of free size only where the tablet says that it has them.
 */

/** What desktop and workspaces may ask of the launcher. */
class DeskTools(val works: Works, val go: (String) -> Unit, val desk: (Boolean) -> Unit, /** Null where the tablet has no windows of free size */ val window: ((App) -> Unit)?, /** The apps used last, laid out side by side. */ val tile: (Tiling) -> Unit, val power: () -> Unit)

private fun ground(light: Boolean) = when (CinematicThemeEngine.now) { Skin.ONEUI -> if (light) Color(0xF2FCFCFE) else Color(0xF01B1B1F); Skin.NOTHING -> if (light) Color(0xFFF7F7F7) else Color(0xFF080808); else -> null }

/** The bar below. [pieces] are the pinned apps and those used last; [place] tells where they lie, so that apps can be dropped there. */
@Composable
fun Taskbar(high: Dp, ink: Color, place: Modifier, start: Boolean, press: () -> Unit, search: () -> Unit, controls: () -> Unit, alerts: () -> Unit, tools: DeskTools, pieces: @Composable () -> Unit) { val light = ink.luminance() < .5f; val dot = CinematicThemeEngine.now == Skin.NOTHING; val n = rememberTime(); val g = ground(light)
    Row(Modifier.fillMaxWidth().height(high + 18.dp).then(if (g != null) Modifier.background(g) else Modifier.crystal(0.dp)).then(if (dot) Modifier.border(1.dp, ink.copy(alpha = .16f)) else Modifier).padding(horizontal = 12.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
        val say9 = say("Start menu", "Menu mula"); Box(Modifier.size(high).clip(RoundedCornerShape(high * iconCorner(LocalKit.current))).background(if (start) MaterialTheme.colorScheme.primary else ink.copy(alpha = .12f)).clickable(onClick = press).semantics { contentDescription = say9; selected = start }, Alignment.Center) { LineIcon("apps", if (start) Color.White else ink, high * .46f) }
        Box(Modifier.size(high).clip(CircleShape).clickable(onClick = search).semantics { contentDescription = tr("Search apps") }, Alignment.Center) { LineIcon("search", ink, high * .42f) }
        if (tools.works.names.size > 1) Box(Modifier.height(34.dp).clip(CircleShape).background(ink.copy(alpha = .10f)).clickable { val l = tools.works.names.sorted(); tools.go(l[(l.indexOf(tools.works.now) + 1) % l.size]) }.semantics(mergeDescendants = true) { contentDescription = say("Next workspace", "Ruang kerja seterusnya") }.padding(horizontal = 14.dp), Alignment.Center) { Text(workName(tools.works.now), color = ink, fontSize = 13.sp, maxLines = 1, fontWeight = FontWeight.Medium) }
        Box(Modifier.size(1.dp, 26.dp).background(ink.copy(alpha = .2f)))
        Row(place.weight(1f).fillMaxHeight().horizontalScroll(rememberScrollState()).padding(horizontal = 9.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { pieces() }
        Row(Modifier.clip(CircleShape).clickable(onClickLabel = tr("Control Center"), onClick = controls).padding(horizontal = 12.dp, vertical = 10.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { Signs(ink, 17.dp, blue = rememberBlue()) }
        val muted9 = LocalSys.current.muted; val news = MediaListener.active.count { it.isClearable && it.packageName !in muted9 && it.key !in Cleared.keys && it.notification.flags and android.app.Notification.FLAG_GROUP_SUMMARY == 0 }; if (news > 0) Box(Modifier.height(22.dp).widthIn(min = 22.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary).clickable(onClick = alerts).semantics(mergeDescendants = true) { contentDescription = "$news " + tr("Notifications") }.padding(horizontal = 6.dp), Alignment.Center) { Text(if (news > 99) "99+" else "$news", color = Color.White, fontSize = 12.sp, lineHeight = 14.sp, fontWeight = FontWeight.SemiBold) }
        Column(Modifier.clip(RoundedCornerShape(14.dp)).clickable(onClickLabel = tr("Notifications"), onClick = alerts).padding(horizontal = 12.dp, vertical = 5.dp), horizontalAlignment = Alignment.End) { Text(String.format("%02d:%02d", n.hour, n.minute), color = ink, fontSize = 14.sp, lineHeight = 17.sp, fontWeight = FontWeight.SemiBold); Text(n.format(java.time.format.DateTimeFormatter.ofPattern("d/M/yyyy")), color = ink.copy(alpha = .75f), fontSize = 11.5.sp, lineHeight = 14.sp) } } }
fun workName(n: String) = n.ifEmpty { say("Main", "Utama") }

/** All apps with a search, the pinned ones first, groups to choose from, and the ways out below. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun StartMenu(apps: List<App>, pinned: List<App>, last: List<App>, kind: (App) -> String, ink: Color, tools: DeskTools, menu: (App) -> List<Deed>, open: (App) -> Unit, settings: () -> Unit, close: () -> Unit, modifier: Modifier) { val light = ink.luminance() < .5f; var typed by remember { mutableStateOf("") }; var group by remember { mutableStateOf("") }; var held by remember { mutableStateOf<String?>(null) }; val g = ground(light); val style = LocalKit.current.tint
    BackHandler { if (typed.isNotEmpty()) typed = "" else close() }
    val names = listOf("" to say("All", "Semua"), "video" to say("Movies", "Filem"), "music" to say("Music", "Muzik"), "game" to say("Games", "Permainan"), "social" to say("Social", "Sosial"), "photo" to say("Photos", "Gambar"), "work" to say("Work", "Kerja"), "other" to say("Others", "Lain-lain")); val kinds = remember(apps) { apps.groupBy(kind) }
    val list = remember(apps, typed, group) { if (typed.isNotBlank()) findApps(apps, typed) else (if (group.isEmpty()) apps else kinds[group].orEmpty()).sortedBy { it.name.lowercase() } }
    Column(modifier.width(620.dp).clip(RoundedCornerShape(28.dp)).then(if (g != null) Modifier.background(g) else Modifier.crystal(28.dp).background(MaterialTheme.colorScheme.background.copy(alpha = .62f))).clickable(remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, null) {}.padding(18.dp), Arrangement.spacedBy(14.dp)) {
        Row(Modifier.fillMaxWidth().height(46.dp).clip(CircleShape).background(ink.copy(alpha = .09f)).padding(horizontal = 18.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { LineIcon("search", ink, 18.dp); Box(Modifier.weight(1f)) { if (typed.isEmpty()) Say(tr("Search apps"), 15, ink.copy(alpha = .65f)); BasicTextField(typed, { typed = it }, Modifier.fillMaxWidth().semantics { contentDescription = tr("Search apps") }, textStyle = TextStyle(ink, 15.sp), singleLine = true, cursorBrush = SolidColor(MaterialTheme.colorScheme.primary), keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go), keyboardActions = KeyboardActions { list.firstOrNull()?.takeIf { typed.isNotBlank() }?.let(open) }) } }
        @Composable fun cell(a: App, s: Dp) = Box { Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).combinedClickable(onLongClick = { held = a.pkg }) { open(a) }.padding(vertical = 6.dp), Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally) { NormalIcon(a, s, style); Text(a.name, Modifier.padding(horizontal = 4.dp), color = ink, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center) }
            if (held == a.pkg) OriginMenu(true, a, { held = null }, listOfNotNull(tools.window?.let { w -> Deed(say("Open in a window", "Buka dalam tetingkap"), "open") { w(a) } }) + menu(a)) }
        if (typed.isBlank()) { if (last.isNotEmpty()) { Text(say("Used last", "Baru digunakan"), color = ink.copy(alpha = .7f), fontSize = 13.sp, fontWeight = FontWeight.SemiBold); Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(4.dp)) { last.take(6).forEach { a -> key(a.pkg) { Box(Modifier.width(92.dp)) { cell(a, 46.dp) } } } } }
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) { names.filter { (k, _) -> k.isEmpty() || !kinds[k].isNullOrEmpty() }.forEach { (k, n) -> val on = group == k; Box(Modifier.height(34.dp).clip(CircleShape).background(if (on) MaterialTheme.colorScheme.primary else ink.copy(alpha = .09f)).clickable { group = k }.semantics { selected = on }.padding(horizontal = 15.dp), Alignment.Center) { Text(n, color = if (on) Color.White else ink, fontSize = 13.sp, fontWeight = FontWeight.Medium) } } } }
        if (typed.isBlank() && last.size > 1) { Text(say("Lay out the apps used last", "Susun app yang baru digunakan"), color = ink.copy(alpha = .7f), fontSize = 13.sp, fontWeight = FontWeight.SemiBold); Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) { Tiling.entries.filter { it.parts.size <= last.size && (tools.window != null || it == Tiling.HALF) }.forEach { x -> Row(Modifier.clip(RoundedCornerShape(14.dp)).background(ink.copy(alpha = .07f)).clickable { close(); tools.tile(x) }.semantics(mergeDescendants = true) { contentDescription = x.title }.padding(horizontal = 12.dp, vertical = 8.dp), Arrangement.spacedBy(9.dp), Alignment.CenterVertically) {
            androidx.compose.foundation.Canvas(Modifier.size(34.dp, 22.dp)) { x.parts.forEach { p -> drawRoundRect(ink.copy(alpha = .75f), androidx.compose.ui.geometry.Offset(p[0] * size.width + 1.dp.toPx(), p[1] * size.height + 1.dp.toPx()), androidx.compose.ui.geometry.Size(p[2] * size.width - 2.dp.toPx(), p[3] * size.height - 2.dp.toPx()), androidx.compose.ui.geometry.CornerRadius(3.dp.toPx())) } }; Text(x.title, color = ink, fontSize = 12.5.sp, maxLines = 1) } } } }
        LazyVerticalGrid(GridCells.Fixed(6), Modifier.fillMaxWidth().weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp), flingBehavior = rememberGlide()) { items(list, key = { it.pkg }) { cell(it, 46.dp) } }
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) { Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) { tools.works.names.sorted().forEach { w -> val on = w == tools.works.now; Box(Modifier.height(34.dp).clip(CircleShape).background(if (on) ink.copy(alpha = .2f) else ink.copy(alpha = .07f)).clickable { if (!on) tools.go(w); close() }.semantics { selected = on }.padding(horizontal = 14.dp), Alignment.Center) { Text(workName(w), color = ink, fontSize = 12.5.sp) } } }
            @Composable fun way(i: String, n: String, act: () -> Unit) = Box(Modifier.size(42.dp).clip(CircleShape).clickable(onClick = act).semantics { contentDescription = n }, Alignment.Center) { LineIcon(i, ink, 20.dp) }
            way("home", say("Normal Home", "Home Normal")) { close(); tools.desk(false) }; way("settings", tr("Settings")) { close(); settings() }; way("pw", say("Power menu", "Menu kuasa")) { close(); tools.power() } } } }
