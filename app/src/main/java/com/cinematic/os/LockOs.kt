package com.cinematic.os

import android.app.KeyguardManager
import android.content.Context
import android.service.notification.StatusBarNotification
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/*
 * The face of the lock screen in the manner of each identity: clock, small widgets, messages in a stack, shortcuts and the place for the finger. Whether somebody may
 * come in is decided by Android alone. The light under the finger answers the touch; the lock opens only when Android says so.
 */

/** A phone with its reader under the glass, as far as the person said so or it can be assumed. */
@Composable
fun fingerOn(cfg: LockConfig): Boolean { val c = LocalContext.current; val phone = LocalConfiguration.current.smallestScreenWidthDp < 600; return phone && remember(cfg.finger) { cfg.finger == 1 || cfg.finger < 0 && c.packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_FINGERPRINT) } }

private fun lockSpring(skin: Skin) = when (skin) { Skin.IOS -> spring<Float>(.76f, 200f); Skin.NOTHING -> spring(1f, 460f); Skin.ONEUI -> spring(.9f, 240f); else -> spring(.86f, 130f) }

@Composable
fun BoxWithConstraintsScope.LockBody(cfg: LockConfig, wide: Boolean, live: Boolean, cut: (LockCut) -> Unit, note: (StatusBarNotification) -> Unit, go: () -> Unit) { val skin = CinematicThemeEngine.now; val c = LocalContext.current; val scope = rememberCoroutineScope(); val high = maxHeight; val across = maxWidth; val look = cfg.look
    val now = rememberTime(); val locale = if (malay) Locale("ms", "MY") else Locale.ENGLISH; val ink = Color(look.ink).let { if (it.alpha == 0f) Color.White else it }; val accent = Color(look.accent).let { if (it.alpha == 0f) (if (skin == Skin.ORIGINAL) tintOf(Tone.DARK).accent else ink) else it }
    val finger = fingerOn(cfg); val at = high * (cfg.fingerAt / 100f); val cuts = cfg.left != LockCut.NONE || cfg.right != LockCut.NONE; val cutAt = if (finger && at < 205.dp) maxOf(26.dp, at - 30.dp) else 28.dp; val song = if (LockPart.MUSIC in cfg.parts) rememberNowPlaying() else null; val bar = skin == Skin.ONEUI && song != null && (wide || !finger)
    val base = if (finger) at + 54.dp else if (cuts || bar) (if (wide) 112.dp else 116.dp) else 64.dp; val card = if (song != null && !bar) 106.dp else 0.dp; val side = if (wide) 470.dp else across - 36.dp
    // Android's own choice for messages on a locked screen counts as well
    val hide = LocalSys.current.hide; val muted = LocalSys.current.muted; val open = remember { !c.getSystemService(KeyguardManager::class.java).isDeviceSecure || runCatching { android.provider.Settings.Secure.getInt(c.contentResolver, "lock_screen_allow_private_notifications", 1) }.getOrDefault(0) == 1 }
    val list = if (cfg.notes == 0 || !live) emptyList() else MediaListener.active.filter { n -> n.notification.flags and (android.app.Notification.FLAG_ONGOING_EVENT or android.app.Notification.FLAG_FOREGROUND_SERVICE or android.app.Notification.FLAG_GROUP_SUMMARY) == 0 && n.packageName !in muted && n.key !in Cleared.keys && n.notification.visibility != android.app.Notification.VISIBILITY_SECRET && !n.notification.extras.containsKey(android.app.Notification.EXTRA_MEDIA_SESSION) }.sortedByDescending { it.postTime }
    val fan = remember { Animatable(0f) }; LaunchedEffect(list.size < 2) { if (list.size < 2) fan.snapTo(0f) }; val tall = if (list.isEmpty()) 0.dp else 74.dp + 11.dp * minOf(list.size - 1, 2) + 14.dp
    // ---- Clock and widgets: they shrink when the place above the messages is short, and make room for the open list ----
    val density = LocalDensity.current; val room = high - 62.dp - base - card - tall; var need by remember(look, cfg.parts, wide) { mutableStateOf(0.dp) }; val fit = if (need <= 0.dp) 1f else (room / need).coerceIn(.5f, 1f); val x = look.place % 3; val y = look.place / 3
    Box(Modifier.fillMaxWidth().padding(top = 62.dp, bottom = base + card + tall).padding(horizontal = if (wide) 56.dp else 18.dp), listOf(Alignment.TopStart, Alignment.TopCenter, Alignment.TopEnd, Alignment.CenterStart, Alignment.Center, Alignment.CenterEnd, Alignment.BottomStart, Alignment.BottomCenter, Alignment.BottomEnd)[look.place]) {
        Column(Modifier.wrapContentHeight(listOf(Alignment.Top, Alignment.CenterVertically, Alignment.Bottom)[y], true).onSizeChanged { val h = with(density) { it.height.toDp() }; if (h != need) need = h }.graphicsLayer { val s = fit * (1f - .5f * fan.value.coerceIn(0f, 1f) * minOf(1f, list.size / 4f)); scaleX = s; scaleY = s; transformOrigin = TransformOrigin(x / 2f, y / 2f); translationY = look.drop.dp.toPx() * if (y == 0) .4f else 1f }, horizontalAlignment = listOf(Alignment.Start, Alignment.CenterHorizontally, Alignment.End)[x]) {
            val part = (across / if (wide) 900.dp else 560.dp).coerceIn(.3f, 1f); CompositionLocalProvider(LocalLetter provides Letter(rememberFont(look.font, look.weight), look.size / 100f * (FONT_SIZE[look.font] ?: 1f) * part * (if (wide) .82f else 1f), ink, accent)) { FaceClock(look, now, locale, true, listOf(TextAlign.Start, TextAlign.Center, TextAlign.End)[x]) }
            val small = cfg.parts.filter { it != LockPart.MUSIC }.sorted(); if (small.isNotEmpty() || skin == Skin.NOTHING) Box(Modifier.padding(top = 20.dp).graphicsLayer { alpha = 1f - (fan.value * 2.6f).coerceIn(0f, 1f) }) { LockParts(small, skin, song, wide) } } }
    // ---- Music ----
    if (song != null) { val m = if (bar) Modifier.align(Alignment.BottomCenter).padding(bottom = 26.dp).width(if (wide) 400.dp else across - 200.dp) else Modifier.align(Alignment.BottomCenter).padding(bottom = base).width(side); Box(m.graphicsLayer { if (!bar) alpha = 1f - (fan.value * 2.6f).coerceIn(0f, 1f) }) { LockSong(song, skin, bar) } }
    // ---- Shortcuts ----
    listOf(cfg.left to Alignment.BottomStart, cfg.right to Alignment.BottomEnd).forEach { (k, where) -> if (k != LockCut.NONE) { val quick = if (k == LockCut.TORCH) rememberQuick().torch else null; val lit = quick?.on == true; val dot = skin == Skin.NOTHING
        Box(Modifier.align(where).padding(horizontal = if (wide) 48.dp else 28.dp).padding(bottom = cutAt).size(60.dp).clip(CircleShape).then(if (lit) Modifier.background(if (dot) Color(0xFFD81921) else accent) else if (dot) Modifier.background(Color(0xFFF3EFF5)) else if (skin == Skin.ONEUI) Modifier.background(Color(0x8C1C2147)) else Modifier.crystal(30.dp, Tone.DARK)).clickable { if (quick != null) quick.click() else cut(k) }.semantics { contentDescription = cutName(k) }, Alignment.Center) { ModIcon(when (k) { LockCut.TORCH -> "torch"; LockCut.CAMERA -> "camera"; LockCut.MUSIC -> "music"; else -> "snow" }, 27.dp, if (lit) (if (dot) Color.White else Color(0xFF14161D)) else if (dot) Color(0xFF17171A) else Color.White) } } }
    // ---- The way in ----
    if (finger) FingerPlace(skin, at, { fan.value < .3f }, go)
    else if (!bar) { if (skin == Skin.NOTHING) Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 26.dp).size(62.dp).clip(CircleShape).border(2.5.dp, Color.White, CircleShape).clickable { go() }.semantics { contentDescription = say("Open", "Buka") })
        else Column(Modifier.align(Alignment.BottomCenter).padding(bottom = 18.dp).clip(RoundedCornerShape(20.dp)).clickable { go() }.padding(horizontal = 40.dp, vertical = 8.dp), Arrangement.spacedBy(10.dp), Alignment.CenterHorizontally) { Say(if (skin == Skin.ONEUI) say("Swipe to unlock", "Leret untuk buka") else say("Swipe up to open", "Leret ke atas untuk buka"), 14, Color(0xE6FFFFFF)); if (skin == Skin.IOS) Box(Modifier.size(148.dp, 5.dp).clip(CircleShape).background(Color(0xE6FFFFFF))) } }
    // ---- Messages ----
    if (list.isNotEmpty()) NoteStack(list, skin, fan, high, base + card, if (finger && at < 205.dp) at + 40.dp else if (cuts) 104.dp else base, side, { n -> cfg.notes == 2 || hide == 2 || !open && n.notification.visibility != android.app.Notification.VISIBILITY_PUBLIC }, note) }

