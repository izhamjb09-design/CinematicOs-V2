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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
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

/** One reading of the player. */
private class Track(val player: MediaController) {
    val data: MediaMetadata? = player.metadata
    val state: PlaybackState? = player.playbackState
    val title = data?.getString(MediaMetadata.METADATA_KEY_TITLE)
    val artist = data?.run { getString(MediaMetadata.METADATA_KEY_ARTIST) ?: getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST) }.orEmpty()
    val art: Bitmap? = data?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART) ?: data?.getBitmap(MediaMetadata.METADATA_KEY_ART)
    val length = data?.getLong(MediaMetadata.METADATA_KEY_DURATION)?.coerceAtLeast(0L) ?: 0L
    val key = songKey(title, art)
    val playing = state?.state == PlaybackState.STATE_PLAYING
    val queue: List<MediaSession.QueueItem> = runCatching { player.queue }.getOrNull().orEmpty()
    val active = state?.activeQueueItemId ?: -1L
    /** Two readings with the same print need no new drawing. */
    val print = listOf(player.sessionToken, key, artist, length, state?.state, state?.position, state?.lastPositionUpdateTime, state?.playbackSpeed, active, state?.customActions?.map { it.action }, queue.size, queue.firstOrNull()?.queueId, queue.lastOrNull()?.queueId, queue.map { it.description.title?.toString() }.hashCode())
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
    val context = LocalContext.current
    var heard by remember(selected) { mutableStateOf(Heard(true, null, emptyList())) }
    WhileVisible(selected) {
        while (true) {
            val sessions = musicSessions(context)
            val track = sessions?.firstOrNull { selected.isEmpty() || VirtualAppBridge.belongs(it.packageName, selected) }?.let { Track(it) }
            if (heard.allowed != (sessions != null) || heard.track?.print != track?.print || heard.sessions?.size != sessions?.size) heard = Heard(sessions != null, track, sessions)
            delay(if (track?.playing == true) 700 else 1500)
        }
    }
    return heard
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
fun MusicTab(apps: List<App>, selected: String, lyrics: Boolean, room: Dp, open: Boolean, select: (String) -> Unit, openApp: (App) -> Unit) {
    val context = LocalContext.current
    val heard = rememberHeard(selected)
    val track = heard.track
    val base = MaterialTheme.colorScheme
    val bare = open && LocalSongWall.current > 0 && SongNow.key.isNotEmpty() && base.background.luminance() < .5f
    // With nothing playing, the first music app stands ready
    val app = VirtualAppBridge.player(apps, track?.player?.packageName, selected) ?: if (track != null) null else remember(apps) { musicApps(context, apps) }.firstOrNull()
    val title = track?.title; val artist = track?.artist.orEmpty()
    LaunchedEffect(track?.key, track?.playing, title, artist) { SongNow.key = track?.key.orEmpty(); SongNow.art = track?.art; SongNow.playing = track?.playing == true; SongNow.title = title.orEmpty(); SongNow.artist = artist }
    LaunchedEffect(title, artist, track?.length) { SongLengths.open(context); if (track != null && track.length > 0) { delay(1500); SongLengths.note(context, title.orEmpty(), artist, track.length) } }
    MaterialTheme(if (!bare) base else base.copy(background = Color(0xFF0B0E14), onBackground = Color.White, surface = Color(0xFF12161F), onSurface = Color.White, surfaceVariant = Color(0xFF2A3040)), AppShapes, AppType) {
        Column(verticalArrangement = Arrangement.spacedBy(22.dp)) {
            if (!heard.allowed) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(say("Allow notification access once so the launcher can see and control the song.", "Benarkan akses notifikasi sekali supaya launcher boleh kesan dan kawal lagu."), Modifier.weight(1f), color = MaterialTheme.colorScheme.onBackground)
                Button({ runCatching { context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) } }) { Text(tr("Allow access")) }
            }
            // A player that hands over no session may still show a media notification
            val note = if (track == null) rememberNoteMedia(heard.sessions, selected) else null
            if (note != null) NoteCard(note) else Stage(track, app, apps, selected, lyrics, room, bare, select, openApp)
            // Below the control bar: the next songs, or something to start with when nothing plays
            if (track != null) UpNext(track, app?.name ?: say("this app", "app ini")) else if (app != null) AppMusic(app.pkg, app.name)
        }
    }
}

