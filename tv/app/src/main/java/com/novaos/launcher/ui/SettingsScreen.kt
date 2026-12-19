package com.novaos.launcher.ui

import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.os.LocaleListCompat
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.novaos.launcher.HotelConfig
import com.novaos.launcher.R
import com.novaos.launcher.SetupStore

// Endonyms: each language is named in itself, so these names are never translated.
private val Languages = listOf(
    "ru" to "Русский", "en" to "English", "uz" to "O'zbekcha", "kk" to "Қазақша",
    "tr" to "Türkçe", "de" to "Deutsch", "zh" to "中文", "ar" to "العربية",
)

private enum class Section(val label: Int) {
    Language(R.string.settings_language),
    Picture(R.string.settings_picture),
    Sound(R.string.settings_sound),
    Wifi(R.string.settings_wifi),
    Bluetooth(R.string.settings_bluetooth),
    SleepTimer(R.string.settings_sleep),
    Subtitles(R.string.settings_subtitles),
    About(R.string.settings_about),
}

@Composable
fun SettingsScreen(config: HotelConfig, connection: Int, onSetup: () -> Unit) {
    var selected by remember { mutableStateOf(Section.Language) }
    val firstFocus = remember { FocusRequester() }
    ScreenScaffold(stringResource(R.string.settings_title)) {
        Row(Modifier.fillMaxSize()) {
            // focusRestorer: D-pad left from the pane returns to the selected row, not the geometrically nearest one.
            Column(
                Modifier.padding(horizontal = 12.dp, vertical = 8.dp).width(250.dp).focusRestorer(firstFocus),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Section.entries.forEach { section ->
                    val isSelected = section == selected
                    NovaTile(
                        onClick = { selected = section },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(42.dp)
                            .then(if (section == Section.Language) Modifier.focusRequester(firstFocus) else Modifier)
                            .onFocusChanged { if (it.isFocused) selected = section },
                        color = if (isSelected) NovaColors.SurfaceHigh else Color.Transparent,
                        focusedColor = NovaColors.SurfaceHigh,
                        idleBorder = false,
                    ) {
                        Row(Modifier.fillMaxSize().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(3.dp, 16.dp).background(if (isSelected) Accent else Color.Transparent, RoundedCornerShape(2.dp)))
                            Spacer(Modifier.width(10.dp))
                            SectionIcon(section, if (isSelected) Accent else NovaColors.TextSecondary)
                            Spacer(Modifier.width(12.dp))
                            Text(
                                stringResource(section.label),
                                style = MaterialTheme.typography.titleMedium,
                                color = if (isSelected) NovaColors.Text else NovaColors.TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
            Column(Modifier.weight(1f).padding(start = 16.dp, top = 8.dp)) {
                Text(stringResource(selected.label), style = MaterialTheme.typography.headlineSmall, color = NovaColors.Text)
                Spacer(Modifier.height(14.dp))
                SectionPane(selected, config, connection, onSetup)
            }
        }
    }
    LaunchedEffect(Unit) { firstFocus.requestFocus() }
}

@Composable
private fun SectionPane(section: Section, config: HotelConfig, connection: Int, onSetup: () -> Unit) {
    val context = LocalContext.current
    when (section) {
        Section.Language -> LanguageGrid(large = false)
        Section.Picture -> SystemSettingsHint(R.string.settings_picture_text, Settings.ACTION_DISPLAY_SETTINGS)
        Section.Sound -> SystemSettingsHint(R.string.settings_sound_text, Settings.ACTION_SOUND_SETTINGS)
        Section.Wifi -> {
            InfoRow(R.string.settings_wifi_network, config.wifi.ssid)
            InfoRow(R.string.settings_wifi_password, config.wifi.password.ifBlank { "—" })
            Spacer(Modifier.height(16.dp))
            SystemSettingsHint(R.string.settings_wifi_text, Settings.ACTION_WIFI_SETTINGS)
        }
        Section.Bluetooth -> SystemSettingsHint(R.string.settings_bluetooth_text, Settings.ACTION_BLUETOOTH_SETTINGS)
        Section.SleepTimer -> SystemSettingsHint(R.string.settings_sleep_text, Settings.ACTION_DREAM_SETTINGS)
        Section.Subtitles -> SystemSettingsHint(R.string.settings_subtitles_text, Settings.ACTION_CAPTIONING_SETTINGS)
        Section.About -> {
            val version = remember { context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty() }
            InfoRow(R.string.settings_about_hotel, config.hotelName)
            InfoRow(R.string.settings_about_room, config.roomNumber)
            InfoRow(R.string.settings_about_server, stringResource(connection))
            InfoRow(R.string.settings_about_version, version)
            InfoRow(R.string.settings_about_android, Build.VERSION.RELEASE)
            InfoRow(R.string.settings_about_model, "${Build.MANUFACTURER} ${Build.MODEL}")
            Spacer(Modifier.height(16.dp))
            NovaTile(onClick = onSetup, color = NovaColors.SurfaceHigh) {
                Text(
                    stringResource(R.string.pair_server),
                    modifier = Modifier.padding(horizontal = 22.dp, vertical = 12.dp),
                    style = MaterialTheme.typography.titleMedium,
                    color = NovaColors.Text,
                )
            }
            Spacer(Modifier.height(16.dp))
            SystemSettingsHint(R.string.settings_about_text, Settings.ACTION_DEVICE_INFO_SETTINGS)
        }
    }
}

/** An app cannot change these TV settings itself, so it says so and opens the system screen. */
@Composable
private fun SystemSettingsHint(text: Int, action: String) {
    val context = LocalContext.current
    Text(
        stringResource(text),
        modifier = Modifier.widthIn(max = 520.dp),
        style = MaterialTheme.typography.bodyLarge,
        color = NovaColors.TextSecondary,
    )
    Spacer(Modifier.height(20.dp))
    NovaTile(
        onClick = { context.startOrNotify(Intent(action), Intent(Settings.ACTION_SETTINGS)) },
        color = NovaColors.SurfaceHigh,
    ) {
        Text(
            stringResource(R.string.settings_open_system),
            modifier = Modifier.padding(horizontal = 22.dp, vertical = 12.dp),
            style = MaterialTheme.typography.titleMedium,
            color = NovaColors.Text,
        )
    }
}

@Composable
private fun InfoRow(label: Int, value: String) {
    Row(Modifier.padding(vertical = 5.dp)) {
        Text(stringResource(label), Modifier.width(170.dp), style = MaterialTheme.typography.bodyLarge, color = NovaColors.TextTertiary)
        Text(value, style = MaterialTheme.typography.titleMedium, color = NovaColors.Text)
    }
}

@Composable
fun LanguageScreen() {
    ScreenScaffold(stringResource(R.string.settings_language)) {
        Text(stringResource(R.string.settings_language_subtitle), style = MaterialTheme.typography.bodyLarge, color = NovaColors.TextSecondary)
        Spacer(Modifier.height(20.dp))
        LanguageGrid(large = true)
    }
}

/** large = the standalone language screen: big cards, and initial focus on the active language. */
@Composable
internal fun LanguageGrid(large: Boolean) {
    val current = AppCompatDelegate.getApplicationLocales().get(0)?.language ?: currentLocale().language
    // Languages without a match show English resources, so English is the one in effect.
    val active = current.takeIf { lang -> Languages.any { it.first == lang } } ?: "en"
    val activeFocus = remember { FocusRequester() }
    val context = LocalContext.current
    val gap = if (large) 20.dp else 12.dp
    Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(gap)) {
        Languages.chunked(4).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                row.forEach { (tag, name) ->
                    val isActive = tag == active
                    NovaTile(
                        onClick = {
                            SetupStore.saveLanguage(context, tag)
                            AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(tag))
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(if (large) 124.dp else 76.dp)
                            .then(if (isActive) Modifier.focusRequester(activeFocus) else Modifier),
                        color = if (isActive) Accent.copy(alpha = 0.18f) else NovaColors.Surface,
                    ) {
                        if (isActive) CheckBadge(if (large) 24.dp else 18.dp, Modifier.align(Alignment.TopEnd).padding(10.dp))
                        Column(Modifier.align(Alignment.BottomStart).padding(if (large) 18.dp else 12.dp)) {
                            Text(
                                name,
                                style = if (large) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.titleLarge,
                                color = NovaColors.Text,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                tag.uppercase(),
                                style = MaterialTheme.typography.labelMedium,
                                color = if (isActive) Accent else NovaColors.TextTertiary,
                            )
                        }
                    }
                }
            }
        }
    }
    if (large) LaunchedEffect(Unit) { runCatching { activeFocus.requestFocus() } }
}

@Composable
internal fun CheckBadge(size: Dp, modifier: Modifier = Modifier) {
    Canvas(modifier.size(size)) {
        val w = this.size.width
        drawCircle(Accent)
        val check = Path().apply {
            moveTo(w * 0.28f, w * 0.52f)
            lineTo(w * 0.44f, w * 0.67f)
            lineTo(w * 0.72f, w * 0.36f)
        }
        drawPath(check, NovaColors.Text, style = Stroke(w * 0.12f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

@Composable
private fun SectionIcon(section: Section, color: Color) {
    Canvas(Modifier.size(20.dp)) {
        val s = size.width
        val strokeWidth = s * 0.09f
        val stroke = Stroke(strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
        fun p(x: Float, y: Float) = Offset(x * s, y * s)
        fun box(w: Float, h: Float) = Size(w * s, h * s)
        fun line(x1: Float, y1: Float, x2: Float, y2: Float) = drawLine(color, p(x1, y1), p(x2, y2), strokeWidth, StrokeCap.Round)
        when (section) {
            Section.Language -> { // globe
                drawCircle(color, s * 0.42f, style = stroke)
                drawOval(color, p(0.3f, 0.08f), box(0.4f, 0.84f), style = stroke)
                line(0.08f, 0.5f, 0.92f, 0.5f)
            }
            Section.Picture -> { // screen on a stand
                drawRoundRect(color, p(0.06f, 0.14f), box(0.88f, 0.56f), CornerRadius(s * 0.08f), style = stroke)
                line(0.3f, 0.86f, 0.7f, 0.86f)
            }
            Section.Sound -> { // speaker with waves
                val speaker = Path().apply {
                    moveTo(s * 0.08f, s * 0.38f); lineTo(s * 0.26f, s * 0.38f); lineTo(s * 0.46f, s * 0.2f)
                    lineTo(s * 0.46f, s * 0.8f); lineTo(s * 0.26f, s * 0.62f); lineTo(s * 0.08f, s * 0.62f); close()
                }
                drawPath(speaker, color, style = stroke)
                drawArc(color, -45f, 90f, false, p(0.36f, 0.3f), box(0.4f, 0.4f), style = stroke)
                drawArc(color, -45f, 90f, false, p(0.16f, 0.1f), box(0.8f, 0.8f), style = stroke)
            }
            Section.Wifi -> { // three arcs over a dot, centred at (0.5, 0.84)
                listOf(0.24f, 0.47f, 0.7f).forEach { r ->
                    drawArc(color, -135f, 90f, false, p(0.5f - r, 0.84f - r), box(2 * r, 2 * r), style = stroke)
                }
                drawCircle(color, s * 0.07f, p(0.5f, 0.84f))
            }
            Section.Bluetooth -> { // headphones
                drawArc(color, 180f, 180f, false, p(0.14f, 0.14f), box(0.72f, 0.72f), style = stroke)
                drawRoundRect(color, p(0.08f, 0.5f), box(0.22f, 0.36f), CornerRadius(s * 0.07f))
                drawRoundRect(color, p(0.7f, 0.5f), box(0.22f, 0.36f), CornerRadius(s * 0.07f))
            }
            Section.SleepTimer -> { // clock
                drawCircle(color, s * 0.42f, style = stroke)
                line(0.5f, 0.5f, 0.5f, 0.26f)
                line(0.5f, 0.5f, 0.67f, 0.5f)
            }
            Section.Subtitles -> { // frame with caption lines
                drawRoundRect(color, p(0.06f, 0.18f), box(0.88f, 0.64f), CornerRadius(s * 0.1f), style = stroke)
                line(0.24f, 0.46f, 0.58f, 0.46f)
                line(0.68f, 0.46f, 0.76f, 0.46f)
                line(0.24f, 0.62f, 0.4f, 0.62f)
                line(0.5f, 0.62f, 0.76f, 0.62f)
            }
            Section.About -> { // "i" in a circle
                drawCircle(color, s * 0.42f, style = stroke)
                drawCircle(color, s * 0.06f, p(0.5f, 0.3f))
                line(0.5f, 0.46f, 0.5f, 0.72f)
            }
        }
    }
}
