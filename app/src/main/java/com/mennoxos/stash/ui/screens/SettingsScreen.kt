package com.mennoxos.stash.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Logout
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mennoxos.stash.BuildConfig
import com.mennoxos.stash.StashApp
import com.mennoxos.stash.data.AppSettings
import com.mennoxos.stash.ui.components.ChipFlow
import com.mennoxos.stash.ui.components.MatteChip
import com.mennoxos.stash.ui.components.MatteScaffold
import com.mennoxos.stash.ui.components.Toggle
import com.mennoxos.stash.ui.components.pressable
import com.mennoxos.stash.ui.nav.Nav
import com.mennoxos.stash.ui.theme.Accents
import com.mennoxos.stash.ui.theme.Matte
import com.mennoxos.stash.ui.theme.Palettes
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(nav: Nav) {
    val container = StashApp.container
    val c = Matte.colors
    val s by container.settings.collectAsStateWithLifecycle()
    val server by container.server.collectAsStateWithLifecycle()
    var version by remember { mutableStateOf("") }
    LaunchedEffect(Unit) { version = runCatching { container.repo.version() }.getOrDefault("") }
    fun set(f: (AppSettings) -> AppSettings) { container.scope.launch { container.prefs.update(f) } }

    MatteScaffold("Settings", onBack = { nav.back() }, large = true) { pad ->
        Column(Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp)) {
            Group("Server") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(44.dp).clip(CircleShape).background(c.accent.copy(alpha = 0.15f)), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Dns, null, tint = c.accent)
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(server?.url ?: "", color = c.textStrong, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(version.takeIf { it.isNotEmpty() }?.let { "Stash $it" } ?: "Connected", color = c.muted, style = MaterialTheme.typography.bodySmall)
                    }
                    TextButton(onClick = { container.scope.launch { container.prefs.logout() }; nav.loggedOut() }) {
                        Icon(Icons.Rounded.Logout, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Switch")
                    }
                }
            }

            Group("Theme") {
                Label("Background")
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Palettes.names.forEach { p ->
                        PalettePreview(p, selected = s.palette == p, accent = Accents.parse(s.accent).first) { set { it.copy(palette = p) } }
                    }
                }
                Label("Accent")
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Accents.names.forEach { a ->
                        val on = s.accent.ifEmpty { Accents.names.first() } == a
                        AccentDot(Accents.preview(a), on, a) { set { it.copy(accent = a) } }
                    }
                }
            }

            Group("Layout") {
                Label("Spacing")
                ChipFlow { listOf("compact" to "Compact", "" to "Normal", "roomy" to "Roomy").forEach { (v, l) -> MatteChip(l, selected = s.density == v, onClick = { set { it.copy(density = v) } }) } }
                Label("Grid columns")
                ChipFlow { listOf(0 to "Auto", 1 to "1", 2 to "2", 3 to "3", 4 to "4").forEach { (v, l) -> MatteChip(l, selected = s.gridColumns == v, onClick = { set { it.copy(gridColumns = v) } }) } }
                Toggle("Show the date on scene cards", s.showSceneDate) { v -> set { it.copy(showSceneDate = v) } }
                Toggle("Show tag and O counts on cards", s.showCardDetails) { v -> set { it.copy(showCardDetails = v) } }
                Toggle("Reduce motion", s.reduceMotion, "Turns off transitions and springy effects") { v -> set { it.copy(reduceMotion = v) } }
                Toggle("Haptic feedback", s.haptics) { v -> set { it.copy(haptics = v) } }
                Toggle("Blur thumbnails", s.blurMedia, "Privacy blur on every image and video preview (Android 12+)") { v -> set { it.copy(blurMedia = v) } }
                AnimatedVisibility(s.blurMedia, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                    Column {
                        Text("Blur strength ${s.blurStrength}", color = c.muted)
                        Slider(s.blurStrength.toFloat(), { v -> set { it.copy(blurStrength = v.toInt()) } }, valueRange = 4f..64f)
                    }
                }
            }

            Group("Home") {
                Text("Pick the rows on Home and their order.", color = c.muted, style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(6.dp))
                val rows = com.mennoxos.stash.data.HomeSections.parse(s.homeSections)
                rows.forEachIndexed { i, (key, on) ->
                    fun save(l: List<Pair<String, Boolean>>) = set { it.copy(homeSections = com.mennoxos.stash.data.HomeSections.format(l)) }
                    Row(Modifier.fillMaxWidth().height(48.dp), verticalAlignment = Alignment.CenterVertically) {
                        androidx.compose.material3.Checkbox(on, { v -> save(rows.toMutableList().also { it[i] = key to v }) })
                        Text(com.mennoxos.stash.data.HomeSections.label(key), color = if (on) c.text else c.muted, modifier = Modifier.weight(1f))
                        androidx.compose.material3.IconButton(onClick = { save(rows.toMutableList().also { l -> l.add(i - 1, l.removeAt(i)) }) }, enabled = i > 0) {
                            Icon(Icons.Rounded.KeyboardArrowUp, "Move ${com.mennoxos.stash.data.HomeSections.label(key)} up", tint = if (i > 0) c.text else c.border)
                        }
                        androidx.compose.material3.IconButton(onClick = { save(rows.toMutableList().also { l -> l.add(i + 1, l.removeAt(i)) }) }, enabled = i < rows.lastIndex) {
                            Icon(Icons.Rounded.KeyboardArrowDown, "Move ${com.mennoxos.stash.data.HomeSections.label(key)} down", tint = if (i < rows.lastIndex) c.text else c.border)
                        }
                    }
                }
                TextButton(onClick = { set { it.copy(homeSections = "") } }) { Text("Reset to default") }
            }

            Group("Privacy") {
                Toggle("Lock the app", s.appLock, "Asks for your fingerprint, face or screen lock when you open Stash or come back to it after a minute") { v -> set { it.copy(appLock = v) } }
                Toggle("Hide in recent apps", s.hideInRecents, "Blanks Stash in the app switcher and blocks screenshots") { v -> set { it.copy(hideInRecents = v) } }
            }

            Group("Player") {
                Toggle("Autoplay", s.autoplay) { v -> set { it.copy(autoplay = v) } }
                Toggle("Resume where you left off", s.resumePlayback) { v -> set { it.copy(resumePlayback = v) } }
                Toggle("Play the next scene automatically", s.autoNext, "Counts down when a scene ends") { v -> set { it.copy(autoNext = v) } }
                Toggle("Swipe gestures", s.gestures, "Left side brightness, right side volume, sideways to scrub") { v -> set { it.copy(gestures = v) } }
                Toggle("Play the original file when possible", s.preferDirect, "Falls back to Stash's transcodes when this phone can't decode it") { v -> set { it.copy(preferDirect = v) } }
                Label("Double-tap skips")
                ChipFlow { listOf(5, 10, 15, 30).forEach { v -> MatteChip("${v}s", selected = s.seekSeconds == v, onClick = { set { it.copy(seekSeconds = v) } }) } }
                Label("Press and hold speed")
                ChipFlow { listOf(1.5f, 2f, 3f).forEach { v -> MatteChip("${v.toString().removeSuffix(".0")}×", selected = s.holdSpeed == v, onClick = { set { it.copy(holdSpeed = v) } }) } }
            }

            Group("Tracking") {
                Toggle("Save resume point and play count in Stash", s.trackActivity) { v -> set { it.copy(trackActivity = v) } }
                Toggle("Heat bar", s.heatBar, sub = "Shows the most watched parts on the seek bar, with a Best part jump") { v -> set { it.copy(heatBar = v) } }
                Toggle("Share phone viewing with Stash Stats", s.shareHeat, sub = "If the Stats plugin is installed, the heat bar is shared with the web and your other devices") { v -> set { it.copy(shareHeat = v) } }
            }
            Text("Stash Mobile ${BuildConfig.VERSION_NAME}", color = c.muted, style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.align(Alignment.CenterHorizontally).padding(vertical = 24.dp))
        }
    }
}

