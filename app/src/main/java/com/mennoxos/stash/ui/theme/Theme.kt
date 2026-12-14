package com.mennoxos.stash.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mennoxos.stash.data.AppSettings

/**
 * Matte Stash palette, ported from matte-stash.css: near-black surfaces, hairline borders, no gloss,
 * one muted accent. Palettes and accents are the plugin's presets, so the app and the web UI match.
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
    val star: Color = Color(0xFFE0B25A),
    val like: Color = Color(0xFFE0566B),
    val good: Color = Color(0xFF7FB38A),
)

@Immutable
data class MatteLook(
    val colors: MatteColors,
    val radius: Dp = 6.dp,
    val gap: Dp = 10.dp,
    val blurMedia: Boolean = false,
    val blurRadius: Dp = 24.dp,
    val reduceMotion: Boolean = false,
    val showSceneDate: Boolean = false,
    val showCardDetails: Boolean = false,
    val gridColumns: Int = 0,
)

val LocalMatte = staticCompositionLocalOf { MatteLook(Palettes.base(Accents.steel)) }

object Matte {
    val colors: MatteColors @Composable get() = LocalMatte.current.colors
    val look: MatteLook @Composable get() = LocalMatte.current
}

object Accents {
    val steel = Color(0xFF8DA2B8) to Color(0xFFA9BBCD)
    private val presets = mapOf(
        "steel" to steel,
        "sage" to (Color(0xFF93A88F) to Color(0xFFADC0A9)),
        "rose" to (Color(0xFFBC919B) to Color(0xFFD2AAB3)),
        "amber" to (Color(0xFFC4A56D) to Color(0xFFD8BD89)),
        "violet" to (Color(0xFFA195C2) to Color(0xFFBAAFD6)),
        "teal" to (Color(0xFF7EB1AE) to Color(0xFF9AC8C5)),
        "coral" to (Color(0xFFD19483) to Color(0xFFE2AC9D)),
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
        return steel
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
    val names = listOf("", "oled", "slate", "warm", "forest")
    fun label(name: String) = when (name) { "" -> "Matte"; else -> name.replaceFirstChar { it.uppercase() } }

    fun base(accent: Pair<Color, Color>) = MatteColors(
        bg = Color(0xFF121315), surface = Color(0xFF18191C), surface2 = Color(0xFF202125), surface3 = Color(0xFF2A2B30),
        border = Color(0x12FFFFFF), text = Color(0xFFD3D4D8), textStrong = Color(0xFFECEEF1), muted = Color(0xFF868991),
        accent = accent.first, accentHover = accent.second, onAccent = onAccent(accent.first),
    )

    fun of(name: String, accent: Pair<Color, Color>): MatteColors {
        val b = base(accent)
        return when (name.lowercase()) {
            "oled" -> b.copy(bg = Color(0xFF000000), surface = Color(0xFF09090A), surface2 = Color(0xFF131315), surface3 = Color(0xFF1C1C1F), border = Color(0x14FFFFFF))
            "slate" -> b.copy(bg = Color(0xFF10131A), surface = Color(0xFF161A22), surface2 = Color(0xFF1D222C), surface3 = Color(0xFF272E3A), border = Color(0x14BED2FF))
            "warm" -> b.copy(bg = Color(0xFF151311), surface = Color(0xFF1C1A17), surface2 = Color(0xFF252219), surface3 = Color(0xFF2F2B25), border = Color(0x12FFF0DC),
                text = Color(0xFFD8D2C9), textStrong = Color(0xFFEFE9DF), muted = Color(0xFF8D867C))
            "forest" -> b.copy(bg = Color(0xFF111412), surface = Color(0xFF171B18), surface2 = Color(0xFF1E2320), surface3 = Color(0xFF272E2A), border = Color(0x12DCFFE6))
            else -> b
        }
    }

    private fun onAccent(c: Color) = if (c.luminance() > 0.45f) Color(0xFF101113) else Color.White
}

private fun fontFamily(style: String): FontFamily = when (style.lowercase()) {
    "serif" -> FontFamily.Serif
    "mono" -> FontFamily.Monospace
    "rounded" -> FontFamily.SansSerif
    else -> FontFamily.Default
}

private fun typography(family: FontFamily): Typography {
    val base = Typography()
    fun TextStyle.f() = copy(fontFamily = family)
    return Typography(
        displayLarge = base.displayLarge.f(), displayMedium = base.displayMedium.f(), displaySmall = base.displaySmall.f(),
        headlineLarge = base.headlineLarge.f(), headlineMedium = base.headlineMedium.f(),
        headlineSmall = base.headlineSmall.f().copy(fontWeight = FontWeight.SemiBold),
        titleLarge = base.titleLarge.f().copy(fontWeight = FontWeight.SemiBold, fontSize = 20.sp),
        titleMedium = base.titleMedium.f().copy(fontWeight = FontWeight.SemiBold),
        titleSmall = base.titleSmall.f().copy(fontWeight = FontWeight.SemiBold),
        bodyLarge = base.bodyLarge.f(), bodyMedium = base.bodyMedium.f(), bodySmall = base.bodySmall.f(),
        labelLarge = base.labelLarge.f(), labelMedium = base.labelMedium.f(), labelSmall = base.labelSmall.f(),
    )
}

@Composable
fun StashTheme(settings: AppSettings, content: @Composable () -> Unit) {
    val accent = Accents.parse(settings.accent)
    val c = Palettes.of(settings.palette, accent)
    val scheme = darkColorScheme(
        primary = c.accent, onPrimary = c.onAccent, primaryContainer = c.surface3, onPrimaryContainer = c.textStrong,
        secondary = c.accent, onSecondary = c.onAccent, secondaryContainer = c.surface3, onSecondaryContainer = c.textStrong,
        tertiary = c.accentHover,
        background = c.bg, onBackground = c.text,
        surface = c.surface, onSurface = c.text, surfaceVariant = c.surface2, onSurfaceVariant = c.muted,
        surfaceContainerLowest = c.bg, surfaceContainerLow = c.surface, surfaceContainer = c.surface,
        surfaceContainerHigh = c.surface2, surfaceContainerHighest = c.surface3,
        surfaceBright = c.surface3, surfaceDim = c.bg,
        outline = c.border.copy(alpha = 0.18f), outlineVariant = c.border,
        inverseSurface = c.textStrong, inverseOnSurface = c.bg,
        error = Color(0xFFD9776F), onError = Color(0xFF1A0E0D),
        scrim = Color.Black,
    )
    val gap = when (settings.density) { "compact" -> 6.dp; "roomy" -> 16.dp; else -> 10.dp }
    val look = MatteLook(
        colors = c, gap = gap, radius = 6.dp,
        blurMedia = settings.blurMedia, blurRadius = settings.blurStrength.coerceIn(4, 64).dp,
        reduceMotion = settings.reduceMotion, showSceneDate = settings.showSceneDate,
        showCardDetails = settings.showCardDetails, gridColumns = settings.gridColumns,
    )
    CompositionLocalProvider(LocalMatte provides look) {
        MaterialTheme(colorScheme = scheme, typography = typography(fontFamily(settings.fontStyle)), content = content)
    }
}
