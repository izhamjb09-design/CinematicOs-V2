package com.cinematic.os

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

@Composable
private fun Module(vp: Vp, key: String, title: String, save: (String) -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                TextButton({ save(vp.reset(key)) }) { Text(say("Default", "Asal")) }
                Switch(vp.on("$key.on"), { save(vp.with("$key.on" to it)) })
            }
            content()
        }
    }
}

@Composable
private fun Picks(names: List<String>, selected: Int, pick: (Int) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState(), flingBehavior = rememberGlide()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        names.forEachIndexed { i, name -> FilterChip(selected == i, { pick(i) }, { Text(name) }) }
    }
}

@Composable
private fun Swatches(selected: Long, pick: (Long) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState(), flingBehavior = rememberGlide()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        listOf(0xFF8AB4F8, 0xFF7AA2FF, 0xFFFF9E6B, 0xFF5EE0A8, 0xFFC58CFF, 0xFFF4C95D, 0xFFF2B5A7, 0xFF3B2A6B, 0xFF0C4A3A, 0xFF5A2A3A).forEach { c ->
            Box(Modifier.size(36.dp).clip(CircleShape).background(Color(c)).clickable { pick(c) }, contentAlignment = Alignment.Center) {
                if (c == selected) Text("✓", color = Color.Black)
            }
        }
    }
}

@Composable
private fun Toggle(label: String, value: Boolean, change: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) { Text(label, Modifier.weight(1f)); Switch(value, { SoundEngine.play(if (it) Fx.ON else Fx.OFF); change(it) }) }
}

