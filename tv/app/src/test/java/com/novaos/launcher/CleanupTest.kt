package com.novaos.launcher

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class CleanupTest {
    private class PowerCut : RuntimeException()

    private class MemoryStore : CleanupStore {
        var state = CleanupState()
        override fun load() = state
        override fun save(state: CleanupState) { this.state = state }
    }

    private class FakeTv(override var owner: Boolean = true) : CleanupDevice {
        val accounts = mutableListOf(Cleaner.GOOGLE to "guest@gmail.com", "com.hotel" to "desk@hotel.uz")
        val apps = mutableMapOf("youtube" to "YouTube", "netflix" to "Netflix")
        val stubborn = mutableSetOf<String>()
        val lockedTypes = mutableSetOf<String>()
        var listingFails = false
        val cleared = mutableListOf<String>()
        var resets = 0
        var powerCut = false

        override fun accounts(): List<Pair<String, String>> {
            if (listingFails) throw SecurityException()
            return accounts.toList()
        }
        override fun removeAccount(type: String, name: String) {
            if (type in lockedTypes) throw SecurityException()
            accounts.remove(type to name)
        }
        override fun apps() = apps.toMap()
        override fun clearApp(packageName: String): Boolean {
            if (packageName in stubborn) return false
            cleared += packageName
            return true
        }
        override fun resetOwnData() {
            if (powerCut) throw PowerCut() // the last step, so everything before it has run
            resets++
        }
    }

    private fun snapshot(stay: String, guest: String = "", keep: List<String> = listOf("desk@hotel.uz")) = parseSnapshot(
        JSONObject("""{"hotelName":"H","roomNumber":"202","checkoutTime":"12:00","receptionPhone":"0","wifi":{"ssid":"N"}}""")
            .put("stayId", stay).put("guestName", guest).put("keepAccounts", JSONArray(keep)).toString(),
    )

    @Test
    fun `cleans once per stay, a check-in does not clean again`() {
        val tv = FakeTv()
        val store = MemoryStore()
        val cleaner = Cleaner(store, tv)
        assertTrue(cleaner.onSnapshot(snapshot("s1")))
        assertFalse(cleaner.onSnapshot(snapshot("s1")))
        assertFalse(cleaner.onSnapshot(snapshot("s1", guest = "Anna")))
        assertEquals(1, tv.resets)
        assertEquals(listOf("youtube", "netflix"), tv.cleared)
        assertEquals(listOf("com.hotel" to "desk@hotel.uz"), tv.accounts) // on the keep list
        assertEquals("s1", store.state.cleaned)
        val report = cleaner.report("s1")!!
        assertEquals("clean", report.getString("status"))
        assertEquals(0, report.getJSONArray("failedApps").length())
        assertEquals("", report.getString("account"))
    }

    @Test
    fun `a TV switched off through several checkouts cleans once, for the stay it finds`() {
        val tv = FakeTv()
        val store = MemoryStore()
        Cleaner(store, tv).onSnapshot(snapshot("s1"))
        // Off while s1 ended and s2 came and went; switched on, it hears s3.
        val cleaner = Cleaner(store, tv)
        assertTrue(cleaner.onSnapshot(snapshot("s3", guest = "Bob")))
        assertEquals(2, tv.resets)
        assertNull(cleaner.report("s2"))
        assertEquals("clean", cleaner.report("s3")!!.getString("status"))
    }

    @Test
    fun `a cleanup cut short is not counted and runs again at start-up`() {
        val tv = FakeTv().apply { powerCut = true }
        val store = MemoryStore()
        assertThrows(PowerCut::class.java) { Cleaner(store, tv).onSnapshot(snapshot("s1")) }
        assertNull(store.state.cleaned)
        assertEquals("s1", store.state.pending)
        assertNull(Cleaner(store, tv).report("s1"))

        tv.powerCut = false
        val restarted = Cleaner(store, tv)
        restarted.resume()
        assertEquals("s1", store.state.cleaned)
        assertNull(store.state.pending)
        assertEquals(1, tv.resets)
        assertEquals("clean", restarted.report("s1")!!.getString("status"))
        assertFalse(restarted.onSnapshot(snapshot("s1")))
        restarted.resume() // nothing pending: no second run
        assertEquals(1, tv.resets)
    }

    @Test
    fun `an app that cannot be cleared does not stop the rest, is reported and retried only while the room is free`() {
        val tv = FakeTv().apply { stubborn += "netflix" }
        val store = MemoryStore()
        val cleaner = Cleaner(store, tv)
        cleaner.onSnapshot(snapshot("s1"))
        assertEquals(listOf("youtube"), tv.cleared)
        assertEquals(1, tv.resets)
        assertEquals("s1", store.state.cleaned)
        assertEquals(mapOf("netflix" to "Netflix"), store.state.failed) // hidden from "All apps"
        val report = cleaner.report("s1")!!
        assertEquals("failed", report.getString("status"))
        assertEquals("Netflix", report.getJSONArray("failedApps").getString(0))

        tv.stubborn.clear()
        cleaner.onSnapshot(snapshot("s1", guest = "Anna")) // a new guest: hands off
        assertEquals(listOf("youtube"), tv.cleared)
        cleaner.onSnapshot(snapshot("s1"))
        assertEquals(listOf("youtube", "netflix"), tv.cleared)
        assertEquals("clean", cleaner.report("s1")!!.getString("status"))
    }

    @Test
    fun `an account the TV refuses to remove is reported`() {
        val tv = FakeTv().apply { lockedTypes += Cleaner.GOOGLE }
        val cleaner = Cleaner(MemoryStore(), tv)
        cleaner.onSnapshot(snapshot("s1"))
        val report = cleaner.report("s1")!!
        assertEquals("failed", report.getString("status"))
        assertEquals("Google", report.getString("account"))
        assertEquals(listOf("youtube", "netflix"), tv.cleared) // the other steps still ran
        assertEquals(1, tv.resets)

        val other = FakeTv().apply { accounts += "com.netflix" to "guest"; lockedTypes += "com.netflix" }
        Cleaner(MemoryStore(), other).let { it.onSnapshot(snapshot("s1")); assertEquals("other", it.report("s1")!!.getString("account")) }

        val blind = FakeTv().apply { listingFails = true }
        Cleaner(MemoryStore(), blind).let { it.onSnapshot(snapshot("s1")); assertEquals("unverified", it.report("s1")!!.getString("account")) }
    }

    @Test
    fun `without Device Owner only NovaOS's own data is reset`() {
        val tv = FakeTv(owner = false)
        val cleaner = Cleaner(MemoryStore(), tv)
        assertTrue(cleaner.onSnapshot(snapshot("s1")))
        assertEquals(1, tv.resets)
        assertTrue(tv.cleared.isEmpty())
        assertEquals(2, tv.accounts.size)
        // The server marks it "Автоочистка недоступна" from deviceOwner=false.
        assertEquals("pending", cleaner.report("s1")!!.getString("status"))
        assertFalse(cleaner.onSnapshot(snapshot("s1")))

        // Device Owner switched on later: nothing is wiped under a guest, the full cleanup runs once the room is free.
        tv.owner = true
        assertFalse(cleaner.onSnapshot(snapshot("s1", guest = "Anna")))
        assertEquals("pending", cleaner.report("s1")!!.getString("status"))
        assertTrue(cleaner.onSnapshot(snapshot("s1")))
        assertEquals(listOf("youtube", "netflix"), tv.cleared)
        assertEquals("clean", cleaner.report("s1")!!.getString("status"))
    }

    @Test
    fun `two TVs in one room each clean themselves and report their own result`() {
        val living = FakeTv()
        val bedroom = FakeTv().apply { stubborn += "netflix" }
        val a = Cleaner(MemoryStore(), living)
        val b = Cleaner(MemoryStore(), bedroom)
        a.onSnapshot(snapshot("s1"))
        b.onSnapshot(snapshot("s1"))
        assertEquals(1, living.resets)
        assertEquals(1, bedroom.resets)
        assertEquals("clean", a.report("s1")!!.getString("status"))
        assertEquals("failed", b.report("s1")!!.getString("status"))
    }

    @Test
    fun `the stored snapshot loses the guest but stays usable offline`() {
        val before = JSONObject("{}").put("hotelName", "H").put("roomNumber", "202").put("receptionPhone", "0")
            .put("wifi", JSONObject().put("ssid", "N")).put("stayId", "s1").put("guestName", "Anna").put("language", "uz")
            .put("checkoutTime", "12:00").put("checkoutDate", "2026-12-21")
            .put("messages", JSONArray().put(JSONObject().put("id", 1).put("text", "Hi").put("created", 1)))
        val after = parseSnapshot(withoutGuest(before.toString()))
        assertEquals("", after.guestName)
        assertEquals("", after.checkoutDate)
        assertTrue(after.messages.isEmpty())
        assertEquals("202", after.roomNumber)
        assertEquals("N", after.wifi.ssid)
    }

    @Test
    fun `answers that are not a valid snapshot never reach the cleaner`() {
        // HotelSession.sync hands the cleaner only what parseSnapshot accepted; error statuses throw earlier.
        for (body in listOf("", "{}", "null", "[]", """{"stayId":"","roomNumber":"202"}""", """{"stayId":"s2"}""")) {
            assertThrows(body, Exception::class.java) { parseSnapshot(body) }
        }
    }
}
