package com.novaos.launcher

import org.junit.Assert.assertEquals
import org.junit.Test

class WifiQrTest {

    @Test
    fun `wpa payload`() {
        assertEquals("WIFI:T:WPA;S:Hotel_WiFi;P:change-me;;", wifiQrPayload(Wifi("Hotel_WiFi", "change-me", "wpa2")))
    }

    @Test
    fun `wep payload`() {
        assertEquals("WIFI:T:WEP;S:Old;P:12345;;", wifiQrPayload(Wifi("Old", "12345", "WEP")))
    }

    @Test
    fun `special characters are escaped`() {
        assertEquals(
            """WIFI:T:WPA;S:My\;Net\,1;P:a\:b\\c\"d;;""",
            wifiQrPayload(Wifi("My;Net,1", """a:b\c"d""", "WPA3")),
        )
    }

    @Test
    fun `empty password or open network is nopass`() {
        assertEquals("WIFI:T:nopass;S:Guest;;", wifiQrPayload(Wifi("Guest", "", "WPA")))
        assertEquals("WIFI:T:nopass;S:Guest;;", wifiQrPayload(Wifi("Guest", "ignored", "Open")))
    }
}
