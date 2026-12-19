package com.novaos.launcher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WeatherTest {

    @Test
    fun `parses open-meteo current weather`() {
        val response = """
            {"latitude":41.3,"longitude":69.25,"generationtime_ms":0.031,"utc_offset_seconds":0,
             "timezone":"GMT","timezone_abbreviation":"GMT","elevation":457.0,
             "current_units":{"time":"iso8601","interval":"seconds","temperature_2m":"°C","weather_code":"wmo code"},
             "current":{"time":"2026-12-08T12:00","interval":900,"temperature_2m":7.6,"weather_code":3}}
        """.trimIndent()
        assertEquals(WeatherNow(8, 3), parseOpenMeteo(response))
    }

    @Test
    fun `parses feels like, day flag, today's hours and the forecast`() {
        // Two local days of hours: only the first 24 (today) are kept.
        val hours = (0 until 48).joinToString(",") { "\"2026-12-${if (it < 24) 11 else 12}T%02d:00\"".format(it % 24) }
        val temps = (0 until 48).joinToString(",") { "${it - 2}.4" }
        val response = """
            {"timezone":"Asia/Tashkent",
             "current":{"time":"2026-12-11T23:30","temperature_2m":-0.6,"apparent_temperature":-3.5,"weather_code":0,"is_day":0},
             "hourly":{"time":[$hours],"temperature_2m":[$temps]},
             "daily":{"time":["2026-12-11","2026-12-12","2026-12-13","2026-12-14"],
                      "weather_code":[0,0,3,61],
                      "temperature_2m_max":[9.2,7.1,5.0,3.4],
                      "temperature_2m_min":[-1.4,-1.0,0.2,-2.0]}}
        """.trimIndent()
        val weather = parseOpenMeteo(response)
        assertEquals(-1, weather.temperatureC)
        assertEquals(-3, weather.apparentC)
        assertFalse(weather.isDay)
        assertEquals(24, weather.hourly.size)
        assertEquals(-2, weather.hourly[0])
        assertEquals(21, weather.hourly[23])
        assertEquals(
            listOf(
                DayForecast("2026-12-11", 0, 9, -1),
                DayForecast("2026-12-12", 0, 7, -1),
                DayForecast("2026-12-13", 3, 5, 0),
                DayForecast("2026-12-14", 61, 3, -2),
            ),
            weather.daily,
        )
    }

    @Test
    fun `older responses without the new blocks still parse`() {
        val weather = parseOpenMeteo("""{"current":{"temperature_2m":4.0,"weather_code":1}}""")
        assertEquals(4, weather.apparentC)
        assertTrue(weather.isDay)
        assertTrue(weather.hourly.isEmpty())
        assertTrue(weather.daily.isEmpty())
    }

    @Test
    fun `degrees are signed like the mockups`() {
        assertEquals("+4°", formatDegrees(4))
        assertEquals("−1°", formatDegrees(-1))
        assertEquals("0°", formatDegrees(0))
    }

    @Test
    fun `clear sky shows the moon at night`() {
        assertEquals(R.drawable.ic_wx_sun, weatherIcon(0, isDay = true))
        assertEquals(R.drawable.ic_wx_moon, weatherIcon(0, isDay = false))
        assertEquals(R.drawable.ic_wx_rain, weatherIcon(81))
        assertEquals(R.drawable.ic_wx_snow, weatherIcon(86))
        assertEquals(R.string.wx_storm, weatherDescription(95))
    }

    @Test
    fun `days after today skip a forecast day that has already begun`() {
        val days = listOf("2026-12-11", "2026-12-12", "2026-12-13").map { DayForecast(it, 0, 5, 0) }
        val weather = WeatherNow(4, 0, daily = days)
        // Fetched on the 11th, read after midnight on the 12th: "tomorrow" is the 13th, not the 12th.
        assertEquals(listOf("2026-12-13"), weather.daysAfter("2026-12-12").map { it.date })
        assertEquals(2, weather.daysAfter("2026-12-11").size)
    }
}
