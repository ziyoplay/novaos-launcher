package com.novaos.launcher.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.text.format.DateFormat
import android.widget.Toast
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.animation.core.EaseInOut
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Glow
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.novaos.launcher.GuestOrder
import com.novaos.launcher.HotelSession
import com.novaos.launcher.R
import com.novaos.launcher.liveTvIntent
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** Horizontal and vertical TV safe-area padding for every screen. */
val SafeHorizontal = 48.dp
val SafeVertical = 28.dp

/**
 * The one focusable building block. Focus: scale 1.08, 2dp accent border, dark shadow (Main mockup).
 * Put it in rows/grids with enough padding: the scaled tile must not be clipped.
 */
@Composable
fun NovaTile(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(16.dp),
    color: Color = NovaColors.Surface,
    focusedColor: Color = color,
    idleBorder: Boolean = true,
    idleBorderColor: Color = NovaColors.Border,
    focusedBorderColor: Color = Accent,
    content: @Composable BoxScope.() -> Unit,
) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = ClickableSurfaceDefaults.shape(shape),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = color,
            contentColor = NovaColors.Text,
            focusedContainerColor = focusedColor,
            focusedContentColor = NovaColors.Text,
            pressedContainerColor = focusedColor,
            pressedContentColor = NovaColors.Text,
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.08f),
        border = ClickableSurfaceDefaults.border(
            border = if (idleBorder) Border(BorderStroke(1.dp, idleBorderColor), shape = shape) else Border.None,
            focusedBorder = Border(BorderStroke(2.dp, focusedBorderColor), shape = shape),
            pressedBorder = Border(BorderStroke(2.dp, focusedBorderColor), shape = shape),
        ),
        glow = ClickableSurfaceDefaults.glow(
            focusedGlow = Glow(elevationColor = Color.Black.copy(alpha = 0.55f), elevation = 12.dp),
        ),
        content = content,
    )
}

/** NovaOS logo: a ring with a pulsing dot in the middle; geometry of the boot mockup (96 px: ring r40 stroke 6, dot r13). */
@Composable
fun NovaLogo(size: Dp = 32.dp, modifier: Modifier = Modifier, color: Color = Accent) {
    // 0 → 1 → 0 over 1.8 s: the dot grows to 1.35 and fades to 0.6 at the peak.
    val pulse by rememberInfiniteTransition(label = "logo").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(900, easing = EaseInOut), RepeatMode.Reverse),
        label = "dot",
    )
    Canvas(modifier.size(size)) {
        val unit = this.size.minDimension / 96f
        drawCircle(color, radius = 40 * unit, style = Stroke(6 * unit))
        drawCircle(color.copy(alpha = 1f - 0.4f * pulse), radius = 13 * unit * (1f + 0.35f * pulse))
    }
}

/** Wall-clock time, ticking on every second boundary. */
@Composable
fun rememberNow(): State<Long> = produceState(System.currentTimeMillis()) {
    while (true) {
        value = System.currentTimeMillis()
        delay(1_000 - value % 1_000)
    }
}

/** The locale chosen in the language screen (AppCompat applies it to the activity configuration). */
@Composable
fun currentLocale(): Locale = LocalLocale.current.platformLocale

/** Formats with a locale-aware skeleton, e.g. "Hm" or "EEEEdMMMM". */
fun formatSkeleton(millis: Long, locale: Locale, skeleton: String): String =
    java.text.SimpleDateFormat(DateFormat.getBestDateTimePattern(locale, skeleton), locale).format(millis)

@Composable
fun ClockText(
    modifier: Modifier = Modifier,
    style: androidx.compose.ui.text.TextStyle = MaterialTheme.typography.titleLarge,
    color: Color = NovaColors.Text,
) {
    val now by rememberNow()
    Text(formatSkeleton(now, currentLocale(), "Hm"), modifier = modifier, style = style, color = color)
}

/** Decodes a cached server image off the main thread, downsampled to at most ~1920 px; null while loading, or if path is null/missing. */
@Composable
fun rememberAssetBitmap(path: String?): ImageBitmap? {
    val context = LocalContext.current
    val bitmap by produceState<ImageBitmap?>(null, path) {
        value = path?.let {
            withContext(Dispatchers.IO) {
                runCatching {
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    HotelSession(context).photo(it).use { s -> BitmapFactory.decodeStream(s, null, bounds) }
                    // A camera-size photo would exhaust memory or exceed the 100 MB draw limit: decode at most ~1920 px.
                    var sample = 1
                    while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 1920) sample *= 2
                    val options = BitmapFactory.Options().apply { inSampleSize = sample }
                    HotelSession(context).photo(it).use { s -> BitmapFactory.decodeStream(s, null, options)?.asImageBitmap() }
                }.getOrNull()
            }
        }
    }
    return bitmap
}

/** The shared background: the evening sky with stars and mountains, or the hotel photo from the config. */
@Composable
fun NovaBackground(photo: String?) {
    val modifier = Modifier.fillMaxSize()
    val bitmap = rememberAssetBitmap(photo)
    if (bitmap == null) Image(painterResource(R.drawable.bg_evening), null, modifier, contentScale = ContentScale.Crop)
    else Image(bitmap, null, modifier, contentScale = ContentScale.Crop)
}

/** Starts an activity; false if the TV has none for this intent. */
private fun Context.startSafely(intent: Intent): Boolean = try {
    startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    true
} catch (_: ActivityNotFoundException) {
    false
} catch (_: SecurityException) {
    false
}

/** False if the TV has no live-TV app of its own. */
fun Context.openTvApp(): Boolean = liveTvIntent(this)?.let { startSafely(it) } ?: false

