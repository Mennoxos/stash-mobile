package com.mennoxos.stash.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mennoxos.stash.ui.theme.Matte
import com.mennoxos.stash.ui.theme.Motion

@Composable
fun LoadingBox(modifier: Modifier = Modifier.fillMaxSize()) {
    Box(modifier, contentAlignment = Alignment.Center) {
        CircularProgressIndicator(color = Matte.colors.accent, strokeWidth = 3.dp, modifier = Modifier.size(30.dp))
    }
}

@Composable
fun ErrorBox(message: String, onRetry: (() -> Unit)? = null, modifier: Modifier = Modifier.fillMaxSize()) {
    val c = Matte.colors
    Column(modifier.padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Box(Modifier.size(64.dp).clip(CircleShape).background(c.surface2), contentAlignment = Alignment.Center) {
            Icon(Icons.Outlined.CloudOff, null, tint = c.muted, modifier = Modifier.size(30.dp))
        }
        Spacer(Modifier.height(14.dp))
        Text("Something went wrong", color = c.textStrong, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(4.dp))
        Text(message, color = c.muted, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium)
        if (onRetry != null) {
            Spacer(Modifier.height(16.dp))
            FilledTonalButton(onClick = onRetry) {
                Icon(Icons.Rounded.Refresh, null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Try again")
            }
        }
    }
}

@Composable
fun EmptyBox(message: String, icon: ImageVector = Icons.Outlined.Inbox, modifier: Modifier = Modifier.fillMaxSize()) {
    val c = Matte.colors
    Column(modifier.padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Box(Modifier.size(72.dp).clip(CircleShape).background(c.accent.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = c.accent, modifier = Modifier.size(32.dp))
        }
        Spacer(Modifier.height(14.dp))
        Text(message, color = c.muted, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
fun SectionHeader(title: String, modifier: Modifier = Modifier, action: String? = null, onAction: (() -> Unit)? = null) {
    val c = Matte.colors
    Row(
        modifier.fillMaxWidth()
            .then(if (onAction != null) Modifier.clickable(onClick = onAction) else Modifier)
            .padding(start = 16.dp, end = 8.dp, top = 18.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = MaterialTheme.typography.titleLarge, color = c.textStrong, modifier = Modifier.weight(1f))
        if (onAction != null) {
            if (action != null && action != "All") Text(action, color = c.muted, style = MaterialTheme.typography.labelLarge)
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, action ?: "More", tint = c.muted, modifier = Modifier.size(24.dp))
        }
    }
}

/** Card surface: soft, borderless, rounded, with a springy press. */
@Composable
fun MatteCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    color: Color = Matte.colors.surface,
    content: @Composable () -> Unit,
) {
    val look = Matte.look
    val shape = RoundedCornerShape(look.radius)
    Box(
        modifier
            .pressable(onClick, onLongClick)
            .clip(shape)
            .background(color),
    ) { content() }
}

/** Small pill over thumbnails: "1080p", "12:34", "★ 4". */
@Composable
fun Badge(text: String, modifier: Modifier = Modifier, icon: ImageVector? = null, iconTint: Color = Color.Unspecified, bg: Color = Color(0xB3000000)) {
    Row(
        modifier.clip(RoundedCornerShape(6.dp)).background(bg).padding(horizontal = 6.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, null, tint = if (iconTint == Color.Unspecified) Color.White else iconTint, modifier = Modifier.size(11.dp))
            Spacer(Modifier.width(3.dp))
        }
        Text(text, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

/** Five stars, tap to set, tap the same star again to clear. Values are Stash's rating100. Stars pop when set. */
@Composable
fun RatingStars(rating100: Int?, onRate: ((Int?) -> Unit)?, size: Dp = 24.dp, modifier: Modifier = Modifier) {
    val c = Matte.colors
    val haptic = rememberHaptics()
    val stars = ((rating100 ?: 0) + 10) / 20
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        for (i in 1..5) {
            val on = i <= stars
            val pop = remember { Animatable(1f) }
            LaunchedEffect(on) { if (on) { pop.snapTo(0.6f); pop.animateTo(1f, Motion.bouncy()) } }
            val tint by animateColorAsState(if (on) c.star else c.muted.copy(alpha = 0.6f), label = "star")
            Icon(
                if (on) Icons.Filled.Star else Icons.Outlined.StarOutline, contentDescription = "$i stars",
                tint = tint,
                modifier = Modifier.size(size + 8.dp).clip(CircleShape)
                    .then(if (onRate != null) Modifier.clickable { haptic(HapticFeedbackType.TextHandleMove); onRate(if (stars == i) null else i * 20) } else Modifier)
                    .padding(4.dp)
                    .graphicsLayer { scaleX = pop.value; scaleY = pop.value },
            )
        }
    }
}

@Composable
fun MatteChip(text: String, modifier: Modifier = Modifier, selected: Boolean = false, leading: (@Composable () -> Unit)? = null, onClick: (() -> Unit)? = null) {
    val c = Matte.colors
    val bg by animateColorAsState(if (selected) c.accent else c.surface2, label = "chipBg")
    val fg by animateColorAsState(if (selected) c.onAccent else c.text, label = "chipFg")
    Row(
        modifier
            .pressable(onClick, pressedScale = 0.94f)
            .clip(RoundedCornerShape(50))
            .background(bg)
            .padding(start = if (leading != null) 6.dp else 14.dp, end = 14.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leading != null) { leading(); Spacer(Modifier.width(6.dp)) }
        Text(text, color = fg, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChipFlow(content: @Composable () -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { content() }
}

@Composable
fun ChipScroller(modifier: Modifier = Modifier, contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp), content: @Composable () -> Unit) {
    Row(
        modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(contentPadding),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) { content() }
}

/** A big number with a label. */
@Composable
fun StatTile(value: String, label: String, modifier: Modifier = Modifier, icon: ImageVector? = null, onClick: (() -> Unit)? = null) {
    val c = Matte.colors
    MatteCard(modifier, onClick = onClick) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            if (icon != null) {
                Icon(icon, null, tint = c.accent, modifier = Modifier.size(20.dp))
                Spacer(Modifier.height(8.dp))
            }
            Text(value, color = c.textStrong, fontSize = 22.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            Text(label, color = c.muted, style = MaterialTheme.typography.labelMedium, maxLines = 1)
        }
    }
}

@Composable
fun MetaIcon(icon: ImageVector, text: String, color: Color = Matte.colors.muted) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = color, modifier = Modifier.size(13.dp))
        Spacer(Modifier.width(4.dp))
        Text(text, color = color, fontSize = 12.sp)
    }
}

@Composable
fun KeyValue(label: String, value: String) {
    val c = Matte.colors
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Text(label, color = c.muted, modifier = Modifier.width(120.dp), style = MaterialTheme.typography.bodyMedium)
        Text(value, color = c.text, style = MaterialTheme.typography.bodyMedium)
    }
}

