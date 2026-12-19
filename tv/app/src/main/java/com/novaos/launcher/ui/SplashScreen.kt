package com.novaos.launcher.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.novaos.launcher.R
import kotlinx.coroutines.delay

// Sizes follow the boot mockup (1280x720 px canvas) at 0.75 dp per px.
@Composable
fun SplashScreen(onFinished: () -> Unit) {
    LaunchedEffect(Unit) {
        delay(1600) // one pass of the loading bar
        onFinished()
    }
    val context = LocalContext.current
    val version = runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull()
    // Transparent: the mountains are the app's shared background behind it.
    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier.align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(21.dp),
        ) {
            NovaLogo(72.dp)
            Text(
                stringResource(R.string.app_name),
                style = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.ExtraBold, fontSize = 42.sp, letterSpacing = 0.02.em),
                color = NovaColors.Text,
            )
            LoadingBar()
        }
        if (version != null) {
            Text(
                stringResource(R.string.splash_version, version),
                Modifier.align(Alignment.BottomCenter).padding(bottom = 30.dp),
                style = TextStyle(fontFamily = Inter, fontSize = 11.25.sp),
                color = NovaColors.TextTertiary,
            )
        }
    }
}

/** Indeterminate bar: a 40 % segment slides through the track every 1.6 s. */
@Composable
private fun LoadingBar() {
    val shift by rememberInfiniteTransition(label = "load").animateFloat(
        initialValue = -1f,
        targetValue = 2.5f,
        animationSpec = infiniteRepeatable(tween(1600, easing = FastOutSlowInEasing)),
        label = "bar",
    )
    Canvas(Modifier.size(180.dp, 3.dp).clip(RoundedCornerShape(1.5.dp))) {
        drawRect(Color.White.copy(alpha = 0.15f))
        val bar = size.width * 0.4f
        drawRoundRect(Accent, Offset(bar * shift, 0f), Size(bar, size.height), CornerRadius(size.height / 2))
    }
}