/** Messages lie in one stack. A press or a pull up fans them out, a pull down lays them together, a swipe to the side takes one away. */
@Composable
private fun BoxWithConstraintsScope.NoteStack(all: List<StatusBarNotification>, skin: Skin, fan: Animatable<Float, AnimationVector1D>, high: Dp, foot: Dp, foot2: Dp, side: Dp, secret: (StatusBarNotification) -> Boolean, open: (StatusBarNotification) -> Unit) { val c = LocalContext.current; val scope = rememberCoroutineScope(); val feel = LocalSys.current.haptic; val hand = LocalHapticFeedback.current; val calm = LocalMoves.current.still
    val most = ((high - foot2 - 210.dp) / 82.dp).toInt().coerceIn(2, 7); val list = all.take(most); val n = list.size; val tall = 74.dp; val gap = if (skin == Skin.NOTHING) 3.dp else 8.dp; val dot = skin == Skin.NOTHING; val latest by rememberUpdatedState(n)
    fun fanTo(v: Float, speed: Float = 0f) { if (feel) hand.performHapticFeedback(HapticFeedbackType.TextHandleMove); SoundEngine.play(if (v > 0f) Fx.NOTES_OPEN else Fx.NOTES_CLOSE); scope.launch { if (calm) fan.snapTo(v) else fan.animateTo(v, lockSpring(skin), speed) } }
    Box(Modifier.align(Alignment.BottomCenter).width(side).fillMaxHeight().padding(top = 60.dp)) { val whole = high - 60.dp
        if (fan.value > .5f) Box(Modifier.fillMaxSize().clickable(remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, null) { fanTo(0f) })
        list.asReversed().forEachIndexed { r, s -> val i = n - 1 - r; key(s.key) { val away = remember { Animatable(0f) }; val born = remember { Animatable(if (calm) 1f else 0f) }; LaunchedEffect(Unit) { born.animateTo(1f, lockSpring(skin)) }; val place by animateFloatAsState(i.toFloat(), lockSpring(skin), label = "seat")
            val from = remember(s.key) { senderOf(c, s) }; val hidden = secret(s); val title = if (hidden) from.name else s.notification.extras.getCharSequence("android.title")?.toString().orEmpty().ifEmpty { from.name }; val words = if (hidden) say("1 new message", "1 mesej baharu") else s.notification.extras.getCharSequence("android.text")?.toString().orEmpty()
            val inkNow = if (dot) Color(0xFF151515) else Color.White; val round = if (dot) 20.dp else if (skin == Skin.IOS) 24.dp else if (skin == Skin.ONEUI) 26.dp else 20.dp
            Box(Modifier.fillMaxWidth().height(tall).graphicsLayer { val e = fan.value; val t = (e * (1f + place * .1f) - place * .1f).coerceIn(-.04f, 1.06f); val peek = minOf(n - 1, 2) * 11.dp.toPx(); val closed = whole.toPx() - foot.toPx() - tall.toPx() - peek + minOf(place, 3f) * 11.dp.toPx(); val opened = whole.toPx() - foot2.toPx() - (n - place) * (tall + gap).toPx() + gap.toPx()
                    val b = born.value; translationY = closed + (opened - closed) * t + (1f - b) * 130.dp.toPx(); translationX = away.value; val z = ((1f - minOf(place, 3f) * .055f) * (1f - t) + t) * (.9f + .1f * b); scaleX = z; scaleY = z
                    alpha = ((if (place > 2.5f) (t * 2f).coerceIn(0f, 1f) else 1f) * b.coerceIn(0f, 1f) * (1f - (abs(away.value) / size.width).coerceIn(0f, 1f)));
                    // Cards of Nothing OS lie edge to edge
                    if (dot) { val k = 5.dp.toPx() + 15.dp.toPx() * (1f - e.coerceIn(0f, 1f)); val o = 20.dp.toPx(); shape = RoundedCornerShape(if (i == 0) o else k, if (i == 0) o else k, if (i == n - 1) o else k, if (i == n - 1) o else k) } else shape = RoundedCornerShape(round); clip = true; shadowElevation = 5.dp.toPx() }
                .then(when (skin) { Skin.NOTHING -> Modifier.background(Color.White).border(.6.dp, Color(0x22000000)); Skin.ONEUI -> Modifier.background(Color(0xFF232A4C)).border(1.dp, Color(0x1FFFFFFF), RoundedCornerShape(round)); Skin.IOS -> Modifier.background(Color(0xFF565A6B)).drawWithContent { drawContent(); clearRim(round.toPx(), false, .7f) }; else -> Modifier.background(Color(0xFF352318)).border(1.dp, Color(0x55FFD9AE), RoundedCornerShape(round)) })
                .pointerInput(s.key) { detectHorizontalDragGestures(onDragEnd = { scope.launch { if (abs(away.value) > size.width * .32f) { away.animateTo(size.width * 1.1f * sign(away.value), tween(150)); Cleared.clear(listOf(s.key)) } else away.animateTo(0f, spring(.8f, 380f)) } }, onDragCancel = { scope.launch { away.animateTo(0f) } }) { p, d -> if (fan.value > .5f || latest == 1) { p.consume(); scope.launch { away.snapTo(away.value + d) } } } }
                .pointerInput(Unit) { val pace = androidx.compose.ui.input.pointer.util.VelocityTracker(); detectVerticalDragGestures(onDragStart = { pace.resetTracking() }, onDragEnd = { val v = -pace.calculateVelocity().y / 260.dp.toPx(); fanTo(if (fan.value + v * .12f > .5f && latest > 1) 1f else 0f, v) }) { p, d -> p.consume(); pace.addPosition(p.uptimeMillis, p.position); if (latest > 1) scope.launch { fan.snapTo((fan.value - d / 260.dp.toPx()).coerceIn(-.04f, 1.04f)) } } }
                .clickable { if (fan.value < .5f && n > 1) fanTo(1f) else open(s) }.padding(horizontal = 16.dp), Alignment.CenterStart) {
                Row(horizontalArrangement = Arrangement.spacedBy(13.dp), verticalAlignment = Alignment.CenterVertically) { val icon = from.icon; if (icon != null) Image(icon, null, Modifier.size(40.dp).clip(RoundedCornerShape(if (dot || skin == Skin.ONEUI) 20.dp else 11.dp))) else Box(Modifier.size(40.dp).clip(CircleShape).background(inkNow.copy(alpha = .14f)), Alignment.Center) { LineIcon("bell", inkNow, 20.dp) }
                    Column(Modifier.weight(1f)) { Text(title, color = inkNow, fontSize = 15.sp, lineHeight = 19.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis); if (words.isNotEmpty()) Text(words, color = inkNow.copy(alpha = .84f), fontSize = 14.sp, lineHeight = 18.sp, maxLines = if (n == 1) 2 else 1, overflow = TextOverflow.Ellipsis) }
                    if (i == 0 && all.size > 1) Box(Modifier.graphicsLayer { alpha = 1f - (fan.value * 4f).coerceIn(0f, 1f) }.clip(CircleShape).background(if (dot) Color(0xFFD81921) else Color(0x66000000)).padding(horizontal = 9.dp, vertical = 3.dp)) { Text("+${all.size - 1}", color = Color.White, fontSize = 12.sp, lineHeight = 15.sp, fontWeight = FontWeight.SemiBold) } } } } } } }