@Composable
fun VisualCenter(vp: Vp, wall: String, city: String, save: (String) -> Unit, setCity: (String) -> Unit,
                 pickWall: () -> Unit, show: (String) -> Unit, close: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    BackHandler(onBack = close)
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background.copy(alpha = .76f), contentColor = MaterialTheme.colorScheme.onBackground) {
        Column(Modifier.windowInsetsPadding(WindowInsets.displayCutout).padding(horizontal = 24.dp).smoothScroll(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(say("CINEMATICOS VISUAL & PRODUCTIVITY CENTER", "PUSAT VISUAL & PRODUKTIVITI CINEMATICOS"), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                TextButton(close) { Text(tr("Close")) }
            }
            Text(say("A. Visual Settings", "A. Tetapan Visual"), style = MaterialTheme.typography.titleLarge)
            Module(vp, "depth", say("Live Depth Wallpaper", "Kertas Dinding Kedalaman"), save) {
                Picks(listOf(say("Mountains", "Gunung"), say("City", "Bandar"), say("Space", "Angkasa"), say("My picture", "Gambar saya")), vp.num("depth.scene", 0)) { save(vp.with("depth.scene" to it)) }
                if (vp.num("depth.scene", 0) == 3) OutlinedButton(pickWall) { Text(say("Choose picture", "Pilih gambar")) }
                Text(say("Parallax", "Paralaks"))
                Slider(vp.num("depth.amt", 50).toFloat(), { save(vp.with("depth.amt" to it.toInt())) }, valueRange = 0f..100f)
                Toggle(say("Animation and touch movement", "Animasi dan gerakan sentuhan"), vp.on("depth.move", true)) { save(vp.with("depth.move" to it)) }
            }
            Module(vp, "light", say("Dynamic Ambient Lighting", "Pencahayaan Ambien"), save) {
                Swatches(vp.color("light.color", 0xFF7AA2FF)) { save(vp.with("light.color" to it)) }
                Text(say("Intensity", "Keamatan"))
                Slider(vp.num("light.amt", 60).toFloat(), { save(vp.with("light.amt" to it.toInt())) }, valueRange = 0f..100f)
                Toggle(say("Animated", "Bergerak"), vp.on("light.pulse")) { save(vp.with("light.pulse" to it)) }
            }
            Module(vp, "weather", say("Animated Weather Background", "Latar Cuaca Animasi"), save) {
                val modes = listOf("live", "sunny", "cloudy", "rain", "storm", "snow", "night")
                Picks(listOf(say("Live", "Langsung"), say("Sunny", "Cerah"), say("Cloudy", "Mendung"), say("Rain", "Hujan"), say("Storm", "Ribut"), say("Snow", "Salji"), say("Night", "Malam")),
                    modes.indexOf(vp.text("weather.mode", "live"))) { save(vp.with("weather.mode" to modes[it])) }
                if (vp.text("weather.mode", "live") == "live") {
                    var typed by remember(city) { mutableStateOf(city) }
                    var api by remember { mutableStateOf(vp.text("weather.api", DEFAULT_WEATHER_API)) }
                    OutlinedTextField(typed, { typed = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text(tr("Your city")) })
                    OutlinedTextField(api, { api = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("API (Open-Meteo)") })
                    Button({ setCity(typed.trim()); save(vp.with("weather.api" to api.trim().ifEmpty { DEFAULT_WEATHER_API })) }) { Text(say("Save", "Simpan")) }
                    Text(currentWeather?.let { "${it.place}: ${it.temperature}°C · Open-Meteo.com" }
                        ?: say("No live data (no city, offline or loading). The original background is kept.", "Tiada data langsung (tiada bandar, luar talian atau sedang dimuat). Latar asal dikekalkan."))
                } else Text(say("This is a preview scene, not the real weather.", "Ini adegan pratonton, bukan cuaca sebenar."))
            }
            Module(vp, "motion", say("Fluid Window Animation", "Animasi Tetingkap"), save) {
                Picks(listOf(say("Scale", "Skala"), say("Fade", "Pudar"), say("Slide", "Luncur")), vp.num("motion.style", 0)) { save(vp.with("motion.style" to it)) }
                Picks(listOf(say("Slow", "Perlahan"), "Normal", say("Fast", "Laju")), vp.num("motion.speed", 1)) { save(vp.with("motion.speed" to it)) }
                Toggle(say("Reduced motion", "Kurangkan gerakan"), vp.on("motion.reduce")) { save(vp.with("motion.reduce" to it)) }
                OutlinedButton({ show("tools") }) { Text(say("Preview a window", "Pratonton tetingkap")) }
            }
            Module(vp, "color", say("Adaptive Color Engine", "Enjin Warna Adaptif"), save) {
                Text(say("Accent", "Aksen"))
                Swatches(vp.color("color.a", 0xFF8AB4F8)) { save(vp.with("color.a" to it)) }
                Text(say("Panels and background", "Panel dan latar"))
                Swatches(vp.color("color.b", 0xFF3B2A6B)) { save(vp.with("color.b" to it)) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton({
                        scope.launch {
                            val picked = if (wall.isNotEmpty()) coloursFrom(context, wall)
                                else sceneSky(vp.num("depth.scene", 0)).let { (top, bottom) -> bottom.toArgbLong() to top.toArgbLong() }
                            if (picked != null) save(vp.with("color.a" to picked.first, "color.b" to picked.second, "color.on" to true))
                        }
                    }) { Text(say("From wallpaper", "Dari wallpaper")) }
                    OutlinedButton({ save(vp.with("color.on" to false)) }) { Text(say("Original colours", "Warna asal")) }
                }
            }
            Text(say("B. Productivity Settings", "B. Tetapan Produktiviti"), style = MaterialTheme.typography.titleLarge)
            Module(vp, "notes", say("Quick Notes", "Nota Pantas"), save) {
                Text(say("Colour for new notes", "Warna nota baharu"))
                Swatches(vp.color("notes.color", 0xFF7AA2FF)) { save(vp.with("notes.color" to it)) }
                OutlinedButton({ show("notes") }, enabled = vp.on("notes.on")) { Text(say("Open", "Buka")) }
            }
            listOf("tools" to say("Universal Mini Tools", "Alatan Mini"), "clip" to say("Smart Clipboard", "Papan Klip Pintar"),
                "pins" to say("App Pinning", "Semat Aplikasi")).forEach { (key, title) ->
                Module(vp, key, title, save) { OutlinedButton({ show(key) }, enabled = vp.on("$key.on")) { Text(say("Open", "Buka")) } }
            }
            Module(vp, "tasks", say("Recent apps", "App terkini"), save) {
                Text(say("Depth", "Kedalaman"))
                Slider(vp.num("tasks.depth", 50).toFloat(), { save(vp.with("tasks.depth" to it.toInt())) }, valueRange = 0f..100f)
                OutlinedButton({ show("tasks") }) { Text(say("Open", "Buka")) }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}
