package group.grafica.shakelight.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val DarkColors = darkColorScheme(
    primary = Color(Palette.Dark.PRIMARY),
    onPrimary = Color(Palette.Dark.ON_PRIMARY),
    background = Color(Palette.Dark.BACKGROUND),
    onBackground = Color(Palette.Dark.ON_BACKGROUND),
    surface = Color(Palette.Dark.SURFACE),
    onSurface = Color(Palette.Dark.ON_BACKGROUND),
    surfaceContainerHighest = Color(Palette.Dark.SURFACE),
    onSurfaceVariant = Color(Palette.Dark.MUTED),
    outline = Color(Palette.Dark.OUTLINE),
)

private val LightColors = lightColorScheme(
    primary = Color(Palette.Light.PRIMARY),
    onPrimary = Color(Palette.Light.ON_PRIMARY),
    background = Color(Palette.Light.BACKGROUND),
    onBackground = Color(Palette.Light.ON_BACKGROUND),
    surface = Color(Palette.Light.SURFACE),
    onSurface = Color(Palette.Light.ON_BACKGROUND),
    surfaceContainerHighest = Color(Palette.Light.SURFACE),
    onSurfaceVariant = Color(Palette.Light.MUTED),
    outline = Color(Palette.Light.OUTLINE),
)

/** Fixed colours, not dynamic colour, so every pair is the one the contrast test checked. */
@Composable
fun ShakeLightTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (dark) DarkColors else LightColors, content = content)
}
