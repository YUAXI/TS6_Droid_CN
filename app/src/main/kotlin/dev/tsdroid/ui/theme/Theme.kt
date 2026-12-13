package dev.tsdroid.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.tsdroid.data.Appearance
import dev.tsdroid.data.SettingsStore
import kotlin.math.roundToInt

private val AppTypography = Typography(
    displayLarge = TextStyle(fontSize = 57.sp, fontWeight = FontWeight.Normal, lineHeight = 64.sp, letterSpacing = (-0.25).sp),
    displayMedium = TextStyle(fontSize = 45.sp, fontWeight = FontWeight.Normal, lineHeight = 52.sp),
    displaySmall = TextStyle(fontSize = 36.sp, fontWeight = FontWeight.Normal, lineHeight = 44.sp),
    headlineLarge = TextStyle(fontSize = 32.sp, fontWeight = FontWeight.Normal, lineHeight = 40.sp),
    headlineMedium = TextStyle(fontSize = 28.sp, fontWeight = FontWeight.Normal, lineHeight = 36.sp),
    headlineSmall = TextStyle(fontSize = 24.sp, fontWeight = FontWeight.Normal, lineHeight = 32.sp),
    titleLarge = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.Medium, lineHeight = 28.sp),
    titleMedium = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Medium, lineHeight = 24.sp, letterSpacing = 0.15.sp),
    titleSmall = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium, lineHeight = 20.sp, letterSpacing = 0.1.sp),
    bodyLarge = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Normal, lineHeight = 24.sp, letterSpacing = 0.5.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Normal, lineHeight = 20.sp, letterSpacing = 0.25.sp),
    bodySmall = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Normal, lineHeight = 16.sp, letterSpacing = 0.4.sp),
    labelLarge = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium, lineHeight = 20.sp, letterSpacing = 0.1.sp),
    labelMedium = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium, lineHeight = 16.sp, letterSpacing = 0.5.sp),
    labelSmall = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Medium, lineHeight = 16.sp, letterSpacing = 0.5.sp),
)

private fun Color.hsl(): Triple<Float, Float, Float> {
    val r = red
    val g = green
    val b = blue
    val max = maxOf(r, g, b)
    val min = minOf(r, g, b)
    val l = (max + min) / 2f
    val h: Float
    val s: Float
    if (max == min) {
        h = 0f; s = 0f
    } else {
        val d = max - min
        s = if (l > 0.5f) d / (2f - max - min) else d / (max + min)
        h = when (max) {
            r -> (g - b) / d + (if (g < b) 6f else 0f)
            g -> (b - r) / d + 2f
            else -> (r - g) / d + 4f
        } / 6f
    }
    return Triple(h * 360f, s, l)
}

private fun hslToColor(h: Float, s: Float, l: Float): Color {
    val c = (1f - kotlin.math.abs(2f * l - 1f)) * s
    val x = c * (1f - kotlin.math.abs((h / 60f) % 2f - 1f))
    val m = l - c / 2f
    val (r, g, b) = when {
        h < 60 -> Triple(c, x, 0f)
        h < 120 -> Triple(x, c, 0f)
        h < 180 -> Triple(0f, c, x)
        h < 240 -> Triple(0f, x, c)
        h < 300 -> Triple(x, 0f, c)
        else -> Triple(c, 0f, x)
    }
    return Color(((r + m) * 255).roundToInt(), ((g + m) * 255).roundToInt(), ((b + m) * 255).roundToInt())
}

