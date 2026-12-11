package com.novaos.launcher.ui

import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.novaos.launcher.HotelConfig
import com.novaos.launcher.OPEN_WIFI
import com.novaos.launcher.PinLock
import com.novaos.launcher.R
import com.novaos.launcher.ScreensaverChoices
import com.novaos.launcher.Setup
import com.novaos.launcher.SetupStore
import com.novaos.launcher.Wifi
import com.novaos.launcher.isValidCheckout
import com.novaos.launcher.isValidPin
import com.novaos.launcher.toSetup

private val Steps = listOf(
    R.string.setup_step_language, R.string.setup_step_hotel, R.string.setup_step_wifi,
    R.string.setup_step_screensaver, R.string.setup_step_pin,
)

// Process-wide, so leaving and reopening the PIN prompt does not reset the lock.
private val staffPinLock = PinLock()

/**
 * First-run wizard; with a [saved] setup it is the staff edit mode: PIN first, Back on the first step / Cancel return
 * via [onCancel] without saving. On first run it cannot be left until finished.
 */
@Composable
fun SetupScreen(config: HotelConfig, saved: Setup?, onDone: (Setup) -> Unit, onCancel: () -> Unit) {
    var unlocked by rememberSaveable { mutableStateOf(saved == null) }
    if (unlocked) {
        SetupWizard(initial = saved ?: config.toSetup(), editing = saved != null, onDone = onDone, onCancel = onCancel)
    } else {
        PinPrompt(onUnlocked = { unlocked = true }, onCancel = onCancel)
    }
}

@Composable
private fun SetupWizard(initial: Setup, editing: Boolean, onDone: (Setup) -> Unit, onCancel: () -> Unit) {
    val context = LocalContext.current
    // Saveable: choosing a language recreates the activity, and the step and typed values must survive it.
    var step by rememberSaveable { mutableIntStateOf(0) }
    var draft by rememberSaveable { mutableStateOf(initial) }
    var pin by rememberSaveable { mutableStateOf("") }
    var pin2 by rememberSaveable { mutableStateOf("") }
    // Not remember(step): the memoized ::next would keep writing to the first step's state, so errors never showed.
    var error by remember { mutableStateOf<Int?>(null) }
    val first = remember { FocusRequester() }

    BackHandler {
        if (step > 0) step-- else if (editing) onCancel()
    }

    fun next() {
        val d = draft.normalized()
        error = when (step) {
            1 -> when {
                d.hotelName.isEmpty() -> R.string.setup_error_hotel
                d.roomNumber.isEmpty() -> R.string.setup_error_room
                !isValidCheckout(d.checkoutTime) -> R.string.setup_error_checkout
                d.receptionPhone.isEmpty() -> R.string.setup_error_phone
                else -> null
            }
            2 -> when {
                d.wifiSsid.isEmpty() -> R.string.setup_error_ssid
                d.wifiSecurity != OPEN_WIFI && d.wifiPassword.isEmpty() -> R.string.setup_error_password
                else -> null
            }
            4 -> when {
                !isValidPin(pin) -> R.string.setup_error_pin
                pin != pin2 -> R.string.setup_error_pin_mismatch
                else -> null
            }
            else -> null
        }
        when {
            error != null -> Unit
            step < Steps.lastIndex -> step++
            SetupStore.save(context, d, pin) -> onDone(d)
            else -> error = R.string.setup_error_save
        }
    }

    WizardFrame(stringResource(R.string.setup_step_of, step + 1, Steps.size), step) {
        Text(stringResource(Steps[step]), style = MaterialTheme.typography.headlineSmall, color = NovaColors.Text)
        Spacer(Modifier.height(12.dp))
        Box(Modifier.weight(1f).fillMaxWidth()) {
            key(step) {
                when (step) {
                    0 -> LanguageGrid(large = true) // focuses the active language itself
                    1 -> Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                            Field(R.string.setup_hotel_name, draft.hotelName, { draft = draft.copy(hotelName = it) }, Modifier.weight(1.5f).focusRequester(first))
                            Field(R.string.setup_room, draft.roomNumber, { draft = draft.copy(roomNumber = it) }, Modifier.weight(1f))
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                            Field(R.string.setup_guest, draft.guestName, { draft = draft.copy(guestName = it) }, Modifier.weight(1.5f))
                            Field(R.string.setup_checkout, draft.checkoutTime, { draft = draft.copy(checkoutTime = it) }, Modifier.weight(1f))
                        }
                        Field(
                            R.string.setup_phone, draft.receptionPhone, { draft = draft.copy(receptionPhone = it) },
                            Modifier.width(320.dp), KeyboardType.Phone, ImeAction.Done,
                        )
                    }
                    2 -> Row(horizontalArrangement = Arrangement.spacedBy(32.dp)) {
                        val open = draft.wifiSecurity == OPEN_WIFI
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            // Wi-Fi limits (SSID 32, WPA passphrase 63); also keeps the live QR payload far below QR capacity.
                            Field(R.string.setup_wifi_ssid, draft.wifiSsid, { draft = draft.copy(wifiSsid = it.take(32)) }, Modifier.focusRequester(first))
                            if (!open) {
                                Field(R.string.setup_wifi_password, draft.wifiPassword, { draft = draft.copy(wifiPassword = it.take(63)) }, imeAction = ImeAction.Done)
                            }
                            Text(stringResource(R.string.setup_wifi_security), style = MaterialTheme.typography.labelLarge, color = NovaColors.TextSecondary)
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                listOf("WPA" to "WPA/WPA2", "WEP" to "WEP", OPEN_WIFI to stringResource(R.string.setup_wifi_open)).forEach { (value, label) ->
                                    Choice(label, draft.wifiSecurity == value, { draft = draft.copy(wifiSecurity = value) })
                                }
                            }
                        }
                        // Live preview of the Home card a guest will scan.
                        WifiCard(Wifi(draft.wifiSsid.trim(), if (open) "" else draft.wifiPassword, draft.wifiSecurity))
                    }
                    3 -> Column {
                        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            // Focus starts on the selected option, so OK on entry keeps the value.
                            val focused = draft.screensaverMinutes.takeIf { it in ScreensaverChoices } ?: ScreensaverChoices[0]
                            ScreensaverChoices.forEach { minutes ->
                                Choice(
                                    stringResource(R.string.setup_minutes, minutes),
                                    draft.screensaverMinutes == minutes,
                                    { draft = draft.copy(screensaverMinutes = minutes) },
                                    if (minutes == focused) Modifier.focusRequester(first) else Modifier,
                                )
                            }
                        }
                        Spacer(Modifier.height(18.dp))
                        Text(
                            stringResource(R.string.setup_screensaver_text),
                            Modifier.widthIn(max = 560.dp),
                            style = MaterialTheme.typography.bodyLarge,
                            color = NovaColors.TextSecondary,
                        )
                        Spacer(Modifier.height(16.dp))
                        WizardButton(R.string.setup_open_dream, onClick = {
                            context.startOrNotify(Intent(Settings.ACTION_DREAM_SETTINGS), Intent(Settings.ACTION_SETTINGS))
                        })
                    }
                    else -> Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Text(
                            stringResource(R.string.setup_pin_text),
                            Modifier.widthIn(max = 560.dp),
                            style = MaterialTheme.typography.bodyLarge,
                            color = NovaColors.TextSecondary,
                        )
                        Field(R.string.setup_pin, pin, { pin = digits(it) }, Modifier.width(220.dp).focusRequester(first), KeyboardType.NumberPassword)
                        Field(R.string.setup_pin_repeat, pin2, { pin2 = digits(it) }, Modifier.width(220.dp), KeyboardType.NumberPassword, ImeAction.Done)
                    }
                }
            }
        }
        ErrorText(error?.let { stringResource(it) })
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            if (editing) WizardButton(R.string.setup_cancel, onClick = onCancel)
            Spacer(Modifier.weight(1f))
            if (step > 0) WizardButton(R.string.setup_back, onClick = { step-- })
            WizardButton(if (step == Steps.lastIndex) R.string.setup_finish else R.string.setup_next, primary = true, onClick = ::next)
        }
    }
    LaunchedEffect(step) {
        error = null
        runCatching { first.requestFocus() } // step 0 has no `first`: the grid focuses itself
    }
    // A shown error goes away as soon as the staff edits anything.
    LaunchedEffect(draft, pin, pin2) { error = null }
}