/** The song that plays, as a card or as the capsule of One UI. */
@Composable
private fun LockSong(s: NowPlaying, skin: Skin, bar: Boolean) { val c = LocalContext.current; val dot = skin == Skin.NOTHING; val round = if (bar) 33.dp else if (skin == Skin.IOS) 28.dp else 24.dp
    Row(Modifier.fillMaxWidth().height(if (bar) 64.dp else 92.dp).then(when { bar -> Modifier.clip(RoundedCornerShape(round)).background(Brush.horizontalGradient(listOf(Color(0xFF24466F), Color(0xFF43464C)))); dot -> Modifier.clip(RoundedCornerShape(round)).background(Color(0xF0101012)).border(1.dp, Color(0x47FFFFFF), RoundedCornerShape(round)); else -> Modifier.crystal(round, Tone.DARK) }).padding(horizontal = if (bar) 11.dp else 15.dp), Arrangement.spacedBy(13.dp), Alignment.CenterVertically) {
        CoverArt(s, Modifier.size(if (bar) 42.dp else 62.dp).clip(RoundedCornerShape(if (bar) 21.dp else 13.dp)), Color.White); Column(Modifier.weight(1f)) { Say(s.title, if (bar) 15 else 16, Color.White, weight = FontWeight.SemiBold); if (s.artist.isNotEmpty() && !bar) Say(s.artist, 13.5f, Color(0xCCFFFFFF)) }
        @Composable fun key(i: String, n: String, big: Boolean, f: () -> Unit) = Box(Modifier.size(44.dp).clip(CircleShape).then(if (big && dot) Modifier.background(Color(0xFFD81921)) else Modifier).clickable { f() }.semantics { contentDescription = n }, Alignment.Center) { LineIcon(i, Color.White, if (big) 25.dp else 22.dp) }
        if (!bar) key("prev", say("Previous", "Sebelumnya"), false) { s.previous() }; key(if (s.playing) "pause" else "play", if (s.playing) say("Pause", "Jeda") else say("Play", "Main"), true) { s.toggle(c) }; if (!bar) key("next", say("Next", "Seterusnya"), false) { s.next() } } }

