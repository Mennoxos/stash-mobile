package com.mennoxos.stash.ui.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mennoxos.stash.data.AppSettings

/**
 * The app's own dark look: deep backgrounds, soft elevated surfaces, generous rounding and one
 * bright accent. (The type keeps its old name so every screen reads colours the same way.)
 */
@Immutable
data class MatteColors(
    val bg: Color,
    val surface: Color,
    val surface2: Color,
    val surface3: Color,
    val border: Color,
    val text: Color,
    val textStrong: Color,
    val muted: Color,
    val accent: Color,
    val accentHover: Color,
    val onAccent: Color,
    val star: Color = Color(0xFFFFC24B),
    val like: Color = Color(0xFFFF4D6D),
    val good: Color = Color(0xFF3DD68C),
)

@Immutable
data class MatteLook(
    val colors: MatteColors,
    val radius: Dp = 14.dp,
    val gap: Dp = 12.dp,
    val blurMedia: Boolean = false,
    val blurRadius: Dp = 24.dp,
    val reduceMotion: Boolean = false,
    val showSceneDate: Boolean = false,
    val showCardDetails: Boolean = false,
    val gridColumns: Int = 0,
    val haptics: Boolean = true,
)

val LocalMatte = staticCompositionLocalOf { MatteLook(Palettes.base(Accents.default)) }

object Matte {
    val colors: MatteColors @Composable get() = LocalMatte.current.colors
    val look: MatteLook @Composable get() = LocalMatte.current
}

/** Shared motion language: quick, springy, never floaty. */
object Motion {
    val emphasized = CubicBezierEasing(0.2f, 0f, 0f, 1f)
    val emphasizedDecel = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
    val emphasizedAccel = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)
    const val SHORT = 180
    const val MEDIUM = 320
    const val LONG = 450
    /** Page pushes and back: long enough to read as a glide, short enough to never feel slow. */
    const val PAGE = 400
    fun <T> bouncy() = spring<T>(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow)
    fun <T> snappy() = spring<T>(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium)
}

object Accents {
    val default = Color(0xFF8C7BFF) to Color(0xFFA99CFF)
    private val presets = linkedMapOf(
        "violet" to default,
        "rose" to (Color(0xFFFF4F7B) to Color(0xFFFF7A9A)),
        "ember" to (Color(0xFFFF6A4D) to Color(0xFFFF8C75)),
        "gold" to (Color(0xFFF5B83D) to Color(0xFFFFCB66)),
        "mint" to (Color(0xFF3DD6A0) to Color(0xFF6AE3B8)),
        "sky" to (Color(0xFF4FA8FF) to Color(0xFF7DBEFF)),
        "ice" to (Color(0xFFB4C3D6) to Color(0xFFCCD7E4)),
    )
    val names = presets.keys.toList()

    fun parse(value: String): Pair<Color, Color> {
        val v = value.trim().lowercase()
        presets[v]?.let { return it }
        val hex = v.removePrefix("#")
        if (hex.length == 6 && hex.all { it in "0123456789abcdef" }) {
            val c = Color(0xFF000000 or hex.toLong(16))
            return c to lerp(c, Color.White, 0.22f)
        }
        return default
    }

    fun preview(name: String) = parse(name).first
}

private fun lerp(a: Color, b: Color, t: Float) = Color(
    red = a.red + (b.red - a.red) * t,
    green = a.green + (b.green - a.green) * t,
    blue = a.blue + (b.blue - a.blue) * t,
    alpha = 1f,
)

object Palettes {
    val names = listOf("", "oled", "graphite", "ocean", "plum")
    fun label(name: String) = when (name) { "" -> "Midnight"; "oled" -> "OLED"; else -> name.replaceFirstChar { it.uppercase() } }

    fun base(accent: Pair<Color, Color>) = MatteColors(
        bg = Color(0xFF0D0D12), surface = Color(0xFF15151C), surface2 = Color(0xFF1D1D26), surface3 = Color(0xFF282833),
        border = Color(0x14FFFFFF), text = Color(0xFFDCDCE4), textStrong = Color(0xFFFFFFFF), muted = Color(0xFF8B8B99),
        accent = accent.first, accentHover = accent.second, onAccent = onAccent(accent.first),
    )

