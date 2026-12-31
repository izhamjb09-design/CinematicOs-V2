package com.cinematic.os

import android.Manifest
import android.app.Activity
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.SystemClock
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** Zane, the assistant. He sleeps until the button, two fingers or his name call him; nothing of him runs meanwhile. */
object Zane {
    var awake by mutableStateOf(false); private set
    var you by mutableStateOf(""); var said by mutableStateOf("")
    var hears by mutableStateOf(false)
    /** The last order was for the aircond, so what its service reports is shown. */
    var air by mutableStateOf(false)
    var turn by mutableIntStateOf(0)
    var carry = ""; var sure: Errand? = null
    /** A scene that was just put on, for what the person asked to follow on it. */
    var due by mutableStateOf<String?>(null)
    /** Spoken together with his name. */
    var first by mutableStateOf("")
    fun wake(words: String = "") { first = words; you = ""; said = "Ya, nak apa?"; air = false; carry = ""; sure = null; awake = true; turn++ }
    fun sleep(quiet: Boolean = true) { awake = false; if (quiet) ZaneMouth.hush(); hears = false; carry = ""; sure = null; first = "" }
}

/** What he may do in the launcher. Everything here is something the person can also press. */
class ZaneHands(val c: Activity, val apps: List<App>, val mind: ZaneMind, val keep: ((ZaneMind) -> ZaneMind) -> Unit, val open: (App) -> Unit, val theme: (Skin) -> Unit, val tab: (String) -> Unit, val home: (String) -> Unit, val panel: (String) -> Unit, val work: (String) -> String?, val note: (String) -> Unit, val notes: () -> List<String>) {
    private val audio get() = c.getSystemService(AudioManager::class.java)
    private fun ask(action: String) = runCatching { c.startActivity(Intent(action, if (action == Settings.ACTION_MANAGE_WRITE_SETTINGS) android.net.Uri.parse("package:" + c.packageName) else null)) }

