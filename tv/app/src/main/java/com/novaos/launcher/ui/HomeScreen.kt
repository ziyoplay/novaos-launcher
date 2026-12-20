package com.novaos.launcher.ui

import android.provider.Settings
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.tv.material3.Text
import com.novaos.launcher.HotelConfig
import com.novaos.launcher.R
import com.novaos.launcher.Screen
import com.novaos.launcher.TodayEvent
import com.novaos.launcher.WeatherNow
import com.novaos.launcher.WeatherPlace
import com.novaos.launcher.Wifi
import com.novaos.launcher.fetchWeather
import com.novaos.launcher.formatDegrees
import com.novaos.launcher.qrImageBitmap
import com.novaos.launcher.weatherDescription
import com.novaos.launcher.weatherIcon
import com.novaos.launcher.wifiQrPayload
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.delay

private class MenuEntry(val label: Int, val hint: Int, val icon: Int, val onClick: () -> Unit)

@Composable
fun HomeScreen(config: HotelConfig, onOpen: (Screen) -> Unit) {
    val context = LocalContext.current
    val menu = listOf(
        // Without a playlist from the panel the TV's own channels app; failing that, the screen says channels are not set up.
        MenuEntry(R.string.home_tv, R.string.home_tv_hint, R.drawable.ic_home_tv) {
            if (config.playlistUrl != null || !context.openTvApp()) onOpen(Screen.Channels)
        },
        MenuEntry(R.string.home_room_service, R.string.home_room_service_hint, R.drawable.ic_home_room_service) { onOpen(Screen.RoomService) },
        MenuEntry(R.string.home_spa, R.string.home_spa_hint, R.drawable.ic_home_spa) { onOpen(Screen.Spa) },
        MenuEntry(R.string.home_alarm, R.string.home_alarm_hint, R.drawable.ic_home_alarm) { onOpen(Screen.Alarm) },
        MenuEntry(R.string.home_city, R.string.home_city_hint, R.drawable.ic_home_city) { onOpen(Screen.City) },
        MenuEntry(R.string.home_cast, R.string.home_cast_hint, R.drawable.ic_home_cast) { onOpen(Screen.Cast) },
        MenuEntry(R.string.home_apps, R.string.home_apps_hint, R.drawable.ic_home_apps) { onOpen(Screen.Apps) },
    )
    // Last focused element: menu tiles 0..6, then the Messages, Settings and Language buttons (7, 8, 9).
    // Saveable, so Back from a screen returns focus to what opened it.
    var lastFocus by rememberSaveable { mutableIntStateOf(0) }
    val focus = remember { List(10) { FocusRequester() } }
    val focusAt = { i: Int -> Modifier.focusRequester(focus[i]).onFocusChanged { if (it.isFocused) lastFocus = i } }
    LaunchedEffect(Unit) { focus[lastFocus].requestFocus() }
    var focusedTile by remember { mutableIntStateOf(-1) }

    // Sizes follow the Main mockup (1280x720 px canvas) at 0.75 dp per px.
    Box(Modifier.fillMaxSize()) {
        HomeBackground(config.background)
        // Lazy rows clip, so this column has no horizontal padding: rows use it as contentPadding instead.
        Column(Modifier.fillMaxSize().padding(top = 27.dp, bottom = 21.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Header(config, focusAt, onOpen)
            Row(Modifier.padding(horizontal = SafeHorizontal), verticalAlignment = Alignment.Bottom) {
                Welcome(config, Modifier.weight(1f))
                Spacer(Modifier.width(36.dp))
                WifiCard(config.wifi)
            }
            if (config.orders.isNotEmpty()) {
                Row(Modifier.padding(horizontal = SafeHorizontal), horizontalArrangement = Arrangement.spacedBy(13.5.dp)) {
                    config.orders.forEach { OrderStatus(it, config.receptionPhone, Modifier.weight(1f, fill = false)) }
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(10.5.dp)) {
                Row(Modifier.padding(horizontal = SafeHorizontal), verticalAlignment = Alignment.Bottom) {
                    SectionTitle(stringResource(R.string.home_menu))
                    Spacer(Modifier.weight(1f))
                    menu.getOrNull(focusedTile)?.let {
                        Text(stringResource(it.hint), style = TextStyle(fontFamily = Inter, fontSize = 12.sp), color = NovaColors.TextSecondary)
                    }
                }
                Row(Modifier.padding(horizontal = SafeHorizontal), horizontalArrangement = Arrangement.spacedBy(13.5.dp)) {
                    menu.forEachIndexed { i, entry ->
                        MenuTile(
                            entry, NovaColors.Tiles[i],
                            Modifier
                                .weight(1f)
                                .then(focusAt(i))
                                .onFocusChanged { if (it.isFocused) focusedTile = i else if (focusedTile == i) focusedTile = -1 },
                        )
                    }
                }
            }
            if (config.today.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    SectionTitle(stringResource(R.string.home_today), Modifier.padding(horizontal = SafeHorizontal))
                    TodayRow(config.today)
                }
            }
            Footer(config.receptionPhone)
        }
    }
}

/**
 * Home's own sky over the shared [NovaBackground]: gradient, stars, moon and three mountain layers (not over a hotel photo),
 * then the bottom shade of the mockup, from 300 px of 720 down to opaque.
 */
@Composable
private fun HomeBackground(path: String?) {
    val modifier = Modifier.fillMaxSize()
    if (path == null) Image(painterResource(R.drawable.bg_home), null, modifier, contentScale = ContentScale.Crop)
    Box(
        modifier.background(
            Brush.verticalGradient(
                0f to Color.Transparent,
                0.417f to Color.Transparent,
                0.679f to NovaColors.Background.copy(alpha = 0.85f),
                1f to NovaColors.Background,
            ),
        ),
    )
}

/** Unread counter of the Messages button. */
private val UnreadBadge = Color(0xFFF03E3E)

@Composable
private fun Header(config: HotelConfig, focusAt: (Int) -> Modifier, onOpen: (Screen) -> Unit) {
    Row(Modifier.padding(horizontal = SafeHorizontal).height(36.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
            if (config.logo == null) {
                NovaLogo(33.dp)
            } else {
                rememberAssetBitmap(config.logo)?.let {
                    Image(it, null, Modifier.height(33.dp).widthIn(max = 120.dp), contentScale = ContentScale.Fit)
                }
            }
            Spacer(Modifier.width(10.5.dp))
            Text(
                config.hotelName,
                Modifier.weight(1f, fill = false),
                style = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.ExtraBold, fontSize = 16.5.sp),
                color = NovaColors.Text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.width(15.dp))
            RoomChip(config.roomNumber)
        }
        config.weather?.let { WeatherBlock(it) }
        ClockText(style = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.Bold, fontSize = 19.5.sp), color = Color.White)
        Spacer(Modifier.width(16.5.dp))
        val count = config.messages.count { it.id > config.readThrough }
        Box {
            RoundButton(onClick = { onOpen(Screen.Messages) }, focusAt(7)) {
                Image(painterResource(R.drawable.ic_home_message), stringResource(R.string.home_messages), Modifier.size(16.5.dp))
            }
            if (count > 0) {
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .offset(1.5.dp, (-1.5).dp)
                        .zIndex(1f) // a focused tv Surface has zIndex 0.5
                        .defaultMinSize(15.dp, 15.dp)
                        .background(UnreadBadge, CircleShape)
                        .padding(horizontal = 3.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("$count", style = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 9.sp), color = Color.White)
                }
            }
        }
        Spacer(Modifier.width(16.5.dp))
        RoundButton(onClick = { onOpen(Screen.Settings) }, focusAt(8)) {
            Image(painterResource(R.drawable.ic_home_settings), stringResource(R.string.home_settings), Modifier.size(16.5.dp))
        }
        Spacer(Modifier.width(16.5.dp))
        NovaTile(
            onClick = { onOpen(Screen.Language) },
            modifier = Modifier.height(36.dp).then(focusAt(9)),
            shape = CircleShape,
            color = ButtonFill,
            idleBorderColor = ButtonBorder,
        ) {
            Row(Modifier.fillMaxHeight().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Image(painterResource(R.drawable.ic_home_language), stringResource(R.string.home_language), Modifier.size(15.dp))
                Spacer(Modifier.width(6.dp))
                val locale = currentLocale()
                Text(
                    locale.language.uppercase(locale),
                    style = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp),
                    color = Color.White,
                )
            }
        }
    }
}

