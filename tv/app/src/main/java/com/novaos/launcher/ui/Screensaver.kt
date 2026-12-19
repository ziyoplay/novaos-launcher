package com.novaos.launcher.ui

import android.app.AlarmManager
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import androidx.tv.material3.Text
import com.novaos.launcher.DayForecast
import com.novaos.launcher.HotelConfig
import com.novaos.launcher.R
import com.novaos.launcher.WeatherNow
import com.novaos.launcher.daysAfter
import com.novaos.launcher.formatDegrees
import com.novaos.launcher.weatherDescription
import com.novaos.launcher.weatherIcon
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.abs
import kotlin.random.Random
import kotlinx.coroutines.delay

/** The temperature curve spans these hours of today, as in the "Заставка H" mockup. */
private const val CHART_FROM_HOUR = 6
private const val CHART_TO_HOUR = 21

/** Text style of the huge clocks (letter spacing in em, as in the mockups). */
private fun clockStyle(size: TextUnit, weight: FontWeight, tracking: Float) =
    TextStyle(fontFamily = Manrope, fontWeight = weight, fontSize = size, letterSpacing = tracking.em)

/**
 * CSS line-height 0.95 of the mockups' huge clocks: a box of 0.95 × the font size with the glyphs centred in it
 * (they draw past it). Compose's lineHeight does not shrink a line below the font's own height.
 */
private fun Modifier.cssLineHeight(fontSize: TextUnit) = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity))
    val height = (fontSize.toPx() * 0.95f).roundToInt()
    layout(placeable.width, height) { placeable.place(0, (height - placeable.height) / 2) }
}

/** Secondary text colours of the night mockup (dimmer than [NovaColors.TextTertiary] used for the clock). */
private val NightDate = Color(0xFF6B7482)
private val NightText = Color(0xFF7A8392)

/** True if [minute] (since midnight) is in the night window [from, to), which may cross midnight; from == to means no night. */
internal fun isNight(minute: Int, from: Int, to: Int): Boolean =
    if (from <= to) minute in from until to else minute >= from || minute < to

/**
 * Idle screen, used by the in-app overlay and by [com.novaos.launcher.ScreensaverDream].
 * Day ("Заставка H"): mountains, clock, weather card and today's temperature; night ("Заставка D"): dim clock on black.
 * The clock ticks every second, the weather refreshes every 30 minutes, and the mode switches at nightFrom/nightTo by itself.
 */
@Composable
fun ScreensaverContent(config: HotelConfig) {
    val now by rememberNow()
    val weather = config.weather?.let { rememberWeather(it).value }
    val minute = minuteOfDay(now)
    // An open screensaver fades between H and D at nightFrom/nightTo; black underneath, so the screen behind never shows through.
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        Crossfade(isNight(minute, config.nightFrom, config.nightTo), animationSpec = tween(2_000), label = "mode") { night ->
            if (night) NightScreensaver(now, weather) else DayScreensaver(config, now, minute, weather)
        }
    }
}

/** Local minutes since midnight. */
internal fun minuteOfDay(millis: Long): Int = Calendar.getInstance().run {
    timeInMillis = millis
    get(Calendar.HOUR_OF_DAY) * 60 + get(Calendar.MINUTE)
}

