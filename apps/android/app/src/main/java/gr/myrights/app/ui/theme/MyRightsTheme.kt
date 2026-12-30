package gr.myrights.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import gr.myrights.app.ui.ReadingSize
import gr.myrights.app.ui.LocalOptions
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.LineBreak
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

// Balance headings and button labels. Editable text keeps Android's fast simple break strategy.
private fun heading(size: Int, line: Int, weight: FontWeight, tracking: Double = 0.0) =
    type(size, line, weight, tracking).copy(lineBreak = LineBreak.Heading)

// Keep controls lighter than page headings. Text stays in sp so Android
// can apply its nonlinear scaling without shrinking labels to fit a row.
private val StandardType = Typography(
    headlineLarge = heading(22, 28, FontWeight.Medium, -0.15),
    headlineMedium = heading(20, 26, FontWeight.Medium, -0.1),
    headlineSmall = heading(18, 24, FontWeight.Medium),
    titleLarge = heading(17, 24, FontWeight.SemiBold),
    titleMedium = heading(15, 21, FontWeight.Medium),
    titleSmall = heading(14, 20, FontWeight.Medium),
    bodyLarge = type(15, 22, FontWeight.Normal),
    bodyMedium = type(14, 20, FontWeight.Normal),
    bodySmall = type(13, 18, FontWeight.Normal),
    labelLarge = heading(14, 20, FontWeight.Medium),
    labelMedium = type(13, 18, FontWeight.Medium),
    labelSmall = type(12, 16, FontWeight.Medium)
)

// Adjust the text roles, never the device density. Small labels keep a
// 12 sp baseline in the compact setting. There is no upper font-scale cap.
private val CompactType = StandardType.copy(
    headlineLarge = heading(20, 26, FontWeight.Medium),
    headlineMedium = heading(18, 24, FontWeight.Medium),
    headlineSmall = heading(17, 22, FontWeight.Medium),
    titleLarge = heading(16, 22, FontWeight.SemiBold),
    titleMedium = heading(14, 20, FontWeight.Medium),
    titleSmall = heading(13, 18, FontWeight.Medium),
    bodyLarge = type(14, 20, FontWeight.Normal),
    bodyMedium = type(13, 19, FontWeight.Normal),
    bodySmall = type(12, 17, FontWeight.Normal),
    labelLarge = heading(13, 18, FontWeight.Medium),
    labelMedium = type(12, 16, FontWeight.Medium)
)

private val LargeType = StandardType.copy(
    headlineLarge = heading(26, 34, FontWeight.Medium),
    headlineMedium = heading(24, 32, FontWeight.Medium),
    headlineSmall = heading(22, 28, FontWeight.Medium),
    titleLarge = heading(20, 28, FontWeight.SemiBold),
    titleMedium = heading(18, 26, FontWeight.Medium),
    titleSmall = heading(16, 24, FontWeight.Medium),
    bodyLarge = type(18, 26, FontWeight.Normal),
    bodyMedium = type(16, 24, FontWeight.Normal),
    bodySmall = type(15, 22, FontWeight.Normal),
    labelLarge = heading(16, 22, FontWeight.Medium),
    labelMedium = type(15, 20, FontWeight.Medium),
    labelSmall = type(14, 20, FontWeight.Medium)
)

internal fun typographyFor(size: ReadingSize) = when (size) {
    ReadingSize.Compact -> CompactType
    ReadingSize.Standard -> StandardType
    ReadingSize.Large -> LargeType
}

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp), small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp), large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(26.dp)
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
    MaterialTheme(colorScheme = palette, typography = typographyFor(options.readingSize), shapes = AppShapes) {
        CompositionLocalProvider(LocalContentColor provides palette.onBackground, content = content)
    }
}
