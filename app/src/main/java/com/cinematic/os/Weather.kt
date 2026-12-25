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
    if (weather.rain && perf.moving) WhileVisible(perf.frameMillis) {
        // Real time, so it neither stops nor slows down while a page scrolls
        var last = android.os.SystemClock.uptimeMillis()
        while (true) { delay(perf.frameMillis); val now = android.os.SystemClock.uptimeMillis(); time += (now - last).coerceAtMost(100) / 1000f; last = now }
    }
    Canvas(Modifier.fillMaxSize().background(shade)) {
        if (weather.rain) repeat((90 * perf.particleShare).toInt()) {
            val x = (it * 137 % 1000) / 1000f * size.width
            val y = ((it * 89 % 1000) / 1000f + time * .9f) % 1f * size.height
            drawLine(Color(0x44BFE0FF), Offset(x, y), Offset(x, y + 32f), 2f)
        }
    }
}
