package com.novaos.launcher

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Calendar

class WakeAlarmTest {

    private fun at(day: Int, hour: Int, minute: Int, second: Int = 0) = Calendar.getInstance().run {
        clear()
        set(2026, Calendar.DECEMBER, day, hour, minute, second)
        timeInMillis
    }

    @Test
    fun `rings today while the time is ahead, otherwise tomorrow`() {
        assertEquals(at(19, 7, 30), WakeAlarm.nextTrigger(at(19, 6, 0), "07:30"))
        assertEquals(at(20, 7, 30), WakeAlarm.nextTrigger(at(19, 7, 30), "07:30"))
        assertEquals(at(20, 7, 30), WakeAlarm.nextTrigger(at(19, 23, 10, 15), "07:30"))
        assertEquals(at(20, 0, 0), WakeAlarm.nextTrigger(at(19, 23, 59, 59), "00:00"))
    }
}