/** A menu tile of the mockup: dark glass, the coloured icon square, the label. */
@Composable
private fun MenuTile(entry: MenuEntry, tint: Color, modifier: Modifier) {
    NovaTile(
        onClick = entry.onClick,
        modifier = modifier.height(88.5.dp),
        shape = RoundedCornerShape(13.5.dp),
        color = Color(0xE0151A22),
        focusedColor = NovaColors.SurfaceFocus,
        idleBorderColor = Color.White.copy(alpha = 0.08f),
    ) {
        Column(
            Modifier.fillMaxSize().padding(horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(7.5.dp, Alignment.CenterVertically),
        ) {
            Box(Modifier.size(39.dp).background(tint, RoundedCornerShape(10.5.dp)), contentAlignment = Alignment.Center) {
                Image(painterResource(entry.icon), null, Modifier.size(19.5.dp))
            }
            // Two lines only for long translations ("Spa va xizmatlar"); the Russian labels fit on one, as in the mockup.
            Text(
                stringResource(entry.label),
                style = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 14.sp),
                color = Color.White,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun Footer(receptionPhone: String) {
    val style = TextStyle(fontFamily = Inter, fontSize = 10.5.sp)
    val bold = SpanStyle(color = Color.White, fontWeight = FontWeight.SemiBold)
    // The template keeps "%1$s" so the number can be bold in any language.
    val reception = stringResource(R.string.home_reception).split("%1\$s")
    Row(Modifier.padding(horizontal = SafeHorizontal), verticalAlignment = Alignment.CenterVertically) {
        Text(
            buildAnnotatedString {
                append(reception.first())
                withStyle(bold) { append(receptionPhone) }
                append(reception.drop(1).joinToString(""))
            },
            style = style,
            color = NovaColors.TextSecondary,
        )
        Spacer(Modifier.weight(1f))
        Text(
            buildAnnotatedString {
                withStyle(bold) { append("← →") }
                append(" " + stringResource(R.string.home_keys_select) + " ")
                withStyle(bold) { append("OK") }
                append(" " + stringResource(R.string.home_keys_open))
            },
            style = style,
            color = NovaColors.TextSecondary,
        )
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
    Image(
        painterResource(weatherIcon(now.code, now.isDay)),
        null,
        Modifier.size(19.5.dp),
        colorFilter = ColorFilter.tint(NovaColors.TextOnSky),
    )
    Spacer(Modifier.width(6.dp))
    Text(
        buildAnnotatedString {
            withStyle(SpanStyle(color = Color.White, fontWeight = FontWeight.SemiBold)) { append(formatDegrees(now.temperatureC)) }
            append(" " + stringResource(weatherDescription(now.code)))
        },
        style = TextStyle(fontFamily = Inter, fontSize = 13.5.sp),
        color = NovaColors.TextOnSky,
        maxLines = 1,
    )
    Spacer(Modifier.width(16.5.dp))
}

@Composable
private fun Welcome(config: HotelConfig, modifier: Modifier) {
    val locale = currentLocale()
    val now by rememberNow()
    val nameStyle = TextStyle(
        fontFamily = Manrope, fontWeight = FontWeight.ExtraBold, fontSize = 45.sp, lineHeight = 49.5.sp, letterSpacing = (-0.02).em,
    )
    val lineStyle = TextStyle(fontFamily = Inter, fontSize = 13.5.sp)
    // Guest name is blank in a vacant room: then just "Welcome", without the check-out time.
    val guest = config.guestName.isNotBlank()
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.5.dp)) {
        if (guest) {
            Text(stringResource(R.string.home_welcome), style = TextStyle(fontFamily = Inter, fontSize = 16.5.sp), color = NovaColors.TextOnSky)
        }
        Text(
            if (guest) config.guestName else stringResource(R.string.home_welcome_plain),
            style = nameStyle,
            color = NovaColors.Text,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        val today = formatSkeleton(now, locale, "EEEEdMMMM").replaceFirstChar { it.titlecase(locale) }
        val checkout = if (guest && config.checkoutTime.isNotBlank()) {
            stringResource(R.string.home_checkout, checkoutText(config.checkoutDate, config.checkoutTime, now, locale))
        } else null
        Text(listOfNotNull(today, checkout).joinToString(" · "), style = lineStyle, color = NovaColors.TextOnSky, maxLines = 1)
    }
}

/** "12:00" on the day of check-out (or with no date), otherwise "10 декабря, 12:00". */
private fun checkoutText(date: String, time: String, now: Long, locale: java.util.Locale): String {
    val day = runCatching { java.time.LocalDate.parse(date) }.getOrNull() ?: return time
    val today = java.time.Instant.ofEpochMilli(now).atZone(java.time.ZoneId.systemDefault()).toLocalDate()
    if (day == today) return time
    return day.format(java.time.format.DateTimeFormatter.ofPattern("d MMMM", locale)) + ", " + time
}

@Composable
internal fun WifiCard(wifi: Wifi) {
    // The white box of the mockup is 63dp; the code (with its own 1-module quiet zone) fills it but a 3dp edge.
    val qrSize = 57.dp
    val px = with(LocalDensity.current) { qrSize.roundToPx() }
    val qr = remember(wifi, px) { qrImageBitmap(wifiQrPayload(wifi), px) }
    val shape = RoundedCornerShape(13.5.dp)
    val label = TextStyle(fontFamily = Inter, fontSize = 12.sp)
    val value = label.copy(fontWeight = FontWeight.SemiBold)
    Row(
        Modifier
            .background(NovaColors.Background.copy(alpha = 0.72f), shape)
            .border(1.dp, Color.White.copy(alpha = 0.12f), shape)
            .padding(horizontal = 15.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.width(172.5.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Image(painterResource(R.drawable.ic_home_wifi), null, Modifier.size(16.5.dp), colorFilter = ColorFilter.tint(Accent))
                Spacer(Modifier.width(7.5.dp))
                Text(
                    stringResource(R.string.home_wifi),
                    style = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp),
                    color = NovaColors.Text,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            WifiLine(stringResource(R.string.home_wifi_network), wifi.ssid, label, value)
            if (wifi.password.isNotEmpty()) WifiLine(stringResource(R.string.home_wifi_password), wifi.password, label, value)
        }
        Spacer(Modifier.width(13.5.dp))
        Box(Modifier.size(63.dp).background(Color.White, RoundedCornerShape(7.5.dp)), contentAlignment = Alignment.Center) {
            Image(qr, null, Modifier.size(qrSize), filterQuality = FilterQuality.None)
        }
    }
}

@Composable
private fun WifiLine(name: String, value: String, nameStyle: TextStyle, valueStyle: TextStyle) {
    Row {
        Text(name, style = nameStyle, color = NovaColors.TextSecondary, maxLines = 1)
        Spacer(Modifier.width(8.dp))
        Text(
            value, Modifier.weight(1f), style = valueStyle, color = NovaColors.Text,
            textAlign = TextAlign.End, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier, style = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 15.sp), color = NovaColors.Text)
}

/** Icon circles of the "Today at the hotel" cards, in the mockup's order. */
private val TodayTints = listOf(Color(0xFFF59F00), Color(0xFF12B886), Color(0xFF74C0FC))

@Composable
private fun TodayRow(events: List<TodayEvent>) {
    // Three cards fill the width as in the mockup; more scroll with the D-pad, which is why they are focusable.
    val gap = 13.5.dp
    BoxWithConstraints {
        val width = (maxWidth - SafeHorizontal * 2 - gap * 2) / 3
        LazyRow(
            contentPadding = PaddingValues(horizontal = SafeHorizontal, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(gap),
        ) {
            itemsIndexed(events) { i, event ->
                NovaTile(onClick = {}, Modifier.width(width), shape = RoundedCornerShape(12.dp), color = NovaColors.SurfaceHigh.copy(alpha = 0.9f)) {
                    Row(Modifier.padding(horizontal = 12.dp, vertical = 10.5.dp), verticalAlignment = Alignment.CenterVertically) {
                        // The server sends no event type, so every card gets the same clock icon in the mockup's colours.
                        Box(Modifier.size(33.dp).background(TodayTints[i % TodayTints.size], CircleShape), contentAlignment = Alignment.Center) {
                            Image(
                                painterResource(R.drawable.ic_home_today),
                                null,
                                Modifier.size(16.5.dp),
                                colorFilter = ColorFilter.tint(NovaColors.Background),
                            )
                        }
                        Spacer(Modifier.width(10.5.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(1.5.dp)) {
                            Text(
                                event.title,
                                style = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 12.75.sp),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                listOf(event.time, event.place).filter { it.isNotBlank() }.joinToString(" · "),
                                style = TextStyle(fontFamily = Inter, fontSize = 11.25.sp),
                                color = NovaColors.TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}
