package com.novaos.launcher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class SetupTest {

    private val json = parseHotelConfig(
        """
        {
          "hotelName": "Json Hotel", "roomNumber": "101", "guestName": "G",
          "checkoutTime": "12:00", "receptionPhone": "0",
          "wifi": { "ssid": "Net", "password": "secret", "security": "WPA" },
          "playlistUrl": "http://x/p.m3u",
          "spa": [ { "title": "Pool" } ]
        }
        """.trimIndent(),
    )

    private val setup = Setup("Wizard Hotel", "305", "Anna", "11:00", "+998", "Guest", "", OPEN_WIFI, 10)

    @Test
    fun `wizard values override the json, the rest is kept`() {
        val config = json.withSetup(setup)
        assertEquals("Wizard Hotel", config.hotelName)
        assertEquals("305", config.roomNumber)
        assertEquals("Anna", config.guestName)
        assertEquals("11:00", config.checkoutTime)
        assertEquals("+998", config.receptionPhone)
        assertEquals(Wifi("Guest", "", OPEN_WIFI), config.wifi)
        assertEquals(10, config.screensaverMinutes)
        assertEquals("http://x/p.m3u", config.playlistUrl)
        assertEquals(json.spa, config.spa)
        assertEquals(json.roomService, config.roomService)
        assertSame(json, json.withSetup(null))
    }

    @Test
    fun `config round-trips through the wizard`() {
        assertEquals(json, json.withSetup(json.toSetup()))
    }

    @Test
    fun `the wizard starts from the config's screensaver timeout`() {
        assertEquals(5, json.toSetup().screensaverMinutes)
        assertEquals(15, json.copy(screensaverMinutes = 15).toSetup().screensaverMinutes)
    }

    @Test
    fun `normalized trims and drops the password of an open network`() {
        val n = Setup(" H ", " 1 ", " G ", " 12:00 ", " 0 ", " Net ", " p ", OPEN_WIFI).normalized()
        assertEquals(Setup("H", "1", "G", "12:00", "0", "Net", "", OPEN_WIFI), n)
        assertEquals(" p ", Setup("H", "1", "G", "12:00", "0", "Net", " p ", "WPA").normalized().wifiPassword)
    }

    @Test
    fun `checkout and pin formats`() {
        assertTrue(isValidCheckout("00:00"))
        assertTrue(isValidCheckout("23:59"))
        assertFalse(isValidCheckout("24:00"))
        assertFalse(isValidCheckout("9:00"))
        assertFalse(isValidCheckout("12-00"))
        assertTrue(isValidPin("0123"))
        assertFalse(isValidPin("123"))
        assertFalse(isValidPin("12a4"))
    }

    @Test
    fun `pin hash verifies only the same pin and is salted`() {
        val stored = hashPin("1234")
        assertTrue(verifyPin("1234", stored))
        assertFalse(verifyPin("1235", stored))
        assertNotEquals(stored, hashPin("1234"))
        assertFalse(verifyPin("1234", null))
        assertFalse(verifyPin("1234", "garbage"))
        assertFalse(verifyPin("1234", "zz:00"))
    }

    @Test
    fun `pin lock engages after five failures for thirty seconds`() {
        val lock = PinLock()
        repeat(4) { lock.fail(0) }
        assertEquals(0L, lock.remaining(0))
        lock.fail(0)
        assertEquals(30_000L, lock.remaining(0))
        assertEquals(0L, lock.remaining(30_000))
    }
}
