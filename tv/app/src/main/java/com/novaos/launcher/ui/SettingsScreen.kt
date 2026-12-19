package com.novaos.launcher.ui

import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.os.LocaleListCompat
import androidx.tv.material3.Text
import com.novaos.launcher.HotelConfig
import com.novaos.launcher.R
import com.novaos.launcher.SetupStore

// Endonyms: each language is named in itself, so these names are never translated.
// The English name under each one, as in the Language mockup, is not translated either.
private val Languages = listOf(
    Triple("ru", "Русский", "Russian"), Triple("en", "English", "English"), Triple("uz", "O'zbekcha", "Uzbek"),
    Triple("kk", "Қазақша", "Kazakh"), Triple("tr", "Türkçe", "Turkish"), Triple("de", "Deutsch", "German"),
    Triple("zh", "中文", "Chinese"), Triple("ar", "العربية", "Arabic"),
)

private enum class Section(val label: Int, val icon: Int) {
    Language(R.string.settings_language, R.drawable.ic_home_language),
    Picture(R.string.settings_picture, R.drawable.ic_set_picture),
    Sound(R.string.settings_sound, R.drawable.ic_set_sound),
    Wifi(R.string.settings_wifi, R.drawable.ic_set_wifi),
    Bluetooth(R.string.settings_bluetooth, R.drawable.ic_set_bluetooth),
    SleepTimer(R.string.settings_sleep, R.drawable.ic_set_sleep),
    Subtitles(R.string.settings_subtitles, R.drawable.ic_set_subtitles),
    About(R.string.settings_about, R.drawable.ic_set_about),
}

/** Body text of the mockups: Inter 18 px. */
private val RowText = TextStyle(fontFamily = Inter, fontSize = 13.5.sp)

