package com.novaos.launcher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EpgTest {

    // 2026-12-08T14:00:00Z
    private val utc14 = 1_796_738_400_000L

    @Test
    fun `time with offset`() {
        assertEquals(utc14, parseXmltvTime("20261208190000 +0500"))
        assertEquals(utc14, parseXmltvTime("20261208103000 -0330"))
    }

    @Test
    fun `time without offset is UTC`() {
        assertEquals(utc14, parseXmltvTime("20261208140000"))
        assertEquals(utc14, parseXmltvTime(" 20261208140000 +0000 "))
    }

    @Test
    fun `malformed time is null`() {
        assertNull(parseXmltvTime(""))
        assertNull(parseXmltvTime("2026120819"))
        assertNull(parseXmltvTime("20261308190000 +0500"))
        assertNull(parseXmltvTime("tomorrow"))
    }
}
