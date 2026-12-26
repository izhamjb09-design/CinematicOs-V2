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
class HourWeather(val hour: Int, val temperature: Double, val code: Int, val day: Boolean)
class DayWeather(val date: java.time.LocalDate, val code: Int, val low: Double, val high: Double, val rise: String, val set: String)
data class Weather(val place: String, val temperature: Double, val code: Int, val day: Boolean, val hours: List<HourWeather> = emptyList(), val days: List<DayWeather> = emptyList()) {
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
    val all = get("$api?current=temperature_2m,weather_code,is_day&hourly=temperature_2m,weather_code,is_day&daily=weather_code,temperature_2m_max,temperature_2m_min,sunrise,sunset&forecast_days=5&timezone=auto" +
        "&latitude=${place.getDouble("latitude")}&longitude=${place.getDouble("longitude")}")
    val now = all.getJSONObject("current")
    // What comes next is only for some widgets, so a service that does not know it still gives the weather of now
    val hours = runCatching { all.getJSONObject("hourly").let { h -> val t = h.getJSONArray("time"); val from = now.getString("time").take(13)
        val first = (0 until t.length()).first { t.getString(it).take(13) >= from }
        (first until minOf(first + 6, t.length())).map { i -> HourWeather(t.getString(i).substring(11, 13).toInt(), h.getJSONArray("temperature_2m").getDouble(i), h.getJSONArray("weather_code").getInt(i), h.getJSONArray("is_day").getInt(i) == 1) } } }.getOrDefault(emptyList())
    val days = runCatching { all.getJSONObject("daily").let { d -> val t = d.getJSONArray("time"); (0 until t.length()).map { i -> DayWeather(java.time.LocalDate.parse(t.getString(i)), d.getJSONArray("weather_code").getInt(i), d.getJSONArray("temperature_2m_min").getDouble(i), d.getJSONArray("temperature_2m_max").getDouble(i), d.getJSONArray("sunrise").getString(i).takeLast(5), d.getJSONArray("sunset").getString(i).takeLast(5)) } } }.getOrDefault(emptyList())
    return Weather(place.getString("name"), now.getDouble("temperature_2m"), now.getInt("weather_code"), now.getInt("is_day") == 1, hours, days)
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
        while (true) { beat(perf.pause()); val now = android.os.SystemClock.uptimeMillis(); time += (now - last).coerceAtMost(100) / 1000f; last = now }
    }
    Canvas(Modifier.fillMaxSize().background(shade)) {
        if (weather.rain) repeat((90 * perf.particleShare).toInt()) {
            val x = (it * 137 % 1000) / 1000f * size.width
            val y = ((it * 89 % 1000) / 1000f + time * .9f) % 1f * size.height
            drawLine(Color(0x44BFE0FF), Offset(x, y), Offset(x, y + 32f), 2f)
        }
    }
}