@Composable
private fun Group(title: String, content: @Composable ColumnScope.() -> Unit) {
    val c = Matte.colors
    Spacer(Modifier.height(12.dp))
    Text(title.uppercase(), color = c.accent, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(start = 6.dp, bottom = 6.dp))
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(c.surface).padding(horizontal = 16.dp, vertical = 12.dp), content = content)
}

@Composable
private fun Label(t: String) {
    Spacer(Modifier.height(10.dp))
    Text(t, color = Matte.colors.muted, style = MaterialTheme.typography.labelLarge)
    Spacer(Modifier.height(8.dp))
}

/** A tiny mock screen in the palette's colours. */
@Composable
private fun PalettePreview(name: String, selected: Boolean, accent: Color, onClick: () -> Unit) {
    val c = Matte.colors
    val p = Palettes.of(name, accent to accent)
    val ring by animateDpAsState(if (selected) 2.dp else 0.dp, label = "ring")
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.pressable(onClick, pressedScale = 0.94f)) {
        Column(
            Modifier.width(76.dp).height(96.dp).clip(RoundedCornerShape(14.dp)).background(p.bg)
                .border(ring, c.accent, RoundedCornerShape(14.dp)).border(1.dp, c.border, RoundedCornerShape(14.dp)).padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Box(Modifier.fillMaxWidth().height(28.dp).clip(RoundedCornerShape(6.dp)).background(p.surface2))
            Box(Modifier.fillMaxWidth(0.8f).height(6.dp).clip(RoundedCornerShape(3.dp)).background(p.text.copy(alpha = 0.7f)))
            Box(Modifier.fillMaxWidth(0.5f).height(6.dp).clip(RoundedCornerShape(3.dp)).background(p.muted.copy(alpha = 0.6f)))
            Box(Modifier.width(28.dp).height(10.dp).clip(RoundedCornerShape(5.dp)).background(accent))
        }
        Spacer(Modifier.height(6.dp))
        Text(Palettes.label(name), color = if (selected) c.textStrong else c.muted, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
private fun AccentDot(color: Color, selected: Boolean, name: String, onClick: () -> Unit) {
    val c = Matte.colors
    val inner by animateDpAsState(if (selected) 30.dp else 38.dp, label = "dot")
    Box(
        Modifier.size(44.dp).clip(CircleShape).border(2.dp, if (selected) color else Color.Transparent, CircleShape).pressable(onClick, pressedScale = 0.9f),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(inner).clip(CircleShape).background(color), contentAlignment = Alignment.Center) {
            if (selected) Icon(Icons.Rounded.Check, name, tint = if (color.red + color.green + color.blue > 2.2f) c.bg else Color.White, modifier = Modifier.size(18.dp))
        }
    }
}
