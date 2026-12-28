package gr.myrights.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import gr.myrights.app.ui.LocalOptions
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val Pine = Color(0xFF073F3C)
val Glass = Color(0xFFACF2D9)
private val ink = Color(0xFF102F30)
private val canvas = Color(0xFFF4F8F7)
private val night = Color(0xFF0B191A)
private val paper = Color(0xFF142627)
private val Light = lightColorScheme(
    primary = Color(0xFF006B5E), onPrimary = Color.White,
    primaryContainer = Color(0xFFCEF5E6), onPrimaryContainer = Pine,
    secondary = Color(0xFF346963), onSecondary = Color.White,
    secondaryContainer = Color(0xFFE1F3EE), onSecondaryContainer = Pine,
    tertiary = Color(0xFF805319), onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFEED5), onTertiaryContainer = Color(0xFF69410C),
    background = canvas, onBackground = ink, surface = Color.White, onSurface = ink,
    surfaceVariant = Color(0xFFEAF2F1), onSurfaceVariant = Color(0xFF506867),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color.White,
    surfaceContainer = Color(0xFFEFF6F4), surfaceContainerHigh = Color(0xFFE7F1EF),
    surfaceContainerHighest = Color(0xFFE1EEEB), outline = Color(0xFF68817E),
    outlineVariant = Color(0xFFD8E6E3), inverseSurface = Pine, inverseOnSurface = Color.White,
    error = Color(0xFFA63535), errorContainer = Color(0xFFFFECE8), onErrorContainer = Color(0xFFA12D28)
)
private val Dark = darkColorScheme(
    primary = Glass, onPrimary = Pine, primaryContainer = Color(0xFF154C46), onPrimaryContainer = Glass,
    secondary = Color(0xFFACDCD3), onSecondary = Pine,
    secondaryContainer = Color(0xFF21413F), onSecondaryContainer = Color(0xFFC9F7EE),
    tertiary = Color(0xFFFFCD84), onTertiary = Color(0xFF432C13),
    tertiaryContainer = Color(0xFF46341D), onTertiaryContainer = Color(0xFFFFDDAC),
    background = night, onBackground = Color(0xFFF0FAF8), surface = paper, onSurface = Color(0xFFF0FAF8),
    surfaceVariant = Color(0xFF203839), onSurfaceVariant = Color(0xFFB2C9C6),
    surfaceContainerLowest = night, surfaceContainerLow = paper, surfaceContainer = Color(0xFF192F30),
    surfaceContainerHigh = Color(0xFF213B3B), surfaceContainerHighest = Color(0xFF2A4241),
    outline = Color(0xFF8BAEAA), outlineVariant = Color(0xFF304848),
    inverseSurface = Glass, inverseOnSurface = Pine,
    error = Color(0xFFFFB4AB), errorContainer = Color(0xFF502829), onErrorContainer = Color(0xFFFFC5BB)
)

private fun type(size: Int, line: Int, weight: FontWeight, tracking: Double = 0.0) =
    TextStyle(fontSize = size.sp, lineHeight = line.sp, fontWeight = weight, letterSpacing = tracking.sp)

private val AppType = Typography(
    headlineLarge = type(30, 38, FontWeight.Bold, -0.55),
    headlineMedium = type(26, 34, FontWeight.Bold, -0.4),
    headlineSmall = type(23, 30, FontWeight.Bold, -0.35),
    titleLarge = type(20, 28, FontWeight.Bold, -0.3),
    titleMedium = type(17, 24, FontWeight.SemiBold, -0.15),
    titleSmall = type(15, 22, FontWeight.SemiBold, -0.08),
    bodyLarge = type(16, 24, FontWeight.Normal),
    bodyMedium = type(14, 21, FontWeight.Normal),
    bodySmall = type(13, 20, FontWeight.Normal),
    labelLarge = type(15, 20, FontWeight.SemiBold),
    labelMedium = type(13, 18, FontWeight.Medium),
    labelSmall = type(12, 16, FontWeight.Medium)
)
private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(12.dp), small = RoundedCornerShape(16.dp),
    medium = RoundedCornerShape(20.dp), large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(30.dp)
)

@Composable
fun MyRightsTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val options = LocalOptions.current
    val dark = options.theme == 2 || options.theme == 0 && darkTheme
    val base = if (dark) Dark else Light
    val accents = when (options.palette) {
        1 -> if (dark) base.copy(primary = Color(0xFFA3D4FF), onPrimary = Color(0xFF082D46),
            primaryContainer = Color(0xFF164568), onPrimaryContainer = Color(0xFFDCEDFF),
            background = Color(0xFF0B1925), surface = Color(0xFF172936))
        else base.copy(primary = Color(0xFF095F91), primaryContainer = Color(0xFFD9EDFF),
            onPrimaryContainer = Color(0xFF06304B), background = Color(0xFFF2F7FC))
        2 -> if (dark) base.copy(primary = Color(0xFFF2B8E8), onPrimary = Color(0xFF461236),
            primaryContainer = Color(0xFF612955), onPrimaryContainer = Color(0xFFFFE6F9),
            background = Color(0xFF1F141E), surface = Color(0xFF32212E))
        else base.copy(primary = Color(0xFF85366F), primaryContainer = Color(0xFFFFDDF3),
            onPrimaryContainer = Color(0xFF421433), background = Color(0xFFFFF6FC))
        else -> base
    }
    // Keep neutral surfaces, dividers and secondary controls in the chosen
    // palette, including modal sheets. Preserve the independent warning colors.
    val palette = if (options.palette == 0) base else with(accents) {
        fun tint(amount: Float) = androidx.compose.ui.graphics.lerp(surface, primary, amount)
        val subtle = tint(if (dark) .14f else .09f)
        copy(
            secondary = primary, onSecondary = onPrimary,
            secondaryContainer = subtle, onSecondaryContainer = onPrimaryContainer,
            surfaceVariant = subtle, onSurfaceVariant = androidx.compose.ui.graphics.lerp(onSurface, surface, .22f),
            surfaceContainerLowest = background, surfaceContainerLow = surface,
            surfaceContainer = tint(.045f), surfaceContainerHigh = tint(.07f),
            surfaceContainerHighest = subtle, surfaceTint = primary,
            outlineVariant = tint(if (dark) .24f else .18f),
            inversePrimary = onPrimary, inverseSurface = onSurface, inverseOnSurface = surface
        )
    }
    val density = LocalDensity.current
    MaterialTheme(colorScheme = palette, typography = AppType, shapes = AppShapes) {
        CompositionLocalProvider(LocalContentColor provides palette.onBackground,
            LocalDensity provides if (options.large) Density(density.density, density.fontScale * 1.15f) else density,
            content = content)
    }
}
