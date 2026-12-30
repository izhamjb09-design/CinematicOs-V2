package com.cinematic.os

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.luminance

/*
 * The settings of One UI 8, Nothing OS and iOS 27: three layouts over the same pages. Every page, switch and stored value is the one the original settings use;
 * only the way in and the frame around a group differ.
 */

private fun part(page: String) = SET_CATEGORIES.find { it.id == page }
private fun icon(page: String) = when (page) { "climate" -> "snow"; "island" -> "isle"; "ostheme" -> "layers"; "opening" -> "star4"; "access" -> "eye"; else -> part(page)?.icon ?: "star4" }
/** The door that leads to a page: the page itself or the nearest one above it that has a door. */
private fun doorOf(all: List<SetDoor>, page: String): SetDoor { var p: String? = page; while (p != null) { all.find { it.page == p }?.let { return it }; p = parentPage(p) }; return all.first() }

@Composable
fun SkinSettings(skin: Skin, page: String, first: String?, go: (String) -> Unit, close: () -> Unit, content: @Composable ColumnScope.(String) -> Unit) {
    val moves = LocalMoves.current; val shelves = remember(skin) { doorsOf(skin) }; val all = remember(skin) { shelves.flatMap { it.doors } }; var query by rememberSaveable { mutableStateOf("") }
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).clickable(remember { MutableInteractionSource() }, null) {}) {
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground, LocalPlainRows provides true) { SkinPage(skin) { BoxWithConstraints(Modifier.fillMaxSize().underTop().imePadding()) {
            val two = maxWidth >= 720.dp; val bar = when (skin) { Skin.ONEUI -> minOf(maxWidth * .38f, 460.dp); Skin.NOTHING -> 340.dp; else -> 380.dp }
            // The original groups have a page of their own; here their first page takes its place
            val shown = (if (two && page == "main") all.first().page else page).let { p -> FAMILIES.find { it.main.id == p && it.pages.size > 1 }?.pages?.first() ?: p }
            val top = all.any { it.page == shown }
            fun back() { val up = if (page == first || top) null else parentPage(shown); if (query.isNotEmpty()) query = "" else if (up != null) go(if (up.startsWith("g_")) doorOf(all, shown).page else up) else if (!two && page != "main" && page != first) go("main") else close() }
            BackHandler { back() }
            val focus = androidx.compose.ui.platform.LocalFocusManager.current; val open: (String) -> Unit = { focus.clearFocus(); query = ""; go(it) }
            val title = if (query.isNotBlank()) say("Search results", "Hasil carian") else all.find { it.page == shown }?.name ?: pageName(shown); val scroll = remember(shown) { ScrollState(0) }
            Row(Modifier.fillMaxSize()) {
                if (two || page == "main") Doors(skin, shelves, doorOf(all, shown).page, two, query, { query = it }, close, if (two) Modifier.width(bar) else Modifier.weight(1f), open)
                if (skin == Skin.NOTHING && two) Box(Modifier.fillMaxHeight().width(1.dp).background(LocalContentColor.current.copy(alpha = .22f)))
                if (two || page != "main") Column(Modifier.weight(1f).fillMaxHeight().padding(horizontal = if (two) 28.dp else 18.dp)) {
                    Head(skin, title, !top || !two, { back() }, close) { if (query.isNotBlank()) 0f else scroll.value / 220f }
                    if (query.isNotBlank()) Results(query.trim(), true, open)
                    else AnimatedContent(shown, Modifier.fillMaxSize(), transitionSpec = { moves.page(parentPage(targetState) == initialState) }, label = "settings page") { p -> Column(Modifier.fillMaxSize().smoothScroll(if (p == shown) scroll else null).widthIn(max = 820.dp).padding(bottom = 72.dp)) { content(p) } }
                }
            }
        } } }
    }
}

/** One UI has plain black or light grey behind its settings, the others the wallpaper. */
@Composable
private fun SkinPage(skin: Skin, content: @Composable () -> Unit) = if (skin == Skin.ONEUI) content() else WallPage(LocalLook.current.wall) { content() }

