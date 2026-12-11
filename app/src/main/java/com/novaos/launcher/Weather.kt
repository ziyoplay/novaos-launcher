package com.novaos.launcher

import android.os.SystemClock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.roundToInt

data class WeatherNow(val temperatureC: Int, val code: Int)

private const val CACHE_MS = 30 * 60 * 1000L

/** Key: coordinates; value: elapsedRealtime of the fetch to the result. */
private val cache = ConcurrentHashMap<Pair<Double, Double>, Pair<Long, WeatherNow>>()

/** Current weather from Open-Meteo (no API key); null on any failure so the UI can hide the block. */
suspend fun fetchWeather(place: WeatherPlace): WeatherNow? {
    val key = place.latitude to place.longitude
    cache[key]?.let { (at, weather) -> if (SystemClock.elapsedRealtime() - at < CACHE_MS) return weather }
    val url = String.format(
        Locale.US,
        "https://api.open-meteo.com/v1/forecast?latitude=%.4f&longitude=%.4f&current=temperature_2m,weather_code",
        place.latitude, place.longitude,
    )
    val weather = withContext(Dispatchers.IO) {
        runCatching {
            val connection = URL(url).openConnection() as HttpURLConnection
            connection.connectTimeout = 5000
            connection.readTimeout = 5000
            try {
                parseOpenMeteo(connection.inputStream.bufferedReader().use { it.readText() })
            } finally {
                connection.disconnect()
            }
        }.getOrNull()
    } ?: return null
    cache[key] = SystemClock.elapsedRealtime() to weather
    return weather
}

internal fun parseOpenMeteo(json: String): WeatherNow {
    val current = JSONObject(json).getJSONObject("current")
    return WeatherNow(current.getDouble("temperature_2m").roundToInt(), current.getInt("weather_code"))
}

/** WMO weather interpretation code to an emoji. */
fun weatherSymbol(code: Int): String = when (code) {
    0 -> "☀️"
    1 -> "🌤️"
    2 -> "⛅"
    3 -> "☁️"
    45, 48 -> "🌫️"
    in 51..67 -> "🌧️"
    in 71..77 -> "❄️"
    in 80..82 -> "🌦️"
    85, 86 -> "🌨️"
    in 95..99 -> "⛈️"
    else -> "🌡️"
}
