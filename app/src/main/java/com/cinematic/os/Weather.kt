package com.cinematic.os

import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONObject

// Weather data by Open-Meteo.com
data class Weather(val place: String, val temperature: Double, val code: Int, val day: Boolean) {
    val rain get() = code in 51..67 || code in 80..82 || code >= 95
    val label get() = when {
        rain -> "Rain"
        !day -> "Night"
        code <= 1 -> "Sunny"
        else -> "Cloudy"
    }
}

var currentWeather by mutableStateOf<Weather?>(null)

private fun get(url: String): JSONObject {
    val connection = URL(url).openConnection() as HttpURLConnection
    connection.connectTimeout = 10000
    connection.readTimeout = 10000
    try {
        return JSONObject(connection.inputStream.use { it.readBytes().decodeToString() })
    } finally {
        connection.disconnect()
    }
}

const val DEFAULT_WEATHER_API = "https://api.open-meteo.com/v1/forecast"

fun loadWeather(city: String, api: String = DEFAULT_WEATHER_API): Weather {
    require(api.startsWith("https://"))
    // The search only knows place names, so "Dungun Terengganu" is retried as "Dungun"
    val words = city.trim().split(Regex("[,\\s]+"))
    val place = (words.size downTo 1).firstNotNullOfOrNull { n ->
        get("https://geocoding-api.open-meteo.com/v1/search?count=1&name=" + Uri.encode(words.take(n).joinToString(" ")))
            .optJSONArray("results")?.optJSONObject(0)
    } ?: error("Unknown city")
    val now = get("$api?current=temperature_2m,weather_code,is_day" +
        "&latitude=${place.getDouble("latitude")}&longitude=${place.getDouble("longitude")}")
        .getJSONObject("current")
    return Weather(place.getString("name"), now.getDouble("temperature_2m"), now.getInt("weather_code"), now.getInt("is_day") == 1)
}

@Composable
fun WeatherCard(city: String, save: (String) -> Unit) {
    var typed by remember(city) { mutableStateOf(city) }
    var failed by remember { mutableStateOf(false) }
    val factor = LocalPerf.current.updateFactor
    WhileVisible(city to factor) {
        if (city.isBlank()) { currentWeather = null; return@WhileVisible }
        while (true) {
            val result = withContext(Dispatchers.IO) { runCatching { loadWeather(city) } }
            failed = result.isFailure
            result.onSuccess { currentWeather = it }
            delay(30 * 60_000L * factor)
        }
    }
    var editing by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(tr("Weather"), style = MaterialTheme.typography.labelMedium)
        currentWeather?.let {
            Text("${it.temperature}°C", style = MaterialTheme.typography.displaySmall)
            Text("${it.place} · ${tr(it.label)}")
        }
        if (failed) Text(if (malay) "Cuaca tidak dapat dimuatkan. Semak nama bandar dan internet." else "Weather could not load. Check the city name and your connection.")
        if (editing || city.isBlank()) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(typed, { typed = it }, Modifier.weight(1f), label = { Text(tr("Your city")) }, singleLine = true)
            Button({ save(typed.trim()); editing = false }) { Text("OK") }
        } else TextButton({ editing = true }, contentPadding = PaddingValues(0.dp)) { Text(say("Change city", "Tukar bandar")) }
        Text("Open-Meteo.com", style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
fun WeatherSky() {
    val weather = currentWeather ?: return
    val shade = when (weather.label) {
        "Rain" -> Color(0x66081A30)
        "Night" -> Color(0x66020310)
        "Sunny" -> Color(0x22FFC85A)
        else -> Color(0x337A8592)
    }
    var time by remember { mutableFloatStateOf(0f) }
    val perf = LocalPerf.current
    if (weather.rain && perf.moving) WhileVisible(perf.frameMillis) { while (true) { delay(perf.frameMillis); time += perf.frameMillis / 1000f } }
    Canvas(Modifier.fillMaxSize().background(shade)) {
        if (weather.rain) repeat((90 * perf.particleShare).toInt()) {
            val x = (it * 137 % 1000) / 1000f * size.width
            val y = ((it * 89 % 1000) / 1000f + time * .9f) % 1f * size.height
            drawLine(Color(0x44BFE0FF), Offset(x, y), Offset(x, y + 32f), 2f)
        }
    }
}
