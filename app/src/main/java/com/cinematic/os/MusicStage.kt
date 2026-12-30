package com.cinematic.os

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.provider.Settings
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.*
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import coil.compose.AsyncImage
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

/** What the player says now. Nothing is asked here: [Players] has heard it already. */
private class Track(val told: Players.Told) {
    val player: MediaController = told.player
    val data: MediaMetadata? = told.data
    val state: PlaybackState? = told.state
    val title = data?.getString(MediaMetadata.METADATA_KEY_TITLE)
    val artist = data?.run { getString(MediaMetadata.METADATA_KEY_ARTIST) ?: getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST) }.orEmpty()
    val art: Bitmap? = told.art?.picture
    /** The same for every copy of the same picture, so a new copy changes nothing on the screen. */
    val look = told.art?.id ?: 0
    val length = data?.getLong(MediaMetadata.METADATA_KEY_DURATION)?.coerceAtLeast(0L) ?: 0L
    val playing = state?.state == PlaybackState.STATE_PLAYING
    /** Also while the next piece loads, so nothing moves for such a short stop. */
    val going = playing || state?.state in listOf(PlaybackState.STATE_BUFFERING, PlaybackState.STATE_CONNECTING, PlaybackState.STATE_SKIPPING_TO_NEXT, PlaybackState.STATE_SKIPPING_TO_PREVIOUS, PlaybackState.STATE_SKIPPING_TO_QUEUE_ITEM)
    val queue: List<MediaSession.QueueItem> = told.queue
    val active = state?.activeQueueItemId ?: -1L
    /** Two readings with the same print need no new drawing. */
    val print = listOf(player.sessionToken, title, look, art?.width, artist, length, state?.state, state?.position, state?.lastPositionUpdateTime, state?.playbackSpeed, active, state?.customActions?.map { it.action }, queue.size, queue.firstOrNull()?.queueId, queue.lastOrNull()?.queueId, queue.map { it.description.title?.toString() }.hashCode())
    fun custom(word: String) = state?.customActions?.firstOrNull { it.name.toString().contains(word, true) || it.action.contains(word, true) }
    /** The songs after this one, as the app itself lists them. */
    val next: List<MediaSession.QueueItem> by lazy {
        val at = queue.indexOfFirst { it.queueId == active }.takeIf { it >= 0 } ?: queue.indexOfFirst { it.description.title?.toString() == title }
        queue.drop(at + 1).filter { !it.description.title.isNullOrBlank() }
    }
}
private class Heard(val allowed: Boolean, val track: Track?, val sessions: List<MediaController>?)

@Composable
private fun rememberHeard(selected: String): Heard {
    val players = rememberPlayers()
    val last = remember(selected) { arrayOfNulls<Heard>(1) }
    val now = Heard(players != null, players?.firstOrNull { selected.isEmpty() || VirtualAppBridge.belongs(it.player.packageName, selected) }?.let { Track(it) }, players?.map { it.player })
    val old = last[0]
    return if (old != null && old.allowed == now.allowed && old.track?.print == now.track?.print && old.sessions?.size == now.sessions?.size) old else now.also { last[0] = it }
}

/** Two calm colours from the album picture, for the player when no wallpaper lies behind it. */
private fun coverColours(art: Bitmap?): Pair<Color, Color>? = runCatching {
    val tiny = Bitmap.createScaledBitmap(art!!.copy(Bitmap.Config.ARGB_8888, false), 12, 12, true)
    val pixels = IntArray(144).also { tiny.getPixels(it, 0, 12, 0, 0, 12, 12) }
    val hsl = FloatArray(3)
    val best = pixels.maxBy { androidx.core.graphics.ColorUtils.colorToHSL(it, hsl); hsl[1] * (1 - abs(hsl[2] - .45f)) }
    androidx.core.graphics.ColorUtils.colorToHSL(best, hsl)
    val s = hsl[1].coerceAtMost(.6f)
    Color(androidx.core.graphics.ColorUtils.HSLToColor(floatArrayOf(hsl[0], s, .3f))) to Color(androidx.core.graphics.ColorUtils.HSLToColor(floatArrayOf((hsl[0] + 25) % 360, s, .13f)))
}.getOrNull()

/**
 * The Music tab: cover and words fill the page, one wide control bar lies below them, and then come the next songs of the app that plays.
 * [room] is the height of the page without the dock; [open] says that the cover's own picture moves behind the whole tab.
 */
@Composable
fun MusicTab(apps: List<App>, selected: String, lyrics: Boolean, room: Dp, open: Boolean, restyle: (Int) -> Unit, select: (String) -> Unit, openApp: (App) -> Unit) {
    val context = LocalContext.current
    val heard = rememberHeard(selected)
    val track = heard.track
    val base = MaterialTheme.colorScheme
    val bare = open && LocalSongWall.current > 0 && SongNow.key.isNotEmpty() && base.background.luminance() < .5f
    // With nothing playing, the first music app stands ready
    val app = VirtualAppBridge.player(apps, track?.player?.packageName, selected) ?: if (track != null) null else MusicWake.entry(context)?.let { e -> apps.find { it.pkg == e } } ?: if (MusicWake.last(context)?.let(VirtualAppBridge::isHost) == true) null else remember(apps) { musicApps(context, apps) }.firstOrNull()
    LaunchedEffect(track?.playing == true, app?.pkg) { if (track?.playing == true && app != null) MusicWake.entry(context, app.pkg) }
    val title = track?.title; val artist = track?.artist.orEmpty()
    LaunchedEffect(track == null, track?.look, track?.art, track?.going, title, artist) { SongNow.key = if (track == null) "" else "art${track.look}"; SongNow.art = track?.art; SongNow.playing = track?.going == true; SongNow.title = title.orEmpty(); SongNow.artist = artist }
    LaunchedEffect(title, artist, track?.length) { SongLengths.open(context); if (track != null && track.length > 0) { delay(1500); SongLengths.note(context, title.orEmpty(), artist, track.length) } }
    MaterialTheme(if (!bare) base else base.copy(background = Color(0xFF0B0E14), onBackground = Color.White, surface = Color(0xFF12161F), onSurface = Color.White, surfaceVariant = Color(0xFF2A3040)), AppShapes, AppType) {
        Column(verticalArrangement = Arrangement.spacedBy(22.dp)) {
            if (!heard.allowed) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(say("Allow notification access once so the launcher can see and control the song.", "Benarkan akses notifikasi sekali supaya launcher boleh kesan dan kawal lagu."), Modifier.weight(1f), color = MaterialTheme.colorScheme.onBackground)
                Button({ runCatching { context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) } }) { Text(tr("Allow access")) }
            }
            // A player that hands over no session may still show a media notification
            val note = if (track == null) rememberNoteMedia(heard.sessions, selected) else null
            if (note != null) NoteCard(note) else Stage(track, app, apps, selected, lyrics, room, bare, restyle, select, openApp)
            // Below the control bar: the next songs, or something to start with when nothing plays
            if (track != null) UpNext(track, app?.name ?: say("this app", "app ini")) else if (app != null) AppMusic(app.pkg, app.name)
        }
    }
}

