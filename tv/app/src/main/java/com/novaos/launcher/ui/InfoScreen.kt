package com.novaos.launcher.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.novaos.launcher.HotelConfig
import com.novaos.launcher.InfoItem
import com.novaos.launcher.R
import com.novaos.launcher.Screen
import com.novaos.launcher.qrImageBitmap
import java.text.NumberFormat

/** Spa and services, or the city guide: cards the administrator fills in on the "Hotel" page. */
@Composable
fun InfoScreen(kind: Screen, config: HotelConfig) {
    val spa = kind == Screen.Spa
    val items = if (spa) config.spa else config.city
    PageScaffold(
        stringResource(if (spa) R.string.info_spa_title else R.string.info_city_title),
        config.roomNumber,
        note = if (spa) stringResource(R.string.info_spa_book, config.receptionPhone) else null,
    ) {
        if (items.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(stringResource(R.string.info_empty), style = TextStyle(fontFamily = Inter, fontSize = 15.sp), color = NovaColors.TextSecondary)
            }
        } else {
            val locale = currentLocale()
            val number = remember(locale) { NumberFormat.getIntegerInstance(locale) }
            InfoGrid(items) { item ->
                if (spa) SpaCard(item, item.price?.let { "${number.format(it)} ${config.roomService.currency}".trimEnd() }) else CityCard(item)
            }
        }
    }
}

@Composable
private fun InfoGrid(items: List<InfoItem>, card: @Composable (InfoItem) -> Unit) {
    val first = remember { FocusRequester() }
    // Only once: the first card is recomposed when scrolled back into view and must not steal focus then.
    var focused by remember { mutableStateOf(false) }
    LazyVerticalGrid(
        columns = GridCells.Fixed(3),
        contentPadding = PaddingValues(8.dp),
        horizontalArrangement = Arrangement.spacedBy(13.5.dp),
        verticalArrangement = Arrangement.spacedBy(13.5.dp),
    ) {
        itemsIndexed(items) { i, item ->
            // Cards only show information; focus lets the guest move through them with the D-pad.
            NovaTile(
                onClick = {},
                modifier = Modifier.fillMaxWidth().height(201.dp).then(if (i == 0) Modifier.focusRequester(first) else Modifier),
                shape = RoundedCornerShape(13.5.dp),
                color = NovaColors.Surface.copy(alpha = 0.92f),
                focusedColor = NovaColors.SurfaceFocus,
                idleBorderColor = Color.White.copy(alpha = 0.08f),
            ) { card(item) }
            if (i == 0) LaunchedEffect(Unit) {
                if (!focused) runCatching { first.requestFocus() }.onSuccess { focused = true }
            }
        }
    }
}

private val TitleStyle = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp)
private val NoteStyle = TextStyle(fontFamily = Inter, fontSize = 11.25.sp, lineHeight = 15.sp)

/** Photo (or the spa tile colour), title, description, then opening hours and price. */
@Composable
private fun SpaCard(item: InfoItem, price: String?) {
    Column(Modifier.fillMaxSize()) {
        val photo = rememberAssetBitmap(item.image)
        Box(
            Modifier
                .fillMaxWidth()
                .height(84.dp)
                .clip(RoundedCornerShape(topStart = 13.5.dp, topEnd = 13.5.dp))
                .background(NovaColors.Tiles[2]),
            contentAlignment = Alignment.Center,
        ) {
            if (photo != null) Image(photo, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            else Image(painterResource(R.drawable.ic_home_spa), null, Modifier.size(30.dp))
        }
        Column(Modifier.weight(1f).padding(horizontal = 12.dp, vertical = 10.5.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(item.title, style = TitleStyle, color = NovaColors.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(item.details, style = NoteStyle, color = NovaColors.TextSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.weight(1f))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(item.subtitle, Modifier.weight(1f), style = TextStyle(fontFamily = Inter, fontSize = 12.sp), color = NovaColors.TextOnSky, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (price != null) {
                    Spacer(Modifier.width(8.dp))
                    Text(price, style = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 12.sp), color = Color.White, maxLines = 1)
                }
            }
        }
    }
}

/** Place, distance, description, and a QR code that opens the map on the guest's phone. */
@Composable
private fun CityCard(item: InfoItem) {
    Column(Modifier.fillMaxSize().padding(horizontal = 13.5.dp, vertical = 12.dp)) {
        Text(item.title, style = TitleStyle, color = NovaColors.Text, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (item.subtitle.isNotBlank()) {
            Row(Modifier.padding(top = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                Image(painterResource(R.drawable.ic_home_city), null, Modifier.size(13.5.dp), colorFilter = ColorFilter.tint(Accent))
                Spacer(Modifier.width(4.5.dp))
                Text(item.subtitle, style = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 12.sp), color = Accent, maxLines = 1)
            }
        }
        Spacer(Modifier.height(7.5.dp))
        Row(Modifier.weight(1f)) {
            Text(item.details, Modifier.weight(1f), style = NoteStyle, color = NovaColors.TextSecondary, overflow = TextOverflow.Ellipsis)
            item.mapUrl?.let { url ->
                Spacer(Modifier.width(10.5.dp))
                Column(Modifier.align(Alignment.Bottom), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    val size = 66.dp
                    val px = with(LocalDensity.current) { size.roundToPx() }
                    val qr = remember(url, px) { qrImageBitmap(url, px) }
                    Box(Modifier.background(Color.White, RoundedCornerShape(7.5.dp)).padding(3.dp)) {
                        Image(qr, null, Modifier.size(size), filterQuality = FilterQuality.None)
                    }
                    Text(stringResource(R.string.info_city_map), style = TextStyle(fontFamily = Inter, fontSize = 10.5.sp), color = NovaColors.TextTertiary)
                }
            }
        }
    }
}
