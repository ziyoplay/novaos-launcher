package com.novaos.launcher

import android.accounts.Account
import android.accounts.AccountManager
import android.app.admin.DeviceAdminReceiver
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.provider.Settings
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/** Device Owner entry point: `adb shell dpm set-device-owner com.novaos.launcher/.AdminReceiver`. */
class AdminReceiver : DeviceAdminReceiver()

internal data class CleanupState(
    /** The stay whose cleanup ran to the end. */
    val cleaned: String? = null,
    /** The stay being cleaned: set before the first step, so a cleanup cut short is resumed at start-up. */
    val pending: String? = null,
    val keep: List<String> = emptyList(),
    /** Package -> label of apps whose data could not be cleared: hidden from "All apps" and retried. */
    val failed: Map<String, String> = emptyMap(),
    /** "", "Google", "other" (another account is left) or "unverified" (the accounts could not be listed). */
    val account: String = "",
    /** False if it ran without Device Owner: apps and accounts were not touched. */
    val full: Boolean = false,
)

internal interface CleanupStore {
    fun load(): CleanupState
    /** Must be on disk when it returns. */
    fun save(state: CleanupState)
}

/** What a cleanup touches; faked in tests. */
internal interface CleanupDevice {
    val owner: Boolean
    /** (type, name) of every account the app can see. */
    fun accounts(): List<Pair<String, String>>
    fun removeAccount(type: String, name: String)
    /** Package -> label of the apps to clear: those on "All apps" except system settings. */
    fun apps(): Map<String, String>
    fun clearApp(packageName: String): Boolean
    /** Name, language, alarm, basket and messages of the guest; back to Home. */
    fun resetOwnData()
}

internal class Cleaner(private val store: CleanupStore, private val device: CleanupDevice) {

    /** Only for a snapshot the server returned and [parseSnapshot] accepted. True if a cleanup ran. */
    fun onSnapshot(config: HotelConfig): Boolean = synchronized(lock) {
        val state = store.load()
        // Device Owner was switched on after a partial cleanup: finish the job while no guest is in the room.
        val partial = device.owner && !state.full && config.guestName.isBlank()
        if (state.cleaned != config.stayId || partial) {
            clean(config.stayId, config.keepAccounts)
            return@synchronized true
        }
        // Retrying after a new guest has checked in could wipe that guest's data: staff finish it by hand.
        if (config.guestName.isBlank()) retry(config.keepAccounts)
        false
    }

    /** A cleanup the TV was switched off in the middle of. Its stay came from a server answer. */
    fun resume(): Unit = synchronized(lock) {
        val state = store.load()
        state.pending?.let { clean(it, state.keep) }
    }

    private fun clean(stay: String, keep: List<String>) {
        store.save(store.load().copy(pending = stay, keep = keep))
        var account = ""
        var failed = emptyMap<String, String>()
        val owner = device.owner
        if (owner) {
            account = removeAccounts(keep)
            // One app that cannot be cleared does not stop the others.
            failed = device.apps().filterKeys { !clear(it) }
        }
        device.resetOwnData()
        store.save(CleanupState(cleaned = stay, failed = failed, account = account, full = owner))
    }

    private fun retry(keep: List<String>) {
        val state = store.load()
        if (!device.owner || (state.failed.isEmpty() && state.account.isEmpty())) return
        val account = if (state.account.isEmpty()) "" else removeAccounts(keep)
        val installed = device.apps()
        val failed = state.failed.filterKeys { it in installed && !clear(it) }
        store.save(state.copy(failed = failed, account = account))
    }

    /** The cleanup result for [stay], or null if [stay] has not been cleaned. */
    fun report(stay: String): JSONObject? {
        val state = store.load()
        if (state.cleaned != stay) return null
        val status = when {
            state.failed.isNotEmpty() || state.account.isNotEmpty() -> "failed"
            state.full -> "clean"
            else -> "pending"
        }
        return JSONObject().put("status", status)
            .put("failedApps", JSONArray(state.failed.map { (pkg, label) -> label.trim().ifEmpty { pkg }.take(120) }))
            .put("account", state.account)
    }

    private fun clear(packageName: String) = runCatching { device.clearApp(packageName) }.getOrDefault(false)

