package com.cinematic.os

import androidx.compose.ui.zIndex
import android.content.Context
import android.content.Intent
import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.*
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/*
 * The Normal Home: pages of icons, a dock, folders, widgets and an App Library, without a film before it. The Cinematic Home stays as it is and is one press away.
 * One place watches the finger for holding and dragging, because an icon that moves to another page would lose it.
 */

/** What the Normal Home may ask of the launcher. */
class NormalTools(val save: (NormalConfig) -> Unit, val open: (App) -> Unit, val cinema: () -> Unit, val settings: () -> Unit, val search: () -> Unit, val controls: () -> Unit, val alerts: () -> Unit, val deeds: (App) -> List<Deed>, val gallery: () -> Unit, val recent: List<String> = emptyList(), val desk: DeskTools? = null)

/** The first dock: the apps Android itself names for browsing, pictures, music and the camera, as far as they are there. */
fun firstDock(c: Context, apps: List<App>): List<String> { val pm = c.packageManager; val have = apps.map { it.pkg }.toSet()
    fun who(i: Intent) = runCatching { pm.resolveActivity(i, 0)?.activityInfo?.packageName }.getOrNull()?.takeIf { it in have }
    fun kind(k: String) = who(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, k))
    return listOfNotNull(who(Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://example.com"))), kind(Intent.CATEGORY_APP_MESSAGING), kind(Intent.CATEGORY_APP_MUSIC) ?: apps.find { it.real in music }?.pkg, who(Intent(android.provider.MediaStore.ACTION_IMAGE_CAPTURE)), kind(Intent.CATEGORY_APP_GALLERY)).distinct().take(5) + TO_CINEMA + TO_SETTINGS }

private class GridAt(val box: Rect, val cw: Float, val ch: Float, val fit: Fit, val start: Int, val count: Int, val icon: Float)
/** What is held and what is open. */
private class Desk {
    var edit by mutableStateOf(false)
    var held by mutableStateOf<String?>(null)
    var at by mutableStateOf(Offset.Zero)
    /** The order while something is dragged; saved when it is let go. */
    var trial by mutableStateOf<NormalConfig?>(null)
    /** The icon the held one would form a folder with. */
    var join by mutableStateOf<String?>(null)
    var folder by mutableStateOf<String?>(null)
    var menu by mutableStateOf<String?>(null)
    /** The app drawer of One UI. */
    var drawer by mutableStateOf(false)
    /** The start menu of the desktop, and all pages side by side. */
    var start by mutableStateOf(false); var over by mutableStateOf(false)
    /** Where a finger slides along the dock. */
    var glide by mutableFloatStateOf(Float.NaN)
    /** The finger holds the drawer; how fast it was let go; counts each time it is let go. */
    var pulls = false; var throws = 0f; var rests by mutableIntStateOf(0)
    val hits = HashMap<String, Rect>(); val grids = HashMap<Int, GridAt>(); var dock = Rect.Zero; var sheet = Rect.Zero
}

@Composable
fun NormalHome(cfg: NormalConfig, apps: List<App>, facts: AppFacts, widgets: List<HomeWidget>, city: String, chosen: Int, homes: Int, stay: () -> Boolean, saveWidgets: (List<HomeWidget>) -> Unit, choose: (Int) -> Unit, kind: (App) -> String, t: NormalTools, modifier: Modifier = Modifier) {
    val c = LocalContext.current; val view = LocalView.current; val scope = rememberCoroutineScope(); val desk = remember { Desk() }; val kit = LocalKit.current; val skin = CinematicThemeEngine.now; val one = skin == Skin.ONEUI; val dot = skin == Skin.NOTHING
    // iOS has all apps in a library after the last page, the others in a drawer that a swipe up brings
    val tall9 = skin != Skin.IOS; val oneNow by rememberUpdatedState(tall9); val kitNow by rememberUpdatedState(kit); val by = remember(apps) { apps.associateBy { it.pkg } }
    fun known(id: String) = id == TO_CINEMA || id == TO_SETTINGS || id in by
    val base = remember(cfg, apps) { (if (cfg.made || apps.isEmpty()) cfg else cfg.copy(dock = firstDock(c, apps), made = true)).settled(apps.map { it.pkg }) }
    LaunchedEffect(cfg.made, apps.isEmpty()) { if (!cfg.made && apps.isNotEmpty()) t.save(base) }
    val now = desk.trial ?: base; val nowNow by rememberUpdatedState(now); val tools by rememberUpdatedState(t)
    val spots = remember(now, by) { now.spots.mapNotNull { s -> if (s.folder) s.copy(apps = s.apps.filter(by::containsKey)).takeIf { it.apps.isNotEmpty() } else s.takeIf { known(it.id) } } }
    val dock = now.dock.filter(::known); val calm = LocalMoves.current.let { it.still || !it.travels }
    LaunchedEffect(homes) { if (homes > 0) { desk.edit = false; desk.folder = null; desk.menu = null; desk.drawer = false; desk.start = false; desk.over = false } }
    BackHandler(desk.edit) { desk.edit = false }; SideEffect { IslePlace.aside = desk.drawer }; DisposableEffect(Unit) { onDispose { IslePlace.aside = false } }
    SoundOn(desk.folder != null, Fx.FOLDER_OPEN, Fx.FOLDER_CLOSE); SoundOn(desk.drawer || desk.start, Fx.DRAWER_OPEN, Fx.DRAWER_CLOSE)
    val ink = MaterialTheme.colorScheme.onBackground; val shade = if (ink.luminance() > .5f) Shadow(Color(0x73000000), Offset(0f, 2f), 6f) else null
    WeatherUpdates(city)
    BoxWithConstraints(modifier.fillMaxSize()) {
        val wide = maxWidth > maxHeight; val phone = minOf(maxWidth, maxHeight) < 560.dp; val bar9 = cfg.desk && t.desk != null && !phone; val icon = (if (phone) 62.dp else if (bar9) 60.dp else 74.dp) * (kit.size / 100f); 
        val dockIcon = (if (phone) 60.dp else if (bar9) 44.dp else 70.dp) * (kit.dockSize / 100f); val beside = if (wide && !phone && !bar9) kit.side else 0; val oneWide = one && wide && maxHeight > 560.dp && !bar9; val room9 = if (beside > 0) dockIcon + 44.dp else 0.dp; val side = if (phone) 12.dp else if (oneWide) maxOf(34.dp, (maxWidth - room9) * .115f) else 34.dp; val sideL = side + if (beside == 1) room9 else 0.dp; val sideR = side + if (beside == 2) room9 else 0.dp; val foot = if (bar9) dockIcon + 54.dp else if (beside > 0) 62.dp else dockIcon + (if (phone) 26.dp else 30.dp) + if (tall9) 46.dp else 62.dp; val top = if (LocalTop.current > 0.dp) 12.dp else 58.dp
        val panel = kit.clock || widgets.isNotEmpty(); val panelWide = if (wide && panel && !oneWide) minOf(372.dp, maxWidth * .36f) else 0.dp; val gapWide = if (panelWide > 0.dp) 34.dp else 0.dp
        // Upright the widgets lie above the icons and take at most half of the page
        val gridAll = maxHeight - top - foot; var panelHigh by remember { mutableStateOf(0.dp) }; // Only whole rows of widgets are in sight; the others come by scrolling there
        val clockHigh = if (kit.clock) (if (one) (if (wide) 122.dp else 220.dp) else if (phone) 142.dp else 160.dp) else 0.dp; val aboveMost = clockHigh + 180.dp * ((gridAll * .6f - clockHigh + 12.dp) / 180.dp).toInt().coerceAtLeast(if (widgets.isEmpty()) 0 else 1) - 6.dp; val above = if (!wide && panel) minOf(panelHigh + 14.dp, aboveMost) else 0.dp
        val oneHigh = if (!oneWide) 0.dp else 68.dp + (if (panel || desk.edit) 200.dp else 0.dp) + 20.dp
        val firstW = (maxWidth - sideL - sideR - panelWide - gapWide).value; val firstH = (gridAll - above - oneHigh).value; val moreW = (maxWidth - sideL - sideR).value
        val firstFit = kit.grid(fit(firstW, firstH, icon.value, kit.names, kit.gap / 100f), firstW, firstH, icon.value); val moreFit = kit.grid(fit(moreW, gridAll.value, icon.value, kit.names, kit.gap / 100f), moreW, gridAll.value, icon.value)
        val pages = paged(spots, firstFit.count, moreFit.count); val deskNow by rememberUpdatedState(bar9); val pager = rememberPagerState { pages.size + if (oneNow || deskNow) 0 else 1 }; val pagesNow by rememberUpdatedState(pages.size); val wideNow by rememberUpdatedState(with(LocalDensity.current) { maxWidth.toPx() }); val edge = with(LocalDensity.current) { 34.dp.toPx() }
        val seat = pager.settledPage; val before = remember { intArrayOf(seat) }; LaunchedEffect(seat) { if (before[0] != seat) { SoundEngine.play(if (seat >= pagesNow) Fx.DRAWER_OPEN else if (before[0] >= pagesNow) Fx.DRAWER_CLOSE else Fx.PAGE); before[0] = seat } }
        LaunchedEffect(homes) { if (homes > 0 && !stay()) { if (calm) pager.scrollToPage(0) else pager.animateScrollToPage(0) } }
        val angle = if (desk.edit && !calm) rememberInfiniteTransition(label = "edit").animateFloat(-1f, 1f, infiniteRepeatable(tween(150, easing = LinearEasing), RepeatMode.Reverse), label = "edit") else null

        // ---- While something is dragged: waits a moment over a place, so that icons do not flee from the finger ----
        LaunchedEffect(desk.held, desk.trial != null) { if (desk.held == null || desk.trial == null) return@LaunchedEffect; val id = desk.held!!; var spot = ""; var since = 0L; var flip = 0L
            while (true) { delay(40); val p = desk.at; val t0 = android.os.SystemClock.uptimeMillis(); val trial = desk.trial ?: break; var aim = ""; var act: (() -> Unit)? = null; var wait = 170L
                val f = desk.folder
                if (f != null) { if (!desk.sheet.contains(p)) { desk.folder = null; desk.trial = trial.before(id, null); continue }
                    val over = trial.spots.find { it.id == f }?.apps.orEmpty().firstOrNull { it != id && desk.hits[it]?.contains(p) == true }
                    if (over != null) { aim = "f$over"; act = { val list = trial.spots.find { it.id == f }!!.apps; val a = list.indexOf(id); val b = list.indexOf(over); desk.trial = trial.sorted(f, id, if (a < b) list.getOrNull(b + 1) else over) } } }
                else if (desk.dock.contains(p) && !id.startsWith(FOLDER) && (id in trial.dock || trial.dock.size < kitNow.most)) { val before = trial.dock.filter { it != id }.count { val m = desk.hits[it]?.center; if (desk.dock.height > desk.dock.width) (m?.y ?: 0f) < p.y else (m?.x ?: 0f) < p.x }; aim = "d$before"; act = { desk.trial = trial.docked(id, before) } }
                else { if (p.x < edge || p.x > wideNow - edge) { if (flip == 0L) flip = t0; val to = pager.currentPage + if (p.x < edge) -1 else 1; if (t0 - flip > 620 && to in 0 until pagesNow) { flip = t0 + 500; scope.launch { pager.animateScrollToPage(to) } }; desk.join = null; continue } else flip = 0L
                    val g = desk.grids[pager.currentPage]
                    if (g != null && !pager.isScrollInProgress && g.box.contains(p)) { val (n, middle) = aim(p.x - g.box.left, p.y - g.box.top, g.cw, g.ch, g.fit, g.icon); val list = trial.spots.filter { s -> if (s.folder) s.apps.any(by::containsKey) else known(s.id) }; val i = (g.start + n).coerceAtMost(maxOf(g.start, list.size)); val there = list.getOrNull(i)
                        val fits = there != null && there.id != id && !id.startsWith("@") && (there.folder || !there.id.startsWith("@"))
                        if (fits && middle) { aim = "j${there!!.id}"; wait = 330; act = { desk.join = there.id } }
                        else if (there?.id != id) { aim = "g$i"; wait = 230; act = { val from = list.indexOfFirst { it.id == id }; val next = if (from in 0 until i) list.getOrNull(i + 1) else there; desk.trial = trial.before(id, next?.id) } } } }
                if (aim != spot) { spot = aim; since = t0; if (desk.join != null && aim != "j${desk.join}") desk.join = null } else if (aim.isNotEmpty() && since > 0 && t0 - since > wait) { since = 0L; act?.invoke(); if (aim[0] != 'j') spot = "" } } }
        fun hit(p: Offset): String? { if (desk.drawer || desk.start || desk.over) return null; val f = desk.folder; val list = if (f != null) nowNow.spots.find { it.id == f }?.apps.orEmpty() else nowNow.dock + pages.getOrNull(pager.currentPage).orEmpty().map { it.id }; return list.firstOrNull { desk.hits[it]?.contains(p) == true } }
        val hitNow by rememberUpdatedState(::hit); val homeNow by rememberUpdatedState { p: Offset -> desk.folder == null && !desk.drawer && !desk.start && !desk.over && pager.currentPage < pagesNow && chosen < 0 && !desk.dock.contains(p) && desk.grids[pager.currentPage]?.box?.contains(p) == true }
        val hold = Modifier.pointerInput(Unit) { awaitEachGesture { val d = awaitFirstDown(false, PointerEventPass.Initial); if (d.position.y < 40.dp.toPx() || d.position.y > size.height - 14.dp.toPx()) return@awaitEachGesture
            val id = hitNow(d.position); if (id == null && !homeNow(d.position)) return@awaitEachGesture
            val moved = withTimeoutOrNull(if (desk.edit && id != null) 170L else 420L) { while (true) { val e = awaitPointerEvent(PointerEventPass.Initial); val p = e.changes.firstOrNull { it.id == d.id } ?: return@withTimeoutOrNull true; if (!p.pressed || e.changes.size > 1 || (p.position - d.position).getDistance() > viewConfiguration.touchSlop) return@withTimeoutOrNull true }; true }
            if (moved == true) return@awaitEachGesture
            view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            if (id == null || desk.edit) SoundEngine.play(Fx.SELECT); if (id == null) desk.edit = true else if (!desk.edit) desk.menu = id else { desk.at = d.position; desk.held = id; desk.trial = nowNow }; desk.glide = Float.NaN
            // From here on the finger belongs to the desk: neither the page nor the icon below it hears of it
            while (true) { val e = awaitPointerEvent(PointerEventPass.Initial); val p = e.changes.firstOrNull { it.id == d.id }; e.changes.forEach { it.consume() }; if (p == null || !p.pressed) break
                desk.at = p.position; if (id != null && desk.held == null && (p.position - d.position).getDistance() > viewConfiguration.touchSlop * 1.4f) { desk.menu = null; desk.edit = true; desk.held = id; desk.trial = nowNow } }
            val end = desk.trial; val with = desk.join; if (desk.held != null && end != null) { val f = desk.folder; SoundEngine.play(if (id in end.dock) Fx.DOCK else Fx.PLACE); tools.save(if (with != null && f == null) end.joined(id!!, with, say("Folder", "Folder")) else end) }
            desk.held = null; desk.join = null; scope.launch { delay(90); if (desk.held == null) desk.trial = null } } }

        @Composable fun Face(id: String, size: Dp, spot: HomeSpot? = null) { val app = by[id]; when { spot?.folder == true -> NormalFolder(spot.apps.mapNotNull(by::get), size, kit.tint, desk.join == id); app != null -> NormalIcon(app, size, kit.tint); else -> NormalSign(id, size) } }
        fun nameOf(id: String, spot: HomeSpot? = null) = spot?.takeIf { it.folder }?.name ?: by[id]?.name ?: signName(id)
        fun press(id: String) { if (id.startsWith(FOLDER)) desk.folder = id else if (!desk.edit) when (id) { TO_CINEMA -> t.cinema(); TO_SETTINGS -> t.settings(); else -> by[id]?.let(t.open) } }
        val muted9 = LocalSys.current.muted; val news = if (!kit.badges) emptyMap() else MediaListener.active.filter { n -> !n.isOngoing && n.isClearable && n.packageName !in muted9 && n.key !in Cleared.keys && n.notification.flags and android.app.Notification.FLAG_GROUP_SUMMARY == 0 }.groupingBy { it.packageName }.eachCount()
        @Composable fun Piece(id: String, size: Dp, label: Boolean, order: Int, spot: HomeSpot? = null, inFolder: Boolean = false) {
            val held = desk.held == id; val grow by animateFloatAsState(if (desk.join == id) 1.16f else 1f, spring(.7f, 420f), label = "join"); val touch = remember { MutableInteractionSource() }
            DisposableEffect(id) { onDispose { desk.hits.remove(id) } }
            Column(Modifier.graphicsLayer { alpha = if (held) 0f else 1f; rotationZ = (angle?.value ?: 0f) * if (order % 2 == 0) 1.5f else -1.5f; scaleX = grow; scaleY = grow }, horizontalAlignment = Alignment.CenterHorizontally) {
                Box { Box(Modifier.size(size).onGloballyPositioned { desk.hits[id] = it.boundsInRoot() }.clickable(touch, null) { press(id) }.semantics { contentDescription = nameOf(id, spot) }) { Face(id, size, spot) }
                    if (desk.edit && !inFolder && !(id.startsWith("@") && !id.startsWith(FOLDER) && id !in now.dock)) Box(Modifier.align(Alignment.TopStart).offset((-9).dp, (-9).dp).size(28.dp).clip(CircleShape).clickable { t.save(nowNow.cleared(id)) }.semantics { contentDescription = say("Take off Home: ", "Buang dari Home: ") + nameOf(id, spot) }, Alignment.Center) { Box(Modifier.size(22.dp).clip(CircleShape).background(Color(0xE6D9DBE1)), Alignment.Center) { Box(Modifier.size(10.dp, 2.dp).background(Color(0xFF22252B))) } }
                    if (kit.badges && !desk.edit) { val count = if (spot?.folder == true) spot.apps.sumOf { p -> by[p]?.let { news[it.real] } ?: 0 } else by[id]?.let { news[it.real] } ?: 0; if (count > 0) Box(Modifier.align(Alignment.TopEnd).offset(5.dp, (-5).dp).height(21.dp).widthIn(min = 21.dp).clip(CircleShape).background(if (dot) Color(0xFFD81921) else Color(0xFFF0483E)).padding(horizontal = 5.dp), Alignment.Center) { Text(if (count > 99) "99+" else "$count", color = Color.White, fontSize = 11.5.sp, lineHeight = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1) } }
                    val app = by[id]; if (app != null) OriginMenu(desk.menu == id, app, { if (desk.menu == id) desk.menu = null }, listOfNotNull(t.desk?.window?.let { w -> Deed(say("Open in a window", "Buka dalam tetingkap"), "open") { w(app) } }, Deed(say("Edit Home", "Susun Home"), "brush") { desk.edit = true }, if (inFolder) Deed(say("Take out of the folder", "Keluarkan dari folder"), "open") { t.save(nowNow.before(id, null)) } else Deed(say("Take off Home", "Buang dari Home"), "close") { t.save(nowNow.cleared(id)) }) + t.deeds(app))
                    else if (desk.menu == id) LaunchedEffect(id) { desk.menu = null; desk.edit = true } }
                if (label) Text(nameOf(id, spot), Modifier.padding(top = 6.dp).widthIn(max = size + 28.dp), color = ink, fontSize = (if (phone) 12.5f else 13f).times(kit.word / 100f).sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center, style = TextStyle(shadow = if (dot) null else shade)) } }
        @Composable fun Grid(page: Int, list: List<HomeSpot>, start: Int, f: Fit, m: Modifier) = BoxWithConstraints(m.onGloballyPositioned { val b = it.boundsInRoot(); desk.grids[page] = GridAt(b, it.size.width.toFloat() / f.cols, it.size.height.toFloat() / f.rows, f, start, list.size, icon.value * view.resources.displayMetrics.density) }) {
            val cw = constraints.maxWidth / f.cols; val ch = constraints.maxHeight / f.rows
            list.forEachIndexed { i, s -> key(s.id) { val goal = IntOffset(i % f.cols * cw, i / f.cols * ch); val at by animateIntOffsetAsState(goal, if (calm || !desk.edit) snap() else spring(.84f, 380f), label = "place")
                Box(Modifier.offset { at }.size(with(LocalDensity.current) { cw.toDp() }, with(LocalDensity.current) { ch.toDp() }).padding(top = 6.dp), Alignment.TopCenter) { Piece(s.id, icon, kit.names, i, s) } } } }
        @Composable fun Front(m: Modifier) = Column(m, Arrangement.spacedBy(16.dp)) { if (kit.clock) { if (one) { if (wide) OneClock(t.alerts, true) else { OneHero(t.alerts, Modifier.fillMaxWidth().height(140.dp), true); OneSearch(t.search, Modifier.fillMaxWidth()) } } else if (dot) DotClock(ink, phone, t.alerts) else BigClock(ink, shade, phone, t.alerts) }
            if (kit.stack && widgets.size > 1 && !desk.edit && chosen < 0) WidgetStack(widgets, city) { i, n -> saveWidgets(widgets.toMutableList().also { it[i] = n }) }
            else if (widgets.isNotEmpty()) WidgetGrid(widgets) { widgets.forEachIndexed { i, w -> key(i, w.type) { Box { WidgetView(w, city, i == chosen, { n -> saveWidgets(widgets.toMutableList().also { it[i] = n }) }, { choose(i) }, if (chosen >= 0 || desk.edit) ({ choose(i) }) else null) } } } }
            if (desk.edit) GlassChip(say("Add widget", "Tambah widget"), icon = "plus") { t.gallery() } }

        val clip9 = RoundedCornerShape(dockIcon * iconCorner(kit))
        @Composable fun Dock(upright: Boolean) { val gap = (if (phone) 13.dp else 17.dp) * (kit.dockGap / 100f); val inner = if (phone) 13.dp else 15.dp; val long = if (upright) this@BoxWithConstraints.maxHeight - 60.dp else this@BoxWithConstraints.maxWidth - 40.dp
            // One UI and Nothing OS have no ground under the dock, the others glass. Whatever was chosen for this theme goes before that
            val round = (dockIcon + inner * 2) / 2 * ((if (kit.dockRound < 0) 86 else kit.dockRound) / 100f); val bare = kit.dockBody == 0 || kit.dockBody < 0 && (one || dot)
            val base = if (bare) Modifier else if (kit.dockBody < 0) Modifier.crystal(round) else (if (kit.dockBlur) Modifier.crystal(round) else Modifier.clip(RoundedCornerShape(round))).background((if (ink.luminance() > .5f) Color(0xFF14161C) else Color.White).copy(alpha = kit.dockBody / 100f), RoundedCornerShape(round))
            // On a narrow screen only as many as fit are shown; the others keep their place
            val fits = ((long / (dockIcon + gap)).toInt()).coerceAtLeast(3); val room = minOf(fits, kit.most); val show = if (dock.size <= room) dock else dock.filter { !it.startsWith("@") }.take((room - dock.count { it.startsWith("@") }).coerceAtLeast(0)) + dock.filter { it.startsWith("@") }
            val last = if (phone || !wide || desk.edit || !one) emptyList() else t.recent.filter { it in by && it !in dock }.take(minOf(3, fits - show.size))
            val near by animateFloatAsState(if (desk.glide.isNaN()) 0f else 1f, spring(.8f, 500f), label = "grow"); val step9 = with(LocalDensity.current) { (dockIcon + gap).toPx() }; val lastGlide = remember { floatArrayOf(0f) }
            val pieces: @Composable () -> Unit = { show.forEachIndexed { i, id -> key(id) { Box(Modifier.graphicsLayer { if (near > 0f) { if (!desk.glide.isNaN()) lastGlide[0] = desk.glide; val m = desk.hits[id]?.center; val d = if (m == null) 9f else ((if (upright) m.y else m.x) - lastGlide[0]) / step9; val z = 1f + (magnified(d) - 1f) * near; scaleX = z; scaleY = z; transformOrigin = if (upright) androidx.compose.ui.graphics.TransformOrigin(if (beside == 2) 1f else 0f, .5f) else androidx.compose.ui.graphics.TransformOrigin(.5f, 1f) } }) { Piece(id, dockIcon, false, i) } } }
                // In One UI on a wide screen also the apps used last
                if (last.isNotEmpty()) { last.forEach { p -> key("last$p") { val a = by.getValue(p); Box(Modifier.size(dockIcon).clip(clip9).clickable { t.open(a) }.semantics { contentDescription = a.name + say(", used recently", ", baru digunakan") }) { NormalIcon(a, dockIcon, kit.tint) } } } }
                }
            val grows = kit.grow && !calm; val m = base.onGloballyPositioned { desk.dock = it.boundsInRoot() }.then(if (!grows) Modifier else Modifier.pointerInput(upright) { awaitEachGesture { val d = awaitFirstDown(false, PointerEventPass.Initial); var on = false
                while (true) { val e = awaitPointerEvent(PointerEventPass.Initial); val p = e.changes.firstOrNull { it.id == d.id } ?: break; if (!p.pressed || p.isConsumed || desk.held != null || desk.edit) break; if (!on && (p.position - d.position).getDistance() > viewConfiguration.touchSlop) on = true; if (on) desk.glide = if (upright) desk.dock.top + p.position.y else desk.dock.left + p.position.x }
                desk.glide = Float.NaN } }).padding(inner)
            if (upright) Column(m.widthIn(min = dockIcon).heightIn(min = dockIcon), Arrangement.spacedBy(gap)) { pieces() }
            else { val n = show.size + last.size; val spread = oneWide && bare; Row((if (spread) Modifier.width(minOf(this@BoxWithConstraints.maxWidth - side * 2 + inner * 2, (dockIcon + 46.dp) * n)) else Modifier).then(m).heightIn(min = dockIcon).widthIn(min = dockIcon), if (spread) Arrangement.SpaceBetween else Arrangement.spacedBy(gap)) { pieces() } } }

        // ---- The drawer: it follows the finger, and each identity brings it in its own way ----
        val lift = remember { Animatable(0f) }; val seen by remember { derivedStateOf { lift.value > .003f } }; val high = with(LocalDensity.current) { maxHeight.toPx() }; val far = high * .5f
        LaunchedEffect(desk.drawer, desk.rests) { if (desk.pulls) return@LaunchedEffect; val to = if (desk.drawer && oneNow && !deskNow) 1f else 0f; if (calm) lift.snapTo(to) else lift.animateTo(to, when (skin) { Skin.NOTHING -> spring(1f, 420f); Skin.ORIGINAL -> spring(.95f, 130f); else -> spring(.94f, 260f) }, desk.throws); desk.throws = 0f }
        val ups = Modifier.pointerInput(Unit) { var way = 0f; var up = false; val pace = androidx.compose.ui.input.pointer.util.VelocityTracker(); val free = { desk.folder == null && !desk.drawer && !desk.start && !desk.over && !desk.edit && desk.held == null }
            fun end(v: Float) { if (up) { up = false; desk.pulls = false; desk.throws = -v / far; desk.drawer = lift.value > .42f && v < 900.dp.toPx() || v < -650.dp.toPx(); desk.rests++ } }
            // The lowest edge belongs to Home and the recent apps of the tablet
            detectVerticalDragGestures(onDragStart = { pace.resetTracking(); way = if (it.y > size.height - 26.dp.toPx() || !free()) -9999f else 0f }, onDragEnd = { end(pace.calculateVelocity().y) }, onDragCancel = { end(0f) }) { e, dy -> if (way < -9000f && !up) return@detectVerticalDragGestures; way += dy; pace.addPosition(e.uptimeMillis, e.position)
                if (up) { e.consume(); scope.launch { lift.snapTo((-way / far).coerceIn(0f, 1f)) } }
                else if (way > 70.dp.toPx()) { way = -9999f; e.consume(); if (oneNow || deskNow) { EdgeRule.at = .5f; tools.alerts() } else tools.search() }
                else if (deskNow && way < -60.dp.toPx()) { way = -9999f; e.consume(); desk.start = true }
                else if (oneNow && !deskNow && way < -6.dp.toPx()) { up = true; desk.pulls = true; e.consume() } } }
        // How far the App Library has come in, 0 to 1
        fun library() = if (tall9 || bar9) 0f else (pager.currentPage + pager.currentPageOffsetFraction - (pages.size - 1)).coerceIn(0f, 1f)
        if (desk.edit && desk.held == null) SceneRow(ink, Modifier.align(Alignment.BottomCenter).padding(start = 16.dp, end = 16.dp, bottom = foot + 6.dp).zIndex(5f))
        val softNow = LocalBehind.current; if (!tall9 && !bar9 && softNow != null) Canvas(Modifier.fillMaxSize().graphicsLayer { alpha = library() }) { screenPicture(softNow, Offset.Zero, size.width, size.height); drawRect(Color.Black.copy(alpha = .12f)) }
        Box(Modifier.fillMaxSize().then(ups).then(hold)) {
            val behind by animateFloatAsState(if (desk.folder != null || desk.over) 1f else 0f, tween(if (calm) 0 else 240), label = "folder")
            Box(Modifier.fillMaxSize().graphicsLayer { val s = 1f - .05f * behind; scaleX = s; scaleY = s; alpha = 1f - behind; val l = lift.value; if (l > 0f) { alpha *= (1f - l * 2.5f).coerceIn(0f, 1f); when (skin) { Skin.NOTHING -> translationY = -(l * 6).roundToInt() * 7.dp.toPx(); Skin.ORIGINAL -> { translationY = -size.height * .10f * l; rotationX = 12f * l; cameraDistance = 14f; scaleX *= 1f - .05f * l; scaleY *= 1f - .05f * l }; else -> translationY = -size.height * .16f * l } } }) {
                QuietWhile { pager.isScrollInProgress }
                HorizontalPager(pager, Modifier.fillMaxSize(), beyondViewportPageCount = 1, userScrollEnabled = desk.held == null, key = { it }) { page ->
                    if (page >= pages.size) Library(apps, facts, kind, kit.tint, foot, top, phone, ink, desk.edit) { t.open(it) }
                    else if (page == 0) { if (oneWide) Column(Modifier.fillMaxSize().padding(start = sideL, end = sideR, top = top + 20.dp, bottom = foot)) {
                            // As on a tablet of that kind: weather and calendar, a line to search with, then the apps
                            if (panel || desk.edit) { Row(Modifier.fillMaxWidth().height(178.dp), Arrangement.spacedBy(24.dp)) { if (kit.clock) { OneHero(t.alerts, Modifier.weight(1f).fillMaxHeight(), false); OneMonth(Modifier.width(236.dp).fillMaxHeight()) }
                                if (widgets.isNotEmpty() || desk.edit) Column(Modifier.then(if (kit.clock) Modifier.width(300.dp) else Modifier.weight(1f)).fillMaxHeight().verticalScroll(rememberScrollState(), flingBehavior = rememberGlide()), Arrangement.spacedBy(12.dp)) { if (desk.edit) GlassChip(say("Add widget", "Tambah widget"), icon = "plus") { t.gallery() }; if (kit.stack && widgets.size > 1 && !desk.edit && chosen < 0) WidgetStack(widgets, city) { i, n -> saveWidgets(widgets.toMutableList().also { it[i] = n }) } else WidgetGrid(widgets) { widgets.forEachIndexed { i, w -> key(i, w.type) { Box { WidgetView(w, city, i == chosen, { n -> saveWidgets(widgets.toMutableList().also { it[i] = n }) }, { choose(i) }, if (chosen >= 0 || desk.edit) ({ choose(i) }) else null) } } } } } }; Spacer(Modifier.height(22.dp)) }
                            OneSearch(t.search, Modifier.fillMaxWidth()); Spacer(Modifier.height(20.dp)); Grid(0, pages[0], 0, firstFit, Modifier.fillMaxWidth().weight(1f)) }
                        else if (wide && bar9) Row(Modifier.fillMaxSize().padding(start = 22.dp, end = 22.dp, top = top, bottom = foot)) { Grid(0, pages[0], 0, firstFit, Modifier.weight(1f).fillMaxHeight()); if (panelWide > 0.dp) { Spacer(Modifier.width(gapWide)); Front(Modifier.width(panelWide).fillMaxHeight().verticalScroll(rememberScrollState(), flingBehavior = rememberGlide())) } }
                        else if (wide) Row(Modifier.fillMaxSize().padding(start = sideL, end = sideR, top = top, bottom = foot)) { if (panelWide > 0.dp) { Front(Modifier.width(panelWide).heightIn(max = ((gridAll - clockHigh + 12.dp) / 180.dp).toInt().let { r -> if (r < 1 && kit.clock) clockHigh - 16.dp else clockHigh + 180.dp * r.coerceAtLeast(1) - 6.dp }).verticalScroll(rememberScrollState(), flingBehavior = rememberGlide())); Spacer(Modifier.width(gapWide)) }; Grid(0, pages[0], 0, firstFit, Modifier.weight(1f).fillMaxHeight()) }
                        else Column(Modifier.fillMaxSize().padding(start = side, end = side, top = top, bottom = foot)) { if (panel) { val d = LocalDensity.current; Box(Modifier.fillMaxWidth().heightIn(max = aboveMost).verticalScroll(rememberScrollState(), flingBehavior = rememberGlide())) { Front(Modifier.fillMaxWidth().padding(horizontal = 8.dp).onGloballyPositioned { val h = with(d) { it.size.height.toDp() }; if (h != panelHigh) panelHigh = h }) }; Spacer(Modifier.height(14.dp)) }; Grid(0, pages[0], 0, firstFit, Modifier.fillMaxWidth().weight(1f)) } }
                    else Grid(page, pages[page], firstFit.count + (page - 1) * moreFit.count, moreFit, Modifier.fillMaxSize().padding(start = sideL, end = sideR, top = top, bottom = foot))
                }
                // ---- The line at the top ----
                Row((if (!phone) Modifier.align(Alignment.BottomCenter).padding(bottom = foot - 26.dp) else Modifier).fillMaxWidth().padding(horizontal = if (phone) 16.dp else 28.dp, vertical = 6.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                    val time = rememberTime(); if (LocalTop.current > 0.dp) Spacer(Modifier.width(1.dp)) else StatusMarks(String.format("%02d:%02d", time.hour, time.minute), ink, Modifier.clip(RoundedCornerShape(16.dp)).clickable(onClickLabel = tr("Control Center"), onClick = t.controls).padding(horizontal = 10.dp, vertical = 9.dp))
                    AnimatedVisibility(desk.edit, enter = fadeIn() + scaleIn(), exit = fadeOut() + scaleOut()) { Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { if (pages.size > 1) GlassChip(say("All pages", "Semua halaman"), icon = "layers") { desk.over = true }; GlassChip(say("Done", "Siap"), icon = "check") { desk.edit = false } } } }
                // ---- Pages and search, then the dock ----
                Column(Modifier.align(Alignment.BottomCenter).graphicsLayer { val b = library(); translationY = 190.dp.toPx() * b }.padding(bottom = if (bar9) 0.dp else if (phone) 12.dp else 14.dp), Arrangement.spacedBy(14.dp), Alignment.CenterHorizontally) {
                    if (tall9 || bar9) Row(Modifier.height(12.dp).semantics(mergeDescendants = true) { contentDescription = say("Page ", "Halaman ") + "${pager.currentPage + 1} / ${pages.size}" }, Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { repeat(pages.size) { i -> Box(Modifier.size(if (pager.currentPage == i) 8.dp else 7.dp).clip(CircleShape).background(if (dot && pager.currentPage == i) Color(0xFFD81921) else ink.copy(alpha = if (pager.currentPage == i) 1f else .45f))) } }
                    else Row(Modifier.height(34.dp).crystal(17.dp).clickable(onClickLabel = tr("Search apps"), onClick = t.search).padding(horizontal = 14.dp).semantics(mergeDescendants = true) { contentDescription = tr("Search apps") }, Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { LineIcon("search", ink, 15.dp)
                        repeat(pages.size + 1) { i -> val on = pager.currentPage == i; if (i == pages.size) Box(Modifier.size(9.dp)) { Column(verticalArrangement = Arrangement.spacedBy(1.5.dp)) { repeat(2) { Row(horizontalArrangement = Arrangement.spacedBy(1.5.dp)) { repeat(2) { Box(Modifier.size(3.7.dp).clip(RoundedCornerShape(1.2.dp)).background(ink.copy(alpha = if (on) 1f else .42f))) } } } } } else Box(Modifier.size(7.dp).clip(CircleShape).background(ink.copy(alpha = if (on) 1f else .42f))) } }
                    if (bar9) t.desk?.let { d -> Taskbar(dockIcon, ink, Modifier.onGloballyPositioned { desk.dock = it.boundsInRoot() }, desk.start, { desk.start = !desk.start }, t.search, t.controls, t.alerts, d) { dock.forEachIndexed { i, id -> key(id) { Piece(id, dockIcon, false, i) } }; val last = t.recent.filter { it in by && it !in dock }.take(6); if (last.isNotEmpty() && !desk.edit) { Box(Modifier.size(1.dp, 26.dp).background(ink.copy(alpha = .2f))); last.forEach { p -> key("last$p") { val a = by.getValue(p); Box(Modifier.size(dockIcon).clickable { t.open(a) }.semantics { contentDescription = a.name + say(", used recently", ", baru digunakan") }) { NormalIcon(a, dockIcon, kit.tint) } } } } } }
                    else if (beside == 0) Dock(false) }
                if (beside > 0) Box(Modifier.align(if (beside == 1) Alignment.CenterStart else Alignment.CenterEnd).padding(horizontal = 14.dp)) { Dock(true) }
            }
            if (desk.start && bar9) Box(Modifier.fillMaxSize().clickable(remember { MutableInteractionSource() }, null) { desk.start = false })
            AnimatedVisibility(desk.start && bar9, Modifier.align(Alignment.BottomStart).padding(start = 12.dp, bottom = dockIcon + 30.dp, top = 12.dp), enter = fadeIn(tween(140)) + androidx.compose.animation.slideInVertically(spring(.88f, 420f)) { it / 6 }, exit = fadeOut(tween(120)) + androidx.compose.animation.slideOutVertically(tween(150)) { it / 8 }) { t.desk?.let { d -> StartMenu(apps, dock.mapNotNull(by::get), t.recent.mapNotNull(by::get), kind, ink, d, t.deeds, { a -> desk.start = false; t.open(a) }, t.settings, { desk.start = false }, Modifier.heightIn(max = 620.dp)) } }
            AnimatedVisibility(desk.over, enter = fadeIn(tween(180)) + scaleIn(spring(.86f, 340f), .9f), exit = fadeOut(tween(140)) + scaleOut(tween(150), .94f)) { BackHandler { desk.over = false }
                PagesOverview(pages.map { p -> p.map { s -> @Composable { z: Dp -> Face(s.id, z, s) } } }, pager.currentPage, ink, { i -> desk.over = false; scope.launch { pager.scrollToPage(i) } }, { a, b -> val list = pages.toMutableList().apply { val x = this[a]; this[a] = this[b]; this[b] = x }.flatten().iterator(); val seen = spots.map { it.id }.toSet(); t.save(nowNow.copy(spots = nowNow.spots.map { if (it.id in seen) list.next().let { n -> nowNow.spots.first { o -> o.id == n.id } } else it })) }) { desk.over = false } }
            if (seen && tall9 && !bar9) Box(Modifier.fillMaxSize().rises(skin) { lift.value }) {
                OneDrawer(apps, kit.tint, phone, ink, { a -> (if (a.pkg in now.off) listOf(Deed(say("Put on Home", "Letak di Home"), "plus") { t.save(nowNow.before(a.pkg, null)) }) else emptyList()) + t.deeds(a) }, { a -> t.open(a) }) { desk.drawer = false } }
            // ---- An open folder ----
            val lastFolder = remember { mutableStateOf<String?>(null) }; if (desk.folder != null) SideEffect { lastFolder.value = desk.folder }
            AnimatedVisibility(desk.folder != null, enter = fadeIn(tween(200)) + scaleIn(spring(.82f, 330f), .72f), exit = fadeOut(tween(160)) + scaleOut(tween(180), .8f)) { val f = now.spots.find { it.id == (desk.folder ?: lastFolder.value) }; LaunchedEffect(f == null) { if (f == null) desk.folder = null }
                BackHandler(desk.folder != null) { desk.folder = null }
                if (f != null) Column(Modifier.fillMaxSize().clickable(remember { MutableInteractionSource() }, null) { desk.folder = null }.imePadding(), Arrangement.Center, Alignment.CenterHorizontally) { var name by remember(f.id) { mutableStateOf(f.name) }; val focus = LocalFocusManager.current
                    BasicTextField(name, { name = it.take(30) }, Modifier.widthIn(max = 420.dp).semantics { contentDescription = say("Name of the folder", "Nama folder") }, textStyle = TextStyle(ink, if (phone) 30.sp else 34.sp, FontWeight.SemiBold, textAlign = TextAlign.Center, shadow = shade), singleLine = true, cursorBrush = SolidColor(ink), keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = KeyboardActions { focus.clearFocus(); t.save(nowNow.named(f.id, name.trim())) })
                    DisposableEffect(f.id) { onDispose { val was = nowNow.spots.find { it.id == f.id }; if (was != null && name.trim() != was.name) tools.save(nowNow.named(f.id, name.trim())) } }
                    Spacer(Modifier.height(22.dp)); val list = f.apps.filter(by::containsKey)
                    Box(Modifier.crystal(46.dp).onGloballyPositioned { desk.sheet = it.boundsInRoot() }.clickable(remember { MutableInteractionSource() }, null) {}.padding(if (phone) 20.dp else 30.dp)) {
                        val col = if (list.size > 9 && !phone) 4 else 3; LazyVerticalGrid(GridCells.Fixed(col), Modifier.width((icon + 36.dp) * col).heightIn(min = icon * 2.2f, max = (icon + 52.dp) * 3 + 10.dp), userScrollEnabled = desk.held == null, flingBehavior = rememberGlide(), verticalArrangement = Arrangement.spacedBy(20.dp)) { items(list, key = { it }) { id -> Box(Modifier.animateItem().fillMaxWidth().padding(top = 8.dp), Alignment.Center) { Piece(id, icon, true, list.indexOf(id), inFolder = true) } } } } } }
            // ---- The icon under the finger ----
            desk.held?.let { id -> if (desk.trial != null) { val s = icon * 1.12f; val half = with(LocalDensity.current) { s.toPx() / 2 }; Box(Modifier.offset { IntOffset((desk.at.x - half).roundToInt(), (desk.at.y - half).roundToInt()) }.graphicsLayer { alpha = .94f; shadowElevation = 18f; shape = RoundedCornerShape(24); clip = false }.size(s)) { Face(id, s, now.spots.find { it.id == id }) } } }
        }
    }
}

@Composable
private fun BigClock(ink: Color, shade: Shadow?, phone: Boolean, press: () -> Unit) { val kit = LocalKit.current; val n = rememberTime(); val place = if (malay) java.util.Locale("ms", "MY") else java.util.Locale.ENGLISH
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).clickable(onClickLabel = tr("Notifications"), onClick = press).padding(vertical = 2.dp), horizontalAlignment = if (phone) Alignment.CenterHorizontally else Alignment.Start) {
        Text(String.format("%02d:%02d", n.hour, n.minute), color = ink, fontSize = (if (phone) 84 else 100).times(kit.clockSize / 100f).sp, fontFamily = rememberFont("Inter", kit.weight(CinematicThemeEngine.now)), letterSpacing = (-3).sp, lineHeight = (if (phone) 88 else 104).times(kit.clockSize / 100f).sp, maxLines = 1, softWrap = false, style = TextStyle(shadow = shade))
        Text(n.format(java.time.format.DateTimeFormatter.ofPattern("EEEE, d MMMM", place)), color = ink, fontSize = if (phone) 17.sp else 20.sp, fontWeight = FontWeight.Medium, style = TextStyle(shadow = shade)) } }

/** Nothing OS: the time in dots, the date below it behind a red point. It is as high as the other clock. */
@Composable
private fun DotClock(ink: Color, phone: Boolean, press: () -> Unit) { val kit = LocalKit.current; val n = rememberTime(); val place = if (malay) java.util.Locale("ms", "MY") else java.util.Locale.ENGLISH; @Composable fun fix(v: Float) = with(LocalDensity.current) { v.dp.toSp() }
    Box(Modifier.fillMaxWidth().height(if (phone) 126.dp else 144.dp).clip(RoundedCornerShape(24.dp)).clickable(onClickLabel = tr("Notifications"), onClick = press)) {
        Text(String.format("%02d:%02d", n.hour, n.minute), Modifier.align(if (phone) Alignment.TopCenter else Alignment.TopStart).wrapContentHeight(Alignment.CenterVertically, true).height(if (phone) 92.dp else 108.dp), color = ink, fontFamily = rememberFont("Doto", kit.weight(Skin.NOTHING)), fontSize = fix((if (phone) 84f else 102f) * minOf(kit.clockSize, 108) / 100f), lineHeight = fix(if (phone) 88f else 104f), maxLines = 1, softWrap = false)
        Row(Modifier.align(if (phone) Alignment.BottomCenter else Alignment.BottomStart).padding(bottom = 6.dp, start = if (phone) 0.dp else 8.dp), horizontalArrangement = Arrangement.spacedBy(9.dp), verticalAlignment = Alignment.CenterVertically) { Box(Modifier.size(7.dp).clip(CircleShape).background(Color(0xFFD81921))); Text(n.format(java.time.format.DateTimeFormatter.ofPattern("EEEE, d MMMM", place)).uppercase(place), color = ink.copy(alpha = .86f), fontSize = fix(if (phone) 14f else 15.5f), lineHeight = fix(20f), letterSpacing = fix(1f), fontWeight = FontWeight.Medium, maxLines = 1) } } }

/** One widget at a time; a swipe shows the next. */
@Composable
private fun WidgetStack(list: List<HomeWidget>, city: String, save: (Int, HomeWidget) -> Unit) { val at = rememberPagerState { list.size }; val ink = MaterialTheme.colorScheme.onBackground
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) { HorizontalPager(at, Modifier.fillMaxWidth(), pageSpacing = 12.dp) { i -> WidgetGrid(listOf(list[i])) { Box { WidgetView(list[i], city, false, { n -> save(i, n) }, {}, null) } } }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { repeat(list.size) { i -> Box(Modifier.size(6.dp).clip(CircleShape).background(ink.copy(alpha = if (at.currentPage == i) .95f else .35f))) } } } }
/** All pages of Home as small pictures: a press goes there, the arrows move a page. The first page holds clock and widgets and stays the first. */
@Composable
private fun PagesOverview(pages: List<List<@Composable (Dp) -> Unit>>, now: Int, ink: Color, go: (Int) -> Unit, swap: (Int, Int) -> Unit, close: () -> Unit) = Box(Modifier.fillMaxSize().clickable(remember { MutableInteractionSource() }, null, onClick = close), Alignment.Center) {
    LazyVerticalGrid(GridCells.Adaptive(250.dp), Modifier.widthIn(max = 1080.dp).padding(24.dp), horizontalArrangement = Arrangement.spacedBy(18.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) { items(pages.size) { i -> Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(Modifier.fillMaxWidth().height(170.dp).crystal(24.dp).then(if (i == now) Modifier.border(2.dp, ink, RoundedCornerShape(24.dp)) else Modifier).clickable { go(i) }.semantics { contentDescription = say("Page ", "Halaman ") + (i + 1) }.padding(16.dp), Arrangement.spacedBy(8.dp)) { pages[i].take(28).chunked(7).forEach { r -> Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) { r.forEach { it(25.dp) } } } }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) { if (i > 1) GlassChip("‹") { swap(i, i - 1) }; Say("${i + 1}", 15, ink); if (i in 1 until pages.lastIndex) GlassChip("›") { swap(i, i + 1) } } } } } }

