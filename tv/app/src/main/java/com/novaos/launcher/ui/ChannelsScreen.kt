package com.novaos.launcher.ui

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.os.Build
import android.util.LruCache
import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.mediacodec.MediaCodecUtil
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import androidx.tv.material3.Text
import com.novaos.launcher.Channel
import com.novaos.launcher.HotelConfig
import com.novaos.launcher.Playlist
import com.novaos.launcher.Programme
import com.novaos.launcher.R
import com.novaos.launcher.loadEpg
import com.novaos.launcher.openHttp
import com.novaos.launcher.parseM3u
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

@Composable
fun ChannelsScreen(config: HotelConfig) {
    val url = config.playlistUrl
    val context = LocalContext.current
    // Android 17+ blocks LAN addresses (the usual hotel IPTV) without this runtime permission.
    var lanAsked by remember {
        mutableStateOf(
            Build.VERSION.SDK_INT < 37 ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_LOCAL_NETWORK) == PackageManager.PERMISSION_GRANTED,
        )
    }
    val askLan = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { lanAsked = true }
    LaunchedEffect(Unit) { if (!lanAsked) askLan.launch(Manifest.permission.ACCESS_LOCAL_NETWORK) }
    // Loads after the answer either way: internet playlists work without the permission.
    val result = produceState<Result<Playlist>?>(null, url, lanAsked) {
        if (url != null && lanAsked) value = runCatching {
            withContext(Dispatchers.IO) {
                val connection = openHttp(url)
                try {
                    parseM3u(connection.inputStream.bufferedReader().use { it.readText() })
                } finally {
                    connection.disconnect()
                }
            }
        }
    }.value
    val title = stringResource(R.string.tv_title)
    val playlist = result?.getOrNull()
    if (playlist != null && playlist.channels.isNotEmpty()) {
        ChannelBrowser(title, playlist.channels, config.epgUrl ?: playlist.epgUrl)
        return
    }
    val message = when {
        url == null -> stringResource(R.string.tv_not_configured)
        result == null -> stringResource(R.string.tv_loading)
        else -> result.exceptionOrNull()?.let { stringResource(R.string.tv_error, it.message ?: it.javaClass.simpleName) }
            ?: stringResource(R.string.tv_empty)
    }
    PageScaffold(title, null) {
        Text(message, style = TextStyle(fontFamily = Inter, fontSize = 15.sp), color = NovaColors.TextSecondary)
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun ChannelBrowser(title: String, channels: List<Channel>, epgUrl: String?) {
    val context = LocalContext.current
    val view = LocalView.current
    // The emulator's c2.goldfish decoder garbles every later frame once its surface is resized mid-stream (the fullscreen
    // stripes) or the video resolution changes (channel switch, adaptive bitrate); a fresh decoder is fine. So there:
    // one fixed stream variant, and a fresh decoder for fullscreen and for each channel. Real TV decoders need none of it.
    val goldfish = remember {
        runCatching { MediaCodecUtil.getDecoderInfo(MimeTypes.VIDEO_H264, false, false)?.name?.startsWith("c2.goldfish.") }.getOrNull() == true
    }
    val player = remember {
        ExoPlayer.Builder(context)
            // Pauses or ducks the channel for the Assistant, alarms and other audio.
            .setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(), true)
            // IPTV CDNs often redirect http streams to https; ExoPlayer refuses that by default.
            .setMediaSourceFactory(
                DefaultMediaSourceFactory(DefaultDataSource.Factory(context, DefaultHttpDataSource.Factory().setAllowCrossProtocolRedirects(true))),
            )
            .build()
            .apply { if (goldfish) trackSelectionParameters = trackSelectionParameters.buildUpon().setForceHighestSupportedBitrate(true).build() }
    }
    var failed by remember { mutableStateOf(false) }
    DisposableEffect(player) {
        player.addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                if (error.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW) {
                    player.seekToDefaultPosition()
                    player.prepare()
                } else {
                    failed = true
                }
            }

            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_READY) failed = false
            }

            // No screensaver while a channel plays; a dead or stalled stream lets the TV sleep.
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                view.keepScreenOn = isPlaying
            }
        })
        onDispose {
            view.keepScreenOn = false
            player.release()
        }
    }
    LifecycleStartEffect(player) {
        if (player.mediaItemCount > 0) {
            player.seekToDefaultPosition() // live TV continues at the live edge, not where it was paused
            player.prepare()
        }
        player.play()
        // stop, not pause: frees the video decoder and the live stream while other apps run.
        onStopOrDispose { player.stop() }
    }

    var index by remember { mutableIntStateOf(0) }
    var fullscreen by remember { mutableStateOf(false) }
    LaunchedEffect(fullscreen) {
        if (goldfish && player.mediaItemCount > 0) {
            player.stop()
            player.prepare()
        }
    }
    LaunchedEffect(index) {
        failed = false
        delay(400) // scrolling through the list must not open a stream per row
        val url = channels[index].url
        val item = MediaItem.Builder().setUri(url)
        if (url.contains(".m3u8", ignoreCase = true)) item.setMimeType(MimeTypes.APPLICATION_M3U8)
        if (goldfish) player.stop() // a fresh decoder, see goldfish
        player.setMediaItem(item.build())
        player.prepare()
    }

    val epg = produceState(emptyMap<String, List<Programme>>(), epgUrl) {
        if (epgUrl != null) value = loadEpg(epgUrl, channels, System.currentTimeMillis())
    }.value
    val clock = rememberNow()
    // The guide needs no per-second precision; this keeps the list from recomposing every second.
    val now by remember { derivedStateOf { clock.value / 30_000 * 30_000 } }

    val channel = channels[index]
    // Where the preview frame is, relative to the Box below; the video is laid out there unless fullscreen.
    var origin by remember { mutableStateOf(Offset.Zero) }
    var frame by remember { mutableStateOf(Rect.Zero) }
    // Transparent over the shared background; fullscreen video gets a solid frame around letterboxed streams.
    Box(Modifier.fillMaxSize().then(if (fullscreen) Modifier.background(NovaColors.Background) else Modifier).onGloballyPositioned { origin = it.positionInRoot() }) {
        if (!fullscreen) {
            PageScaffold(title, null, note = pluralStringResource(R.plurals.tv_count, channels.size, channels.size)) {
                Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(21.dp)) {
                    FocusMargin {
                        LazyColumn(
                            Modifier.width(390.dp).fillMaxHeight(),
                            // Recreated after fullscreen, so the list opens at the channel that was watched.
                            state = rememberLazyListState(index),
                            contentPadding = PaddingValues(vertical = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(4.5.dp),
                        ) {
                            itemsIndexed(channels) { i, item ->
                                val focus = remember { FocusRequester() }
                                // Initial focus, and focus back on the watched channel after fullscreen.
                                if (i == index) LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
                                ChannelRow(
                                    i + 1, item, tint(i), epg[item.url].at(now), now, selected = i == index,
                                    onClick = { fullscreen = true },
                                    modifier = Modifier.focusRequester(focus).onFocusChanged { if (it.isFocused) index = i },
                                )
                            }
                        }
                    }
                    Preview(index + 1, channel, tint(index), epg[channel.url], now, Modifier.weight(1f), onFrame = { frame = it })
                }
            }
        }
        // The one PlayerView for the whole browser, always at this slot: handing the player to a second
        // surface for fullscreen left some decoders (emulator c2.goldfish.h264) drawing stripes. Fullscreen only resizes it.
        // Drawn after the scaffold: a SurfaceView only shows through where nothing is painted above it.
        Box(
            if (fullscreen) {
                Modifier.fillMaxSize()
            } else {
                Modifier.layout { measurable, _ ->
                    val placeable = measurable.measure(Constraints.fixed(frame.width.roundToInt(), frame.height.roundToInt()))
                    layout(placeable.width, placeable.height) {
                        placeable.place((frame.left - origin.x).roundToInt(), (frame.top - origin.y).roundToInt())
                    }
                }
            },
        ) {
            PlayerSurface(player, Modifier.fillMaxSize())
            if (!fullscreen && !failed) LiveBadge(Modifier.padding(7.dp))
            if (failed) Unavailable(Modifier.align(Alignment.Center))
        }
        if (fullscreen) {
            FullscreenOverlay(
                index + 1, channel, tint(index), epg[channel.url].at(now),
                onStep = { index = (index + it).mod(channels.size) },
                onExit = { fullscreen = false },
            )
        }
    }
}

