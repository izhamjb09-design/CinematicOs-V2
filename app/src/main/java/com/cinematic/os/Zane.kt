package com.cinematic.os

import android.Manifest
import android.app.Activity
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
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
    fun sleep() { awake = false; hears = false; carry = ""; sure = null; first = "" }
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

/** The speech recognition the tablet has, if it has one. It belongs to the tablet, so its maker decides where the voice is worked out. */
class ZaneEar(private val c: Context, private val part: (String) -> Unit, private val end: (String?, Int) -> Unit) { private var on: SpeechRecognizer? = null; private var plain = false
    fun start(): Boolean { stop(); val r = runCatching { SpeechRecognizer.createSpeechRecognizer(c) }.getOrNull() ?: return false; on = r
        r.setRecognitionListener(object : RecognitionListener { fun text(b: Bundle?) = b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
            override fun onPartialResults(b: Bundle?) { if (on === r) text(b).takeIf { it.isNotEmpty() }?.let(part) }
            override fun onResults(b: Bundle?) { if (on === r) { stop(); end(text(b), 0) } }
            // 12 and 13: Malay is not there. Then the language of the tablet is tried once
            override fun onError(e: Int) { if (on === r) { if ((e == 12 || e == 13) && !plain) { plain = true; start() } else { stop(); end(null, e) } } }
            override fun onReadyForSpeech(b: Bundle?) {} override fun onBeginningOfSpeech() {} override fun onRmsChanged(v: Float) {} override fun onBufferReceived(b: ByteArray?) {} override fun onEndOfSpeech() {} override fun onEvent(t: Int, b: Bundle?) {} })
        return runCatching { r.startListening(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM).putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true).putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, c.packageName).apply { if (!plain) putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ms-MY") }) }.isSuccess.also { if (!it) stop() } }
    fun stop() { val r = on ?: return; on = null; runCatching { r.cancel(); r.destroy() } }
    companion object { fun there(c: Context) = runCatching { SpeechRecognizer.isRecognitionAvailable(c) }.getOrDefault(false); fun may(c: Context) = c.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        /** Name of the app that does it, as the tablet has it set. */
        fun maker(c: Context) = runCatching { val s = Settings.Secure.getString(c.contentResolver, "voice_recognition_service").orEmpty(); val p = ComponentName.unflattenFromString(s)?.packageName ?: c.packageManager.queryIntentServices(Intent("android.speech.RecognitionService"), 0).first().serviceInfo.packageName; c.packageManager.getApplicationInfo(p, 0).loadLabel(c.packageManager).toString() }.getOrNull() }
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
    val ear = remember { ZaneEar(c, { Zane.you = it }, { s, e -> Zane.hears = false; if (!s.isNullOrBlank()) give(s) else { Zane.said = when (e) { SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Pengecam suara tablet perlukan internet. Taip pun boleh"; SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Mikrofon belum dibenarkan. Taip pun boleh"; SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Aku tak dengar apa-apa. Tekan mikrofon untuk cuba lagi"; else -> "Pengecam suara tablet tak menjawab (kod $e). Taip pun boleh" }; Zane.turn++ } }) }
    fun listen() { if (ear.start()) { Zane.you = ""; Zane.said = "Aku dengar…"; Zane.hears = true } else { Zane.said = "Pengecam suara tablet tak dapat dimulakan. Taip pun boleh"; Zane.turn++ } }
    val permit = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> if (ok) listen() else { Zane.said = "Tanpa izin mikrofon, taip sahaja arahan"; Zane.turn++ } }
    fun mic() { if (Zane.hears) { ear.stop(); Zane.hears = false; Zane.said = "Ya, nak apa?"; Zane.turn++ } else if (!ZaneEar.there(c)) { Zane.said = "Tablet ini tiada pengecam suara. Taip sahaja arahan"; Zane.turn++; runCatching { focus.requestFocus() } } else if (!hands.mind.ear) asks = true else if (!ZaneEar.may(c)) permit.launch(Manifest.permission.RECORD_AUDIO) else listen() }
    LaunchedEffect(Zane.awake) { if (Zane.awake) { text = ""; asks = false; val f = Zane.first; Zane.first = ""; if (f.isNotEmpty()) give(f) else if (hands.mind.ear && ZaneEar.there(c) && ZaneEar.may(c)) listen() } else ear.stop() }
    DisposableEffect(Unit) { onDispose { ear.stop() } }
    // Leaves when something else came up, or when nobody says anything for a while
    LaunchedEffect(leaving) { if (leaving > 0) { delay(600); Zane.sleep() } }
    LaunchedEffect(Zane.turn, Zane.hears, text, asks, Zane.awake) { if (Zane.awake && !Zane.hears && text.isEmpty() && !asks) { delay(if (Zane.sure != null || Zane.carry.isNotEmpty()) 20_000L else 12_000L); Zane.sleep() } }
    // The screen was left: the microphone must not stay on
    val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current; DisposableEffect(owner) { val o = androidx.lifecycle.LifecycleEventObserver { _, e -> if (e == androidx.lifecycle.Lifecycle.Event.ON_STOP) { ear.stop(); Zane.sleep() } }; owner.lifecycle.addObserver(o); onDispose { owner.lifecycle.removeObserver(o) } }
    LaunchedEffect(Zane.due) { val s = Zane.due ?: return@LaunchedEffect; Zane.due = null; val then = hands.mind.routines[s] ?: return@LaunchedEffect; delay(700); val told = hands.run(ZaneWords.hear(then, hands.apps.map { it.name }, hands.mind)); Zane.sure = null; Zane.carry = ""; if (Zane.awake) Zane.said += ". $told" else android.widget.Toast.makeText(c, "Zane: $told", android.widget.Toast.LENGTH_LONG).show() }
    if (h.mind.call && h.mind.ear) CallKeeper()
    SoundOn(Zane.awake, Fx.FOLDER_OPEN, Fx.FOLDER_CLOSE)
    BackHandler(Zane.awake) { Zane.sleep() }
    AnimatedVisibility(Zane.awake, enter = fadeIn(tween(220)), exit = fadeOut(tween(200))) { val white = Color.White; val t = tintOf(Tone.FOLLOW)
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0x8C06070C), Color(0xE006070C)))).clickable(remember { MutableInteractionSource() }, null, onClickLabel = say("Let Zane sleep", "Tidurkan Zane")) { Zane.sleep() }.imePadding()) {
            AnimatedVisibility(Zane.hears, Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 22.dp), enter = fadeIn(), exit = fadeOut()) { Row(Modifier.clip(CircleShape).background(Color(0xCC14161C)).padding(horizontal = 16.dp, vertical = 9.dp), Arrangement.spacedBy(9.dp), Alignment.CenterVertically) { Box(Modifier.size(9.dp).clip(CircleShape).background(Color(0xFFFF8A4C))); Say(say("Microphone on", "Mikrofon hidup"), 14, white) } }
            Column(Modifier.align(Alignment.BottomCenter).padding(horizontal = 20.dp).padding(bottom = 22.dp).widthIn(max = 720.dp).fillMaxWidth().clickable(remember { MutableInteractionSource() }, null) {}.animateEnterExit(enter = slideInVertically(spring(.85f, 380f)) { it / 5 }, exit = slideOutVertically(tween(200)) { it / 6 }), Arrangement.spacedBy(14.dp), Alignment.CenterHorizontally) {
                Column(Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }, Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally) {
                    if (Zane.you.isNotEmpty()) Say("“${Zane.you}”", 17, white.copy(alpha = .75f), lines = 2, align = TextAlign.Center)
                    Say(if (asks) "Guna suara?" else Zane.said, if (Zane.said.length > 70 && !asks) 20 else 30, white, weight = FontWeight.SemiBold, lines = 5, align = TextAlign.Center)
                    if (asks) Say("Suara awak ditukar jadi teks oleh ${ZaneEar.maker(c) ?: "pengecam suara tablet"}. Bergantung pada tablet, ia mungkin menghantar suara ke internet. Mikrofon hanya hidup bila awak panggil Zane.", 15, white.copy(alpha = .85f), lines = 5, align = TextAlign.Center)
                    if (Zane.air && ClimateLink.linked) Say(Climate.status, 14, white.copy(alpha = .75f), lines = 2, align = TextAlign.Center) }
                ZaneFace(if (WindowInsets.ime.getBottom(androidx.compose.ui.platform.LocalDensity.current) > 0) 56.dp else 84.dp, true, Zane.hears)
                val chips = if (asks) listOf("Setuju", "Taip sahaja") else if (Zane.sure != null) listOf("Ya", "Tak") else EXAMPLES
                Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) { chips.forEach { x -> Box(Modifier.heightIn(min = 42.dp).clip(CircleShape).background(white.copy(alpha = .16f)).clickable { if (asks) { asks = false; if (x == "Setuju") { hands.keep { it.copy(ear = true) }; if (ZaneEar.may(c)) listen() else permit.launch(Manifest.permission.RECORD_AUDIO) } else runCatching { focus.requestFocus() } } else give(x) }.padding(horizontal = 16.dp), Alignment.Center) { Say(x, 15, white) } } }
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { val glass = MaterialTheme.colorScheme.surface.copy(alpha = .72f)
                    Box(Modifier.weight(1f).clip(RoundedCornerShape(26.dp)).background(glass)) { SearchField(text, { text = it }, "Taip arahan untuk Zane", Modifier.focusRequester(focus)) { give(text) } }
                    Box(Modifier.size(52.dp).clip(CircleShape).background(if (text.isNotEmpty() || Zane.hears) MaterialTheme.colorScheme.primary else glass).clickable { if (text.isNotEmpty()) give(text) else mic() }.semantics { contentDescription = if (text.isNotEmpty()) say("Send", "Hantar") else if (Zane.hears) say("Stop listening", "Berhenti dengar") else say("Speak", "Cakap"); role = Role.Button }, Alignment.Center) { LineIcon(if (text.isNotEmpty()) "right" else "mic", if (text.isNotEmpty() || Zane.hears) MaterialTheme.colorScheme.onPrimary else t.ink, 22.dp) } }
            } } }
}