@Composable
private fun Stage(track: Track?, app: App?, apps: List<App>, selected: String, lyrics: Boolean, room: Dp, bare: Boolean, restyle: (Int) -> Unit, select: (String) -> Unit, openApp: (App) -> Unit) {
    val context = LocalContext.current
    val style = LocalSys.current.player
    val title = track?.title; val artist = track?.artist.orEmpty()
    val words = rememberLyrics(lyrics, title, artist, track?.length ?: 0L, if (lyrics) ownWords(track?.data) else null, app?.name.orEmpty())
    val song = "$title|$artist"
    var shift by remember(song) { mutableLongStateOf(LyricBook.shift(context, song)) }
    val line = words.lyrics?.takeIf { it.timed }?.let { rememberLine(it, track?.state, shift) } ?: -1
    val seek: ((Long) -> Unit)? = if (track != null && track.length > 0) { ms -> runCatching { track.player.transportControls.seekTo(ms.coerceIn(0L, track.length)) } } else null
    SideEffect { SongNow.words = words; SongNow.line = line; SongNow.shift = shift; SongNow.seek = seek?.let { go -> { at: Long -> go(at - shift) } }
        SongNow.move = { by -> shift = (shift + by).coerceIn(-15_000L, 15_000L); LyricBook.shift(context, song, shift) } }
    val theme = MaterialTheme.colorScheme.primary; val glass = style == 8; val classic = LocalLook.current.classic; var choosing by remember { mutableStateOf(false) }
    val kit9 = LocalKit.current; val cover9 = remember(track?.look) { coverColours(track?.art) }; val mode9 = kit9.song(CinematicThemeEngine.now); val own9 = mode9 == 2 || mode9 == 0 && CinematicThemeEngine.plain
    SideEffect { SongHue.wear(mode9, kit9, cover9, theme) }
    val two = SongHue.ground?.takeIf { own9 } ?: cover9 ?: (lerp(theme, Color.Black, .62f) to lerp(theme, Color.Black, .85f)); val bare = bare && !own9
    val panel = RoundedCornerShape(if (classic) 20.dp else if (glass) (when (CinematicThemeEngine.now) { Skin.NOTHING -> 24.dp; Skin.ONEUI -> 32.dp; else -> 44.dp }) else 36.dp)
    val ground = if (glass && !classic) (if (bare) Modifier else Modifier.background(Brush.linearGradient(listOf(two.first, two.second)))).background(Brush.linearGradient(0f to Color(0x59FFFFFF), .4f to Color(0x47767F98), 1f to Color(0x4D7A86AC))) else if (classic) Modifier.background(Color(0xFF1A1D24)) else (if (bare) Modifier else Modifier.background(Brush.linearGradient(listOf(two.first, two.second)))).background(Brush.linearGradient(0f to Color(0x59FFFFFF), .4f to Color(0x47767F98), 1f to Color(0x4D7A86AC)))
    val stage = SongHue.stage.takeIf { !classic }; val pure = CinematicThemeEngine.now == Skin.IOS && !classic
    // Each identity has its own panel: deep blue, black with a thin line, or clear glass
    val floor = if (stage != null) Modifier.background(stage) else if (pure) (if (bare) Modifier else Modifier.background(Brush.linearGradient(listOf(two.first, two.second)))).background(Brush.verticalGradient(listOf(Color(0x1FFFFFFF), Color(0x0AFFFFFF), Color(0x1A000000)))).drawWithContent { drawContent(); clearRim((if (glass) 44.dp else 36.dp).toPx(), false) } else ground
    val rim = if (stage != null) CinematicThemeEngine.stageLine else if (pure) Color.Transparent else Color(if (glass) 0x57FFFFFF else 0x40FFFFFF)
    CompositionLocalProvider(LocalContentColor provides Color.White) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val full = maxWidth; val wide = full > 760.dp; val tall = (if (glass) room - 26.dp else room - (PLAYER_HEIGHT[style] + 18).dp).coerceIn(300.dp, 700.dp); var hide by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
            val main = minOf(if (wide) maxWidth.value * .04f else maxWidth.value * .062f, 52f).coerceAtLeast(28f).sp
            Column(verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                @Composable fun source() = Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Beats(track?.playing == true); Text(if (track != null) say("Playing from ", "Dimainkan dari ") + (app?.name ?: "") else app?.name.orEmpty(), Modifier.weight(1f), color = Color.White.copy(alpha = .78f), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                    Box(Modifier.height(44.dp).thinGlass(22.dp).clickable { choosing = !choosing }.padding(horizontal = 17.dp), Alignment.Center) { Text(say("Change", "Tukar"), style = MaterialTheme.typography.labelLarge) } }
                @Composable fun controls() = Controls(track, app, wide, words.lyrics?.let { it.timed && it.lines.size > 1 } == true, shift, seek, openApp, style, !hide, { hide = !hide }) { restyle((style + 1) % PLAYER_STYLES.size) }
                if (wide) Row((if (glass) Modifier.padding(start = 34.dp, end = 34.dp, top = 12.dp) else Modifier).fillMaxWidth().height(tall).clip(panel).then(floor).border(1.3.dp, rim, panel)) {
                    Cover(track, app, apps, selected, Modifier.width(if (glass) minOf((full - 68.dp) * .45f, tall) else minOf(full * .46f, tall * 1.06f)).fillMaxHeight(), !glass, choosing, { choosing = it }, select, openApp)
                    Column(Modifier.weight(1f).fillMaxHeight().padding(start = 40.dp, end = 30.dp, top = 22.dp, bottom = 20.dp)) { source(); Words(words, line, main, lyrics && !hide && !title.isNullOrBlank(), Modifier.fillMaxWidth().weight(1f)); if (glass) controls() }
                } else Column(Modifier.fillMaxWidth().clip(panel).then(floor).border(1.2.dp, rim, panel), horizontalAlignment = Alignment.CenterHorizontally) {
                    Cover(track, app, apps, selected, Modifier.fillMaxWidth().height(minOf(full * .62f, 460.dp)), !glass, choosing, { choosing = it }, select, openApp)
                    Column(Modifier.padding(horizontal = 24.dp, vertical = 18.dp)) { source(); if (lyrics) Words(words, line, main, !hide && !title.isNullOrBlank(), Modifier.fillMaxWidth().height(300.dp)); if (glass) controls() }
                }
                if (!glass) controls()
            }
        }
    }
}
/** Four bars that move while something plays. */
@Composable
private fun Beats(on: Boolean) { val loop = rememberSlowLoop(4000, on && !LocalPerf.current.reducedMotion); val c = MaterialTheme.colorScheme.primary
    Canvas(Modifier.size(23.dp, 20.dp)) { val v = (loop?.value ?: 0f) * 2 * Math.PI.toFloat(); val w = 3.5.dp.toPx(); repeat(4) { i -> val h = size.height * if (loop == null) .25f else .3f + .35f * (1f + kotlin.math.sin(v * (4 + i) + i * 1.9f)); drawRoundRect(c, Offset(i * w * 1.85f, size.height - h), Size(w, h), CornerRadius(w / 2)) } } }

/** The cover with the song's name on it and, in its corner, the app it plays in. A press on that corner chooses another app. */
@Composable
private fun Cover(track: Track?, app: App?, apps: List<App>, selected: String, modifier: Modifier, named: Boolean, choosing: Boolean, choose: (Boolean) -> Unit, select: (String) -> Unit, openApp: (App) -> Unit) {
    val context = LocalContext.current
    Box(modifier.clip(RoundedCornerShape(if (LocalLook.current.classic) 18.dp else 34.dp)).background(Color.White.copy(alpha = .1f)).clickable(enabled = app != null && !choosing) { app?.let(openApp) }) {
        // Only another picture is faded in. The same one in a new copy stays as it is, and a sharper copy simply takes its place
        val pictures = remember { HashMap<Int, Bitmap>() }
        val look = track?.look ?: 0
        track?.art?.let { pictures[look] = it }
        WaterOver(look, SongNow.onward, LocalLook.current.song && !LocalPerf.current.let { it.level == AnimLevel.LOW || it.reducedMotion }, Modifier.fillMaxSize()) { id ->
            val art = pictures[id]
            LaunchedEffect(look) { delay(2600); pictures.keys.retainAll(setOf(look)) }
            if (id != 0 && art != null) Image(remember(art) { art.asImageBitmap() }, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) else Box(Modifier.fillMaxSize().background(Color(0xFF39404E)), Alignment.Center) { LineIcon("music", Color.White, 72.dp) }
        }
        if (named) Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = .74f)))).padding(start = 24.dp, end = 24.dp, top = 64.dp, bottom = 20.dp)) {
            Text(track?.title ?: say("Choose a song", "Pilih satu lagu"), fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.headlineMedium)
            if (!track?.artist.isNullOrEmpty()) Text(track!!.artist, color = Color.White.copy(alpha = .86f), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
        }
        val sources = remember(apps) { musicApps(context, apps) }
        if (choosing) Column(Modifier.fillMaxSize().background(if (CinematicThemeEngine.plain) Color(0xF0101319) else CinematicThemeEngine.menu(false).copy(alpha = 1f)).clickable(remember { MutableInteractionSource() }, null) { choose(false) }.padding(top = 14.dp, start = 14.dp, end = 14.dp, bottom = 14.dp).verticalScroll(rememberScrollState(), flingBehavior = rememberGlide())) {
            @Composable fun choice(name: String, icon: ImageBitmap?, on: Boolean, click: () -> Unit) = Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(if (on) CinematicThemeEngine.chosen(Color.White) else Color.Transparent).clickable { click(); choose(false) }.heightIn(min = 52.dp).padding(horizontal = 14.dp),
                Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                if (icon != null) Image(icon, null, Modifier.size(28.dp).clip(RoundedCornerShape(8.dp)), colorFilter = CinematicThemeEngine.grey) else Box(Modifier.size(28.dp), Alignment.Center) { LineIcon("music", Color.White, 20.dp) }
                Text(name, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
                if (on) LineIcon("check", Color.White, 18.dp)
            }
            choice(say("Auto: the app that plays", "Auto: app yang sedang main"), null, selected.isEmpty()) { select("") }
            sources.forEach { a -> choice(a.name, a.icon, selected == a.pkg) { select(a.pkg) } }
        }
    }
}

