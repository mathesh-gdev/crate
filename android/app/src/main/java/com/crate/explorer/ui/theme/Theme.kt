package com.crate.explorer.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

val CrateOrange = Color(0xFFEA580C)
val CarbonGraphite = Color(0xFF18181B)
val CarbonSurface = Color(0xFF27272A)
val CarbonBorder = Color(0xFF3F3F46)
val CrispOffWhite = Color(0xFFF4F4F5)
val LightCard = Color(0xFFFFFFFF)
val MutedZinc = Color(0xFFA1A1AA)
val MutedSlate = Color(0xFF52525B)

private val DarkPalette = darkColorScheme(
    primary = CrateOrange,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF431407),
    onPrimaryContainer = Color(0xFFFDBA74),
    secondary = Color(0xFFFB923C),
    onSecondary = CarbonGraphite,
    background = CarbonGraphite,
    onBackground = CrispOffWhite,
    surface = CarbonGraphite,
    onSurface = CrispOffWhite,
    surfaceVariant = CarbonSurface,
    onSurfaceVariant = MutedZinc,
    outline = CarbonBorder,
    error = Color(0xFFEF4444),
    onError = Color.White,
)

private val LightPalette = lightColorScheme(
    primary = CrateOrange,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFEDD5),
    onPrimaryContainer = Color(0xFF7C2D12),
    secondary = Color(0xFFC2410C),
    onSecondary = Color.White,
    background = CrispOffWhite,
    onBackground = CarbonGraphite,
    surface = LightCard,
    onSurface = CarbonGraphite,
    surfaceVariant = Color(0xFFE4E4E7),
    onSurfaceVariant = MutedSlate,
    outline = Color(0xFFD4D4D8),
    error = Color(0xFFDC2626),
    onError = Color.White,
)

@Composable
fun CrateTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val insets = WindowCompat.getInsetsController(window, view)
            insets.isAppearanceLightStatusBars = !darkTheme
            insets.isAppearanceLightNavigationBars = !darkTheme
        }
    }
    MaterialTheme(
        colorScheme = if (darkTheme) DarkPalette else LightPalette,
        content = content
    )
}