// Sizes follow the Settings mockup (1280x720 px canvas) at 0.75 dp per px; only the layout and style: no fake sliders.
@Composable
fun SettingsScreen(config: HotelConfig, connection: Int, onSetup: () -> Unit) {
    var selected by remember { mutableStateOf(Section.Language) }
    val firstFocus = remember { FocusRequester() }
    PageScaffold(stringResource(R.string.settings_title), config.roomNumber) {
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            // focusRestorer: D-pad left from the pane returns to the selected row, not the geometrically nearest one.
            Column(Modifier.width(247.5.dp).focusRestorer(firstFocus), verticalArrangement = Arrangement.spacedBy(4.5.dp)) {
                Section.entries.forEach { section ->
                    val isSelected = section == selected
                    val color = if (isSelected) Color.White else NovaColors.TextOnSky
                    NovaTile(
                        onClick = { selected = section },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(40.5.dp)
                            .then(if (section == Section.Language) Modifier.focusRequester(firstFocus) else Modifier)
                            .onFocusChanged { if (it.isFocused) selected = section },
                        shape = RoundedCornerShape(10.5.dp),
                        color = if (isSelected) NovaColors.SurfaceFocus else Color.Transparent,
                        focusedColor = NovaColors.SurfaceFocus,
                        idleBorder = false,
                    ) {
                        Row(
                            Modifier.fillMaxSize().padding(horizontal = 13.5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.5.dp),
                        ) {
                            Image(painterResource(section.icon), null, Modifier.size(16.5.dp), colorFilter = ColorFilter.tint(color))
                            Text(
                                stringResource(section.label),
                                Modifier.weight(1f),
                                style = RowText.copy(fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal),
                                color = color,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (section == Section.Language) {
                                Text(languageName(), style = TextStyle(fontFamily = Inter, fontSize = 12.sp), color = NovaColors.TextTertiary, maxLines = 1)
                            }
                        }
                    }
                }
            }
            val panel = RoundedCornerShape(16.5.dp)
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .background(NovaColors.Surface.copy(alpha = 0.9f), panel)
                    .border(1.dp, Color.White.copy(alpha = 0.08f), panel)
                    .padding(horizontal = 24.dp, vertical = 21.dp),
            ) {
                Text(stringResource(selected.label), style = PageTitle.copy(fontSize = 21.sp), color = NovaColors.Text)
                Spacer(Modifier.height(4.5.dp))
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
        Section.Language -> {
            Spacer(Modifier.height(10.dp))
            LanguageGrid(large = false)
        }
        Section.Picture -> SystemSettingsHint(R.string.settings_picture_text, Settings.ACTION_DISPLAY_SETTINGS)
        Section.Sound -> SystemSettingsHint(R.string.settings_sound_text, Settings.ACTION_SOUND_SETTINGS)
        Section.Wifi -> {
            SystemSettingsHint(R.string.settings_wifi_text, Settings.ACTION_WIFI_SETTINGS) {
                InfoRow(R.string.settings_wifi_network, config.wifi.ssid)
                InfoRow(R.string.settings_wifi_password, config.wifi.password.ifBlank { "—" }, last = true)
            }
        }
        Section.Bluetooth -> SystemSettingsHint(R.string.settings_bluetooth_text, Settings.ACTION_BLUETOOTH_SETTINGS)
        Section.SleepTimer -> SystemSettingsHint(R.string.settings_sleep_text, Settings.ACTION_DREAM_SETTINGS)
        Section.Subtitles -> SystemSettingsHint(R.string.settings_subtitles_text, Settings.ACTION_CAPTIONING_SETTINGS)
        Section.About -> {
            val version = remember { context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty() }
            SystemSettingsHint(R.string.settings_about_text, Settings.ACTION_DEVICE_INFO_SETTINGS, extra = {
                Spacer(Modifier.width(12.dp))
                NovaTile(onClick = onSetup, Modifier.height(42.dp), shape = RoundedCornerShape(12.dp), color = ButtonFill, idleBorderColor = ButtonBorder) {
                    Text(
                        stringResource(R.string.pair_server),
                        Modifier.align(Alignment.Center).padding(horizontal = 18.dp),
                        style = RowText.copy(fontWeight = FontWeight.SemiBold),
                        color = NovaColors.Text,
                    )
                }
            }) {
                InfoRow(R.string.settings_about_hotel, config.hotelName)
                InfoRow(R.string.settings_about_room, config.roomNumber)
                InfoRow(R.string.settings_about_server, stringResource(connection))
                InfoRow(R.string.settings_about_version, version)
                InfoRow(R.string.settings_about_android, Build.VERSION.RELEASE)
                InfoRow(R.string.settings_about_model, "${Build.MANUFACTURER} ${Build.MODEL}", last = true)
            }
        }
    }
}

/** An app cannot change these TV settings itself, so it says so (as the pane subtitle) and opens the system screen. */
@Composable
private fun SystemSettingsHint(
    text: Int, action: String,
    extra: @Composable () -> Unit = {},
    rows: @Composable () -> Unit = {},
) {
    val context = LocalContext.current
    Text(stringResource(text), Modifier.widthIn(max = 520.dp), style = TextStyle(fontFamily = Inter, fontSize = 12.sp, lineHeight = 17.sp), color = NovaColors.TextSecondary)
    Spacer(Modifier.height(10.5.dp))
    rows()
    Spacer(Modifier.height(18.dp))
    Row {
        AccentButton(stringResource(R.string.settings_open_system), { context.startOrNotify(Intent(action), Intent(Settings.ACTION_SETTINGS)) })
        extra()
    }
}

/** A row of the mockup pane: label on the left, value on the right, a divider below. */
@Composable
private fun InfoRow(label: Int, value: String, last: Boolean = false) {
    Row(Modifier.fillMaxWidth().padding(vertical = 10.5.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(label), style = RowText, color = NovaColors.Text)
        Spacer(Modifier.width(16.dp).weight(1f))
        Text(value, style = RowText, color = NovaColors.TextOnSky, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    if (!last) Box(Modifier.fillMaxWidth().height(1.dp).background(NovaColors.Border))
}

/** The endonym of the language in effect (English for languages without their own strings). */
@Composable
private fun languageName(): String {
    val current = AppCompatDelegate.getApplicationLocales().get(0)?.language ?: currentLocale().language
    return Languages.firstOrNull { it.first == current }?.second ?: "English"
}

// Sizes follow the Language mockup (1280x720 px canvas) at 0.75 dp per px.
@Composable
fun LanguageScreen() {
    PageScaffold(title = null, room = null) {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Image(painterResource(R.drawable.ic_home_language), null, Modifier.size(36.dp), colorFilter = ColorFilter.tint(Accent))
                Text(stringResource(R.string.language_title), style = PageTitle.copy(fontSize = 30.sp), color = NovaColors.Text)
                Text(stringResource(R.string.language_others), style = TextStyle(fontFamily = Inter, fontSize = 15.sp), color = NovaColors.TextSecondary)
            }
            LanguageGrid(large = true)
            Text(
                stringResource(R.string.language_note),
                Modifier.fillMaxWidth(),
                style = TextStyle(fontFamily = Inter, fontSize = 11.25.sp),
                color = NovaColors.TextSecondary,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/** The 4×2 language cards of the mockup; large = a standalone screen, which puts the initial focus on the active language. */
@Composable
internal fun LanguageGrid(large: Boolean) {
    val current = AppCompatDelegate.getApplicationLocales().get(0)?.language ?: currentLocale().language
    // Languages without a match show English resources, so English is the one in effect.
    val active = current.takeIf { lang -> Languages.any { it.first == lang } } ?: "en"
    val activeFocus = remember { FocusRequester() }
    val context = LocalContext.current
    val gap = if (large) 15.dp else 10.5.dp
    // Padding: room for the 1.08 focus scale.
    Column(Modifier.padding(vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(gap)) {
        Languages.chunked(4).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                row.forEach { (tag, name, english) ->
                    val isActive = tag == active
                    NovaTile(
                        onClick = {
                            SetupStore.saveLanguage(context, tag)
                            AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(tag))
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(if (large) 78.dp else 63.dp)
                            .then(if (isActive) Modifier.focusRequester(activeFocus) else Modifier),
                        shape = RoundedCornerShape(13.5.dp),
                        color = if (isActive) NovaColors.SurfaceFocus else NovaColors.Surface.copy(alpha = 0.88f),
                        idleBorderColor = if (isActive) Accent else Color.White.copy(alpha = 0.08f),
                    ) {
                        Row(
                            Modifier.fillMaxSize().padding(horizontal = if (large) 18.dp else 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(
                                    name,
                                    style = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = if (large) 16.5.sp else 14.sp),
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(english, style = TextStyle(fontFamily = Inter, fontSize = 11.25.sp), color = NovaColors.TextSecondary, maxLines = 1)
                            }
                            if (isActive) CheckBadge(if (large) 24.dp else 18.dp)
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
        drawPath(check, NovaColors.Background, style = Stroke(w * 0.12f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}