@Composable
private fun Words(s: LyricState, at: Int, main: TextUnit, on: Boolean, modifier: Modifier) = Box(modifier, Alignment.CenterStart) {
    val l = s.lyrics
    when {
        !on -> {}
        l != null && l.timed -> LyricStage(l, at, main, Modifier.fillMaxSize(), SongNow.seek)
        l != null -> Column(Modifier.fillMaxSize().smoothScroll().padding(vertical = 12.dp), Arrangement.spacedBy(6.dp)) {
            Text(say("These words have no timing, so they do not move by themselves.", "Lirik ini tiada masa, jadi ia tidak bergerak sendiri."), color = Color.White.copy(alpha = .7f), style = MaterialTheme.typography.bodySmall)
            l.lines.forEach { Text(it.text, fontSize = 24.sp, lineHeight = 32.sp, fontWeight = FontWeight.Bold) }
        }
        else -> LyricStrip(s)
    }
}

/** Lines that leave go softly instead of being cut */
private val WORD_EDGE = Brush.verticalGradient(0f to Color.Transparent, .09f to Color.Black, .93f to Color.Black, 1f to Color.Transparent)
private const val SMALL = .46f
private val FADE = floatArrayOf(1f, .78f, .5f, .28f, 0f)
/**
 * The words around the line being sung. That line is large; when the song moves on, all of them glide up together and change size on the way.
 * Only the placing is computed again for each picture, so the text itself is never measured twice. A press on a line jumps there.
 */
@Composable
fun LyricStage(l: Lyrics, at: Int, main: TextUnit, modifier: Modifier, seek: ((Long) -> Unit)?) {
    val perf = LocalPerf.current
    val calm = perf.level == AnimLevel.LOW || perf.reducedMotion
    val goal = at.coerceAtLeast(0).toFloat()
    val focus = remember(l) { Animatable(goal) }
    LaunchedEffect(l, at) { if (calm || abs(goal - focus.value) > 5f) focus.snapTo(goal) else focus.animateTo(goal, spring(.95f, 85f)) }
    val first = (at - 6).coerceAtLeast(0)
    val last = (at + 8).coerceAtMost(l.lines.lastIndex)
    val style = TextStyle(color = Color.White, fontSize = main, lineHeight = main * 1.12f, fontWeight = FontWeight.ExtraBold, shadow = Shadow(Color.Black.copy(alpha = .38f), Offset(0f, 2f), 14f))
    Layout({
        for (i in first..last) key(i) {
            val x = l.lines[i]
            Text(x.text.ifEmpty { "♪" }, Modifier.semantics { selected = i == at }.then(if (seek == null || !l.timed) Modifier else Modifier.clickable(remember { MutableInteractionSource() }, null, onClickLabel = say("Go to this line", "Pergi ke baris ini")) { seek(x.at) }),
                style = style, maxLines = 4, overflow = TextOverflow.Ellipsis)
        }
    }, modifier.clipToBounds().graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }.drawWithContent { drawContent(); drawRect(WORD_EDGE, blendMode = androidx.compose.ui.graphics.BlendMode.DstIn) }) { list, limits ->
        val rows = list.map { it.measure(Constraints(maxWidth = limits.maxWidth)) }
        val gap = 14.dp.toPx()
        layout(limits.maxWidth, limits.maxHeight) {
            val f = focus.value
            fun size(i: Int): Float { val near = (1f - abs(first + i - f)).coerceIn(0f, 1f); return SMALL + (1f - SMALL) * near * near * (3 - 2 * near) }
            val tops = FloatArray(rows.size); var y = 0f
            rows.forEachIndexed { i, r -> tops[i] = y; y += r.height * size(i) + gap }
            fun middle(i: Int) = rows.getOrNull(i)?.let { tops[i] + it.height * size(i) / 2 } ?: 0f
            val low = (f.toInt() - first).coerceIn(0, rows.lastIndex.coerceAtLeast(0)); val part = f - f.toInt()
            val centre = middle(low) + (middle((low + 1).coerceAtMost(rows.lastIndex.coerceAtLeast(0))) - middle(low)) * part
            val lift = limits.maxHeight * .44f - centre
            rows.forEachIndexed { i, r ->
                val away = abs(first + i - f); val step = away.toInt()
                val see = if (step >= FADE.lastIndex) 0f else FADE[step] + (FADE[step + 1] - FADE[step]) * (away - step)
                val top = tops[i] + lift
                if (see > 0f && top < limits.maxHeight && top + r.height > 0) r.placeWithLayer(0, top.roundToInt()) { val s = size(i); scaleX = s; scaleY = s; alpha = see; transformOrigin = TransformOrigin(0f, 0f) }
            }
        }
    }
}

/** Running time of the song in milliseconds, ten times a second while it plays and is in sight. */
@Composable
private fun rememberClock(track: Track?): MutableLongState {
    val now = remember { mutableLongStateOf(0L) }
    val slow = LocalPerf.current.level == AnimLevel.LOW
    fun read() = songTime(track?.state).coerceIn(0L, track?.length?.takeIf { it > 0 } ?: Long.MAX_VALUE)
    LaunchedEffect(track?.print) { now.longValue = read() }
    if (track?.playing == true) WhileVisible(track.print to slow) { while (true) { now.longValue = read(); beat(if (slow) 495 else 99) } }
    return now
}

/** Numbers that roll like a counter. */
@Composable
fun RollingTime(text: String, size: TextUnit, color: Color, weight: FontWeight, font: androidx.compose.ui.text.font.FontFamily? = null) = Row(Modifier.clearAndSetSemantics { contentDescription = text }, verticalAlignment = Alignment.CenterVertically) {
    val calm = LocalPerf.current.let { it.level == AnimLevel.LOW || it.reducedMotion }
    val style = TextStyle(color = color, fontSize = size, lineHeight = size * 1.2f, fontWeight = weight, fontFamily = font, fontFeatureSettings = "tnum")
    text.forEachIndexed { i, c -> key(text.length - i) {
        if (c == ':' || calm) Text("$c", style = style)
        else AnimatedContent(c, Modifier.clipToBounds(), transitionSpec = {
            slideInVertically(spring(.72f, 420f)) { it } + fadeIn(tween(180)) togetherWith slideOutVertically(tween(240)) { -it } + fadeOut(tween(160)) using SizeTransform(clip = false)
        }, label = "digit") { Text("$it", style = style) }
    } }
}

