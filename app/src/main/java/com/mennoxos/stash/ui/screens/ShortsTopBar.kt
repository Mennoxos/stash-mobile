package com.mennoxos.stash.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.rounded.AllInclusive
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Leaderboard
import androidx.compose.material.icons.rounded.LocalOffer
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.StayCurrentPortrait
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Whatshot
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mennoxos.stash.StashApp
import com.mennoxos.stash.data.AppSettings
import com.mennoxos.stash.shorts.REDGIFS
import com.mennoxos.stash.shorts.csv
import com.mennoxos.stash.ui.components.ChipFlow
import com.mennoxos.stash.ui.components.EntityPicker
import com.mennoxos.stash.ui.components.MatteChip
import com.mennoxos.stash.ui.components.pressable
import com.mennoxos.stash.ui.theme.Matte
import com.mennoxos.stash.ui.theme.Motion

/** One feed in the picker. */
internal data class Feed(val key: String, val label: String, val hint: String, val icon: ImageVector)

internal val STASH_FEED_INFO = listOf(
    Feed("short", "Short clips", "Scenes up to a few minutes", Icons.Rounded.Timer),
    Feed("portrait", "Vertical", "Filmed upright, fills the screen", Icons.Rounded.StayCurrentPortrait),
    Feed("all", "Everything", "Your whole library", Icons.Rounded.AllInclusive),
    Feed("markers", "Markers", "Straight to the marked moments", Icons.Rounded.Bookmarks),
    Feed("unwatched", "Not seen", "Scenes you haven't played", Icons.Rounded.VisibilityOff),
    Feed("favorites", "Favourites", "With your favourite performers", Icons.Rounded.Favorite),
    Feed("tag", "Tags", "Only scenes with the tags you pick", Icons.Rounded.LocalOffer),
)

internal val REDGIFS_FEED_INFO = listOf(
    Feed("trending", "Trending", "What's hot right now", Icons.Rounded.Whatshot),
    Feed("latest", "New", "Fresh uploads", Icons.Rounded.NewReleases),
    Feed("top7", "Top week", "Best of the last 7 days", Icons.Rounded.EmojiEvents),
    Feed("top28", "Top month", "Best of the last 28 days", Icons.Rounded.Leaderboard),
    Feed("following", "Following", "Newest from creators you follow", Icons.Rounded.People),
    Feed("saved", "Saved", "Clips you hearted", Icons.Rounded.Favorite),
)

/** Picks a Stash feed (and remembers it, so leaving RedGifs comes back here). */
internal fun pickStash(key: String) = setSettings { it.copy(shortsSource = key, shortsLastStash = key) }
internal fun pickRedGifs(feed: String? = null) = setSettings { it.copy(shortsSource = REDGIFS, redgifsFeed = feed ?: it.redgifsFeed) }

/** What the feed pill says right now. */
internal fun currentFeedLabel(s: AppSettings): Pair<ImageVector, String> = if (s.shortsSource == REDGIFS) {
    when {
        s.redgifsFeed == "search" && s.redgifsQuery.isNotBlank() -> Icons.Filled.Search to "“${s.redgifsQuery}”"
        s.redgifsFeed == "creator" && s.redgifsCreator.isNotBlank() -> Icons.Rounded.Person to "@${s.redgifsCreator}"
        else -> REDGIFS_FEED_INFO.firstOrNull { it.key == s.redgifsFeed }?.let { it.icon to it.label } ?: (Icons.Rounded.Whatshot to "Trending")
    }
} else {
    STASH_FEED_INFO.firstOrNull { it.key == s.shortsSource }?.let { it.icon to it.label } ?: (Icons.Rounded.Timer to "Short clips")
}

/**
 * The Shorts header: a two-way Stash / RedGifs switch in the middle, and under it one pill that
 * names the current feed. Tapping the pill opens the feed picker, so nothing ever needs sideways
 * scrolling. RedGifs adds search, and a clear / follow button while a search or creator is open.
 */