    /** Does all of [deeds] and says what really happened. */
    fun run(deeds: List<Errand>): String = deeds.map(::one).filter { it.isNotEmpty() }.joinToString(". ")
    private fun air(d: Errand): String { Zane.air = true; val s = Climate.state; if (s.lock) return "Kunci kanak-kanak aircond hidup, jadi aku tak ubah"
        if (d.on == false) { if (!s.on) return "Aircond memang dah tutup"; Climate.change(c, s.power()); return "Aircond ditutup" + sent() }
        if (d.on == true && s.on) return "Aircond memang dah hidup, ${s.degrees}°"
        if (!s.on && (d.by != 0 || d.to.startsWith("fan") || d.to.startsWith("mode"))) { Zane.sure = d.copy(on = true); return "Aircond tengah tutup. Nak hidupkan?" }
        if (d.n != null && (d.n < s.low || d.n > s.high)) return "Aircond ini ${s.low}° hingga ${s.high}° sahaja"
        if (!s.on && s.ask && Zane.sure == null) { Zane.sure = d.copy(on = true); return "Betul nak hidupkan aircond?" }
        var to = if (s.on) s else s.power(); if (d.n != null) to = to.warmth(d.n.roundToInt()); if (d.by != 0) to = to.warmth(to.degrees + d.by)
        val part = d.to.substringAfter(':'); if (d.to.startsWith("mode")) { val m = AcMode.entries.first { it.name == part }; if (ClimateLink.device?.let { m in it.modes } == false) return "Aircond ini tiada mod ${modeName(m)}"; to = to.mode(m) }
        if (d.to.startsWith("fan")) { val all = ClimateLink.device?.fans; val f = AcFan.entries.first { it.name == part }.let { w -> if (all == null || w in all) w else return "Aircond ini tiada kelajuan ${w.label}" }; to.bar(AcPart.FAN)?.let { return why(AcPart.FAN, it) }; to = to.fan(f) }
        if (to == s) return if (d.by != 0) "Dah sampai had, ${s.degrees}°" else "Memang dah macam tu"; Climate.change(c, to)
        return when { d.to.startsWith("mode") -> "Aircond mod ${modeName(to.mode)}"; d.to.startsWith("fan") -> "Kipas aircond ${to.fan.label}"; d.n != null || d.by != 0 -> "Aircond ${to.degrees}°"; else -> "Aircond dihidupkan, ${to.degrees}°" } + sent() }
    /** Only the service of the aircond can say that it arrived; that shows in the line below. */
    private fun sent() = if (ClimateLink.linked) "" else ", di skrin sahaja. Aircond sebenar belum disambung"
    private fun one(d: Errand): String = when (d.what) {
        ZaneDo.AIR -> air(d)
        ZaneDo.ASK_AIR -> { Zane.air = true; val s = Climate.state; (if (s.on) "Aircond ${s.degrees}°, mod ${modeName(s.mode)}" else "Aircond tutup") + (if (s.roomNow != AcState.NONE) ". Bilik ${s.roomNow}°" else "") + if (ClimateLink.linked) "" else ". Ini tetapan di skrin, aircond sebenar belum disambung" }
        ZaneDo.TIMER -> { val ms = ((d.n ?: 0.0) * 1000).toLong(); if (ms <= 0) { if (ToolClock.timerEnd > 0) { ToolClock.timerEnd = 0; d.tell } else "Tiada pemasa sedang jalan" } else { ToolClock.timerLeft = ms; ToolClock.timerEnd = SystemClock.elapsedRealtime() + ms; d.tell } }
        ZaneDo.THEME -> { val s = Skin.of(d.to); theme(s); "Tema ${s.title}" }
        ZaneDo.SCENE -> { val s = Ambience.of(d.to); if (SceneDoor.now != s) SceneDoor.go(s); "Suasana ${ZaneWords.sceneNames[d.to]}" }
        ZaneDo.SILENT -> { if (!c.getSystemService(NotificationManager::class.java).isNotificationPolicyAccessGranted) { ask(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS); "Android perlu izin dulu. Benarkan CinematicOS, kemudian cuba lagi" }
            else { val want = if (d.on != false) AudioManager.RINGER_MODE_SILENT else AudioManager.RINGER_MODE_NORMAL; runCatching { audio.ringerMode = want }; if (audio.ringerMode == want) (if (d.on != false) "Mod senyap hidup" else "Mod senyap ditutup") else "Tablet tak benarkan tukar mod senyap" } }
        ZaneDo.SOUND -> { val a = audio; val top = a.getStreamMaxVolume(AudioManager.STREAM_MUSIC); if (a.isVolumeFixed) "Output ini kelantangannya tetap" else { val was = a.getStreamVolume(AudioManager.STREAM_MUSIC); val step = (top * kotlin.math.abs(d.by) / 100f).roundToInt().coerceAtLeast(1)
            val to = (d.n?.let { (top * it / 100).roundToInt() } ?: (was + if (d.by > 0) step else -step)).coerceIn(0, top); runCatching { if (to > 0 && a.isStreamMute(AudioManager.STREAM_MUSIC)) a.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_UNMUTE, 0); a.setStreamVolume(AudioManager.STREAM_MUSIC, to, 0) }
            "Suara media ${a.getStreamVolume(AudioManager.STREAM_MUSIC) * 100 / top.coerceAtLeast(1)}%" } }
        ZaneDo.LIGHT -> { val r = c.contentResolver; val whole = Settings.System.canWrite(c); val own = c.window.attributes.screenBrightness; val was = if (!whole && own >= 0) own else Settings.System.getInt(r, Settings.System.SCREEN_BRIGHTNESS, 128) / 255f; val to = (d.n?.let { it.toFloat() / 100 } ?: (was + d.by / 100f)).coerceIn(.02f, 1f)
            if (whole) { runCatching { Settings.System.putInt(r, Settings.System.SCREEN_BRIGHTNESS_MODE, 0); Settings.System.putInt(r, Settings.System.SCREEN_BRIGHTNESS, (to * 255).roundToInt().coerceAtLeast(1)) }; "Kecerahan ${(to * 100).roundToInt()}%" } else { c.window.attributes = c.window.attributes.apply { screenBrightness = to }; "Kecerahan ${(to * 100).roundToInt()}%, dalam CinematicOS sahaja" } }
        ZaneDo.SONG -> { val p = musicSessions(c)?.firstOrNull(); if (p == null) "Tiada lagu sedang terbuka" else { when (d.to) { "next" -> p.transportControls.skipToNext(); "prev" -> p.transportControls.skipToPrevious(); "pause" -> MusicWake.pause(p); else -> MusicWake.play(c, p, null) }; d.tell } }
        ZaneDo.ASK_BATTERY -> battery(c).let { b -> if (b.percent == null) "Tablet tak beritahu bateri" else "Bateri ${b.percent}%" + if (b.charging == true) ", sedang mengecas" else "" }
        ZaneDo.ASK_TIME -> java.time.LocalTime.now().let { "Pukul %d:%02d %s".format(java.util.Locale.ROOT, if (it.hour % 12 == 0) 12 else it.hour % 12, it.minute, if (it.hour < 12) "pagi" else if (it.hour < 14) "tengah hari" else if (it.hour < 19) "petang" else "malam") }
        ZaneDo.ASK_DATE -> java.time.LocalDate.now().let { listOf("Isnin", "Selasa", "Rabu", "Khamis", "Jumaat", "Sabtu", "Ahad")[it.dayOfWeek.value - 1] + ", ${it.dayOfMonth} " + listOf("Januari", "Februari", "Mac", "April", "Mei", "Jun", "Julai", "Ogos", "September", "Oktober", "November", "Disember")[it.monthValue - 1] + " ${it.year}" }
        ZaneDo.ASK_SPACE -> internalSpace(c).let { "Kosong ${formatBytes(it.free)} daripada ${formatBytes(it.total)}" }
        ZaneDo.APP -> apps.find { it.name == d.to }?.let { open(it); "Membuka ${it.name}" } ?: "App tu tak dijumpai dalam tablet"
        ZaneDo.NOTE -> { note(d.to); d.tell }
        ZaneDo.NOTES -> notes().takeLast(3).reversed().let { if (it.isEmpty()) "Belum ada nota" else it.joinToString("\n") { n -> "• $n" } }
        ZaneDo.HOME -> { home(d.to); d.tell }
        ZaneDo.TAB -> { tab(d.to); "Tab " + (mapOf("Home" to "Utama", "Movies" to "Filem", "Music" to "Muzik", "Gaming" to "Permainan", "Apps" to "Aplikasi")[d.to] ?: d.to) }
        ZaneDo.PANEL -> { panel(d.to); d.tell }
        ZaneDo.WORK -> work(d.to)?.let { "Ruang kerja $it" } ?: "Tiada ruang kerja bernama “${d.to}”"
        ZaneDo.TEACH -> { val (a, b) = d.to.split("\t"); keep { it.teach(a, b) }; d.tell }
        ZaneDo.ROUTINE -> { val (a, b) = d.to.split("\t"); keep { it.copy(routines = it.routines + (a to b)) }; d.tell }
        ZaneDo.FORGET -> { val (k, a) = d.to.split("\t"); keep { if (k == "w") it.copy(words = it.words - a) else it.copy(routines = it.routines - a) }; d.tell }
        ZaneDo.ASK -> { Zane.carry = d.carry; d.tell }
        ZaneDo.HELP -> "Aircond, pemasa, app, lagu, suara, kecerahan, tema, suasana, nota, kiraan, bateri dan storan. Boleh ajar aku perkataan baru juga"
        ZaneDo.TELL, ZaneDo.SLEEP -> d.tell
        ZaneDo.YES, ZaneDo.NO -> "Ya, nak apa?"
        ZaneDo.LOST -> "Aku tak faham ayat ni. Aku cuma tahu arahan tablet, bukan soalan umum. Cuba cara lain, atau ajar aku"
    }
    /** One sentence from the person. True: he may go back to sleep soon, because something else is on the screen now. */
    fun hear(text: String): Boolean { val waits = Zane.sure; Zane.you = text.trim(); Zane.air = false; val deeds = ZaneWords.hear(text, apps.map { it.name }, mind, Zane.carry); Zane.carry = ""
        val one = deeds.first().what; if (waits != null && one == ZaneDo.YES) { Zane.said = run(listOf(waits)); Zane.sure = null } else { Zane.sure = null; Zane.said = if (waits != null && one == ZaneDo.NO) "Ok, tak jadi" else run(deeds) }
        Zane.turn++; return deeds.any { it.what in setOf(ZaneDo.APP, ZaneDo.PANEL, ZaneDo.HOME, ZaneDo.TAB, ZaneDo.SLEEP, ZaneDo.WORK) } && Zane.said.let { !it.startsWith("App tu") && !it.startsWith("Tiada ruang") } }
}