@Composable
private fun PinPrompt(onUnlocked: () -> Unit, onCancel: () -> Unit) {
    val context = LocalContext.current
    BackHandler(onBack = onCancel)
    var pin by remember { mutableStateOf("") }
    var wrong by remember { mutableStateOf(false) }
    val now by rememberNow()
    val lockedSeconds = ((staffPinLock.remaining(now) + 999) / 1000).toInt()
    val focus = remember { FocusRequester() }
    WizardFrame(stringResource(R.string.setup_pin_title), step = null) {
        Text(stringResource(R.string.setup_pin_prompt), style = MaterialTheme.typography.bodyLarge, color = NovaColors.TextSecondary)
        Spacer(Modifier.height(16.dp))
        NovaTextField(
            pin,
            onValueChange = { value ->
                if (staffPinLock.remaining(System.currentTimeMillis()) > 0) return@NovaTextField
                pin = digits(value)
                if (pin.length == 4) {
                    if (SetupStore.checkPin(context, pin)) {
                        staffPinLock.reset()
                        onUnlocked()
                    } else {
                        staffPinLock.fail(System.currentTimeMillis())
                        wrong = true
                        pin = ""
                    }
                }
            },
            modifier = Modifier.width(220.dp).focusRequester(focus),
            keyboardType = KeyboardType.NumberPassword,
            imeAction = ImeAction.Done,
            readOnly = lockedSeconds > 0,
        )
        Spacer(Modifier.height(12.dp))
        ErrorText(
            when {
                lockedSeconds > 0 -> stringResource(R.string.setup_pin_locked, lockedSeconds)
                wrong -> stringResource(R.string.setup_pin_wrong)
                else -> null
            },
        )
    }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
}

private fun digits(value: String) = value.filter { it in '0'..'9' }.take(4)

