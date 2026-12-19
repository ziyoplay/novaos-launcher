package com.novaos.launcher.ui

import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.novaos.launcher.R
import com.novaos.launcher.ServerApi
import com.novaos.launcher.ServerError
import kotlinx.coroutines.*

@Composable
internal fun PairingScreen(
    initial: String, denied: Boolean, onCancel: (() -> Unit)?,
    onLinked: (origin: String, token: String) -> Unit,
) {
    val context = LocalContext.current
    var address by rememberSaveable { mutableStateOf(initial) }
    var connecting by remember { mutableStateOf(false) }
    var code by remember { mutableStateOf("") }
    var remaining by remember { mutableIntStateOf(0) }
    var error by remember { mutableIntStateOf(0) }
    val action = remember { FocusRequester() }
    fun edit() {
        connecting = false
        code = ""
        error = 0
    }
    BackHandler { if (connecting) edit() else onCancel?.invoke() }
    LaunchedEffect(connecting, denied) {
        action.requestFocus()
        if (!connecting || denied) return@LaunchedEffect
        val api = runCatching { ServerApi(address) }.getOrNull()
        if (api == null) {
            edit()
            error = R.string.pair_format
            return@LaunchedEffect
        }
        try {
            val pair = withContext(Dispatchers.IO) { api.requestPairing() }
            code = pair.code
            remaining = 600
            val deadline = SystemClock.elapsedRealtime() + 600_000
            var pollAt = 0L
            while (isActive && remaining > 0) {
                delay(1000)
                val now = SystemClock.elapsedRealtime()
                remaining = ((deadline - now + 999) / 1000).toInt().coerceAtLeast(0)
                if (now < pollAt) continue
                pollAt = now + 3000
                try {
                    val token = withContext(Dispatchers.IO) { api.claim(pair.secret) }
                    error = 0
                    if (token != null) {
                        onLinked(api.origin, token)
                        return@LaunchedEffect
                    }
                } catch (e: java.io.IOException) {
                    if (e is ServerError) throw e
                    error = R.string.pair_error
                }
            }
            throw ServerError(410)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            edit()
            error = when ((e as? ServerError)?.status) {
                410 -> R.string.pair_expired
                429 -> R.string.pair_slow
                else -> R.string.pair_error
            }
        }
    }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        NovaBackground(null)
        Box(Modifier.fillMaxSize().background(NovaColors.Background.copy(alpha = .42f)))
        val shape = RoundedCornerShape(20.dp)
        Column(
            Modifier.width(510.dp).background(NovaColors.Surface.copy(alpha = .94f), shape)
                .border(1.dp, NovaColors.Border, shape).padding(30.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                NovaLogo(28.dp)
                Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineSmall, color = NovaColors.Text)
            }
            Text(stringResource(if (connecting) R.string.pair_hint else R.string.pair_title),
                style = MaterialTheme.typography.headlineMedium, color = NovaColors.Text, textAlign = TextAlign.Center)
            if (connecting) {
                if (code.isEmpty()) {
                    Text(stringResource(R.string.pair_connecting), color = NovaColors.TextSecondary)
                } else {
                    Text(code, style = MaterialTheme.typography.displayLarge.copy(letterSpacing = 10.sp), color = NovaColors.Text)
                    Text(stringResource(R.string.pair_left, remaining / 60, remaining % 60), color = NovaColors.TextSecondary)
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(stringResource(R.string.pair_server), style = MaterialTheme.typography.labelLarge, color = NovaColors.TextSecondary)
                    NovaTextField(address, { address = it.take(250); error = 0 }, Modifier.fillMaxWidth(),
                        keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done)
                }
            }
            if (denied || error != 0) {
                Text(stringResource(if (denied) R.string.pair_access else error), color = NovaColors.Error,
                    style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
            }
            NovaTile({
                when {
                    denied -> context.startOrNotify(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + context.packageName)))
                    connecting -> edit()
                    else -> { error = 0; connecting = true }
                }
            }, Modifier.focusRequester(action), color = if (connecting) NovaColors.SurfaceHigh else Accent) {
                val label = when {
                    denied -> R.string.pair_settings
                    connecting -> R.string.pair_change
                    else -> R.string.pair_get
                }
                Text(stringResource(label), Modifier.padding(horizontal = 24.dp, vertical = 12.dp),
                    style = MaterialTheme.typography.titleMedium, color = NovaColors.Text)
            }
        }
    }
}
