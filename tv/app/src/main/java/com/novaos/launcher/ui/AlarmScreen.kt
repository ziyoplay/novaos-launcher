package com.novaos.launcher.ui

import android.media.AudioAttributes
import android.media.AudioManager
import android.media.RingtoneManager
import android.media.ToneGenerator
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.novaos.launcher.HotelConfig
import com.novaos.launcher.HotelSession
import com.novaos.launcher.R
import java.util.Locale
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.delay

private fun hhmm(minutes: Int) = String.format(Locale.US, "%02d:%02d", minutes / 60, minutes % 60)

/** Wake-up alarm: the time is set with the ▲ ▼ buttons of the hour and minute fields, then switched on or off. */
@Composable
fun AlarmScreen(config: HotelConfig) {
    val context = LocalContext.current
    val session = remember { HotelSession(context) }
    var alarm by remember { mutableStateOf(session.alarm(config.stayId)) }
    // Minutes since midnight shown in the picker: the alarm, or 07:00.
    var picked by rememberSaveable { mutableIntStateOf(alarm?.let { it.take(2).toInt() * 60 + it.takeLast(2).toInt() } ?: 7 * 60) }
    var refused by remember { mutableStateOf(false) }
    val hourFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { hourFocus.requestFocus() }
    fun save(time: String?) {
        refused = !session.saveAlarm(config.stayId, time)
        alarm = session.alarm(config.stayId)
    }

    PageScaffold(stringResource(R.string.home_alarm), config.roomNumber) {
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(15.dp, Alignment.CenterVertically)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                // Hours step by 1, minutes by 5; both wrap around.
                TimeField(picked / 60, Modifier.focusRequester(hourFocus)) { picked = (picked + it * 60 + 1440) % 1440 }
                Text(":", Modifier.padding(horizontal = 9.dp), style = PageTitle.copy(fontSize = 60.sp), color = NovaColors.TextSecondary)
                TimeField(picked % 60) { picked = picked / 60 * 60 + (picked % 60 + it * 5 + 60) % 60 }
            }
            Text(stringResource(R.string.alarm_keys), style = TextStyle(fontFamily = Inter, fontSize = 12.sp), color = NovaColors.TextTertiary)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                AccentButton(stringResource(R.string.alarm_set, hhmm(picked)), onClick = { save(hhmm(picked)) })
                if (alarm != null) GlassButton(stringResource(R.string.alarm_cancel), onClick = { save(null) })
            }
            Text(
                when {
                    refused -> stringResource(R.string.alarm_refused)
                    alarm != null -> stringResource(R.string.alarm_on, alarm!!)
                    else -> stringResource(R.string.alarm_off)
                },
                style = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 15.sp),
                color = if (alarm != null && !refused) Accent else NovaColors.TextSecondary,
            )
            val shape = RoundedCornerShape(13.5.dp)
            Text(
                stringResource(R.string.alarm_warning),
                Modifier
                    .widthIn(max = 540.dp)
                    .background(NovaColors.Surface.copy(alpha = 0.9f), shape)
                    .border(1.dp, Color.White.copy(alpha = 0.08f), shape)
                    .padding(horizontal = 18.dp, vertical = 12.dp),
                style = TextStyle(fontFamily = Inter, fontSize = 12.sp, lineHeight = 17.sp),
                color = NovaColors.TextSecondary,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/**
 * Two digits with ▲ above and ▼ below. OK on an arrow steps the value; the arrows are plain buttons,
 * so up/down still move focus on to "Switch on" and the back button.
 */
@Composable
private fun TimeField(value: Int, upModifier: Modifier = Modifier, onStep: (Int) -> Unit) {
    val shape = RoundedCornerShape(16.5.dp)
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(9.dp)) {
        StepButton(0f, stringResource(R.string.alarm_up), upModifier) { onStep(1) }
        Text(
            String.format(Locale.US, "%02d", value),
            Modifier
                .width(120.dp)
                .background(NovaColors.Surface.copy(alpha = 0.9f), shape)
                .border(1.dp, Color.White.copy(alpha = 0.08f), shape)
                .padding(vertical = 6.dp),
            style = PageTitle.copy(fontSize = 60.sp),
            color = Color.White,
            textAlign = TextAlign.Center,
        )
        StepButton(180f, stringResource(R.string.alarm_down)) { onStep(-1) }
    }
}

@Composable
private fun StepButton(rotation: Float, label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    RoundButton(onClick, modifier) {
        Image(painterResource(R.drawable.ic_chevron_up), label, Modifier.size(16.5.dp).rotate(rotation))
    }
}

/**
 * Full-screen ringing: the alarm sound (or a beep where the TV has none) until OK, Back or 10 minutes.
 * It takes no focus (MainActivity routes OK and Back here), so focus is where the guest left it afterwards.
 */
@Composable
fun AlarmRinging(onStop: () -> Unit) {
    val context = LocalContext.current
    BackHandler(onBack = onStop)
    LaunchedEffect(Unit) {
        delay(10.minutes)
        onStop()
    }
    val ringtone = remember {
        RingtoneManager.getActualDefaultRingtoneUri(context, RingtoneManager.TYPE_ALARM)?.let { RingtoneManager.getRingtone(context, it) }
    }
    DisposableEffect(ringtone) {
        ringtone?.audioAttributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build()
        ringtone?.isLooping = true
        ringtone?.play()
        onDispose { ringtone?.stop() }
    }
    if (ringtone == null) LaunchedEffect(Unit) {
        val tone = ToneGenerator(AudioManager.STREAM_ALARM, 100)
        try {
            while (true) {
                tone.startTone(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 1_000)
                delay(2_000)
            }
        } finally {
            tone.release()
        }
    }
    Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            ClockText(style = PageTitle.copy(fontSize = 120.sp), color = Color.White)
            Text(stringResource(R.string.home_alarm), style = TextStyle(fontFamily = Inter, fontSize = 18.sp), color = NovaColors.TextSecondary)
            // Drawn as a focused AccentButton: OK is the only thing to press here.
            val shape = RoundedCornerShape(12.dp)
            Box(
                Modifier.width(240.dp).height(42.dp).background(Accent, shape).border(2.dp, Color.White, shape),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    stringResource(R.string.alarm_stop),
                    style = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp),
                    color = NovaColors.Background,
                )
            }
        }
    }
}