/** Header (logo, title, step counter and dots) over the content; no "Back — home" hint, since Back here goes a step back. */
@Composable
private fun WizardFrame(counter: String, step: Int?, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .background(NovaColors.Background)
            .padding(horizontal = SafeHorizontal, vertical = SafeVertical),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            NovaLogo(26.dp)
            Spacer(Modifier.width(12.dp))
            Text(stringResource(R.string.setup_title), style = MaterialTheme.typography.headlineMedium, color = NovaColors.Text)
            Spacer(Modifier.weight(1f))
            Text(counter, style = MaterialTheme.typography.bodyMedium, color = NovaColors.TextTertiary)
            if (step != null) {
                Spacer(Modifier.width(14.dp))
                Steps.indices.forEach { i ->
                    Box(
                        Modifier
                            .padding(start = 6.dp)
                            .size(if (i == step) 22.dp else 8.dp, 8.dp)
                            .background(if (i <= step) Accent else NovaColors.Border, CircleShape),
                    )
                }
            }
        }
        Spacer(Modifier.height(18.dp))
        Column(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 8.dp), content = content)
    }
}

@Composable
private fun ErrorText(text: String?) {
    Text(text.orEmpty(), style = MaterialTheme.typography.bodyLarge, color = NovaColors.Error)
}

@Composable
private fun WizardButton(label: Int, onClick: () -> Unit, primary: Boolean = false) {
    NovaTile(onClick = onClick, color = if (primary) Accent else NovaColors.SurfaceHigh) {
        Text(
            stringResource(label),
            modifier = Modifier.padding(horizontal = 26.dp, vertical = 12.dp),
            style = MaterialTheme.typography.titleMedium,
            color = NovaColors.Text,
        )
    }
}

/** A selectable option, styled like the active language card. */
@Composable
private fun Choice(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    NovaTile(onClick = onClick, modifier = modifier.height(44.dp), color = if (selected) Accent.copy(alpha = 0.18f) else NovaColors.Surface) {
        // The check tells "selected" apart from "focused" (the focus ring), like the active language card.
        Row(
            Modifier.align(Alignment.Center).padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (selected) CheckBadge(18.dp)
            Text(label, style = MaterialTheme.typography.titleMedium, color = if (selected) Accent else NovaColors.Text)
        }
    }
}

@Composable
private fun Field(
    label: Int,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    keyboardType: KeyboardType = KeyboardType.Text,
    imeAction: ImeAction = ImeAction.Next,
) {
    Column(modifier) {
        Text(stringResource(label), style = MaterialTheme.typography.labelLarge, color = NovaColors.TextSecondary)
        Spacer(Modifier.height(6.dp))
        NovaTextField(value, onValueChange, Modifier.fillMaxWidth(), keyboardType, imeAction)
    }
}

/**
 * Single-line text field for the remote: D-pad focus does not pop the keyboard, OK opens it,
 * D-pad up/down leaves the field, the IME action moves on.
 */
@Composable
private fun NovaTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    keyboardType: KeyboardType = KeyboardType.Text,
    imeAction: ImeAction = ImeAction.Next,
    readOnly: Boolean = false,
) {
    var focused by remember { mutableStateOf(false) }
    // The String BasicTextField ignores showKeyboardOnFocus and opens the IME on focus: stay read-only (no IME) until OK.
    var typing by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val shape = RoundedCornerShape(14.dp)
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier
            .onFocusChanged {
                focused = it.isFocused
                if (!it.isFocused) typing = false
            }
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (event.key) {
                    Key.DirectionUp -> focusManager.moveFocus(FocusDirection.Up)
                    Key.DirectionDown -> focusManager.moveFocus(FocusDirection.Down)
                    // Until OK starts typing, left/right go to the neighbour field instead of moving the hidden cursor.
                    Key.DirectionLeft -> !typing && focusManager.moveFocus(FocusDirection.Left)
                    Key.DirectionRight -> !typing && focusManager.moveFocus(FocusDirection.Right)
                    Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> {
                        typing = true
                        keyboard?.show()
                        true
                    }
                    else -> false
                }
            }
            .scale(if (focused) 1.04f else 1f),
        readOnly = readOnly || !typing,
        singleLine = true,
        textStyle = MaterialTheme.typography.titleMedium.copy(color = NovaColors.Text),
        cursorBrush = SolidColor(Accent),
        visualTransformation = if (keyboardType == KeyboardType.NumberPassword) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType, imeAction = imeAction, showKeyboardOnFocus = false),
        keyboardActions = KeyboardActions(
            onNext = { focusManager.moveFocus(FocusDirection.Next) },
            onDone = { keyboard?.hide(); focusManager.moveFocus(FocusDirection.Down) },
        ),
        decorationBox = { inner ->
            Box(
                Modifier
                    .height(44.dp)
                    .background(if (focused) NovaColors.SurfaceHigh else NovaColors.Surface, shape)
                    .border(if (focused) 2.dp else 1.dp, if (focused) Accent else NovaColors.Border, shape)
                    .padding(horizontal = 14.dp),
                contentAlignment = Alignment.CenterStart,
            ) { inner() }
        },
    )
}
