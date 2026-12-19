package com.novaos.launcher.ui

import android.app.AlarmManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.novaos.launcher.DayForecast
import com.novaos.launcher.HotelConfig
import com.novaos.launcher.R
import com.novaos.launcher.WeatherNow
import com.novaos.launcher.formatDegrees
import com.novaos.launcher.weatherDescription
import com.novaos.launcher.weatherIcon
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.abs
import kotlin.random.Random

/** The temperature curve spans these hours of today, as in the "Заставка H" mockup. */
private const val CHART_FROM_HOUR = 6
private const val CHART_TO_HOUR = 21

/**
 * Cuts [top] and [bottom] off the laid-out box (the glyphs still draw in full): the huge clock fonts carry a lot of
 * empty ascent and descent, and the mockups put the name and the date right next to the digits.
 */
private fun Modifier.trimVertical(top: Dp, bottom: Dp) = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    val cut = top.roundToPx()
    layout(placeable.width, (placeable.height - cut - bottom.roundToPx()).coerceAtLeast(0)) { placeable.place(0, -cut) }
}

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
    val minute = Calendar.getInstance().run {
        timeInMillis = now
        get(Calendar.HOUR_OF_DAY) * 60 + get(Calendar.MINUTE)
    }
    if (isNight(minute, config.nightFrom, config.nightTo)) NightScreensaver(now, weather) else DayScreensaver(config, now, minute, weather)
}

@Composable
private fun DayScreensaver(config: HotelConfig, now: Long, minute: Int, weather: WeatherNow?) {
    val locale = currentLocale()
    // The chart needs today's hours up to 21:00; without them (or offline) the band is hidden, like the card.
    val today = weather?.hourly?.takeIf { it.size > CHART_TO_HOUR }
    // Opaque base: the hotel photo, if any, decodes asynchronously.
    Box(Modifier.fillMaxSize().background(NovaColors.Background)) {
        NovaBackground(config.background)
        // A hotel photo can be bright: dim it so the white clock stays readable (the built-in sky is dark already).
        if (config.background != null) Box(Modifier.fillMaxSize().background(NovaColors.Background.copy(alpha = 0.5f)))
        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier.weight(3f).fillMaxWidth().padding(horizontal = 60.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        config.hotelName,
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                        color = NovaColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        formatSkeleton(now, locale, "Hm"),
                        Modifier.trimVertical(top = 38.dp, bottom = 30.dp),
                        style = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.ExtraBold, fontSize = 160.sp, lineHeight = 168.sp),
                        color = NovaColors.Text,
                        maxLines = 1,
                    )
                    Text(longDate(now, locale), style = TextStyle(fontFamily = Inter, fontSize = 28.sp, lineHeight = 34.sp), color = NovaColors.Text)
                }
                if (weather != null) {
                    Spacer(Modifier.width(32.dp))
                    WeatherCard(weather, locale)
                }
            }
            if (weather != null && today != null) {
                TodayTemperature(today, minute, weather.temperatureC, Modifier.weight(1f))
            }
        }
    }
}

/** Semi-transparent card: now (icon, temperature, description, feels like), then the next 3 days. */
@Composable
private fun WeatherCard(weather: WeatherNow, locale: Locale) {
    val shape = RoundedCornerShape(20.dp)
    Column(
        Modifier
            .width(225.dp)
            .background(NovaColors.Surface.copy(alpha = 0.72f), shape)
            .border(1.dp, NovaColors.Border.copy(alpha = 0.6f), shape)
            .padding(20.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Image(painterResource(weatherIcon(weather.code, weather.isDay)), null, Modifier.size(42.dp))
            Spacer(Modifier.width(14.dp))
            Text(
                formatDegrees(weather.temperatureC),
                style = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.ExtraBold, fontSize = 46.sp, lineHeight = 52.sp),
                color = NovaColors.Text,
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(stringResource(weatherDescription(weather.code)), style = MaterialTheme.typography.titleLarge, color = NovaColors.Text)
        Text(
            stringResource(R.string.ss_feels_like, formatDegrees(weather.apparentC)),
            style = MaterialTheme.typography.bodyLarge,
            color = NovaColors.TextSecondary,
        )
        val days = weather.daily.drop(1).take(3)
        if (days.isNotEmpty()) {
            Box(Modifier.padding(vertical = 14.dp).fillMaxWidth().height(1.dp).background(NovaColors.Border))
            days.forEach { ForecastRow(it, locale) }
        }
    }
}

@Composable
private fun ForecastRow(day: DayForecast, locale: Locale) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(dayName(day.date, locale), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, color = NovaColors.Text)
        Image(painterResource(weatherIcon(day.code)), null, Modifier.size(18.dp))
        Text(
            buildAnnotatedString {
                withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = NovaColors.Text)) { append(formatDegrees(day.maxC)) }
                append(' ')
                withStyle(SpanStyle(color = NovaColors.TextSecondary)) { append(formatDegrees(day.minC)) }
            },
            Modifier.weight(1f),
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.End,
        )
    }
}