/** Two fingers that lie still on the screen for half a second call him. It only watches; a pinch or a swipe goes on as always. */
fun Modifier.callsZane(on: Boolean): Modifier = composed { if (!on) return@composed this; val view = LocalView.current
    pointerInput(Unit) { awaitEachGesture { awaitFirstDown(false, PointerEventPass.Initial); var since = 0L; var from = emptyMap<androidx.compose.ui.input.pointer.PointerId, Offset>()
        while (true) { val e = withTimeoutOrNull(60) { awaitPointerEvent(PointerEventPass.Initial) }; val now = SystemClock.uptimeMillis()
            if (e != null) { val down = e.changes.filter { it.pressed }; if (down.isEmpty() || down.size > 2) break; if (down.size < 2) { if (since > 0) break; continue }; if (since == 0L) { since = now; from = down.associate { it.id to it.position } } else if (down.any { p -> (p.position - (from[p.id] ?: p.position)).getDistance() > 14.dp.toPx() }) break }
            if (since > 0 && now - since > 500) { view.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS); Zane.wake(); break } } } } }

/** His sign: a quiet disc while he sleeps, light that goes round while he is awake. One UI has a plain ring, Nothing OS dots. */
@Composable
fun ZaneFace(size: Dp, awake: Boolean, busy: Boolean, modifier: Modifier = Modifier) { val skin = CinematicThemeEngine.now; val main = MaterialTheme.colorScheme.primary; val other = MaterialTheme.colorScheme.tertiary; val rest = tintOf(Tone.FOLLOW).ink
    val spin = rememberSlowLoop(if (busy) 1400 else 4200, awake && !LocalMoves.current.still && LocalPerf.current.moving)
    Canvas(modifier.size(size)) { val at = (spin?.value ?: .12f) * 360f; val r = this.size.minDimension / 2
        if (skin == Skin.NOTHING) repeat(12) { i -> val a = Math.toRadians(i * 30.0 - 90); val lit = awake && i == (at / 30).toInt() % 12; drawCircle(if (lit) Color(0xFFD81921) else if (awake) Color.White else rest.copy(alpha = .75f), r * .13f, center + Offset((r * .8f * Math.cos(a)).toFloat(), (r * .8f * Math.sin(a)).toFloat())) }
        else if (!awake) { drawCircle(rest.copy(alpha = .9f), r * .42f); drawCircle(rest.copy(alpha = .5f), r * .82f, style = Stroke(r * .13f)) }
        else rotate(at) { if (skin == Skin.ONEUI) { drawCircle(main.copy(alpha = .3f), r * .8f, style = Stroke(r * .24f)); drawArc(main, 0f, 230f, false, Offset(center.x - r * .8f, center.y - r * .8f), androidx.compose.ui.geometry.Size(r * 1.6f, r * 1.6f), style = Stroke(r * .24f, cap = androidx.compose.ui.graphics.StrokeCap.Round)) }
            else { drawCircle(Brush.sweepGradient(listOf(main, other, Color.White, main), center), r * .72f); drawCircle(Color.White.copy(alpha = .28f), r * .93f, style = Stroke(r * .06f)) } } } }