/** Round icon button with a caption under it, used in action rows. */
@Composable
fun ActionButton(icon: ImageVector, label: String, modifier: Modifier = Modifier, tint: Color = Matte.colors.text, active: Boolean = false, onClick: () -> Unit) {
    val c = Matte.colors
    val bg by animateColorAsState(if (active) tint.copy(alpha = 0.18f) else c.surface2, label = "actBg")
    val pop = remember { Animatable(1f) }
    LaunchedEffect(active) { if (active) { pop.snapTo(0.7f); pop.animateTo(1f, Motion.bouncy()) } }
    Column(modifier.pressable(onClick, pressedScale = 0.9f), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(48.dp).clip(CircleShape).background(bg), contentAlignment = Alignment.Center) {
            Icon(icon, label, tint = if (active) tint else c.text, modifier = Modifier.size(22.dp).graphicsLayer { scaleX = pop.value; scaleY = pop.value })
        }
        Spacer(Modifier.height(4.dp))
        Text(label, color = c.muted, fontSize = 11.sp, maxLines = 1)
    }
}

/** Placeholder shaped like a scene card while a row or grid loads. */
@Composable
fun SceneCardSkeleton(modifier: Modifier = Modifier) {
    Column(modifier) {
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(Matte.look.radius)).shimmer())
        Spacer(Modifier.height(8.dp))
        Box(Modifier.fillMaxWidth(0.8f).height(12.dp).clip(RoundedCornerShape(4.dp)).shimmer())
        Spacer(Modifier.height(6.dp))
        Box(Modifier.fillMaxWidth(0.5f).height(10.dp).clip(RoundedCornerShape(4.dp)).shimmer())
    }
}