/** The bottom quarter: "Temperature today" with a smooth accent curve over 06:00–21:00 and a dot at "now". */
@Composable
private fun TodayTemperature(hourly: List<Int>, minute: Int, nowC: Int, modifier: Modifier) {
    Column(
        modifier
            .fillMaxWidth()
            .background(NovaColors.Background.copy(alpha = 0.6f))
            .padding(start = 60.dp, end = 60.dp, top = 14.dp, bottom = 8.dp),
    ) {
        Text(stringResource(R.string.ss_today_temperature), style = MaterialTheme.typography.titleMedium, color = NovaColors.TextSecondary)
        TemperatureChart(hourly.subList(CHART_FROM_HOUR, CHART_TO_HOUR + 1), minute, nowC, Modifier.fillMaxSize())
    }
}

@Composable
private fun TemperatureChart(temps: List<Int>, minute: Int, nowC: Int, modifier: Modifier) {
    val measurer = rememberTextMeasurer()
    val valueStyle = MaterialTheme.typography.titleMedium.copy(color = NovaColors.Text, fontWeight = FontWeight.ExtraBold)
    val axisStyle = MaterialTheme.typography.bodyMedium.copy(color = NovaColors.TextSecondary)
    Canvas(modifier) {
        val axisY = size.height - measurer.measure("00:00", axisStyle).size.height - 6.dp.toPx()
        val top = measurer.measure("+0°", valueStyle).size.height + 8.dp.toPx()
        val bottom = axisY - 10.dp.toPx()
        val inset = 24.dp.toPx() // room for the edge labels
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

        drawLine(NovaColors.Border, Offset(0f, axisY), Offset(size.width, axisY), 1.dp.toPx())
        for (hour in CHART_FROM_HOUR..CHART_TO_HOUR step 3) {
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
        nowPoint?.let { drawCircle(Color.White, 6.dp.toPx(), it) }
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
            Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    formatSkeleton(now, locale, "Hm"),
                    Modifier.trimVertical(top = 0.dp, bottom = 16.dp),
                    style = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.SemiBold, fontSize = 150.sp, lineHeight = 160.sp),
                    color = NovaColors.TextTertiary,
                )
                Text(longDate(now, locale), style = TextStyle(fontFamily = Inter, fontSize = 26.sp, lineHeight = 32.sp), color = NovaColors.TextTertiary)
                if (weather != null) {
                    Spacer(Modifier.height(28.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Image(
                            painterResource(weatherIcon(weather.code, weather.isDay)),
                            null,
                            Modifier.size(24.dp),
                            colorFilter = ColorFilter.tint(NovaColors.TextTertiary),
                        )
                        Spacer(Modifier.width(14.dp))
                        val tomorrow = weather.daily.getOrNull(1)?.let { stringResource(R.string.ss_tomorrow_day, formatDegrees(it.maxC)) }
                        Text(
                            listOfNotNull(formatDegrees(weather.temperatureC), stringResource(weatherDescription(weather.code)), tomorrow).joinToString(" · "),
                            style = TextStyle(fontFamily = Inter, fontSize = 22.sp, lineHeight = 28.sp),
                            color = NovaColors.TextTertiary,
                        )
                    }
                }
            }
            alarm?.let {
                // An alarm more than a day away gets its weekday, so a Monday alarm is not read as "tomorrow morning".
                val skeleton = if (it - now < 24 * 60 * 60_000L) "Hm" else "EEEHm"
                Text(
                    stringResource(R.string.ss_alarm, formatSkeleton(it, locale, skeleton)),
                    Modifier.align(Alignment.BottomCenter).padding(bottom = 22.dp),
                    style = MaterialTheme.typography.bodyLarge,
                    color = NovaColors.TextTertiary,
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
