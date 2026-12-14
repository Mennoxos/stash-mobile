package com.mennoxos.stash.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mennoxos.stash.ui.theme.Matte

@Composable
fun LoadingBox(modifier: Modifier = Modifier.fillMaxSize()) {
    Box(modifier, contentAlignment = Alignment.Center) {
        CircularProgressIndicator(color = Matte.colors.accent, strokeWidth = 2.dp, modifier = Modifier.size(28.dp))
    }
}

@Composable
fun ErrorBox(message: String, onRetry: (() -> Unit)? = null, modifier: Modifier = Modifier.fillMaxSize()) {
    val c = Matte.colors
    Column(modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Icon(Icons.Outlined.ErrorOutline, null, tint = c.muted, modifier = Modifier.size(36.dp))
        Spacer(Modifier.height(10.dp))
        Text(message, color = c.text, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium)
        if (onRetry != null) {
            Spacer(Modifier.height(6.dp))
            TextButton(onClick = onRetry) { Text("Try again") }
        }
    }
}

@Composable
fun EmptyBox(message: String, icon: ImageVector = Icons.Outlined.Inbox, modifier: Modifier = Modifier.fillMaxSize()) {
    val c = Matte.colors
    Column(modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Icon(icon, null, tint = c.muted.copy(alpha = 0.6f), modifier = Modifier.size(40.dp))
        Spacer(Modifier.height(10.dp))
        Text(message, color = c.muted, textAlign = TextAlign.Center)
    }
}

@Composable
fun SectionHeader(title: String, modifier: Modifier = Modifier, action: String? = null, onAction: (() -> Unit)? = null) {
    val c = Matte.colors
    Row(modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = c.textStrong, modifier = Modifier.weight(1f))
        if (action != null && onAction != null) {
            Text(action, color = c.accent, style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.clip(RoundedCornerShape(4.dp)).clickable(onClick = onAction).padding(6.dp))
        }
    }
}

/** Matte card surface: flat, hairline border, slight press feedback. */
@Composable
fun MatteCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val look = Matte.look
    val c = look.colors
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed && !look.reduceMotion) 0.97f else 1f, label = "press")
    Surface(
        color = c.surface,
        shape = RoundedCornerShape(look.radius),
        border = BorderStroke(1.dp, c.border),
        modifier = modifier
            .scale(scale)
            .clip(RoundedCornerShape(look.radius))
            .then(
                if (onClick != null || onLongClick != null) Modifier.combinedClickableCompat(interaction, onClick, onLongClick) else Modifier,
            ),
    ) { content() }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
private fun Modifier.combinedClickableCompat(
    interaction: MutableInteractionSource,
    onClick: (() -> Unit)?,
    onLongClick: (() -> Unit)?,
) = this.then(
    Modifier.combinedClickable(
        interactionSource = interaction,
        indication = androidx.compose.material3.ripple(),
        onClick = { onClick?.invoke() },
        onLongClick = onLongClick,
    ),
)

/** Small dark pill over thumbnails: "1080P · 0:34", "★ 4". */
@Composable
fun Badge(text: String, modifier: Modifier = Modifier, icon: ImageVector? = null, iconTint: Color = Color.Unspecified) {
    Row(
        modifier.clip(RoundedCornerShape(4.dp)).background(Color(0xCC0E0F11)).padding(horizontal = 6.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, null, tint = if (iconTint == Color.Unspecified) Color.White else iconTint, modifier = Modifier.size(11.dp))
            Spacer(Modifier.width(3.dp))
        }
        Text(text, color = Color(0xFFECEEF1), fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

/** Five stars, tap to set, tap the same star again to clear. Values are Stash's rating100. */
@Composable
fun RatingStars(rating100: Int?, onRate: ((Int?) -> Unit)?, size: Dp = 24.dp, modifier: Modifier = Modifier) {
    val c = Matte.colors
    val stars = ((rating100 ?: 0) + 10) / 20
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        for (i in 1..5) {
            val on = i <= stars
            Icon(
                if (on) Icons.Filled.Star else Icons.Outlined.StarOutline, contentDescription = "$i stars",
                tint = if (on) c.star else c.muted,
                modifier = Modifier.size(size + 8.dp).clip(CircleShape)
                    .then(if (onRate != null) Modifier.clickable { onRate(if (stars == i) null else i * 20) } else Modifier)
                    .padding(4.dp),
            )
        }
    }
}

@Composable
fun MatteChip(text: String, modifier: Modifier = Modifier, selected: Boolean = false, leading: (@Composable () -> Unit)? = null, onClick: (() -> Unit)? = null) {
    val c = Matte.colors
    Row(
        modifier
            .clip(RoundedCornerShape(50))
            .background(if (selected) c.accent.copy(alpha = 0.22f) else c.surface2)
            .border(1.dp, if (selected) c.accent.copy(alpha = 0.6f) else c.border, RoundedCornerShape(50))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(start = if (leading != null) 4.dp else 12.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leading != null) { leading(); Spacer(Modifier.width(6.dp)) }
        Text(text, color = if (selected) c.textStrong else c.text, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChipFlow(content: @Composable () -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { content() }
}

@Composable
fun ChipScroller(modifier: Modifier = Modifier, contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp), content: @Composable () -> Unit) {
    Row(
        modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(contentPadding),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) { content() }
}

/** Matte "number card", as on the Matte home stats strip and the Stash Stats overview. */
@Composable
fun StatTile(value: String, label: String, modifier: Modifier = Modifier, sub: String? = null, subColor: Color? = null) {
    val c = Matte.colors
    MatteCard(modifier) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            Text(value, color = c.textStrong, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            Text(label, color = c.muted, style = MaterialTheme.typography.labelMedium, maxLines = 1)
            if (sub != null) Text(sub, color = subColor ?: c.muted, style = MaterialTheme.typography.labelSmall, maxLines = 1)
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
    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
        Text(label, color = c.muted, modifier = Modifier.width(120.dp), style = MaterialTheme.typography.bodyMedium)
        Text(value, color = c.text, style = MaterialTheme.typography.bodyMedium)
    }
}