/** The part of the song that has been played, drawn by [draw] in the style of the bar. A press or drag jumps there. */
@Composable
private fun SongTime(clock: LongState, length: Long, enabled: Boolean, drag: MutableState<Float?>, modifier: Modifier, seek: (Long) -> Unit, draw: DrawScope.(now: Float, total: Float) -> Unit) {
    val latest by rememberUpdatedState(seek)
    Canvas(modifier.songSemantics(clock, length, enabled) { latest(it) }.pointerInput(enabled, length) { if (enabled) detectTapGestures { latest(((it.x / size.width).coerceIn(0f, 1f) * length).toLong()) } }
        .pointerInput(enabled, length) { if (enabled) detectHorizontalDragGestures(onDragEnd = { drag.value?.let { latest((it * length).toLong()) }; drag.value = null }, onDragCancel = { drag.value = null }) { c, _ -> c.consume(); drag.value = (c.position.x / size.width).coerceIn(0f, 1f) } }) {
        val total = (length / 1000f).coerceAtLeast(1f)
        draw(if (length <= 0) 0f else (drag.value?.times(total) ?: (clock.longValue / 1000f)).coerceIn(0f, total), total)
    }
}
private fun Modifier.songSemantics(clock: LongState, length: Long, enabled: Boolean, seek: (Long) -> Unit) = semantics {
    val at = clock.longValue / 5000 * 5000
    contentDescription = say("Song time", "Masa lagu"); stateDescription = clockText(at) + " / " + clockText(length)
    if (enabled) setProgress { seek((it * length).toLong()); true }
    progressBarRangeInfo = ProgressBarRangeInfo(if (length > 0) (at / length.toFloat()).coerceIn(0f, 1f) else 0f, 0f..1f)
}

/** One mark for every few seconds, a taller one at each minute. The marks around the running second rise and it glows. */
private fun DrawScope.ruler(now: Float, total: Float) { val done = SongHue.passed
    val step = listOf(1, 2, 3, 5, 10, 15, 30, 60, 120, 300).firstOrNull { total / it * 9.dp.toPx() <= size.width } ?: 600
    val p = now / step; val lit = p.toInt()
    val wide = 3.dp.toPx(); val minute = 60 / step.coerceAtMost(60)
    for (i in 0..(total / step).toInt()) {
        val x = wide / 2 + (size.width - wide) * (i * step / total)
        val rise = exp(-(i - p) * (i - p) / 9f)
        val high = ((if (i % minute == 0) 21.dp else 11.dp).toPx() + rise * 22.dp.toPx()).coerceAtMost(size.height)
        if (i == lit) for (g in 3 downTo 1) drawRoundRect(done.copy(alpha = .11f), Offset(x - wide * (.5f + g), (size.height - high) / 2 - g * 2.dp.toPx()), Size(wide * (1 + 2 * g), high + g * 4.dp.toPx()), CornerRadius(wide * (1 + g)))
        drawRoundRect(if (i <= lit) done else Color.White.copy(alpha = .33f), Offset(x - wide / 2, (size.height - high) / 2), Size(wide, high), CornerRadius(wide / 2))
    }
}
private fun DrawScope.line(part: Float, high: Dp, ink: Color, rest: Color, grip: Dp) {
    val h = high.toPx(); val y = center.y; val x = h / 2 + (size.width - h) * part
    drawLine(rest, Offset(h / 2, y), Offset(size.width - h / 2, y), h, StrokeCap.Round)
    drawLine(ink, Offset(h / 2, y), Offset(x, y), h, StrokeCap.Round)
    if (grip.value > 0) drawCircle(ink, grip.toPx(), Offset(x.coerceIn(grip.toPx(), size.width - grip.toPx()), y))
}
/** The played part is a wave that runs on as the seconds pass. */
private fun DrawScope.wave(now: Float, total: Float, path: Path) { val done = SongHue.passed
    val y = center.y; val x = size.width * now / total; val high = 9.dp.toPx(); val long = 7.dp.toPx(); val w = 5.dp.toPx()
    drawLine(Color.White.copy(alpha = .28f), Offset(x, y), Offset(size.width - w / 2, y), w, StrokeCap.Round)
    path.rewind(); path.moveTo(w / 2, y + kotlin.math.sin(w / 2 / long - now * 5f) * high)
    var i = w / 2; while (i < x) { path.lineTo(i, y + kotlin.math.sin(i / long - now * 5f) * high * minOf(1f, (x - i) / (18.dp.toPx()) + .25f)); i += 4f }
    drawPath(path, done, style = Stroke(w, cap = StrokeCap.Round, join = StrokeJoin.Round))
    drawRoundRect(done, Offset(x - 3.dp.toPx(), y - 16.dp.toPx()), Size(6.dp.toPx(), 32.dp.toPx()), CornerRadius(3.dp.toPx()))
}
private fun DrawScope.blocks(part: Float, one: Color, two: Color) {
    val n = (size.width / 22.dp.toPx()).toInt().coerceIn(12, 60); val gap = 4.dp.toPx(); val w = (size.width - gap * (n - 1)) / n; val h = 22.dp.toPx(); val top = (size.height - h) / 2
    repeat(n) { i ->
        val on = i < part * n; val c = lerp(one, two, i / (n - 1f)); val at = Offset(i * (w + gap), top)
        if (on) for (g in 2 downTo 1) drawRoundRect(c.copy(alpha = .16f), Offset(at.x - g * 3f, at.y - g * 3f), Size(w + g * 6f, h + g * 6f), CornerRadius(5.dp.toPx() + g * 3f))
        drawRoundRect(if (on) c else Color.White.copy(alpha = .12f), at, Size(w, h), CornerRadius(5.dp.toPx()))
    }
}
private fun DrawScope.dots(part: Float) { val hot = if (CinematicThemeEngine.now == Skin.ONEUI) SongHue.passed else Color(0xFFFF3B30)
    val columns = (size.width / 15.dp.toPx()).toInt().coerceIn(16, 80); val r = 3.dp.toPx(); val lit = (part * columns * 3).toInt()
    for (c in 0 until columns) for (k in 0..2) { val i = c * 3 + k
        drawCircle(if (i == lit) hot else if (i < lit) Color.White else Color.White.copy(alpha = .18f), if (i == lit) r * 1.25f else r, Offset(r * 1.3f + (size.width - r * 2.6f) * c / (columns - 1), center.y + (k - 1) * 11.dp.toPx())) }
}

/** A plain line with a round grip. */
@Composable
private fun LineSlider(value: Float, name: String, ink: Color, modifier: Modifier, change: (Float) -> Unit) {
    val latest by rememberUpdatedState(change)
    Canvas(modifier.height(44.dp).semantics { contentDescription = name; progressBarRangeInfo = ProgressBarRangeInfo(value, 0f..1f); setProgress { latest(it); true } }
        .pointerInput(Unit) { detectTapGestures { latest((it.x / size.width).coerceIn(0f, 1f)) } }
        .pointerInput(Unit) { detectHorizontalDragGestures { c, _ -> c.consume(); latest((c.position.x / size.width).coerceIn(0f, 1f)) } }) { line(value.coerceIn(0f, 1f), 7.dp, ink, ink.copy(alpha = .28f), 9.dp) }
}