@Composable
private fun Stage(track: Track?, app: App?, apps: List<App>, selected: String, lyrics: Boolean, room: Dp, bare: Boolean, select: (String) -> Unit, openApp: (App) -> Unit) {
    val context = LocalContext.current
    val title = track?.title; val artist = track?.artist.orEmpty()
    val words = rememberLyrics(lyrics, title, artist, track?.length ?: 0L, if (lyrics) ownWords(track?.data) else null, app?.name.orEmpty())
    val song = "$title|$artist"
    var shift by remember(song) { mutableLongStateOf(LyricBook.shift(context, song)) }
    val line = words.lyrics?.takeIf { it.timed }?.let { rememberLine(it, track?.state, shift) } ?: -1
    val seek: ((Long) -> Unit)? = if (track != null && track.length > 0) { ms -> runCatching { track.player.transportControls.seekTo(ms.coerceIn(0L, track.length)) } } else null
    SideEffect { SongNow.words = words; SongNow.line = line; SongNow.shift = shift; SongNow.seek = seek?.let { go -> { at: Long -> go(at - shift) } }
        SongNow.move = { by -> shift = (shift + by).coerceIn(-15_000L, 15_000L); LyricBook.shift(context, song, shift) } }
    val theme = MaterialTheme.colorScheme.primary
    val card = if (bare) Modifier else {
        val two = remember(track?.key, theme) { coverColours(track?.art) ?: (lerp(theme, Color.Black, .62f) to lerp(theme, Color.Black, .85f)) }
        Modifier.clip(RoundedCornerShape(32.dp)).background(Brush.linearGradient(listOf(two.first, two.second))).padding(22.dp)
    }
    CompositionLocalProvider(LocalContentColor provides Color.White) {
        BoxWithConstraints(card.fillMaxWidth()) {
            val wide = maxWidth > 760.dp
            val side = (if (wide) minOf(maxWidth * .44f, room - 172.dp - if (bare) 0.dp else 44.dp) else minOf(maxWidth * .62f, 460.dp)).coerceIn(220.dp, 640.dp)
            val main = minOf(if (wide) maxWidth.value * .046f else maxWidth.value * .062f, 58f).coerceAtLeast(28f).sp
            val between = (maxWidth * .045f).coerceIn(28.dp, 60.dp)
            Column(verticalArrangement = Arrangement.spacedBy(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                if (wide) Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(between), Alignment.CenterVertically) {
                    Cover(track, app, apps, selected, side, select, openApp)
                    Words(words, line, main, lyrics && !title.isNullOrBlank(), Modifier.weight(1f).height(side))
                } else {
                    Cover(track, app, apps, selected, side, select, openApp)
                    if (lyrics) Words(words, line, main, !title.isNullOrBlank(), Modifier.fillMaxWidth().height(300.dp))
                }
                Controls(track, app, wide, words.lyrics?.let { it.timed && it.lines.size > 1 } == true, shift, seek, openApp)
            }
        }
    }
}

