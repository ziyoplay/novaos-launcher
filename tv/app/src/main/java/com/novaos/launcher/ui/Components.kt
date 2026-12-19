package com.novaos.launcher.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.text.format.DateFormat
import android.widget.Toast
import androidx.compose.animation.core.EaseInOut
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Glow
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.novaos.launcher.R
import com.novaos.launcher.HotelSession
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.util.Locale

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
            focusedBorder = Border(BorderStroke(2.dp, Accent), shape = shape),
            pressedBorder = Border(BorderStroke(2.dp, Accent), shape = shape),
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

/** Starts the first intent the TV can handle; otherwise shows a short notice. */
fun Context.startOrNotify(vararg intents: Intent) {
    if (intents.none { startSafely(it) }) {
        Toast.makeText(this, R.string.action_unavailable, Toast.LENGTH_SHORT).show()
    }
}

/** Layout for every screen except Home: logo + title on the left, back hint + clock on the right. */
@Composable
fun ScreenScaffold(
    title: String,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier
            .fillMaxSize()
            .padding(horizontal = SafeHorizontal, vertical = SafeVertical),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            NovaLogo(26.dp)
            Spacer(Modifier.width(12.dp))
            Text(title, style = MaterialTheme.typography.headlineMedium, color = NovaColors.Text)
            Spacer(Modifier.weight(1f))
            Text(stringResource(R.string.back_hint), style = MaterialTheme.typography.bodyMedium, color = NovaColors.TextTertiary)
            Spacer(Modifier.width(20.dp))
            ClockText()
        }
        Spacer(Modifier.size(20.dp))
        Column(Modifier.weight(1f).fillMaxSize(), content = content)
    }
}
