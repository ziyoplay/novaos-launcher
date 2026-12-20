package com.novaos.launcher

import org.json.JSONArray
import org.json.JSONObject

/** One server snapshot, also used when the hotel network is unavailable. */
data class HotelConfig(
    val hotelName: String,
    /** Image path of the hotel logo; null shows the NovaOS logo. */
    val logo: String?,
    /** Image path of a hotel photo for the home background; null shows the built-in evening landscape. */
    val background: String?,
    val roomNumber: String,
    val guestName: String,
    val checkoutTime: String,
    val receptionPhone: String,
    val wifi: Wifi,
    val weather: WeatherPlace?,
    val playlistUrl: String?,
    /** XMLTV programme guide; when null, the url-tvg attribute of the playlist is used. */
    val epgUrl: String?,
    val webhookUrl: String?,
    /** Idle minutes before the in-app screensaver. */
    val screensaverMinutes: Int,
    /** Night screensaver window in minutes since midnight; it may cross midnight (23:00–07:00). */
    val nightFrom: Int,
    val nightTo: Int,
    val messages: List<Message>,
    val today: List<TodayEvent>,
    val roomService: RoomServiceMenu,
    val spa: List<InfoItem>,
    val city: List<InfoItem>,
    val stayId: String = "",
    val language: String = "ru",
    val checkoutDate: String = "",
    val keepAccounts: List<String> = emptyList(),
    val readThrough: Long = 0,
    /** Orders the server wants on screen, newest first. */
    val orders: List<GuestOrder> = emptyList(),
    /** Decided by the server: the TV's clock may be wrong. */
    val kitchenOpen: Boolean = true,
    val kitchenFrom: String = "",
    val kitchenTo: String = "",
)

data class Wifi(val ssid: String, val password: String, val security: String)

data class WeatherPlace(val city: String, val latitude: Double, val longitude: Double)

data class Message(val title: String, val text: String, val id: Long = 0, val created: Long = 0)

data class TodayEvent(val time: String, val title: String, val place: String)

data class RoomServiceMenu(val currency: String, val categories: List<MenuCategory>)

data class MenuCategory(val name: String, val items: List<Dish>, val nameUz: String = "", val nameEn: String = "")

data class Dish(
    val id: String, val name: String, val description: String, val price: Long, val image: String?, val available: Boolean = true,
    val nameUz: String = "", val nameEn: String = "", val descriptionUz: String = "", val descriptionEn: String = "",
)

/** [status] is new, cooking, done or rejected; [due] is the promised time in epoch millis, 0 until the kitchen answers. */
data class GuestOrder(val id: Long, val status: String, val due: Long)

/**
 * The menu with its names in [language]. Languages other than Russian and Uzbek have an English interface, so they get
 * the English menu. An empty translation shows the Russian text.
 */
fun RoomServiceMenu.inLanguage(language: String): RoomServiceMenu {
    fun pick(ru: String, uz: String, en: String) = when (language) {
        "ru" -> ru
        "uz" -> uz
        else -> en
    }.ifBlank { ru }
    return copy(categories = categories.map { category ->
        category.copy(
            name = pick(category.name, category.nameUz, category.nameEn),
            items = category.items.map {
                it.copy(name = pick(it.name, it.nameUz, it.nameEn), description = pick(it.description, it.descriptionUz, it.descriptionEn))
            },
        )
    })
}

data class InfoItem(
    val title: String, val subtitle: String, val details: String,
    val image: String? = null, val mapUrl: String? = null, val price: Long? = null,
)