@Composable
internal fun ShortsHeader(
    s: AppSettings,
    isTab: Boolean,
    onBack: () -> Unit,
    onPickFeed: () -> Unit,
    onSettings: () -> Unit,
    onSearch: () -> Unit,
) {
    val redgifs = s.shortsSource == REDGIFS
    Column(Modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().height(48.dp).padding(horizontal = 4.dp)) {
            if (!isTab) IconButton(onClick = onBack, modifier = Modifier.align(Alignment.CenterStart)) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Color.White) }
            Row(Modifier.align(Alignment.Center), verticalAlignment = Alignment.CenterVertically) {
                TopChip("Stash", !redgifs) { if (redgifs) pickStash(s.shortsLastStash) }
                Box(Modifier.size(4.dp).clip(CircleShape).background(Color(0x66FFFFFF)))
                TopChip("RedGifs", redgifs) { if (!redgifs) pickRedGifs() }
            }
            IconButton(onClick = onSettings, modifier = Modifier.align(Alignment.CenterEnd)) { Icon(Icons.Filled.Tune, "Shorts settings", tint = Color.White) }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            val (icon, label) = currentFeedLabel(s)
            FeedPill(icon, label, onPickFeed)
            val clearable = redgifs && (s.redgifsFeed == "search" || s.redgifsFeed == "creator")
            AnimatedVisibility(clearable, enter = scaleIn() + fadeIn(), exit = scaleOut() + fadeOut()) {
                GlassIcon(Icons.Filled.Close, "Back to trending") { setSettings { it.copy(redgifsFeed = "trending") } }
            }
            AnimatedVisibility(redgifs && s.redgifsFeed == "creator" && s.redgifsCreator.isNotBlank(), enter = scaleIn() + fadeIn(), exit = scaleOut() + fadeOut()) {
                val following = RedGifsLists.contains(s.redgifsFollowing, s.redgifsCreator)
                GlassPill(if (following) "Following" else "Follow", highlighted = !following) { toggleFollow(s.redgifsCreator) }
            }
            AnimatedVisibility(redgifs, enter = scaleIn() + fadeIn(), exit = scaleOut() + fadeOut()) {
                GlassIcon(Icons.Filled.Search, "Search RedGifs", onSearch)
            }
        }
    }
}

private val Glass = Color(0x47000000)

