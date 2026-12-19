package com.novaos.launcher

import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.novaos.launcher.ui.AppsScreen
import com.novaos.launcher.ui.ChannelsScreen
import com.novaos.launcher.ui.HomeScreen
import com.novaos.launcher.ui.InfoScreen
import com.novaos.launcher.ui.NovaBackground
import com.novaos.launcher.ui.NovaColors
import com.novaos.launcher.ui.NovaTheme
import com.novaos.launcher.ui.RoomServiceScreen
import com.novaos.launcher.ui.ScreensaverContent
import com.novaos.launcher.ui.LanguageScreen
import com.novaos.launcher.ui.SettingsScreen
import com.novaos.launcher.ui.SetupScreen
import com.novaos.launcher.ui.SplashScreen
import kotlinx.coroutines.delay

enum class Screen { Splash, Setup, Home, Settings, Language, RoomService, Channels, Apps, Spa, City }

class MainActivity : AppCompatActivity() {

    /** Bumped when the HOME button is pressed while NovaOS is already running. */
    private var homePresses by mutableIntStateOf(0)

    /** Uptime of the last remote/touch input, for the idle screensaver. Not state: it changes on every key. */
    private var lastInput = SystemClock.uptimeMillis()
    private var screensaver by mutableStateOf(false)

    /** The key that closed the screensaver: its remaining events are swallowed so it does not also click the focused element. */
    private var wakeKey = KeyEvent.KEYCODE_UNKNOWN

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // A launcher must never crash on start: a broken config is shown on screen instead.
        val config = runCatching { loadHotelConfig(this) }
        setContent {
            NovaTheme {
                config.fold(
                    onSuccess = {
                        NovaApp(
                            it, homePresses, screensaver,
                            idleMillis = { SystemClock.uptimeMillis() - lastInput },
                            onIdle = { screensaver = true },
                            onWake = ::wake,
                        )
                    },
                    onFailure = { ConfigError(it) },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.hasCategory(Intent.CATEGORY_HOME)) homePresses++
        wake()
    }

    // Coming back from another app (or HOME) starts the idle countdown afresh.
    override fun onResume() {
        super.onResume()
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
        if (screensaver && event.action == KeyEvent.ACTION_DOWN) {
            wake()
            wakeKey = event.keyCode
        }
        if (wakeKey != KeyEvent.KEYCODE_UNKNOWN && event.keyCode == wakeKey) {
            if (event.action == KeyEvent.ACTION_UP) wakeKey = KeyEvent.KEYCODE_UNKNOWN
            return true
        }
        return super.dispatchKeyEvent(event)
    }
}

@Composable
private fun NovaApp(
    hotelConfig: HotelConfig, homePresses: Int, screensaver: Boolean,
    idleMillis: () -> Long, onIdle: () -> Unit, onWake: () -> Unit,
) {
    val context = LocalContext.current
    // Saveable, so changing the language (which recreates the activity) keeps the current screen.
    var screen by rememberSaveable { mutableStateOf(Screen.Splash) }
    val saveable = rememberSaveableStateHolder()
    // Wizard values over hotel_config.json; held in state so a finished wizard shows everywhere at once.
    var setup by remember { mutableStateOf(SetupStore.load(context)) }
    val config = remember(hotelConfig, setup) { hotelConfig.withSetup(setup) }

    LaunchedEffect(homePresses) {
        // The first-run wizard cannot be skipped with HOME.
        if (homePresses > 0 && screen != Screen.Splash && !(screen == Screen.Setup && setup == null)) screen = Screen.Home
    }
    // The idle screensaver never covers the splash, the setup wizard or live TV.
    val idleAllowed = screen != Screen.Splash && screen != Screen.Setup && screen != Screen.Channels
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
        if (screen != Screen.Splash) screen = Screen.Home
    }

    Box(Modifier.fillMaxSize().background(NovaColors.Background)) {
        // One shared background: full on the splash (always the mountains, never the hotel photo),
        // Home adds the moon and its own dim, inner screens dim it ~80%.
        NovaBackground(if (screen == Screen.Splash) null else config.background)
        if (screen != Screen.Splash && screen != Screen.Home) {
            Box(Modifier.fillMaxSize().background(NovaColors.Background.copy(alpha = 0.8f)))
        }
        when (screen) {
            Screen.Splash -> SplashScreen(onFinished = { screen = if (setup == null) Screen.Setup else Screen.Home })
            Screen.Setup -> SetupScreen(config, setup, onDone = { setup = it; screen = Screen.Home }, onCancel = { screen = Screen.Settings })
            // Home keeps its saveable state (the last focused element) between visits; a HOME press starts it fresh.
            Screen.Home -> saveable.SaveableStateProvider(Screen.Home) {
                key(homePresses) { HomeScreen(config, onOpen = { screen = it }) }
            }
            Screen.Settings -> SettingsScreen(config, onSetup = { screen = Screen.Setup })
            Screen.Language -> LanguageScreen()
            Screen.RoomService -> RoomServiceScreen(config)
            Screen.Channels -> ChannelsScreen(config)
            Screen.Apps -> AppsScreen()
            Screen.Spa -> InfoScreen(Screen.Spa, config.spa)
            Screen.City -> InfoScreen(Screen.City, config.city)
        }
        // Drawn above the screen without taking focus, so focus is where it was once a key closes it.
        if (screensaver && idleAllowed) {
            // Composed last, so it wins over the screens' handlers: with predictive back (API 36+) Back never reaches dispatchKeyEvent.
            BackHandler(onBack = onWake)
            ScreensaverContent(config)
        }
    }
}

@Composable
private fun ConfigError(error: Throwable) {
    BackHandler { }
    Box(Modifier.fillMaxSize().background(NovaColors.Background).padding(48.dp)) {
        Text(
            stringResource(R.string.config_error, error.message ?: error.javaClass.simpleName),
            style = MaterialTheme.typography.titleLarge,
            color = NovaColors.Text,
        )
    }
}