/** The mockup's logo colours, for channels without a logo picture. */
private val LogoTints = listOf(0xFF1C7ED6, 0xFFD6336C, 0xFF12B886, 0xFFF59F00, 0xFF7950F2, 0xFF2F9E44, 0xFFE8590C).map { Color(it) }

private fun tint(index: Int) = LogoTints[index % LogoTints.size]

/** Up to three letters for a channel without a logo: the initials of a multi-word name, else its first letters. */
internal fun channelInitials(name: String): String {
    val words = name.split(' ', '-', '_', '.').mapNotNull { word -> word.firstOrNull { it.isLetterOrDigit() } }
    return (if (words.size >= 2) words.take(3).joinToString("") else name.filter { it.isLetterOrDigit() }.take(3)).uppercase()
}

private fun List<Programme>?.at(now: Long) = this?.firstOrNull { now >= it.start && now < it.stop }

private fun span(programme: Programme, locale: java.util.Locale) =
    "${formatSkeleton(programme.start, locale, "Hm")}–${formatSkeleton(programme.stop, locale, "Hm")}"

/** A list row of the mockup. Without a guide only the number, logo and name: nothing is made up. */
@Composable
private fun ChannelRow(number: Int, channel: Channel, tint: Color, programme: Programme?, now: Long, selected: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val locale = currentLocale()
    NovaTile(
        onClick,
        modifier.fillMaxWidth().height(48.dp),
        shape = RoundedCornerShape(10.5.dp),
        color = Color(0xB3151A22),
        focusedColor = NovaColors.SurfaceFocus,
        idleBorder = false,
    ) {
        Row(Modifier.fillMaxSize().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.5.dp)) {
            Text("$number", Modifier.width(30.dp), style = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp), color = NovaColors.TextSecondary, maxLines = 1)
            ChannelLogo(channel, tint, 30.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        channel.name,
                        Modifier.weight(1f),
                        style = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Bold, fontSize = 12.75.sp),
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (programme != null) Text(span(programme, locale), style = TextStyle(fontFamily = Inter, fontSize = 10.5.sp), color = NovaColors.TextSecondary, maxLines = 1)
                }
                if (programme != null) {
                    Text(programme.title, style = TextStyle(fontFamily = Inter, fontSize = 10.5.sp), color = Color(0xFFD5DAE2), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    ProgressLine(programme, now, if (selected) Accent else NovaColors.TextTertiary)
                }
            }
        }
    }
}

