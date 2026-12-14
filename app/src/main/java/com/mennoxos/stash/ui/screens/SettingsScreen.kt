package com.mennoxos.stash.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mennoxos.stash.StashApp
import com.mennoxos.stash.data.AppSettings
import com.mennoxos.stash.ui.components.ChipFlow
import com.mennoxos.stash.ui.components.MatteChip
import com.mennoxos.stash.ui.components.MatteScaffold
import com.mennoxos.stash.ui.components.Toggle
import com.mennoxos.stash.ui.nav.Nav
import com.mennoxos.stash.ui.theme.Accents
import com.mennoxos.stash.ui.theme.Matte
import com.mennoxos.stash.ui.theme.Palettes
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(nav: Nav) {
    val container = StashApp.container
    val c = Matte.colors
    // Edit the stored values, not the merged ones, so "follow Matte" doesn't get written into local prefs.
    val s by container.prefs.settings.collectAsStateWithLifecycle(AppSettings())
    val effective by container.settings.collectAsStateWithLifecycle()
    val server by container.server.collectAsStateWithLifecycle()
    val matte by container.matteServer.collectAsStateWithLifecycle()
    var version by remember { mutableStateOf("") }
    LaunchedEffect(Unit) { version = runCatching { container.repo.version() }.getOrDefault("") }
    fun set(f: (AppSettings) -> AppSettings) { container.scope.launch { container.prefs.update(f) } }
    val locked = s.followMatte && matte != null

    MatteScaffold("Settings", onBack = { nav.back() }) { pad ->
        Column(Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp)) {
            Section("Server")
            Text(server?.url ?: "", color = c.text)
            Text(listOfNotNull(version.takeIf { it.isNotEmpty() }?.let { "Stash $it" }, if (container.stats.available == true) "Stash Stats found" else null,
                if (matte != null) "Matte Stash found" else null).joinToString(" · "), color = c.muted, style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = { container.scope.launch { container.prefs.logout() }; nav.loggedOut() }) { Text("Change server") }

            Section("Look")
            Toggle("Follow Matte Stash on the server", s.followMatte, if (matte != null) "Palette, accent, spacing, font and card options come from the plugin settings" else "Matte Stash isn't installed, so the app uses the options below") { v -> set { it.copy(followMatte = v) } }
            if (locked) Text("Showing the server's look. Turn the switch off to pick your own.", color = c.muted, style = MaterialTheme.typography.bodySmall)
            Label("Palette")
            ChipFlow {
                Palettes.names.forEach { p ->
                    MatteChip(Palettes.label(p), selected = effective.palette == p, leading = { Swatch(Palettes.of(p, Accents.steel).surface2) }, onClick = { if (!locked) set { it.copy(palette = p) } })
                }
            }
            Label("Accent")
            ChipFlow {
                Accents.names.forEach { a ->
                    val on = effective.accent.ifEmpty { "steel" } == a
                    MatteChip(a.replaceFirstChar { it.uppercase() }, selected = on, leading = { Swatch(Accents.preview(a)) }, onClick = { if (!locked) set { it.copy(accent = a) } })
                }
            }
            Label("Card spacing")
            ChipFlow { listOf("compact" to "Compact", "" to "Normal", "roomy" to "Roomy").forEach { (v, l) -> MatteChip(l, selected = effective.density == v, onClick = { if (!locked) set { it.copy(density = v) } }) } }
            Label("Font")
            ChipFlow { listOf("" to "Default", "rounded" to "Sans", "serif" to "Serif", "mono" to "Mono").forEach { (v, l) -> MatteChip(l, selected = effective.fontStyle == v, onClick = { if (!locked) set { it.copy(fontStyle = v) } }) } }
            Label("Grid columns")
            ChipFlow { listOf(0 to "Auto", 1 to "1", 2 to "2", 3 to "3", 4 to "4").forEach { (v, l) -> MatteChip(l, selected = s.gridColumns == v, onClick = { set { it.copy(gridColumns = v) } }) } }
            Toggle("Show the scene date on cards", effective.showSceneDate) { v -> if (!locked) set { it.copy(showSceneDate = v) } }
            Toggle("Reduce motion", effective.reduceMotion) { v -> if (!locked) set { it.copy(reduceMotion = v) } }
            Toggle("Blur media", s.blurMedia, "Matte's screenshot blur: every thumbnail, image and video (Android 12+)") { v -> set { it.copy(blurMedia = v) } }
            if (s.blurMedia) {
                Text("Blur strength ${s.blurStrength}px", color = c.muted)
                Slider(s.blurStrength.toFloat(), { v -> set { it.copy(blurStrength = v.toInt()) } }, valueRange = 4f..64f)
            }

            Section("Player")
            Toggle("Autoplay", s.autoplay) { v -> set { it.copy(autoplay = v) } }
            Toggle("Resume where you left off", s.resumePlayback) { v -> set { it.copy(resumePlayback = v) } }
            Toggle("Play the original file when possible", s.preferDirect, "Falls back to Stash's transcodes when this phone can't decode it") { v -> set { it.copy(preferDirect = v) } }
            Label("Double-tap seeks")
            ChipFlow { listOf(5, 10, 15, 30).forEach { v -> MatteChip("${v}s", selected = s.seekSeconds == v, onClick = { set { it.copy(seekSeconds = v) } }) } }

            Section("Tracking")
            Toggle("Save resume point and play count in Stash", s.trackActivity) { v -> set { it.copy(trackActivity = v) } }
            Toggle("Record sessions for Stash Stats", s.trackStats, if (container.stats.available == true) "Plugin found on the server" else "Plugin not found; nothing is sent") { v -> set { it.copy(trackStats = v) } }
            var device by remember(s.deviceName) { mutableStateOf(s.deviceName) }
            OutlinedTextField(device, { device = it; set { st -> st.copy(deviceName = it) } }, label = { Text("Device name in Stats") }, placeholder = { Text("Android · your phone model") },
                singleLine = true, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(40.dp))
        }
    }
}

@Composable
private fun Section(t: String) {
    Spacer(Modifier.height(18.dp))
    HorizontalDivider(color = Matte.colors.border)
    Spacer(Modifier.height(12.dp))
    Text(t, style = MaterialTheme.typography.titleMedium, color = Matte.colors.textStrong)
    Spacer(Modifier.height(4.dp))
}

@Composable
private fun Label(t: String) {
    Spacer(Modifier.height(10.dp))
    Text(t, color = Matte.colors.muted, style = MaterialTheme.typography.labelLarge)
    Spacer(Modifier.height(6.dp))
}

@Composable
private fun Swatch(color: Color) {
    Box(Modifier.size(20.dp).clip(CircleShape).background(color).border(1.dp, Matte.colors.border, CircleShape))
}