@Composable
private fun DayScreensaver(config: HotelConfig, now: Long, minute: Int, weather: WeatherNow?) {
    val locale = currentLocale()
    // The chart needs today's hours up to 21:00; without them (or offline) the band is hidden, like the card.
    val date = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(now)
    val today = weather?.hourly?.takeIf { it.size > CHART_TO_HOUR && weather.daily.firstOrNull()?.date == date }
    // Opaque base: the hotel photo, if any, decodes asynchronously.
    Box(Modifier.fillMaxSize().background(NovaColors.Background)) {
        NovaBackground(config.background)
        // A hotel photo can be bright: dim it so the white clock stays readable (the built-in sky is dark already).
        if (config.background != null) Box(Modifier.fillMaxSize().background(NovaColors.Background.copy(alpha = 0.5f)))
        // Sizes follow the Saver H mockup (1280x720 px canvas) at 0.75 dp per px.
        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier.weight(1f).fillMaxWidth().padding(start = 60.dp, end = 60.dp, top = 42.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.5.dp)) {
                    Text(
                        config.hotelName,
                        style = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.ExtraBold, fontSize = 16.5.sp),
                        color = NovaColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        formatSkeleton(now, locale, "Hm"),
                        Modifier.cssLineHeight(157.5.sp),
                        style = clockStyle(157.5.sp, FontWeight.ExtraBold, -0.05f),
                        color = NovaColors.Text,
                        maxLines = 1,
                    )
                    // Manrope 500 of the mockup is not bundled: the nearest weight, 600, is used.
                    Text(
                        longDate(now, locale),
                        style = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.Medium, fontSize = 25.5.sp),
                        color = NovaColors.TextOnSky,
                    )
                }
                if (weather != null) {
                    Spacer(Modifier.width(32.dp))
                    WeatherCard(weather, locale, date)
                }
            }
            if (weather != null && today != null) {
                TodayTemperature(today, minute, weather.temperatureC, Modifier.height(135.dp))
            }
        }
    }
}

/** Semi-transparent card: now (icon, temperature, description, feels like), then the next 3 days. */
@Composable
private fun WeatherCard(weather: WeatherNow, locale: Locale, date: String) {
    val shape = RoundedCornerShape(18.dp)
    Column(
        Modifier
            .width(225.dp)
            .background(NovaColors.Background.copy(alpha = 0.55f), shape)
            .border(1.dp, Color.White.copy(alpha = 0.12f), shape)
            .padding(horizontal = 19.5.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Image(painterResource(weatherIcon(weather.code, weather.isDay)), null, Modifier.size(45.dp))
            Spacer(Modifier.width(10.5.dp))
            Text(
                formatDegrees(weather.temperatureC),
                style = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.ExtraBold, fontSize = 48.sp, lineHeight = 48.sp),
                color = NovaColors.Text,
            )
        }
        Text(
            stringResource(weatherDescription(weather.code)),
            style = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 15.sp),
            color = NovaColors.Text,
        )
        Text(
            stringResource(R.string.ss_feels_like, formatDegrees(weather.apparentC)),
            style = TextStyle(fontFamily = Inter, fontSize = 12.sp),
            color = NovaColors.TextSecondary,
        )
        val days = weather.daysAfter(date).take(3)
        if (days.isNotEmpty()) {
            Box(Modifier.padding(vertical = 6.dp).fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.14f)))
            days.forEach { ForecastRow(it, locale) }
        }
    }
}

@Composable
private fun ForecastRow(day: DayForecast, locale: Locale) {
    val style = TextStyle(fontFamily = Inter, fontSize = 12.75.sp)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(dayName(day.date, locale), Modifier.width(33.dp), style = style, color = NovaColors.TextOnSky, maxLines = 1)
        Image(painterResource(weatherIcon(day.code)), null, Modifier.size(19.5.dp))
        Text(
            buildAnnotatedString {
                withStyle(SpanStyle(fontWeight = FontWeight.SemiBold, color = NovaColors.Text)) { append(formatDegrees(day.maxC)) }
                append(' ')
                withStyle(SpanStyle(color = NovaColors.TextSecondary)) { append(formatDegrees(day.minC)) }
            },
            Modifier.width(67.5.dp),
            style = style,
            textAlign = TextAlign.End,
            maxLines = 1,
        )
    }
}

/** The bottom quarter: "Temperature today" with a smooth accent curve over 06:00–21:00 and a dot at "now". */
@Composable
private fun TodayTemperature(hourly: List<Int>, minute: Int, nowC: Int, modifier: Modifier) {
    Column(
        modifier
            .fillMaxWidth()
            .background(NovaColors.Background.copy(alpha = 0.45f))
            .padding(start = 60.dp, end = 60.dp, top = 13.5.dp, bottom = 15.dp),
        verticalArrangement = Arrangement.spacedBy(4.5.dp),
    ) {
        Text(
            stringResource(R.string.ss_today_temperature),
            style = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 12.sp),
            color = NovaColors.TextSecondary,
        )
        TemperatureChart(hourly.subList(CHART_FROM_HOUR, CHART_TO_HOUR + 1), minute, nowC, Modifier.fillMaxSize())
    }
}