    fun of(name: String, accent: Pair<Color, Color>): MatteColors {
        val b = base(accent)
        return when (name.lowercase()) {
            "oled" -> b.copy(bg = Color(0xFF000000), surface = Color(0xFF0B0B0E), surface2 = Color(0xFF15151A), surface3 = Color(0xFF202027))
            "graphite" -> b.copy(bg = Color(0xFF141414), surface = Color(0xFF1C1C1C), surface2 = Color(0xFF252525), surface3 = Color(0xFF303030),
                text = Color(0xFFDDDDDD), muted = Color(0xFF8F8F8F))
            "ocean" -> b.copy(bg = Color(0xFF0A1018), surface = Color(0xFF111A25), surface2 = Color(0xFF182331), surface3 = Color(0xFF213041),
                text = Color(0xFFD6E0EA), muted = Color(0xFF8193A6))
            "plum" -> b.copy(bg = Color(0xFF120D16), surface = Color(0xFF1A1320), surface2 = Color(0xFF231A2B), surface3 = Color(0xFF2E2338),
                text = Color(0xFFE2D8E8), muted = Color(0xFF9A8AA6))
            else -> b
        }
    }

    private fun onAccent(c: Color) = if (c.luminance() > 0.45f) Color(0xFF101113) else Color.White
}

private fun typography(): Typography {
    val base = Typography()
    fun TextStyle.t(w: FontWeight, size: Int? = null, track: Float? = null) =
        copy(fontWeight = w, fontSize = size?.sp ?: fontSize, letterSpacing = track?.sp ?: letterSpacing)
    return base.copy(
        displaySmall = base.displaySmall.t(FontWeight.Bold, track = -0.5f),
        headlineLarge = base.headlineLarge.t(FontWeight.Bold, track = -0.5f),
        headlineMedium = base.headlineMedium.t(FontWeight.Bold, 26, -0.4f),
        headlineSmall = base.headlineSmall.t(FontWeight.Bold, 22, -0.3f),
        titleLarge = base.titleLarge.t(FontWeight.Bold, 20, -0.2f),
        titleMedium = base.titleMedium.t(FontWeight.SemiBold, 17, -0.1f),
        titleSmall = base.titleSmall.t(FontWeight.SemiBold),
        labelLarge = base.labelLarge.t(FontWeight.SemiBold),
        labelMedium = base.labelMedium.t(FontWeight.Medium),
    )
}

@Composable
fun StashTheme(settings: AppSettings, content: @Composable () -> Unit) {
    val accent = Accents.parse(settings.accent)
    val c = Palettes.of(settings.palette, accent)
    val scheme = darkColorScheme(
        primary = c.accent, onPrimary = c.onAccent, primaryContainer = c.accent.copy(alpha = 0.2f), onPrimaryContainer = c.textStrong,
        secondary = c.accent, onSecondary = c.onAccent, secondaryContainer = c.surface3, onSecondaryContainer = c.textStrong,
        tertiary = c.accentHover,
        background = c.bg, onBackground = c.text,
        surface = c.surface, onSurface = c.text, surfaceVariant = c.surface2, onSurfaceVariant = c.muted,
        surfaceContainerLowest = c.bg, surfaceContainerLow = c.surface, surfaceContainer = c.surface,
        surfaceContainerHigh = c.surface2, surfaceContainerHighest = c.surface3,
        surfaceBright = c.surface3, surfaceDim = c.bg,
        outline = c.muted.copy(alpha = 0.4f), outlineVariant = c.border,
        inverseSurface = c.textStrong, inverseOnSurface = c.bg,
        error = Color(0xFFFF6B6B), onError = Color(0xFF1A0E0D),
        scrim = Color.Black,
    )
    val gap = when (settings.density) { "compact" -> 8.dp; "roomy" -> 16.dp; else -> 12.dp }
    val look = MatteLook(
        colors = c, gap = gap, radius = 14.dp,
        blurMedia = settings.blurMedia, blurRadius = settings.blurStrength.coerceIn(4, 64).dp,
        reduceMotion = settings.reduceMotion, showSceneDate = settings.showSceneDate,
        showCardDetails = settings.showCardDetails, gridColumns = settings.gridColumns, haptics = settings.haptics,
    )
    val shapes = Shapes(
        extraSmall = RoundedCornerShape(6.dp), small = RoundedCornerShape(10.dp), medium = RoundedCornerShape(14.dp),
        large = RoundedCornerShape(20.dp), extraLarge = RoundedCornerShape(28.dp),
    )
    CompositionLocalProvider(LocalMatte provides look) {
        MaterialTheme(colorScheme = scheme, typography = typography(), shapes = shapes, content = content)
    }
}