/** Throws [org.json.JSONException] naming the failing key if a required field is missing. */
fun parseHotelConfig(json: String): HotelConfig {
    val root = JSONObject(json)
    val wifi = root.getJSONObject("wifi")
    val menu = root.optJSONObject("roomService")
    return HotelConfig(
        hotelName = root.getString("hotelName"),
        logo = root.optStringOrNull("logo"),
        background = root.optStringOrNull("background"),
        roomNumber = root.getString("roomNumber"),
        guestName = root.getString("guestName"),
        checkoutTime = root.getString("checkoutTime"),
        receptionPhone = root.getString("receptionPhone"),
        wifi = Wifi(
            ssid = wifi.getString("ssid"),
            password = wifi.optString("password", ""),
            security = wifi.optString("security", "WPA"),
        ),
        weather = root.optJSONObject("weather")?.let {
            WeatherPlace(it.optString("city", ""), it.getDouble("latitude"), it.getDouble("longitude"))
        },
        playlistUrl = root.optStringOrNull("playlistUrl"),
        epgUrl = root.optStringOrNull("epgUrl"),
        webhookUrl = root.optStringOrNull("webhookUrl"),
        screensaverMinutes = root.optInt("screensaverMinutes", 5).also { require(it > 0) { "screensaverMinutes must be positive: $it" } },
        nightFrom = root.minuteOfDay("nightFrom", "23:00"),
        nightTo = root.minuteOfDay("nightTo", "07:00"),
        stayId = root.optString("stayId"),
        language = root.optString("language", "ru"),
        checkoutDate = root.optString("checkoutDate"),
        readThrough = root.optLong("readThrough"),
        orders = root.optJSONArray("orders").objects { GuestOrder(it.getLong("id"), it.getString("status"), it.optLong("due")) },
        kitchenOpen = root.optBoolean("kitchenOpen", true),
        kitchenFrom = root.optString("kitchenFrom"),
        kitchenTo = root.optString("kitchenTo"),
        keepAccounts = root.optJSONArray("keepAccounts")?.let { list -> List(list.length()) { list.getString(it) } }.orEmpty(),
        messages = root.optJSONArray("messages").objects {
            Message(it.optString("title"), it.getString("text"), it.optLong("id"), it.optLong("created"))
        },
        today = root.optJSONArray("today").objects {
            TodayEvent(it.optString("time", ""), it.getString("title"), it.optString("place", ""))
        },
        roomService = RoomServiceMenu(
            currency = menu?.optString("currency", "") ?: "",
            categories = menu?.optJSONArray("categories").objects { cat ->
                val name = cat.getString("name")
                MenuCategory(name, cat.optJSONArray("items").objects { item ->
                    val itemName = item.getString("name")
                    Dish(
                        id = item.optStringOrNull("id") ?: "$name/$itemName",
                        name = itemName,
                        description = item.optString("description", ""),
                        // getLong would silently cut 9.90 to 9: prices must be whole amounts.
                        price = item.getDouble("price").also { require(it % 1.0 == 0.0) { "price must be a whole number: $itemName" } }.toLong(),
                        image = item.optStringOrNull("image"),
                        available = item.optBoolean("available", true),
                        nameUz = item.optString("nameUz"),
                        nameEn = item.optString("nameEn"),
                        descriptionUz = item.optString("descriptionUz"),
                        descriptionEn = item.optString("descriptionEn"),
                    )
                }, cat.optString("nameUz"), cat.optString("nameEn"))
            },
        ),
        spa = root.optJSONArray("spa").objects(::infoItem),
        city = root.optJSONArray("city").objects(::infoItem),
    )
}

private fun infoItem(o: JSONObject) = InfoItem(
    o.getString("title"), o.optString("hours", o.optString("distance", o.optString("subtitle"))),
    o.optString("description", o.optString("details")), o.optStringOrNull("image"), o.optStringOrNull("mapUrl"),
    if (o.has("price")) o.getLong("price") else null,
)

/** "HH:mm" (or "H:mm") to minutes since midnight; a malformed value fails loudly, naming the key. */
private fun JSONObject.minuteOfDay(key: String, default: String): Int {
    val time = (optStringOrNull(key) ?: default).trim()
    require(Regex("([01]?[0-9]|2[0-3]):[0-5][0-9]").matches(time)) { "$key must be HH:mm: $time" }
    return time.substringBefore(':').toInt() * 60 + time.substringAfter(':').toInt()
}

/** Absent, JSON null and blank strings all mean "not set". */
private fun JSONObject.optStringOrNull(key: String): String? =
    if (isNull(key)) null else optString(key).takeIf { it.isNotBlank() }

private fun <T> JSONArray?.objects(map: (JSONObject) -> T): List<T> =
    if (this == null) emptyList() else List(length()) { map(getJSONObject(it)) }