/** The tvg-logo picture, or the channel's initials on a colour tile while it loads or when there is none. */
@Composable
private fun ChannelLogo(channel: Channel, tint: Color, height: Dp) {
    val logo = rememberLogo(channel.logo)
    Box(
        Modifier.size(height * 1.3f, height).clip(RoundedCornerShape(height * 0.2f)).background(if (logo != null) Color(0xFF2A313D) else tint),
        contentAlignment = Alignment.Center,
    ) {
        if (logo != null) {
            Image(logo, null, Modifier.fillMaxSize().padding(height * 0.1f), contentScale = ContentScale.Fit)
        } else {
            Text(
                channelInitials(channel.name),
                style = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.ExtraBold, fontSize = (height.value * 0.35f).sp),
                color = Color.White,
                maxLines = 1,
            )
        }
    }
}

private val logos = LruCache<String, ImageBitmap>(64)

@Composable
private fun rememberLogo(url: String?): ImageBitmap? = produceState(url?.let { logos[it] }, url) {
    if (url == null || value != null) return@produceState
    value = withContext(Dispatchers.IO) {
        runCatching {
            val connection = openHttp(url)
            val bytes = try {
                val out = ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                connection.inputStream.use { input ->
                    while (true) {
                        val n = input.read(buffer)
                        if (n < 0) break
                        out.write(buffer, 0, n)
                        require(out.size() <= 2 * 1024 * 1024) // a logo, not a poster
                    }
                }
                out.toByteArray()
            } finally {
                connection.disconnect()
            }
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            var sample = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 160) sample *= 2
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })?.asImageBitmap()
        }.getOrNull()
    }?.also { logos.put(url, it) }
}.value

@Composable
private fun ProgressLine(programme: Programme, now: Long, color: Color) {
    val progress = ((now - programme.start).toFloat() / (programme.stop - programme.start)).coerceIn(0f, 1f)
    Box(Modifier.fillMaxWidth().height(3.dp).background(Color(0xFF2A313D), RoundedCornerShape(1.5.dp))) {
        Box(Modifier.fillMaxWidth(progress).fillMaxHeight().background(color, RoundedCornerShape(1.5.dp)))
    }
}

