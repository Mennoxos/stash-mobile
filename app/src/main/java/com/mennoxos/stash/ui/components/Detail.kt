package com.mennoxos.stash.ui.components

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mennoxos.stash.ui.theme.Matte

/** Lets one item of a padded grid reach the screen edges (for hero images). */
fun Modifier.fullBleed(horizontal: Dp): Modifier = this.layout { m, c ->
    val extra = (horizontal * 2).roundToPx()
    val w = c.maxWidth + extra
    val p = m.measure(c.copy(minWidth = w, maxWidth = w))
    layout(c.maxWidth, p.height) { p.place(-extra / 2, 0) }
}

/**
 * Detail page frame: the content scrolls under a transparent bar that turns solid (and shows the
 * title) once the hero has scrolled away.
 */
@Composable
fun DetailFrame(
    title: String,
    grid: LazyGridState,
    onBack: () -> Unit,
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable BoxScope.() -> Unit,
) {
    val c = Matte.colors
    val solid by remember { derivedStateOf { if (grid.firstVisibleItemIndex > 0) 1f else (grid.firstVisibleItemScrollOffset / 500f).coerceIn(0f, 1f) } }
    Box(Modifier.fillMaxSize().background(c.bg)) {
        content()
        Row(
            Modifier.fillMaxWidth().background(c.bg.copy(alpha = solid)).statusBarsPadding().height(56.dp).padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Box(Modifier.size(38.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.3f * (1f - solid))), contentAlignment = Alignment.Center) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = Color.White)
                }
            }
            Text(title, color = c.textStrong, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).graphicsLayer { alpha = ((solid - 0.6f) / 0.4f).coerceIn(0f, 1f) })
            actions()
        }
    }
}

/** Big picture at the top of a detail page, fading into the background, with the title over it. */
@Composable
fun DetailHero(
    image: String?,
    title: String,
    subtitle: String?,
    height: Dp,
    sharedKey: String? = null,
    logo: Boolean = false,
    padding: Dp = 16.dp,
) {
    val c = Matte.colors
    Box(Modifier.fullBleed(padding).fillMaxWidth().height(height).sharedMedia(sharedKey)) {
        if (logo) {
            // Studio logos: soft blurred backdrop, logo centred.
            StashImage(image, Modifier.fillMaxSize().graphicsLayer { alpha = 0.35f }.then(if (Build.VERSION.SDK_INT >= 31) Modifier.blur(40.dp) else Modifier), blur = false)
            StashImage(image, Modifier.align(Alignment.Center).padding(top = 40.dp).fillMaxWidth(0.6f).height(height * 0.4f), contentScale = ContentScale.Fit)
        } else {
            StashImage(image, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color(0x80000000), 0.25f to Color.Transparent, 0.6f to Color.Transparent, 1f to c.bg)))
        Column(Modifier.align(Alignment.BottomStart).padding(horizontal = padding + 4.dp, vertical = 8.dp)) {
            Text(title, color = Color.White, style = MaterialTheme.typography.headlineLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (!subtitle.isNullOrBlank()) Text(subtitle, color = Color(0xCCFFFFFF), style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