@Composable
private fun LockParts(parts: List<LockPart>, skin: Skin, song: NowPlaying?, wide: Boolean) { val c = LocalContext.current; val b = rememberCharge(); val level = b.percent ?: 0; val dot = skin == Skin.NOTHING; val w = currentWeather
    val alarm = if (LockPart.ALARM in parts) remember { runCatching { c.getSystemService(android.app.AlarmManager::class.java).nextAlarmClock?.triggerTime }.getOrNull() } else null; val wake = alarm?.let { java.time.Instant.ofEpochMilli(it).atZone(java.time.ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("HH:mm")) } ?: say("None", "Tiada")
    if (dot) Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(13.dp)) { val torch = rememberQuick().torch; val paper = Color(0xFFF3EFF5); val dark = Color(0xFF17171A)
        @Composable fun round(i: String, n: String, on: Boolean, f: () -> Unit) = Box(Modifier.size(62.dp).clip(CircleShape).background(if (on) Color(0xFFD81921) else paper).clickable { f() }.semantics { contentDescription = n }, Alignment.Center) { ModIcon(i, 26.dp, if (on) Color.White else dark) }
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) { round("torch", tr("Torch"), torch.on) { torch.click() }; if (song != null) round("music", if (song.playing) say("Pause", "Jeda") else say("Play", "Main"), song.playing) { song.toggle(c) }; if (LockPart.CLIMATE in parts) round("snow", "Aircond", Climate.state.on) { Climate.power(c) } }
        FlowParts(parts.filter { it != LockPart.CLIMATE }, 12.dp) { p -> @Composable fun pill(i: String, t: String, dots: Boolean = false) = Row(Modifier.height(54.dp).clip(RoundedCornerShape(if (dots) 17.dp else 27.dp)).background(paper).padding(horizontal = 19.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { if (i.isNotEmpty()) LineIcon(i, dark, 19.dp); Text(t, color = dark, fontSize = if (dots) 21.sp else 14.sp, fontFamily = if (dots) rememberFont("Doto", 900) else null, fontWeight = FontWeight.Medium, maxLines = 1) }
            when (p) { LockPart.BATTERY -> pill("battery", "$level%", true); LockPart.WEATHER -> if (w != null) pill("cloud", "${Math.round(w.temperature)}° ${skyName(w.code)}"); LockPart.ALARM -> pill("timer", wake, true); LockPart.DAY -> pill("", rememberTime().format(DateTimeFormatter.ofPattern("d/M")), true); LockPart.BLUETOOTH -> pill("bluetooth", if (rememberQuick().bluetooth.on) say("On", "Hidup") else say("Off", "Mati")); else -> {} } } }
    else if (skin == Skin.IOS) FlowParts(parts, 14.dp) { p -> @Composable fun pane(i: String, t: String, mod: Boolean = false) = Row(Modifier.height(56.dp).crystal(28.dp, Tone.DARK).padding(horizontal = 18.dp), Arrangement.spacedBy(9.dp), Alignment.CenterVertically) { if (mod) ModIcon(i, 22.dp, Color.White) else LineIcon(i, Color.White, 20.dp); Say(t, 15, Color.White) }
        when (p) { LockPart.BATTERY -> Box(Modifier.size(58.dp).semantics { contentDescription = say("Battery $level%", "Bateri $level%") }, Alignment.Center) { Canvas(Modifier.fillMaxSize().padding(4.dp)) { drawArc(Color(0x47FFFFFF), 0f, 360f, false, style = Stroke(5.dp.toPx())); drawArc(Color.White, -90f, 3.6f * level, false, style = Stroke(5.dp.toPx(), cap = StrokeCap.Round)) }; Say("$level", 16, Color.White, weight = FontWeight.SemiBold) }
            LockPart.WEATHER -> if (w != null) pane(skyIcon(w.code, w.day), "${Math.round(w.temperature)}°", true); LockPart.ALARM -> pane("timer", wake); LockPart.DAY -> pane("calendar", rememberTime().format(DateTimeFormatter.ofPattern("d/M"))); LockPart.CLIMATE -> pane(modeIcon(Climate.state.mode), if (Climate.state.on) "${Climate.state.degrees}°" else say("Off", "Tutup"), true); LockPart.BLUETOOTH -> pane("bluetooth", if (rememberQuick().bluetooth.on) say("On", "Hidup") else say("Off", "Mati")); else -> {} } }
    else FlowParts(parts, 12.dp) { p -> @Composable fun box(n: String, content: @Composable ColumnScope.() -> Unit) = Column(Modifier.size(if (wide) 92.dp else 80.dp, 86.dp).then(if (skin == Skin.ONEUI) Modifier.clip(RoundedCornerShape(24.dp)).background(Color(0x73111A38)) else Modifier.crystal(22.dp, Tone.DARK)).semantics(mergeDescendants = true) { contentDescription = n }, Arrangement.Center, Alignment.CenterHorizontally) { content() }
        @Composable fun word(t: String) = Say(t, 14, Color.White, weight = FontWeight.SemiBold)
        when (p) { LockPart.BATTERY -> box(say("Battery", "Bateri")) { Box(Modifier.size(56.dp, 48.dp)) { Canvas(Modifier.fillMaxSize()) { val s = 5.5.dp.toPx(); val r = Size(size.width - s, size.width - s); drawArc(Color(0x3DFFFFFF), 145f, 250f, false, Offset(s / 2, s / 2), r, style = Stroke(s, cap = StrokeCap.Round)); drawArc(if (b.charging == true) Color(0xFF3FE07A) else Color.White, 145f, 2.5f * level, false, Offset(s / 2, s / 2), r, style = Stroke(s, cap = StrokeCap.Round)); drawRoundRect(Color.White, Offset(size.width / 2 - 5.dp.toPx(), 18.dp.toPx()), Size(10.dp.toPx(), 15.dp.toPx()), CornerRadius(2.5.dp.toPx())) } }; word("$level") }
            LockPart.WEATHER -> box(say("Weather", "Cuaca")) { if (w != null) { ModIcon(skyIcon(w.code, w.day), 34.dp, Color.White); word("${Math.round(w.temperature)}°") } else { LineIcon("cloud", Color.White, 28.dp); word("–") } }
            LockPart.ALARM -> box(say("Next alarm", "Penggera seterusnya")) { LineIcon("timer", Color.White, 29.dp); Spacer(Modifier.height(6.dp)); word(wake) }; LockPart.DAY -> box(say("Date", "Tarikh")) { LineIcon("calendar", Color.White, 29.dp); Spacer(Modifier.height(6.dp)); word("${rememberTime().dayOfMonth}") }
            LockPart.BLUETOOTH -> box("Bluetooth") { LineIcon("bluetooth", Color.White, 28.dp); Spacer(Modifier.height(6.dp)); word(if (rememberQuick().bluetooth.on) say("On", "Hidup") else say("Off", "Mati")) }; LockPart.CLIMATE -> box("Aircond") { ModIcon(modeIcon(Climate.state.mode), 30.dp, Color.White); Spacer(Modifier.height(4.dp)); word(if (Climate.state.on) "${Climate.state.degrees}°" else say("Off", "Tutup")) }; else -> {} } } }
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FlowParts(parts: List<LockPart>, gap: Dp, one: @Composable (LockPart) -> Unit) = FlowRow(horizontalArrangement = Arrangement.spacedBy(gap, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(gap)) { parts.forEach { key(it) { one(it) } } }

// ---- The place for the finger ----

private val PRINT = listOf("M12 11v3.5c0 2.5-.6 4.5-1.6 6", "M8.7 12.2a3.3 3.3 0 0 1 6.6 0v2.3c0 2.200-.3 4-.9 5.600", "M5.6 16.8c.3-1.2.4-2.4.4-4.3a6 6 0 0 1 12 0c0 2.3-.1 4-.4 5.5", "M4.300 9.2A8.6 8.6 0 0 1 12 4a8.6 8.6 0 0 1 7.700 5.200", "M8.8 20c.6-1.5.9-3.2.9-5").map { androidx.compose.ui.graphics.vector.PathParser().parsePathString(it).toPath() }
@Composable
private fun BoxWithConstraintsScope.FingerPlace(skin: Skin, at: Dp, free: () -> Boolean, go: () -> Unit) { val scope = rememberCoroutineScope(); val calm = LocalMoves.current.still; val hand = LocalHapticFeedback.current; var since by remember { mutableLongStateOf(0L) }; var left by remember { mutableLongStateOf(0L) }; var sure by remember { mutableStateOf(false) }; var tick by remember { mutableLongStateOf(0L) }; val goNow by rememberUpdatedState(go); val half = if (skin == Skin.ONEUI) 31.dp else 36.dp
    if (since > 0) LaunchedEffect(since) { while (true) { withFrameNanos { tick = it / 1_000_000 }; if (left > 0 && tick - left > 800) { since = 0; left = 0; sure = false; break } } }
    val time = if (since > 0) (tick - since).coerceAtLeast(0) / 1000f else 0f; val gone = if (left > 0) (tick - left).coerceAtLeast(0) / 1000f else 0f
    if (since > 0) Canvas(Modifier.fillMaxSize()) { val a = if (left > 0) (1f - gone / if (sure) .75f else .35f).coerceAtLeast(0f) else minOf(1f, time * 5f); touchLight(skin, Offset(size.width / 2, size.height - at.toPx()), time, a, if (sure) gone * 900f else 0f, calm) }
    Box(Modifier.align(Alignment.BottomCenter).padding(bottom = at - half).size(half * 2).graphicsLayer { val s = if (since > 0 && left == 0L) 1.07f else 1f; scaleX = s; scaleY = s; alpha = if (free()) 1f else 0f }.clip(CircleShape).then(when (skin) { Skin.IOS -> Modifier.crystal(36.dp, Tone.DARK); Skin.NOTHING -> Modifier.border(2.5.dp, Color.White, CircleShape); Skin.ONEUI -> Modifier.background(Color(0x17FFFFFF)); else -> Modifier.background(Color(0xAA2A1D17)).border(1.5.dp, Color(0x80FFD9AE), CircleShape) })
        .pointerInput(Unit) { awaitEachGesture { val d = awaitFirstDown(); if (!free()) return@awaitEachGesture; d.consume(); val t0 = android.os.SystemClock.uptimeMillis(); hand.performHapticFeedback(HapticFeedbackType.LongPress); scope.launch { withFrameNanos { tick = it / 1_000_000 }; since = tick; left = 0; sure = false }
            // The touch asks Android to open its lock; Android itself looks at the finger
            val early = withTimeoutOrNull(380) { waitForUpOrCancellation() }; val held = early == null && android.os.SystemClock.uptimeMillis() - t0 >= 370
            left = maxOf(tick, 1L); if (held) { sure = true; goNow() } } }.semantics { contentDescription = say("Fingerprint", "Cap jari") }, Alignment.Center) {
        Canvas(Modifier.size(half * 1.15f)) { val ink = if (skin == Skin.ORIGINAL) Color(0xFFFFE2BD) else Color.White; scale(size.width / 24f, Offset.Zero) { PRINT.forEach { drawPath(it, ink, style = if (skin == Skin.NOTHING) Stroke(1.9f, cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(.1f, 2.5f))) else Stroke(1.5f, cap = StrokeCap.Round)) } } } } }

