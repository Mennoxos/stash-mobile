package com.mennoxos.stash.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Collections
import androidx.compose.material.icons.outlined.LocalOffer
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mennoxos.stash.data.Gallery
import com.mennoxos.stash.data.Group
import com.mennoxos.stash.data.Image
import com.mennoxos.stash.data.Marker
import com.mennoxos.stash.data.Performer
import com.mennoxos.stash.data.Scene
import com.mennoxos.stash.data.Studio
import com.mennoxos.stash.data.Tag
import com.mennoxos.stash.ui.theme.Matte

private val bottomShade = Brush.verticalGradient(0.55f to Color.Transparent, 1f to Color(0xB0000000))

/** Thumbnail with Matte's badges: resolution · duration, rating, organized tick, watch progress. */
@Composable
fun SceneThumb(scene: Scene, modifier: Modifier = Modifier, playCount: Int? = null) {
    val c = Matte.colors
    val f = scene.file
    Box(modifier.fillMaxWidth().aspectRatio(16f / 9f).background(c.surface2)) {
        StashImage(scene.paths.screenshot, Modifier.fillMaxSize(), placeholderIcon = Icons.Outlined.Videocam)
        Box(Modifier.fillMaxSize().background(bottomShade))
        val res = f?.let { Fmt.resolution(it.width, it.height) }.orEmpty()
        Badge(listOf(res, Fmt.duration(scene.duration)).filter { it.isNotEmpty() }.joinToString(" · "),
            Modifier.align(Alignment.BottomEnd).padding(6.dp))
        if (scene.rating100 != null) {
            Badge(Fmt.stars(scene.rating100), Modifier.align(Alignment.TopEnd).padding(6.dp), icon = Icons.Filled.Star, iconTint = c.star)
        }
        Row(Modifier.align(Alignment.TopStart).padding(6.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            if (scene.organized) {
                Icon(Icons.Filled.CheckCircle, "Organized", tint = c.good,
                    modifier = Modifier.size(18.dp).clip(CircleShape).background(Color(0xCC0E0F11)).padding(1.dp))
            }
            val plays = playCount ?: scene.play_count ?: 0
            if (plays > 1) Badge("${plays}×")
        }
        val resume = scene.resume_time ?: 0.0
        if (resume > 0 && scene.duration > 0) {
            val frac = (resume / scene.duration).toFloat().coerceIn(0f, 1f)
            Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(3.dp).background(Color(0x55FFFFFF))) {
                Box(Modifier.fillMaxWidth(frac).height(3.dp).background(c.accent))
            }
        }
    }
}

private fun performerLine(scene: Scene): String {
    val names = scene.performers.map { it.name }
    return when {
        names.isEmpty() -> scene.studio?.name.orEmpty()
        names.size <= 2 -> names.joinToString(", ")
        else -> names.take(2).joinToString(", ") + "  +${names.size - 2}"
    }
}

