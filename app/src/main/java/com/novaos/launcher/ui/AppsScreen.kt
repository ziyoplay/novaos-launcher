package com.novaos.launcher.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.novaos.launcher.InstalledApp
import com.novaos.launcher.R
import com.novaos.launcher.launchApp
import com.novaos.launcher.loadInstalledApps
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun AppsScreen() {
    val context = LocalContext.current
    val apps by produceState<List<InstalledApp>?>(null) {
        value = withContext(Dispatchers.IO) { runCatching { loadInstalledApps(context) }.getOrDefault(emptyList()) }
    }
    ScreenScaffold(stringResource(R.string.apps_title)) {
        val list = apps
        when {
            list == null -> Text(stringResource(R.string.apps_loading), style = MaterialTheme.typography.bodyLarge, color = NovaColors.TextSecondary)
            list.isEmpty() -> Text(stringResource(R.string.apps_empty), style = MaterialTheme.typography.bodyLarge, color = NovaColors.TextSecondary)
            else -> AppsGrid(list)
        }
    }
}

@Composable
private fun AppsGrid(apps: List<InstalledApp>) {
    val context = LocalContext.current
    val first = remember { FocusRequester() }
    // Only once: the first item is recomposed when scrolled back into view and must not steal focus then.
    var focused by remember { mutableStateOf(false) }
    LazyVerticalGrid(
        columns = GridCells.Fixed(6),
        contentPadding = PaddingValues(12.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        itemsIndexed(apps, key = { _, app -> app.packageName }) { i, app ->
            NovaTile(
                onClick = { launchApp(context, app.packageName) },
                modifier = Modifier.fillMaxWidth().then(if (i == 0) Modifier.focusRequester(first) else Modifier),
            ) {
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    val icon = app.icon
                    if (icon != null) Image(icon, contentDescription = null, modifier = Modifier.size(52.dp))
                    else Spacer(Modifier.size(52.dp))
                    Spacer(Modifier.height(10.dp))
                    Text(app.label, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            if (i == 0) LaunchedEffect(Unit) {
                if (!focused) runCatching { first.requestFocus() }.onSuccess { focused = true }
            }
        }
    }
}
