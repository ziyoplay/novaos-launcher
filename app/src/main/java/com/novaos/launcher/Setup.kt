package com.novaos.launcher

import android.content.Context
import androidx.core.content.edit
import java.security.MessageDigest
import java.security.SecureRandom

/** Values entered in the first-run setup wizard; they override hotel_config.json. */
data class Setup(
    val hotelName: String,
    val roomNumber: String,
    val guestName: String,
    val checkoutTime: String,
    val receptionPhone: String,
    val wifiSsid: String,
    val wifiPassword: String,
    /** "WPA", "WEP" or [OPEN_WIFI], as understood by [wifiQrPayload]. */
    val wifiSecurity: String,
    val screensaverMinutes: Int = 5,
) : java.io.Serializable { // Serializable: the wizard keeps its draft in rememberSaveable across a language change.

    /** Trims the text fields; an open network has no password. */
    fun normalized() = copy(
        hotelName = hotelName.trim(),
        roomNumber = roomNumber.trim(),
        guestName = guestName.trim(),
        checkoutTime = checkoutTime.trim(),
        receptionPhone = receptionPhone.trim(),
        wifiSsid = wifiSsid.trim(),
        wifiPassword = if (wifiSecurity == OPEN_WIFI) "" else wifiPassword,
    )
}

const val OPEN_WIFI = "nopass"
val ScreensaverChoices = listOf(2, 5, 10, 15)

/** The wizard's starting values: what the hotel config currently shows. */
fun HotelConfig.toSetup() = Setup(
    hotelName, roomNumber, guestName, checkoutTime, receptionPhone,
    wifi.ssid, wifi.password,
    when (wifi.security.trim().uppercase()) {
        "WEP" -> "WEP"
        "NONE", "OPEN", "NOPASS" -> OPEN_WIFI
        else -> "WPA"
    },
    screensaverMinutes,
)

/** Wizard values win; everything else (menu, spa, city, playlist, weather...) stays from the JSON. */
fun HotelConfig.withSetup(setup: Setup?): HotelConfig = if (setup == null) this else copy(
    hotelName = setup.hotelName,
    roomNumber = setup.roomNumber,
    guestName = setup.guestName,
    checkoutTime = setup.checkoutTime,
    receptionPhone = setup.receptionPhone,
    wifi = Wifi(setup.wifiSsid, setup.wifiPassword, setup.wifiSecurity),
    screensaverMinutes = setup.screensaverMinutes,
)

fun isValidCheckout(time: String) = Regex("([01][0-9]|2[0-3]):[0-5][0-9]").matches(time.trim())

fun isValidPin(pin: String) = pin.length == 4 && pin.all { it in '0'..'9' }

/** "saltHex:sha256Hex" of salt + PIN; the PIN itself is never stored. */
fun hashPin(pin: String, salt: ByteArray = ByteArray(16).also { SecureRandom().nextBytes(it) }): String =
    salt.hex() + ":" + MessageDigest.getInstance("SHA-256").digest(salt + pin.toByteArray()).hex()

fun verifyPin(pin: String, stored: String?): Boolean {
    val salt = stored?.substringBefore(':', "")?.takeIf { it.isNotEmpty() && it.length % 2 == 0 } ?: return false
    val bytes = runCatching { ByteArray(salt.length / 2) { salt.substring(it * 2, it * 2 + 2).toInt(16).toByte() } }.getOrNull() ?: return false
    return MessageDigest.isEqual(hashPin(pin, bytes).toByteArray(), stored.toByteArray())
}

private fun ByteArray.hex() = joinToString("") { "%02x".format(it) }

/** Staff PIN brute-force guard: after [maxFailures] wrong PINs, input is locked for [lockMillis]. In memory only. */
class PinLock(private val maxFailures: Int = 5, private val lockMillis: Long = 30_000) {
    private var failures = 0
    private var lockedUntil = 0L

    /** Milliseconds left until input is allowed again; 0 when not locked. */
    fun remaining(now: Long) = (lockedUntil - now).coerceAtLeast(0)

    fun fail(now: Long) {
        if (++failures >= maxFailures) {
            failures = 0
            lockedUntil = now + lockMillis
        }
    }

    fun reset() {
        failures = 0
    }
}

/** SharedPreferences storage of the wizard result. Nothing is stored until the wizard is finished once. */
object SetupStore {
    private fun prefs(context: Context) = context.getSharedPreferences("setup", Context.MODE_PRIVATE)

    /** null = first run (or unreadable prefs): the wizard must be shown. */
    fun load(context: Context): Setup? = runCatching {
        val p = prefs(context)
        if (!p.contains("pin")) return null
        Setup(
            hotelName = p.getString("hotelName", "")!!,
            roomNumber = p.getString("roomNumber", "")!!,
            guestName = p.getString("guestName", "")!!,
            checkoutTime = p.getString("checkoutTime", "")!!,
            receptionPhone = p.getString("receptionPhone", "")!!,
            wifiSsid = p.getString("wifiSsid", "")!!,
            wifiPassword = p.getString("wifiPassword", "")!!,
            wifiSecurity = p.getString("wifiSecurity", "WPA")!!,
            screensaverMinutes = p.getInt("screensaverMinutes", 5),
        )
    }.getOrNull()

    /** Saves synchronously, so a power cut right after the wizard does not bring it back. */
    fun save(context: Context, setup: Setup, pin: String): Boolean = runCatching {
        prefs(context).edit()
            .putString("hotelName", setup.hotelName)
            .putString("roomNumber", setup.roomNumber)
            .putString("guestName", setup.guestName)
            .putString("checkoutTime", setup.checkoutTime)
            .putString("receptionPhone", setup.receptionPhone)
            .putString("wifiSsid", setup.wifiSsid)
            .putString("wifiPassword", setup.wifiPassword)
            .putString("wifiSecurity", setup.wifiSecurity)
            .putInt("screensaverMinutes", setup.screensaverMinutes)
            .putString("pin", hashPin(pin))
            .commit()
    }.getOrDefault(false)

    /** Before Android 13 AppCompat's stored app language is loaded only by an activity, so the system screensaver reads this copy. */
    fun saveLanguage(context: Context, tag: String) {
        runCatching { prefs(context).edit { putString("lang", tag) } }
    }

    fun language(context: Context): String? = runCatching { prefs(context).getString("lang", null) }.getOrNull()

    fun checkPin(context: Context, pin: String): Boolean =
        runCatching { verifyPin(pin, prefs(context).getString("pin", null)) }.getOrDefault(false)
}
