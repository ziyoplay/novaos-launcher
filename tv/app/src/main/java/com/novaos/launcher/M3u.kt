package com.novaos.launcher

data class Channel(
    val name: String,
    val url: String,
    val group: String?,
    val tvgId: String?,
    val tvgName: String?,
    /** tvg-logo: picture URL of the channel's logo. */
    val logo: String? = null,
)

data class Playlist(val channels: List<Channel>, val epgUrl: String?)

private val attribute = Regex("""([\w-]+)="([^"]*)"""")

private fun attributes(s: String): Map<String, String> =
    attribute.findAll(s).associate { it.groupValues[1].lowercase() to it.groupValues[2].trim() }.filterValues { it.isNotEmpty() }

/** Parses an extended M3U playlist (IPTV style). Unknown directives are ignored. */
fun parseM3u(text: String): Playlist {
    val channels = mutableListOf<Channel>()
    var epgUrl: String? = null
    var info: String? = null
    var extGroup: String? = null
    for (raw in text.removePrefix("\uFEFF").lineSequence()) {
        val line = raw.trim()
        when {
            line.isEmpty() -> Unit
            line.startsWith("#EXTM3U") -> if (epgUrl == null) {
                val a = attributes(line)
                epgUrl = (a["url-tvg"] ?: a["x-tvg-url"])?.substringBefore(',')?.trim()?.ifEmpty { null }
            }
            line.startsWith("#EXTINF") -> info = line
            line.startsWith("#EXTGRP:") -> extGroup = line.substringAfter(':').trim().ifEmpty { null }
            line.startsWith("#") -> Unit
            else -> {
                channels += channel(info, extGroup, line)
                info = null
                extGroup = null
            }
        }
    }
    return Playlist(channels, epgUrl)
}

private fun channel(info: String?, extGroup: String?, url: String): Channel {
    if (info == null) return Channel(url, url, extGroup, null, null)
    // The display name starts after the first comma outside quotes: attribute values may contain commas.
    var comma = info.length
    var quoted = false
    for (i in info.indices) {
        if (info[i] == '"') quoted = !quoted
        if (info[i] == ',' && !quoted) {
            comma = i
            break
        }
    }
    val a = attributes(info.substring(0, comma))
    val tvgName = a["tvg-name"]
    return Channel(
        name = info.substring(comma).removePrefix(",").trim().ifEmpty { tvgName ?: url },
        url = url,
        group = a["group-title"] ?: extGroup,
        tvgId = a["tvg-id"],
        tvgName = tvgName,
        logo = a["tvg-logo"],
    )
}