/** Waits for his name, only when the person switched that on, and only while the launcher is in front and no music plays. */
@Composable
private fun CallKeeper() { val c = LocalContext.current; if (!ZaneEar.there(c) || !ZaneEar.may(c)) return; val audio = remember { c.getSystemService(AudioManager::class.java) }
    WhileVisible(Zane.awake) { if (Zane.awake) return@WhileVisible; val back = kotlinx.coroutines.channels.Channel<Pair<String?, Int>>(kotlinx.coroutines.channels.Channel.CONFLATED); val ear = ZaneEar(c, {}, { s, e -> back.trySend(s to e) }); var bad = 0
        try { while (bad < 4) { if (audio.isMusicActive || audio.mode != AudioManager.MODE_NORMAL) { delay(4000); continue }; if (!ear.start()) break; val (s, e) = back.receive()
            if (s != null && ZaneWords.called(s)) { Zane.wake(ZaneWords.bare(s)); break }; bad = if (s != null || e == SpeechRecognizer.ERROR_NO_MATCH || e == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) 0 else bad + 1; delay(if (bad > 0) 3000L * bad else 350L) } } finally { ear.stop() } } }

@Composable
fun ZanePage(h: SetHost, mind: ZaneMind, keep: ((ZaneMind) -> ZaneMind) -> Unit) { val c = LocalContext.current; val there = remember { ZaneEar.there(c) }; val maker = remember { ZaneEar.maker(c) }
    val permit = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> keep { it.copy(ear = ok, call = ok) } }
    SetGroup("Zane", SetKind.OWN, say("Understands orders in everyday Malay and the speech of Terengganu, without internet. He is not a chat AI: general questions need a paid cloud service that is not part of this app.", "Faham arahan Melayu harian dan loghat Terengganu, tanpa internet. Dia bukan AI berbual: soalan umum perlukan perkhidmatan awan berbayar yang tiada dalam app ini.")) {
        PanelRow(say("Call Zane now", "Panggil Zane sekarang"), say("Or the small button on the bedroom page", "Atau butang kecil di tab bilik"), "spark") { h.leave("zane") }
        PanelSwitch(say("Two fingers held still", "Tekan lama dua jari"), say("Calls him on every page of the launcher", "Panggil dia di mana-mana halaman launcher"), mind.hold) { v -> keep { it.copy(hold = v) } } }
    SetGroup(say("Voice", "Suara"), SetKind.PERMIT, if (!there) say("This tablet offers no speech recognition to apps, so orders are typed.", "Tablet ini tidak menawarkan pengecam suara kepada app, jadi arahan perlu ditaip.") else say("Uses ${maker ?: "the tablet's recognition"}. It may send your voice to the internet.", "Guna ${maker ?: "pengecam suara tablet"}. Ia mungkin menghantar suara awak ke internet.")) { if (there) {
        PanelSwitch(say("Speak to him", "Cakap dengan dia"), say("The microphone is on only while he listens", "Mikrofon hidup hanya semasa dia mendengar"), mind.ear) { v -> keep { it.copy(ear = v, call = it.call && v) } }
        PanelSwitch(say("Wakes at his name", "Bangun bila nama dipanggil"), say("Microphone stays on while the launcher is in front. Uses battery, and some tablets beep each time", "Mikrofon kekal hidup semasa launcher di depan. Guna bateri, dan sesetengah tablet berbunyi setiap kali"), mind.call) { v -> if (v && !ZaneEar.may(c)) permit.launch(Manifest.permission.RECORD_AUDIO) else keep { it.copy(call = v, ear = it.ear || v) } } } }
    SetGroup(say("Taught words", "Perkataan yang diajar"), null, if (mind.words.isEmpty()) say("None yet. Type to Zane: ajar masuk tidur maksudnya mod filem", "Belum ada. Taip pada Zane: ajar masuk tidur maksudnya mod filem") else say("Press one to delete it.", "Tekan satu untuk padam.")) { mind.words.forEach { (a, b) -> PanelRow(a, b, end = { LineIcon("close", size = 18.dp) }) { keep { it.copy(words = it.words - a) } } } }
    SetGroup(say("Routines", "Rutin"), null, if (mind.routines.isEmpty()) say("None yet. Type to Zane: bila mod belajar, senyapkan tablet", "Belum ada. Taip pada Zane: bila mod belajar, senyapkan tablet") else say("Press one to delete it.", "Tekan satu untuk padam.")) { mind.routines.forEach { (a, b) -> PanelRow("Bila " + ZaneWords.sceneNames[a].orEmpty(), b, end = { LineIcon("close", size = 18.dp) }) { keep { it.copy(routines = it.routines - a) } } } }
}
