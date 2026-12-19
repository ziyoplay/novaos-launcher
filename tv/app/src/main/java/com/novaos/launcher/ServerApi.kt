package com.novaos.launcher

import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL

internal fun serverOrigin(text: String): String {
    val value = text.trim().trimEnd('/')
    val uri = URI(if ("://" in value) value else "http://$value")
    require(uri.scheme in setOf("http", "https") && !uri.host.isNullOrBlank())
    require(uri.port == -1 || uri.port in 1..65535)
    require(uri.rawUserInfo == null && uri.rawPath.isEmpty() && uri.rawQuery == null && uri.rawFragment == null)
    return uri.toASCIIString()
}

internal class ServerError(val status: Int) : IOException("HTTP $status")
internal class PairRequest(val code: String, val secret: String)

internal fun parseSnapshot(json: String): HotelConfig {
    val config = parseHotelConfig(json)
    require(config.stayId.isNotBlank() && config.roomNumber.isNotBlank())
    require(config.language in setOf("ru","en","uz","kk","tr","de","zh","ar"))
    return config
}

internal fun validPhotoPath(path: String) = Regex("/uploads/[a-f0-9-]{36}\\.(png|jpg)").matches(path)

internal class ServerApi(address: String) {
    val origin = serverOrigin(address)

    private fun <T> exchange(path: String, body: JSONObject?, token: String?, consume: (InputStream) -> T): T {
        val connection = URL(origin + path).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 4000
            connection.readTimeout = 6000
            connection.instanceFollowRedirects = false
            connection.useCaches = false
            if (token != null) connection.setRequestProperty("Authorization", "Bearer $token")
            if (body != null) {
                connection.requestMethod = "POST"
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                val bytes = body.toString().toByteArray()
                connection.setFixedLengthStreamingMode(bytes.size)
                connection.outputStream.use { it.write(bytes) }
            }
            if (connection.responseCode !in 200..299) throw ServerError(connection.responseCode)
            return connection.inputStream.use(consume)
        } finally {
            connection.disconnect()
        }
    }

    private fun post(path: String, body: JSONObject, token: String? = null) =
        exchange(path, body, token) { it.bufferedReader().readText() }

    fun requestPairing(): PairRequest {
        val result = JSONObject(post("/api/pair", JSONObject()))
        val code = result.getString("code")
        require(Regex("[0-9]{6}").matches(code))
        return PairRequest(code, result.getString("secret"))
    }

    fun claim(secret: String): String? {
        val result = JSONObject(post("/api/pair/claim", JSONObject().put("secret", secret)))
        if (result.optBoolean("pending")) return null
        return result.getString("token").also { require(Regex("[A-Za-z0-9_-]{43}").matches(it)) }
    }

    fun sync(token: String, report: JSONObject) = post("/api/tv/sync", report, token)

    fun picture(path: String, token: String, consume: (InputStream) -> Unit) {
        require(validPhotoPath(path))
        exchange(path, null, token, consume)
    }

    fun order(token: String, stayId: String, id: String, items: List<Pair<Dish,Int>>): Boolean {
        val body = JSONObject().put("stayId", stayId).put("id", id)
            .put("items", JSONArray(items.map { (dish, quantity) ->
                JSONObject().put("id", dish.id).put("quantity", quantity)
            }))
        return JSONObject(post("/api/tv/orders", body, token)).getString("id") == id
    }
}
