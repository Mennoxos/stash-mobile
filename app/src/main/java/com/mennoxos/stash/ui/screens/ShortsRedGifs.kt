package com.mennoxos.stash.ui.screens

import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mennoxos.stash.StashApp
import com.mennoxos.stash.data.AppSettings
import com.mennoxos.stash.player.StashPlayer
import com.mennoxos.stash.shorts.REDGIFS_FEEDS
import com.mennoxos.stash.shorts.RedGifsShort
import com.mennoxos.stash.shorts.csv
import com.mennoxos.stash.ui.components.ChipFlow
import com.mennoxos.stash.ui.components.Fmt
import com.mennoxos.stash.ui.components.MatteChip
import com.mennoxos.stash.ui.components.Toggle
import com.mennoxos.stash.ui.theme.Matte

/** Pure functions for the lists kept in settings, so they're easy to test. */
object RedGifsLists {
    fun toggle(list: String, value: String, front: Boolean = true): String {
        val items = csv(list)
        val has = items.any { it.equals(value, ignoreCase = true) }
        val next = if (has) items.filterNot { it.equals(value, ignoreCase = true) } else if (front) listOf(value) + items else items + value
        return next.joinToString(",")
    }

    fun contains(list: String, value: String) = csv(list).any { it.equals(value, ignoreCase = true) }
}

private fun openCreator(user: String) = setSettings { it.copy(redgifsFeed = "creator", redgifsCreator = user) }
private fun openTag(tag: String) = setSettings { it.copy(redgifsFeed = "search", redgifsQuery = tag) }
private fun toggleFollow(user: String) = setSettings { it.copy(redgifsFollowing = RedGifsLists.toggle(it.redgifsFollowing, user, front = false)) }
private fun setSaved(id: String, on: Boolean) = setSettings {
    if (RedGifsLists.contains(it.redgifsSaved, id) == on) it else it.copy(redgifsSaved = RedGifsLists.toggle(it.redgifsSaved, id))
}

@Composable
internal fun RedGifsShortPage(
    item: RedGifsShort,
    player: StashPlayer,
    active: Boolean,
    settings: AppSettings,
    onMute: () -> Unit,
    onDownload: () -> Unit,
    onEnded: () -> Unit,
) {
    val c = Matte.colors
    val g = item.gif
    val context = LocalContext.current
    val downloaded by StashApp.container.downloads.downloaded.collectAsStateWithLifecycle()
    val saved = RedGifsLists.contains(settings.redgifsSaved, g.id)
    val user = g.userName?.takeIf { it.isNotBlank() }
    val following = user != null && RedGifsLists.contains(settings.redgifsFollowing, user)
    val muted = settings.shortsMuted

    ShortFrame(item, player, active, onDoubleTap = { setSaved(g.id, true) }, onEnded = onEnded) {
        Column(Modifier.align(Alignment.BottomEnd).padding(end = 8.dp, bottom = 28.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
            if (user != null) CreatorBubble(user, following, onOpen = { openCreator(user) }, onFollow = { toggleFollow(user) })
            RailButton(if (saved) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder, if (saved) "Saved" else "Save", if (saved) c.like else Color.White) { setSaved(g.id, !saved) }
            val done = item.key in downloaded
            RailButton(if (done) Icons.Filled.DownloadDone else Icons.Outlined.Download, if (done) "Got it" else "Download", Color.White, onDownload)
            if (g.hasAudio) {
                RailButton(if (muted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp, if (muted) "Muted" else "Sound", Color.White, onMute)
            }
            RailButton(Icons.Outlined.Share, "Share", Color.White) {
                val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, g.webUrl)
                context.startActivity(Intent.createChooser(send, null))
            }
        }
        Column(Modifier.align(Alignment.BottomStart).padding(start = 14.dp, end = 80.dp, bottom = 22.dp).widthIn(max = 520.dp)) {
            if (user != null) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.pointerInput(user) { detectTapGestures { openCreator(user) } }) {
                    Text("@$user", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    if (g.verified) Icon(Icons.Filled.Verified, "Verified", tint = Color(0xFF6FB6FF), modifier = Modifier.padding(start = 4.dp).size(15.dp))
                }
            }
            val stats = listOfNotNull(
                "♥ " + Fmt.count(g.likes),
                g.views?.let { Fmt.count(it.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()) + " views" },
                g.duration.takeIf { it > 0 }?.let { Fmt.duration(it) },
                if (!g.hasAudio) "no sound" else null,
            ).joinToString("  ·  ")
            Text(stats, color = Color(0xDDFFFFFF), fontSize = 12.sp, maxLines = 1)
            if (g.tags.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    g.tags.take(12).forEach { t ->
                        Text("#" + t.replace(" ", ""), color = Color.White, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.clip(RoundedCornerShape(50)).background(Color(0x33FFFFFF))
                                .pointerInput(t) { detectTapGestures { openTag(t) } }.padding(horizontal = 9.dp, vertical = 4.dp))
                    }
                }
            }
        }
    }
}

