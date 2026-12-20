package com.novaos.launcher

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import java.lang.ref.WeakReference
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import android.os.Bundle
import android.os.SystemClock
import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.tv.material3.Text
import com.novaos.launcher.ui.AlarmRinging
import com.novaos.launcher.ui.AlarmScreen
import com.novaos.launcher.ui.AppsScreen
import com.novaos.launcher.ui.CastScreen
import com.novaos.launcher.ui.ChannelsScreen
import com.novaos.launcher.ui.HomeScreen
import com.novaos.launcher.ui.InfoScreen
import com.novaos.launcher.ui.NovaBackground
import com.novaos.launcher.ui.NovaColors
import com.novaos.launcher.ui.NovaTheme
import com.novaos.launcher.ui.RoomServiceScreen
import com.novaos.launcher.ui.ScreensaverContent
import com.novaos.launcher.ui.LanguageScreen
import com.novaos.launcher.ui.MessagesScreen
import com.novaos.launcher.ui.SettingsScreen
import com.novaos.launcher.ui.PairingScreen
import com.novaos.launcher.ui.SplashScreen
import kotlinx.coroutines.delay

enum class Screen { Home, Settings, Language, RoomService, Channels, Apps, Spa, City, Messages, Alarm, Cast }

class MainActivity : AppCompatActivity() {

    /** Bumped when the HOME button is pressed while NovaOS is already running. */
    private var homePresses by mutableIntStateOf(0)

    /** Uptime of the last remote/touch input, for the idle screensaver. Not state: it changes on every key. */
    private var lastInput = SystemClock.uptimeMillis()
    private var screensaver by mutableStateOf(false)
    private var ringing by mutableStateOf(false)

    /** The key that closed the screensaver: its remaining events are swallowed so it does not also click the focused element. */
    private var wakeKey = KeyEvent.KEYCODE_UNKNOWN

