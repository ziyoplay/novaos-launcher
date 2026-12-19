package com.novaos.launcher.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.novaos.launcher.HotelConfig
import com.novaos.launcher.HotelSession
import com.novaos.launcher.R

/** Messages from reception, newest first. Opening the screen marks them all read (the Home counter drops to zero). */
@Composable
fun MessagesScreen(config: HotelConfig, onRead: (Long) -> Unit) {
    val context = LocalContext.current
    // Read state on entry: the messages that were new keep their dot while the screen is open.
    val seen = remember { config.readThrough }
    LaunchedEffect(config.messages) {
        val last = config.messages.maxOfOrNull { it.id } ?: return@LaunchedEffect
        HotelSession(context).read(config.stayId, last)
        onRead(last)
    }
    PageScaffold(stringResource(R.string.home_messages), config.roomNumber) {
        if (config.messages.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(stringResource(R.string.home_messages_empty), style = TextStyle(fontFamily = Inter, fontSize = 15.sp), color = NovaColors.TextSecondary)
            }
            return@PageScaffold
        }
        val first = remember { FocusRequester() }
        val locale = currentLocale()
        LazyColumn(
            Modifier.widthIn(max = 690.dp),
            contentPadding = PaddingValues(vertical = 6.dp, horizontal = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            itemsIndexed(config.messages.sortedByDescending { it.id }, key = { _, m -> m.id }) { i, message ->
                // Focusable, so the D-pad scrolls through a long list.
                NovaTile(
                    onClick = {},
                    modifier = Modifier.fillMaxWidth().then(if (i == 0) Modifier.focusRequester(first) else Modifier),
                    shape = RoundedCornerShape(13.5.dp),
                    color = NovaColors.Surface.copy(alpha = 0.92f),
                    focusedColor = NovaColors.SurfaceFocus,
                    idleBorderColor = Color.White.copy(alpha = 0.08f),
                ) {
                    Column(Modifier.padding(horizontal = 16.5.dp, vertical = 13.5.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (message.id > seen) {
                                Box(Modifier.size(7.5.dp).background(Accent, CircleShape))
                                Spacer(Modifier.width(7.5.dp))
                            }
                            Text(
                                message.title.ifBlank { stringResource(R.string.messages_from) },
                                Modifier.weight(1f),
                                style = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp),
                                color = NovaColors.Text,
                                maxLines = 1,
                            )
                            if (message.created > 0) {
                                Text(formatSkeleton(message.created, locale, "dMMMHm"), style = TextStyle(fontFamily = Inter, fontSize = 12.sp), color = NovaColors.TextTertiary)
                            }
                        }
                        Spacer(Modifier.size(4.5.dp))
                        Text(message.text, style = TextStyle(fontFamily = Inter, fontSize = 13.5.sp, lineHeight = 19.5.sp), color = NovaColors.TextOnSky)
                    }
                }
                if (i == 0) LaunchedEffect(Unit) { runCatching { first.requestFocus() } }
            }
        }
    }
}