/** Hour labels under the chart; the mockup skips 18:00. */
private val CHART_LABEL_HOURS = listOf(6, 9, 12, 15, 21)

@Composable
private fun TemperatureChart(temps: List<Int>, minute: Int, nowC: Int, modifier: Modifier) {
    val measurer = rememberTextMeasurer()
    // The mockup's values are Inter 700; 600 is the boldest Inter bundled.
    val valueStyle = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, color = Color.White)
    val axisStyle = TextStyle(fontFamily = Inter, fontSize = 11.25.sp, color = NovaColors.TextSecondary)
    Canvas(modifier) {
        val axisY = size.height - measurer.measure("00:00", axisStyle).size.height - 6.dp.toPx() // hour labels sit 6dp below
        val top = measurer.measure("+0°", valueStyle).size.height + 6.dp.toPx()
        val bottom = axisY - 12.dp.toPx()
        val inset = 15.dp.toPx() // room for the edge labels
        val lo = temps.min()
        val span = (temps.max() - lo).coerceAtLeast(1)
        val points = temps.mapIndexed { i, t ->
            Offset(inset + (size.width - 2 * inset) * i / (temps.size - 1), bottom - (bottom - top) * (t - lo) / span)
        }

        fun label(text: String, at: Offset, style: TextStyle, above: Boolean) {
            val layout = measurer.measure(text, style)
            val x = (at.x - layout.size.width / 2).coerceIn(0f, size.width - layout.size.width)
            val y = if (above) at.y - layout.size.height - 6.dp.toPx() else at.y + 6.dp.toPx()
            drawText(layout, topLeft = Offset(x, y))
        }

        drawLine(Color.White.copy(alpha = 0.2f), Offset(0f, axisY), Offset(size.width, axisY), 1.dp.toPx())
        for (hour in CHART_LABEL_HOURS) {
            label("%02d:00".format(Locale.ROOT, hour), Offset(points[hour - CHART_FROM_HOUR].x, axisY), axisStyle, above = false)
        }

        // Catmull-Rom through the hourly points, as cubic Béziers: smooth and through every value.
        val controls = (0 until points.lastIndex).map { i ->
            val before = points[maxOf(i - 1, 0)]
            val after = points[minOf(i + 2, points.lastIndex)]
            Pair(points[i] + (points[i + 1] - before) / 6f, points[i + 1] - (after - points[i]) / 6f)
        }
        val curve = Path().apply {
            moveTo(points[0].x, points[0].y)
            controls.forEachIndexed { i, (c1, c2) -> cubicTo(c1.x, c1.y, c2.x, c2.y, points[i + 1].x, points[i + 1].y) }
        }
        drawPath(curve, Accent, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))

        // Labels: now first, then the start, the end and the warmest hour, skipping any that would crowd a placed one.
        val nowAt = (minute / 60f - CHART_FROM_HOUR).takeIf { it in 0f..points.lastIndex.toFloat() }
        val nowPoint = nowAt?.let { at ->
            val i = minOf(at.toInt(), controls.lastIndex)
            cubic(points[i], controls[i].first, controls[i].second, points[i + 1], at - i)
        }
        val placed = mutableListOf<Float>()
        fun place(at: Float, text: String, point: Offset) {
            if (placed.any { abs(it - at) < 1.2f }) return
            placed += at
            label(text, point, valueStyle, above = true)
        }
        if (nowAt != null && nowPoint != null) place(nowAt, formatDegrees(nowC), nowPoint)
        place(0f, formatDegrees(temps.first()), points.first())
        place(points.lastIndex.toFloat(), formatDegrees(temps.last()), points.last())
        val warmest = temps.indexOf(temps.max())
        place(warmest.toFloat(), formatDegrees(temps[warmest]), points[warmest])
        nowPoint?.let { drawCircle(Color.White, 5.25.dp.toPx(), it) }
    }
}