private fun DrawScope.touchLight(skin: Skin, m: Offset, t: Float, a: Float, burst: Float, calm: Boolean) { val u = density; if (a <= 0f) return
    if (calm) { drawCircle(Color.White.copy(alpha = a), 42 * u, m, style = Stroke(4 * u)); return }
    when (skin) {
        Skin.IOS -> { for (i in 0..3) { val p = (t * .75f + i / 4f) % 1f; val r = (36 + p * 150 + burst * .6f) * u; drawCircle(Brush.linearGradient(listOf(Color.White, Color(0x22FFFFFF), Color(0xFFFFE1C4), Color(0xCCFFFFFF)), m - Offset(r, r), m + Offset(r, r)), r, m, a * (1 - p) * .75f, Stroke((9 * (1 - p) + 1) * u)) }; drawCircle(Brush.radialGradient(listOf(Color(0xD0FFFFFF), Color(0x55FFFFFF), Color.Transparent), m, 86 * u), 86 * u, m, a * .8f) }
        Skin.NOTHING -> { val s = 13f; val reach = minOf(170f, 40 + t * 260) + burst; for (y in -20..20) for (x in -15..15) { val d = hypot(x * s, y * s); if (d > reach || d < 34) continue; val k = .5f + .5f * sin(d / 15 - t * 11); val f = 1 - d / (reach + 1); drawCircle((if (reach - d < 17 && t < .75f || burst > 0 && reach - d < 60) Color(0xFFE5262E) else Color.White).copy(alpha = a * minOf(1f, f * 2.6f)), (.7f + 4.2f * k * minOf(1f, f * 2.2f)) * u, m + Offset(x * s * u, y * s * u)) } }
        Skin.ONEUI -> { val r = (130 + burst * .5f) * u; drawCircle(Brush.radialGradient(listOf(Color(0xCCCFE0FF), Color(0x667FA4FF), Color(0x007FA4FF)), m, r), r, m, a); for (i in 0 until 34) { val an = i * 2.399f + t * .5f; val p = (t * 1.15f + i * .137f) % 1f; val q = if (burst > 0) 40 + burst * (.4f + i % 5 * .16f) else 150 * (1 - p) + 34; drawCircle((if (i % 4 != 0) Color.White else Color(0xFFA9C4FF)).copy(alpha = (a * (if (burst > 0) 1f else sin(p * PI.toFloat())) * .95f).coerceIn(0f, 1f)), (1.3f + i % 3 * .9f) * u, m + Offset(cos(an) * q * u, sin(an) * q * u)) }
            drawArc(Color.White.copy(alpha = a), -90f + t * 172, minOf(360f, t * 515), false, m - Offset(40 * u, 40 * u), Size(80 * u, 80 * u), style = Stroke(3.5f * u, cap = StrokeCap.Round)) }
        Skin.ORIGINAL -> { for (i in 0 until 9) { val an = i * .698f + t * .35f; val w = .09f + .05f * sin(t * 3 + i); val l = (minOf(330f, 60 + t * 620) + burst) * u; val p = Path().apply { moveTo(m.x, m.y); lineTo(m.x + cos(an - w) * l, m.y + sin(an - w) * l); lineTo(m.x + cos(an + w) * l, m.y + sin(an + w) * l); close() }; drawPath(p, Brush.radialGradient(listOf(Color(0xB0FFCF8C), Color(0x00FFB25A)), m, l), a * (.45f + .3f * sin(t * 4 + i * 2)), blendMode = BlendMode.Plus) }
            val c = Color(0xFFFFE3BB).copy(alpha = a); for (i in 0 until 8) { val an = i * .785f + t * .6f; val o = 26 + minOf(14f, t * 40); drawLine(c, m + Offset(cos(an) * o * u, sin(an) * o * u), m + Offset(cos(an + 1.2f) * 47 * u, sin(an + 1.2f) * 47 * u), 2.5f * u) }; drawCircle(c, 47 * u, m, style = Stroke(2.5f * u)) } } }