@Composable
private fun Preview(number: Int, channel: Channel, tint: Color, programmes: List<Programme>?, now: Long, modifier: Modifier, onFrame: (Rect) -> Unit) {
    val locale = currentLocale()
    val current = programmes.at(now)
    val upcoming = programmes.orEmpty().filter { it.start >= now }.take(2)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.fillMaxWidth().height(255.dp).clip(RoundedCornerShape(15.dp)).background(NovaColors.Surface)) {
            // The video is laid over this spot. PlayerView draws on a SurfaceView, which ignores Compose clipping:
            // the inset keeps its square corners inside the rounded frame.
            Box(Modifier.fillMaxSize().padding(5.dp).onGloballyPositioned { onFrame(it.boundsInRoot()) })
        }
        if (current != null) {
            Column(verticalArrangement = Arrangement.spacedBy(4.5.dp)) {
                Text(stringResource(R.string.tv_now, number, channel.name), style = TextStyle(fontFamily = Inter, fontSize = 11.25.sp), color = NovaColors.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(current.title, style = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Bold, fontSize = 19.5.sp), color = NovaColors.Text, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(span(current, locale), style = TextStyle(fontFamily = Inter, fontSize = 11.25.sp), color = NovaColors.TextSecondary)
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ChannelLogo(channel, tint, 36.dp)
                Text(channel.name, style = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Bold, fontSize = 19.5.sp), color = NovaColors.Text, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        if (upcoming.isNotEmpty()) {
            Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                upcoming.forEachIndexed { i, programme ->
                    val label = stringResource(if (i == 0) R.string.tv_next_at else R.string.tv_later_at, formatSkeleton(programme.start, locale, "Hm"))
                    NextCard(label, programme.title, Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun NextCard(label: String, title: String, modifier: Modifier) {
    val shape = RoundedCornerShape(10.5.dp)
    Column(
        modifier
            .background(Color(0xEB151A22), shape)
            .border(1.dp, Color.White.copy(alpha = 0.08f), shape)
            .padding(horizontal = 10.5.dp, vertical = 9.dp),
        verticalArrangement = Arrangement.spacedBy(2.25.dp),
    ) {
        Text(label, style = TextStyle(fontFamily = Inter, fontSize = 9.75.sp), color = NovaColors.TextSecondary, maxLines = 1)
        Text(title, style = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Bold, fontSize = 12.sp), color = NovaColors.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun LiveBadge(modifier: Modifier) {
    Text(
        "LIVE",
        modifier.background(Color(0xFFF03E3E), RoundedCornerShape(4.5.dp)).padding(horizontal = 7.5.dp, vertical = 3.dp),
        style = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Bold, fontSize = 9.75.sp, letterSpacing = 0.05.em),
        color = Color.White,
    )
}

@Composable
private fun FullscreenOverlay(
    number: Int,
    channel: Channel,
    tint: Color,
    programme: Programme?,
    onStep: (Int) -> Unit,
    onExit: () -> Unit,
) {
    BackHandler(onBack = onExit)
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    var badge by remember { mutableStateOf(true) }
    LaunchedEffect(number) {
        badge = true
        delay(3_000)
        badge = false
    }
    Box(
        Modifier
            .fillMaxSize()
            .focusRequester(focus)
            .onKeyEvent {
                val step = when (it.key) {
                    Key.DirectionUp, Key.ChannelDown -> -1
                    Key.DirectionDown, Key.ChannelUp -> 1
                    else -> return@onKeyEvent false
                }
                if (it.type == KeyEventType.KeyDown) onStep(step)
                true
            }
            .focusable(),
    ) {
        if (badge) {
            Row(
                Modifier
                    .padding(horizontal = SafeHorizontal, vertical = SafeVertical)
                    .widthIn(max = 420.dp)
                    .background(NovaColors.SurfaceHigh.copy(alpha = 0.92f), RoundedCornerShape(15.dp))
                    .padding(horizontal = 15.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("$number", style = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.ExtraBold, fontSize = 19.5.sp), color = NovaColors.TextSecondary)
                ChannelLogo(channel, tint, 36.dp)
                Column {
                    Text(channel.name, style = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Bold, fontSize = 16.5.sp), color = NovaColors.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (programme != null) {
                        Text(programme.title, style = TextStyle(fontFamily = Inter, fontSize = 12.sp), color = NovaColors.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

@Composable
private fun Unavailable(modifier: Modifier) {
    Text(
        stringResource(R.string.tv_unavailable),
        modifier.background(NovaColors.SurfaceHigh, RoundedCornerShape(10.5.dp)).padding(horizontal = 15.dp, vertical = 7.5.dp),
        style = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 15.sp),
        color = NovaColors.Text,
    )
}

@OptIn(UnstableApi::class)
@Composable
private fun PlayerSurface(player: ExoPlayer, modifier: Modifier) {
    AndroidView(
        factory = {
            PlayerView(it).apply {
                useController = false
                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                // D-pad focus stays with the Compose tiles.
                isFocusable = false
                descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
                this.player = player
            }
        },
        modifier = modifier,
        onRelease = { it.player = null },
    )
}
