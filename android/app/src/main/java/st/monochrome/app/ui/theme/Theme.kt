package st.monochrome.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import androidx.compose.ui.unit.sp

object Mono {
    val Black get() = Appearance.colors.black
    val Surface get() = Appearance.colors.surface
    val Raised get() = Appearance.colors.raised
    val Elevated get() = Appearance.colors.elevated
    val Line get() = Appearance.colors.line
    val Text get() = Appearance.colors.text
    val Muted get() = Appearance.colors.muted
    val Faint get() = Appearance.colors.faint
    val DefaultAccent get() = Appearance.colors.accent
    val OnText get() = Appearance.colors.onText
    val Error get() = Appearance.colors.error
    val Divider get() = if (MonoStyle.borders) Appearance.colors.line else Color.Transparent
}

val LocalAccent = staticCompositionLocalOf { Mono.DefaultAccent }

private fun scheme(c: MonoColors) = (if (c.light) lightColorScheme() else darkColorScheme()).copy(
    primary = c.text,
    onPrimary = c.black,
    secondary = c.muted,
    onSecondary = c.black,
    background = c.black,
    onBackground = c.text,
    surface = c.surface,
    onSurface = c.text,
    surfaceVariant = c.raised,
    onSurfaceVariant = c.muted,
    surfaceContainerLowest = c.black,
    surfaceContainerLow = c.surface,
    surfaceContainer = c.raised,
    surfaceContainerHigh = c.elevated,
    surfaceContainerHighest = c.line,
    outline = c.line,
    outlineVariant = if (MonoStyle.borders) c.line else Color.Transparent,
    secondaryContainer = c.elevated,
    onSecondaryContainer = c.text,
    error = c.error,
)

private fun style(size: Int, weight: FontWeight, tracking: Double = 0.0, line: Int = (size * 1.3).toInt()) = TextStyle(
    fontSize = size.sp,
    fontWeight = weight,
    letterSpacing = tracking.sp,
    lineHeight = line.sp,
)

private val type = Typography(
    displayLarge = style(44, FontWeight.Black, -1.6, 46),
    displayMedium = style(36, FontWeight.Black, -1.2, 40),
    headlineLarge = style(30, FontWeight.Bold, -0.9, 34),
    headlineMedium = style(26, FontWeight.Bold, -0.7, 30),
    headlineSmall = style(22, FontWeight.Bold, -0.5, 26),
    titleLarge = style(20, FontWeight.Bold, -0.4, 24),
    titleMedium = style(16, FontWeight.SemiBold, -0.15, 21),
    titleSmall = style(14, FontWeight.SemiBold, -0.1, 18),
    bodyLarge = style(16, FontWeight.Normal, -0.1, 22),
    bodyMedium = style(14, FontWeight.Normal, 0.0, 19),
    bodySmall = style(12, FontWeight.Normal, 0.1, 16),
    labelLarge = style(14, FontWeight.SemiBold, 0.0, 18),
    labelMedium = style(12, FontWeight.SemiBold, 0.2, 16),
    labelSmall = style(10, FontWeight.Bold, 0.8, 14),
)

private fun TextStyle.themed(family: FontFamily?, weight: Float): TextStyle {
    val w = fontWeight?.weight ?: 400
    return copy(
        fontFamily = family ?: fontFamily,
        fontWeight = if (weight == 1f) fontWeight else FontWeight((w * weight).roundToInt().coerceIn(100, 900)),
    )
}

private fun typography(body: FontFamily?, display: FontFamily?, weight: Float): Typography {
    if (body == null && display == null && weight == 1f) return type
    val head = display ?: body
    return Typography(
        displayLarge = type.displayLarge.themed(head, weight),
        displayMedium = type.displayMedium.themed(head, weight),
        displaySmall = type.displaySmall.themed(head, weight),
        headlineLarge = type.headlineLarge.themed(head, weight),
        headlineMedium = type.headlineMedium.themed(head, weight),
        headlineSmall = type.headlineSmall.themed(head, weight),
        titleLarge = type.titleLarge.themed(head, weight),
        titleMedium = type.titleMedium.themed(body, weight),
        titleSmall = type.titleSmall.themed(body, weight),
        bodyLarge = type.bodyLarge.themed(body, weight),
        bodyMedium = type.bodyMedium.themed(body, weight),
        bodySmall = type.bodySmall.themed(body, weight),
        labelLarge = type.labelLarge.themed(body, weight),
        labelMedium = type.labelMedium.themed(body, weight),
        labelSmall = type.labelSmall.themed(body, weight),
    )
}

private fun shapes(radius: Float): Shapes = if (radius == 1f) Shapes() else Shapes(
        extraSmall = RoundedCornerShape(4.dp * radius),
        small = RoundedCornerShape(8.dp * radius),
        medium = RoundedCornerShape(12.dp * radius),
        large = RoundedCornerShape(16.dp * radius),
        extraLarge = RoundedCornerShape(28.dp * radius),
    )

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun MonoTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    SideEffect { Appearance.updateSystemDark(dark) }
    val colors = Appearance.colors
    val density = LocalDensity.current
    val body = Appearance.bodyFont
    val display = Appearance.displayFont
    val weight = MonoStyle.weight
    val radius = MonoStyle.radius
    val borders = MonoStyle.borders
    val typography = remember(body, display, weight) { typography(body, display, weight) }
    val shapes = remember(radius) { shapes(radius) }
    val colorScheme = remember(colors, borders) { scheme(colors) }
    MaterialTheme(colorScheme = colorScheme, typography = typography, shapes = shapes) {
        androidx.compose.runtime.CompositionLocalProvider(
            androidx.compose.material3.LocalContentColor provides colors.text,
            // Material's default focus tint (0.1) is invisible from a couch; a TV remote navigates by focus alone.
            androidx.compose.material3.LocalRippleConfiguration provides androidx.compose.material3.RippleConfiguration(
                rippleAlpha = androidx.compose.material.ripple.RippleAlpha(draggedAlpha = 0.16f, focusedAlpha = 0.3f, hoveredAlpha = 0.08f, pressedAlpha = 0.1f),
            ),
            LocalDensity provides Density(density.density, density.fontScale * Appearance.fontScale * MonoStyle.textScale),
            content = content,
        )
    }
}
