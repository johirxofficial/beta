package com.johirxofficial.beta.ui

import android.app.PictureInPictureParams
import android.content.Context
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.os.Build
import android.util.Rational
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.johirxofficial.beta.data.Channel
import com.johirxofficial.beta.data.UrlUtils
import com.johirxofficial.beta.ui.theme.Accent
import com.johirxofficial.beta.ui.theme.SurfaceDark
import kotlinx.coroutines.delay
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

private const val KEY_DPAD_CENTER = 23
private const val KEY_ENTER = 66
private const val KEY_SPACE = 62
private const val KEY_DPAD_LEFT = 21
private const val KEY_DPAD_RIGHT = 22
private const val KEY_DPAD_UP = 19
private const val KEY_DPAD_DOWN = 20
private const val KEY_MENU = 82
private const val KEY_C = 31
private const val KEY_L = 40
private const val KEY_F = 34
private const val KEY_A = 29
private const val KEY_R = 46
private const val KEY_P = 44
private const val KEY_MEDIA_PLAY_PAUSE = 85
private const val KEY_CHANNEL_UP = 166
private const val KEY_CHANNEL_DOWN = 167

@OptIn(UnstableApi::class)
@Composable
fun PlayerScreen(
    channel: Channel,
    channels: List<Channel>,
    autoPlay: Boolean,
    isFavorite: Boolean,
    allowRotation: Boolean,
    supportTelegram: String,
    onSelectChannel: (Channel) -> Unit,
    onToggleFavorite: () -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    val canUsePip = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
    val uriHandler = LocalUriHandler.current

    val errorMessage = remember { mutableStateOf<String?>(null) }
    var resizeMode by remember { mutableIntStateOf(AspectRatioFrameLayout.RESIZE_MODE_FIT) }
    var attempt by remember { mutableIntStateOf(0) }
    var controlsVisible by remember { mutableStateOf(true) }
    var showChannels by remember { mutableStateOf(false) }

    val rootFocus = remember { FocusRequester() }
    val channelsFocus = remember { FocusRequester() }
    val retryFocus = remember { FocusRequester() }
    var playerView by remember { mutableStateOf<PlayerView?>(null) }

    val latestChannelUrl by rememberUpdatedState(channel.url)
    val latestOnSelectChannel by rememberUpdatedState(onSelectChannel)
    // Keep the ExoPlayer playlist and the channel overlay on the same snapshot. The
    // surrounding favorites/history lists can change while playback is active; letting
    // those recompositions reindex the player would seek to the wrong channel.
    val playlist = remember { channels }

    val player = remember(autoPlay, attempt) {
        createPlayer(
            context = context,
            channels = playlist,
            startUrl = channel.url,
            autoPlay = autoPlay,
            errorMessage = errorMessage,
        )
    }

    DisposableEffect(player) {
        onDispose { player.release() }
    }

    DisposableEffect(player, playlist) {
        val listener = object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED) return
                val url = mediaItem?.mediaId ?: return
                if (url == latestChannelUrl) return
                playlist.firstOrNull { it.url == url }?.let { latestOnSelectChannel(it) }
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }

    LaunchedEffect(player, channel.url, playlist) {
        val index = playlist.indexOfFirst { it.url == channel.url }
        if (index >= 0 && player.currentMediaItemIndex != index) {
            player.seekTo(index, 0L)
        }
    }

    val view = LocalView.current
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }

    DisposableEffect(activity, allowRotation) {
        val window = activity?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        controller?.hide(WindowInsetsCompat.Type.systemBars())
        controller?.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        val previousOrientation = activity?.requestedOrientation
        if (allowRotation) {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR
        }
        onDispose {
            controller?.show(WindowInsetsCompat.Type.systemBars())
            if (allowRotation) {
                activity?.requestedOrientation =
                    previousOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            }
        }
    }

    val changeChannel: (Int) -> Unit = { step ->
        if (playlist.isNotEmpty()) {
            val index = player.currentMediaItemIndex
                .takeIf { it in playlist.indices }
                ?: playlist.indexOfFirst { it.url == channel.url }.coerceAtLeast(0)
            val targetIndex = (index + step + playlist.size) % playlist.size
            player.seekTo(targetIndex, 0L)
            player.play()
            latestOnSelectChannel(playlist[targetIndex])
        }
        showChannels = false
    }

    val cycleAspect: () -> Unit = {
        resizeMode = nextAspect(resizeMode)
    }

    val toggleRotation: () -> Unit = {
        activity?.requestedOrientation = if (isLandscape) {
            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        } else {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        }
    }

    val enterPip: () -> Unit = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val params = PictureInPictureParams.Builder()
                .setAspectRatio(Rational(16, 9))
                .build()
            runCatching { activity?.enterPictureInPictureMode(params) }
        }
    }

    val togglePlay: () -> Unit = {
        if (player.isPlaying) player.pause() else player.play()
    }

    BackHandler {
        when {
            errorMessage.value != null -> errorMessage.value = null
            showChannels -> showChannels = false
            else -> onBack()
        }
    }

    LaunchedEffect(showChannels) {
        if (errorMessage.value != null) return@LaunchedEffect
        if (showChannels) {
            playerView?.hideController()
            delay(60)
            runCatching { channelsFocus.requestFocus() }
        } else {
            playerView?.showController()
            delay(60)
            runCatching { playerView?.requestFocus() }
        }
    }

    LaunchedEffect(errorMessage.value) {
        if (errorMessage.value != null) {
            showChannels = false
            delay(180)
            runCatching { retryFocus.requestFocus() }
        }
    }

    val channelName = displayName(channel.name)

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusRequester(rootFocus)
            .focusable()
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                if (errorMessage.value != null) return@onPreviewKeyEvent false
                val code = event.nativeKeyEvent.keyCode
                when {
                    code == KEY_CHANNEL_UP -> {
                        changeChannel(1)
                        true
                    }

                    code == KEY_CHANNEL_DOWN -> {
                        changeChannel(-1)
                        true
                    }

                    code == KEY_MENU || code == KEY_C || code == KEY_L -> {
                        showChannels = !showChannels
                        true
                    }

                    code == KEY_MEDIA_PLAY_PAUSE -> {
                        togglePlay()
                        true
                    }

                    code == KEY_F -> {
                        onToggleFavorite()
                        true
                    }

                    code == KEY_A -> {
                        cycleAspect()
                        true
                    }

                    code == KEY_R && allowRotation -> {
                        toggleRotation()
                        true
                    }

                    code == KEY_P && canUsePip && allowRotation -> {
                        enterPip()
                        true
                    }

                    !controlsVisible && !showChannels &&
                        (code == KEY_DPAD_CENTER || code == KEY_ENTER ||
                            code == KEY_DPAD_UP || code == KEY_DPAD_DOWN) -> {
                        playerView?.showController()
                        true
                    }

                    !controlsVisible && !showChannels && code == KEY_DPAD_LEFT -> {
                        changeChannel(-1)
                        true
                    }

                    !controlsVisible && !showChannels && code == KEY_DPAD_RIGHT -> {
                        changeChannel(1)
                        true
                    }

                    else -> false
                }
            },
    ) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    useController = true
                    controllerAutoShow = true
                    controllerHideOnTouch = true
                    setControllerShowTimeoutMs(3_500)
                    setShowNextButton(true)
                    setShowPreviousButton(true)
                    setShowBuffering(PlayerView.SHOW_BUFFERING_WHEN_PLAYING)
                    setKeepScreenOn(true)
                    setShutterBackgroundColor(android.graphics.Color.BLACK)
                    setBackgroundColor(android.graphics.Color.BLACK)
                    setControllerVisibilityListener(
                        PlayerView.ControllerVisibilityListener { visibility ->
                            controlsVisible = visibility == android.view.View.VISIBLE
                        },
                    )
                    requestFocus()
                }
            },
            update = { view ->
                playerView = view
                view.player = player
                view.resizeMode = resizeMode
            },
            modifier = Modifier.fillMaxSize(),
        )

        AnimatedVisibility(
            visible = controlsVisible && !showChannels && errorMessage.value == null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Black.copy(alpha = 0.88f), Color.Transparent),
                            ),
                        )
                        .statusBarsPadding()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PlayerButton(text = "Back", onClick = onBack)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = channelName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = channel.group ?: "Channel",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.62f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    PlayerButton(
                        text = if (isFavorite) "Saved" else "Save",
                        onClick = onToggleFavorite,
                        accent = isFavorite,
                    )
                    Spacer(Modifier.width(8.dp))
                    PlayerButton(text = "Channels", onClick = { showChannels = true })
                    Spacer(Modifier.width(8.dp))
                    PlayerButton(text = aspectLabel(resizeMode), onClick = cycleAspect)
                    if (allowRotation) {
                        Spacer(Modifier.width(8.dp))
                        PlayerButton(
                            text = if (isLandscape) "Portrait" else "Landscape",
                            onClick = toggleRotation,
                        )
                    }
                    if (canUsePip && allowRotation) {
                        Spacer(Modifier.width(8.dp))
                        PlayerButton(text = "PiP", onClick = enterPip)
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = showChannels,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize().zIndex(2f),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.86f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { showChannels = false },
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth(0.94f)
                        .fillMaxHeight(0.84f)
                        .widthIn(max = 540.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(SurfaceDark)
                        .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(20.dp))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) { /* keep taps inside the panel */ }
                        .padding(16.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "Channels",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = formatCount(playlist.size),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.6f),
                        )
                        Spacer(Modifier.width(12.dp))
                        PlayerButton(
                            text = "Close",
                            onClick = { showChannels = false },
                            modifier = Modifier.focusRequester(channelsFocus),
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    val currentIndex = playlist.indexOfFirst { it.url == channel.url }
                    val listState = rememberLazyListState(
                        initialFirstVisibleItemIndex = currentIndex.coerceAtLeast(0),
                    )
                    LazyColumn(
                        state = listState,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        itemsIndexed(
                            items = playlist,
                            key = { index, item -> "${item.url}_$index" },
                        ) { index, item ->
                            ChannelListItem(
                                channel = item,
                                isCurrent = item.url == channel.url,
                                onClick = {
                                    showChannels = false
                                    player.seekTo(index, 0L)
                                    player.play()
                                    if (item.url != channel.url) latestOnSelectChannel(item)
                                },
                            )
                        }
                    }
                }
            }
        }

        if (errorMessage.value != null) {
            AlertDialog(
                onDismissRequest = { },
                title = { Text("Stream unavailable") },
                text = {
                    Text(
                        buildString {
                            append(errorMessage.value.orEmpty())
                            append("\n\nRetry, choose another channel, or contact us.")
                            if (supportTelegram.isNotBlank()) {
                                append("\n\nUrgent help: Telegram ")
                                append(supportTelegram)
                            }
                        },
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            errorMessage.value = null
                            attempt += 1
                        },
                        modifier = Modifier.focusRequester(retryFocus),
                    ) { Text("Retry") }
                },
                dismissButton = {
                    Row {
                        if (supportTelegram.isNotBlank()) {
                            TextButton(
                                onClick = {
                                    val handle = supportTelegram.trim().removePrefix("@")
                                    if (handle.isNotBlank()) {
                                        uriHandler.openUri("https://t.me/$handle")
                                    }
                                },
                            ) { Text("Telegram") }
                        }
                        TextButton(
                            onClick = {
                                errorMessage.value = null
                                showChannels = true
                            },
                        ) { Text("Channel list") }
                    }
                },
                containerColor = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(22.dp),
            )
        }
    }
}

