package com.cinematic.os

import android.app.SearchManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.graphics.Bitmap
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.PlaybackState
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.provider.MediaStore
import android.provider.Settings
import android.widget.Toast
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.ColorUtils
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.delay

val MUSIC_APPS = setOf("com.spotify.music", "com.google.android.apps.youtube.music", "com.huawei.music",
    "com.android.mediacenter", "com.tencent.ibg.joox", "com.apple.android.music", "com.soundcloud.android")

/** Installed apps that say they can play music, so changed or renamed versions are found too. */
fun musicApps(context: Context, apps: List<App>): List<App> {
    val pm = context.packageManager
    val able = (runCatching { pm.queryIntentActivities(Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH), 0).map { it.activityInfo.packageName } }.getOrDefault(emptyList()) +
        runCatching { pm.queryIntentServices(Intent("android.media.browse.MediaBrowserService"), 0).map { it.serviceInfo.packageName } }.getOrDefault(emptyList())).toSet()
    return apps.filter { !VirtualAppBridge.isHost(it.pkg) && (it.real in MUSIC_APPS || it.pkg in able || it.category == ApplicationInfo.CATEGORY_AUDIO) }.sortedByDescending { it.real in MUSIC_APPS }
}

private fun open(context: Context, intent: Intent) = runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess

/**
 * Plays a song in the music app. The running player is asked first; if the song does not start within a few
 * seconds the app itself is opened on that song, because some players accept the request and then ignore it.
 */
suspend fun sendSong(context: Context, app: String, title: String, artist: String) {
    val query = "$title $artist".trim()
    fun tell(text: String) = Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
    fun plain(s: String) = s.lowercase().filter { it.isLetterOrDigit() }
    val wanted = plain(title.substringBefore("(").substringBefore(" - ")).ifEmpty { plain(title) }
    val player = musicSessions(context)?.firstOrNull { VirtualAppBridge.belongs(it.packageName, app) }
    if (player != null && ((player.playbackState?.actions ?: 0L) and PlaybackState.ACTION_PLAY_FROM_SEARCH) != 0L) {
        val before = player.metadata?.getString(MediaMetadata.METADATA_KEY_TITLE)
        runCatching { player.transportControls.playFromSearch(query, Bundle()) }
        repeat(8) {
            delay(450)
            val now = player.metadata?.getString(MediaMetadata.METADATA_KEY_TITLE).orEmpty()
            if (plain(now).contains(wanted) || (now != before && now.isNotEmpty())) return
        }
    }
    val play = Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH).putExtra(MediaStore.EXTRA_MEDIA_FOCUS, "vnd.android.cursor.item/audio")
        .putExtra(MediaStore.EXTRA_MEDIA_TITLE, title).putExtra(MediaStore.EXTRA_MEDIA_ARTIST, artist).putExtra(SearchManager.QUERY, query)
    val web = Uri.parse("https://music.youtube.com/search?q=" + Uri.encode(query))
    if (app.isEmpty()) {
        if (!open(context, play) && !open(context, Intent(Intent.ACTION_VIEW, web))) tell(say("No music app found", "Tiada app muzik dijumpai"))
        return
    }
    // An app inside GBox or GSpace cannot be sent a song from outside; Android only knows the container
    val tries = if (VirtualAppBridge.isHost(ownerOf(app))) emptyList() else listOfNotNull(play.setPackage(app),
        if ("spotify" in app) Intent(Intent.ACTION_VIEW, Uri.parse("spotify:search:" + Uri.encode(query))).setPackage(app) else null,
        if ("youtube" in app) Intent(Intent.ACTION_VIEW, web).setPackage(app) else null,
        Intent(Intent.ACTION_SEARCH).setPackage(app).putExtra(SearchManager.QUERY, query),
        Intent(MediaStore.INTENT_ACTION_MEDIA_SEARCH).setPackage(app).putExtra(SearchManager.QUERY, query))
    if (tries.any { open(context, it) }) return
    // The last way: open the app with the song name ready to paste
    context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("song", query))
    if (VirtualAppBridge.launch(context, app, "").ok) tell(say("This app has no song link. The song name is copied; paste it in its search.", "App ini tiada pautan lagu. Nama lagu sudah disalin, tampal di carian app."))
    else tell(say("The music app could not be opened", "App muzik tidak dapat dibuka"))
}

