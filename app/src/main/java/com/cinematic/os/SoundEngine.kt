package com.cinematic.os

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.SoundPool
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import java.util.concurrent.Executors

/*
 * The sounds of the launcher. All of them are made for CinematicOS from waves and noise; none is taken from another maker.
 * They are short and lie decoded in memory, so nothing runs between them. They count as touch sounds for Android: they follow its volume for those, are silent
 * with the silent switch, and never take the audio focus, so music goes on.
 */
object SoundEngine {
    private lateinit var app: Context
    private val audio by lazy { app.getSystemService(AudioManager::class.java) }
    private val loader = Executors.newSingleThreadExecutor { r -> Thread(r, "sounds").apply { priority = Thread.NORM_PRIORITY - 1; isDaemon = true } }
    private val main = Handler(Looper.getMainLooper()); private val gate = SoundGate()
    private var pool: SoundPool? = null
    /** Sounds of the set in use, and those of other sets that were tried in the Sound Studio. */
    private val ids = HashMap<String, Int>(); private val ready = HashSet<Int>(); private var wanted = -1; private var stream = 0
    var config = SoundConfig(); private set
    private var skin = 0; private var set = -1
    /** What the opening film or a call demands. */
    private var quietAt = 0L; private var quiet = false; private var music = false

    fun start(c: Context) { app = c.applicationContext }
    fun use(next: SoundConfig) { if (next == config && pool != null == next.on) return; config = next; fit() }
    fun wear(s: Int) { skin = s; fit() }
    private fun fit() { if (!::app.isInitialized) return
        if (!config.on) { release(); return }
        val to = config.setFor(skin); if (to == set && pool != null) return
        val p = pool ?: SoundPool.Builder().setMaxStreams(3).setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()).build().also { n -> pool = n
            n.setOnLoadCompleteListener { from, id, ok -> main.post { if (from === pool && ok == 0) { ready += id; if (id == wanted) { wanted = -1; sound(id, wantLoud) } } } } }
        // The old set goes first; the change of theme itself already sounds in the new one
        forget { !it.startsWith("$to/") }; set = to; load(p, to, Fx.THEME); Fx.entries.forEach { load(p, to, it) }
    }
    private fun load(p: SoundPool, s: Int, fx: Fx) { val key = "$s/${fx.file}"; if (key in ids) return; ids[key] = 0
        loader.execute { val id = runCatching { app.assets.openFd("sounds/${SOUND_SETS[s]}/${fx.file}.ogg").use { p.load(it, 1) } }.getOrDefault(0); main.post { if (p !== pool) return@post; if (id == 0) ids.remove(key) else { ids[key] = id; if (wanting == key) { wanting = ""; if (id in ready) sound(id, wantLoud) else wanted = id } } } } }
    private fun forget(which: (String) -> Boolean) { ids.keys.filter(which).forEach { k -> ids.remove(k)?.let { if (it != 0) { pool?.unload(it); ready -= it } } } }
    /** Frees the memory. The next use loads the set again. */
    fun release() { pool?.release(); pool = null; ids.clear(); ready.clear(); set = -1; wanted = -1; wanting = "" }
    /** The launcher is in front again: whatever was given back for lack of memory returns. */
    fun back() = fit()
    /** Asked at most every half second, because each question goes to the system. */
    private fun ask(now: Long) { if (now - quietAt < 500) return; quietAt = now; quiet = runCatching { audio.ringerMode != AudioManager.RINGER_MODE_NORMAL || audio.mode != AudioManager.MODE_NORMAL }.getOrDefault(false); music = runCatching { audio.isMusicActive }.getOrDefault(false) }
    private fun sound(id: Int, loud: Float) { val p = pool ?: return; if (stream != 0) p.stop(stream); stream = p.play(id, loud, loud, 1, 0, 1f); if (Log.isLoggable(TAG, Log.DEBUG)) Log.d(TAG, "${ids.entries.find { it.value == id }?.key} stream=$stream loud=%.3f after=${SystemClock.uptimeMillis() - asked}ms".format(loud)) }
    /** For tests only: what was sounded, when the tag is switched on over adb. */
    private const val TAG = "CinematicSound"; private var asked = 0L
    /** While a sound is tried, the press on its name stays silent. */
    private var tried = -1000L

    private var soft: Runnable? = null
    /** Sounds at once, or not at all: when it is switched off, the tablet is silent, or it belongs to an action that already sounds. */
    fun play(fx: Fx) { if (!config.on || pool == null || Opening.act != Act.NONE && fx != Fx.THEME) return
        val now = SystemClock.uptimeMillis(); if (now - tried < 400) return; asked = now; ask(now); if (quiet) return; val loud = config.loud(fx, music); if (loud <= 0f) return
        soft?.let { main.removeCallbacks(it); soft = null }
        // A plain touch waits a frame or two: when it opens something, only that is heard
        if (fx.weight == 0) { val r = Runnable { soft = null; fire(fx, loud) }; soft = r; main.postDelayed(r, 24) } else fire(fx, loud) }
    private fun fire(fx: Fx, loud: Float) { if (!gate.pass(fx, SystemClock.uptimeMillis())) return; val key = "$set/${fx.file}"; val id = ids[key] ?: return; if (id in ready) sound(id, loud)
        // A new theme sounds as soon as its set is there, but never long after the press
        else if (fx == Fx.THEME) { main.postDelayed({ if (id == 0) { if (wanting == key) wanting = "" } else if (wanted == id) wanted = -1 }, 1500); wantLoud = loud; if (id == 0) wanting = key else wanted = id } }

    // ---- Sound Studio ----
    private var wanting = ""; private var wantLoud = 0f
    private fun tryLoud() = Math.pow(config.volume.coerceAtLeast(10) / 100.0, 1.6).toFloat()
    /** Why nothing would be heard now, or null. */
    fun silent(): Boolean { quietAt = 0L; ask(SystemClock.uptimeMillis()); return quiet || runCatching { audio.getStreamVolume(AudioManager.STREAM_SYSTEM) == 0 }.getOrDefault(false) }
    /** Lets one sound of any set be heard. Only on a press. */
    fun preview(s: Int, fx: Fx) { val p = pool ?: return; soft?.let(main::removeCallbacks); soft = null; tried = SystemClock.uptimeMillis(); asked = tried; if (silent()) return; wantLoud = tryLoud(); val key = "$s/${fx.file}"; val id = ids[key]; if (id != null && id in ready) sound(id, tryLoud()) else if (id != null && id != 0) wanted = id else { wanting = key; load(p, s, fx) } }
    /** Sounds of other sets that were only tried leave the memory again. */
    fun tidy() { forget { !it.startsWith("$set/") } }
}

