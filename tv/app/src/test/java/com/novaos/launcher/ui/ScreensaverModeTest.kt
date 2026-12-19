package com.novaos.launcher.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class ScreensaverModeTest {

    private fun at(time: String) = time.substringBefore(':').toInt() * 60 + time.substringAfter(':').toInt()

    private fun night(time: String, from: String = "23:00", to: String = "07:00") = isNight(at(time), at(from), at(to))

    @Test
    fun `default window crosses midnight`() {
        assertFalse(night("22:59"))
        assertTrue(night("23:00"))
        assertTrue(night("00:00"))
        assertTrue(night("03:30"))
        assertTrue(night("06:59"))
        assertFalse(night("07:00"))
        assertFalse(night("12:00"))
    }

    @Test
    fun `window inside one day`() {
        assertFalse(night("00:30", from = "01:00", to = "05:00"))
        assertTrue(night("01:00", from = "01:00", to = "05:00"))
        assertTrue(night("04:59", from = "01:00", to = "05:00"))
        assertFalse(night("05:00", from = "01:00", to = "05:00"))
    }

    @Test
    fun `equal bounds mean the day screensaver all the time`() {
        assertFalse(night("23:00", from = "23:00", to = "23:00"))
        assertFalse(night("03:00", from = "23:00", to = "23:00"))
    }

    @Test
    fun `open screensaver turns to night at nightFrom and back to day at nightTo`() {
        // What the screensaver shows on each one-minute tick, from local wall-clock time.
        fun ticks(hour: Int, minute: Int) = Calendar.getInstance().run {
            set(2026, Calendar.DECEMBER, 19, hour, minute, 30)
            (0..2).map { isNight(minuteOfDay(timeInMillis + it * 60_000L), at("23:00"), at("07:00")) }
        }
        assertEquals(listOf(false, true, true), ticks(22, 59))
        assertEquals(listOf(true, false, false), ticks(6, 59))
    }
}