/** The looks of the control bar. Every one of them has the same functions. */
val PLAYER_STYLES get() = listOf(say("Ruler", "Pembaris"), say("Capsule", "Kapsul"), say("Wave", "Gelombang"), "Dail", say("Cassette", "Kaset"), "Minimal", "Neon", say("Dots", "Titik"), say("Glass", "Kaca"))
/** Height of each on a wide screen, so the cover above it can be as large as possible. */
internal val PLAYER_HEIGHT = listOf(144, 94, 144, 144, 178, 140, 148, 148, 118)
private val PAPER get() = Brush.verticalGradient(when (CinematicThemeEngine.now) { Skin.ORIGINAL -> listOf(Color(0xFFE9DFC9), Color(0xFFCDBF9F)); Skin.ONEUI -> listOf(Color(0xFFDDE8FC), Color(0xFFB5CBF2)); Skin.NOTHING -> listOf(Color(0xFFF0F0F0), Color(0xFFD2D2D2)); Skin.IOS -> listOf(Color(0xCCF3F4FA), Color(0xB3D6D9E8)) })
private val COCOA get() = when (CinematicThemeEngine.now) { Skin.ORIGINAL -> Color(0xFF2A241A); Skin.ONEUI -> Color(0xFF17171A); Skin.NOTHING -> Color(0xFF111111); Skin.IOS -> Color(0xFF1C1E2A) }
private val CREAM get() = if (CinematicThemeEngine.plain) Color(0xFFF3EAD6) else Color.White
/** The warm parts of the cassette. */
private val WARM get() = if (CinematicThemeEngine.plain) Color(0xFFE8662C) else CinematicThemeEngine.link