// ---- A face is looked for ----

/** Whether the tablet or phone itself can know a face, as far as Android tells. */
fun knowsFace(c: Context) = c.packageManager.hasSystemFeature("android.hardware.biometrics.face") || c.packageManager.hasSystemFeature("com.huawei.hardware.face") || c.packageManager.hasSystemFeature("android.hardware.face")

/**
 * The Live Island while the tablet looks for a face. The launcher never sees the camera: it asks Android whether the lock is still shut, shows the tick when Android opened
 * it, and simply closes after a few seconds when it did not. [demo] plays it once for the settings.
 */
@Composable
fun BoxScope.FaceIsland(turn: Int, demo: Boolean = false) { val c = LocalContext.current; val skin = CinematicThemeEngine.now; val guard = remember { c.getSystemService(KeyguardManager::class.java) }; var time by remember { mutableFloatStateOf(-1f) }; var found by remember { mutableFloatStateOf(-1f) }; val size = remember { Animatable(0f) }; val calm = LocalMoves.current.still
    LaunchedEffect(turn) { if (turn == 0) return@LaunchedEffect; found = -1f; if (!demo && !guard.isDeviceLocked) return@LaunchedEffect; val t0 = withFrameNanos { it }; var asked = 0f; time = 0f; launch { if (calm) size.snapTo(1f) else size.animateTo(1f, lockSpring(skin)) }
        while (true) { withFrameNanos { time = (it - t0) / 1e9f }; if (found < 0 && time - asked > .15f) { asked = time; if (if (demo) time > 1.7f else !guard.isDeviceLocked) { found = maxOf(time, .7f); SoundEngine.play(Fx.SUCCESS) } }
            if (found >= 0 && time > found + 1.05f || found < 0 && time > 3.6f) break }
        launch { while (size.value > .01f) withFrameNanos { time = (it - t0) / 1e9f } }; if (calm) size.snapTo(0f) else size.animateTo(0f, lockSpring(skin)); time = -1f }
    if (time < 0f) return; val o = size.value.coerceAtLeast(0f); val wide = (92 + 72 * o).dp; val high = (26 + 138 * o).dp; val round = if (skin == Skin.NOTHING) 30.dp else 46.dp
    Box(Modifier.align(Alignment.TopCenter).padding(top = 8.dp).size(wide, high).graphicsLayer { alpha = (o * 5f).coerceIn(0f, 1f) }.shadow(14.dp, RoundedCornerShape(minOf(high / 2, round))).clip(RoundedCornerShape(minOf(high / 2, round))).background(Color.Black).then(if (skin == Skin.NOTHING || skin == Skin.ORIGINAL) Modifier.border(1.2.dp, if (skin == Skin.NOTHING) Color(0x55FFFFFF) else Color(0x66FFD9AE), RoundedCornerShape(minOf(high / 2, round))) else Modifier).semantics { contentDescription = if (found >= 0) say("Unlocked", "Kunci dibuka") else say("Looking for a face", "Mencari muka") }, Alignment.Center) {
        Canvas(Modifier.requiredSize(164.dp)) { faceArt(skin, time, if (found < 0) 0f else ease((time - found) / .35f), ((o - .45f) * 2.2f).coerceIn(0f, 1f)) } } }

