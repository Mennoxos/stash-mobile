package com.mennoxos.stash.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Swipe
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mennoxos.stash.StashApp
import com.mennoxos.stash.data.OrgQueue
import com.mennoxos.stash.ui.components.Fmt
import com.mennoxos.stash.ui.components.menuMorph
import com.mennoxos.stash.ui.components.pressable
import com.mennoxos.stash.ui.theme.Matte

/** Library entry to the organizer. Always the same height, so nothing below it jumps when counts arrive. */
@Composable
fun OrganizeBanner(onOpen: () -> Unit) {
    val c = Matte.colors
    var counts by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    // Counted again on every resume, so changes made in Stash's web UI show up without a restart.
    var tick by remember { mutableStateOf(0) }
    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_RESUME) { tick++ }
    LaunchedEffect(tick) {
        val e = StashApp.container.edit
        runCatching { e.sceneCount(OrgQueue.Unorganized) to e.imageCount(OrgQueue.Unorganized) }.getOrNull()?.let { counts = it }
    }
    Row(
        Modifier.fillMaxWidth().height(76.dp).pressable(onOpen, pressedScale = 0.97f)
            .menuMorph("organize", corner = 20.dp).clip(RoundedCornerShape(20.dp))
            .background(Brush.linearGradient(listOf(c.good.copy(alpha = 0.26f), c.surface, c.surface)))
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(42.dp).clip(CircleShape).background(c.good.copy(alpha = 0.22f)), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.Swipe, null, tint = c.good, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text("Organize", color = c.textStrong, style = MaterialTheme.typography.titleMedium)
            AnimatedContent(counts, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "orgCounts") { n ->
                Text(
                    when {
                        n == null -> "Swipe through files that need people, galleries and tags"
                        n.first + n.second == 0 -> "Everything is organized"
                        else -> "${Fmt.count(n.first)} scenes and ${Fmt.count(n.second)} images need a look"
                    },
                    color = c.muted, fontSize = 13.sp, maxLines = 1,
                )
            }
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = c.muted)
    }
}
