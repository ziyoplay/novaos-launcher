package com.novaos.launcher.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.novaos.launcher.InstalledApp
import com.novaos.launcher.R
import com.novaos.launcher.launchApp
import com.novaos.launcher.loadInstalledApps
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun AppsScreen(room: String) {
    val context = LocalContext.current
    val apps by produceState<List<InstalledApp>?>(null) {
        value = withContext(Dispatchers.IO) { runCatching { loadInstalledApps(context) }.getOrDefault(emptyList()) }
    }
    PageScaffold(stringResource(R.string.apps_title), room) {
        val list = apps
        when {
            list == null -> Text(stringResource(R.string.apps_loading), style = TextStyle(fontFamily = Inter, fontSize = 13.5.sp), color = NovaColors.TextSecondary)
            list.isEmpty() -> Text(stringResource(R.string.apps_empty), style = TextStyle(fontFamily = Inter, fontSize = 13.5.sp), color = NovaColors.TextSecondary)
            else -> AppsGrid(list)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class) // BringIntoViewSpec
@Composable
private fun AppsGrid(apps: List<InstalledApp>) {
    val context = LocalContext.current
    val first = remember { FocusRequester() }
    // Only once: the first item is recomposed when scrolled back into view and must not steal focus then.
    var focused by remember { mutableStateOf(false) }
    // Scroll a focused tile 12 dp clear of the edge: the grid clips, and the scaled tile and its ring stick out.
    val margin = with(LocalDensity.current) { 12.dp.toPx() }
    val spec = remember(margin) {
        object : BringIntoViewSpec {
            override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float {
                val start = offset - margin
                val end = offset + size + margin
                return when {
                    start < 0 -> start
                    end > containerSize -> end - containerSize
                    else -> 0f
                }
            }
        }
    }
    CompositionLocalProvider(LocalBringIntoViewSpec provides spec) { LazyVerticalGrid(
        columns = GridCells.Fixed(6),
        contentPadding = PaddingValues(start = 8.dp, top = 12.dp, end = 8.dp, bottom = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(13.5.dp),
        verticalArrangement = Arrangement.spacedBy(13.5.dp),
    ) {
        itemsIndexed(apps, key = { _, app -> app.packageName }) { i, app ->
            // The menu tile style of the Main mockup.
            NovaTile(
                onClick = { launchApp(context, app.packageName) },
                modifier = Modifier.fillMaxWidth().height(106.5.dp).then(if (i == 0) Modifier.focusRequester(first) else Modifier),
                shape = RoundedCornerShape(13.5.dp),
                color = Color(0xE0151A22),
                focusedColor = NovaColors.SurfaceFocus,
                idleBorderColor = Color.White.copy(alpha = 0.08f),
            ) {
                Column(
                    Modifier.fillMaxSize().padding(horizontal = 9.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(9.dp, Alignment.CenterVertically),
                ) {
                    val icon = app.icon
                    if (icon != null) Image(icon, contentDescription = null, modifier = Modifier.size(48.dp))
                    else Spacer(Modifier.size(48.dp))
                    Text(
                        app.label,
                        style = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Medium, fontSize = 12.sp),
                        color = NovaColors.Text,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (i == 0) LaunchedEffect(Unit) {
                if (!focused) runCatching { first.requestFocus() }.onSuccess { focused = true }
            }
        }
    } }
}