private fun ease(x: Float): Float { val v = x.coerceIn(0f, 1f); return v * v * (3 - 2 * v) }
/** Forty-four points: a ring, the outline of a head, a tick. */
private val POINTS = List(44) { i -> val a = i / 44f * 2 * PI.toFloat() - PI.toFloat() / 2; val c = cos(a); val n = sin(a); val u = i / 43f; Triple(Offset(c * 38, n * 38), Offset(c * (31 - if (n > 0) n * 6 else 0f), n * (if (n < 0) 38 else 43) - 1), if (u < .36f) Offset(-25 + 18 * u / .36f, 2 + 19 * u / .36f) else ((u - .36f) / .64f).let { Offset(-7 + 35 * it, 21 - 42 * it) }) }
private fun DrawScope.faceArt(skin: Skin, t: Float, end: Float, al: Float) { val u = density; val m = center; val inn = ease((t - .25f) / .5f); val blink = (1 - abs(t % 1.3f - 1.05f) * 14).coerceAtLeast(0f)
    if (skin == Skin.NOTHING) { val n = 13; val st = 8.6f; val row = (t * 1.25f % 1f) * n
        for (y in 0 until n) for (x in 0 until n) { val a = x - 6f; val b = y - 6f; val r = hypot(a, b * .92f)
            val e = if (end > .5f) (abs((a + 3) - (b - 1)) < .6f && a >= -5 && a <= -1.4f || abs((a + 1.5f) + (b - 2.5f)) < .6f && a >= -2 && a <= 5) else r > 5.1f && r < 6.3f || abs(abs(a) - 2) < .6f && (if (blink > .4f) b == -1f else b <= -1 && b >= -2) || b == 3f && abs(a) <= 1.5f || b == 2f && abs(abs(a) - 2.5f) < .6f
            val near = end < .5f && abs(y - row) < .8f; val on = ((t - .2f) * 3 - (x + y) * .05f).coerceIn(0f, 1f); drawCircle((if (near) Color(0xFFE5262E) else Color.White).copy(alpha = al * on * if (e) 1f else if (near) .55f else .17f), (if (e) 2.9f else 1.7f) * u, m + Offset(a * st * u, b * st * u)) }; return }
    val c1 = when (skin) { Skin.ONEUI -> Color(0xFF8FB4FF); Skin.ORIGINAL -> Color(0xFFFFC98A); else -> Color.White }; val off = 1 - end; val rot = (1 - inn) * t * 2.5f; val sw = sin(t * 3.2f)
    if (off > 0) when (skin) {
        Skin.ORIGINAL -> { val op = 20 + 36 * ease((t - .1f) / .7f) + sw * 1.5f; val c = c1.copy(alpha = al * off * .9f); for (i in 0 until 9) { val a = i * 2 * PI.toFloat() / 9 + t * .5f; drawLine(c, m + Offset(cos(a) * op * u, sin(a) * op * u), m + Offset(cos(a + .95f) * 66 * u, sin(a + .95f) * 66 * u), 1.6f * u) }; drawCircle(c, 66 * u, m, style = Stroke(1.6f * u)) }
        Skin.IOS -> for (i in 0..2) { val p = (t * .7f + i / 3f) % 1f; drawOval(Color.White.copy(alpha = al * off * (1 - p) * .5f), m - Offset((40 + p * 30) * u, (46 + p * 24) * u), Size((40 + p * 30) * 2 * u, (46 + p * 24) * 2 * u), style = Stroke((2.5f * (1 - p) + .5f) * u)) }
        else -> { val y = sw * 44; clipPath(Path().apply { addOval(Rect(m.x - 38 * u, m.y - 47 * u, m.x + 38 * u, m.y + 47 * u)) }) { drawRect(Brush.verticalGradient(listOf(Color(0x005B8CFF), Color(0xAA5B8CFF)), m.y + (y - 26) * u, m.y + (y + 6) * u), Offset(m.x - 60 * u, m.y + (y - 26) * u), Size(120 * u, 32 * u), al * off * inn); drawRect(Color(0xFFCFE0FF).copy(alpha = al * off * inn), Offset(m.x - 60 * u, m.y + (y + 5) * u), Size(120 * u, 2 * u)) }
            for (i in 0..2) drawArc(Color(0xFF5B8CFF).copy(alpha = al * off), (t * 137.5f + i * 120) % 360, 66f, false, m - Offset(64 * u, 64 * u), Size(128 * u, 128 * u), style = Stroke(3 * u, cap = StrokeCap.Round)) } }
    val co = cos(rot); val si = sin(rot); val dot = lerp(c1, Color(0xFF37D67A), end).copy(alpha = al); POINTS.forEachIndexed { i, (ring, head, tick) -> val q = ease(inn * 1.5f - (i % 11) * .045f); val spun = Offset(ring.x * co - ring.y * si, ring.x * si + ring.y * co); val p = lerp(lerp(spun, head, q), tick, end); val a = i / 44f * 2 * PI.toFloat() - PI.toFloat() / 2; val w = if (end < .5f) 1 + .7f * cos(a * 2 - t * 5).coerceAtLeast(0f) else 1.2f; drawCircle(dot, (2 * w + end * 1.1f) * u, m + p * u) }
    val f = c1.copy(alpha = al * inn * off); val look = sin(t * 2.1f) * 3; for (x in listOf(-12f, 12f)) { val h = maxOf(.8f, 5.5f * (1 - blink)); drawOval(f, m + Offset((x + look - 3.5f) * u, (-7 - h) * u), Size(7 * u, 2 * h * u)) }; drawArc(f, 26f, 128f, false, m + Offset((look * .6f - 11) * u, -5 * u), Size(22 * u, 22 * u), style = Stroke(3 * u, cap = StrokeCap.Round)) }

