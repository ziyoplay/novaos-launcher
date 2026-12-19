package com.novaos.launcher.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class ChannelInitialsTest {

    @Test
    fun `multi-word names give initials, single words their first letters`() {
        assertEquals("Н2", channelInitials("Новости 24"))
        assertEquals("ДМ", channelInitials("Детский мир"))
        assertEquals("МУЗ", channelInitials("Музыка"))
        assertEquals("BWN", channelInitials("BBC World News HD"))
        assertEquals("SH", channelInitials("Sport (HD)"))
    }

    @Test
    fun `punctuation-only words and short names`() {
        assertEquals("TV", channelInitials("TV"))
        assertEquals("", channelInitials("—"))
    }
}