fun generateColorScheme(seed: Color, isDark: Boolean): androidx.compose.material3.ColorScheme {
    val (h, s) = seed.hsl()
    val primaryContainer = hslToColor(h, (s * 0.7f).coerceAtMost(1f), if (isDark) 0.3f else 0.85f)
    val onPrimaryContainer = if (isDark) hslToColor(h, 0.6f, 0.9f) else hslToColor(h, 0.8f, 0.15f)

    val secH = (h + 30f) % 360f
    val secondary = hslToColor(secH, (s * 0.6f).coerceAtMost(1f), if (isDark) 0.7f else 0.45f)
    val onSecondary = if (isDark) Color.Black else Color.White
    val secondaryContainer = hslToColor(secH, (s * 0.5f).coerceAtMost(1f), if (isDark) 0.25f else 0.9f)
    val onSecondaryContainer = if (isDark) hslToColor(secH, 0.5f, 0.85f) else hslToColor(secH, 0.7f, 0.15f)

    val terH = (h + 60f) % 360f
    val tertiary = hslToColor(terH, (s * 0.5f).coerceAtMost(1f), if (isDark) 0.7f else 0.5f)
    val onTertiary = if (isDark) Color.Black else Color.White
    val tertiaryContainer = hslToColor(terH, (s * 0.4f).coerceAtMost(1f), if (isDark) 0.25f else 0.9f)
    val onTertiaryContainer = if (isDark) hslToColor(terH, 0.4f, 0.85f) else hslToColor(terH, 0.6f, 0.15f)

    val surface = if (isDark) Color(0xFF1C1B1F) else Color(0xFFFFFBFE)
    val onSurface = if (isDark) Color(0xFFE6E1E5) else Color(0xFF1C1B1F)
    val surfaceVariant = if (isDark) Color(0xFF49454F) else Color(0xFFE7E0EC)
    val onSurfaceVariant = if (isDark) Color(0xFFCAC4D0) else Color(0xFF49454F)

    return if (isDark) {
        darkColorScheme(
            primary = hslToColor(h, (s * 0.8f).coerceAtMost(1f), 0.8f),
            onPrimary = hslToColor(h, 0.6f, 0.2f),
            primaryContainer = primaryContainer,
            onPrimaryContainer = onPrimaryContainer,
            secondary = secondary,
            onSecondary = onSecondary,
            secondaryContainer = secondaryContainer,
            onSecondaryContainer = onSecondaryContainer,
            tertiary = tertiary,
            onTertiary = onTertiary,
            tertiaryContainer = tertiaryContainer,
            onTertiaryContainer = onTertiaryContainer,
            error = Color(0xFFF2B8B5),
            onError = Color(0xFF601410),
            errorContainer = Color(0xFF8C1D18),
            onErrorContainer = Color(0xFFF9DEDC),
            background = surface,
            onBackground = onSurface,
            surface = surface,
            onSurface = onSurface,
            surfaceVariant = surfaceVariant,
            onSurfaceVariant = onSurfaceVariant,
            outline = Color(0xFF938F99),
            outlineVariant = Color(0xFF49454F),
            inverseSurface = Color(0xFFE6E1E5),
            inverseOnSurface = Color(0xFF313033),
            inversePrimary = hslToColor(h, (s * 0.8f).coerceAtMost(1f), 0.8f),
            surfaceDim = Color(0xFF141218),
            surfaceBright = Color(0xFF3B383E),
            surfaceContainerLowest = Color(0xFF0F0D13),
            surfaceContainerLow = Color(0xFF1D1B20),
            surfaceContainer = Color(0xFF211F26),
            surfaceContainerHigh = Color(0xFF2B2930),
            surfaceContainerHighest = Color(0xFF36343B),
        )
    } else {
        lightColorScheme(
            primary = hslToColor(h, (s * 0.8f).coerceAtMost(1f), 0.4f),
            onPrimary = Color.White,
            primaryContainer = primaryContainer,
            onPrimaryContainer = onPrimaryContainer,
            secondary = secondary,
            onSecondary = onSecondary,
            secondaryContainer = secondaryContainer,
            onSecondaryContainer = onSecondaryContainer,
            tertiary = tertiary,
            onTertiary = onTertiary,
            tertiaryContainer = tertiaryContainer,
            onTertiaryContainer = onTertiaryContainer,
            error = Color(0xFFB3261E),
            onError = Color(0xFFFFFFFF),
            errorContainer = Color(0xFFF9DEDC),
            onErrorContainer = Color(0xFF410E0B),
            background = surface,
            onBackground = onSurface,
            surface = surface,
            onSurface = onSurface,
            surfaceVariant = surfaceVariant,
            onSurfaceVariant = onSurfaceVariant,
            outline = Color(0xFF79747E),
            outlineVariant = Color(0xFFCAC4D0),
            inverseSurface = Color(0xFF313033),
            inverseOnSurface = Color(0xFFF4EFF4),
            inversePrimary = hslToColor(h, (s * 0.8f).coerceAtMost(1f), 0.8f),
            surfaceDim = Color(0xFFDED8E1),
            surfaceBright = Color(0xFFFFFBFE),
            surfaceContainerLowest = Color(0xFFFFFFFF),
            surfaceContainerLow = Color(0xFFF7F2FA),
            surfaceContainer = Color(0xFFF3EDF7),
            surfaceContainerHigh = Color(0xFFECE6F0),
            surfaceContainerHighest = Color(0xFFE6E0E9),
        )
    }
}

val LocalAppearance = staticCompositionLocalOf { Appearance() }
val LocalNightMode = staticCompositionLocalOf { false }
val accents = listOf(Color(0xFF1765DE), Color(0xFF7845BD), Color(0xFF007466), Color(0xFFB9365C))
private val lightAccents = listOf(Color(0xFF87BCFF), Color(0xFFD3ACFF), Color(0xFF81E2D2), Color(0xFFFFB0C8))

@Composable
fun TsDroidTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val prefs by remember(context) { SettingsStore(context).appearance }
        .collectAsStateWithLifecycle(initialValue = Appearance())
    val dark = when (prefs.mode) { 1 -> false; 2 -> true; else -> darkTheme }
    val scheme = remember(dark, prefs.accent) {
        val base = generateColorScheme(accents[prefs.accent], dark)
        val primary = if (dark) lightAccents[prefs.accent] else accents[prefs.accent]
        val bg = if (dark) Color(0xFF101620) else Color(0xFFF4F6FB)
        val card = if (dark) Color(0xFF1C2533) else Color.White
        val ink = if (dark) Color(0xFFF0F5FF) else Color(0xFF16203A)
        base.copy(
            primary = primary,
            onPrimary = if (primary.luminance() > 0.18f) Color(0xFF061326) else Color.White,
            primaryContainer = androidx.compose.ui.graphics.lerp(card, primary, if (dark) .19f else .13f),
            onPrimaryContainer = ink,
            background = bg, surface = bg, surfaceContainer = card,
            onBackground = ink, onSurface = ink,
            surfaceContainerLow = card, surfaceContainerLowest = bg,
            surfaceContainerHigh = if (dark) Color(0xFF263346) else Color(0xFFEBF0F9),
            surfaceContainerHighest = if (dark) Color(0xFF304059) else Color(0xFFE2EAF6),
            onSurfaceVariant = if (dark) Color(0xFFA9BBD3) else Color(0xFF59667C),
            outlineVariant = if (dark) Color(0xFF334257) else Color(0xFFDFE5EF),
        )
    }
    CompositionLocalProvider(LocalAppearance provides prefs, LocalNightMode provides dark) {
        MaterialTheme(colorScheme = scheme, typography = AppTypography, content = content)
    }
}
