package com.novaos.launcher

import android.os.SystemClock
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.roundToInt

/** One day of the forecast; [date] is "yyyy-MM-dd" in the place's local time. */
data class DayForecast(val date: String, val code: Int, val maxC: Int, val minC: Int)

data class WeatherNow(
    val temperatureC: Int,
    val code: Int,
    val apparentC: Int = temperatureC,
    val isDay: Boolean = true,
    /** Today's temperature by hour, index = hour 0..23 of the place's local day. */
    val hourly: List<Int> = emptyList(),
    /** Today first, then the following days. */
    val daily: List<DayForecast> = emptyList(),
)

private const val CACHE_MS = 30 * 60 * 1000L

/** Key: coordinates; value: elapsedRealtime of the fetch to the result. */
private val cache = ConcurrentHashMap<Pair<Double, Double>, Pair<Long, WeatherNow>>()

/** Current weather, today's hours and a 3-day forecast from Open-Meteo (no API key); null on any failure so the UI can hide the block. */
suspend fun fetchWeather(place: WeatherPlace): WeatherNow? {
    val key = place.latitude to place.longitude
    cache[key]?.let { (at, weather) -> if (SystemClock.elapsedRealtime() - at < CACHE_MS) return weather }
    val url = String.format(
        Locale.US,
        "https://api.open-meteo.com/v1/forecast?latitude=%.4f&longitude=%.4f" +
            "&current=temperature_2m,apparent_temperature,weather_code,is_day" +
            "&hourly=temperature_2m&daily=weather_code,temperature_2m_max,temperature_2m_min" +
            "&timezone=auto&forecast_days=4",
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
    val root = JSONObject(json)
    val current = root.getJSONObject("current")
    val temperature = current.getDouble("temperature_2m").roundToInt()
    val daily = root.optJSONObject("daily")?.let { d ->
        val dates = d.getJSONArray("time")
        List(dates.length()) {
            DayForecast(dates.getString(it), d.getJSONArray("weather_code").getInt(it), d.degrees("temperature_2m_max", it), d.degrees("temperature_2m_min", it))
        }
    }.orEmpty()
    // With timezone=auto the hours are local: today's are the ones dated like the first forecast day.
    val today = daily.firstOrNull()?.date
    val hourly = root.optJSONObject("hourly")?.let { h ->
        val times = h.getJSONArray("time")
        (0 until times.length()).filter { today != null && times.getString(it).startsWith(today) }.map { h.degrees("temperature_2m", it) }
    }.orEmpty()
    return WeatherNow(
        temperatureC = temperature,
        code = current.getInt("weather_code"),
        apparentC = if (current.has("apparent_temperature")) current.getDouble("apparent_temperature").roundToInt() else temperature,
        isDay = current.optInt("is_day", 1) == 1,
        hourly = hourly,
        daily = daily,
    )
}

private fun JSONObject.degrees(key: String, index: Int) = getJSONArray(key).getDouble(index).roundToInt()

/** "+4°", "−1°" (a true minus sign) or "0°", as in the screensaver mockups. */
fun formatDegrees(celsius: Int): String = when {
    celsius > 0 -> "+$celsius°"
    celsius < 0 -> "−${-celsius}°"
    else -> "0°"
}

/** WMO weather interpretation code to a line icon; a clear sky shows the moon at night. */
@DrawableRes
fun weatherIcon(code: Int, isDay: Boolean = true): Int = when (code) {
    0, 1 -> if (isDay) R.drawable.ic_wx_sun else R.drawable.ic_wx_moon
    2 -> if (isDay) R.drawable.ic_wx_partly else R.drawable.ic_wx_cloud
    45, 48 -> R.drawable.ic_wx_fog
    in 51..67, in 80..82 -> R.drawable.ic_wx_rain
    in 71..77, 85, 86 -> R.drawable.ic_wx_snow
    in 95..99 -> R.drawable.ic_wx_storm
    else -> R.drawable.ic_wx_cloud
}

/** WMO weather interpretation code to a short description ("Ясно", "Дождь"...). */
@StringRes
fun weatherDescription(code: Int): Int = when (code) {
    0 -> R.string.wx_clear
    1 -> R.string.wx_mostly_clear
    2 -> R.string.wx_partly_cloudy
    45, 48 -> R.string.wx_fog
    in 51..57 -> R.string.wx_drizzle
    in 61..67, in 80..82 -> R.string.wx_rain
    in 71..77, 85, 86 -> R.string.wx_snow
    in 95..99 -> R.string.wx_storm
    else -> R.string.wx_overcast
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