/** Two calm colours from the album picture. */
private fun coverColours(art: Bitmap?): Pair<Color, Color>? = runCatching {
    val tiny = Bitmap.createScaledBitmap(art!!.copy(Bitmap.Config.ARGB_8888, false), 12, 12, true)
    val pixels = IntArray(144).also { tiny.getPixels(it, 0, 12, 0, 0, 12, 12) }
    val hsl = FloatArray(3)
    val best = pixels.maxBy { ColorUtils.colorToHSL(it, hsl); hsl[1] * (1 - Math.abs(hsl[2] - .45f)) }
    ColorUtils.colorToHSL(best, hsl)
    val s = hsl[1].coerceAtMost(.6f)
    Color(ColorUtils.HSLToColor(floatArrayOf(hsl[0], s, .3f))) to Color(ColorUtils.HSLToColor(floatArrayOf((hsl[0] + 25) % 360, s, .13f)))
}.getOrNull()

@Composable
private fun WaveBar(part: Float, playing: Boolean, enabled: Boolean, seek: (Float, Boolean) -> Unit) {
    val moving = playing && LocalPerf.current.moving
    val phase = rememberSlowLoop(1800, moving)
    val height by animateFloatAsState(if (playing) 1f else 0f, tween(350), label = "height")
    val latest by rememberUpdatedState(seek)
    var last by remember { mutableFloatStateOf(0f) }
    Canvas(Modifier.fillMaxWidth().height(48.dp)
        .pointerInput(enabled) { if (enabled) detectTapGestures { latest((it.x / size.width).coerceIn(0f, 1f), true) } }
        .pointerInput(enabled) { if (enabled) detectHorizontalDragGestures(onDragEnd = { latest(last, true) }) { c, _ -> c.consume(); last = (c.position.x / size.width).coerceIn(0f, 1f); latest(last, false) } }) {
        val line = 5.dp.toPx()
        val y = center.y
        val x = part.coerceIn(0f, 1f) * size.width
        drawLine(Color.White.copy(alpha = .28f), Offset(x, y), Offset(size.width, y), line, StrokeCap.Round)
        val wave = Path().apply { moveTo(0f, y); var i = 0f; while (i < x) { lineTo(i, y + sin(i / 11.dp.toPx() - (phase?.value ?: 0f) * 2 * PI.toFloat()) * 6.dp.toPx() * height); i += 4f } }
        drawPath(wave, Color.White, style = Stroke(line, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawRoundRect(Color.White, Offset(x - 3.dp.toPx(), y - 15.dp.toPx()), Size(6.dp.toPx(), 30.dp.toPx()), CornerRadius(3.dp.toPx()))
    }
}

@Composable
fun MediaControls(apps: List<App>, selected: String, lyrics: Boolean, select: (String) -> Unit, openApp: (App) -> Unit) {
    val context = LocalContext.current
    val openPanel = LocalOpenPanel.current
    var tick by remember { mutableIntStateOf(0) }
    var sessions by remember { mutableStateOf<List<MediaController>?>(emptyList()) }
    WhileVisible(Unit) { while (true) { sessions = musicSessions(context); tick++; delay(if (sessions?.any { it.playbackState?.state == PlaybackState.STATE_PLAYING } == true) 700 else 1500) } }
    val sources = remember(apps) { musicApps(context, apps) }
    tick
    val player = sessions?.firstOrNull { selected.isEmpty() || VirtualAppBridge.belongs(it.packageName, selected) }
    val state = player?.playbackState
    val playing = state?.state == PlaybackState.STATE_PLAYING
    val data = player?.metadata
    val length = data?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L
    val art = data?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART) ?: data?.getBitmap(MediaMetadata.METADATA_KEY_ART)
    val title = data?.getString(MediaMetadata.METADATA_KEY_TITLE)
    val theme = MaterialTheme.colorScheme.primary
    val colours = remember(title, art != null, theme) { coverColours(art) ?: (lerp(theme, Color.Black, .62f) to lerp(theme, Color.Black, .85f)) }
    val one by animateColorAsState2(colours.first)
    val two by animateColorAsState2(colours.second)
    val songId = remember(title, art) { songKey(title, art) }
    val artist = data?.run { getString(MediaMetadata.METADATA_KEY_ARTIST) ?: getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST) }.orEmpty()
    LaunchedEffect(songId, playing, title, artist) { SongNow.key = songId; SongNow.art = art; SongNow.playing = playing; SongNow.title = title.orEmpty(); SongNow.artist = artist }
    val words = rememberLyrics(lyrics, title, artist, length, if (lyrics) ownWords(data) else null, player?.let { VirtualAppBridge.player(apps, it.packageName, selected) }?.name.orEmpty())
    val songName = "$title|$artist"
    var shift by remember(songName) { mutableLongStateOf(LyricBook.shift(context, songName)) }
    val line = words.lyrics?.takeIf { it.timed }?.let { rememberLine(it, state, shift) } ?: -1
    SideEffect { SongNow.words = words; SongNow.line = line; SongNow.shift = shift; SongNow.move = { by -> shift = (shift + by).coerceIn(-15_000L, 15_000L); LyricBook.shift(context, songName, shift) } }
    fun custom(word: String) = state?.customActions?.firstOrNull { it.name.toString().contains(word, true) || it.action.contains(word, true) }
    val position = (if (state == null) 0L else state.position + if (playing) ((SystemClock.elapsedRealtime() - state.lastPositionUpdateTime) * state.playbackSpeed).toLong() else 0L).coerceIn(0L, maxOf(length, 0L))
    var drag by remember { mutableStateOf<Float?>(null) }
    fun time(ms: Long) = "%d:%02d".format(ms / 60000, ms / 1000 % 60)

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            val auto = player?.let { VirtualAppBridge.player(apps, it.packageName, "") }?.name
            FilterChip(selected.isEmpty(), { select("") }, { Text("Auto" + if (selected.isEmpty() && auto != null) " · $auto" else "") })
            sources.forEach { a -> FilterChip(selected == a.pkg, { select(a.pkg) }, { Text(a.name) }, leadingIcon = { Image(a.icon, null, Modifier.size(20.dp).clip(RoundedCornerShape(5.dp))) }) }
        }
        if (sessions == null) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(say("Allow notification access once so the launcher can see and control the song.", "Benarkan akses notifikasi sekali supaya launcher boleh kesan dan kawal lagu."), Modifier.weight(1f))
            Button({ runCatching { context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) } }) { Text(tr("Allow access")) }
        }
        // A player that hands over no session may still show a media notification
        val note = if (player == null) rememberNoteMedia(sessions, selected) else null
        if (note != null) { NoteCard(note); return@Column }
        CompositionLocalProvider(LocalContentColor provides Color.White) {
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(32.dp)).background(Brush.linearGradient(listOf(one, two)))) {
            if (LocalSongWall.current > 0) SongWallpaper(songId, art, playing && !SongNow.full, Modifier.matchParentSize())
            BoxWithConstraints(Modifier.fillMaxWidth().padding(24.dp)) {
                val wide = maxWidth > 560.dp
                val scale by animateFloatAsState(if (playing) 1f else .93f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessLow), label = "cover")
                val cover: @Composable (Modifier) -> Unit = { m ->
                    Box(m.graphicsLayer { scaleX = scale; scaleY = scale }.aspectRatio(1f).clip(RoundedCornerShape(24.dp)).background(Color.White.copy(alpha = .12f)), Alignment.Center) {
                        if (art != null) Image(art.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) else LineIcon("music", size = 64.dp)
                    }
                }
                val body: @Composable (Modifier) -> Unit = { m ->
                    Column(m, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        val app = VirtualAppBridge.player(apps, player?.packageName, selected)
                        if (app != null) Row(Modifier.clip(CircleShape).background(Color.Black.copy(alpha = .25f)).clickable { openApp(app) }.padding(horizontal = 12.dp, vertical = 8.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                            Image(app.icon, null, Modifier.size(20.dp).clip(RoundedCornerShape(5.dp))); Text(app.name, style = MaterialTheme.typography.labelLarge); LineIcon("right", size = 14.dp)
                        }
                        Text(title ?: say("Choose a song", "Pilih satu lagu"), style = MaterialTheme.typography.headlineLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(data?.getString(MediaMetadata.METADATA_KEY_ARTIST).orEmpty(), style = MaterialTheme.typography.titleMedium, color = Color.White.copy(alpha = .82f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        val more = remember(songId, player?.sessionToken) {
                            val queue = runCatching { player?.queue }.getOrNull().orEmpty()
                            val at = queue.indexOfFirst { it.queueId == state?.activeQueueItemId }
                            val year = data?.getLong(MediaMetadata.METADATA_KEY_YEAR) ?: 0L
                            listOfNotNull(data?.getString(MediaMetadata.METADATA_KEY_ALBUM)?.takeIf { it.isNotBlank() }, year.takeIf { it > 0 }?.toString(),
                                if (at >= 0) say("Song ${at + 1} of ${queue.size}", "Lagu ${at + 1} daripada ${queue.size}") else null,
                                queue.getOrNull(at + 1)?.takeIf { at >= 0 }?.description?.title?.let { say("Next: ", "Seterusnya: ") + it }).joinToString(" · ")
                        }
                        if (more.isNotEmpty()) Text(more, style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = .68f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (lyrics && !title.isNullOrBlank()) LyricStrip(words, line)
                        WaveBar(drag ?: if (length > 0) position / length.toFloat() else 0f, playing, length > 0) { p, done -> if (done) { player?.transportControls?.seekTo((p * length).toLong()); drag = null } else drag = p }
                        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { Text(time(drag?.let { (it * length).toLong() } ?: position)); Text(time(maxOf(length, 0L))) }
                        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
                            val controls = player?.transportControls
                            @Composable fun key(icon: String, label: String, on: Boolean, click: () -> Unit) = IconButton(click, Modifier.size(54.dp).semantics { contentDescription = label }, enabled = on) { LineIcon(icon, if (on) Color.White else Color.White.copy(alpha = .35f), 26.dp) }
                            val shuffle = custom("shuffle"); val repeat = custom("repeat")
                            key("shuffle", tr("Shuffle"), shuffle != null) { shuffle?.let { controls?.sendCustomAction(it, null) } }
                            key("prev", tr("Previous"), controls != null) { controls?.skipToPrevious() }
                            val corner by animateDpAsState(if (playing) 24.dp else 38.dp, label = "corner")
                            Surface({ if (playing) controls?.pause() else if (controls != null) controls.play() else app?.let(openApp) }, Modifier.size(104.dp, 76.dp).semantics { contentDescription = if (playing) tr("Pause") else tr("Play") },
                                shape = RoundedCornerShape(corner), color = Color.White, contentColor = Color(0xFF15171C)) { Box(contentAlignment = Alignment.Center) { LineIcon(if (playing) "pause" else "play", size = 32.dp) } }
                            key("next", tr("Next"), controls != null) { controls?.skipToNext() }
                            key("repeat", tr("Repeat"), repeat != null) { repeat?.let { controls?.sendCustomAction(it, null) } }
                        }
                        val audio = remember { context.getSystemService(AudioManager::class.java) }
                        val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                        var volume by remember(tick) { mutableFloatStateOf(audio.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat()) }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            LineIcon("volume")
                            Slider(volume, { volume = it; runCatching { audio.setStreamVolume(AudioManager.STREAM_MUSIC, it.roundToInt(), 0) } }, Modifier.weight(1f), valueRange = 0f..max.toFloat(), enabled = !audio.isVolumeFixed,
                                colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = Color.White, inactiveTrackColor = Color.White.copy(alpha = .25f)))
                            IconButton({ openPanel("eq") }, Modifier.semantics { contentDescription = "Equalizer" }) { LineIcon("eq") }
                        }
                    }
                }
                if (wide) Row(horizontalArrangement = Arrangement.spacedBy(36.dp), verticalAlignment = Alignment.CenterVertically) { cover(Modifier.weight(.4f).widthIn(max = 290.dp)); body(Modifier.weight(.6f)) }
                else Column(verticalArrangement = Arrangement.spacedBy(20.dp), horizontalAlignment = Alignment.CenterHorizontally) { cover(Modifier.width(260.dp)); body(Modifier.fillMaxWidth()) }
            }
            }
        }
    }
}

@Composable
private fun animateColorAsState2(c: Color) = androidx.compose.animation.animateColorAsState(c, tween(600), label = "cover colour")
