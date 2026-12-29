package com.cinematic.os

import android.media.AudioManager
import android.media.ToneGenerator
import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.delay

/** Held outside the window so a stopwatch or timer keeps counting after it is closed. */
object ToolClock {
    var stopwatchStart by mutableLongStateOf(0L)
    var stopwatchSaved by mutableLongStateOf(0L)
    var timerEnd by mutableLongStateOf(0L)
    var timerLeft by mutableLongStateOf(300_000L)
    fun stopwatch(now: Long) = stopwatchSaved + if (stopwatchStart > 0) now - stopwatchStart else 0
    fun timer(now: Long) = if (timerEnd > 0) (timerEnd - now).coerceAtLeast(0) else timerLeft
}

/** Placed in the launcher itself, so the timer can beep while the window is closed. */
@Composable
fun TimerAlarm() {
    val end = ToolClock.timerEnd
    if (end > 0) LaunchedEffect(end) {
        delay((end - SystemClock.elapsedRealtime()).coerceAtLeast(0))
        ToolClock.timerEnd = 0
        ToolClock.timerLeft = 0
        runCatching {
            val tone = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 90)
            tone.startTone(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 1500)
            delay(1600)
            tone.release()
        }
    }
}

private fun clock(ms: Long) = "%d:%02d".format(ms / 60000, ms / 1000 % 60)

@Composable
private fun Calculator() {
    var input by rememberSaveable { mutableStateOf("") }
    var error by rememberSaveable { mutableStateOf(false) }
    Text(if (error) say("Error", "Ralat") else input.ifEmpty { "0" }, Modifier.fillMaxWidth(), textAlign = TextAlign.End, style = MaterialTheme.typography.headlineLarge)
    listOf("C ( ) /", "7 8 9 *", "4 5 6 -", "1 2 3 +", "0 . ⌫ =").forEach { row ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            row.split(" ").forEach { key ->
                FilledTonalButton({
                    error = false
                    when (key) {
                        "C" -> input = ""
                        "⌫" -> input = input.dropLast(1)
                        "=" -> solve(input).let { if (it == null) { error = true; input = "" } else input = number(it) }
                        else -> input += key
                    }
                }, Modifier.weight(1f), contentPadding = PaddingValues(0.dp)) { Text(key) }
            }
        }
    }
}

