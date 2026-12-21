package com.mennoxos.stash.ui.screens

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.mennoxos.stash.ui.theme.Matte

/** Covers the app while it's locked: a glowing fingerprint and an Unlock button. */
@Composable
fun LockScreen(onUnlock: () -> Unit) {
    val c = Matte.colors
    val glow by rememberInfiniteTransition(label = "lock").animateFloat(
        0.6f, 1f, infiniteRepeatable(tween(1400), RepeatMode.Reverse), label = "glow",
    )
    Box(
        Modifier.fillMaxSize()
            .background(Brush.radialGradient(listOf(c.accent.copy(alpha = 0.22f), c.bg), radius = 1400f))
            .background(c.bg.copy(alpha = 0.6f))
            // Swallows touches so nothing underneath can be used.
            .clickable(remember { MutableInteractionSource() }, indication = null) {},
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Box(
                Modifier.size(112.dp).graphicsLayer { scaleX = 0.94f + glow * 0.06f; scaleY = scaleX }
                    .clip(CircleShape).background(c.accent.copy(alpha = 0.14f + glow * 0.12f))
                    .clickable(onClick = onUnlock),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Rounded.Fingerprint, "Unlock", tint = c.accent, modifier = Modifier.size(64.dp)) }
            Spacer(Modifier.height(24.dp))
            Text("Stash is locked", color = c.textStrong, style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(20.dp))
            Button(onClick = onUnlock, colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent)) { Text("Unlock") }
        }
    }
}