/** Hears every press that something answered to, wherever it lies on the page, and nothing else: no scrolling, no holding, no press on an empty place. */
fun Modifier.hearsTouch(): Modifier = pointerInput(Unit) { awaitEachGesture { val d = awaitFirstDown(false, PointerEventPass.Initial)
    while (true) { val e = awaitPointerEvent(PointerEventPass.Final); val p = e.changes.firstOrNull { it.id == d.id } ?: break
        if ((p.position - d.position).getDistance() > viewConfiguration.touchSlop || p.uptimeMillis - d.uptimeMillis > 420) break
        if (!p.pressed) { if (p.isConsumed) SoundEngine.play(Fx.TOUCH); break } } } }

/** Sounds when [open] changes, not when the page is first shown. */
@Composable
fun SoundOn(open: Boolean, up: Fx, down: Fx) { val was = remember { booleanArrayOf(open) }; LaunchedEffect(open) { if (was[0] != open) { was[0] = open; SoundEngine.play(if (open) up else down) } } }
/** Sounds when [key] becomes another one. */
@Composable
fun SoundEach(key: Any?, fx: Fx) { val was = remember { arrayOf(key) }; LaunchedEffect(key) { if (was[0] != key) { was[0] = key; SoundEngine.play(fx) } } }
/** For a window of its own: one sound when it comes, one when it goes. */
@Composable
fun WindowSound() = DisposableEffect(Unit) { SoundEngine.play(Fx.DIALOG_OPEN); onDispose { SoundEngine.play(Fx.DIALOG_CLOSE) } }

private fun kindName(k: FxKind) = when (k) { FxKind.TOUCH -> say("Touch", "Sentuhan"); FxKind.NAV -> say("Navigation", "Navigasi"); FxKind.MOVE -> say("Apps opening and closing", "Buka dan tutup app"); FxKind.NOTES -> say("Notifications", "Notifikasi"); FxKind.SYSTEM -> say("System feedback", "Maklum balas sistem") }
private fun kindNote(k: FxKind) = when (k) { FxKind.TOUCH -> say("Presses, switches, sliders", "Tekanan, suis, peluncur"); FxKind.NAV -> say("Pages, folders, panels, menus", "Halaman, folder, panel, menu"); FxKind.MOVE -> say("Also the recent apps", "Termasuk app terkini"); FxKind.NOTES -> say("Panel and sweeping away", "Panel dan buang notifikasi"); FxKind.SYSTEM -> say("Done, not possible, theme, wallpaper", "Berjaya, ralat, tema, kertas dinding") }
private fun setName(i: Int) = listOf("CinematicOS Original", "One UI 8", "Nothing OS", "iOS 27")[i]

