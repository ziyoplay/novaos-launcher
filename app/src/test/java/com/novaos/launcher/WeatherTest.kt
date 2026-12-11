package com.novaos.launcher

import org.junit.Assert.assertEquals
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
    fun `maps wmo codes to symbols`() {
        assertEquals("☀️", weatherSymbol(0))
        assertEquals("⛈️", weatherSymbol(95))
        assertEquals("🌨️", weatherSymbol(86))
    }
}