@Composable
fun SceneCard(scene: Scene, onClick: () -> Unit, modifier: Modifier = Modifier, onLongClick: (() -> Unit)? = null, playCount: Int? = null) {
    val look = Matte.look
    val c = look.colors
    MatteCard(modifier, onClick = onClick, onLongClick = onLongClick) {
        Column {
            SceneThumb(scene, playCount = playCount)
            Column(Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                Text(scene.displayTitle, color = c.textStrong, style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                val line = performerLine(scene)
                val sub = listOfNotNull(line.takeIf { it.isNotEmpty() }, if (look.showSceneDate) Fmt.date(scene.date).takeIf { it.isNotEmpty() } else null)
                if (sub.isNotEmpty()) {
                    Text(sub.joinToString(" · "), color = c.muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (scene.tags.isNotEmpty() || scene.performers.isNotEmpty() || (scene.o_counter ?: 0) > 0) {
                    Spacer(Modifier.height(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (scene.tags.isNotEmpty()) MetaIcon(Icons.Outlined.LocalOffer, scene.tags.size.toString())
                        if (scene.performers.isNotEmpty()) MetaIcon(Icons.Outlined.Person, scene.performers.size.toString())
                        if ((scene.o_counter ?: 0) > 0) MetaIcon(Icons.Filled.Favorite, scene.o_counter.toString())
                    }
                }
            }
        }
    }
}

/** Compact card for horizontal rows on the home screen. */
@Composable
fun SceneRowCard(scene: Scene, onClick: () -> Unit, width: Dp = 240.dp) {
    val c = Matte.colors
    MatteCard(Modifier.width(width), onClick = onClick) {
        Column {
            SceneThumb(scene)
            Column(Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
                Text(scene.displayTitle, color = c.textStrong, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(performerLine(scene).ifEmpty { " " }, color = c.muted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
fun PerformerCard(p: Performer, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = Matte.colors
    MatteCard(modifier, onClick = onClick) {
        Column {
            Box(Modifier.fillMaxWidth().aspectRatio(2f / 3f)) {
                StashImage(p.image_path, Modifier.fillMaxSize(), placeholderIcon = Icons.Outlined.Person)
                Box(Modifier.fillMaxSize().background(bottomShade))
                if (p.favorite) {
                    Icon(Icons.Filled.Favorite, "Favourite", tint = c.like, modifier = Modifier.align(Alignment.TopEnd).padding(6.dp).size(18.dp))
                }
                if (p.rating100 != null) {
                    Badge(Fmt.stars(p.rating100), Modifier.align(Alignment.TopStart).padding(6.dp), icon = Icons.Filled.Star, iconTint = c.star)
                }
                Row(Modifier.align(Alignment.BottomStart).padding(6.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (p.scene_count > 0) Badge(p.scene_count.toString(), icon = Icons.Filled.PlayArrow)
                    if (p.image_count > 0) Badge(Fmt.count(p.image_count), icon = Icons.Outlined.Collections)
                }
            }
            Column(Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
                Text(p.name, color = c.textStrong, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val sub = listOfNotNull(
                    p.disambiguation?.takeIf { it.isNotBlank() },
                    Fmt.age(p.birthdate)?.let { "$it" },
                    p.country?.takeIf { it.isNotBlank() },
                ).joinToString(" · ")
                Text(sub.ifEmpty { " " }, color = c.muted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
fun Avatar(url: String?, size: Dp, modifier: Modifier = Modifier, ring: Color? = null) {
    val c = Matte.colors
    val m = if (ring != null) modifier.size(size).border(2.dp, ring, CircleShape).padding(3.dp) else modifier.size(size)
    StashImage(url, m.clip(CircleShape).background(c.surface2), placeholderIcon = Icons.Outlined.Person)
}

@Composable
fun PerformerAvatarTile(name: String, image: String?, onClick: () -> Unit, size: Dp = 64.dp, sub: String? = null) {
    val c = Matte.colors
    Column(
        Modifier.width(size + 16.dp).clip(MaterialTheme.shapes.small).then(Modifier.clickableNoRipple(onClick)).padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Avatar(image, size)
        Spacer(Modifier.height(4.dp))
        Text(name, color = c.text, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (sub != null) Text(sub, color = c.muted, fontSize = 10.sp, maxLines = 1)
    }
}

/** Generic image tile for studios, tags, groups and galleries. */
@Composable
fun EntityTile(
    title: String,
    image: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    aspect: Float = 16f / 9f,
    subtitle: String? = null,
    badges: List<Pair<ImageVector, String>> = emptyList(),
    favorite: Boolean = false,
    rating100: Int? = null,
    placeholder: ImageVector = Icons.Outlined.PhotoLibrary,
    fit: ContentScale = ContentScale.Crop,
) {
    val c = Matte.colors
    MatteCard(modifier, onClick = onClick) {
        Column {
            Box(Modifier.fillMaxWidth().aspectRatio(aspect).background(c.surface2)) {
                StashImage(image, Modifier.fillMaxSize().padding(if (fit == ContentScale.Fit) 12.dp else 0.dp), contentScale = fit, placeholderIcon = placeholder)
                if (fit != ContentScale.Fit) Box(Modifier.fillMaxSize().background(bottomShade))
                if (favorite) Icon(Icons.Filled.Favorite, null, tint = c.like, modifier = Modifier.align(Alignment.TopEnd).padding(6.dp).size(18.dp))
                if (rating100 != null) Badge(Fmt.stars(rating100), Modifier.align(Alignment.TopStart).padding(6.dp), icon = Icons.Filled.Star, iconTint = c.star)
                if (badges.isNotEmpty()) {
                    Row(Modifier.align(Alignment.BottomEnd).padding(6.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        badges.forEach { (i, t) -> Badge(t, icon = i) }
                    }
                }
            }
            Column(Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
                Text(title, color = c.textStrong, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (subtitle != null) Text(subtitle, color = c.muted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
fun StudioTile(s: Studio, onClick: () -> Unit, modifier: Modifier = Modifier) = EntityTile(
    s.name, s.image_path, onClick, modifier, aspect = 16f / 9f,
    subtitle = s.parent_studio?.name, favorite = s.favorite, rating100 = s.rating100,
    badges = listOfNotNull(Icons.Filled.PlayArrow to s.scene_count.toString(), if (s.performer_count > 0) Icons.Outlined.Person to s.performer_count.toString() else null),
    placeholder = Icons.Outlined.Videocam, fit = ContentScale.Fit,
)

@Composable
fun TagTile(t: Tag, onClick: () -> Unit, modifier: Modifier = Modifier) = EntityTile(
    t.name, t.image_path, onClick, modifier, aspect = 16f / 10f,
    subtitle = t.parents.joinToString(", ") { it.name }.ifEmpty { null }, favorite = t.favorite,
    badges = listOfNotNull(
        if (t.scene_count > 0) Icons.Filled.PlayArrow to t.scene_count.toString() else null,
        if (t.performer_count > 0) Icons.Outlined.Person to t.performer_count.toString() else null,
    ),
    placeholder = Icons.Outlined.LocalOffer,
)

@Composable
fun GroupTile(g: Group, onClick: () -> Unit, modifier: Modifier = Modifier) = EntityTile(
    g.name, g.front_image_path, onClick, modifier, aspect = 2f / 3f,
    subtitle = listOfNotNull(g.studio?.name, Fmt.date(g.date).takeIf { it.isNotEmpty() }).joinToString(" · ").ifEmpty { null },
    rating100 = g.rating100, badges = listOf(Icons.Filled.PlayArrow to g.scene_count.toString()), placeholder = Icons.Outlined.Movie,
)

@Composable
fun GalleryTile(g: Gallery, onClick: () -> Unit, modifier: Modifier = Modifier) = EntityTile(
    g.displayTitle, g.paths.cover, onClick, modifier, aspect = 4f / 5f,
    subtitle = g.performers.joinToString(", ") { it.name }.ifEmpty { g.studio?.name },
    rating100 = g.rating100, badges = listOf(Icons.Outlined.Collections to g.image_count.toString()),
)

@Composable
fun ImageTile(img: Image, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = Matte.colors
    Box(modifier.aspectRatio(1f).clip(androidx.compose.foundation.shape.RoundedCornerShape(4.dp)).background(c.surface2).clickableNoRipple(onClick)) {
        StashImage(img.paths.thumbnail, Modifier.fillMaxSize())
        if (img.isVideo) Icon(Icons.Filled.PlayArrow, null, tint = Color.White, modifier = Modifier.align(Alignment.Center).size(28.dp))
        if (img.rating100 != null) Badge(Fmt.stars(img.rating100), Modifier.align(Alignment.TopEnd).padding(4.dp), icon = Icons.Filled.Star, iconTint = c.star)
    }
}

@Composable
fun MarkerCard(m: Marker, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = Matte.colors
    MatteCard(modifier, onClick = onClick) {
        Column {
            Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f)) {
                StashImage(m.screenshot, Modifier.fillMaxSize())
                Box(Modifier.fillMaxSize().background(bottomShade))
                Badge(Fmt.duration(m.seconds), Modifier.align(Alignment.BottomEnd).padding(6.dp))
            }
            Column(Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
                Text(m.title.ifBlank { m.primary_tag?.name ?: "Marker" }, color = c.textStrong, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(listOfNotNull(m.primary_tag?.name, m.scene?.title).joinToString(" · "), color = c.muted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

fun Modifier.clickableNoRipple(onClick: () -> Unit): Modifier = this.clickable(onClick = onClick)