/** All apps in groups. The first three of a group open at once, the small ones show the whole group. */
@Composable
private fun Library(apps: List<App>, facts: AppFacts, kind: (App) -> String, style: Int, foot: Dp, top: Dp, phone: Boolean, ink: Color, edit: Boolean, open: (App) -> Unit) {
    var typed by remember { mutableStateOf("") }; var list by remember { mutableStateOf(false) }; var group by remember { mutableStateOf<Pair<String, List<App>>?>(null) }; val focus = LocalFocusManager.current
    val hour = java.time.LocalTime.now().hour; val groups = remember(apps, facts, hour) { val often = oftenNow(Helpers.often, hour, 12).mapNotNull { p -> apps.find { it.pkg == p } }; val fresh = apps.filter { (facts.apps[it.pkg]?.installed ?: 0L) > 0 }.sortedByDescending { facts.apps[it.pkg]!!.installed }.take(12); val by = apps.groupBy(kind)
        (listOf(say("Often used now", "Kerap guna waktu ini") to often, say("Recently added", "Baru ditambah") to fresh) + listOf("social" to say("Social", "Sosial"), "video" to say("Movies", "Filem"), "music" to say("Music", "Muzik"), "game" to say("Games", "Permainan"), "photo" to say("Photos", "Gambar"), "work" to say("Work", "Kerja"), "news" to say("News", "Berita"), "maps" to say("Maps", "Peta"), "other" to say("Others", "Lain-lain")).map { (k, n) -> n to by[k].orEmpty() }).filter { it.second.isNotEmpty() } }
    BackHandler(list || group != null) { if (group != null) group = null else { list = false; typed = ""; focus.clearFocus() } }
    Box(Modifier.fillMaxSize().padding(top = top, start = if (phone) 14.dp else 60.dp, end = if (phone) 14.dp else 60.dp)) {
        Column(Modifier.fillMaxSize(), Arrangement.spacedBy(18.dp), Alignment.CenterHorizontally) {
            Row(Modifier.widthIn(max = 640.dp).fillMaxWidth().height(48.dp).crystal(24.dp).padding(horizontal = 16.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { LineIcon("search", ink, 18.dp)
                Box(Modifier.weight(1f)) { if (typed.isEmpty()) Say(say("App Library", "Pustaka App"), 16, ink.copy(alpha = .8f)); BasicTextField(typed, { typed = it; list = true }, Modifier.fillMaxWidth().semantics { contentDescription = tr("Search apps") }, textStyle = TextStyle(ink, 16.sp), singleLine = true, cursorBrush = SolidColor(ink), keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go), keyboardActions = KeyboardActions { findApps(apps, typed).firstOrNull()?.let(open) }) }
                Box(Modifier.size(36.dp).clip(CircleShape).clickable { if (list) { list = false; typed = ""; focus.clearFocus() } else list = true }.semantics { contentDescription = if (list) say("Groups", "Kumpulan") else say("From A to Z", "Dari A hingga Z") }, Alignment.Center) { LineIcon(if (list) "close" else "text", ink, 18.dp) } }
            if (list) { val found = if (typed.isBlank()) apps.sortedBy { it.name.lowercase() } else findApps(apps, typed)
                LazyColumn(Modifier.widthIn(max = 640.dp).fillMaxWidth().weight(1f).crystal(30.dp), contentPadding = PaddingValues(vertical = 10.dp), flingBehavior = rememberGlide()) { if (found.isEmpty()) item { Say(tr("No matches."), 15, ink, Modifier.padding(20.dp)) }
                    items(found, key = { it.pkg }) { a -> Row(Modifier.fillMaxWidth().clickable { open(a) }.padding(horizontal = 18.dp, vertical = 8.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) { NormalIcon(a, 46.dp, style); Say(a.name, 16, ink) } } }; Spacer(Modifier.height(if (WindowInsets.ime.getBottom(LocalDensity.current) > 0) 0.dp else foot - 18.dp)) }
            else LazyVerticalGrid(GridCells.Adaptive(if (phone) 160.dp else 206.dp), Modifier.fillMaxWidth().weight(1f), contentPadding = PaddingValues(bottom = foot), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(18.dp), flingBehavior = rememberGlide()) { items(groups, key = { it.first }) { g -> val s = if (phone) 60.dp else 72.dp
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(9.dp)) { Column(Modifier.crystal(40.dp).padding(if (phone) 14.dp else 18.dp), Arrangement.spacedBy(14.dp)) { val few = g.second.size <= 4
                    repeat(2) { r -> Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) { repeat(2) { q -> val i = r * 2 + q; if (i == 3 && !few) Box(Modifier.size(s).clip(RoundedCornerShape(16.dp)).clickable { group = g }.semantics { contentDescription = g.first }, Alignment.Center) { Column(verticalArrangement = Arrangement.spacedBy(s * .1f)) { repeat(2) { y -> Row(horizontalArrangement = Arrangement.spacedBy(s * .1f)) { repeat(2) { x -> Box(Modifier.size(s * .42f)) { g.second.getOrNull(3 + y * 2 + x)?.let { NormalIcon(it, s * .42f, if (style == 4) 0 else style) } } } } } } }
                        else Box(Modifier.size(s)) { g.second.getOrNull(i)?.let { a -> Box(Modifier.clip(RoundedCornerShape(s * .235f)).clickable { open(a) }.semantics { contentDescription = a.name }) { NormalIcon(a, s, style) } } } } } } }
                    Say(g.first, 14, ink) } } }
        }
        AnimatedVisibility(group != null, enter = fadeIn(tween(180)) + scaleIn(spring(.84f, 340f), .8f), exit = fadeOut(tween(140))) { val g = remember { group }; val shown = group ?: g; if (shown != null) Box(Modifier.fillMaxSize().clickable(remember { MutableInteractionSource() }, null) { group = null }.padding(bottom = foot), Alignment.Center) {
            Column(Modifier.widthIn(max = 620.dp).crystal(44.dp).background(MaterialTheme.colorScheme.background.copy(alpha = .55f)).clickable(remember { MutableInteractionSource() }, null) {}.padding(24.dp), Arrangement.spacedBy(16.dp)) { Say(shown.first, 22, ink, weight = FontWeight.SemiBold)
                LazyVerticalGrid(GridCells.Adaptive(if (phone) 78.dp else 104.dp), Modifier.heightIn(max = 460.dp), verticalArrangement = Arrangement.spacedBy(16.dp), flingBehavior = rememberGlide()) { items(shown.second, key = { it.pkg }) { a -> Column(Modifier.clip(RoundedCornerShape(16.dp)).clickable { open(a) }.padding(4.dp), Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally) { NormalIcon(a, if (phone) 58.dp else 68.dp, style); Say(a.name, 12.5f, ink) } } } } } }
    }
}

