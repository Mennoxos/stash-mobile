package com.mennoxos.stash.ui.screens

import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.LocalFireDepartment
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import com.mennoxos.stash.StashApp
import com.mennoxos.stash.data.Image
import com.mennoxos.stash.ui.components.RatingStars
import com.mennoxos.stash.ui.components.StashImage
import com.mennoxos.stash.ui.components.SharedKeys
import com.mennoxos.stash.ui.components.sharedMedia
import androidx.compose.foundation.layout.aspectRatio
import com.mennoxos.stash.ui.components.mediaBlur
import com.mennoxos.stash.ui.nav.Nav
import kotlinx.coroutines.launch

@Composable
fun ImageViewerScreen(nav: Nav, start: Int) {
    val images = remember { mutableStateListOf<Image>().also { it.addAll(ViewerHolder.images) } }
    // Nothing to show (the app was restored without the list): leave once, not on every recomposition.
    if (images.isEmpty()) { androidx.compose.runtime.LaunchedEffect(Unit) { nav.back() }; return }
    val pager = rememberPagerState(initialPage = start.coerceIn(0, images.size - 1)) { images.size }
    var chrome by remember { mutableStateOf(true) }
    val scope = rememberCoroutineScope()
    val repo = StashApp.container.repo
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        HorizontalPager(pager, Modifier.fillMaxSize(), beyondViewportPageCount = 1, key = { images[it].id }) { i ->
            val img = images[i]
            if (img.isVideo) ClipPlayer(StashApp.container.client.resolve(img.paths.image), active = pager.currentPage == i)
            // Only the page on screen takes part in the flight back to the grid, not its neighbours.
            else ZoomableImage(img, if (i == pager.currentPage) SharedKeys.key("image", img.id, "grid") else null) { chrome = !chrome }
        }
        if (chrome) {
            val img = images[pager.currentPage]
            Row(Modifier.fillMaxWidth().background(Color(0x66000000)).statusBarsPadding(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { nav.back() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Color.White) }
                Text("${pager.currentPage + 1} / ${images.size}", color = Color.White, modifier = Modifier.weight(1f))
            }
            Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().background(Color(0x66000000)).navigationBarsPadding().padding(12.dp)) {
                img.title?.takeIf { it.isNotBlank() }?.let { Text(it, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                if (img.performers.isNotEmpty()) Text(img.performers.joinToString(", ") { it.name }, color = Color(0xCCFFFFFF), fontSize = 12.sp)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RatingStars(img.rating100, { r ->
                        images[pager.currentPage] = img.copy(rating100 = r); scope.launch { runCatching { repo.rateImage(img.id, r) } }
                    }, size = 20.dp)
                    IconButton(onClick = {
                        images[pager.currentPage] = img.copy(o_counter = (img.o_counter ?: 0) + 1); scope.launch { runCatching { repo.imageAddO(img.id) } }
                    }) { Icon(Icons.Outlined.LocalFireDepartment, "O", tint = Color.White) }
                    Text((img.o_counter ?: 0).toString(), color = Color.White)
                }
            }
        }
    }
}

@kotlin.OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun ZoomableImage(img: Image, sharedKey: String?, onTap: () -> Unit) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    val state = rememberTransformableState { zoom, pan, _ ->
        scale = (scale * zoom).coerceIn(1f, 6f)
        offset = if (scale > 1f) offset + pan else Offset.Zero
    }
    Box(
        Modifier.fillMaxSize()
            .pointerInput(img.id) {
                detectTapGestures(onTap = { onTap() }, onDoubleTap = { if (scale > 1f) { scale = 1f; offset = Offset.Zero } else scale = 2.5f })
            }
            .transformable(state, canPan = { scale > 1f }),
    ) {
        Box(Modifier.fillMaxSize().graphicsLayer { scaleX = scale; scaleY = scale; translationX = offset.x; translationY = offset.y }, contentAlignment = Alignment.Center) {
            // The box hugs the picture (its own aspect ratio), so the square grid crop opens up into the
            // whole picture as it flies, instead of a letterboxed square.
            Box(Modifier.aspectRatio(img.aspect.coerceIn(0.2f, 5f)).sharedMedia(sharedKey, corner = 0.dp, flightCorner = 10.dp)) {
                StashImage(img.paths.image, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, placeholderUrl = img.paths.thumbnail)
            }
        }
    }
}

/** Short looping video for image-library clips (gifs and mp4s stored as images). */
@OptIn(UnstableApi::class)
@Composable
private fun ClipPlayer(url: String?, active: Boolean) {
    val context = LocalContext.current
    val exo = remember {
        ExoPlayer.Builder(context)
            .setMediaSourceFactory(DefaultMediaSourceFactory(OkHttpDataSource.Factory(StashApp.container.client.http)))
            .build().apply {
                repeatMode = Player.REPEAT_MODE_ONE
                url?.let { setMediaItem(MediaItem.fromUri(it)); prepare() }
            }
    }
    exo.playWhenReady = active
    DisposableEffect(Unit) { onDispose { exo.release() } }
    AndroidView({ PlayerView(it).apply { useController = false; player = exo } }, Modifier.fillMaxSize().mediaBlur())
}
