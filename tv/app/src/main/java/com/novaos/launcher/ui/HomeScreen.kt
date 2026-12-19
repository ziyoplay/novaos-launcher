package com.novaos.launcher.ui

import android.content.Intent
import android.provider.AlarmClock
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.novaos.launcher.HotelConfig
import com.novaos.launcher.Message
import com.novaos.launcher.HotelSession
import com.novaos.launcher.R
import com.novaos.launcher.Screen
import com.novaos.launcher.TodayEvent
import com.novaos.launcher.WeatherNow
import com.novaos.launcher.WeatherPlace
import com.novaos.launcher.Wifi
import com.novaos.launcher.fetchWeather
import com.novaos.launcher.qrImageBitmap
import com.novaos.launcher.weatherSymbol
import com.novaos.launcher.wifiQrPayload
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.minutes

private class MenuEntry(val label: Int, val hint: Int, val icon: Int, val onClick: () -> Unit)

@Composable
fun HomeScreen(config: HotelConfig, onOpen: (Screen) -> Unit) {
    val context = LocalContext.current
    val menu = listOf(
        MenuEntry(R.string.home_tv, R.string.home_tv_hint, R.drawable.ic_home_tv) { onOpen(Screen.Channels) },
        MenuEntry(R.string.home_room_service, R.string.home_room_service_hint, R.drawable.ic_home_room_service) { onOpen(Screen.RoomService) },
        MenuEntry(R.string.home_spa, R.string.home_spa_hint, R.drawable.ic_home_spa) { onOpen(Screen.Spa) },
        MenuEntry(R.string.home_alarm, R.string.home_alarm_hint, R.drawable.ic_home_alarm) {
            context.startOrNotify(Intent(AlarmClock.ACTION_SHOW_ALARMS), Intent(AlarmClock.ACTION_SET_ALARM))
        },
        MenuEntry(R.string.home_city, R.string.home_city_hint, R.drawable.ic_home_city) { onOpen(Screen.City) },
        MenuEntry(R.string.home_cast, R.string.home_cast_hint, R.drawable.ic_home_cast) {
            context.startOrNotify(Intent(Settings.ACTION_CAST_SETTINGS), Intent(Settings.ACTION_SETTINGS))
        },
        MenuEntry(R.string.home_apps, R.string.home_apps_hint, R.drawable.ic_home_apps) { onOpen(Screen.Apps) },
    )
    // Last focused element: menu tiles 0..6, then the Messages, Settings and Language buttons (7, 8, 9).
    // Saveable, so Back from a screen (or closing the messages panel) returns focus to what opened it.
    var lastFocus by rememberSaveable { mutableIntStateOf(0) }
    val focus = remember { List(10) { FocusRequester() } }
    val focusAt = { i: Int -> Modifier.focusRequester(focus[i]).onFocusChanged { if (it.isFocused) lastFocus = i } }
    var messagesOpen by remember { mutableStateOf(false) }
    var readThrough by rememberSaveable(config.stayId) { mutableStateOf(config.readThrough) }
    LaunchedEffect(messagesOpen, config.messages) {
        if (messagesOpen) {
            readThrough = config.messages.maxOfOrNull { it.id } ?: 0L
            HotelSession(context).read(config.stayId, readThrough)
        }
    }
    LaunchedEffect(messagesOpen) {
        if (!messagesOpen) focus[lastFocus].requestFocus()
    }
    var focusedTile by remember { mutableIntStateOf(-1) }

    Box(Modifier.fillMaxSize()) {
        HomeBackground(config.background)
        // Lazy rows clip, so this column has no horizontal padding: rows use it as contentPadding instead.
        Column(Modifier.fillMaxSize().padding(vertical = SafeVertical)) {
            Header(config.copy(readThrough = maxOf(readThrough, config.readThrough)), focusAt, onMessages = { messagesOpen = true }, onOpen)
            Spacer(Modifier.height(14.dp))
            Row(Modifier.padding(horizontal = SafeHorizontal)) {
                Welcome(config, Modifier.weight(1f))
                Spacer(Modifier.width(24.dp))
                WifiCard(config.wifi)
            }
            Spacer(Modifier.height(14.dp))
            Row(Modifier.padding(horizontal = SafeHorizontal), verticalAlignment = Alignment.Bottom) {
                SectionTitle(stringResource(R.string.home_menu))
                Spacer(Modifier.weight(1f))
                menu.getOrNull(focusedTile)?.let {
                    Text(stringResource(it.hint), style = MaterialTheme.typography.bodyMedium, color = NovaColors.TextSecondary)
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.padding(horizontal = SafeHorizontal), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                menu.forEachIndexed { i, entry ->
                    NovaTile(
                        onClick = entry.onClick,
                        modifier = Modifier
                            .weight(1f)
                            .height(92.dp)
                            .then(focusAt(i))
                            .onFocusChanged { if (it.isFocused) focusedTile = i else if (focusedTile == i) focusedTile = -1 },
                        color = NovaColors.Tiles[i],
                        idleBorder = false,
                    ) {
                        // Narrow tiles (~113dp): titleSmall and 10dp side padding keep the longest word ("Приложения") on one line.
                        Column(Modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 12.dp)) {
                            Image(painterResource(entry.icon), null, Modifier.size(26.dp))
                            Spacer(Modifier.weight(1f))
                            Text(
                                stringResource(entry.label),
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
            if (config.today.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                SectionTitle(stringResource(R.string.home_today), Modifier.padding(horizontal = SafeHorizontal))
                TodayRow(config.today)
            }
            Spacer(Modifier.weight(1f))
            Row(Modifier.padding(horizontal = SafeHorizontal), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.home_reception, config.receptionPhone),
                    style = MaterialTheme.typography.bodyMedium,
                    color = NovaColors.TextSecondary,
                )
                Spacer(Modifier.weight(1f))
                NovaLogo(12.dp, color = NovaColors.TextTertiary)
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.app_name), style = MaterialTheme.typography.labelMedium, color = NovaColors.TextTertiary)
            }
        }
        if (messagesOpen) MessagesPanel(config.messages, onClose = { messagesOpen = false })
    }
}

/** Home's extras over the shared [NovaBackground] drawn by the app: the moon (not over a hotel photo) and the bottom dim. */
@Composable
private fun HomeBackground(path: String?) {
    val modifier = Modifier.fillMaxSize()
    if (path == null) Image(painterResource(R.drawable.bg_moon), null, modifier, contentScale = ContentScale.Crop)
    Box(
        modifier.background(
            Brush.verticalGradient(
                0f to Color.Transparent,
                0.45f to NovaColors.Background.copy(alpha = 0.55f),
                1f to NovaColors.Background.copy(alpha = 0.92f),
            ),
        ),
    )
}

@Composable
private fun Header(config: HotelConfig, focusAt: (Int) -> Modifier, onMessages: () -> Unit, onOpen: (Screen) -> Unit) {
    Row(Modifier.padding(horizontal = SafeHorizontal).height(40.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
            if (config.logo == null) {
                NovaLogo(30.dp)
            } else {
                rememberAssetBitmap(config.logo)?.let {
                    Image(it, null, Modifier.height(36.dp).widthIn(max = 120.dp), contentScale = ContentScale.Fit)
                }
            }
            Spacer(Modifier.width(12.dp))
            Text(
                config.hotelName,
                Modifier.weight(1f, fill = false),
                style = MaterialTheme.typography.titleLarge,
                color = NovaColors.Text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.width(12.dp))
            val chip = RoundedCornerShape(14.dp)
            Text(
                stringResource(R.string.home_room, config.roomNumber),
                Modifier
                    .background(NovaColors.SurfaceHigh.copy(alpha = 0.8f), chip)
                    .border(1.dp, NovaColors.Border, chip)
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                style = MaterialTheme.typography.labelLarge,
                color = NovaColors.TextSecondary,
            )
        }
        config.weather?.let { WeatherBlock(it) }
        ClockText(style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.width(20.dp))
        val count = config.messages.count { it.id > config.readThrough }
        NovaTile(onClick = onMessages, Modifier.height(36.dp).then(focusAt(7)), shape = CircleShape) {
            Row(Modifier.fillMaxHeight().padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Image(painterResource(R.drawable.ic_home_message), stringResource(R.string.home_messages), Modifier.size(18.dp))
                if (count > 0) {
                    Spacer(Modifier.width(6.dp))
                    Box(Modifier.size(18.dp).background(Accent, CircleShape), contentAlignment = Alignment.Center) {
                        Text("$count", style = MaterialTheme.typography.labelSmall, color = NovaColors.Text)
                    }
                }
            }
        }
        Spacer(Modifier.width(10.dp))
        RoundButton(onClick = { onOpen(Screen.Settings) }, focusAt(8)) {
            Image(painterResource(R.drawable.ic_home_settings), stringResource(R.string.home_settings), Modifier.size(18.dp))
        }
        Spacer(Modifier.width(10.dp))
        RoundButton(onClick = { onOpen(Screen.Language) }, focusAt(9)) {
            val locale = currentLocale()
            Text(locale.language.uppercase(locale), style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
private fun RoundButton(onClick: () -> Unit, modifier: Modifier, content: @Composable () -> Unit) {
    NovaTile(onClick, modifier.size(36.dp), shape = CircleShape) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { content() }
    }
}

/** Current weather, refreshed every 30 min; null while unavailable (the caller hides its block). */
@Composable
internal fun rememberWeather(place: WeatherPlace): State<WeatherNow?> = produceState(null, place) {
    while (true) {
        value = fetchWeather(place)
        // At boot the network is often not up yet: retry soon after a failure.
        delay(if (value == null) 1.minutes else 30.minutes)
    }
}

@Composable
private fun WeatherBlock(place: WeatherPlace) {
    val weather by rememberWeather(place)
    val now = weather ?: return
    Text(weatherSymbol(now.code), style = MaterialTheme.typography.headlineSmall)
    Spacer(Modifier.width(8.dp))
    Column {
        Text(stringResource(R.string.home_temperature, now.temperatureC), style = MaterialTheme.typography.titleLarge, color = NovaColors.Text)
        if (place.city.isNotBlank()) {
            Text(place.city, style = MaterialTheme.typography.labelSmall, color = NovaColors.TextTertiary)
        }
    }
    Spacer(Modifier.width(24.dp))
}

@Composable
private fun Welcome(config: HotelConfig, modifier: Modifier) {
    val locale = currentLocale()
    val now by rememberNow()
    Column(modifier.padding(top = 6.dp)) {
        Text(
            // Guest name may be left blank between guests.
            if (config.guestName.isBlank()) stringResource(R.string.home_welcome_plain) else stringResource(R.string.home_welcome, config.guestName),
            style = MaterialTheme.typography.displaySmall,
            color = NovaColors.Text,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            formatSkeleton(now, locale, "EEEEdMMMM").replaceFirstChar { it.titlecase(locale) },
            style = MaterialTheme.typography.headlineSmall,
            color = NovaColors.TextSecondary,
        )
        if (config.guestName.isNotBlank() && config.checkoutTime.isNotBlank()) {
            val date = runCatching {
                java.time.LocalDate.parse(config.checkoutDate)
                    .format(java.time.format.DateTimeFormatter.ofPattern("d MMM", locale)) + ", "
            }.getOrDefault("")
            Spacer(Modifier.height(4.dp))
            Text(
                stringResource(R.string.home_checkout, date + config.checkoutTime),
                style = MaterialTheme.typography.bodyLarge,
                color = NovaColors.TextTertiary,
            )
        }
    }
}

@Composable
internal fun WifiCard(wifi: Wifi) {
    val qrSize = 88.dp
    val px = with(LocalDensity.current) { qrSize.roundToPx() }
    val qr = remember(wifi, px) { qrImageBitmap(wifiQrPayload(wifi), px) }
    val shape = RoundedCornerShape(18.dp)
    Row(
        Modifier
            .background(NovaColors.Surface.copy(alpha = 0.85f), shape)
            .border(1.dp, NovaColors.Border, shape)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.width(180.dp)) {
            Text(stringResource(R.string.home_wifi), style = MaterialTheme.typography.labelLarge, color = Accent)
            Text(wifi.ssid, style = MaterialTheme.typography.titleLarge, color = NovaColors.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (wifi.password.isNotEmpty()) {
                Spacer(Modifier.height(4.dp))
                Text(stringResource(R.string.home_wifi_password), style = MaterialTheme.typography.labelMedium, color = NovaColors.TextTertiary)
                Text(wifi.password, style = MaterialTheme.typography.titleMedium, color = NovaColors.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.height(4.dp))
            Text(stringResource(R.string.home_wifi_scan), style = MaterialTheme.typography.bodySmall, color = NovaColors.TextTertiary, maxLines = 2)
        }
        Spacer(Modifier.width(12.dp))
        Box(Modifier.size(100.dp).background(Color.White, RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) {
            Image(qr, null, Modifier.size(qrSize), filterQuality = FilterQuality.None)
        }
    }
}

@Composable
private fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier, style = MaterialTheme.typography.titleMedium, color = NovaColors.TextSecondary)
}

@Composable
private fun TodayRow(events: List<TodayEvent>) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = SafeHorizontal, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(events) { event ->
            NovaTile(onClick = {}, Modifier.width(196.dp), color = NovaColors.Surface.copy(alpha = 0.9f)) {
                Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                    Text(event.time, style = MaterialTheme.typography.labelLarge, color = Accent)
                    Text(event.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        event.place,
                        style = MaterialTheme.typography.bodySmall,
                        color = NovaColors.TextTertiary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun MessagesPanel(messages: List<Message>, onClose: () -> Unit) {
    val closeFocus = remember { FocusRequester() }
    BackHandler(onBack = onClose)
    LaunchedEffect(Unit) { closeFocus.requestFocus() }
    val shape = RoundedCornerShape(20.dp)
    Box(Modifier.fillMaxSize().background(NovaColors.Background.copy(alpha = 0.7f)), contentAlignment = Alignment.CenterEnd) {
        Column(
            Modifier
                .padding(horizontal = SafeHorizontal, vertical = SafeVertical)
                .width(400.dp)
                .fillMaxHeight()
                .background(NovaColors.SurfaceHigh, shape)
                .border(1.dp, NovaColors.Border, shape)
                // Keeps D-pad focus inside the panel instead of the dimmed home screen behind it.
                .focusProperties { onExit = { cancelFocusChange() } }
                .focusGroup()
                .padding(top = 18.dp),
        ) {
            Row(Modifier.padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.home_messages), style = MaterialTheme.typography.headlineSmall, color = NovaColors.Text)
                Spacer(Modifier.weight(1f))
                NovaTile(onClose, Modifier.height(36.dp).focusRequester(closeFocus), shape = RoundedCornerShape(18.dp)) {
                    Box(Modifier.fillMaxHeight().padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
                        Text(stringResource(R.string.home_close), style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
            if (messages.isEmpty()) {
                Text(
                    stringResource(R.string.home_messages_empty),
                    Modifier.padding(20.dp),
                    style = MaterialTheme.typography.bodyLarge,
                    color = NovaColors.TextTertiary,
                )
            }
            LazyColumn(
                contentPadding = PaddingValues(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(messages) { message ->
                    // Focusable so the D-pad can scroll through long lists.
                    NovaTile(onClick = {}, Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(14.dp)) {
                            Text(message.title.ifBlank { formatSkeleton(message.created, currentLocale(), "dMMMHm") }, style = MaterialTheme.typography.titleMedium, color = NovaColors.Text)
                            Spacer(Modifier.height(4.dp))
                            Text(message.text, style = MaterialTheme.typography.bodyMedium, color = NovaColors.TextSecondary)
                        }
                    }
                }
            }
        }
    }
}