/** The small button on the bedroom's page, between Air Flow and Fan Speed. */
@Composable
fun ZaneButton(t: Tint, modifier: Modifier = Modifier) = Box(modifier.size(58.dp).frost(t, 29.dp).clickable { Zane.wake() }.semantics { contentDescription = say("Call Zane", "Panggil Zane"); role = Role.Button }, Alignment.Center) { ZaneFace(28.dp, false, false) }

private val EXAMPLES = listOf("aircond 23", "panah sangat", "nok tengok filem", "pemasa 10 minit", "tutup lagu", "bateri berapa", "suara 40", "tema One UI", "catat beli susu", "25 x 4", "apa boleh buat")

/** Lies over the launcher while he is awake and is not there at all while he sleeps. */
@Composable
fun ZaneLayer(h: ZaneHands) { val c = LocalContext.current; val hands by rememberUpdatedState(h); var text by remember { mutableStateOf("") }; val focus = remember { FocusRequester() }; var asks by remember { mutableStateOf(false) }; var leaving by remember { mutableIntStateOf(0) }
    fun give(s: String) { if (s.isBlank()) return; text = ""; Zane.hears = false; if (hands.hear(s)) leaving++ }
    val ear = remember { arrayOfNulls<ZaneEar>(1) }
    fun listen() { ZaneMouth.hush(); Zane.you = ""; Zane.said = "Sekejap…"; Zane.hears = true; ear[0]?.start() }
    val scope = rememberCoroutineScope(); SideEffect { ZaneMouth.bold = h.mind.bold }
    /** He speaks first and listens only when he is done, so that he never hears himself. */
    fun speak(then: () -> Unit = {}) { val text = Zane.said; scope.launch { ZaneMouth.say(c, hands.mind.voice, text); then() } }
    // What is heard may begin with his name. When he asked something back, he listens for the answer
    remember { ear[0] = ZaneEar(c, { Zane.you = it }, { Zane.said = "Aku dengar…" }) { s, e -> Zane.hears = false; if (!s.isNullOrBlank()) { give(ZaneWords.summoned(s, hands.apps.map { it.name }, hands.mind)?.ifEmpty { null } ?: s); if (Zane.awake && (Zane.sure != null || Zane.carry.isNotEmpty())) { val asked = Zane.said; val at = Zane.turn; speak { if (Zane.awake && Zane.turn == at) { listen(); Zane.said = asked } } } else speak() }
        else { Zane.said = when (e) { 7 -> "Aku tak dengar apa-apa. Tekan mikrofon untuk cuba lagi"; 3 -> "Mikrofon tak dapat dihidupkan. Mungkin app lain sedang guna. Taip pun boleh"; else -> "Pengecam suara tak dapat dimulakan. Taip pun boleh" }; Zane.turn++ } }; 0 }
    val permit = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> if (ok) listen() else { Zane.said = "Tanpa izin mikrofon, taip sahaja arahan"; Zane.turn++ } }
    fun mic() { if (Zane.hears) { ear[0]?.stop(); Zane.hears = false; Zane.said = "Ya, nak apa?"; Zane.turn++ } else if (!Voice.there(c)) { Zane.said = "Pengecam suara tiada dalam binaan ini. Taip sahaja arahan"; Zane.turn++; runCatching { focus.requestFocus() } } else if (!hands.mind.ear) asks = true else if (!Voice.may(c)) permit.launch(Manifest.permission.RECORD_AUDIO) else listen() }
    LaunchedEffect(Zane.awake) { if (Zane.awake) { text = ""; asks = false; val f = Zane.first; Zane.first = ""; if (f.isNotEmpty()) { give(f); speak() } else { val hears = hands.mind.ear && Voice.there(c) && Voice.may(c); if (!ZaneMouth.own(c, hands.mind.greet)) ZaneMouth.say(c, hands.mind.voice, if (hears) "Ya?" else Zane.said); if (Zane.awake && hears && Zane.you.isEmpty()) listen() } } else ear[0]?.stop() }
    DisposableEffect(Unit) { onDispose { ear[0]?.stop() } }
    // Leaves when something else came up, or when nobody says anything for a while
    LaunchedEffect(leaving) { if (leaving > 0) { delay(600); Zane.sleep(false) } }
    LaunchedEffect(Zane.turn, Zane.hears, text, asks, Zane.awake, ZaneMouth.speaks) { if (Zane.awake && !Zane.hears && !ZaneMouth.speaks && text.isEmpty() && !asks) { delay(if (Zane.sure != null || Zane.carry.isNotEmpty()) 20_000L else 12_000L); Zane.sleep() } }
    // The screen was left: the microphone must not stay on
    val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current; DisposableEffect(owner) { val o = androidx.lifecycle.LifecycleEventObserver { _, e -> if (e == androidx.lifecycle.Lifecycle.Event.ON_STOP) { ear[0]?.stop(); Zane.sleep(ZaneMouth.long) } }; owner.lifecycle.addObserver(o); onDispose { owner.lifecycle.removeObserver(o) } }
    LaunchedEffect(Zane.due) { val s = Zane.due ?: return@LaunchedEffect; Zane.due = null; val then = hands.mind.routines[s] ?: return@LaunchedEffect; delay(700); val told = hands.run(ZaneWords.hear(then, hands.apps.map { it.name }, hands.mind)); Zane.sure = null; Zane.carry = ""; if (Zane.awake) Zane.said += ". $told" else android.widget.Toast.makeText(c, "Zane: $told", android.widget.Toast.LENGTH_LONG).show() }
    if (h.mind.call && h.mind.ear) CallKeeper(h)
    SoundOn(Zane.awake, Fx.FOLDER_OPEN, Fx.FOLDER_CLOSE)
    BackHandler(Zane.awake) { Zane.sleep() }
    AnimatedVisibility(Zane.awake, enter = fadeIn(tween(220)), exit = fadeOut(tween(200))) { val white = Color.White; val t = tintOf(Tone.FOLLOW)
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0x8C06070C), Color(0xE006070C)))).clickable(remember { MutableInteractionSource() }, null, onClickLabel = say("Let Zane sleep", "Tidurkan Zane")) { Zane.sleep() }.imePadding()) {
            AnimatedVisibility(Zane.hears, Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 22.dp), enter = fadeIn(), exit = fadeOut()) { Row(Modifier.clip(CircleShape).background(Color(0xCC14161C)).padding(horizontal = 16.dp, vertical = 9.dp), Arrangement.spacedBy(9.dp), Alignment.CenterVertically) { Box(Modifier.size(9.dp).clip(CircleShape).background(Color(0xFFFF8A4C))); Say(say("Microphone on", "Mikrofon hidup"), 14, white) } }
            Column(Modifier.align(Alignment.BottomCenter).padding(horizontal = 20.dp).padding(bottom = 22.dp).widthIn(max = 720.dp).fillMaxWidth().clickable(remember { MutableInteractionSource() }, null) {}.animateEnterExit(enter = slideInVertically(spring(.85f, 380f)) { it / 5 }, exit = slideOutVertically(tween(200)) { it / 6 }), Arrangement.spacedBy(14.dp), Alignment.CenterHorizontally) {
                Column(Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }, Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally) {
                    if (Zane.you.isNotEmpty()) Say("“${Zane.you}”", 17, white.copy(alpha = .75f), lines = 2, align = TextAlign.Center)
                    Say(if (asks) "Guna suara?" else Zane.said, if (Zane.said.length > 70 && !asks) 20 else 30, white, weight = FontWeight.SemiBold, lines = 5, align = TextAlign.Center)
                    if (asks) Say("Suara awak ditukar jadi teks dalam tablet ini sahaja. Tiada apa dihantar ke internet, tiada rakaman disimpan. Untuk bangun bila nama dipanggil, mikrofon kekal hidup selagi CinematicOS di depan, dan guna sedikit bateri.", 15, white.copy(alpha = .85f), lines = 5, align = TextAlign.Center)
                    if (ZaneMouth.why.isNotEmpty() && !asks && !Zane.hears) Say(ZaneMouth.why, 14, Color(0xFFFFC08A), lines = 2, align = TextAlign.Center)
                    if (Zane.air && ClimateLink.linked) Say(Climate.status, 14, white.copy(alpha = .75f), lines = 2, align = TextAlign.Center) }
                ZaneFace(if (WindowInsets.ime.getBottom(androidx.compose.ui.platform.LocalDensity.current) > 0) 56.dp else 84.dp, true, Zane.hears, Modifier.graphicsLayer { val z = 1f + ZaneMouth.level * .3f; scaleX = z; scaleY = z })
                val chips = if (asks) listOf("Bangun bila dipanggil", "Tekan mikrofon dulu", "Taip sahaja") else if (Zane.sure != null) listOf("Ya", "Tak") else EXAMPLES
                Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) { chips.forEach { x -> Box(Modifier.heightIn(min = 42.dp).clip(CircleShape).background(white.copy(alpha = .16f)).clickable { if (asks) { asks = false; if (x != "Taip sahaja") { hands.keep { it.copy(ear = true, call = x.startsWith("Bangun")) }; if (Voice.may(c)) listen() else permit.launch(Manifest.permission.RECORD_AUDIO) } else runCatching { focus.requestFocus() } } else { give(x); speak() } }.padding(horizontal = 16.dp), Alignment.Center) { Say(x, 15, white) } } }
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { val glass = MaterialTheme.colorScheme.surface.copy(alpha = .72f)
                    Box(Modifier.weight(1f).clip(RoundedCornerShape(26.dp)).background(glass)) { SearchField(text, { text = it }, "Taip arahan untuk Zane", Modifier.focusRequester(focus)) { if (text.isNotBlank()) { give(text); speak() } } }
                    Box(Modifier.size(52.dp).clip(CircleShape).background(if (text.isNotEmpty() || Zane.hears) MaterialTheme.colorScheme.primary else glass).clickable { if (text.isNotEmpty()) { give(text); speak() } else mic() }.semantics { contentDescription = if (text.isNotEmpty()) say("Send", "Hantar") else if (Zane.hears) say("Stop listening", "Berhenti dengar") else say("Speak", "Cakap"); role = Role.Button }, Alignment.Center) { LineIcon(if (text.isNotEmpty()) "right" else "mic", if (text.isNotEmpty() || Zane.hears) MaterialTheme.colorScheme.onPrimary else t.ink, 22.dp) } }
            } } }
}

