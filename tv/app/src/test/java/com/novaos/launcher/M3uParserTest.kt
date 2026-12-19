package com.novaos.launcher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class M3uParserTest {

    @Test
    fun `empty input gives an empty playlist`() {
        assertEquals(Playlist(emptyList(), null), parseM3u(""))
        assertEquals(Playlist(emptyList(), null), parseM3u("#EXTM3U\n\n"))
    }

    @Test
    fun `BOM and CRLF are handled`() {
        val p = parseM3u("﻿#EXTM3U url-tvg=\"http://e/epg.xml\"\r\n#EXTINF:-1,One\r\nhttp://s/1\r\n")
        assertEquals("http://e/epg.xml", p.epgUrl)
        assertEquals(listOf(Channel("One", "http://s/1", null, null, null)), p.channels)
    }

    @Test
    fun `header takes the first of several guide urls`() {
        assertEquals("http://a/1.xml.gz", parseM3u("#EXTM3U url-tvg=\"http://a/1.xml.gz, http://b/2.xml\"").epgUrl)
        assertEquals("http://x/epg.xml", parseM3u("#EXTM3U x-tvg-url=\"http://x/epg.xml\" tvg-shift=0").epgUrl)
    }

    @Test
    fun `attribute values may contain spaces and commas`() {
        val c = parseM3u(
            """
            #EXTINF:-1 tvg-id="news.ru" tvg-name="News, HD" tvg-logo="http://l/n.png" group-title="News, Info",News HD, live
            http://s/news
            """.trimIndent(),
        ).channels.single()
        assertEquals(Channel("News HD, live", "http://s/news", "News, Info", "news.ru", "News, HD", "http://l/n.png"), c)
    }

    @Test
    fun `EXTGRP is used only when group-title is absent`() {
        val channels = parseM3u(
            """
            #EXTINF:-1,A
            #EXTGRP:Sport
            http://s/a
            #EXTINF:-1 group-title="Kids",B
            #EXTGRP:Sport
            http://s/b
            #EXTINF:-1,C
            http://s/c
            """.trimIndent(),
        ).channels
        assertEquals(listOf("Sport", "Kids", null), channels.map { it.group })
    }

    @Test
    fun `other directives and blank lines are ignored`() {
        val channels = parseM3u(
            """
            #EXTM3U

            #EXTINF:-1,Film
            #EXTVLCOPT:http-user-agent=Mozilla
            #KODIPROP:inputstream.adaptive.manifest_type=hls

            http://s/film.m3u8
            """.trimIndent(),
        ).channels
        assertEquals(listOf(Channel("Film", "http://s/film.m3u8", null, null, null)), channels)
    }

    @Test
    fun `url without EXTINF is named by its url`() {
        assertEquals(listOf(Channel("udp://@239.0.0.1:1234", "udp://@239.0.0.1:1234", null, null, null)), parseM3u("udp://@239.0.0.1:1234").channels)
    }

    @Test
    fun `empty name falls back to tvg-name, then to the url`() {
        val channels = parseM3u(
            """
            #EXTINF:-1 tvg-name="Named",
            http://s/1
            #EXTINF:-1 tvg-id="x"
            http://s/2
            """.trimIndent(),
        ).channels
        assertEquals(listOf("Named", "http://s/2"), channels.map { it.name })
        assertEquals("x", channels[1].tvgId)
        assertNull(channels[1].tvgName)
    }

    @Test
    fun `realistic playlist`() {
        val p = parseM3u(
            """
            #EXTM3U url-tvg="https://epg.example/epg.xml.gz" catchup="shift"
            #EXTINF:-1 tvg-id="perviy" tvg-logo="https://l/1.png" group-title="Общие",Первый канал
            http://iptv.example/ch/1/index.m3u8
            #EXTINF:-1 tvg-id="russia1" group-title="Общие" catchup-days="7",Россия 1
            http://iptv.example/ch/2/index.m3u8
            #EXTINF:0 tvg-name="Uzbekistan" group-title="Узбекистан",O'zbekiston
            http://iptv.example/ch/3/index.m3u8
            #EXTINF:-1 tvg-id="eurosport" group-title="Спорт",Eurosport 1 HD
            #EXTVLCOPT:http-referrer=http://iptv.example/
            http://iptv.example/ch/4/mpegts
            """.trimIndent(),
        )
        assertEquals("https://epg.example/epg.xml.gz", p.epgUrl)
        assertEquals(listOf("Первый канал", "Россия 1", "O'zbekiston", "Eurosport 1 HD"), p.channels.map { it.name })
        assertEquals(listOf("Общие", "Общие", "Узбекистан", "Спорт"), p.channels.map { it.group })
        assertEquals("http://iptv.example/ch/4/mpegts", p.channels[3].url)
        assertEquals("Uzbekistan", p.channels[2].tvgName)
        assertTrue(p.channels.all { it.url.startsWith("http://iptv.example/") })
    }
}
