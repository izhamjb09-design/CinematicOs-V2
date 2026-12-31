package com.cinematic.os

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

const val DOCK_LIMIT = 6

/** Fixed at the bottom, up to six apps with their normal icons. */
@Composable
fun BoxScope.Dock(apps: List<App>, canAdd: Boolean, add: () -> Unit, open: (App) -> Unit) {
    Surface(Modifier.align(Alignment.BottomCenter).then(if (SystemBars.needsRoom(androidx.compose.ui.platform.LocalContext.current)) Modifier.windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom)) else Modifier).padding(12.dp), shape = RoundedCornerShape(Radius.large),
        color = MaterialTheme.colorScheme.surface.copy(alpha = .78f), border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
        Row(Modifier.horizontalScroll(rememberScrollState(), flingBehavior = rememberGlide()).padding(horizontal = 12.dp, vertical = 9.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            CompositionLocalProvider(LocalIconPack provides 0, LocalIconLook provides IconLook(round = 50)) {
                apps.take(DOCK_LIMIT).forEach { AppIcon(it, it.name, 52.dp, Modifier.clip(RoundedCornerShape(13.dp)).clickable { open(it) }) }
            }
            if (canAdd) IconButton(add, Modifier.semantics { contentDescription = say("Add to dock", "Tambah ke dok") }) { LineIcon("plus") }
        }
    }
}

/** Names that begin with the typed text come first, then names with a word that does, then the rest. */
fun findApps(apps: List<App>, text: String): List<App> {
    val q = text.trim()
    if (q.isEmpty()) return emptyList()
    return apps.filter { it.name.contains(q, true) }
        .sortedBy { a -> if (a.name.startsWith(q, true)) 0 else if (a.name.split(' ').any { it.startsWith(q, true) }) 1 else 2 }
}

/** Search as a floating dock. Apps only appear once something is typed; the keyboard's search key opens the first one. */
@Composable
fun SearchDock(apps: List<App>, open: (App) -> Unit, close: () -> Unit) {
    var query by remember { mutableStateOf("") }
    val found = remember(query, apps) { findApps(apps, query) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    // His name in the search calls the assistant
    LaunchedEffect(query) { if (query.trim().equals("zane", true)) { close(); Zane.wake() } }
    BackHandler(onBack = close)
    // One swipe back is enough: when it puts an empty search's keyboard away, the search goes too
    val keys = WindowInsets.ime.getBottom(androidx.compose.ui.platform.LocalDensity.current) > 0; var typed by remember { mutableStateOf(false) }
    LaunchedEffect(keys) { if (keys) typed = true else if (typed && query.isBlank()) { kotlinx.coroutines.delay(120); close() } }
    Box(Modifier.fillMaxSize().clickable(remember { MutableInteractionSource() }, null, onClick = close).imePadding(), Alignment.BottomCenter) {
        val dim = MaterialTheme.colorScheme.surface.copy(alpha = if (LocalLook.current.classic) 0f else if (LocalBehind.current == null) .55f else .3f)
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground) { Box(Modifier.padding(12.dp).widthIn(max = 720.dp).crystal(32.dp).background(dim).clickable(remember { MutableInteractionSource() }, null) {}) {
            Column(Modifier.padding(12.dp)) {
                ReplyRow(query, close)
                AnimatedVisibility(query.isNotBlank(), enter = fadeIn() + expandVertically(expandFrom = Alignment.Bottom), exit = fadeOut() + shrinkVertically(shrinkTowards = Alignment.Bottom)) {
                    if (found.isEmpty()) Text(tr("No matches."), Modifier.fillMaxWidth().padding(start = 12.dp, top = 8.dp, bottom = 16.dp))
                    else Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState(), flingBehavior = rememberGlide()).padding(bottom = 10.dp), Arrangement.spacedBy(6.dp)) {
                        CompositionLocalProvider(LocalIconPack provides 0, LocalIconLook provides IconLook(round = 50)) {
                            found.take(20).forEach { app ->
                                Column(Modifier.width(88.dp).clip(RoundedCornerShape(Radius.small)).clickable { open(app) }.padding(vertical = 8.dp, horizontal = 4.dp), Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally) {
                                    AppIcon(app, null, 52.dp)
                                    Text(app.name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                    Box(Modifier.size(52.dp).crystal(26.dp).clickable(onClick = close).semantics { contentDescription = say("Back", "Kembali") }, Alignment.Center) { LineIcon("left") }
                    SearchField(query, { query = it }, tr("Search apps"), Modifier.weight(1f).focusRequester(focus)) { found.firstOrNull()?.let(open) }
                }
            }
        } }
    }
}
