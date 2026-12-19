package com.novaos.launcher

import com.sun.net.httpserver.HttpServer
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.net.InetSocketAddress
import java.util.concurrent.CopyOnWriteArrayList

class ServerApiTest {
    @Test fun `APK contains only the editable origin`() {
        val json = JSONObject(File("src/main/assets/hotel_config.json").readText())
        assertEquals(setOf("serverUrl"), json.keys().asSequence().toSet())
        assertEquals(json.getString("serverUrl"), serverOrigin(json.getString("serverUrl")))
        assertEquals("http://10.0.2.2:3000", serverOrigin(" 10.0.2.2:3000/ "))
        assertEquals("https://hotel.local", serverOrigin("https://hotel.local/"))
    }

    @Test fun `reject credentials in addresses and prevent external image requests`() {
        for (s in listOf("", "file:///tmp", "http://user@host", "http://host/?page", "http://host:90000", "http://host/app")) {
            assertTrue(s, runCatching { serverOrigin(s) }.isFailure)
        }
        assertFalse(validPhotoPath("https://elsewhere.test/uploads/image.jpg"))
        assertFalse(validPhotoPath("/uploads/../.env"))
        assertTrue(validPhotoPath("/uploads/a98ee133-c9a0-4ab8-885f-4622296ff311.jpg"))
    }

    @Test fun `parse cached snapshot including timestamps messages menu and hotel lists`() {
        val response = """{
          "stayId":"stay1","hotelName":"Atlas","roomNumber":"202","language":"uz","guestName":"Guest",
          "checkoutDate":"2026-12-21","checkoutTime":"12:00","receptionPhone":"100",
          "keepAccounts":["hotel@example.com"],"wifi":{"ssid":"Guest"},"readThrough":3,
          "messages":[{"id":4,"created":1234567890,"text":"Hello"}],
          "spa":[{"title":"Pool","hours":"09–18","price":100}],
          "city":[{"title":"Park","mapUrl":"https://example.com","distance":"1 km"}],
          "roomService":{"currency":"UZS","categories":[{"name":"Tea","items":[
            {"id":"3","name":"Green","price":1000,"available":false}]}]}
        }"""
        val c = parseSnapshot(response)
        assertEquals("stay1", c.stayId)
        assertEquals("uz", c.language)
        assertEquals("2026-12-21", c.checkoutDate)
        assertEquals("hotel@example.com", c.keepAccounts.single())
        assertEquals(3L, c.readThrough)
        assertEquals(Message("", "Hello", 4L, 1234567890L), c.messages.single())
        assertFalse(c.roomService.categories.single().items.single().available)
        assertEquals("https://example.com", c.city.single().mapUrl)
        assertEquals(100L, c.spa.single().price)
        assertTrue(runCatching { parseSnapshot(response.replace("stay1","")) }.isFailure)
        assertTrue(runCatching { parseSnapshot("{}") }.isFailure)
    }

    @Test fun `pairing and room requests use separate credentials and preserve retries`() {
        val mock = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val requests = CopyOnWriteArrayList<Triple<String,String?,JSONObject>>()
        val token = "x".repeat(43)
        mock.createContext("/") { exchange ->
            val path = exchange.requestURI.path
            val params = JSONObject(exchange.requestBody.bufferedReader().readText())
            requests.add(Triple(path,exchange.requestHeaders.getFirst("Authorization"),params))
            val body = when (path) {
                "/api/pair" -> """{"code":"012345","secret":"secret"}"""
                "/api/pair/claim" -> if (requests.size==2) """{"pending":true}""" else """{"token":"$token"}"""
                "/api/tv/sync" -> """{"stayId":"one"}"""
                else -> """{"id":"order1"}"""
            }.toByteArray()
            exchange.sendResponseHeaders(if (requests.size==7) 401 else 200, body.size.toLong())
            exchange.responseBody.use { it.write(body) }
        }
        mock.start()
        try {
            val api = ServerApi("http://127.0.0.1:${mock.address.port}")
            val pair = api.requestPairing()
            assertEquals("012345", pair.code)
            assertNull(api.claim(pair.secret))
            val key = api.claim(pair.secret)!!
            assertEquals("one", JSONObject(api.sync(key, JSONObject())).getString("stayId"))
            repeat(2) { assertTrue(api.order(key,"one","order1",listOf(Dish("1","Tea","",45000,null) to 2))) }
            assertEquals(401, (assertThrows(ServerError::class.java) { api.sync(key,JSONObject()) }).status)
            assertTrue(requests.take(3).all { it.second==null })
            assertTrue(requests.drop(3).all { it.second=="Bearer $token" })
            assertEquals("secret",requests[1].third.getString("secret"))
            assertEquals(requests[4].third.toString(),requests[5].third.toString())
            assertFalse(requests[4].third.getJSONArray("items").getJSONObject(0).has("price"))
        } finally {
            mock.stop(0)
        }
    }
}