/** Where the reader of the phone lies, and whether the island looks for a face. */
@Composable
fun LockWays(cfg: LockConfig, save: (LockConfig) -> Unit) { val c = LocalContext.current; val phone = LocalConfiguration.current.smallestScreenWidthDp < 600; val on = fingerOn(cfg)
    if (phone) { PanelChoice(say("Fingerprint", "Cap jari"), listOf(say("Under the glass", "Bawah skrin"), say("Elsewhere or none", "Tepi, belakang atau tiada")), if (on) 0 else 1) { save(cfg.copy(finger = if (it == 0) 1 else 0)) }
        if (on) { SetSlider(say("Height of the reader", "Ketinggian sensor"), cfg.fingerAt, 8..38) { save(cfg.copy(fingerAt = it)) }; Say(say("Android tells no app where the reader lies. Move the circle until it is above it.", "Android tak beritahu app di mana sensor. Gerakkan bulatan sampai tepat di atasnya."), 13, tintOf(Tone.FOLLOW).soft, lines = 3) } }
    PanelChoice(say("Island while a face is looked for", "Live Island semasa kenal muka"), listOf(say("Never", "Mati"), say("If the device knows faces", "Jika peranti ada kenal muka"), say("Always", "Sentiasa")), cfg.face) { save(cfg.copy(face = it)) } }
