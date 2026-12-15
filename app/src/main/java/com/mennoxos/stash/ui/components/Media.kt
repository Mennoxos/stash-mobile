package com.mennoxos.stash.ui.components

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImagePainter
import coil.compose.SubcomposeAsyncImage
import coil.compose.SubcomposeAsyncImageContent
import coil.request.ImageRequest
import com.mennoxos.stash.StashApp
import com.mennoxos.stash.ui.theme.Matte

/** Modifier for any media surface: applies Matte's screenshot blur when it's switched on. */
@Composable
fun Modifier.mediaBlur(): Modifier {
    val look = Matte.look
    return if (look.blurMedia && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) this.clipToBounds().blur(look.blurRadius) else this
}

/**
 * Image from the Stash server (or any URL). Server paths are resolved against the configured
 * server; requests carry the API key through the shared OkHttp client.
 */
@Composable
fun StashImage(
    url: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    placeholderIcon: ImageVector = Icons.Outlined.Image,
    blur: Boolean = true,
    crossfade: Boolean = true,
    /** A smaller copy that may already be decoded (a grid thumbnail), shown until [url] loads. */
    placeholderUrl: String? = null,
) {
    val context = LocalContext.current
    val resolved = remember(url) { StashApp.container.client.resolve(url) }
    val placeholder = remember(placeholderUrl, resolved) { placeholderUrl?.let { StashApp.container.client.resolve(it) } ?: resolved }
    val c = Matte.colors
    // Every size of the same picture shares one memory-cache entry, and whatever is already decoded
    // (the small card copy, say) is shown while a sharper one loads. So a detail page opened from a
    // card has its picture on the very first frame, which is what keeps the open animation clean.
    val request = remember(resolved, placeholder) {
        ImageRequest.Builder(context).data(resolved).crossfade(crossfade)
            .apply { if (resolved != null) memoryCacheKey(resolved); if (placeholder != null) placeholderMemoryCacheKey(placeholder) }
            .build()
    }
    SubcomposeAsyncImage(
        model = request,
        contentDescription = null,
        contentScale = contentScale,
        modifier = (if (blur) modifier.mediaBlur() else modifier).background(c.surface2),
    ) {
        when (val st = painter.state) {
            is AsyncImagePainter.State.Loading -> if (st.painter != null) SubcomposeAsyncImageContent() else Box(Modifier.fillMaxSize().shimmer())
            is AsyncImagePainter.State.Error -> Box(Modifier.fillMaxSize().background(c.surface2), contentAlignment = Alignment.Center) {
                Icon(placeholderIcon, null, tint = c.muted.copy(alpha = 0.5f), modifier = Modifier.background(c.surface2).padding4())
            }
            is AsyncImagePainter.State.Empty -> Box(Modifier.fillMaxSize().shimmer())
            else -> SubcomposeAsyncImageContent()
        }
    }
}

private fun Modifier.padding4() = this.then(Modifier.fillMaxSize(0.3f))
