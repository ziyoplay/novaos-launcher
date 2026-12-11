package com.novaos.launcher

import org.json.JSONException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class HotelConfigTest {

    private val minimal = """
        {
          "hotelName": "H", "roomNumber": "101", "guestName": "G",
          "checkoutTime": "12:00", "receptionPhone": "0",
          "wifi": { "ssid": "Net" }
        }
    """.trimIndent()

    @Test
    fun `bundled sample config parses`() {
        // Unit tests run with the module directory as working dir.
        val config = parseHotelConfig(File("src/main/assets/hotel_config.json").readText())
        assertEquals("Hotel_WiFi", config.wifi.ssid)
        assertTrue(config.roomService.categories.isNotEmpty())
        assertTrue(config.today.isNotEmpty())
        assertTrue(config.weather != null)
    }

    @Test
    fun `optional fields default to empty or null`() {
        val config = parseHotelConfig(minimal)
        assertEquals("", config.wifi.password)
        assertEquals("WPA", config.wifi.security)
        assertNull(config.logo)
        assertNull(config.weather)
        assertNull(config.playlistUrl)
        assertNull(config.webhookUrl)
        assertTrue(config.messages.isEmpty())
        assertTrue(config.today.isEmpty())
        assertTrue(config.roomService.categories.isEmpty())
        assertTrue(config.spa.isEmpty())
    }

    @Test
    fun `json null and blank strings mean not set`() {
        val config = parseHotelConfig(minimal.replace("\"wifi\"", "\"logo\": null, \"webhookUrl\": \"  \", \"wifi\""))
        assertNull(config.logo)
        assertNull(config.webhookUrl)
    }

    @Test
    fun `menu items get prices and fallback ids`() {
        val json = minimal.replace(
            "\"wifi\"",
            """"roomService": {"currency": "UZS", "categories": [{"name": "Drinks", "items": [
                {"name": "Tea", "price": 18000},
                {"id": "c1", "name": "Coffee", "price": 28000, "image": "img/coffee.jpg"}
            ]}]}, "wifi"""",
        )
        val items = parseHotelConfig(json).roomService.categories.single().items
        assertEquals("Drinks/Tea", items[0].id)
        assertEquals(18000L, items[0].price)
        assertEquals("c1", items[1].id)
        assertEquals("img/coffee.jpg", items[1].image)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `fractional price fails loudly instead of being truncated`() {
        parseHotelConfig(minimal.replace("\"wifi\"", """"roomService": {"categories": [{"name": "D", "items": [{"name": "Tea", "price": 9.90}]}]}, "wifi""""))
    }

    @Test(expected = JSONException::class)
    fun `missing required field fails loudly`() {
        parseHotelConfig(minimal.replace("\"hotelName\": \"H\",", ""))
    }
}
