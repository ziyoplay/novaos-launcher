package com.novaos.launcher.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.novaos.launcher.HotelConfig
import com.novaos.launcher.R
import com.novaos.launcher.weatherSymbol
import kotlinx.coroutines.delay
import kotlin.random.Random

/** Idle screen: clock, date, weather and hotel name. Used by the in-app overlay and by [com.novaos.launcher.ScreensaverDream]. */
@Composable
fun ScreensaverContent(config: HotelConfig) {
    // Burn-in protection: the block drifts to a new spot inside the safe area every minute.
    var biasX by remember { mutableFloatStateOf(0f) }
    var biasY by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000)
            biasX = Random.nextFloat() * 2 - 1
            biasY = Random.nextFloat() * 2 - 1
        }
    }
    val x by animateFloatAsState(biasX, tween(4_000), label = "x")
    val y by animateFloatAsState(biasY, tween(4_000), label = "y")
    val locale = currentLocale()
    val now by rememberNow()

    Box(
        Modifier
            .fillMaxSize()
            .background(NovaColors.Background)
            .padding(horizontal = SafeHorizontal, vertical = SafeVertical),
    ) {
        Column(Modifier.align(BiasAlignment(x, y)), horizontalAlignment = Alignment.CenterHorizontally) {
            ClockText(style = MaterialTheme.typography.displayLarge.copy(fontSize = 112.sp, lineHeight = 120.sp))
            Text(
                formatSkeleton(now, locale, "EEEEdMMMM").replaceFirstChar { it.titlecase(locale) },
                style = MaterialTheme.typography.headlineMedium,
                color = NovaColors.TextSecondary,
            )
            config.weather?.let { place ->
                val weather by rememberWeather(place)
                weather?.let {
                    Spacer(Modifier.height(16.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(weatherSymbol(it.code), style = MaterialTheme.typography.displaySmall)
                        Spacer(Modifier.width(12.dp))
                        Text(stringResource(R.string.home_temperature, it.temperatureC), style = MaterialTheme.typography.displaySmall, color = NovaColors.Text)
                        if (place.city.isNotBlank()) {
                            Spacer(Modifier.width(12.dp))
                            Text(place.city, style = MaterialTheme.typography.headlineSmall, color = NovaColors.TextTertiary)
                        }
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
            Text(
                config.hotelName,
                style = MaterialTheme.typography.titleLarge,
                color = NovaColors.TextTertiary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