/** A short greeting. Only when it is switched on, and only when the launcher starts. */
object Hello { var show by mutableStateOf(false); var said = false }
@Composable
fun HelloLayer(on: Boolean) { LaunchedEffect(Unit) { if (on && !Hello.said) Hello.show = true; Hello.said = true }
    LaunchedEffect(Hello.show) { if (Hello.show) { delay(1250); Hello.show = false } }
    AnimatedVisibility(Hello.show, enter = fadeIn(tween(260)), exit = fadeOut(tween(420))) { Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).clickable(remember { MutableInteractionSource() }, null) { Hello.show = false }, Alignment.Center) { Text("Hello", color = MaterialTheme.colorScheme.onBackground, fontSize = 92.sp, fontWeight = FontWeight.Light, letterSpacing = (-2).sp) } } }

// ---- Settings ----

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NormalPage(h: SetHost) { val n = h.prefs.normal; val l = LocalLook.current; val t = tintOf(Tone.FOLLOW)
    SetGroup(say("Which Home", "Pilihan Home"), SetKind.OWN, say("Both Homes wear the theme that is on. Normal starts at once, without a film. Cinematic is the Home you know; nothing in it changes.", "Kedua-dua Home ikut tema yang dipilih. Normal terus masuk tanpa pembukaan. Cinematic ialah Home yang awak kenal; tiada apa di dalamnya berubah.")) {
        val at = if (!n.on) 2 else if (n.desk) 1 else 0
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), Arrangement.spacedBy(12.dp)) { listOf(Triple("Home Normal", say("Icons, dock, widgets", "Ikon, dok, widget"), 0), Triple("Desktop", say("Taskbar, start menu", "Bar tugas, menu mula"), 1), Triple("Home Cinematic", say("Tabs, aircond, films", "Tab, aircond, filem"), 2)).forEach { (name, note, i) -> val here = at == i
            Column(Modifier.weight(1f).clip(RoundedCornerShape(24.dp)).background(t.ink.copy(alpha = if (here) .16f else .07f)).then(if (here) Modifier.borderOf(t.accent) else Modifier).clickable { h.normal(n.copy(on = i < 2, desk = if (i < 2) i == 1 else n.desk)) }.padding(12.dp), Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) { HomeSketch(i, t.ink, Modifier.fillMaxWidth().aspectRatio(1.7f)); Say(name, 15, t.ink, weight = FontWeight.SemiBold); Say(note, 12, t.ink.copy(alpha = .7f)) } } } }
    val w = remember(h.prefs.works) { Works.decode(h.prefs.works) }; var fresh by remember { mutableStateOf("") }
    SetGroup(say("Workspaces", "Ruang kerja"), SetKind.OWN, say("Each has its own order of apps, folders and dock. Up to eight.", "Setiap satu ada susunan app, folder dan dok sendiri. Paling banyak lapan.")) { w.names.sorted().forEach { x -> PanelRow(workName(x), if (x == w.now) say("On now", "Sedang digunakan") else say("Press to go there", "Tekan untuk ke situ"), end = { if (x != w.now && x.isNotEmpty()) Box(Modifier.size(40.dp).clip(CircleShape).clickable { h.works(w.minus(x)) }.semantics { contentDescription = say("Remove ", "Padam ") + workName(x) }, Alignment.Center) { LineIcon("close", t.soft, 17.dp) } else if (x == w.now) LineIcon("check", t.accent, 18.dp) }) { if (x != w.now) h.work(x) } }
        if (w.names.size < 8) Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { Box(Modifier.weight(1f).height(46.dp).clip(CircleShape).background(t.ink.copy(alpha = .08f)).padding(horizontal = 18.dp), Alignment.CenterStart) { if (fresh.isEmpty()) Say(say("Name, for example Work", "Nama, contohnya Kerja"), 15, t.soft); BasicTextField(fresh, { fresh = it.take(24) }, Modifier.fillMaxWidth().semantics { contentDescription = say("Name of the workspace", "Nama ruang kerja") }, textStyle = TextStyle(t.ink, 15.sp), singleLine = true, cursorBrush = SolidColor(t.ink)) }; GlassChip(say("Add", "Tambah"), icon = "plus") { if (fresh.isNotBlank()) { h.works(w.plus(fresh.trim())); fresh = "" } } } }
    SetGroup { PanelRow(say("App pairs and shortcuts", "Pasangan app dan pintasan"), say("Two apps with one press, links, settings pages", "Dua app sekali tekan, pautan, halaman tetapan")) { h.go("entries") } }
    SetGroup(say("Icons and dock", "Ikon dan dok"), SetKind.OWN, say("Kept for each theme.", "Disimpan bagi setiap tema.")) { val ex = h.apps.take(6); Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), Arrangement.SpaceEvenly) { ex.forEach { NormalIcon(it, 54.dp, LocalKit.current.tint) } }
        PanelRow(say("Icon Studio", "Studio Ikon"), say("Collections, packs, size, single icons", "Koleksi, pek, saiz, ikon satu-satu")) { h.go("icons") }; PanelRow(say("Dock", "Dok"), say("Size, place, spacing, ground", "Saiz, kedudukan, jarak, latar")) { h.go("dock") } }
    SetGroup(say("Page", "Halaman"), SetKind.OWN, say("Hold an icon to move it, onto another one to make a folder. Hold an empty place to arrange everything.", "Tekan lama ikon untuk alihkan, letak atas ikon lain untuk buat folder. Tekan lama tempat kosong untuk susun semua.")) {
        PanelSwitch(say("Clock on the first page", "Jam di halaman pertama"), "", h.kit.clock) { h.kit(h.kit.copy(clock = it)) }; PanelSwitch(say("Number of new messages on icons", "Lencana mesej baru pada ikon"), say("From the tablet's notifications", "Daripada notifikasi tablet"), h.kit.badges) { h.kit(h.kit.copy(badges = it)) }; PanelSwitch(say("Widgets in one stack", "Widget bertindan"), say("One at a time, swipe for the next", "Satu pada satu masa, leret untuk seterusnya"), h.kit.stack) { h.kit(h.kit.copy(stack = it)) }
        PanelChoice(say("Columns", "Lajur"), listOf(say("Automatic", "Automatik")) + (3..12).map { "$it" }, if (h.kit.cols < 3) 0 else h.kit.cols - 2) { h.kit(h.kit.copy(cols = if (it == 0) 0 else it + 2)) }; PanelChoice(say("Rows", "Baris"), listOf(say("Automatic", "Automatik")) + (1..8).map { "$it" }, h.kit.rows) { h.kit(h.kit.copy(rows = it)) }
        PanelRow(say("Hidden apps", "App tersembunyi"), "${h.prefs.hidden.size}") { h.leave("hidden") }
        PanelRow(say("Arrange anew", "Susun semula dari awal"), say("Order, folders and dock as at first", "Susunan, folder dan dok seperti asal")) { h.normal(n.copy(spots = emptyList(), dock = emptyList(), off = emptySet(), made = false)) } }
    SetGroup(say("Greeting", "Sapaan"), SetKind.OWN) { PanelSwitch("Hello", say("Short, only when the launcher starts", "Ringkas, hanya semasa launcher bermula"), n.hello) { h.normal(n.copy(hello = it)) }; PanelRow(say("Preview", "Pratonton"), "Hello") { Hello.show = true } }
}
private fun Modifier.borderOf(c: Color) = border(2.5.dp, c, RoundedCornerShape(24.dp))
/** A small drawing of each Home. */
@Composable
private fun HomeSketch(which: Int, ink: Color, m: Modifier) = androidx.compose.foundation.Canvas(m.clip(RoundedCornerShape(14.dp)).background(ink.copy(alpha = .10f))) { val w = size.width; val h = size.height; val r = androidx.compose.ui.geometry.CornerRadius(w * .02f)
    fun box(x: Float, y: Float, a: Float, b: Float, o: Float, c: androidx.compose.ui.geometry.CornerRadius = r) = drawRoundRect(ink.copy(alpha = o), Offset(w * x, h * y), androidx.compose.ui.geometry.Size(w * a, h * b), c)
    if (which == 1) { repeat(4) { y -> repeat(5) { x -> box(.04f + x * .1f, .08f + y * .19f, .058f, .058f * w / h, .62f) } }; box(.7f, .08f, .25f, .2f, .5f); box(.7f, .33f, .25f, .3f, .4f); box(0f, .87f, 1f, .13f, .3f, androidx.compose.ui.geometry.CornerRadius(0f)); repeat(5) { x -> box(.03f + x * .07f, .9f, .045f, .045f * w / h, .8f) } }
    else if (which == 0) { box(.05f, .1f, .24f, .14f, .8f); box(.05f, .3f, .11f, .2f, .4f); box(.18f, .3f, .11f, .2f, .4f); box(.05f, .55f, .24f, .2f, .4f); repeat(3) { y -> repeat(6) { x -> box(.36f + x * .102f, .1f + y * .22f, .062f, .062f * w / h, .62f) } }; box(.27f, .82f, .46f, .13f, .32f, androidx.compose.ui.geometry.CornerRadius(h * .05f)) }
    else { box(.05f, .07f, .4f, .08f, .5f, androidx.compose.ui.geometry.CornerRadius(h * .04f)); box(.3f, .3f, .4f, .34f, .3f); box(.05f, .72f, .22f, .08f, .6f, androidx.compose.ui.geometry.CornerRadius(h * .04f)); box(.05f, .85f, .38f, .09f, .6f, androidx.compose.ui.geometry.CornerRadius(h * .04f)); box(.62f, .85f, .33f, .09f, .6f, androidx.compose.ui.geometry.CornerRadius(h * .04f)) } }