/** The pill naming the feed; its label rolls when the feed changes. */
@Composable
private fun FeedPill(icon: ImageVector, label: String, onClick: () -> Unit) {
    Row(
        Modifier.pressable(onClick, pressedScale = 0.94f).clip(RoundedCornerShape(50)).background(Glass)
            .padding(start = 12.dp, end = 8.dp, top = 7.dp, bottom = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AnimatedContent(
            icon to label,
            transitionSpec = {
                (slideInVertically(tween(Motion.MEDIUM, easing = Motion.emphasizedDecel)) { it / 2 } + fadeIn()) togetherWith
                    (slideOutVertically(tween(Motion.SHORT)) { -it / 2 } + fadeOut(tween(Motion.SHORT)))
            },
            label = "feedLabel",
        ) { (i, l) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(i, null, tint = Color.White, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(l, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 200.dp), style = TextStyle(shadow = OverlayShadow))
            }
        }
        Icon(Icons.Rounded.KeyboardArrowDown, "Change feed", tint = Color.White, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun GlassIcon(icon: ImageVector, label: String, onClick: () -> Unit) {
    Box(
        Modifier.padding(start = 8.dp).size(34.dp).pressable(onClick, pressedScale = 0.85f).clip(CircleShape).background(Glass),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, label, tint = Color.White, modifier = Modifier.size(18.dp)) }
}

@Composable
private fun GlassPill(label: String, highlighted: Boolean, onClick: () -> Unit) {
    val bg by animateColorAsState(if (highlighted) Matte.colors.like else Glass, label = "pillBg")
    Text(
        label, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp,
        modifier = Modifier.padding(start = 8.dp).pressable(onClick, pressedScale = 0.9f).clip(RoundedCornerShape(50)).background(bg)
            .padding(horizontal = 12.dp, vertical = 8.dp),
    )
}

/**
 * Feed picker: a Stash / RedGifs switch over a grid of feed cards with a line on what each shows.
 * Feed options (clip length, tags) and RedGifs search and follows sit right under the cards.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FeedPickerSheet(s: AppSettings, onDismiss: () -> Unit) {
    val c = Matte.colors
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var redgifs by remember { mutableStateOf(s.shortsSource == REDGIFS) }
    val reduce = Matte.look.reduceMotion
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = state, containerColor = c.surface) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 28.dp)) {
            Text("What to watch", style = MaterialTheme.typography.titleLarge, color = c.textStrong)
            Spacer(Modifier.height(12.dp))
            Segmented(listOf("Stash", "RedGifs"), if (redgifs) 1 else 0) { redgifs = it == 1 }
            Spacer(Modifier.height(14.dp))
            AnimatedContent(
                redgifs,
                transitionSpec = {
                    if (reduce) fadeIn() togetherWith fadeOut() else {
                        val d = if (targetState) 1 else -1
                        (slideInHorizontally(tween(Motion.MEDIUM, easing = Motion.emphasizedDecel)) { d * it / 4 } + fadeIn()) togetherWith
                            (slideOutHorizontally(tween(Motion.SHORT)) { -d * it / 4 } + fadeOut(tween(Motion.SHORT)))
                    }
                },
                label = "pickerSource",
            ) { rg ->
                Column {
                    if (rg) RedGifsPicker(s, onDismiss) else StashPicker(s, onDismiss)
                }
            }
        }
    }
}

@Composable
private fun StashPicker(s: AppSettings, onDismiss: () -> Unit) {
    val c = Matte.colors
    val current = if (s.shortsSource == REDGIFS) null else s.shortsSource
    FeedGrid(STASH_FEED_INFO, current, counts = emptyMap()) { key ->
        pickStash(key)
        if (key != "tag" || s.shortsTagIds.isNotBlank()) onDismiss()
    }
    if (current == "short") {
        Spacer(Modifier.height(14.dp))
        Text("Clips up to ${s.shortsMaxMinutes} min", color = c.muted)
        Slider(s.shortsMaxMinutes.toFloat(), { v -> setSettings { it.copy(shortsMaxMinutes = v.toInt()) } }, valueRange = 1f..20f, steps = 18)
    }
    if (current == "tag") {
        Spacer(Modifier.height(14.dp))
        Text("Scenes with all of these tags", color = c.muted)
        EntityPicker(s.shortsTagIds.split(',').filter { it.isNotBlank() }, { ids -> setSettings { it.copy(shortsTagIds = ids.joinToString(",")) } }) { q ->
            StashApp.container.repo.tagsByName(q).map { it.id to it.name }
        }
    }
}

@Composable
private fun RedGifsPicker(s: AppSettings, onDismiss: () -> Unit) {
    val c = Matte.colors
    var text by remember { mutableStateOf(if (s.redgifsFeed == "search") s.redgifsQuery else "") }
    fun submit() {
        val t = text.trim()
        when {
            t.startsWith("@") && t.length > 1 -> { pickRedGifs(); openCreator(t.drop(1)) }
            t.isNotEmpty() -> setSettings { it.copy(shortsSource = REDGIFS, redgifsFeed = "search", redgifsQuery = t) }
            else -> return
        }
        onDismiss()
    }
    OutlinedTextField(
        value = text, onValueChange = { text = it }, singleLine = true,
        placeholder = { Text("Search tags or words, or @creator") },
        leadingIcon = { Icon(Icons.Filled.Search, null) },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { submit() }),
        shape = RoundedCornerShape(50),
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(Modifier.height(12.dp))
    val current = if (s.shortsSource == REDGIFS) s.redgifsFeed else null
    val counts = mapOf("following" to csv(s.redgifsFollowing).size, "saved" to csv(s.redgifsSaved).size)
    FeedGrid(REDGIFS_FEED_INFO, current, counts) { key -> pickRedGifs(key); onDismiss() }
    val following = csv(s.redgifsFollowing)
    if (following.isNotEmpty()) {
        Spacer(Modifier.height(14.dp))
        Text("Creators you follow", color = c.muted)
        Spacer(Modifier.height(6.dp))
        ChipFlow { following.forEach { u -> MatteChip("@$u", selected = current == "creator" && s.redgifsCreator.equals(u, true), onClick = { pickRedGifs(); openCreator(u); onDismiss() }) } }
    }
}

/** Two cards per row; the current feed is filled with the accent. */
@Composable
private fun FeedGrid(feeds: List<Feed>, current: String?, counts: Map<String, Int>, onPick: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        feeds.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { f -> FeedCard(f, f.key == current, counts[f.key] ?: 0, Modifier.weight(1f)) { onPick(f.key) } }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun FeedCard(f: Feed, on: Boolean, count: Int, modifier: Modifier, onClick: () -> Unit) {
    val c = Matte.colors
    val bg by animateColorAsState(if (on) c.accent else c.surface2, label = "feedBg")
    val fg by animateColorAsState(if (on) c.onAccent else c.textStrong, label = "feedFg")
    Column(modifier.pressable(onClick, pressedScale = 0.95f).clip(RoundedCornerShape(18.dp)).background(bg).padding(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(f.icon, null, tint = if (on) c.onAccent else c.accent, modifier = Modifier.size(22.dp))
            Spacer(Modifier.weight(1f))
            if (count > 0) Text(count.toString(), color = fg.copy(alpha = 0.8f), fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(10.dp))
        Text(f.label, color = fg, fontWeight = FontWeight.Bold, fontSize = 15.sp)
        Text(f.hint, color = fg.copy(alpha = 0.7f), fontSize = 12.sp, minLines = 2, maxLines = 2, lineHeight = 15.sp)
    }
}
