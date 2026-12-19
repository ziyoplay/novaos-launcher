package com.novaos.launcher.ui

import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.novaos.launcher.HotelConfig
import com.novaos.launcher.R

/** Chromecast built-in: the Cast receiver of Android TV / Google TV. */
private const val CAST_RECEIVER = "com.google.android.apps.mediashell"

/**
 * "From your phone": steps only for what this TV really supports.
 * shortcut: only Chromecast built-in is detected; add AirPlay or Miracast receiver apps if the hotel's TVs ship them.
 */
@Composable
fun CastScreen(config: HotelConfig) {
    val context = LocalContext.current
    val cast = remember {
        runCatching { context.packageManager.getApplicationInfo(CAST_RECEIVER, 0).enabled }.getOrDefault(false)
    }
    // The name phones list for this TV; the Cast name may differ if someone renamed it in Google Home.
    val name = remember { Settings.Global.getString(context.contentResolver, Settings.Global.DEVICE_NAME) ?: Build.MODEL }
    val text = TextStyle(fontFamily = Inter, fontSize = 13.5.sp, lineHeight = 19.5.sp)
    PageScaffold(stringResource(R.string.home_cast), config.roomNumber) {
        if (!cast) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    Text(stringResource(R.string.cast_none), style = PageTitle.copy(fontSize = 21.sp), color = NovaColors.Text, textAlign = TextAlign.Center)
                    Text(
                        stringResource(R.string.cast_none_text, config.receptionPhone),
                        Modifier.widthIn(max = 540.dp),
                        style = text,
                        color = NovaColors.TextSecondary,
                        textAlign = TextAlign.Center,
                    )
                }
            }
            return@PageScaffold
        }
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(24.dp), verticalAlignment = Alignment.CenterVertically) {
            val shape = RoundedCornerShape(16.5.dp)
            Column(
                Modifier
                    .weight(1f)
                    .background(NovaColors.Surface.copy(alpha = 0.9f), shape)
                    .border(1.dp, Color.White.copy(alpha = 0.08f), shape)
                    .padding(horizontal = 24.dp, vertical = 21.dp),
                verticalArrangement = Arrangement.spacedBy(15.dp),
            ) {
                Text(stringResource(R.string.cast_title), style = PageTitle.copy(fontSize = 21.sp), color = NovaColors.Text)
                Step(1, stringResource(R.string.cast_step_wifi, config.wifi.ssid), text)
                Step(2, stringResource(R.string.cast_step_app), text)
                Step(3, stringResource(R.string.cast_step_pick, name), text)
                Text(stringResource(R.string.cast_help, config.receptionPhone), style = TextStyle(fontFamily = Inter, fontSize = 12.sp), color = NovaColors.TextTertiary)
            }
            WifiCard(config.wifi)
        }
    }
}

@Composable
private fun Step(number: Int, text: String, style: TextStyle) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(27.dp).background(Accent, CircleShape), contentAlignment = Alignment.Center) {
            Text("$number", style = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp), color = NovaColors.Background)
        }
        Box(Modifier.width(13.5.dp))
        Text(text, style = style, color = NovaColors.TextOnSky)
    }
}
