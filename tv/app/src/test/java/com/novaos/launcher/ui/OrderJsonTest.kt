package com.novaos.launcher.ui

import com.novaos.launcher.Dish
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test

class OrderJsonTest {

    @Test
    fun buildsWebhookBody() {
        val omelette = Dish("b1", "Омлет", "", 45_000, null)
        val coffee = Dish("d2", "Капучино", "", 28_000, null)
        val json = JSONObject(orderJson("101", "Guest", listOf(omelette to 2, coffee to 1), "сум", 0L))

        assertEquals("101", json.getString("room"))
        assertEquals("Guest", json.getString("guest"))
        assertEquals(118_000L, json.getLong("total"))
        assertEquals("сум", json.getString("currency"))
        assertEquals("1970-01-01T00:00:00Z", json.getString("createdAt"))
        val items = json.getJSONArray("items")
        assertEquals(2, items.length())
        val first = items.getJSONObject(0)
        assertEquals("b1", first.getString("id"))
        assertEquals("Омлет", first.getString("name"))
        assertEquals(2, first.getInt("quantity"))
        assertEquals(45_000L, first.getLong("price"))
    }
}