    private var lanAllowed by mutableStateOf(false)
    private val requestLan = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        lanAllowed = it
    }

    private fun hasLanPermission() = Build.VERSION.SDK_INT < 37 ||
        checkSelfPermission(Manifest.permission.ACCESS_LOCAL_NETWORK) == PackageManager.PERMISSION_GRANTED

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Opened from an app list or by the alarm, it gets a task beside the Home one. Two instances would both poll
        // the server and only one would see that the TV was unlinked, so the newest closes the other.
        latest?.get()?.takeIf { it.taskId != taskId }?.finishAndRemoveTask()
        latest = WeakReference(this)
        lanAllowed = hasLanPermission()
        if (Build.VERSION.SDK_INT >= 37 && !lanAllowed && savedInstanceState == null) {
            requestLan.launch(Manifest.permission.ACCESS_LOCAL_NETWORK)
        }
        runCatching { lockHome(this) }
        val session = HotelSession(this)
        session.lockReset()
        session.restoreAlarm()
        // Not after a recreation (language change): that would ring the same alarm again.
        if (savedInstanceState == null) ring(intent)
        setContent {
            NovaTheme {
                Box(Modifier.fillMaxSize()) {
                    ConnectedLauncher(session, lanAllowed) { config, connection, openPairing, refresh ->
                        NovaApp(
                            config, connection, homePresses, screensaver, openPairing, refresh,
                            idleMillis = { SystemClock.uptimeMillis() - lastInput },
                            onIdle = { screensaver = true }, onWake = ::wake,
                        )
                    }
                    if (ringing) AlarmRinging(onStop = { ringing = false })
                }
            }
        }
    }

    /** Opened by the wake-up alarm: ring over whatever is on screen, turning the screen on. */
    private fun ring(intent: Intent?) {
        if (intent?.action != WakeAlarm.ACTION) return
        HotelSession(this).alarmRang()
        setTurnScreenOn(true)
        setShowWhenLocked(true)
        ringing = true
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.hasCategory(Intent.CATEGORY_HOME)) homePresses++
        wake()
        ring(intent)
    }

    // Coming back from another app (or HOME) starts the idle countdown afresh.
    override fun onResume() {
        super.onResume()
        lanAllowed = hasLanPermission()
        wake()
        wakeKey = KeyEvent.KEYCODE_UNKNOWN
    }

    private fun wake() {
        screensaver = false
        lastInput = SystemClock.uptimeMillis()
    }

    override fun onUserInteraction() {
        super.onUserInteraction()
        lastInput = SystemClock.uptimeMillis()
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        // The ringing screen takes no focus, so the element focused underneath is still focused when it closes.
        if (ringing) when (event.keyCode) {
            KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.KEYCODE_VOLUME_DOWN, KeyEvent.KEYCODE_VOLUME_MUTE -> {}
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER, KeyEvent.KEYCODE_BACK -> {
                if (event.action == KeyEvent.ACTION_DOWN) {
                    ringing = false
                    wakeKey = event.keyCode // its key-up must not click the element underneath
                }
                return true
            }
            else -> return true
        }
        if (screensaver && !ringing && event.action == KeyEvent.ACTION_DOWN) {
            wake()
            wakeKey = event.keyCode
        }
        if (wakeKey != KeyEvent.KEYCODE_UNKNOWN && event.keyCode == wakeKey) {
            if (event.action == KeyEvent.ACTION_UP) wakeKey = KeyEvent.KEYCODE_UNKNOWN
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    private companion object {
        var latest: WeakReference<MainActivity>? = null
    }
}

@Composable
private fun ConnectedLauncher(
    session: HotelSession, allowed: Boolean,
    // The Int is the connection status string: shown only in Settings → About, staff see "offline" in the panel.
    // The last two open the pairing screen and ask the server at once instead of at the next poll.
    content: @Composable (HotelConfig, Int, () -> Unit, () -> Unit) -> Unit,
) {
    var splash by rememberSaveable { mutableStateOf(true) }
    var changeServer by remember { mutableStateOf(false) }
    var config by remember { mutableStateOf<HotelConfig?>(null) }
    var offline by remember { mutableStateOf(false) }
    var epoch by remember { mutableIntStateOf(0) }
    var loading by remember { mutableStateOf(true) }
    val refresh = remember { Channel<Unit>(Channel.CONFLATED) }
    BackHandler { }
    LaunchedEffect(epoch, allowed) {
        loading = true
        var current = withContext(Dispatchers.IO) {
            // Before the stored data is shown: it may belong to the guest the cut-short cleanup was for.
            // A failure leaves it pending, and the next server answer starts it over.
            runCatching { session.resumeCleanup() }
            session.cached()
        }
        if (!session.linked || !allowed) {
            config = current
            loading = false
            return@LaunchedEffect
        }
        while (isActive && session.linked) {
            val started = SystemClock.elapsedRealtime()
            try {
                current = withContext(Dispatchers.IO) { session.sync(current) }
                offline = false
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                offline = true
            }
            config = current
            loading = false
            if (!session.linked) break
            withTimeoutOrNull((30_000 - (SystemClock.elapsedRealtime() - started)).coerceAtLeast(1000)) { refresh.receive() }
        }
    }
    val room = config
    if (splash) {
        Box(Modifier.fillMaxSize()) {
            NovaBackground(null)
            SplashScreen { splash = false }
        }
    } else if (loading && room == null && session.linked) {
        Box(Modifier.fillMaxSize(), contentAlignment = androidx.compose.ui.Alignment.Center) {
            NovaBackground(null)
            Text(stringResource(R.string.pair_connecting), color = NovaColors.Text)
        }
    } else if (room == null || changeServer) {
        val address = remember {
            val emulator = Build.HARDWARE in listOf("ranchu", "goldfish")
            if (emulator && !session.linked && session.server == "http://192.168.1.10:3000") "http://10.0.2.2:3000"
            else session.server
        }
        PairingScreen(address, denied = !allowed,
            onCancel = if (room == null) null else ({ changeServer = false }),
            onLinked = { origin, token ->
                session.bind(origin, token)
                config = null
                loading = true
                changeServer = false
                epoch++
            })
    } else {
        LaunchedEffect(room.stayId, room.language, room.guestName.isNotBlank()) {
            val tag = session.language(room)
            if (AppCompatDelegate.getApplicationLocales().toLanguageTags() != tag) {
                AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(tag))
            }
        }
        val connection = when {
            !allowed -> R.string.pair_access
            offline -> R.string.pair_offline
            else -> R.string.settings_about_online
        }
        key(room.stayId) {
            content(room, connection, { changeServer = true }, { refresh.trySend(Unit) })
        }
    }
}

