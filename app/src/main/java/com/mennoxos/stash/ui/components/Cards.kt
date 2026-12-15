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
import androidx.compose.foundation.shape.RoundedCornerShape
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

private val bottomShade = Brush.verticalGradient(0.5f to Color.Transparent, 1f to Color(0xCC000000))
private val topShade = Brush.verticalGradient(0f to Color(0x66000000), 0.35f to Color.Transparent)

/** Short resolution label, "4K" for the big ones. */
private fun resLabel(w: Int?, h: Int?): String {
    val short = minOf(w ?: 0, h ?: 0)
    return when {
        short >= 2000 -> "4K"
        short >= 1400 -> "1440p"
        short >= 1000 -> "1080p"
        short >= 700 -> "720p"
        short > 0 -> "${short}p"
        else -> ""
    }
}

/** Thumbnail with its badges: resolution, duration, rating, organized tick and watch progress. */
@Composable
fun SceneThumb(scene: Scene, modifier: Modifier = Modifier, playCount: Int? = null, sharedKey: String? = null, corner: Dp = Matte.look.radius) {
    val c = Matte.colors
    val f = scene.file
    Box(modifier.fillMaxWidth().aspectRatio(16f / 9f).sharedMedia(sharedKey, corner = corner, flightCorner = 0.dp).clip(RoundedCornerShape(corner)).background(c.surface2)) {
        StashImage(scene.paths.screenshot, Modifier.fillMaxSize(), placeholderIcon = Icons.Outlined.Videocam)
        Box(Modifier.fillMaxSize().background(bottomShade))
        Box(Modifier.fillMaxSize().background(topShade))
        Badge(Fmt.duration(scene.duration), Modifier.align(Alignment.BottomEnd).padding(8.dp))
        Row(Modifier.align(Alignment.TopStart).padding(8.dp), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
            val res = resLabel(f?.width, f?.height)
            if (res.isNotEmpty()) Badge(res, bg = if (res == "4K") c.accent.copy(alpha = 0.9f) else Color(0xB3000000))
            val plays = playCount ?: scene.play_count ?: 0
            if (plays > 1) Badge("${plays}×")
        }
        Row(Modifier.align(Alignment.TopEnd).padding(8.dp), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
            if (scene.organized) Icon(Icons.Filled.CheckCircle, "Organized", tint = c.good, modifier = Modifier.size(18.dp).clip(CircleShape).background(Color(0xB3000000)).padding(1.dp))
            if (scene.rating100 != null) Badge(Fmt.stars(scene.rating100), icon = Icons.Filled.Star, iconTint = c.star)
        }
        val resume = scene.resume_time ?: 0.0
        if (resume > 0 && scene.duration > 0) {
            val frac = (resume / scene.duration).toFloat().coerceIn(0.02f, 1f)
            Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(4.dp).background(Color(0x40FFFFFF))) {
                Box(Modifier.fillMaxWidth(frac).height(4.dp).background(c.accent))
            }
        }
    }
}

private fun performerLine(scene: Scene): String {
    val names = scene.performers.map { it.name }
    return when {
        names.isEmpty() -> scene.studio?.name.orEmpty()
        names.size <= 2 -> names.joinToString(", ")
        else -> names.take(2).joinToString(", ") + " +${names.size - 2}"
    }
}