    /** Removes every account not on the keep list, then checks that none is left: some TVs refuse. */
    private fun removeAccounts(keep: List<String>): String {
        val kept = keep.map { it.trim().lowercase() }.toSet()
        return try {
            fun guest() = device.accounts().filter { it.second.trim().lowercase() !in kept }
            guest().forEach { (type, name) -> runCatching { device.removeAccount(type, name) } }
            val left = guest()
            when {
                left.any { it.first == GOOGLE } -> "Google"
                left.isNotEmpty() -> "other"
                else -> ""
            }
        } catch (_: Exception) {
            "unverified"
        }
    }

    companion object {
        const val GOOGLE = "com.google"

        /** A recreated activity starts a new sync while the old one may still be cleaning. */
        private val lock = Any()
    }
}

/** The stored snapshot as for a free room: a TV that restarts without the server must not greet the previous guest. */
internal fun withoutGuest(snapshot: String): String = JSONObject(snapshot).put("guestName", "").put("language", "ru")
    .put("checkoutTime", "").put("checkoutDate", "").put("messages", JSONArray()).toString()

/** Kept apart from the session, which a new pairing wipes: a re-paired TV must still know what it cleaned. */
internal class PrefsCleanupStore(context: Context) : CleanupStore {
    private val prefs = context.applicationContext.getSharedPreferences("cleanup", Context.MODE_PRIVATE)

    override fun load(): CleanupState = runCatching {
        val failed = JSONObject(prefs.getString("failed", "{}")!!)
        CleanupState(
            cleaned = prefs.getString("cleaned", null),
            pending = prefs.getString("pending", null),
            keep = JSONArray(prefs.getString("keep", "[]")).let { list -> List(list.length()) { list.getString(it) } },
            failed = failed.keys().asSequence().associateWith { failed.getString(it) },
            account = prefs.getString("account", "")!!,
            full = prefs.getBoolean("full", false),
        )
    }.getOrDefault(CleanupState())

    override fun save(state: CleanupState) {
        check(
            prefs.edit().putString("cleaned", state.cleaned).putString("pending", state.pending)
                .putString("keep", JSONArray(state.keep).toString())
                .putString("failed", JSONObject(state.failed).toString())
                .putString("account", state.account).putBoolean("full", state.full).commit(),
        )
    }
}

internal fun deviceOwner(context: Context) =
    context.getSystemService(DevicePolicyManager::class.java)?.isDeviceOwnerApp(context.packageName) == true

internal fun adminComponent(context: Context) = ComponentName(context, AdminReceiver::class.java)

/** As Device Owner, NovaOS stays the home screen whatever the guest picks. */
internal fun lockHome(context: Context) {
    if (!deviceOwner(context)) return
    val dpm = context.getSystemService(DevicePolicyManager::class.java)
    val admin = adminComponent(context)
    // Cleared first: the call runs on every start and would otherwise add the same filter again.
    dpm.clearPackagePersistentPreferredActivities(admin, context.packageName)
    val filter = IntentFilter(Intent.ACTION_MAIN).apply {
        addCategory(Intent.CATEGORY_HOME)
        addCategory(Intent.CATEGORY_DEFAULT)
    }
    dpm.addPersistentPreferredActivity(admin, filter, ComponentName(context, MainActivity::class.java))
}

internal class AndroidCleanupDevice(context: Context, private val reset: () -> Unit) : CleanupDevice {
    private val app = context.applicationContext

    override val owner get() = deviceOwner(app)

    override fun accounts() = AccountManager.get(app).accounts.map { it.type to it.name }

    override fun removeAccount(type: String, name: String) {
        AccountManager.get(app).removeAccount(Account(name, type), null, null, null).getResult(30, TimeUnit.SECONDS)
    }

    @Suppress("DEPRECATION") // the flags overload is API 33+
    override fun apps(): Map<String, String> {
        val settings = app.packageManager.queryIntentActivities(Intent(Settings.ACTION_SETTINGS), 0)
            .map { it.activityInfo.packageName }.toSet()
        return launchableApps(app).filterKeys { it !in settings }
    }

    override fun clearApp(packageName: String): Boolean {
        val dpm = app.getSystemService(DevicePolicyManager::class.java)
        val done = CountDownLatch(1)
        val ok = AtomicBoolean(false)
        dpm.clearApplicationUserData(adminComponent(app), packageName, { it.run() }) { _, succeeded ->
            ok.set(succeeded)
            done.countDown()
        }
        return done.await(30, TimeUnit.SECONDS) && ok.get()
    }

    override fun resetOwnData() {
        reset()
        // A Device Owner may start an activity from the background; without it the screen resets on the next visit.
        runCatching {
            app.startActivity(
                Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).setPackage(app.packageName)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
    }
}