@Composable
private fun PlayerButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    accent: Boolean = false,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val background = when {
        primary -> Accent
        focused -> Color.White.copy(alpha = 0.28f)
        accent -> Accent.copy(alpha = 0.24f)
        else -> Color.White.copy(alpha = 0.12f)
    }
    val textColor = when {
        primary -> Color(0xFF04121A)
        accent -> Accent
        else -> Color.White
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(background)
            .border(
                width = 2.dp,
                color = if (focused) Color.White else Color.Transparent,
                shape = RoundedCornerShape(50),
            )
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClick = onClick,
            )
            .padding(horizontal = 14.dp, vertical = 9.dp),
    ) {
        Text(
            text = text,
            color = textColor,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}

@Composable
private fun ChannelListItem(
    channel: Channel,
    isCurrent: Boolean,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val shape = RoundedCornerShape(12.dp)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(
                when {
                    isCurrent -> Accent.copy(alpha = 0.16f)
                    focused -> Color.White.copy(alpha = 0.12f)
                    else -> Color.White.copy(alpha = 0.05f)
                },
            )
            .border(
                width = 1.5.dp,
                color = when {
                    focused -> Color.White
                    isCurrent -> Accent
                    else -> Color.Transparent
                },
                shape = shape,
            )
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClick = onClick,
            )
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = displayName(channel.name),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = channel.group ?: "Channel",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.55f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (isCurrent) {
            Text(
                text = "Playing",
                style = MaterialTheme.typography.labelSmall,
                color = Accent,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

@OptIn(UnstableApi::class)
private fun createPlayer(
    context: Context,
    channels: List<Channel>,
    startUrl: String,
    autoPlay: Boolean,
    errorMessage: androidx.compose.runtime.MutableState<String?>,
): ExoPlayer {
    val httpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    val headersByUrl = linkedMapOf<String, Map<String, String>>()
    val headersByHost = linkedMapOf<String, Map<String, String>>()
    channels.forEach { channel ->
        headersByUrl[channel.url] = channel.headers
        val host = runCatching { java.net.URI(channel.url).host }.getOrNull()
        if (!host.isNullOrBlank()) {
            headersByHost.putIfAbsent(host, channel.headers)
        }
    }

    val httpDataSource = OkHttpDataSource.Factory(httpClient)
        .setUserAgent(UrlUtils.UA)

    val resolvingDataSource = ResolvingDataSource.Factory(httpDataSource) { dataSpec ->
        val exact = headersByUrl[dataSpec.uri.toString()]
        val host = dataSpec.uri.host
        dataSpec.withRequestHeaders(exact ?: (host?.let { headersByHost[it] } ?: emptyMap()))
    }

    val dataSourceFactory = DefaultDataSource.Factory(context, resolvingDataSource)
    val mediaSourceFactory = DefaultMediaSourceFactory(dataSourceFactory)

    val audioAttributes = AudioAttributes.Builder()
        .setUsage(C.USAGE_MEDIA)
        .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
        .build()

    val mediaItems = channels.map { item ->
        MediaItem.Builder()
            .setUri(item.url)
            .setMediaId(item.url)
            .setMimeType(mimeTypeFor(item.url))
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(displayName(item.name))
                    .build(),
            )
            .build()
    }
    val startIndex = channels.indexOfFirst { it.url == startUrl }.coerceAtLeast(0)

    return ExoPlayer.Builder(context)
        .setMediaSourceFactory(mediaSourceFactory)
        .setLoadControl(
            DefaultLoadControl.Builder()
                .setBufferDurationsMs(5_000, 30_000, 1_000, 2_000)
                .build(),
        )
        .setAudioAttributes(audioAttributes, true)
        .setHandleAudioBecomingNoisy(true)
        .build()
        .apply {
            setMediaItems(mediaItems, startIndex, 0L)
            playWhenReady = autoPlay
            prepare()
            addListener(object : Player.Listener {
                override fun onPlayerError(error: PlaybackException) {
                    val code = error.errorCodeName
                        .replace('_', ' ')
                        .lowercase()
                        .replaceFirstChar { it.uppercase() }
                    errorMessage.value = "$code. The stream could not be played."
                }
            })
        }
}

private fun nextAspect(mode: Int): Int = when (mode) {
    AspectRatioFrameLayout.RESIZE_MODE_FIT -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
    AspectRatioFrameLayout.RESIZE_MODE_ZOOM -> AspectRatioFrameLayout.RESIZE_MODE_FILL
    else -> AspectRatioFrameLayout.RESIZE_MODE_FIT
}

private fun aspectLabel(mode: Int): String = when (mode) {
    AspectRatioFrameLayout.RESIZE_MODE_FIT -> "Fit"
    AspectRatioFrameLayout.RESIZE_MODE_ZOOM -> "Zoom"
    else -> "Fill"
}

private fun displayName(name: String): String =
    name.replace(Regex("""\s*\(\d{3,4}p\)""", RegexOption.IGNORE_CASE), "").trim().ifBlank { name }

/** Gives ExoPlayer a hint about the container, so ts/m3u8 streams start faster. */
private fun mimeTypeFor(url: String): String? {
    val path = url.substringBefore('?').substringBefore('#').lowercase()
    return when {
        path.endsWith(".m3u8") || path.endsWith(".m3u") -> MimeTypes.APPLICATION_M3U8
        path.endsWith(".mpd") -> MimeTypes.APPLICATION_MPD
        path.endsWith(".ts") -> MimeTypes.VIDEO_MP2T
        path.endsWith(".mp4") || path.endsWith(".m4v") -> MimeTypes.VIDEO_MP4
        path.endsWith(".mkv") -> MimeTypes.VIDEO_MATROSKA
        path.endsWith(".webm") -> MimeTypes.VIDEO_WEBM
        path.endsWith(".mp3") -> MimeTypes.AUDIO_MPEG
        path.endsWith(".aac") -> MimeTypes.AUDIO_AAC
        path.endsWith(".flac") -> MimeTypes.AUDIO_FLAC
        else -> null
    }
}