/** One wide bar below cover and words. */
@Composable
private fun Controls(track: Track?, app: App?, wide: Boolean, timed: Boolean, shift: Long, seek: ((Long) -> Unit)?, openApp: (App) -> Unit, style: Int, seen: Boolean, flip: () -> Unit, restyle: () -> Unit) {
    val context = LocalContext.current
    val openPanel = LocalOpenPanel.current
    val clock = rememberClock(track)
    val drag = remember { mutableStateOf<Float?>(null) }
    // Without a length from the player, a known one is shown, but nothing can be moved then
    val guess = if (track != null && track.length == 0L) SongLengths.of(track.title.orEmpty(), track.artist)?.ms ?: 0L else 0L
    val length = track?.length?.takeIf { it > 0 } ?: guess
    val ink = if (style == 4) COCOA else Color.White
    // Bright versions of the cover's own colours, for the neon look
    val theme = MaterialTheme.colorScheme.primary
    val glow = remember(track?.look, theme, CinematicThemeEngine.now, SongHue.tone) { if (SongHue.mark != null) (SongHue.tone ?: theme).let { it to lerp(it, Color.White, .45f) } else (coverColours(track?.art) ?: (theme to theme)).let { (a, b) -> lit(a, .62f, 0f) to lit(b, .74f, 34f) } }
    val seconds by remember(length) { derivedStateOf { drag.value?.let { (it * length).toLong() / 1000 } ?: (clock.longValue / 1000) } }
    val jump: (Long) -> Unit = { ms -> clock.longValue = ms; seek?.invoke(ms) }

    @Composable fun elapsed(size: TextUnit, weight: FontWeight, colour: Color = ink) = RollingTime(clockText(seconds * 1000), size, colour, weight, if (style == 7) androidx.compose.ui.text.font.FontFamily.Monospace else null)
    @Composable fun total(size: TextUnit, colour: Color = ink) = Text((if (guess > 0) "≈ " else "") + if (length > 0) clockText(length) else "–:––", color = colour.copy(alpha = .76f), maxLines = 1, style = TextStyle(fontSize = size, fontWeight = FontWeight.Medium, fontFeatureSettings = "tnum", fontFamily = if (style == 7) androidx.compose.ui.text.font.FontFamily.Monospace else null))
    @Composable fun time(modifier: Modifier, draw: DrawScope.(Float, Float) -> Unit) = SongTime(clock, length, seek != null, drag, modifier, jump, draw)

    val audio = remember { context.getSystemService(AudioManager::class.java) }
    val max = remember { audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1) }
    var volume by remember { mutableFloatStateOf(audio.getStreamVolume(AudioManager.STREAM_MUSIC) / max.toFloat()) }
    // The volume keys and other apps change it too; Android reports that
    WhileVisible(Unit) {
        fun read() { val v = audio.getStreamVolume(AudioManager.STREAM_MUSIC); if ((volume * max).roundToInt() != v) volume = v / max.toFloat() }
        val watch = object : android.database.ContentObserver(android.os.Handler(android.os.Looper.getMainLooper())) { override fun onChange(own: Boolean) = read() }
        context.contentResolver.registerContentObserver(Settings.System.CONTENT_URI, true, watch)
        try { read(); kotlinx.coroutines.awaitCancellation() } finally { context.contentResolver.unregisterContentObserver(watch) }
    }
    @Composable fun loud(modifier: Modifier, colour: Color = ink) = Row(modifier, Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        LineIcon("volume", colour, 20.dp)
        LineSlider(volume, tr("Volume"), if (style == 4) WARM else if (SongHue.mark != null) SongHue.passed else colour, Modifier.weight(1f)) { volume = it; if (!audio.isVolumeFixed) runCatching { audio.setStreamVolume(AudioManager.STREAM_MUSIC, (it * max).roundToInt(), 0) } }
    }

    val controls = track?.player?.transportControls
    val playing = track?.playing == true
    val shuffle = track?.custom("shuffle"); val repeat = track?.custom("repeat")
    val play = { if (playing) MusicWake.pause(track?.player) else MusicWake.play(context, track?.player, app?.pkg, app?.let { a -> { openApp(a) } }); Unit }
    val word = if (playing) tr("Pause") else tr("Play")
    @Composable fun key(icon: String, label: String, on: Boolean, size: Dp = 26.dp, click: () -> Unit) = IconButton(click, Modifier.size(if (wide) 52.dp else 46.dp).semantics { contentDescription = label }, enabled = on) { LineIcon(icon, if (on) ink else ink.copy(alpha = .35f), size) }
    @Composable fun before() = key("prev", tr("Previous"), controls != null) { SongNow.onward = false; controls?.skipToPrevious() }
    @Composable fun after() = key("next", tr("Next"), controls != null) { SongNow.onward = true; controls?.skipToNext() }
    @Composable fun mixed() = key("shuffle", tr("Shuffle"), shuffle != null, 23.dp) { shuffle?.let { controls?.sendCustomAction(it, null) } }
    @Composable fun again() = key("repeat", tr("Repeat"), repeat != null, 23.dp) { repeat?.let { controls?.sendCustomAction(it, null) } }
    @Composable fun centre() {
        val corner by animateDpAsState(if (style == 7) 14.dp else if (playing) 22.dp else 31.dp, label = "corner")
        val face = when (style) { 6 -> Modifier.background(Brush.linearGradient(listOf(glow.first, glow.second))); 7 -> Modifier.background(SongHue.mark ?: Color(0xFFFF3B30)); 5 -> Modifier; else -> Modifier.background(SongHue.face) }
        Box(Modifier.size(if (style == 5) 60.dp else 92.dp, 62.dp).clip(RoundedCornerShape(corner)).then(face).clickable(onClick = play).semantics { contentDescription = word; role = Role.Button }, Alignment.Center) {
            LineIcon(if (playing) "pause" else "play", if (style == 5 || style == 7) Color.White else SongHue.playInk, if (style == 5) 34.dp else 29.dp)
        }
    }
    @Composable fun keys(modifier: Modifier) = Row(modifier, Arrangement.spacedBy(if (wide) 14.dp else 6.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) { mixed(); before(); centre(); after(); again() }
    @Composable fun tools(modifier: Modifier) = Row(modifier, Arrangement.End, Alignment.CenterVertically) {
        if (timed) {
            key("minus", say("Lyrics later", "Lambatkan lirik"), true, 18.dp) { SongNow.move(-500) }
            Text((if (shift > 0) "+" else "") + "%.1fs".format(shift / 1000f), Modifier.widthIn(min = 40.dp), color = ink, textAlign = androidx.compose.ui.text.style.TextAlign.Center, maxLines = 1, style = MaterialTheme.typography.labelLarge)
            key("plus", say("Lyrics earlier", "Awalkan lirik"), true, 18.dp) { SongNow.move(500) }
        }
        key("full", say("Lyrics on the whole screen", "Lirik penuh skrin"), !track?.title.isNullOrBlank(), 20.dp) { SongNow.full = true }
        key("eq", "Equalizer", true, 22.dp) { openPanel("eq") }
        key("theme", say("Style of this bar: ", "Gaya bar ini: ") + PLAYER_STYLES[style], true, 21.dp, restyle)
    }
    /** Volume on the left, keys in the middle, the rest on the right; one below the other on a narrow screen. */
    @Composable fun lower() = if (wide) Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) { Box(Modifier.weight(1f)) { loud(Modifier.widthIn(max = 270.dp)) }; keys(Modifier); tools(Modifier.weight(1f)) }
        else { keys(Modifier.fillMaxWidth()); loud(Modifier.fillMaxWidth()); tools(Modifier.fillMaxWidth()) }
    @Composable fun upper(first: TextUnit, weight: FontWeight, second: TextUnit, high: Dp, draw: DrawScope.(Float, Float) -> Unit) = if (wide) Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(20.dp), Alignment.CenterVertically) { elapsed(first, weight); time(Modifier.weight(1f).height(high), draw); total(second) }
        else { Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) { elapsed(first, weight); total(second) }; time(Modifier.fillMaxWidth().height(high), draw) }

    val round = RoundedCornerShape(if (style == 1 && wide) 48.dp else if (style == 7) 22.dp else 28.dp)
    val stage = SongHue.stage; val pure = CinematicThemeEngine.now == Skin.IOS; val room = Modifier.padding(start = 22.dp, end = 22.dp, top = 10.dp, bottom = 12.dp)
    val shell = if (!CinematicThemeEngine.plain && !LocalLook.current.classic && style != 8 && style != 5 && style != 4) (if (pure) Modifier.clip(round).background(Brush.verticalGradient(listOf(Color(0x38101018), Color(0x24101018)))).drawWithContent { drawContent(); clearRim((if (style == 1 && wide) 48.dp else 28.dp).toPx(), false) } else Modifier.clip(round).background(stage!!).border(if (style == 6) 2.dp else 1.dp, if (style == 6) glow.first else CinematicThemeEngine.stageLine, round)).then(if (style == 1) Modifier.padding(horizontal = if (wide) 20.dp else 14.dp, vertical = 9.dp) else room) else when (style) {
        8 -> if (CinematicThemeEngine.now == Skin.IOS || CinematicThemeEngine.now == Skin.ONEUI) Modifier.padding(top = 8.dp) else Modifier.drawBehind { drawLine(Color(0x24FFFFFF), Offset.Zero, Offset(size.width, 0f), 1.dp.toPx()) }.padding(top = 14.dp)
        1 -> Modifier.clip(round).background(Brush.verticalGradient(listOf(Color.White.copy(alpha = .26f), Color.White.copy(alpha = .11f)))).border(1.2.dp, Color.White.copy(alpha = .5f), round).padding(horizontal = if (wide) 20.dp else 14.dp, vertical = 9.dp)
        4 -> Modifier.clip(round).background(PAPER).border(1.dp, Color.White.copy(alpha = .5f), round).padding(horizontal = if (wide) 20.dp else 14.dp, vertical = 12.dp)
        5 -> Modifier.padding(horizontal = 4.dp)
        6 -> Modifier.drawBehind { for (g in 4 downTo 1) { val o = g * 3.dp.toPx(); drawRoundRect(glow.first.copy(alpha = .08f), Offset(-o, -o), Size(size.width + o * 2, size.height + o * 2), CornerRadius(28.dp.toPx() + o)) } }
            .clip(round).background(Color(0xD607060F)).border(2.dp, Brush.linearGradient(listOf(glow.first, glow.second)), round).padding(start = 22.dp, end = 22.dp, top = 10.dp, bottom = 12.dp)
        7 -> Modifier.clip(round).background(Color(0xFF0A0A0A)).border(1.dp, Color.White.copy(alpha = .15f), round).padding(start = 22.dp, end = 22.dp, top = 10.dp, bottom = 12.dp)
        else -> Modifier.clip(round).background(Color.Black.copy(alpha = .3f)).border(1.dp, Color.White.copy(alpha = .17f), round).padding(start = 22.dp, end = 22.dp, top = 10.dp, bottom = 12.dp)
    }
    val path = remember { Path() }
    Column(Modifier.fillMaxWidth().then(shell), Arrangement.spacedBy(if (style == 4) 8.dp else 2.dp)) {
        when (style) {
            1 -> {
                val small: @Composable () -> Unit = { Row(verticalAlignment = Alignment.CenterVertically) { before(); IconButton(play, Modifier.size(58.dp).semantics { contentDescription = word }) { LineIcon(if (playing) "pause" else "play", Color.White, 32.dp) }; after() } }
                val card: @Composable (Modifier) -> Unit = { m ->
                    Row(m.clip(RoundedCornerShape(20.dp)).background(Color.Black.copy(alpha = .42f)).padding(start = 8.dp, top = 8.dp, bottom = 8.dp, end = 18.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                        Box(Modifier.size(56.dp).clip(RoundedCornerShape(13.dp)).background(Color.White.copy(alpha = .14f)), Alignment.Center) { track?.art?.let { Image(remember(it) { it.asImageBitmap() }, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) } ?: LineIcon("music", Color.White, 20.dp) }
                        Column(Modifier.weight(1f)) {
                            Text(listOf(track?.title ?: say("Choose a song", "Pilih satu lagu"), track?.artist.orEmpty()).filter { it.isNotEmpty() }.joinToString("  ·  "), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) { elapsed(14.sp, FontWeight.Medium); time(Modifier.weight(1f).height(28.dp)) { now, all -> line(now / all, 6.dp, SongHue.passed, Color.White.copy(alpha = .28f), 0.dp) }; total(14.sp) }
                        }
                    }
                }
                if (wide) Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) { small(); card(Modifier.weight(1f)); tools(Modifier) }
                else { card(Modifier.fillMaxWidth()); Box(Modifier.fillMaxWidth(), Alignment.Center) { small() }; tools(Modifier.fillMaxWidth()) }
            }
            3 -> {
                val dial: @Composable () -> Unit = {
                    val latest by rememberUpdatedState(jump)
                    fun part(x: Float, y: Float): Float = (kotlin.math.atan2(x, -y) / (2 * Math.PI.toFloat()) + 1f) % 1f
                    Box(Modifier.size(120.dp).songSemantics(clock, length, seek != null, jump)
                        .pointerInput(length, seek != null) { if (seek != null && length > 0) detectDragGestures(onDragEnd = { drag.value?.let { latest((it * length).toLong()) }; drag.value = null }, onDragCancel = { drag.value = null }) { c, _ -> c.consume(); drag.value = part(c.position.x - size.width / 2f, c.position.y - size.height / 2f) } }
                        .pointerInput(length, seek != null) { if (seek != null && length > 0) detectTapGestures { p -> latest((part(p.x - size.width / 2f, p.y - size.height / 2f) * length).toLong()) } }, Alignment.Center) {
                        Canvas(Modifier.fillMaxSize()) {
                            val part = if (length > 0) drag.value ?: (clock.longValue / length.toFloat()).coerceIn(0f, 1f) else 0f
                            val w = 8.dp.toPx(); val room = Size(size.width - w, size.height - w); val at = Offset(w / 2, w / 2)
                            drawArc(Color.White.copy(alpha = .22f), 0f, 360f, false, at, room, style = Stroke(w)); drawArc(SongHue.passed, -90f, 360f * part, false, at, room, style = Stroke(w, cap = StrokeCap.Round))
                            val a = (part * 2 * Math.PI - Math.PI / 2).toFloat(); val r = (size.width - w) / 2
                            drawCircle(SongHue.passed, 8.dp.toPx(), Offset(center.x + kotlin.math.cos(a) * r, center.y + kotlin.math.sin(a) * r))
                        }
                        Box(Modifier.size(84.dp).clip(CircleShape).background(SongHue.face).clickable(onClick = play).semantics { contentDescription = word; role = Role.Button }, Alignment.Center) { LineIcon(if (playing) "pause" else "play", SongHue.playInk, 34.dp) }
                    }
                }
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(if (wide) 18.dp else 8.dp), Alignment.CenterVertically) {
                    Row(Modifier.weight(1f), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { elapsed(if (wide) 30.sp else 20.sp, FontWeight.Bold); if (wide) loud(Modifier.weight(1f).widthIn(max = 200.dp)); Spacer(Modifier.weight(if (wide) .3f else 1f)); if (wide) mixed(); before() }
                    dial()
                    Row(Modifier.weight(1f), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) { after(); if (wide) again(); if (wide) tools(Modifier.weight(1f)) else Spacer(Modifier.weight(1f)); total(if (wide) 24.sp else 18.sp) }
                }
                if (!wide) { loud(Modifier.fillMaxWidth()); tools(Modifier.fillMaxWidth()) }
            }
            4 -> {
                val cream = CREAM
                val tape: @Composable (Modifier) -> Unit = { m ->
                    Row(m.clip(RoundedCornerShape(16.dp)).background(COCOA).padding(horizontal = if (wide) 18.dp else 10.dp, vertical = 8.dp), Arrangement.spacedBy(if (wide) 18.dp else 10.dp), Alignment.CenterVertically) {
                        val side = if (wide) 82.dp else 58.dp
                        Wheel(clock, length, false, Modifier.size(side))
                        Column(Modifier.weight(1f)) {
                            Text(track?.title ?: say("Choose a song", "Pilih satu lagu"), color = cream, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
                            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { Text(track?.artist.orEmpty(), Modifier.weight(1f), color = cream.copy(alpha = .8f), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium); elapsed(20.sp, FontWeight.Bold, cream); Text("/", color = cream.copy(alpha = .6f)); total(16.sp, cream) }
                            time(Modifier.fillMaxWidth().height(24.dp)) { now, all -> line(now / all, 6.dp, if (CinematicThemeEngine.plain) Color(0xFFFF9A4D) else SongHue.passed, cream.copy(alpha = .3f), 0.dp) }
                        }
                        Wheel(clock, length, true, Modifier.size(side))
                    }
                }
                val push: @Composable (Modifier) -> Unit = { m -> Row(m, Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
                    @Composable fun square(icon: String, label: String, on: Boolean, hot: Boolean = false, click: () -> Unit) = Box(Modifier.size(if (wide) 56.dp else 50.dp, 56.dp).clip(RoundedCornerShape(9.dp)).background(if (hot) lerp(WARM, Color.Black, .4f) else if (CinematicThemeEngine.plain) Color(0xFF8F8263) else Color(0xFF8A90A0)).padding(bottom = 4.dp).clip(RoundedCornerShape(9.dp))
                        .background(if (hot) WARM else if (CinematicThemeEngine.plain) Color(0xFFF7F0DF) else Color.White).clickable(enabled = on, onClick = click).semantics { contentDescription = label; role = Role.Button }, Alignment.Center) { LineIcon(icon, if (hot) Color.White else if (on) COCOA else COCOA.copy(alpha = .35f), 24.dp) }
                    square("shuffle", tr("Shuffle"), shuffle != null) { shuffle?.let { controls?.sendCustomAction(it, null) } }
                    square("prev", tr("Previous"), controls != null) { SongNow.onward = false; controls?.skipToPrevious() }
                    square(if (playing) "pause" else "play", word, true, true, play)
                    square("next", tr("Next"), controls != null) { SongNow.onward = true; controls?.skipToNext() }
                    square("repeat", tr("Repeat"), repeat != null) { repeat?.let { controls?.sendCustomAction(it, null) } }
                } }
                if (wide) { Row(horizontalArrangement = Arrangement.spacedBy(24.dp), verticalAlignment = Alignment.CenterVertically) { tape(Modifier.weight(1f)); push(Modifier) }
                    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) { loud(Modifier.width(280.dp)); tools(Modifier) } }
                else { tape(Modifier.fillMaxWidth()); push(Modifier.fillMaxWidth()); loud(Modifier.fillMaxWidth()); tools(Modifier.fillMaxWidth()) }
            }
            8 -> { val skin = CinematicThemeEngine.now; val thick = when (skin) { Skin.ONEUI -> 8.dp; Skin.IOS -> 7.dp; else -> 5.dp }; val font = when (skin) { Skin.NOTHING -> rememberFont("Doto", 900); else -> null }
                // Inside the panel, below the words. Each identity has its own row of keys, line of time and buttons
                val name: @Composable (Modifier, Boolean) -> Unit = { m, mid -> Column(m, horizontalAlignment = if (mid) Alignment.CenterHorizontally else Alignment.Start) { Text(track?.title ?: say("Choose a song", "Pilih satu lagu"), fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.headlineSmall); if (!track?.artist.isNullOrEmpty()) Text(track!!.artist, color = Color.White.copy(alpha = .78f), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium) } }
                @Composable fun back(size: Dp) = key("prev", tr("Previous"), controls != null, size) { SongNow.onward = false; controls?.skipToPrevious() }
                @Composable fun onward(size: Dp) = key("next", tr("Next"), controls != null, size) { SongNow.onward = true; controls?.skipToNext() }
                @Composable fun clockAt() = RollingTime(clockText(seconds * 1000), if (font != null) 19.sp else 14.sp, ink, FontWeight.Medium, font)
                @Composable fun lengthAt() = Text((if (guess > 0) "≈ " else "") + if (length > 0) clockText(length) else "–:––", color = ink.copy(alpha = .76f), maxLines = 1, style = TextStyle(fontSize = if (font != null) 19.sp else 14.sp, fontWeight = FontWeight.Medium, fontFeatureSettings = "tnum", fontFamily = font))
                val rail: DrawScope.(Float, Float) -> Unit = { now, all -> if (skin == Skin.NOTHING) dots(now / all) else line(now / all, thick, if (skin == Skin.IOS) Color.White else SongHue.passed, Color.White.copy(alpha = .26f), if (skin == Skin.IOS) 0.dp else 8.dp) }
                @Composable fun small(icon: String, label: String, lit: Boolean = false, click: () -> Unit) = Box(Modifier.size(48.dp).then(when (skin) { Skin.IOS -> Modifier.clip(CircleShape).background(Color.White.copy(alpha = if (lit) .26f else 0f)); Skin.NOTHING -> Modifier.clip(CircleShape).background(if (lit) Color(0xFFD81921) else Color.Black).border(1.dp, Color.White.copy(alpha = .28f), CircleShape); Skin.ONEUI -> Modifier.clip(CircleShape).background(if (lit) Color.White else Color.White.copy(alpha = .13f)); else -> Modifier.thinGlass(24.dp, lit) }).clickable(onClick = click).semantics { contentDescription = label }, Alignment.Center) { ModIcon(icon, 22.dp, if (skin == Skin.ONEUI && lit) Color(0xFF17171A) else Color.White) }
                val more: @Composable () -> Unit = { small("cast", say("Sound output", "Output bunyi")) { openPanel("sound") }; small("words", say("Lyrics", "Lirik"), seen, flip); small("full", say("Lyrics on the whole screen", "Lirik penuh skrin")) { if (!track?.title.isNullOrBlank()) SongNow.full = true } }
                @Composable fun heart(size: Dp, sign: Dp) = Box(Modifier.size(if (skin == Skin.ONEUI) size * 1.35f else size, size).then(when (skin) { Skin.IOS -> Modifier.clip(CircleShape); Skin.NOTHING -> Modifier.clip(CircleShape).background(Color(0xFFD81921)); Skin.ONEUI -> Modifier.clip(RoundedCornerShape(if (playing) 24.dp else size / 2)).background(Color.White); else -> Modifier.thinGlass(size / 2, true) }).clickable(onClick = play).semantics { contentDescription = word; role = Role.Button }, Alignment.Center) { LineIcon(if (playing) "pause" else "play", if (skin == Skin.ONEUI) Color(0xFF17171A) else Color.White, sign) }
                when (skin) {
                    // Name, time, large keys without a ground, volume
                    Skin.IOS -> { Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { name(Modifier.weight(1f), false); more() }; time(Modifier.fillMaxWidth().height(28.dp), rail); Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { clockAt(); lengthAt() }
                        Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), Arrangement.spacedBy(if (wide) 40.dp else 26.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) { back(38.dp); heart(68.dp, 48.dp); onward(38.dp) }; loud(Modifier.fillMaxWidth()) }
                    // Name in the middle, a thick line, all keys in one row with a white capsule
                    Skin.ONEUI -> { name(Modifier.fillMaxWidth(), true); time(Modifier.fillMaxWidth().height(32.dp), rail); Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { clockAt(); lengthAt() }
                        Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly, Alignment.CenterVertically) { mixed(); back(30.dp); heart(60.dp, 28.dp); onward(30.dp); again() }; Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { loud(Modifier.weight(1f).padding(end = 8.dp)); more() } }
                    // Dots for the time and round keys with a thin line
                    Skin.NOTHING -> { Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Box(Modifier.size(9.dp).clip(CircleShape).background(if (playing) Color(0xFFD81921) else Color.White.copy(alpha = .4f))); name(Modifier.weight(1f), false); clockAt(); Text("/", color = ink.copy(alpha = .5f)); lengthAt() }; time(Modifier.fillMaxWidth().height(38.dp), rail)
                        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { small("prev", tr("Previous")) { SongNow.onward = false; controls?.skipToPrevious() }; heart(60.dp, 26.dp); small("next", tr("Next")) { SongNow.onward = true; controls?.skipToNext() }; loud(Modifier.weight(1f).padding(horizontal = 10.dp)); more() } }
                    else -> { Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) { name(Modifier.weight(1f), false); back(32.dp); heart(66.dp, 30.dp); onward(32.dp) }
                        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) { clockAt(); time(Modifier.weight(1f).height(32.dp), rail); lengthAt() }; Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { loud(Modifier.weight(1f).padding(end = 10.dp)); more() } } }
            }
            2 -> { upper(30.sp, FontWeight.Bold, 24.sp, 48.dp) { now, all -> wave(now, all, path) }; lower() }
            5 -> { upper(50.sp, FontWeight.Light, 22.sp, 44.dp) { now, all -> line(now / all, 2.dp, SongHue.passed, Color.White.copy(alpha = .4f), 6.dp) }; lower() }
            6 -> { upper(30.sp, FontWeight.Bold, 24.sp, 48.dp) { now, all -> blocks(now / all, glow.first, glow.second) }; lower() }
            7 -> { upper(28.sp, FontWeight.Bold, 22.sp, 48.dp) { now, all -> dots(now / all) }; lower() }
            else -> { upper(30.sp, FontWeight.Bold, 24.sp, 48.dp) { now, all -> ruler(now, all) }; lower() }
        }
    }
}
private fun lit(c: Color, light: Float, turn: Float): Color { val h = FloatArray(3); androidx.core.graphics.ColorUtils.colorToHSL(c.toArgb(), h); return Color(androidx.core.graphics.ColorUtils.HSLToColor(floatArrayOf((h[0] + turn) % 360, maxOf(h[1], .62f), light))) }