/** Grid card: image first, title and people under it, no box around it. */
@Composable
fun SceneCard(
    scene: Scene,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    playCount: Int? = null,
    origin: String = "grid",
) {
    val look = Matte.look
    val c = look.colors
    Column(modifier.pressable({ SharedKeys.open("scene", scene.id, origin, scene); onClick() }, onLongClick, pressedScale = 0.97f)) {
        SceneThumb(scene, playCount = playCount, sharedKey = SharedKeys.key("scene", scene.id, origin))
        Column(Modifier.padding(start = 2.dp, end = 2.dp, top = 8.dp, bottom = 4.dp)) {
            Text(scene.displayTitle, color = c.textStrong, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val line = performerLine(scene)
            val sub = listOfNotNull(
                line.takeIf { it.isNotEmpty() },
                if (look.showSceneDate) Fmt.date(scene.date).takeIf { it.isNotEmpty() } else null,
            )
            if (sub.isNotEmpty()) Text(sub.joinToString(" · "), color = c.muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (look.showCardDetails && (scene.tags.isNotEmpty() || (scene.o_counter ?: 0) > 0)) {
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

/** Compact card for horizontal rows. */
@Composable
fun SceneRowCard(scene: Scene, onClick: () -> Unit, width: Dp = 250.dp, origin: String = "row", onLongClick: (() -> Unit)? = null) {
    val c = Matte.colors
    Column(Modifier.width(width).pressable({ SharedKeys.open("scene", scene.id, origin, scene); onClick() }, onLongClick, pressedScale = 0.96f)) {
        SceneThumb(scene, sharedKey = SharedKeys.key("scene", scene.id, origin))
        Spacer(Modifier.height(8.dp))
        Text(scene.displayTitle, color = c.textStrong, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 2.dp))
        Text(performerLine(scene).ifEmpty { " " }, color = c.muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 2.dp))
    }
}

/** Continue-watching card: progress and time left. */
@Composable
fun ContinueCard(scene: Scene, onClick: () -> Unit, width: Dp = 280.dp, origin: String = "continue", onLongClick: (() -> Unit)? = null) {
    val c = Matte.colors
    val left = (scene.duration - (scene.resume_time ?: 0.0)).coerceAtLeast(0.0)
    Column(Modifier.width(width).pressable({ SharedKeys.open("scene", scene.id, origin, scene); onClick() }, onLongClick, pressedScale = 0.96f)) {
        Box {
            SceneThumb(scene, sharedKey = SharedKeys.key("scene", scene.id, origin))
            Box(
                Modifier.align(Alignment.Center).size(44.dp).clip(CircleShape).background(Color(0x99000000)),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Filled.PlayArrow, "Resume", tint = Color.White, modifier = Modifier.size(28.dp)) }
        }
        Spacer(Modifier.height(8.dp))
        Text(scene.displayTitle, color = c.textStrong, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 2.dp))
        Text(if (left > 60) "${Fmt.longDuration(left)} left" else "Almost done", color = c.accent, fontSize = 12.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(horizontal = 2.dp))
    }
}

/** Portrait performer card, name over the photo. */
@Composable
fun PerformerCard(p: Performer, onClick: () -> Unit, modifier: Modifier = Modifier, origin: String = "grid") {
    val c = Matte.colors
    val shape = RoundedCornerShape(Matte.look.radius)
    Box(
        modifier.pressable({ SharedKeys.open("performer", p.id, origin, p); onClick() }, pressedScale = 0.96f)
            .fillMaxWidth().aspectRatio(2f / 3f)
            .sharedMedia(SharedKeys.key("performer", p.id, origin), corner = Matte.look.radius, flightCorner = 0.dp)
            .clip(shape).background(c.surface2),
    ) {
        StashImage(p.image_path, Modifier.fillMaxSize(), placeholderIcon = Icons.Outlined.Person)
        Box(Modifier.fillMaxSize().background(bottomShade))
        if (p.favorite) Icon(Icons.Filled.Favorite, "Favourite", tint = c.like, modifier = Modifier.align(Alignment.TopEnd).padding(8.dp).size(20.dp))
        if (p.rating100 != null) Badge(Fmt.stars(p.rating100), Modifier.align(Alignment.TopStart).padding(8.dp), icon = Icons.Filled.Star, iconTint = c.star)
        Column(Modifier.align(Alignment.BottomStart).padding(10.dp)) {
            Text(p.name, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val sub = listOfNotNull(
                p.scene_count.takeIf { it > 0 }?.let { "$it scenes" },
                Fmt.age(p.birthdate)?.let { "$it" },
                p.country?.takeIf { it.isNotBlank() },
            ).joinToString(" · ")
            if (sub.isNotEmpty()) Text(sub, color = Color(0xCCFFFFFF), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
fun Avatar(url: String?, size: Dp, modifier: Modifier = Modifier, ring: Color? = null, gradientRing: Boolean = false) {
    val c = Matte.colors
    val m = when {
        gradientRing -> modifier.size(size).border(2.5.dp, Brush.sweepGradient(listOf(c.accent, c.like, c.star, c.accent)), CircleShape).padding(4.dp)
        ring != null -> modifier.size(size).border(2.dp, ring, CircleShape).padding(3.dp)
        else -> modifier.size(size)
    }
    StashImage(url, m.clip(CircleShape).background(c.surface2), placeholderIcon = Icons.Outlined.Person)
}

@Composable
fun PerformerAvatarTile(name: String, image: String?, onClick: () -> Unit, size: Dp = 64.dp, sub: String? = null, highlight: Boolean = false) {
    val c = Matte.colors
    Column(
        Modifier.width(size + 18.dp).pressable(onClick, pressedScale = 0.92f).padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Avatar(image, size, gradientRing = highlight)
        Spacer(Modifier.height(6.dp))
        Text(name, color = c.text, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (sub != null) Text(sub, color = c.muted, fontSize = 10.sp, maxLines = 1)
    }
}

/** Generic image tile for studios, tags, groups and galleries: title over the image. */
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
    val shape = RoundedCornerShape(Matte.look.radius)
    if (fit == ContentScale.Fit) {
        // Logos: show the logo on a surface, title under it.
        Column(modifier.pressable(onClick, pressedScale = 0.96f)) {
            Box(Modifier.fillMaxWidth().aspectRatio(aspect).clip(shape).background(c.surface2)) {
                StashImage(image, Modifier.fillMaxSize().padding(18.dp), contentScale = ContentScale.Fit, placeholderIcon = placeholder)
                if (favorite) Icon(Icons.Filled.Favorite, null, tint = c.like, modifier = Modifier.align(Alignment.TopEnd).padding(8.dp).size(18.dp))
                if (badges.isNotEmpty()) Row(Modifier.align(Alignment.BottomEnd).padding(8.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) { badges.forEach { (i, t) -> Badge(t, icon = i) } }
            }
            Spacer(Modifier.height(6.dp))
            Text(title, color = c.textStrong, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 2.dp))
            if (subtitle != null) Text(subtitle, color = c.muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 2.dp))
        }
        return
    }
    Box(modifier.pressable(onClick, pressedScale = 0.96f).fillMaxWidth().aspectRatio(aspect).clip(shape).background(c.surface2)) {
        StashImage(image, Modifier.fillMaxSize(), placeholderIcon = placeholder)
        Box(Modifier.fillMaxSize().background(bottomShade))
        if (favorite) Icon(Icons.Filled.Favorite, null, tint = c.like, modifier = Modifier.align(Alignment.TopEnd).padding(8.dp).size(18.dp))
        if (rating100 != null) Badge(Fmt.stars(rating100), Modifier.align(Alignment.TopStart).padding(8.dp), icon = Icons.Filled.Star, iconTint = c.star)
        Column(Modifier.align(Alignment.BottomStart).padding(10.dp)) {
            Text(title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val line = listOfNotNull(subtitle, badges.joinToString("  ") { it.second }.takeIf { it.isNotEmpty() && subtitle == null }).firstOrNull()
            if (line != null) Text(line, color = Color(0xCCFFFFFF), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (badges.isNotEmpty() && subtitle != null) {
            Row(Modifier.align(Alignment.TopEnd).padding(8.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) { badges.take(1).forEach { (i, t) -> Badge(t, icon = i) } }
        }
    }
}

@Composable
fun StudioTile(s: Studio, onClick: () -> Unit, modifier: Modifier = Modifier) = EntityTile(
    s.name, s.image_path, onClick, modifier, aspect = 16f / 9f,
    subtitle = listOfNotNull(s.parent_studio?.name, "${s.scene_count} scenes").joinToString(" · "), favorite = s.favorite, rating100 = s.rating100,
    placeholder = Icons.Outlined.Videocam, fit = ContentScale.Fit,
)

@Composable
fun TagTile(t: Tag, onClick: () -> Unit, modifier: Modifier = Modifier) = EntityTile(
    t.name, t.image_path, onClick, modifier, aspect = 16f / 10f,
    subtitle = listOfNotNull(
        if (t.scene_count > 0) "${t.scene_count} scenes" else null,
        if (t.performer_count > 0) "${t.performer_count} performers" else null,
    ).joinToString(" · ").ifEmpty { null },
    favorite = t.favorite, placeholder = Icons.Outlined.LocalOffer,
)

@Composable
fun GroupTile(g: Group, onClick: () -> Unit, modifier: Modifier = Modifier) = EntityTile(
    g.name, g.front_image_path, onClick, modifier, aspect = 2f / 3f,
    subtitle = listOfNotNull(g.studio?.name, "${g.scene_count} scenes").joinToString(" · "),
    rating100 = g.rating100, placeholder = Icons.Outlined.Movie,
)

@Composable
fun GalleryTile(g: Gallery, onClick: () -> Unit, modifier: Modifier = Modifier) = EntityTile(
    g.displayTitle, g.paths.cover, onClick, modifier, aspect = 4f / 5f,
    subtitle = listOfNotNull(g.performers.joinToString(", ") { it.name }.ifEmpty { g.studio?.name }, "${g.image_count} images").joinToString(" · "),
    rating100 = g.rating100, badges = listOf(Icons.Outlined.Collections to g.image_count.toString()),
)

@Composable
fun ImageTile(img: Image, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = Matte.colors
    Box(
        modifier.pressable({ SharedKeys.open("image", img.id, "grid", img); onClick() }, pressedScale = 0.95f).aspectRatio(1f)
            .sharedMedia(SharedKeys.key("image", img.id, "grid"), corner = 10.dp, flightCorner = 0.dp)
            .clip(RoundedCornerShape(10.dp)).background(c.surface2),
    ) {
        StashImage(img.paths.thumbnail, Modifier.fillMaxSize())
        if (img.isVideo) {
            Box(Modifier.align(Alignment.Center).size(36.dp).clip(CircleShape).background(Color(0x99000000)), contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.PlayArrow, null, tint = Color.White, modifier = Modifier.size(22.dp))
            }
        }
        if (img.rating100 != null) Badge(Fmt.stars(img.rating100), Modifier.align(Alignment.TopEnd).padding(6.dp), icon = Icons.Filled.Star, iconTint = c.star)
    }
}

@Composable
fun MarkerCard(m: Marker, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = Matte.colors
    Column(modifier.pressable(onClick, pressedScale = 0.96f)) {
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(Matte.look.radius)).background(c.surface2)) {
            StashImage(m.screenshot, Modifier.fillMaxSize())
            Box(Modifier.fillMaxSize().background(bottomShade))
            Badge(Fmt.duration(m.seconds), Modifier.align(Alignment.BottomEnd).padding(8.dp), icon = Icons.Filled.PlayArrow)
        }
        Spacer(Modifier.height(6.dp))
        Text(m.title.ifBlank { m.primary_tag?.name ?: "Marker" }, color = c.textStrong, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 2.dp))
        Text(listOfNotNull(m.primary_tag?.name, m.scene?.title).joinToString(" · "), color = c.muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 2.dp))
    }
}

fun Modifier.clickableNoRipple(onClick: () -> Unit): Modifier = this.clickable(onClick = onClick)

/** One-line list row for the list layout: thumbnail left, details right. */
@Composable
fun SceneListRow(scene: Scene, onClick: () -> Unit, onLongClick: (() -> Unit)? = null, origin: String = "list") {
    val c = Matte.colors
    Row(
        Modifier.fillMaxWidth().pressable({ SharedKeys.open("scene", scene.id, origin, scene); onClick() }, onLongClick, pressedScale = 0.98f),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SceneThumb(scene, Modifier.width(160.dp), sharedKey = SharedKeys.key("scene", scene.id, origin), corner = 12.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(scene.displayTitle, color = c.textStrong, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(2.dp))
            Text(performerLine(scene).ifEmpty { " " }, color = c.muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(listOfNotNull(scene.studio?.name, Fmt.date(scene.date).takeIf { it.isNotEmpty() }).joinToString(" · "), color = c.muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
