package com.novaos.launcher

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** Everything hotel-specific, read from assets/hotel_config.json. */
data class HotelConfig(
    val hotelName: String,
    /** Asset path of the hotel logo; null shows the NovaOS logo. */
    val logo: String?,
    /** Asset path of a hotel photo for the home background; null shows the built-in evening landscape. */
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
    val messages: List<Message>,
    val today: List<TodayEvent>,
    val roomService: RoomServiceMenu,
    val spa: List<InfoItem>,
    val city: List<InfoItem>,
)

data class Wifi(val ssid: String, val password: String, val security: String)

data class WeatherPlace(val city: String, val latitude: Double, val longitude: Double)

data class Message(val title: String, val text: String)

data class TodayEvent(val time: String, val title: String, val place: String)

data class RoomServiceMenu(val currency: String, val categories: List<MenuCategory>)

data class MenuCategory(val name: String, val items: List<Dish>)

data class Dish(val id: String, val name: String, val description: String, val price: Long, val image: String?)

data class InfoItem(val title: String, val subtitle: String, val details: String)

fun loadHotelConfig(context: Context): HotelConfig =
    parseHotelConfig(context.assets.open("hotel_config.json").bufferedReader().use { it.readText() })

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
        messages = root.optJSONArray("messages").objects { Message(it.getString("title"), it.optString("text", "")) },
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
                    )
                })
            },
        ),
        spa = root.optJSONArray("spa").objects(::infoItem),
        city = root.optJSONArray("city").objects(::infoItem),
    )
}

private fun infoItem(o: JSONObject) = InfoItem(o.getString("title"), o.optString("subtitle", ""), o.optString("details", ""))

/** Absent, JSON null and blank strings all mean "not set". */
private fun JSONObject.optStringOrNull(key: String): String? =
    if (isNull(key)) null else optString(key).takeIf { it.isNotBlank() }

private fun <T> JSONArray?.objects(map: (JSONObject) -> T): List<T> =
    if (this == null) emptyList() else List(length()) { map(getJSONObject(it)) }