/** The cover with the song's name on it and, in its corner, the app it plays in. A press on that corner chooses another app. */
@Composable
private fun Cover(track: Track?, app: App?, apps: List<App>, selected: String, side: Dp, select: (String) -> Unit, openApp: (App) -> Unit) {
    val context = LocalContext.current
    val shape = RoundedCornerShape(28.dp)
    var choosing by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (track?.playing == true) 1f else .97f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessLow), label = "cover")
    Box(Modifier.size(side).graphicsLayer { scaleX = scale; scaleY = scale }.clip(shape).background(Color.White.copy(alpha = .12f)).border(2.dp, Color.White.copy(alpha = .5f), shape).clickable(enabled = app != null && !choosing) { app?.let(openApp) }) {
        androidx.compose.animation.Crossfade(track?.key to track?.art, Modifier.fillMaxSize(), tween(500), label = "cover picture") { (_, art) ->
            if (art != null) Image(remember(art) { art.asImageBitmap() }, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) else Box(Modifier.fillMaxSize(), Alignment.Center) { LineIcon("music", Color.White, 72.dp) }
        }
        Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = .74f)))).padding(start = 24.dp, end = 24.dp, top = 64.dp, bottom = 20.dp)) {
            Text(track?.title ?: say("Choose a song", "Pilih satu lagu"), fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.headlineMedium)
            if (!track?.artist.isNullOrEmpty()) Text(track!!.artist, color = Color.White.copy(alpha = .86f), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
        }
        val sources = remember(apps) { musicApps(context, apps) }
        if (choosing) Column(Modifier.fillMaxSize().background(Color(0xF0101319)).clickable(remember { MutableInteractionSource() }, null) { choosing = false }.padding(top = 72.dp, start = 14.dp, end = 14.dp, bottom = 14.dp).verticalScroll(rememberScrollState())) {
            @Composable fun choice(name: String, icon: ImageBitmap?, on: Boolean, click: () -> Unit) = Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(if (on) Color.White.copy(alpha = .16f) else Color.Transparent).clickable { click(); choosing = false }.heightIn(min = 52.dp).padding(horizontal = 14.dp),
                Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                if (icon != null) Image(icon, null, Modifier.size(28.dp).clip(RoundedCornerShape(8.dp))) else Box(Modifier.size(28.dp), Alignment.Center) { LineIcon("music", Color.White, 20.dp) }
                Text(name, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
                if (on) LineIcon("check", Color.White, 18.dp)
            }
            choice(say("Auto: the app that plays", "Auto: app yang sedang main"), null, selected.isEmpty()) { select("") }
            sources.forEach { a -> choice(a.name, a.icon, selected == a.pkg) { select(a.pkg) } }
        }
        Row(Modifier.padding(14.dp).clip(CircleShape).background(Color.Black.copy(alpha = .58f)).clickable(onClickLabel = say("Choose the music app", "Pilih app muzik")) { choosing = !choosing }.heightIn(min = 44.dp).padding(start = 10.dp, end = 16.dp), Arrangement.spacedBy(9.dp), Alignment.CenterVertically) {
            if (app != null) Image(app.icon, null, Modifier.size(26.dp).clip(RoundedCornerShape(8.dp))) else LineIcon("music", Color.White, 18.dp)
            Text(app?.name ?: say("Music app", "App muzik"), maxLines = 1, style = MaterialTheme.typography.labelLarge)
            LineIcon("hide", Color.White.copy(alpha = .8f), 14.dp)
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
    }, modifier.clipToBounds()) { list, limits ->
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
    if (track?.playing == true) WhileVisible(track.print to slow) { while (true) { now.longValue = read(); delay(if (slow) 500 else 100) } }
    return now
}

/** Numbers that roll like a counter. */
@Composable
fun RollingTime(text: String, size: TextUnit, color: Color, bold: Boolean) = Row(Modifier.clearAndSetSemantics { contentDescription = text }, verticalAlignment = Alignment.CenterVertically) {
    val calm = LocalPerf.current.let { it.level == AnimLevel.LOW || it.reducedMotion }
    val style = TextStyle(color = color, fontSize = size, lineHeight = size * 1.2f, fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium, fontFeatureSettings = "tnum")
    text.forEachIndexed { i, c -> key(text.length - i) {
        if (c == ':' || calm) Text("$c", style = style)
        else AnimatedContent(c, Modifier.clipToBounds(), transitionSpec = {
            slideInVertically(spring(.72f, 420f)) { it } + fadeIn(tween(180)) togetherWith slideOutVertically(tween(240)) { -it } + fadeOut(tween(160)) using SizeTransform(clip = false)
        }, label = "digit") { Text("$it", style = style) }
    } }
}