@Composable
fun Stopwatch(timer: Boolean) {
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    var minutes by rememberSaveable { mutableStateOf("") }
    WhileVisible(timer) { while (true) { now = SystemClock.elapsedRealtime(); delay(100) } }
    val value = if (timer) ToolClock.timer(now) else ToolClock.stopwatch(now)
    val running = if (timer) ToolClock.timerEnd > 0 else ToolClock.stopwatchStart > 0
    Text(if (timer) clock(value + 999) else clock(value) + ".${value % 1000 / 100}", Modifier.fillMaxWidth(), textAlign = TextAlign.Center,
        style = MaterialTheme.typography.displayMedium)
    if (timer) {
        fun set(ms: Long) { ToolClock.timerEnd = 0; ToolClock.timerLeft = ms }
        Row(Modifier.horizontalScroll(rememberScrollState(), flingBehavior = rememberGlide())) { listOf(1, 5, 10, 25).forEach { m -> TextButton({ set(m * 60_000L) }) { Text("$m min") } } }
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(minutes, { minutes = it.filter(Char::isDigit).take(3) }, Modifier.width(110.dp), singleLine = true,
                label = { Text("min") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
            TextButton({ minutes.toLongOrNull()?.takeIf { it > 0 }?.let { set(it * 60_000) } }) { Text(say("Set", "Tetapkan")) }
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button({
            val t = SystemClock.elapsedRealtime()
            if (timer) {
                if (running) { ToolClock.timerLeft = ToolClock.timer(t); ToolClock.timerEnd = 0 }
                else if (ToolClock.timerLeft > 0) ToolClock.timerEnd = t + ToolClock.timerLeft
            } else if (running) { ToolClock.stopwatchSaved = ToolClock.stopwatch(t); ToolClock.stopwatchStart = 0 }
            else ToolClock.stopwatchStart = t
            now = t
        }) { Text(if (running) say("Pause", "Jeda") else say("Start", "Mula")) }
        if (!timer) OutlinedButton({ ToolClock.stopwatchStart = 0; ToolClock.stopwatchSaved = 0 }) { Text(say("Reset", "Set semula")) }
    }
}

@Composable
private fun Choice(value: String, options: List<String>, pick: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        OutlinedButton({ open = true }) { Text(value) }
        DropdownMenu(open, { open = false }) { options.forEach { DropdownMenuItem({ Text(it) }, { pick(it); open = false }) } }
    }
}

@Composable
private fun Converter() {
    var value by rememberSaveable { mutableStateOf("1") }
    var from by rememberSaveable { mutableStateOf("m") }
    var to by rememberSaveable { mutableStateOf("ft") }
    val groups = listOf(lengthUnits.keys.toList(), weightUnits.keys.toList(), temperatureUnits)
    val units = groups.first { from in it }
    Row {
        listOf(say("Length", "Panjang"), say("Weight", "Berat"), say("Temperature", "Suhu")).forEachIndexed { i, name ->
            TextButton({ from = groups[i][0]; to = groups[i][1] }) { Text(name) }
        }
    }
    OutlinedTextField(value, { value = it }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Choice(from, units) { from = it }; Text("  →  "); Choice(to, units) { to = it }
    }
    val result = value.toDoubleOrNull()?.takeIf { it.isFinite() }?.let { number(convert(it, from, to)) + " " + to }
    Text(result ?: "—", style = MaterialTheme.typography.headlineMedium)
}

@Composable
private fun Calendar() {
    var offset by rememberSaveable { mutableIntStateOf(0) }
    val today = LocalDate.now()
    val month = YearMonth.from(today).plusMonths(offset.toLong())
    Row(verticalAlignment = Alignment.CenterVertically) {
        TextButton({ offset-- }) { Text("‹") }
        Text(month.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale(if (malay) "ms" else "en"))))
        TextButton({ offset++ }) { Text("›") }
    }
    val days = if (malay) listOf("A", "I", "S", "R", "K", "J", "S") else listOf("S", "M", "T", "W", "T", "F", "S")
    val cells = days + List(month.atDay(1).dayOfWeek.value % 7) { "" } + (1..month.lengthOfMonth()).map(Int::toString)
    cells.chunked(7).forEach { week ->
        Row(Modifier.fillMaxWidth()) {
            for (i in 0..6) {
                val cell = week.getOrElse(i) { "" }
                val isToday = offset == 0 && cell == today.dayOfMonth.toString()
                Text(cell, Modifier.weight(1f).clip(RoundedCornerShape(8.dp))
                    .background(if (isToday) MaterialTheme.colorScheme.primaryContainer else androidx.compose.ui.graphics.Color.Transparent).padding(vertical = 6.dp),
                    textAlign = TextAlign.Center)
            }
        }
    }
}

@Composable
private fun WorldClock() {
    var tick by remember { mutableIntStateOf(0) }
    WhileVisible(Unit) { while (true) { delay(1000); tick++ } }
    val format = DateTimeFormatter.ofPattern("EEE HH:mm", Locale(if (malay) "ms" else "en"))
    key(tick / 10) {
        listOf("Kuala Lumpur" to "Asia/Kuala_Lumpur", "Tokyo" to "Asia/Tokyo", "London" to "Europe/London",
            "New York" to "America/New_York", "Dubai" to "Asia/Dubai", "Sydney" to "Australia/Sydney").forEach { (name, zone) ->
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                Text(name, Modifier.weight(1f)); Text(ZonedDateTime.now(ZoneId.of(zone)).format(format))
            }
        }
    }
}

@Composable
fun ColumnScope.MiniTools() {
    var tool by rememberSaveable { mutableIntStateOf(0) }
    Row(Modifier.horizontalScroll(rememberScrollState(), flingBehavior = rememberGlide()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf(say("Calculator", "Kalkulator"), say("Stopwatch", "Jam randik"), say("Timer", "Pemasa"), say("Converter", "Penukar"),
            say("Calendar", "Kalendar"), say("World clock", "Jam dunia")).forEachIndexed { i, name -> FilterChip(tool == i, { tool = i }, { Text(name) }) }
    }
    Column(Modifier.weight(1f).smoothScroll(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        when (tool) { 0 -> Calculator(); 1 -> Stopwatch(false); 2 -> Stopwatch(true); 3 -> Converter(); 4 -> Calendar(); else -> WorldClock() }
    }
}
