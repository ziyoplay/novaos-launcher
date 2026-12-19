package com.novaos.launcher.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.novaos.launcher.InfoItem
import com.novaos.launcher.R
import com.novaos.launcher.Screen

@Composable
fun InfoScreen(kind: Screen, items: List<InfoItem>) {
    val title = stringResource(if (kind == Screen.Spa) R.string.info_spa_title else R.string.info_city_title)
    ScreenScaffold(title) {
        if (items.isEmpty()) {
            Text(stringResource(R.string.info_empty), style = MaterialTheme.typography.bodyLarge, color = NovaColors.TextSecondary)
        } else {
            InfoGrid(items)
        }
    }
}

@Composable
private fun InfoGrid(items: List<InfoItem>) {
    val first = remember { FocusRequester() }
    // Only once: the first card is recomposed when scrolled back into view and must not steal focus then.
    var focused by remember { mutableStateOf(false) }
    LazyVerticalGrid(
        columns = GridCells.Fixed(3),
        contentPadding = PaddingValues(14.dp),
        horizontalArrangement = Arrangement.spacedBy(20.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        itemsIndexed(items) { i, item ->
            // Cards only show text; focus lets the guest move through them with the D-pad.
            NovaTile(
                onClick = {},
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth().height(150.dp).then(if (i == 0) Modifier.focusRequester(first) else Modifier),
            ) {
                Column(Modifier.fillMaxSize().padding(18.dp)) {
                    Text(item.title, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (item.subtitle.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(item.subtitle, style = MaterialTheme.typography.bodyMedium, color = Accent, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    if (item.details.isNotBlank()) {
                        Spacer(Modifier.height(8.dp))
                        Text(item.details, style = MaterialTheme.typography.bodyMedium, color = NovaColors.TextTertiary, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            if (i == 0) LaunchedEffect(Unit) {
                if (!focused) runCatching { first.requestFocus() }.onSuccess { focused = true }
            }
        }
    }
}
