package gr.myrights.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val AegeanNavy = Color(0xFF0D2B4E)
val HellenicBlue = Color(0xFF1B5E9E)
val ProGold = Color(0xFFC8962E)
val EmergencyRed = Color(0xFFB3261E)
val SurfaceLight = Color(0xFFF6F8FB)

private val LightColors = lightColorScheme(
    primary = AegeanNavy,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD6E4F5),
    onPrimaryContainer = AegeanNavy,
    secondary = HellenicBlue,
    onSecondary = Color.White,
    tertiary = ProGold,
    error = EmergencyRed,
    background = SurfaceLight,
    surface = Color.White
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF8EC0F2),
    onPrimary = Color(0xFF08203A),
    secondary = Color(0xFF6AA6E0),
    tertiary = Color(0xFFE5B852),
    error = Color(0xFFF2B8B5),
    background = Color(0xFF0E151E),
    surface = Color(0xFF16202C)
)

@Composable
fun MyRightsTheme(darkTheme: Boolean = false, content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        content = content
    )
}
