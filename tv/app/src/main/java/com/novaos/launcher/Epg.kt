package com.novaos.launcher

import android.util.Xml
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import java.io.BufferedInputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.zip.GZIPInputStream

data class Programme(val title: String, val start: Long, val stop: Long)

private val xmltvTime = Regex("""(\d{14})\s*([+-]\d{4})?""")

/** XMLTV time "yyyyMMddHHmmss +ZZZZ"; without an offset the time is UTC. */
fun parseXmltvTime(s: String): Long? {
    val m = xmltvTime.matchEntire(s.trim()) ?: return null
    val format = SimpleDateFormat("yyyyMMddHHmmssZ", Locale.US).apply { isLenient = false }
    return runCatching { format.parse(m.groupValues[1] + m.groupValues[2].ifEmpty { "+0000" })?.time }.getOrNull()
}

/** GET with timeouts; throws on a non-2xx answer. The caller disconnects. */
internal fun openHttp(url: String): HttpURLConnection {
    var target = URL(url)
    repeat(5) {
        val c = target.openConnection() as HttpURLConnection
        c.connectTimeout = 15_000
        c.readTimeout = 60_000
        val code = c.responseCode
        val location = c.getHeaderField("Location")
        // HttpURLConnection does not follow redirects between http and https by itself.
        if (code in 300..399 && location != null) {
            c.disconnect()
            target = URL(target, location)
        } else if (code in 200..299) {
            return c
        } else {
            c.disconnect()
            throw IOException("HTTP $code")
        }
    }
    throw IOException("Too many redirects")
}

/** Programme guide near [now], keyed by [Channel.url]. Any failure gives an empty map. */
suspend fun loadEpg(url: String, channels: List<Channel>, now: Long): Map<String, List<Programme>> =
    withContext(Dispatchers.IO) {
        try {
            val connection = openHttp(url)
            try {
                // Magic bytes rather than the ".gz" suffix: servers also serve gzip under other names.
                val buffered = BufferedInputStream(connection.inputStream)
                buffered.mark(2)
                val gzip = buffered.read() == 0x1f && buffered.read() == 0x8b
                buffered.reset()
                (if (gzip) GZIPInputStream(buffered) else buffered).use { parseXmltv(it, channels, now) }
            } finally {
                connection.disconnect()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            emptyMap()
        }
    }

// shortcut: programmes without a "stop" attribute are skipped, derive stop from the next start if a provider omits it.
private suspend fun parseXmltv(input: InputStream, channels: List<Channel>, now: Long): Map<String, List<Programme>> {
    val from = now - 3_600_000L
    val to = now + 12 * 3_600_000L
    val xmltvIds = HashSet<String>()
    val idByName = HashMap<String, String>()
    var urlsById: Map<String?, List<String>>? = null
    val result = HashMap<String, MutableList<Programme>>()

    val parser = Xml.newPullParser()
    parser.setInput(input, null)
    var channelId: String? = null
    var targets: List<String>? = null
    var start = 0L
    var stop = 0L
    while (parser.next() != XmlPullParser.END_DOCUMENT) {
        if (parser.eventType != XmlPullParser.START_TAG) continue
        when (parser.name) {
            "channel" -> channelId = parser.getAttributeValue(null, "id")?.lowercase()?.also { xmltvIds += it }
            "display-name" -> channelId?.let { idByName.putIfAbsent(parser.nextText().trim().lowercase(), it) }
            "programme" -> {
                currentCoroutineContext().ensureActive()
                // XMLTV lists all <channel>s before the first <programme>, so matching is complete here.
                // tvg-id wins when the guide knows it; otherwise match by name; an unknown tvg-id is still tried as is.
                val byId = urlsById ?: channels.groupBy(
                    { c ->
                        val id = c.tvgId?.lowercase()
                        id?.takeIf { it in xmltvIds }
                            ?: listOfNotNull(c.tvgName, c.name).firstNotNullOfOrNull { idByName[it.lowercase()] }
                            ?: id
                    },
                    { it.url },
                ).also { urlsById = it }
                // Times are parsed only for channels in the playlist: most of a provider guide is for others.
                val urls = parser.getAttributeValue(null, "channel")?.lowercase()?.let { byId[it] }
                val s = urls?.let { parser.getAttributeValue(null, "start")?.let(::parseXmltvTime) }
                val e = urls?.let { parser.getAttributeValue(null, "stop")?.let(::parseXmltvTime) }
                targets = urls?.takeIf { s != null && e != null && e > from && s < to }
                start = s ?: 0L
                stop = e ?: 0L
            }
            "title" -> targets?.let { urls ->
                val programme = Programme(parser.nextText().trim(), start, stop)
                urls.forEach { result.getOrPut(it) { mutableListOf() } += programme }
                targets = null // keep only the first title (other languages follow)
            }
        }
    }
    return result.mapValues { (_, list) -> list.sortedBy { it.start } }
}
