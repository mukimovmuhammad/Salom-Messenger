package com.mukimov.salom.shorts

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.annotation.OptIn
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.mukimov.salom.data.DirectoryClient
import com.mukimov.salom.data.ShortItem
import com.mukimov.salom.data.fileUrl
import com.mukimov.salom.data.posterUrl
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** Кэш видео Shorts на диске (до 200 МБ): повтор и возврат к видео не качают его заново. */
@OptIn(UnstableApi::class)
private object ShortsCache {
    private var cache: SimpleCache? = null
    fun get(context: Context): SimpleCache = cache ?: SimpleCache(File(context.cacheDir, "shorts-video"),
        LeastRecentlyUsedCacheEvictor(200L * 1024 * 1024), StandaloneDatabaseProvider(context)).also { cache = it }
}

@OptIn(UnstableApi::class)
private fun shortsPlayer(context: Context, authorization: String): ExoPlayer {
    val http = DefaultHttpDataSource.Factory().setDefaultRequestProperties(mapOf("Authorization" to authorization))
    val source = CacheDataSource.Factory().setCache(ShortsCache.get(context.applicationContext)).setUpstreamDataSourceFactory(http)
    return ExoPlayer.Builder(context).setMediaSourceFactory(DefaultMediaSourceFactory(source)).build().apply {
        repeatMode = Player.REPEAT_MODE_ONE
    }
}

/**
 * Лента 9:16 на всю вкладку: листание вверх-вниз, видео по кругу, нажатие — пауза.
 * Один плеер на всю ленту: он играет только текущую страницу. Просмотр засчитывается после 2 секунд.
 */
@Composable
internal fun ShortsFeed(directory: DirectoryClient, items: List<ShortItem>, start: Int, onPage: (Int) -> Unit,
                        onViewed: (ShortItem) -> Unit, overlay: @Composable (ShortItem, Boolean) -> Unit) {
    val context = LocalContext.current
    val player = remember { shortsPlayer(context, directory.authorization) }
    val pager = rememberPagerState(initialPage = start.coerceIn(0, (items.size - 1).coerceAtLeast(0))) { items.size }
    var paused by remember { mutableStateOf(false) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) player.pause()
            if (event == Lifecycle.Event.ON_RESUME && !paused) player.play()
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer); player.release() }
    }
    val current = pager.settledPage
    val currentId = items.getOrNull(current)?.id
    LaunchedEffect(currentId) {
        val item = items.getOrNull(current) ?: return@LaunchedEffect
        onPage(current)
        paused = false
        player.setMediaItem(MediaItem.fromUri(item.fileUrl()))
        player.prepare()
        player.play()
        delay(2000)
        if (!item.viewed) onViewed(item)
    }
    VerticalPager(pager, Modifier.fillMaxSize().background(Color.Black), beyondViewportPageCount = 1,
        key = { items[it].id }) { page ->
        val item = items[page]
        Box(Modifier.fillMaxSize().clickable(MutableInteractionSource(), indication = null) {
            if (page != current) return@clickable
            paused = !paused
            if (paused) player.pause() else player.play()
        }) {
            ShortPoster(directory, item)
            if (page == current) AndroidView(factory = { ctx ->
                PlayerView(ctx).apply {
                    useController = false
                    setShutterBackgroundColor(android.graphics.Color.TRANSPARENT)
                    setKeepContentOnPlayerReset(true)
                }
            }, update = { view ->
                view.player = player
                view.resizeMode = if (item.width > item.height) AspectRatioFrameLayout.RESIZE_MODE_FIT
                    else AspectRatioFrameLayout.RESIZE_MODE_ZOOM
            }, onRelease = { it.player = null }, modifier = Modifier.fillMaxSize())
            overlay(item, page == current && paused)
        }
    }
}

/** Кадр-обложка под видео, пока оно грузится. */
@Composable
internal fun ShortPoster(directory: DirectoryClient, item: ShortItem) {
    if (!item.poster) return
    val bitmap by produceState<Bitmap?>(null, item.id) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val connection = URL(item.posterUrl()).openConnection() as HttpURLConnection
                connection.setRequestProperty("Authorization", directory.authorization)
                connection.connectTimeout = 7000
                connection.readTimeout = 10000
                try { if (connection.responseCode == 200) connection.inputStream.use(BitmapFactory::decodeStream) else null }
                finally { connection.disconnect() }
            }.getOrNull()
        }
    }
    bitmap?.let {
        Image(it.asImageBitmap(), null, Modifier.fillMaxSize(),
            contentScale = if (item.width > item.height) ContentScale.Fit else ContentScale.Crop)
    }
}