/** The creator's initial in a ring, with a follow badge that flips to a tick. */
@Composable
private fun CreatorBubble(user: String, following: Boolean, onOpen: () -> Unit, onFollow: () -> Unit) {
    val c = Matte.colors
    Box(Modifier.size(52.dp)) {
        Box(
            Modifier.size(46.dp).align(Alignment.TopCenter).clip(CircleShape).background(hueFor(user)).border(2.dp, Color.White, CircleShape)
                .pointerInput(user) { detectTapGestures { onOpen() } },
            contentAlignment = Alignment.Center,
        ) { Text(user.take(1).uppercase(), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp) }
        Box(
            Modifier.size(20.dp).align(Alignment.BottomCenter).offset(y = 2.dp).clip(CircleShape).background(if (following) Color.White else c.like)
                .pointerInput(user, following) { detectTapGestures { onFollow() } },
            contentAlignment = Alignment.Center,
        ) {
            AnimatedVisibility(following, enter = scaleIn() + fadeIn(), exit = scaleOut() + fadeOut()) {
                Icon(Icons.Filled.Check, "Following", tint = c.like, modifier = Modifier.size(14.dp))
            }
            AnimatedVisibility(!following, enter = scaleIn() + fadeIn(), exit = scaleOut() + fadeOut()) {
                Icon(Icons.Filled.Add, "Follow", tint = Color.White, modifier = Modifier.size(14.dp))
            }
        }
    }
}

private fun hueFor(s: String): Color {
    val h = (s.lowercase().hashCode() and 0x7fffffff) % 360
    return Color.hsl(h.toFloat(), 0.45f, 0.42f)
}

/** Second row under the source chips: RedGifs feeds, the active search or creator, and search. */
@Composable
internal fun RedGifsFeedBar(s: AppSettings, onSearch: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()).padding(PaddingValues(horizontal = 8.dp)), horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
            when {
                s.redgifsFeed == "search" && s.redgifsQuery.isNotBlank() -> ActivePill("“${s.redgifsQuery}”") { setSettings { it.copy(redgifsFeed = "trending") } }
                s.redgifsFeed == "creator" && s.redgifsCreator.isNotBlank() -> {
                    ActivePill("@${s.redgifsCreator}") { setSettings { it.copy(redgifsFeed = "trending") } }
                    val following = RedGifsLists.contains(s.redgifsFollowing, s.redgifsCreator)
                    TopChip(if (following) "Following" else "+ Follow", following) { toggleFollow(s.redgifsCreator) }
                }
            }
            REDGIFS_FEEDS.forEach { (k, l) ->
                val count = when (k) { "following" -> csv(s.redgifsFollowing).size; "saved" -> csv(s.redgifsSaved).size; else -> 0 }
                TopChip(if (count > 0) "$l $count" else l, s.redgifsFeed == k) { setSettings { it.copy(redgifsFeed = k) } }
            }
        }
        IconButton(onClick = onSearch) { Icon(Icons.Filled.Search, "Search RedGifs", tint = Color.White) }
    }
}

@Composable
private fun ActivePill(label: String, onClear: () -> Unit) {
    Row(
        Modifier.padding(end = 4.dp).clip(RoundedCornerShape(50)).background(Color(0x40FFFFFF)).pointerInput(label) { detectTapGestures { onClear() } }
            .padding(start = 12.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = Color.White, fontWeight = FontWeight.Bold, maxLines = 1)
        Spacer(Modifier.width(4.dp))
        Icon(Icons.Filled.Close, "Clear", tint = Color.White, modifier = Modifier.size(16.dp))
    }
}

@Composable
internal fun RedGifsSearchDialog(initial: String, onDismiss: () -> Unit, onSearch: (String) -> Unit) {
    var text by remember { mutableStateOf(initial) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Search RedGifs") },
        text = {
            OutlinedTextField(
                value = text, onValueChange = { text = it }, singleLine = true,
                placeholder = { Text("Tags or words, or @creator") },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { submit(text, onSearch) }),
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
            )
        },
        confirmButton = { TextButton(onClick = { submit(text, onSearch) }) { Text("Search") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** "@name" opens that creator; anything else is a search. */
private fun submit(text: String, onSearch: (String) -> Unit) {
    val t = text.trim()
    if (t.startsWith("@") && t.length > 1) openCreator(t.drop(1)) else onSearch(t)
}

@Composable
internal fun RedGifsSettings(s: AppSettings) {
    val c = Matte.colors
    Spacer(Modifier.height(10.dp))
    Text("RedGifs feed", color = c.muted)
    Spacer(Modifier.height(6.dp))
    ChipFlow { REDGIFS_FEEDS.forEach { (k, l) -> MatteChip(l, selected = s.redgifsFeed == k, onClick = { setSettings { it.copy(redgifsFeed = k) } }) } }
    Toggle("Stream in HD", s.redgifsHd, "Off saves data; downloads are always HD") { v -> setSettings { it.copy(redgifsHd = v) } }
    val following = csv(s.redgifsFollowing)
    if (following.isNotEmpty()) {
        Spacer(Modifier.height(6.dp))
        Text("Following (tap to unfollow)", color = c.muted)
        Spacer(Modifier.height(6.dp))
        ChipFlow { following.forEach { u -> MatteChip("@$u", onClick = { toggleFollow(u) }) } }
    }
}
