package io.github.drtron1c.cloudphotos.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.material3.Typography
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import io.github.drtron1c.cloudphotos.R
import io.github.drtron1c.cloudphotos.settings.AppSettings

/** iOS-flavoured system colours. */
@Immutable
data class Palette(
    val background: Color,
    val groupedBackground: Color,
    val card: Color,
    val label: Color,
    val secondaryLabel: Color,
    val separator: Color,
    val accent: Color,
    val destructive: Color,
    val placeholder: Color,
    val bar: Color,
    val isDark: Boolean,
)

val LightPalette = Palette(
    background = Color.White,
    groupedBackground = Color(0xFFF2F2F7),
    card = Color.White,
    label = Color.Black,
    secondaryLabel = Color(0xFF8E8E93),
    separator = Color(0x33000000),
    accent = Color(0xFF007AFF),
    destructive = Color(0xFFFF3B30),
    placeholder = Color(0xFFE5E5EA),
    bar = Color(0xF2F9F9F9),
    isDark = false,
)

val DarkPalette = Palette(
    background = Color.Black,
    groupedBackground = Color.Black,
    card = Color(0xFF1C1C1E),
    label = Color.White,
    secondaryLabel = Color(0xFF8E8E93),
    separator = Color(0x40FFFFFF),
    accent = Color(0xFF0A84FF),
    destructive = Color(0xFFFF453A),
    placeholder = Color(0xFF1C1C1E),
    bar = Color(0xF0161616),
    isDark = true,
)

val LocalPalette = staticCompositionLocalOf { LightPalette }

/**
 * The app's typeface: Inter (open licence, see assets/licenses), the closest free match for the
 * San Francisco look of iPhone apps — one variable font covering every weight.
 */
@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
private fun inter(weight: FontWeight) =
    Font(R.font.inter, weight = weight, style = FontStyle.Normal, variationSettings = FontVariation.Settings(weight, FontStyle.Normal))

val AppFont = FontFamily(
    inter(FontWeight.Light), inter(FontWeight.Normal), inter(FontWeight.Medium),
    inter(FontWeight.SemiBold), inter(FontWeight.Bold), inter(FontWeight.ExtraBold), inter(FontWeight.Black),
)

/**
 * Every text style in that typeface, with iPhone-like tight letter spacing (Android's default is
 * wide) and line heights that follow the size.
 */
private val AppTypography: Typography = Typography().let { t ->
    fun TextStyle.apple() = copy(fontFamily = AppFont, letterSpacing = (-0.2).sp, lineHeight = TextUnit.Unspecified)
    Typography(
        displayLarge = t.displayLarge.apple(), displayMedium = t.displayMedium.apple(), displaySmall = t.displaySmall.apple(),
        headlineLarge = t.headlineLarge.apple(), headlineMedium = t.headlineMedium.apple(), headlineSmall = t.headlineSmall.apple(),
        titleLarge = t.titleLarge.apple(), titleMedium = t.titleMedium.apple(), titleSmall = t.titleSmall.apple(),
        bodyLarge = t.bodyLarge.apple(), bodyMedium = t.bodyMedium.apple(), bodySmall = t.bodySmall.apple(),
        labelLarge = t.labelLarge.apple(), labelMedium = t.labelMedium.apple(), labelSmall = t.labelSmall.apple(),
    )
}

@Composable
fun isDarkTheme(mode: String): Boolean = when (mode) {
    "light" -> false
    "dark" -> true
    else -> isSystemInDarkTheme()
}

@Composable
fun CloudPhotosTheme(themeMode: String = "system", accentIndex: Int = 0, content: @Composable () -> Unit) {
    val dark = isDarkTheme(themeMode)
    val base = if (dark) DarkPalette else LightPalette
    val accentArgb = AppSettings.ACCENTS.getOrNull(accentIndex)?.second
    val p = if (accentArgb != null && accentIndex != 0) base.copy(accent = Color(accentArgb)) else base
    val scheme = if (dark) {
        darkColorScheme(
            primary = p.accent, onPrimary = Color.White, background = p.background, onBackground = p.label,
            surface = p.card, onSurface = p.label, surfaceVariant = Color(0xFF2C2C2E), onSurfaceVariant = p.secondaryLabel,
            error = p.destructive, surfaceContainerHigh = Color(0xFF2C2C2E), surfaceContainerLow = p.card,
            surfaceContainer = p.card, surfaceContainerHighest = Color(0xFF3A3A3C),
        )
    } else {
        lightColorScheme(
            primary = p.accent, onPrimary = Color.White, background = p.background, onBackground = p.label,
            surface = p.card, onSurface = p.label, surfaceVariant = Color(0xFFE5E5EA), onSurfaceVariant = p.secondaryLabel,
            error = p.destructive, surfaceContainerHigh = Color(0xFFF2F2F7), surfaceContainerLow = Color.White,
            surfaceContainer = Color(0xFFF2F2F7), surfaceContainerHighest = Color(0xFFE5E5EA),
        )
    }
    CompositionLocalProvider(LocalPalette provides p) {
        MaterialTheme(colorScheme = scheme, typography = AppTypography) {
            // Every tappable thing springs and highlights when pressed (instead of Android's ripple).
            CompositionLocalProvider(androidx.compose.foundation.LocalIndication provides PressIndication, content = content)
        }
    }
}