/** One reel of the cassette. The tape goes from the left one to the right one as the song passes, and both turn with its time. */
@Composable
private fun Wheel(clock: LongState, length: Long, right: Boolean, modifier: Modifier) = Canvas(modifier) {
    val part = if (length > 0) (clock.longValue / length.toFloat()).coerceIn(0f, 1f) else 0f
    val r = size.width / 2; val full = if (right) part else 1f - part
    drawCircle(if (CinematicThemeEngine.plain) Color(0xFF5B4630) else Color(0xFF4A5468), r * (.52f + .46f * full))
    drawCircle(CREAM, r * .46f); drawCircle(COCOA, r * .37f)
    val turn = clock.longValue / 1000f * 1.4f
    repeat(6) { i -> val a = turn + i * Math.PI.toFloat() / 3; drawLine(CREAM, Offset(center.x + kotlin.math.cos(a) * r * .2f, center.y + kotlin.math.sin(a) * r * .2f), Offset(center.x + kotlin.math.cos(a) * r * .4f, center.y + kotlin.math.sin(a) * r * .4f), r * .1f, StrokeCap.Round) }
}

/** The next songs, exactly as the playing app lists them, with the minutes of each. A press plays that one in the app. */
@Composable
private fun UpNext(track: Track, name: String) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val clock = rememberClock(track)
    var all by remember { mutableStateOf(false) }
    val rows = track.next.take(if (all) 60 else 10)
    LaunchedEffect(track.print.let { track.next.take(10).map { it.queueId } }) { SongLengths.fill(context, track.next.take(10).filter { SongLengths.of(it) == null }.map { it.description.title.toString() to it.description.subtitle?.toString().orEmpty() }) }
    Column(Modifier.animateContentSize(tween(260)), Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Text(say("Next songs in $name", "Lagu seterusnya di $name"), Modifier.weight(1f, false), color = colors.onBackground, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleLarge)
            val times = track.next.map { SongLengths.of(it) }
            if (times.isNotEmpty()) Text(say("${times.size} songs", "${times.size} lagu") + if (times.all { it != null }) " · " + (times.sumOf { it!!.ms } / 60_000f).roundToInt() + say(" min", " minit") else "", color = colors.onBackground.copy(alpha = .7f), style = MaterialTheme.typography.bodyMedium)
        }
        if (rows.isEmpty()) Text(if (track.queue.isEmpty()) say("$name does not share its list of next songs. The next button still works.", "$name tidak berkongsi senarai lagu seterusnya. Butang seterusnya masih berfungsi.") else say("This is the last song in the list.", "Ini lagu terakhir dalam senarai."),
            color = colors.onBackground.copy(alpha = .74f), style = MaterialTheme.typography.bodyMedium)
        BoxWithConstraints {
            val columns = if (maxWidth > 720.dp) 2 else 1
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                rows.chunked(columns).forEach { pair ->
                    Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                        pair.forEach { item ->
                            val d = item.description
                            Row(Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).clickable { runCatching { track.player.transportControls.skipToQueueItem(item.queueId) } }.padding(8.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                                Box(Modifier.size(56.dp).clip(RoundedCornerShape(12.dp)).background(colors.onBackground.copy(alpha = .12f)), Alignment.Center) {
                                    LineIcon("music", colors.onBackground.copy(alpha = .8f), 20.dp)
                                    (d.iconBitmap ?: d.iconUri)?.let { AsyncImage(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
                                }
                                Column(Modifier.weight(1f)) {
                                    Text(d.title?.toString().orEmpty(), color = colors.onBackground, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
                                    val who = artistOf(d.subtitle?.toString().orEmpty())
                                    if (who.isNotEmpty()) Text(who, color = colors.onBackground.copy(alpha = .74f), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    val time = SongLengths.of(item)
                                    Text(time?.let { (if (it.exact) "" else "≈ ") + clockText(it.ms) } ?: "–:––", color = colors.onBackground, style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"))
                                    if (item === track.next.first() && track.length > 0) {
                                        val left by remember(track.length) { derivedStateOf { (track.length - clock.longValue).coerceAtLeast(0L) / 1000 } }
                                        Text(say("plays in ", "main dalam ") + clockText(left * 1000), color = colors.onBackground.copy(alpha = .74f), style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"))
                                    }
                                }
                            }
                        }
                        if (pair.size < columns) Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
        if (track.next.size > 10) TextButton({ all = !all }) { Text(if (all) say("Show less", "Tunjuk sedikit") else say("Show all ", "Tunjuk semua ") + track.next.size) }
    }
}
