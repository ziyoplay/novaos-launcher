package com.novaos.launcher

import android.app.admin.DevicePolicyManager
import android.content.Context
import android.os.Build
import android.util.AtomicFile
import org.json.JSONObject
import java.io.File
import java.io.InputStream

/** The token and snapshot belong to one origin. A new server must issue its own token. */
internal class HotelSession(context: Context) {
    private val app = context.applicationContext
    private val prefs = app.getSharedPreferences("hotel_session", Context.MODE_PRIVATE)
    val server: String get() = prefs.getString("origin", null) ?: app.assets.open("hotel_config.json")
        .bufferedReader().use { JSONObject(it.readText()).getString("serverUrl") }
    val linked: Boolean get() = prefs.contains("token")
    private val token: String get() = checkNotNull(prefs.getString("token", null))

    fun bind(origin: String, key: String) {
        check(prefs.edit().clear().putString("origin", serverOrigin(origin)).putString("token", key).commit())
    }

    fun cached(): HotelConfig? {
        if (!linked) return null
        return runCatching {
            val c = parseSnapshot(checkNotNull(prefs.getString("snapshot", null)))
            c.copy(readThrough = maxOf(c.readThrough, prefs.getLong("read", 0)))
        }.getOrNull()
    }

    fun sync(previous: HotelConfig?): HotelConfig? {
        val key = token
        val api = ServerApi(server)
        val owner = app.getSystemService(DevicePolicyManager::class.java)?.isDeviceOwnerApp(app.packageName) == true
        val report = JSONObject().put("androidSdk", Build.VERSION.SDK_INT)
            .put("androidVersion", Build.VERSION.RELEASE).put("model", "${Build.MANUFACTURER} ${Build.MODEL}".take(100))
            .put("deviceOwner", owner)
        if (previous != null) {
            report.put("stayId", previous.stayId).put("readThrough", prefs.getLong("read", previous.readThrough))
                .put("alarmTime", alarm(previous.stayId).orEmpty())
        }
        val json = try {
            api.sync(key, report)
        } catch (e: ServerError) {
            if (e.status != 401) throw e
            synchronized(lock) {
                if (prefs.getString("token", null) == key) {
                    check(prefs.edit().clear().putString("origin", api.origin).commit())
                }
            }
            return null
        }
        val next = parseSnapshot(json)
        synchronized(lock) {
            if (prefs.getString("token", null) != key) return null
            val changed = prefs.getString("stay", null) != next.stayId
            val seen = if (changed) next.readThrough else maxOf(next.readThrough, prefs.getLong("read", 0))
            val edit = prefs.edit().putString("snapshot", json).putString("stay", next.stayId).putLong("read", seen)
            // The basket and the alarm belong to the stay.
            if (changed) edit.remove("basket").remove("alarm")
            check(edit.commit())
            if (changed) WakeAlarm.schedule(app, null)
            return next.copy(readThrough = seen)
        }
    }

    fun read(stay: String, id: Long) = synchronized(lock) {
        if (prefs.getString("stay", null) == stay && prefs.getLong("read", 0) < id) {
            prefs.edit().putLong("read", id).apply()
        }
    }

    fun language(config: HotelConfig): String {
        val choice = config.stayId + "/" + config.language + "/" + config.guestName.isNotEmpty()
        if (prefs.getString("languageFor", null) != choice) {
            SetupStore.saveLanguage(app, config.language)
            prefs.edit().putString("languageFor", choice).apply()
        }
        return SetupStore.language(app) ?: config.language
    }

    fun photo(path: String): InputStream {
        require(validPhotoPath(path))
        val file = File(app.filesDir, path.removePrefix("/"))
        if (!file.exists()) {
            val key = token
            val api = ServerApi(server)
            require(key == token)
            api.picture(path, key) { stream ->
                val target = AtomicFile(file)
                val out = target.startWrite()
                try {
                    val bytes = ByteArray(8192)
                    var size = 0
                    while (true) {
                        val n = stream.read(bytes)
                        if (n < 0) break
                        size += n
                        require(size <= 5 * 1024 * 1024)
                        out.write(bytes, 0, n)
                    }
                    require(size > 0)
                    target.finishWrite(out)
                } catch (e: Exception) {
                    target.failWrite(out)
                    throw e
                }
            }
        }
        return file.inputStream()
    }

    fun order(stay: String, id: String, items: List<Pair<Dish, Int>>): Boolean {
        val key = token
        val api = ServerApi(server)
        require(prefs.getString("stay", null) == stay && key == token)
        return api.order(key, stay, id, items)
    }

    fun basket(stay: String): String? =
        if (prefs.getString("stay", null) == stay) prefs.getString("basket", null) else null

    fun saveBasket(stay: String, value: String?) = synchronized(lock) {
        if (prefs.getString("stay", null) == stay) prefs.edit().putString("basket", value).apply()
    }

    fun alarm(stay: String): String? =
        if (prefs.getString("stay", null) == stay) prefs.getString("alarm", null) else null

    /** Sets ("HH:mm") or clears (null) the alarm of [stay] and schedules it; false if the TV refused to schedule it. */
    fun saveAlarm(stay: String, time: String?): Boolean = synchronized(lock) {
        if (prefs.getString("stay", null) != stay) return false
        prefs.edit().putString("alarm", time).apply()
        WakeAlarm.schedule(app, time)
    }

    /** It has rung: the alarm is one-shot. */
    fun alarmRang() = synchronized(lock) { prefs.edit().remove("alarm").apply() }

    /** Alarms do not survive a reboot; the launcher starts at boot and sets it again. */
    fun restoreAlarm() {
        prefs.getString("stay", null)?.let { stay -> alarm(stay)?.let { WakeAlarm.schedule(app, it) } }
    }

    companion object {
        private val lock = Any()
    }
}
