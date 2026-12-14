package com.mennoxos.stash.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mennoxos.stash.data.ListQuery
import com.mennoxos.stash.data.Sorts
import com.mennoxos.stash.ui.components.FilterKind
import com.mennoxos.stash.ui.components.FilterSheet
import com.mennoxos.stash.ui.components.GalleryTile
import com.mennoxos.stash.ui.components.ImageTile
import com.mennoxos.stash.ui.components.ListToolbar
import com.mennoxos.stash.ui.components.MatteScaffold
import com.mennoxos.stash.ui.components.PagedGrid
import com.mennoxos.stash.ui.components.pressable
import com.mennoxos.stash.ui.components.rememberHaptics
import com.mennoxos.stash.ui.nav.Nav
import com.mennoxos.stash.ui.theme.Matte
import com.mennoxos.stash.ui.theme.Motion

/** The Gallery tab: galleries and loose images behind one switch, each with its own sort and filters. */
@Composable
fun GalleryTabScreen(nav: Nav) {
    var images by rememberSaveable { mutableStateOf(false) }
    val galleries = rememberGalleries("tab:galleries", ListQuery(sort = "created_at"))
    val imgs = rememberImages("tab:images", ListQuery(sort = "created_at"))
    var filter by remember { mutableStateOf(false) }
    val reduce = Matte.look.reduceMotion

    MatteScaffold("Gallery") { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            Segmented(listOf("Galleries", "Images"), if (images) 1 else 0, Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) { images = it == 1 }
            AnimatedContent(
                images,
                transitionSpec = {
                    if (reduce) fadeIn() togetherWith fadeOut()
                    else {
                        val dir = if (targetState) 1 else -1
                        (slideInHorizontally(tween(Motion.MEDIUM, easing = Motion.emphasizedDecel)) { dir * it / 5 } + fadeIn(tween(Motion.MEDIUM))) togetherWith
                            (slideOutHorizontally(tween(Motion.MEDIUM, easing = Motion.emphasizedAccel)) { -dir * it / 5 } + fadeOut(tween(Motion.SHORT)))
                    }
                },
                label = "galleryMode",
            ) { showImages ->
                Column(Modifier.fillMaxSize()) {
                    if (showImages) {
                        val q by imgs.query.collectAsStateWithLifecycle()
                        val st by imgs.state.collectAsStateWithLifecycle()
                        ListToolbar(q, Sorts.images, imgs::setQuery, total = st.count.takeIf { st.loadedPages > 0 }, onFilter = { filter = true })
                        PagedGrid(imgs, 110.dp, key = { it.id }, reselectRoute = "gallery_tab", emptyText = "No images") { img ->
                            ImageTile(img, { openViewer(nav, st.items, img) })
                        }
                    } else {
                        val q by galleries.query.collectAsStateWithLifecycle()
                        val st by galleries.state.collectAsStateWithLifecycle()
                        ListToolbar(q, Sorts.galleries, galleries::setQuery, total = st.count.takeIf { st.loadedPages > 0 }, onFilter = { filter = true })
                        PagedGrid(galleries, 150.dp, key = { it.id }, reselectRoute = "gallery_tab", emptyText = "No galleries") { g ->
                            GalleryTile(g, { nav.gallery(g.id) })
                        }
                    }
                }
            }
        }
    }
    if (filter) {
        if (images) {
            val q by imgs.query.collectAsStateWithLifecycle()
            FilterSheet(FilterKind.Images, q, imgs::setQuery) { filter = false }
        } else {
            val q by galleries.query.collectAsStateWithLifecycle()
            FilterSheet(FilterKind.Galleries, q, galleries::setQuery) { filter = false }
        }
    }
}

/** Pill-shaped segmented switch; the highlight springs across to the picked option. */
@Composable
fun Segmented(options: List<String>, selected: Int, modifier: Modifier = Modifier, onSelect: (Int) -> Unit) {
    val c = Matte.colors
    val haptic = rememberHaptics()
    BoxWithConstraints(modifier.fillMaxWidth().height(40.dp).clip(RoundedCornerShape(50)).background(c.surface2).padding(3.dp)) {
        val w = maxWidth / options.size
        val x by animateDpAsState(w * selected, Motion.bouncy(), label = "segX")
        Box(Modifier.offset(x = x).width(w).fillMaxHeight().clip(RoundedCornerShape(50)).background(c.accent))
        Row(Modifier.fillMaxSize()) {
            options.forEachIndexed { i, label ->
                val on = i == selected
                Box(
                    Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(50))
                        .pressable({ if (!on) { haptic(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove); onSelect(i) } }, pressedScale = 0.95f),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(label, color = if (on) c.onAccent else c.text, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium)
                }
            }
        }
    }
}