/** Settings of all interface sounds, with the Sound Studio below. Nothing sounds here by itself. */
@Composable
fun SoundStudioPage(h: SetHost) { val s = h.prefs.sound; val t = tintOf(Tone.FOLLOW); val here = LocalContext.current; val skin = LocalLook.current.skin.ordinal
    var silent by remember { mutableStateOf(false) }; WhileVisible(Unit) { while (true) { silent = SoundEngine.silent(); kotlinx.coroutines.delay(1500) } }
    DisposableEffect(Unit) { onDispose { SoundEngine.tidy() } }
    SetGroup(say("Interface sounds", "Bunyi antara muka"), SetKind.OWN, say("Only inside CinematicOS. They use the tablet's volume for touch sounds and stay silent with the silent switch. Music is never paused.", "Hanya dalam CinematicOS. Ia ikut kelantangan bunyi sentuhan tablet dan senyap bila tablet senyap. Muzik tidak dijeda.")) {
        PanelSwitch(say("All sounds", "Semua bunyi"), "", s.on) { h.sound(s.copy(on = it)) }
        if (s.on) { if (silent) PanelRow(say("The tablet is silent now", "Tablet sedang senyap"), say("Turn the ring volume up to hear them", "Naikkan kelantangan dering untuk mendengarnya"), "volume", MaterialTheme.colorScheme.primary) { h.go("audio") }
            SetSlider(say("Volume", "Kelantangan"), s.volume, 0..100) { h.sound(s.copy(volume = it)) }
            PanelChoice(say("Sound set", "Set bunyi"), listOf(say("Follows the theme", "Ikut tema")) + SOUND_SETS.indices.map(::setName), s.set + 1) { h.sound(s.copy(set = it - 1)) }
            PanelChoice(say("While music or a film plays", "Semasa muzik atau filem dimainkan"), listOf(say("As always", "Seperti biasa"), say("Softer", "Lebih perlahan"), say("Silent", "Senyap")), s.media) { h.sound(s.copy(media = it)) } } }
    if (s.on) SetGroup(say("Kinds", "Jenis"), SetKind.OWN) { FxKind.entries.forEach { k -> val on = k !in s.off; PanelSwitch(kindName(k), kindNote(k), on) { h.sound(s.copy(off = if (it) s.off - k else s.off + k)) }
        if (on) SetSlider(say("Volume: ", "Kelantangan: ") + kindName(k), s.part[k] ?: 100, 0..100) { h.sound(s.copy(part = s.part + (k to it))) } }
        if (FxKind.NOTES !in s.off) PanelSwitch(say("Tone for a new notification", "Nada notifikasi baharu"), say("The sending app usually sounds too", "App penghantar biasanya berbunyi juga"), s.tone) { h.sound(s.copy(tone = it)) } }
    if (s.on) { var look by remember { mutableIntStateOf(s.setFor(skin)) }
        SetGroup("Sound Studio", SetKind.OWN, say("Press a name to hear it.", "Tekan nama untuk mendengarnya.")) { PanelChoice(say("Listen to", "Dengar set"), SOUND_SETS.indices.map(::setName), look) { look = it }
            if (s.setFor(skin) != look) PanelRow(say("Use this set", "Guna set ini"), setName(look), "check", MaterialTheme.colorScheme.primary) { h.sound(s.copy(set = if (look == skin) -1 else look)) } }
        FxKind.entries.forEach { k -> SetGroup(kindName(k), null) { @OptIn(ExperimentalLayoutApi::class) FlowRow(Modifier.fillMaxWidth().padding(vertical = 12.dp), Arrangement.spacedBy(10.dp), Arrangement.spacedBy(10.dp)) { Fx.entries.filter { it.kind == k }.forEach { fx -> GlassChip(say(fx.en, fx.ms), icon = "play") { SoundEngine.preview(look, fx) } } } } } }
    SetGroup(say("Start again", "Mula semula"), SetKind.OWN) { PanelRow(say("Restore the original sounds", "Pulihkan bunyi asal"), say("Volume, kinds and set", "Kelantangan, jenis dan set"), "restore", t.ink.copy(alpha = .5f)) { h.sound(SoundConfig()) } }
}