/** How the drawer comes: One UI lets it float up, Nothing OS opens it dot by dot, CinematicOS draws it up behind a line of light. */
private fun Modifier.rises(skin: Skin, at: () -> Float): Modifier = when (skin) {
    Skin.NOTHING -> sieved { (at() - .15f) / .82f }
    Skin.ORIGINAL -> drawWithContent { val l = at(); if (l > .995f) drawContent() else { val y = (1f - l) * size.height; clipRect(top = y) { translate(top = y * .06f) { this@drawWithContent.drawContent() } }
        val glow = 46.dp.toPx(); drawRect(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color.Transparent, Color(0x66FFB867), Color.Transparent), y - glow, y + glow), Offset(0f, y - glow), androidx.compose.ui.geometry.Size(size.width, glow * 2)); drawRect(Color(0xFFFFE3B8), Offset(0f, y - 1.dp.toPx()), androidx.compose.ui.geometry.Size(size.width, 2.dp.toPx())) } }
    else -> graphicsLayer { val l = at(); alpha = ((l - .3f) * 1.8f).coerceIn(0f, 1f); translationY = size.height * .30f * (1f - l) } }
/** Only what lies in the dots of a sieve is seen; at 1 they have grown together. */
fun Modifier.sieved(at: () -> Float): Modifier = graphicsLayer { compositingStrategy = if (at() < .98f) androidx.compose.ui.graphics.CompositingStrategy.Offscreen else androidx.compose.ui.graphics.CompositingStrategy.Auto }.drawWithContent { drawContent(); val l = at().coerceIn(0f, 1f); if (l < .98f) drawRect(DotSieve.of((l * 14).roundToInt(), 22.dp.toPx().roundToInt()), blendMode = androidx.compose.ui.graphics.BlendMode.DstIn) }
/** A tile with one dot, for each step of its size. */
private object DotSieve { private val kept = HashMap<Pair<Int, Int>, androidx.compose.ui.graphics.Brush>()
    fun of(step: Int, side: Int) = kept.getOrPut(step to side) { val b = android.graphics.Bitmap.createBitmap(side.coerceAtLeast(2), side.coerceAtLeast(2), android.graphics.Bitmap.Config.ARGB_8888); val c = android.graphics.Canvas(b); c.drawCircle(side / 2f, side / 2f, side * .74f * step / 14f, android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = -1 })
        androidx.compose.ui.graphics.ShaderBrush(androidx.compose.ui.graphics.ImageShader(b.asImageBitmap(), androidx.compose.ui.graphics.TileMode.Repeated, androidx.compose.ui.graphics.TileMode.Repeated)) } }
