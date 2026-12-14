package com.mennoxos.stash.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Swipe
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mennoxos.stash.StashApp
import com.mennoxos.stash.data.Scope
import com.mennoxos.stash.data.SocialFeed
import com.mennoxos.stash.data.SocialMedia
import com.mennoxos.stash.data.SocialPost
import com.mennoxos.stash.data.SocialRepository
import com.mennoxos.stash.ui.components.Avatar
import com.mennoxos.stash.ui.components.EmptyBox
import com.mennoxos.stash.ui.components.ErrorBox
import com.mennoxos.stash.ui.components.Fmt
import com.mennoxos.stash.ui.components.LoadingBox
import com.mennoxos.stash.ui.components.MatteScaffold
import com.mennoxos.stash.ui.components.StashImage
import com.mennoxos.stash.ui.nav.Nav
import com.mennoxos.stash.ui.theme.Matte
import kotlinx.coroutines.launch

/**
 * The Stash Social feed from your server save: stories, posts with scenes and images, likes and
 * comments as you. Posting, DMs and edit mode stay in the browser plugin.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SocialScreen(nav: Nav, isTab: Boolean) {
    val c = Matte.colors
    val social = StashApp.container.social
    val scope = rememberCoroutineScope()
    var feed by remember { mutableStateOf<SocialFeed?>(null) }
    var loaded by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var refreshing by remember { mutableStateOf(false) }
    var reload by remember { mutableIntStateOf(0) }
    var commentsFor by remember { mutableStateOf<String?>(null) }
    var story by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(reload) {
        runCatching { social.load() }.onSuccess { feed = it; error = null }.onFailure { error = it.message }
        loaded = true; refreshing = false
    }
    fun apply(block: suspend () -> SocialFeed?) {
        scope.launch { runCatching { block() }.onSuccess { if (it != null) feed = it }.onFailure { error = it.message } }
    }

    MatteScaffold(
        title = feed?.let { "Social" + if (it.slotName.isNotBlank() && it.slotName != "Main save") " · ${it.slotName}" else "" } ?: "Social",
        onBack = if (isTab) null else ({ nav.back() }),
        actions = { IconButton(onClick = { nav.shorts(Scope()) .also { scope.launch { StashApp.container.prefs.update { it.copy(shortsSource = "social") } } } }) { Icon(Icons.Outlined.Swipe, "Reels") } },
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) {
            val f = feed
            when {
                !loaded -> LoadingBox()
                f == null && error != null -> ErrorBox(error!!, { reload++ })
                f == null -> EmptyBox("No Stash Social save on the server yet. Open Social in the browser once (the plugin mirrors its save to your server), then pull to refresh here.", Icons.Outlined.Forum)
                else -> PullToRefreshBox(refreshing, { refreshing = true; reload++ }) {
                    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
                        val storyAuthors = f.stories.map { it.author }.distinct()
                        if (storyAuthors.isNotEmpty()) {
                            item {
                                LazyRow(contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    items(storyAuthors) { a ->
                                        val acc = f.account(a)
                                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(72.dp).clickable { story = a }) {
                                            Avatar(acc.avatar, 64.dp, ring = c.accent)
                                            Text(acc.handle, color = c.text, fontSize = 11.sp, maxLines = 1)
                                        }
                                    }
                                }
                            }
                        }
                        if (f.posts.isEmpty()) item { EmptyBox("No posts yet.", modifier = Modifier.fillMaxWidth().padding(48.dp)) }
                        items(f.posts, key = { it.id }) { p ->
                            PostCard(p, f, nav,
                                onLike = { apply { social.toggleLike(p.id) }; feed = f.copy(posts = f.posts.map { if (it.id == p.id) it.copy(likes = if (SocialRepository.ME in it.likes) it.likes - SocialRepository.ME else it.likes + (SocialRepository.ME to SocialRepository.HEART)) else it }) },
                                onComments = { commentsFor = p.id })
                        }
                    }
                }
            }
        }
    }
    val f = feed
    commentsFor?.let { pid ->
        val post = f?.posts?.firstOrNull { it.id == pid }
        if (post != null) CommentsSheet(post, f, onSend = { t -> apply { social.comment(pid, t) } }) { commentsFor = null }
    }
    story?.let { a -> if (f != null) StorySheet(f, a, nav) { story = null } }
}

@Composable
private fun PostCard(p: SocialPost, f: SocialFeed, nav: Nav, onLike: () -> Unit, onComments: () -> Unit) {
    val c = Matte.colors
    val author = f.account(p.author)
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Row(Modifier.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.clickable { if (p.author != SocialRepository.ME && !p.author.startsWith("c")) nav.performer(p.author) }) { Avatar(author.avatar, 36.dp) }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(author.name, color = c.textStrong, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    if (author.verified) Icon(Icons.Filled.Verified, null, tint = c.accent, modifier = Modifier.padding(start = 4.dp).size(14.dp))
                }
                Text(listOfNotNull("@${author.handle}", Fmt.ago(p.ts), p.place.ifBlank { null }).joinToString(" · "), color = c.muted, fontSize = 11.sp)
            }
        }
        if (p.media.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            val pager = rememberPagerState { p.media.size }
            Box {
                HorizontalPager(pager, Modifier.fillMaxWidth().aspectRatio(if (p.media.first().isVideo) 16f / 9f else 1f)) { i ->
                    MediaView(p.media[i], nav)
                }
                if (p.media.size > 1) {
                    Text("${pager.currentPage + 1}/${p.media.size}", color = Color.White, fontSize = 11.sp,
                        modifier = Modifier.align(Alignment.TopEnd).padding(8.dp).clip(RoundedCornerShape(50)).background(Color(0x99000000)).padding(horizontal = 8.dp, vertical = 2.dp))
                }
            }
        }
        Row(Modifier.padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            val liked = SocialRepository.ME in p.likes
            IconButton(onClick = onLike) { Icon(if (liked) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder, "Like", tint = if (liked) c.like else c.text) }
            Text(p.likes.size.toString(), color = c.text, fontSize = 13.sp)
            IconButton(onClick = onComments) { Icon(Icons.Outlined.ChatBubbleOutline, "Comments", tint = c.text) }
            Text(p.comments.size.toString(), color = c.text, fontSize = 13.sp)
            Spacer(Modifier.weight(1f))
            p.views?.let { Text("${Fmt.count(it.toInt())} views", color = c.muted, fontSize = 11.sp, modifier = Modifier.padding(end = 12.dp)) }
        }
        if (p.caption.isNotBlank() || p.mood.isNotBlank()) {
            Text(caption(author.handle, p.caption + if (p.mood.isNotBlank()) "  — feeling ${p.mood}" else "", c.textStrong, c.accent), color = c.text, fontSize = 14.sp,
                modifier = Modifier.padding(horizontal = 12.dp))
        }
        if (p.comments.isNotEmpty()) {
            Text("View all ${p.comments.size} comments", color = c.muted, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp).clickable(onClick = onComments))
        }
    }
}

private fun caption(handle: String, text: String, strong: Color, accent: Color) = buildAnnotatedString {
    withStyle(SpanStyle(color = strong, fontWeight = FontWeight.SemiBold)) { append(handle) }
    append("  ")
    Regex("([#@][\\w.]+)|([^#@]+|[#@])").findAll(text).forEach { m ->
        if (m.groupValues[1].isNotEmpty()) withStyle(SpanStyle(color = accent)) { append(m.value) } else append(m.value)
    }
}

@Composable
private fun MediaView(m: SocialMedia, nav: Nav) {
    Box(Modifier.fillMaxSize().background(Color.Black).clickable(enabled = m.kind == "scene") { nav.scene(m.id) }) {
        StashImage(m.thumb, Modifier.fillMaxSize())
        if (m.isVideo) Icon(Icons.Filled.PlayArrow, "Play", tint = Color.White, modifier = Modifier.align(Alignment.Center).size(56.dp).clip(CircleShape).background(Color(0x66000000)).padding(8.dp))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CommentsSheet(p: SocialPost, f: SocialFeed, onSend: (String) -> Unit, onDismiss: () -> Unit) {
    val c = Matte.colors
    var text by remember { mutableStateOf("") }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = c.surface) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().imePadding()) {
            Text("Comments", style = MaterialTheme.typography.titleMedium, color = c.textStrong, modifier = Modifier.padding(horizontal = 16.dp))
            LazyColumn(Modifier.fillMaxWidth().height(360.dp), contentPadding = PaddingValues(12.dp)) {
                items(p.comments, key = { it.id }) { cm ->
                    val a = f.account(cm.author)
                    Row(Modifier.padding(vertical = 6.dp, horizontal = if (cm.replyTo != null) 24.dp else 0.dp)) {
                        Avatar(a.avatar, 30.dp)
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text("${a.handle} · ${Fmt.ago(cm.ts)}", color = c.muted, fontSize = 11.sp)
                            Text(cm.text, color = c.text, fontSize = 14.sp)
                        }
                    }
                }
            }
            Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(text, { text = it }, placeholder = { Text("Add a comment…") }, modifier = Modifier.weight(1f), singleLine = true)
                IconButton(onClick = { if (text.isNotBlank()) { onSend(text.trim()); text = "" } }) { Icon(Icons.AutoMirrored.Filled.Send, "Send", tint = c.accent) }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StorySheet(f: SocialFeed, author: String, nav: Nav, onDismiss: () -> Unit) {
    val list = f.stories.filter { it.author == author }
    val acc = f.account(author)
    val pager = rememberPagerState { list.size }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = Color.Black, dragHandle = null) {
        Box(Modifier.fillMaxWidth().aspectRatio(9f / 14f)) {
            HorizontalPager(pager, Modifier.fillMaxSize()) { i ->
                val s = list[i]
                Box(Modifier.fillMaxSize().background(Color(android.graphics.Color.parseColor(s.bg?.takeIf { it.startsWith("#") } ?: "#202125")))) {
                    s.media?.let { MediaView(it, nav) }
                    if (s.text.isNotBlank()) Text(s.text, color = Color.White, fontSize = 22.sp, modifier = Modifier.align(Alignment.Center).padding(24.dp).widthIn(max = 480.dp))
                }
            }
            Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Avatar(acc.avatar, 32.dp)
                Spacer(Modifier.width(8.dp))
                Text(acc.handle, color = Color.White, fontWeight = FontWeight.SemiBold)
                Text("  " + (list.getOrNull(pager.currentPage)?.let { Fmt.ago(it.ts) } ?: ""), color = Color(0xAAFFFFFF), fontSize = 12.sp)
            }
        }
    }
}