/** The title of a page: large and bold in One UI, dotted in Nothing OS, small and in the middle in iOS. */
@Composable
private fun Head(skin: Skin, title: String, deep: Boolean, back: () -> Unit, close: () -> Unit, part: () -> Float) { val name = say("Back", "Kembali"); val ink = LocalContentColor.current; val accent = MaterialTheme.colorScheme.primary
    @Composable fun shut() = IconButton(close, Modifier.semantics { contentDescription = tr("Close") }) { LineIcon("close") }
    when (skin) {
        Skin.ONEUI -> Row(Modifier.fillMaxWidth().widthIn(max = 820.dp).padding(top = 26.dp, bottom = 14.dp, start = if (deep) 0.dp else 12.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) { if (deep) IconButton(back, Modifier.semantics { contentDescription = name }) { LineIcon("left") }; FoldingTitle(title, part, Modifier.weight(1f)); shut() }
        Skin.NOTHING -> Column(Modifier.fillMaxWidth().widthIn(max = 820.dp).padding(top = 22.dp, bottom = 16.dp)) { Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { if (deep) Box(Modifier.size(42.dp).clip(CircleShape).border(1.dp, ink.copy(alpha = .4f), CircleShape).clickable(onClick = back).semantics { contentDescription = name }, Alignment.Center) { LineIcon("left", ink, 18.dp) } else Box(Modifier.size(9.dp).clip(CircleShape).background(accent)); FoldingTitle(title.uppercase(), part, Modifier.weight(1f)); shut() } }
        else -> Box(Modifier.fillMaxWidth().widthIn(max = 820.dp).padding(top = 16.dp, bottom = 14.dp).height(46.dp)) { if (deep) Row(Modifier.align(Alignment.CenterStart).clip(CircleShape).clickable(onClick = back).semantics(mergeDescendants = true) { contentDescription = name }.padding(end = 14.dp), Arrangement.spacedBy(2.dp), Alignment.CenterVertically) { LineIcon("left", accent, 24.dp); Text(name, color = accent, style = MaterialTheme.typography.bodyLarge) }
            Text(title, Modifier.align(Alignment.Center).widthIn(max = 420.dp), maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleMedium); Box(Modifier.align(Alignment.CenterEnd)) { shut() } }
    } }

@Composable
private fun Doors(skin: Skin, shelves: List<DoorShelf>, chosen: String, two: Boolean, query: String, search: (String) -> Unit, close: () -> Unit, modifier: Modifier, go: (String) -> Unit) { val ink = MaterialTheme.colorScheme.onBackground; val accent = MaterialTheme.colorScheme.primary; val space = LocalSys.current.space / 100f; val side = if (skin == Skin.NOTHING) 22.dp else 16.dp
    Column(modifier.fillMaxHeight().padding(horizontal = side)) {
        Row(Modifier.fillMaxWidth().padding(start = if (skin == Skin.NOTHING) 0.dp else 10.dp, top = if (skin == Skin.ONEUI) 34.dp else 22.dp, bottom = 14.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { Box(Modifier.size(42.dp).clip(CircleShape).clickable(onClick = close).semantics { contentDescription = say("Back", "Kembali") }, Alignment.Center) { LineIcon("left", ink, 21.dp) }
            Text(tr("Settings").let { if (skin == Skin.NOTHING) it.uppercase() else it }, Modifier.weight(1f), maxLines = 1, style = if (skin == Skin.NOTHING) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.headlineLarge) }
        val shape = RoundedCornerShape(when (skin) { Skin.ONEUI -> 26.dp; Skin.NOTHING -> 24.dp; else -> 14.dp })
        Row(Modifier.fillMaxWidth().height(if (skin == Skin.IOS) 44.dp else 50.dp).then(when (skin) { Skin.ONEUI -> Modifier.oneCard(25.dp); Skin.NOTHING -> Modifier.clip(shape).border(1.dp, ink.copy(alpha = .4f), shape); else -> Modifier.clip(shape).background(ink.copy(alpha = .1f)) }).padding(horizontal = 16.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            LineIcon("search", ink.copy(alpha = .7f), 19.dp); Box(Modifier.weight(1f)) { if (query.isEmpty()) Text(say("Search settings", "Cari tetapan"), color = ink.copy(alpha = .6f)); BasicTextField(query, search, Modifier.fillMaxWidth().semantics { contentDescription = say("Search settings", "Cari tetapan") }, singleLine = true, textStyle = MaterialTheme.typography.bodyLarge.copy(color = ink), cursorBrush = SolidColor(accent)) }
            if (query.isNotEmpty()) Box(Modifier.size(30.dp).clip(CircleShape).clickable { search("") }.semantics { contentDescription = say("Clear search", "Kosongkan carian") }, Alignment.Center) { LineIcon("close", size = 14.dp) } }
        Column(Modifier.weight(1f).smoothScroll().padding(top = 14.dp, bottom = 72.dp), Arrangement.spacedBy(if (skin == Skin.NOTHING) 18.dp else 14.dp)) {
            if (!two && query.isNotBlank()) Results(query.trim(), false, go) else {
                Box(if (skin == Skin.NOTHING) Modifier.clip(RoundedCornerShape(22.dp)).border(1.dp, ink.copy(alpha = .26f), RoundedCornerShape(22.dp)).padding(horizontal = 6.dp) else (if (skin == Skin.ONEUI) Modifier.oneCard() else Modifier.crystal(24.dp)).padding(horizontal = 6.dp)) { DeviceRow { go("about") } }
                shelves.forEach { shelf -> Column {
                    if (shelf.name.isNotEmpty()) Text(if (skin == Skin.ONEUI) shelf.name else shelf.name.uppercase(), Modifier.padding(start = if (skin == Skin.NOTHING) 2.dp else 16.dp, bottom = 7.dp), color = if (skin == Skin.NOTHING) accent else ink.copy(alpha = .62f), style = if (skin == Skin.NOTHING) MaterialTheme.typography.titleLarge else MaterialTheme.typography.labelLarge)
                    Column(if (skin == Skin.NOTHING) Modifier else if (skin == Skin.ONEUI) Modifier.oneCard().padding(vertical = 6.dp) else Modifier.crystal(20.dp)) { shelf.doors.forEachIndexed { i, d -> DoorRow(skin, d, two && d.page == chosen && query.isBlank(), i == shelf.doors.lastIndex, space, ink, accent) { go(d.page) } } } } }
            } } } }

@Composable
private fun DoorRow(skin: Skin, d: SetDoor, on: Boolean, last: Boolean, space: Float, ink: Color, accent: Color, open: () -> Unit) { val c = part(d.page); val colour = c?.color ?: Color(0xFF7D8593); val note = c?.note.orEmpty()
    val line = if (last || skin == Skin.ONEUI) Modifier else Modifier.drawBehind { val x = if (skin == Skin.IOS) 60.dp.toPx() else 0f; drawLine(ink.copy(alpha = .13f), Offset(x, size.height), Offset(size.width, size.height), 1.dp.toPx()) }
    val ground = when { !on -> Modifier; skin == Skin.ONEUI -> Modifier.padding(horizontal = 6.dp).clip(RoundedCornerShape(20.dp)).background(if (ink.luminance() > .5f) Color(0xFF2C2C31) else Color(0xFFE4E8F3)); skin == Skin.IOS -> Modifier.background(accent.copy(alpha = .85f)); else -> Modifier }
    val word = if (on && skin == Skin.IOS) Color.White else ink
    Row(Modifier.fillMaxWidth().then(ground).then(line).clickable(onClick = open).semantics(mergeDescendants = true) { selected = on; role = Role.Button }.heightIn(min = (if (skin == Skin.ONEUI) 64.dp else 50.dp) * space).padding(horizontal = if (skin == Skin.NOTHING) 2.dp else if (on && skin == Skin.ONEUI) 10.dp else 16.dp, vertical = 7.dp), Arrangement.spacedBy(if (skin == Skin.NOTHING) 18.dp else 14.dp), Alignment.CenterVertically) {
        when (skin) {
            Skin.ONEUI -> Box(Modifier.size(34.dp).clip(RoundedCornerShape(12.5.dp)).background(colour), Alignment.Center) { ModIcon(icon(d.page), 19.dp, Color.White) }
            Skin.NOTHING -> ModIcon(icon(d.page), 22.dp, if (on) accent else ink)
            else -> Box(Modifier.size(30.dp).clip(RoundedCornerShape(8.dp)).background(colour), Alignment.Center) { ModIcon(icon(d.page), 18.dp, Color.White) } }
        Column(Modifier.weight(1f)) { Text(d.name, color = word, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = if (skin == Skin.ONEUI) FontWeight.SemiBold else null, style = MaterialTheme.typography.bodyLarge); if (skin == Skin.ONEUI && note.isNotEmpty()) Text(note, color = ink.copy(alpha = .62f), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall) }
        when (skin) { Skin.NOTHING -> if (on) Box(Modifier.size(9.dp).clip(CircleShape).background(accent)); Skin.IOS -> LineIcon("right", word.copy(alpha = .5f), 14.dp); else -> {} } } }

/** The frame around settings that belong together. The rows inside are the same in every identity. */
@Composable
fun SkinGroup(skin: Skin, title: String, kind: SetKind?, note: String, content: @Composable ColumnScope.() -> Unit) = Column(Modifier.fillMaxWidth().padding(bottom = 20.dp)) { val ink = MaterialTheme.colorScheme.onBackground; val accent = MaterialTheme.colorScheme.primary
    if (title.isNotEmpty() || kind != null) Row(Modifier.fillMaxWidth().padding(start = if (skin == Skin.NOTHING) 2.dp else 20.dp, end = 20.dp, bottom = 8.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
        if (skin == Skin.NOTHING) Box(Modifier.size(7.dp).clip(CircleShape).background(accent))
        Text(if (skin == Skin.ONEUI) title else title.uppercase(), Modifier.weight(1f), color = if (skin == Skin.NOTHING) ink else ink.copy(alpha = .64f), fontWeight = if (skin == Skin.ONEUI) FontWeight.SemiBold else null, style = if (skin == Skin.NOTHING) MaterialTheme.typography.titleLarge else MaterialTheme.typography.labelLarge); if (kind != null) KindTag(kind) }
    Column(Modifier.fillMaxWidth().then(if (skin == Skin.ONEUI) Modifier.oneCard() else Modifier.crystal(if (skin == Skin.NOTHING) 20.dp else 22.dp)).padding(horizontal = 20.dp, vertical = 5.dp), content = content)
    if (note.isNotEmpty()) Text(note, Modifier.padding(start = if (skin == Skin.NOTHING) 2.dp else 20.dp, end = 20.dp, top = 9.dp).widthIn(max = 640.dp), color = ink.copy(alpha = .62f), style = MaterialTheme.typography.bodySmall) }