/** A ruler of the song: one mark for every few seconds, a taller one at each minute. The marks around the running second rise and it glows. A press or drag jumps there. */
@Composable
private fun TimeRuler(clock: LongState, length: Long, enabled: Boolean, drag: MutableState<Float?>, modifier: Modifier, seek: (Long) -> Unit) {
    val latest by rememberUpdatedState(seek)
    Canvas(modifier.height(48.dp).semantics {
        contentDescription = say("Song time", "Masa lagu"); stateDescription = clockText(clock.longValue / 5000 * 5000) + " / " + clockText(length)
        if (enabled) setProgress { latest((it * length).toLong()); true }
        progressBarRangeInfo = ProgressBarRangeInfo(if (length > 0) (clock.longValue / 5000 * 5000 / length.toFloat()).coerceIn(0f, 1f) else 0f, 0f..1f)
    }.pointerInput(enabled, length) { if (enabled) detectTapGestures { latest(((it.x / size.width).coerceIn(0f, 1f) * length).toLong()) } }
        .pointerInput(enabled, length) { if (enabled) detectHorizontalDragGestures(onDragEnd = { drag.value?.let { latest((it * length).toLong()) }; drag.value = null }, onDragCancel = { drag.value = null }) { c, _ -> c.consume(); drag.value = (c.position.x / size.width).coerceIn(0f, 1f) } }) {
        val seconds = (length / 1000f).coerceAtLeast(1f)
        val step = listOf(1, 2, 3, 5, 10, 15, 30, 60, 120, 300).firstOrNull { seconds / it * 9.dp.toPx() <= size.width } ?: 600
        val count = (seconds / step).toInt()
        val now = drag.value?.times(seconds) ?: if (length > 0) clock.longValue / 1000f else 0f
        val p = now / step
        val wide = 3.dp.toPx(); val minute = 60 / step.coerceAtMost(60)
        val lit = p.toInt()
        for (i in 0..count) {
            val x = wide / 2 + (size.width - wide) * (i * step / seconds)
            val rise = exp(-(i - p) * (i - p) / 9f)
            val high = ((if (i % minute == 0) 21.dp else 11.dp).toPx() + rise * 22.dp.toPx()).coerceAtMost(size.height)
            if (i == lit && length > 0) for (g in 3 downTo 1) drawRoundRect(Color.White.copy(alpha = .11f), Offset(x - wide * (.5f + g), (size.height - high) / 2 - g * 2.dp.toPx()), Size(wide * (1 + 2 * g), high + g * 4.dp.toPx()), CornerRadius(wide * (1 + g)))
            drawRoundRect(Color.White.copy(alpha = if (i <= lit && length > 0) 1f else .33f), Offset(x - wide / 2, (size.height - high) / 2), Size(wide, high), CornerRadius(wide / 2))
        }
    }
}

/** A plain line with a round grip. */
@Composable
private fun LineSlider(value: Float, name: String, modifier: Modifier, change: (Float) -> Unit) {
    val latest by rememberUpdatedState(change)
    Canvas(modifier.height(44.dp).semantics { contentDescription = name; progressBarRangeInfo = ProgressBarRangeInfo(value, 0f..1f); setProgress { latest(it); true } }
        .pointerInput(Unit) { detectTapGestures { latest((it.x / size.width).coerceIn(0f, 1f)) } }
        .pointerInput(Unit) { detectHorizontalDragGestures { c, _ -> c.consume(); latest((c.position.x / size.width).coerceIn(0f, 1f)) } }) {
        val line = 7.dp.toPx(); val r = 9.dp.toPx(); val x = r + (size.width - 2 * r) * value.coerceIn(0f, 1f)
        drawLine(Color.White.copy(alpha = .3f), Offset(line / 2, center.y), Offset(size.width - line / 2, center.y), line, StrokeCap.Round)
        drawLine(Color.White, Offset(line / 2, center.y), Offset(x, center.y), line, StrokeCap.Round)
        drawCircle(Color.White, r, Offset(x, center.y))
    }
}

