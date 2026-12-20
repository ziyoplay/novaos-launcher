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
    fun `sample hotel response parses`() {
        // Unit tests run with the module directory as working dir.
        val config = parseHotelConfig(File("src/test/resources/hotel_config.json").readText())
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

    @Test
    fun `screensaver settings default to 5 minutes and 23-00 to 07-00`() {
        val config = parseHotelConfig(minimal)
        assertEquals(5, config.screensaverMinutes)
        assertEquals(23 * 60, config.nightFrom)
        assertEquals(7 * 60, config.nightTo)
    }

    @Test
    fun `screensaver settings are read from the config`() {
        val config = parseHotelConfig(minimal.replace("\"wifi\"", """"screensaverMinutes": 10, "nightFrom": "22:30", "nightTo": "06:15", "wifi""""))
        assertEquals(10, config.screensaverMinutes)
        assertEquals(22 * 60 + 30, config.nightFrom)
        assertEquals(6 * 60 + 15, config.nightTo)
    }

    @Test
    fun `night times may have a one-digit hour`() {
        assertEquals(7 * 60, parseHotelConfig(minimal.replace("\"wifi\"", """"nightTo": "7:00", "wifi"""")).nightTo)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `malformed night time fails loudly`() {
        parseHotelConfig(minimal.replace("\"wifi\"", """"nightFrom": "11pm", "wifi""""))
    }

    @Test(expected = IllegalArgumentException::class)
    fun `non-positive screensaver timeout fails loudly`() {
        parseHotelConfig(minimal.replace("\"wifi\"", """"screensaverMinutes": 0, "wifi""""))
    }

    @Test(expected = JSONException::class)
    fun `missing required field fails loudly`() {
        parseHotelConfig(minimal.replace("\"hotelName\": \"H\",", ""))
    }

    @Test
    fun `orders and kitchen hours are read, and an older server means no orders and an open kitchen`() {
        val old = parseHotelConfig(minimal)
        assertTrue(old.orders.isEmpty())
        assertTrue(old.kitchenOpen)
        assertEquals(old.kitchenFrom, old.kitchenTo)
        val config = parseHotelConfig(minimal.replace(
            "\"wifi\"",
            """"kitchenOpen": false, "kitchenFrom": "07:00", "kitchenTo": "23:00",
               "orders": [{"id": 8, "status": "cooking", "due": 1700000000000}, {"id": 7, "status": "new", "due": null}], "wifi"""",
        ))
        assertEquals(listOf(GuestOrder(8, "cooking", 1700000000000), GuestOrder(7, "new", 0)), config.orders)
        assertEquals(false, config.kitchenOpen)
        assertEquals("07:00", config.kitchenFrom)
        assertEquals("23:00", config.kitchenTo)
    }

    @Test
    fun `menu follows the language, an empty translation falls back to Russian`() {
        val menu = parseHotelConfig(minimal.replace(
            "\"wifi\"",
            """"roomService": {"categories": [{"name": "Завтраки", "nameUz": "Nonushta", "nameEn": "", "items": [
                {"id": "1", "name": "Омлет", "nameUz": "", "nameEn": "Omelette", "description": "Три яйца",
                 "descriptionUz": "Uchta tuxum", "descriptionEn": "", "price": 1}]}]}, "wifi"""",
        )).roomService
        fun texts(language: String) = menu.inLanguage(language).categories.single().let { listOf(it.name, it.items[0].name, it.items[0].description) }
        assertEquals(listOf("Завтраки", "Омлет", "Три яйца"), texts("ru"))
        assertEquals(listOf("Nonushta", "Омлет", "Uchta tuxum"), texts("uz"))
        assertEquals(listOf("Завтраки", "Omelette", "Три яйца"), texts("en"))
        assertEquals(texts("en"), texts("de"))
    }
}