@Composable
private fun NovaApp(
    config: HotelConfig, connection: Int, homePresses: Int, screensaver: Boolean, openPairing: () -> Unit, refresh: () -> Unit,
    idleMillis: () -> Long, onIdle: () -> Unit, onWake: () -> Unit,
) {
    var screen by rememberSaveable { mutableStateOf(Screen.Home) }
    // Messages read on this TV before the next sync confirms them, so the Home counter drops at once.
    var readThrough by rememberSaveable(config.stayId) { mutableLongStateOf(0L) }
    val room = if (readThrough > config.readThrough) config.copy(readThrough = readThrough) else config
    val saveable = rememberSaveableStateHolder()
    LaunchedEffect(homePresses) {
        if (homePresses > 0) screen = Screen.Home
    }
    val idleAllowed = screen != Screen.Channels
    val idleTimeout = config.screensaverMinutes * 60_000L
    LaunchedEffect(idleAllowed, idleTimeout, screensaver) {
        if (!idleAllowed || screensaver) return@LaunchedEffect
        // Predictive back (API 36+) bypasses dispatchKeyEvent, so Back from an exempt screen (live TV) is not counted as input.
        onWake()
        while (idleMillis() < idleTimeout) delay(idleTimeout - idleMillis())
        onIdle()
    }
    // Back never leaves the launcher: on Home it does nothing, elsewhere it returns to Home.
    // Screens with inner levels (e.g. a fullscreen player) register their own BackHandler, which wins.
    BackHandler {
        screen = Screen.Home
    }

    Box(Modifier.fillMaxSize().background(NovaColors.Background)) {
        NovaBackground(config.background)
        if (screen != Screen.Home) {
            Box(Modifier.fillMaxSize().background(NovaColors.Background.copy(alpha = 0.8f)))
        }
        when (screen) {
            // Home keeps its saveable state (the last focused element) between visits; a HOME press starts it fresh.
            Screen.Home -> saveable.SaveableStateProvider(Screen.Home) {
                key(homePresses) { HomeScreen(room, onOpen = { screen = it }) }
            }
            Screen.Settings -> SettingsScreen(config, connection, onSetup = openPairing)
            Screen.Language -> LanguageScreen()
            Screen.RoomService -> RoomServiceScreen(config, onOrdered = refresh)
            Screen.Channels -> ChannelsScreen(config)
            Screen.Apps -> AppsScreen(config.roomNumber)
            Screen.Spa -> InfoScreen(Screen.Spa, config)
            Screen.City -> InfoScreen(Screen.City, config)
            Screen.Messages -> MessagesScreen(room, onRead = { readThrough = maxOf(readThrough, it) })
            Screen.Alarm -> AlarmScreen(config)
            Screen.Cast -> CastScreen(config)
        }
        // Drawn above the screen without taking focus, so focus is where it was once a key closes it.
        if (screensaver && idleAllowed) {
            // Composed last, so it wins over the screens' handlers: with predictive back (API 36+) Back never reaches dispatchKeyEvent.
            BackHandler(onBack = onWake)
            ScreensaverContent(config)
        }
    }
}