/** One wide bar below cover and words. */
@Composable
private fun Controls(track: Track?, app: App?, wide: Boolean, timed: Boolean, shift: Long, seek: ((Long) -> Unit)?, openApp: (App) -> Unit) {
    val context = LocalContext.current
    val openPanel = LocalOpenPanel.current
    val clock = rememberClock(track)
    val drag = remember { mutableStateOf<Float?>(null) }
    // Without a length from the player, a known one is shown, but nothing can be moved then
    val guess = if (track != null && track.length == 0L) SongLengths.of(track.title.orEmpty(), track.artist)?.ms ?: 0L else 0L
    val length = track?.length?.takeIf { it > 0 } ?: guess
    val shape = RoundedCornerShape(28.dp)
    Column(Modifier.fillMaxWidth().clip(shape).background(Color.Black.copy(alpha = .3f)).border(1.dp, Color.White.copy(alpha = .17f), shape).padding(start = 22.dp, end = 22.dp, top = 10.dp, bottom = 12.dp), Arrangement.spacedBy(2.dp)) {
        val seconds by remember(length) { derivedStateOf { drag.value?.let { (it * length).toLong() / 1000 } ?: (clock.longValue / 1000) } }
        val elapsed: @Composable () -> Unit = { RollingTime(clockText(seconds * 1000), 30.sp, Color.White, true) }
        val total: @Composable () -> Unit = { Text((if (guess > 0) "≈ " else "") + if (length > 0) clockText(length) else "–:––", color = Color.White.copy(alpha = .74f), style = TextStyle(fontSize = 24.sp, fontWeight = FontWeight.Medium, fontFeatureSettings = "tnum")) }
        val ruler: @Composable (Modifier) -> Unit = { m -> TimeRuler(clock, length, seek != null, drag, m) { ms -> clock.longValue = ms; seek?.invoke(ms) } }
        if (wide) Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(20.dp), Alignment.CenterVertically) { elapsed(); ruler(Modifier.weight(1f)); total() }
        else { Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) { elapsed(); total() }; ruler(Modifier.fillMaxWidth()) }

        val audio = remember { context.getSystemService(AudioManager::class.java) }
        val max = remember { audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1) }
        var volume by remember { mutableFloatStateOf(audio.getStreamVolume(AudioManager.STREAM_MUSIC) / max.toFloat()) }
        WhileVisible(Unit) { while (true) { val v = audio.getStreamVolume(AudioManager.STREAM_MUSIC); if ((volume * max).roundToInt() != v) volume = v / max.toFloat(); delay(900) } }
        val loud: @Composable (Modifier) -> Unit = { m ->
            Row(m, Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { LineIcon("volume", Color.White, 20.dp); LineSlider(volume, tr("Volume"), Modifier.weight(1f)) { volume = it; if (!audio.isVolumeFixed) runCatching { audio.setStreamVolume(AudioManager.STREAM_MUSIC, (it * max).roundToInt(), 0) } } }
        }
        val controls = track?.player?.transportControls
        val playing = track?.playing == true
        @Composable fun key(icon: String, label: String, on: Boolean, size: Dp = 26.dp, click: () -> Unit) = IconButton(click, Modifier.size(52.dp).semantics { contentDescription = label }, enabled = on) { LineIcon(icon, if (on) Color.White else Color.White.copy(alpha = .35f), size) }
        val keys: @Composable (Modifier) -> Unit = { m ->
            Row(m, Arrangement.spacedBy(if (wide) 14.dp else 6.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
                val shuffle = track?.custom("shuffle"); val repeat = track?.custom("repeat")
                key("shuffle", tr("Shuffle"), shuffle != null, 23.dp) { shuffle?.let { controls?.sendCustomAction(it, null) } }
                key("prev", tr("Previous"), controls != null) { controls?.skipToPrevious() }
                val corner by animateDpAsState(if (playing) 22.dp else 31.dp, label = "corner")
                Surface({ if (playing) controls?.pause() else if (controls != null) controls.play() else app?.let(openApp) }, Modifier.size(92.dp, 62.dp).semantics { contentDescription = if (playing) tr("Pause") else tr("Play") },
                    shape = RoundedCornerShape(corner), color = Color.White, contentColor = Color(0xFF15171C)) { Box(contentAlignment = Alignment.Center) { LineIcon(if (playing) "pause" else "play", Color(0xFF15171C), 29.dp) } }
                key("next", tr("Next"), controls != null) { controls?.skipToNext() }
                key("repeat", tr("Repeat"), repeat != null, 23.dp) { repeat?.let { controls?.sendCustomAction(it, null) } }
            }
        }
        val tools: @Composable (Modifier) -> Unit = { m ->
            Row(m, Arrangement.End, Alignment.CenterVertically) {
                if (timed) {
                    Text(say("Lyric time", "Masa lirik"), color = Color.White.copy(alpha = .84f), maxLines = 1, style = MaterialTheme.typography.labelMedium)
                    key("minus", say("Lyrics later", "Lambatkan lirik"), true, 18.dp) { SongNow.move(-500) }
                    Text((if (shift > 0) "+" else "") + "%.1fs".format(shift / 1000f), Modifier.widthIn(min = 40.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center, maxLines = 1, style = MaterialTheme.typography.labelLarge)
                    key("plus", say("Lyrics earlier", "Awalkan lirik"), true, 18.dp) { SongNow.move(500) }
                }
                key("full", say("Lyrics on the whole screen", "Lirik penuh skrin"), !track?.title.isNullOrBlank(), 20.dp) { SongNow.full = true }
                key("eq", "Equalizer", true, 22.dp) { openPanel("eq") }
            }
        }
        if (wide) Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { loud(Modifier.widthIn(max = 280.dp)) }; keys(Modifier); tools(Modifier.weight(1f))
        } else { keys(Modifier.fillMaxWidth()); loud(Modifier.fillMaxWidth()); tools(Modifier.fillMaxWidth()) }
    }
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
