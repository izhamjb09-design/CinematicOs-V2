package com.cinematic.os

import android.content.Context
import android.hardware.ConsumerIrManager
import android.os.SystemClock
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.edit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * The aircond, one state for Home, the widget, the live island and the lock screen. ClimateLink sends the changes through the chosen app's own service;
 * without one the control is a demo, and every change says that nothing was sent.
 */
object Climate {
    var state by mutableStateOf(AcState())
        private set
    /** What happened to the last change, for a moment. */
    var note by mutableStateOf("")
        private set
    /** The temperature under the finger, before it counts. */
    var held by mutableStateOf<Int?>(null)
    /** How cold and how warm the bedroom looks; read only while drawing. */
    var chill by mutableFloatStateOf(0f)
    var warm by mutableFloatStateOf(0f)
    private var loaded = false
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var saying: kotlinx.coroutines.Job? = null
    private var asked = 0L

    fun load(text: String) { if (!loaded) { loaded = true; state = AcState.decode(text) } }
    /** Settings of the screen itself, which would never be sent. */
    fun own(c: Context, next: AcState) { if (next == state) return; state = next; val text = next.encode(); scope.launch { c.applicationContext.store.edit { it[AIR] = text } } }
    /** A change the aircond would have to hear about. */
    fun change(c: Context, next: AcState) {
        if (next == state) return
        val told = ClimateLink.differs(state, next)
        own(c, next)
        when {
            ClimateLink.linked -> if (told) ClimateLink.queue()
            ClimateLink.now == LinkNow.DEMO -> tell(say("Demo, nothing sent", "Demo, tiada isyarat dihantar"), 2200)
            else -> tell(if (ClimateLink.now == LinkNow.OPEN) say("Not sent, use ", "Tidak dihantar, guna ") + ClimateLink.config.label else say("Not sent, key needed", "Tidak dihantar, perlu kunci"), 2600)
        }
    }
    fun tell(text: String, ms: Long) { saying?.cancel(); note = text; saying = scope.launch { delay(ms); note = "" } }
    fun quiet() { saying?.cancel(); note = "" }
    fun power(c: Context) {
        val s = state
        if (s.lock) return tell(c, say("Child Lock is on", "Kunci kanak-kanak hidup"))
        if (!s.on && s.ask && SystemClock.elapsedRealtime() - asked > 4000) { asked = SystemClock.elapsedRealtime(); return tell(c, say("Press again to turn the aircond on", "Tekan sekali lagi untuk hidupkan aircond")) }
        asked = 0; change(c, s.power())
    }
    fun step(c: Context, by: Int) { val s = state; if (s.lock) tell(c, say("Child Lock is on", "Kunci kanak-kanak hidup")) else if (!s.on) tell(c, say("Turn the aircond on first", "Hidupkan aircond dahulu")) else change(c, s.warmth(s.degrees + by)) }
    fun tell(c: Context, text: String) = Toast.makeText(c, text, Toast.LENGTH_SHORT).show()
    val status get() = note.ifEmpty { ClimateLink.status }
    fun emitter(c: Context) = runCatching { c.getSystemService(ConsumerIrManager::class.java)?.hasIrEmitter() }.getOrNull() == true
}

fun modeName(m: AcMode) = when (m) { AcMode.AUTO -> "Auto"; AcMode.COOL -> "Cool"; AcMode.DRY -> "Dry"; AcMode.FAN -> "Fan" }
fun modeIcon(m: AcMode) = when (m) { AcMode.AUTO -> "autoa"; AcMode.COOL -> "snow"; AcMode.DRY -> "drop"; AcMode.FAN -> "fan" }
fun partName(p: AcPart) = when (p) { AcPart.FAN -> "Fan Speed"; AcPart.SWING -> "4-Way Swing"; AcPart.ECO -> "Eco"; AcPart.TURBO -> "Turbo"; AcPart.SLEEP -> "Sleep"; AcPart.TIMER -> "Timer"; AcPart.GENTLE -> "Gentle Wind"; AcPart.DISPLAY -> "Display"; AcPart.FEEL -> "I Feel"; AcPart.QUIET -> "Quiet"; AcPart.CLEAN -> "Self-Clean"; AcPart.FRESH -> "Fresh Air"; AcPart.BUZZER -> "Buzzer"; AcPart.HEALTH -> "Health"; AcPart.MOULD -> say("Dry inside", "Keringkan"); AcPart.LIMIT -> say("Power limit", "Had kuasa") }
fun partIcon(p: AcPart) = when (p) { AcPart.FAN -> "fan"; AcPart.SWING -> "swing"; AcPart.ECO -> "leaf"; AcPart.TURBO -> "gauge"; AcPart.SLEEP -> "moon"; AcPart.TIMER -> "clock"; AcPart.GENTLE -> "wind"; AcPart.DISPLAY -> "screen"; AcPart.FEEL -> "feel"; AcPart.QUIET -> "quiet"; AcPart.CLEAN -> "spark"; AcPart.FRESH -> "tree"; AcPart.BUZZER -> "quiet"; AcPart.HEALTH -> "shield"; AcPart.MOULD -> "drop"; AcPart.LIMIT -> "plug" }
fun AcState.flag(p: AcPart) = when (p) { AcPart.ECO -> eco; AcPart.TURBO -> turbo; AcPart.SLEEP -> sleep; AcPart.TIMER -> timer > 0; AcPart.GENTLE -> gentle; AcPart.DISPLAY -> display; AcPart.FEEL -> feel; AcPart.QUIET -> quiet; AcPart.CLEAN -> clean; AcPart.FRESH -> fresh != AcAir.OFF; AcPart.BUZZER -> beep; AcPart.HEALTH -> health; AcPart.MOULD -> mould; AcPart.LIMIT -> limit > 0; else -> false }
fun why(p: AcPart, b: AcBar) = when (b) {
    AcBar.OFF -> say("Turn the aircond on first", "Hidupkan aircond dahulu"); AcBar.ON -> say("Self-Clean works only while the aircond is off", "Self-Clean hanya semasa aircond ditutup")
    AcBar.COOL -> partName(p) + say(" works only in Cool", " hanya dalam mod Cool"); AcBar.DRY -> partName(p) + say(" does not work in Dry", " tidak berfungsi dalam mod Dry")
}

@Composable
fun ClimateChip(t: Tint, modifier: Modifier = Modifier) = Row(modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }, Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
    if (Climate.note.isNotEmpty() || ClimateLink.now == LinkNow.READY || ClimateLink.now == LinkNow.SYNC) Box(Modifier.size(20.dp), Alignment.Center) { Box(Modifier.size(9.dp).clip(CircleShape).background(if (ClimateLink.now == LinkNow.READY) t.accent else t.soft)) }
    else ModIcon(when (ClimateLink.now) { LinkNow.NOKEY, LinkNow.BADKEY -> "locked"; LinkNow.OPEN -> "open"; else -> "ban" }, 20.dp, t.ink)
    Say(Climate.status, 14, t.ink) }

@Composable
fun Degrees(v: Int, size: Int, ink: Color) { val s = with(androidx.compose.ui.platform.LocalDensity.current) { size.dp.toSp() }; Text("$v", color = ink, maxLines = 1, softWrap = false, style = androidx.compose.ui.text.TextStyle(fontFamily = CinematicThemeEngine.dots, fontSize = s, lineHeight = s, fontWeight = FontWeight.Medium, fontFeatureSettings = "tnum", letterSpacing = s * -.04f, platformStyle = androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = false))) }