/** A point of the cubic Bézier p0..p3 at [t] in 0..1. */
private fun cubic(p0: Offset, c1: Offset, c2: Offset, p3: Offset, t: Float): Offset {
    val u = 1 - t
    return p0 * (u * u * u) + c1 * (3 * u * u * t) + c2 * (3 * u * t * t) + p3 * (t * t * t)
}

@Composable
private fun NightScreensaver(now: Long, weather: WeatherNow?) {
    val locale = currentLocale()
    val context = LocalContext.current
    // Burn-in protection: everything moves by a few pixels once a minute.
    var shift by remember { mutableStateOf(IntOffset.Zero) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000)
            shift = IntOffset(Random.nextInt(-8, 9), Random.nextInt(-8, 9))
        }
    }
    // Re-read every minute: the guest may set or cancel an alarm while the screensaver is up.
    val alarm = remember(now / 60_000) {
        runCatching { context.getSystemService(AlarmManager::class.java)?.nextAlarmClock?.triggerTime }.getOrNull()
    }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        Box(Modifier.fillMaxSize().offset { shift }) {
            // Sizes follow the Saver D mockup (1280x720 px canvas) at 0.75 dp per px.
            Column(
                Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(13.5.dp),
            ) {
                Text(
                    formatSkeleton(now, locale, "Hm"),
                    Modifier.cssLineHeight(150.sp),
                    style = clockStyle(150.sp, FontWeight.Bold, -0.04f),
                    color = NovaColors.TextTertiary,
                )
                // Manrope 500 of the mockup is not bundled: the nearest weight, 600, is used.
                Text(
                    longDate(now, locale),
                    style = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.Medium, fontSize = 21.sp),
                    color = NightDate,
                )
                if (weather != null) {
                    Row(Modifier.padding(top = 13.5.dp), verticalAlignment = Alignment.CenterVertically) {
                        Image(
                            painterResource(weatherIcon(weather.code, weather.isDay)),
                            null,
                            Modifier.size(22.5.dp),
                            colorFilter = ColorFilter.tint(NightText),
                        )
                        Spacer(Modifier.width(9.dp))
                        val tomorrow = weather.daysAfter(SimpleDateFormat("yyyy-MM-dd", Locale.US).format(now)).firstOrNull()?.let { stringResource(R.string.ss_tomorrow_day, formatDegrees(it.maxC)) }
                        Text(
                            listOfNotNull(formatDegrees(weather.temperatureC), stringResource(weatherDescription(weather.code)), tomorrow).joinToString(" · "),
                            style = TextStyle(fontFamily = Inter, fontSize = 16.5.sp),
                            color = NightText,
                        )
                    }
                }
            }
            alarm?.let {
                // An alarm more than a day away gets its weekday, so a Monday alarm is not read as "tomorrow morning".
                val skeleton = if (it - now < 24 * 60 * 60_000L) "Hm" else "EEEHm"
                Text(
                    stringResource(R.string.ss_alarm, formatSkeleton(it, locale, skeleton).removePrefix("0")),
                    Modifier.align(Alignment.BottomCenter).padding(bottom = 27.dp),
                    style = TextStyle(fontFamily = Inter, fontSize = 11.25.sp),
                    color = NightText,
                )
            }
        }
    }
}

/** "Пятница, 11 декабря" in the chosen language. */
private fun longDate(millis: Long, locale: Locale) =
    formatSkeleton(millis, locale, "EEEEdMMMM").replaceFirstChar { it.titlecase(locale) }

/** "2026-12-12" to a short weekday such as "Сб"; empty if the date is malformed. */
private fun dayName(date: String, locale: Locale): String = runCatching {
    val millis = SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(date)!!.time
    formatSkeleton(millis, locale, "EEE").replaceFirstChar { it.titlecase(locale) }
}.getOrDefault("")