/** Waits for his name, only when the person switched that on, and only while the launcher is in front and nobody is on the phone. */
@Composable
private fun CallKeeper(h: ZaneHands) { val c = LocalContext.current; if (!Voice.there(c) || !Voice.may(c)) return; val audio = remember { c.getSystemService(AudioManager::class.java) }; val hands by rememberUpdatedState(h)
    // Not behind the opening either
    val wait = Zane.awake || Opening.act != Act.NONE; WhileVisible(wait) { if (wait) return@WhileVisible; val back = kotlinx.coroutines.channels.Channel<Pair<String?, Int>>(1); val ear = ZaneEar(c, {}) { s, e -> back.trySend(s to e) }; var bad = 0
        try { delay(500); while (bad < 4) { if (audio.mode != AudioManager.MODE_NORMAL || ZaneMouth.speaks) { delay(600); continue }; ear.start { ZaneWords.summoned(it, hands.apps.map { a -> a.name }, hands.mind) }; val (s, _) = back.receive()
            if (s != null) { Zane.wake(s); break }; bad++; delay(4000L * bad) } } finally { ear.stop() } } }

@Composable
fun ZanePage(h: SetHost, mind: ZaneMind, keep: ((ZaneMind) -> ZaneMind) -> Unit) { val c = LocalContext.current; val there = remember { Voice.there(c) }
    val permit = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> keep { it.copy(ear = ok, call = ok) } }
    SetGroup("Zane", SetKind.OWN, say("Understands orders in everyday Malay and the speech of Terengganu, without internet. He is not a chat AI: general questions need a paid cloud service that is not part of this app.", "Faham arahan Melayu harian dan loghat Terengganu, tanpa internet. Dia bukan AI berbual: soalan umum perlukan perkhidmatan awan berbayar yang tiada dalam app ini.")) {
        PanelRow(say("Call Zane now", "Panggil Zane sekarang"), say("Or the small button on the bedroom page", "Atau butang kecil di tab bilik"), "spark") { h.leave("zane") }
        PanelSwitch(say("Two fingers held still", "Tekan lama dua jari"), say("Calls him on every page of the launcher", "Panggil dia di mana-mana halaman launcher"), mind.hold) { v -> keep { it.copy(hold = v) } } }
    var step by remember { mutableIntStateOf(-1) }; var note by remember { mutableStateOf("") }; val keeps by rememberUpdatedState(keep); val now by rememberUpdatedState(mind); val ear = remember { arrayOfNulls<ZaneEar>(1) }
    remember { ear[0] = ZaneEar(c, {}, { note = say("Now say: Zane", "Sebut sekarang: Zane") }) { s, e -> val w = s?.let { ZaneWords.asName(it, now) }
        if (w != null) { keeps { it.copy(names = (it.names + w).toList().takeLast(12).toSet()) }; step++; if (step < 4) { note = say("Good. Once more", "Bagus. Sekali lagi"); ear[0]?.start() } else { step = -1; note = say("Done. He knows how you say it", "Siap. Dia dah kenal cara awak sebut") } } else { step = -1; note = if (e == 3) say("The microphone cannot be switched on", "Mikrofon tak dapat dihidupkan") else say("Not clear. Press and try again, a little nearer", "Tak jelas. Tekan dan cuba lagi, dekat sikit") } }; 0 }
    DisposableEffect(Unit) { onDispose { ear[0]?.stop() } }
    val learn = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> if (ok) { step = 1; ear[0]?.start() } }
    SetGroup(say("Voice", "Suara"), SetKind.OWN, if (!there) say("This build has no speech recognition, so orders are typed.", "Binaan ini tiada pengecam suara, jadi arahan perlu ditaip.") else say("Worked out inside this tablet. Nothing goes to the internet and nothing is recorded. Speech recognition: Tiny Malaysian STT by Scicom and sherpa-onnx, Apache License 2.0.", "Diproses dalam tablet ini sahaja. Tiada apa dihantar ke internet dan tiada rakaman disimpan. Pengecam suara: Tiny Malaysian STT oleh Scicom dan sherpa-onnx, Apache License 2.0.")) { if (there) {
        PanelSwitch(say("Speak to him", "Cakap dengan dia"), say("The microphone is on only while he listens", "Mikrofon hidup hanya semasa dia mendengar"), mind.ear) { v -> keep { it.copy(ear = v, call = it.call && v) } }
        PanelSwitch(say("Wakes at his name", "Bangun bila nama dipanggil"), say("Microphone stays on while CinematicOS is in front, not over other apps. Uses some battery", "Mikrofon kekal hidup semasa CinematicOS di depan, bukan dalam app lain. Guna sedikit bateri"), mind.call) { v -> if (v && !Voice.may(c)) permit.launch(Manifest.permission.RECORD_AUDIO) else keep { it.copy(call = v, ear = it.ear || v) } }
        PanelRow(say("Teach him how you say Zane", "Ajar dia cara awak sebut Zane"), if (step > 0) "$step/3 · $note" else note.ifEmpty { say("Say it three times, so that he wakes more surely. Best heard: Hello Zane", "Sebut tiga kali, supaya dia lebih mudah bangun. Paling mudah didengar: Hello Zane") }, "mic") { if (step > 0) { ear[0]?.stop(); step = -1; note = "" } else if (Voice.may(c)) { step = 1; note = say("One moment", "Sekejap"); ear[0]?.start() } else learn.launch(Manifest.permission.RECORD_AUDIO) }
        if (mind.names.isNotEmpty()) PanelRow(say("Forget how I say it", "Lupakan cara saya sebut"), mind.names.joinToString(", "), end = { LineIcon("close", size = 18.dp) }) { keep { it.copy(names = emptySet()) } } } }
    val sample = rememberCoroutineScope(); val file = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) { runCatching { c.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }; sample.launch { if (ZaneMouth.own(c, uri.toString())) keep { it.copy(greet = uri.toString()) } else android.widget.Toast.makeText(c, say("That file cannot be played, or the tablet is on silent", "Fail itu tidak dapat dimainkan, atau tablet dalam mod senyap"), android.widget.Toast.LENGTH_LONG).show() } } }
    SetGroup(say("How he answers", "Suara Zane menjawab"), SetKind.OWN, say("British voices of Kokoro-82M, Apache License 2.0. They were made for English, so the Malay has an accent. Names of apps and your notes are not spoken. Quiet when the tablet is on silent.", "Suara British Kokoro-82M, Apache License 2.0. Asalnya untuk bahasa Inggeris, jadi Melayunya berpelat. Nama app dan nota tidak disebut. Senyap bila tablet dalam mod senyap.")) { val all = listOf("" to say("Silent", "Senyap")) + ZaneTalk.voices
        PanelChoice(say("Voice", "Suara"), all.map { it.second }, all.indexOfFirst { it.first == mind.voice }.coerceAtLeast(0)) { i -> val v = all[i].first; keep { it.copy(voice = v) }; if (v.isEmpty()) ZaneMouth.hush() else sample.launch { ZaneMouth.say(c, v, "Selamat datang, saya Zane") } }
        if (ZaneMouth.why.isNotEmpty()) PanelRow(ZaneMouth.why, say("Press to try again", "Tekan untuk cuba lagi"), "bell") { sample.launch { ZaneMouth.say(c, mind.voice, "Selamat datang, saya Zane") } }
        PanelSwitch(say("Speaks on silent too", "Bercakap walaupun mod senyap"), say("Follows only the media volume", "Ikut kelantangan media sahaja"), mind.bold) { v -> ZaneMouth.bold = v; keep { it.copy(bold = v) } }
        PanelRow(say("Your own recording when he wakes", "Rakaman sendiri bila dia bangun"), if (mind.greet.isEmpty()) say("None. Press to choose an mp3, ogg, wav or m4a", "Tiada. Tekan untuk pilih mp3, ogg, wav atau m4a") else say("Your file. Press to change", "Fail awak. Tekan untuk tukar"), "music") { runCatching { file.launch(arrayOf("*/*")) } }
        if (mind.greet.isNotEmpty()) PanelRow(say("Remove the recording", "Buang rakaman"), "", end = { LineIcon("close", size = 18.dp) }) { ZaneMouth.hush(); keep { it.copy(greet = "") } } }
    SetGroup(say("Taught words", "Perkataan yang diajar"), null, if (mind.words.isEmpty()) say("None yet. Type to Zane: ajar masuk tidur maksudnya mod filem", "Belum ada. Taip pada Zane: ajar masuk tidur maksudnya mod filem") else say("Press one to delete it.", "Tekan satu untuk padam.")) { mind.words.forEach { (a, b) -> PanelRow(a, b, end = { LineIcon("close", size = 18.dp) }) { keep { it.copy(words = it.words - a) } } } }
    SetGroup(say("Routines", "Rutin"), null, if (mind.routines.isEmpty()) say("None yet. Type to Zane: bila mod belajar, senyapkan tablet", "Belum ada. Taip pada Zane: bila mod belajar, senyapkan tablet") else say("Press one to delete it.", "Tekan satu untuk padam.")) { mind.routines.forEach { (a, b) -> PanelRow("Bila " + ZaneWords.sceneNames[a].orEmpty(), b, end = { LineIcon("close", size = 18.dp) }) { keep { it.copy(routines = it.routines - a) } } } }
}
