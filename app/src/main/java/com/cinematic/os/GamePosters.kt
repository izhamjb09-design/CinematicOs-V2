package com.cinematic.os

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/*
 * Posters of the games that came from AppGallery or Google Play, both in one row. Neither store has an open list of new games, so nothing else is shown.
 * A poster is made from the game's own banner or icon.
 */

private class GameCard(val app: App, val shop: Shop)

@Composable
fun GamePosters(games: List<App>, open: (App) -> Unit) { val c = LocalContext.current; val t = tintOf(Tone.FOLLOW)
    val list by produceState<List<GameCard>?>(null, games) { value = withContext(Dispatchers.IO) { games.mapNotNull { g -> shopOf(c, g)?.let { GameCard(g, it) } } } }
    val all = list ?: run { Spacer(Modifier.fillMaxWidth().height(320.dp)); return }
    if (all.isEmpty()) { Box(Modifier.fillMaxWidth().crystal(26.dp).padding(24.dp)) { Say(say("Games from AppGallery and Google Play appear here. A game from GBox needs a shortcut and has to be added below with \"Add game\".", "Permainan daripada AppGallery dan Google Play keluar di sini. Permainan dalam GBox perlu shortcut dan ditambah di bawah dengan \"Tambah permainan\"."), 16, t.ink, lines = 4) }; return }
    var at by remember { mutableStateOf(all.first().app.pkg) }; val now = all.find { it.app.pkg == at } ?: all.first(); val perf = LocalPerf.current; val calm = LocalMoves.current.let { it.still || !it.travels }
    // Moves on by itself while it is in view, as before
    if (!calm && !perf.covered && all.size > 1) WhileVisible(listOf(at, all.size)) { delay(9000); val i = all.indexOfFirst { it.app.pkg == now.app.pkg }; at = all[(i + 1) % all.size].app.pkg }
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Hero(now, calm, open)
        Say(say("Your games", "Permainan awak"), 22, t.ink, weight = FontWeight.SemiBold)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp), flingBehavior = rememberGlide()) { items(all, key = { it.app.pkg }) { g -> val on = g.app.pkg == now.app.pkg; val shape = RoundedCornerShape(24.dp)
            Box(Modifier.size(232.dp, 150.dp).clip(shape).then(if (on) Modifier.border(2.5.dp, Color.White, shape) else Modifier).clickable { at = g.app.pkg }.semantics(mergeDescendants = true) { selected = on; contentDescription = g.app.name + ", " + g.shop.label }) {
                Art(g.app, 72.dp); Badge(g.shop.label, Modifier.padding(12.dp)); SheetText(g.app.name, 16f, Modifier.align(Alignment.BottomStart).padding(start = 16.dp, end = 16.dp, bottom = 13.dp), weight = FontWeight.SemiBold) } } }
    } }

/** The large poster. A new one melts in over the old one, and its words follow one after the other. */
@Composable
private fun Hero(g: GameCard, calm: Boolean, open: (App) -> Unit) { val c = LocalContext.current; var old by remember { mutableStateOf<App?>(null) }; var shown by remember { mutableStateOf(g.app) }; val k = remember { Animatable(1f) }
    if (shown.pkg != g.app.pkg) { SideEffect { old = shown; shown = g.app } } else if (shown !== g.app) SideEffect { shown = g.app }
    LaunchedEffect(shown.pkg) { if (old != null && !calm) { k.snapTo(0f); k.animateTo(1f, tween(640, easing = LinearOutSlowInEasing)) }; old = null }
    fun Modifier.late(i: Int) = graphicsLayer { val p = ((k.value - .12f - i * .09f) / .5f).coerceIn(0f, 1f); alpha = p; translationY = (1f - p) * 16.dp.toPx() }
    Box(Modifier.fillMaxWidth().height(320.dp).clip(RoundedCornerShape(32.dp))) {
        Box(Modifier.fillMaxSize()) { Art(shown, 168.dp, true) }
        old?.let { o -> Box(Modifier.fillMaxSize().graphicsLayer { alpha = 1f - (k.value * 1.25f).coerceAtMost(1f) }) { Art(o, 168.dp, true) } }
        Column(Modifier.align(Alignment.BottomStart).fillMaxWidth(.62f).padding(start = 32.dp, bottom = 28.dp)) {
            Badge(g.shop.label, Modifier.late(0)); SheetText(g.app.name, 40f, Modifier.padding(top = 12.dp).late(1), weight = FontWeight.Bold, lines = 2); SheetText(say("Installed", "Sudah dipasang"), 17f, Modifier.padding(top = 3.dp, bottom = 16.dp).late(2), SHEET_SOFT)
            Row(Modifier.late(3), Arrangement.spacedBy(10.dp)) {
                Row(Modifier.height(50.dp).clip(RoundedCornerShape(25.dp)).background(Color.White).clickable { open(g.app) }.padding(horizontal = 24.dp), Arrangement.spacedBy(9.dp), Alignment.CenterVertically) { LineIcon("play", Color(0xFF14171F), 17.dp); SheetText(tr("Play"), 16f, color = Color(0xFF14171F), weight = FontWeight.SemiBold) }
                Box(Modifier.height(50.dp).thinGlass(25.dp).clickable { Shops.pageIn(c, g.shop, g.app.real, g.app.name) }.padding(horizontal = 22.dp), Alignment.Center) { SheetText(say("Page in ", "Halaman di ") + g.shop.label, 16f, weight = FontWeight.SemiBold) } } }
    } }
@Composable
private fun Badge(text: String, modifier: Modifier) = Box(modifier.clip(RoundedCornerShape(15.dp)).background(Color(0x8C0D1018)).padding(horizontal = 12.dp, vertical = 6.dp)) { SheetText(text, 13f, weight = FontWeight.SemiBold) }

/** A ground in the colour of the game with its sign large and faint behind, and the sign itself on the right. */
@Composable
private fun Art(app: App, sign: Dp, wide: Boolean = false) { val tone = remember(app.color) { Color(app.color).let { if (it.luminance() > .5f) lerp(it, Color(0xFF26406B), .72f) else it } }; val banner = app.banner; val mark = app.logo ?: app.icon
    Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(lerp(tone, Color.White, .12f), tone, lerp(tone, Color.Black, .45f))))) {
        if (banner != null) Image(banner, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else { Image(app.icon, null, Modifier.fillMaxSize().graphicsLayer { scaleX = 1.7f; scaleY = 1.7f; alpha = .22f; rotationZ = -8f }, contentScale = ContentScale.Crop)
            Image(mark, null, Modifier.align(if (wide) Alignment.CenterEnd else Alignment.TopEnd).padding(end = if (wide) 56.dp else 16.dp, top = if (wide) 0.dp else 16.dp).size(sign).clip(RoundedCornerShape(sign * .24f)), filterQuality = FilterQuality.Medium) }
        Box(Modifier.fillMaxSize().background(if (wide) Brush.horizontalGradient(listOf(Color(0xA6080B12), Color(0x33080B12), Color.Transparent)) else Brush.verticalGradient(.45f to Color.Transparent, 1f to Color(0xA6080B12))))
    } }