/** Starts the first intent the TV can handle; otherwise shows a short notice. */
fun Context.startOrNotify(vararg intents: Intent) {
    if (intents.none { startSafely(it) }) {
        Toast.makeText(this, R.string.action_unavailable, Toast.LENGTH_SHORT).show()
    }
}

/** Translucent white of the round header buttons in the mockups. */
internal val ButtonFill = Color.White.copy(alpha = 0.08f)
internal val ButtonBorder = Color.White.copy(alpha = 0.18f)

@Composable
internal fun RoundButton(onClick: () -> Unit, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    NovaTile(onClick, modifier.size(36.dp), shape = CircleShape, color = ButtonFill, idleBorderColor = ButtonBorder) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { content() }
    }
}

/** "Room 412" chip of the headers. */
@Composable
internal fun RoomChip(room: String) {
    Text(
        stringResource(R.string.home_room, room),
        Modifier.background(Color.White.copy(alpha = 0.12f), CircleShape).padding(horizontal = 10.5.dp, vertical = 4.5.dp),
        style = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 12.sp),
        color = NovaColors.Text,
        maxLines = 1,
    )
}

/** The accent call-to-action of the mockups ("Заказать в номер"): dark bold text on the accent colour. */
@Composable
internal fun AccentButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    // White ring: an accent ring would vanish on the accent fill.
    NovaTile(onClick, modifier.height(42.dp), shape = RoundedCornerShape(12.dp), color = if (enabled) Accent else NovaColors.SurfaceHigh, focusedBorderColor = Color.White) {
        Text(
            text,
            Modifier.align(Alignment.Center).padding(horizontal = 18.dp),
            style = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp),
            color = if (enabled) NovaColors.Background else NovaColors.TextTertiary,
            maxLines = 1,
        )
    }
}

/** One order of the guest: its number and what the kitchen said. On the home screen and in room service. */
@Composable
internal fun OrderStatus(order: GuestOrder, receptionPhone: String, modifier: Modifier = Modifier) {
    val (color, text) = when (order.status) {
        "cooking" -> Accent to stringResource(R.string.room_status_cooking, formatSkeleton(order.due, currentLocale(), "Hm"))
        "done" -> NovaColors.Tiles[2] to stringResource(R.string.room_status_done)
        "rejected" -> NovaColors.Error to stringResource(R.string.room_status_rejected, receptionPhone)
        else -> NovaColors.Tiles[3] to stringResource(R.string.room_sent_title)
    }
    val shape = RoundedCornerShape(10.5.dp)
    Row(
        modifier.background(NovaColors.Background.copy(alpha = 0.72f), shape).border(1.dp, color.copy(alpha = 0.6f), shape)
            .padding(horizontal = 12.dp, vertical = 7.5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(8.dp).background(color, CircleShape))
        Spacer(Modifier.width(9.dp))
        Column {
            Text(
                stringResource(R.string.room_order_number, order.id),
                style = TextStyle(fontFamily = Inter, fontSize = 10.5.sp),
                color = NovaColors.TextSecondary,
                maxLines = 1,
            )
            Text(
                text,
                style = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, lineHeight = 15.sp),
                color = NovaColors.Text,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** The secondary button next to [AccentButton]: translucent white, like the header buttons. */
@Composable
internal fun GlassButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    NovaTile(onClick, modifier.height(42.dp), shape = RoundedCornerShape(12.dp), color = ButtonFill, idleBorderColor = ButtonBorder) {
        Text(
            text,
            Modifier.align(Alignment.Center).padding(horizontal = 18.dp),
            style = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp),
            color = NovaColors.Text,
            maxLines = 1,
        )
    }
}

/** Screen title of the inner mockups: Manrope 800, 34 px. */
internal val PageTitle = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.ExtraBold, fontSize = 25.5.sp)

/**
 * Inner screens of the mockups (Settings, Language, Room service): round back button, title and a note,
 * room chip and clock; padding 36/64/28 px. A null title or room leaves it out.
 */
@Composable
fun PageScaffold(title: String?, room: String?, note: String? = null, content: @Composable ColumnScope.() -> Unit) {
    // Goes through the dispatcher, so a screen's own BackHandler (an open dialog) still wins.
    val back = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
    Column(
        Modifier.fillMaxSize().padding(start = SafeHorizontal, end = SafeHorizontal, top = 27.dp, bottom = 21.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        Row(Modifier.height(36.dp), verticalAlignment = Alignment.CenterVertically) {
            RoundButton({ back?.onBackPressed() }) {
                Image(painterResource(R.drawable.ic_back), stringResource(R.string.back), Modifier.size(16.5.dp))
            }
            title?.let {
                Spacer(Modifier.width(13.5.dp))
                Text(it, style = PageTitle, color = NovaColors.Text, maxLines = 1)
            }
            if (note != null) {
                Spacer(Modifier.width(13.5.dp))
                Text(
                    note,
                    Modifier.weight(1f),
                    style = TextStyle(fontFamily = Inter, fontSize = 12.sp),
                    color = NovaColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            } else {
                Spacer(Modifier.weight(1f))
            }
            room?.let {
                Spacer(Modifier.width(15.dp))
                RoomChip(it)
                Spacer(Modifier.width(15.dp))
            }
            ClockText(style = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.Bold, fontSize = 19.5.sp), color = Color.White)
        }
        Column(Modifier.weight(1f).fillMaxWidth(), content = content)
    }
}

/**
 * Scrolls a focused item 12 dp clear of a lazy list's edge: lists clip, and the scaled tile and its ring stick out.
 */
@OptIn(ExperimentalFoundationApi::class) // BringIntoViewSpec
@Composable
fun FocusMargin(content: @Composable () -> Unit) {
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
    CompositionLocalProvider(LocalBringIntoViewSpec provides spec, content = content)
}
