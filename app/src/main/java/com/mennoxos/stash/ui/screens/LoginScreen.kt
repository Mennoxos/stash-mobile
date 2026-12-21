package com.mennoxos.stash.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Key
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.mennoxos.stash.StashApp
import com.mennoxos.stash.data.ServerConfig
import com.mennoxos.stash.data.StashClient
import com.mennoxos.stash.ui.theme.Matte
import kotlinx.coroutines.launch

@Composable
fun LoginScreen(onDone: () -> Unit) {
    val container = StashApp.container
    val c = Matte.colors
    val scope = rememberCoroutineScope()
    var url by remember { mutableStateOf(container.client.server.url.ifEmpty { "http://" }) }
    var key by remember { mutableStateOf(container.client.server.apiKey) }
    var showKey by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    fun connect() {
        busy = true; error = null
        scope.launch {
            val cfg = ServerConfig(StashClient.normalizeUrl(url), key.trim())
            val previous = container.client.server
            container.client.configure(cfg)
            try {
                container.repo.version()
                container.repo.stats() // needs auth when the server has a login
                container.prefs.saveServer(cfg)
                // Navigation must happen on the main thread, wherever the network call resumed.
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) { onDone() }
            } catch (e: Exception) {
                container.client.configure(previous)
                error = e.message ?: "Couldn't connect"
            } finally {
                busy = false
            }
        }
    }

    val shake = remember { Animatable(0f) }
    LaunchedEffect(error) {
        if (error != null) for (x in listOf(14f, -12f, 9f, -6f, 3f, 0f)) shake.animateTo(x, tween(45))
    }
    val t = rememberInfiniteTransition(label = "bg")
    val drift by t.animateFloat(0f, 1f, infiniteRepeatable(tween(9000, easing = LinearEasing), RepeatMode.Reverse), label = "drift")
    val glow by t.animateFloat(0.85f, 1.1f, infiniteRepeatable(tween(1800), RepeatMode.Reverse), label = "glow")

    Box(
        Modifier.fillMaxSize().background(c.bg).drawBehind {
            val w = size.width; val h = size.height
            drawCircle(Brush.radialGradient(listOf(c.accent.copy(alpha = 0.45f), Color.Transparent), center = Offset(w * (0.15f + 0.3f * drift), h * 0.18f), radius = w * 0.9f), radius = w * 0.9f, center = Offset(w * (0.15f + 0.3f * drift), h * 0.18f))
            drawCircle(Brush.radialGradient(listOf(c.like.copy(alpha = 0.25f), Color.Transparent), center = Offset(w * (0.9f - 0.25f * drift), h * 0.85f), radius = w * 0.8f), radius = w * 0.8f, center = Offset(w * (0.9f - 0.25f * drift), h * 0.85f))
        },
    ) {
    Column(
        Modifier.fillMaxSize().safeDrawingPadding().imePadding().verticalScroll(rememberScrollState()).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(Modifier.size(88.dp).graphicsLayer { scaleX = glow; scaleY = glow }.clip(CircleShape).background(c.accent.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
            Box(Modifier.size(64.dp).clip(CircleShape).background(Brush.linearGradient(listOf(c.accent, c.like))), contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.PlayArrow, null, tint = Color.White, modifier = Modifier.size(38.dp))
            }
        }
        Spacer(Modifier.height(20.dp))
        Text("Welcome to Stash", style = MaterialTheme.typography.headlineMedium, color = c.textStrong)
        Spacer(Modifier.height(8.dp))
        Text(
            "Enter your server address, for example http://192.168.1.10:9999. The API key is in Stash under Settings > Security. Leave it empty if your server has no login.",
            color = c.muted, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center, modifier = Modifier.widthIn(max = 420.dp),
        )
        Spacer(Modifier.height(28.dp))
        Column(
            Modifier.widthIn(max = 420.dp).fillMaxWidth().graphicsLayer { translationX = shake.value * density }
                .clip(RoundedCornerShape(24.dp)).background(c.surface.copy(alpha = 0.85f)).padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedTextField(
                value = url, onValueChange = { url = it }, label = { Text("Server address") }, singleLine = true,
                leadingIcon = { Icon(Icons.Rounded.Dns, null) },
                shape = RoundedCornerShape(14.dp),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = key, onValueChange = { key = it }, label = { Text("API key (optional)") }, singleLine = true,
                leadingIcon = { Icon(Icons.Rounded.Key, null) },
                shape = RoundedCornerShape(14.dp),
                visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    IconButton(onClick = { showKey = !showKey }) { Icon(if (showKey) Icons.Filled.VisibilityOff else Icons.Filled.Visibility, "Show key") }
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { if (!busy && url.length > 7) connect() }),
                modifier = Modifier.fillMaxWidth(),
            )
            AnimatedVisibility(error != null) {
                Text(error ?: "", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
            Button(onClick = { connect() }, enabled = !busy && url.length > 7, modifier = Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(50)) {
                AnimatedContent(busy, label = "busy") { b ->
                    if (b) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = c.onAccent) else Text("Connect", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
    }
}
