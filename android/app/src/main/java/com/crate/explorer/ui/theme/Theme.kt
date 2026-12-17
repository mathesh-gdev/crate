package com.crate.explorer.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Shapes
import androidx.compose.material3.TextFieldColors
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

val CrateOrange = Color(0xFFEA580C)
val CarbonGraphite = Color(0xFF18181B)
val CarbonSurface = Color(0xFF202025)
val CarbonBorder = Color(0xFF2A2A30)
val CrispOffWhite = Color(0xFFF4F4F5)
val LightCard = Color(0xFFFFFFFF)
val MutedZinc = Color(0xFFA1A1AA)
val MutedSlate = Color(0xFF52525B)

@Immutable
data class CrateColors(
    val isDark: Boolean,
    val shell: Color,
    val frame: Color,
    val surface: Color,
    val elevated: Color,
    val input: Color,
    val border: Color,
    val divider: Color,
    val text: Color,
    val muted: Color,
    val faint: Color,
    val accent: Color,
    val accentSoft: Color,
    val accentBorder: Color,
    val danger: Color,
    val dangerSoft: Color,
)

private val DarkCrateColors = CrateColors(
    isDark = true,
    shell = Color(0xFF0F0F12),
    frame = Color(0xFF141417),
    surface = Color(0xFF18181B),
    elevated = Color(0xFF202025),
    input = Color(0xFF111114),
    border = Color(0xFF2A2A30),
    divider = Color(0xFF232329),
    text = Color(0xFFF4F4F5),
    muted = Color(0xFFA1A1AA),
    faint = Color(0xFF71717A),
    accent = Color(0xFFEA580C),
    accentSoft = Color(0x24EA580C),
    accentBorder = Color(0x80EA580C),
    danger = Color(0xFFEF4444),
    dangerSoft = Color(0x22EF4444),
)

private val LightCrateColors = CrateColors(
    isDark = false,
    shell = Color(0xFFE4E4E7),
    frame = Color(0xFFECECEF),
    surface = Color(0xFFF4F4F5),
    elevated = Color(0xFFFFFFFF),
    input = Color(0xFFFFFFFF),
    border = Color(0xFFD4D4D8),
    divider = Color(0xFFE4E4E7),
    text = Color(0xFF18181B),
    muted = Color(0xFF52525B),
    faint = Color(0xFF71717A),
    accent = Color(0xFFEA580C),
    accentSoft = Color(0x18EA580C),
    accentBorder = Color(0x70EA580C),
    danger = Color(0xFFDC2626),
    dangerSoft = Color(0x18DC2626),
)

val LocalCrateColors = staticCompositionLocalOf { DarkCrateColors }

object CrateThemeTokens {
    val colors: CrateColors
        @Composable
        @ReadOnlyComposable
        get() = LocalCrateColors.current
}

@Composable
fun crateTextFieldColors(colors: CrateColors = LocalCrateColors.current): TextFieldColors =
    OutlinedTextFieldDefaults.colors(
        focusedTextColor = colors.text,
        unfocusedTextColor = colors.text,
        focusedContainerColor = colors.input,
        unfocusedContainerColor = colors.input,
        focusedBorderColor = colors.accent,
        unfocusedBorderColor = colors.border,
        focusedLabelColor = colors.accent,
        unfocusedLabelColor = colors.muted,
        focusedPlaceholderColor = colors.faint,
        unfocusedPlaceholderColor = colors.faint,
        cursorColor = colors.accent,
    )

private val DarkPalette = darkColorScheme(
    primary = DarkCrateColors.accent,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF33180A),
    onPrimaryContainer = Color(0xFFFDBA74),
    secondary = Color(0xFFFB923C),
    onSecondary = DarkCrateColors.shell,
    background = DarkCrateColors.shell,
    onBackground = DarkCrateColors.text,
    surface = DarkCrateColors.surface,
    onSurface = DarkCrateColors.text,
    surfaceVariant = DarkCrateColors.elevated,
    onSurfaceVariant = DarkCrateColors.muted,
    surfaceContainer = DarkCrateColors.frame,
    surfaceContainerLow = DarkCrateColors.shell,
    surfaceContainerHigh = DarkCrateColors.elevated,
    surfaceContainerHighest = DarkCrateColors.elevated,
    outline = DarkCrateColors.border,
    outlineVariant = DarkCrateColors.divider,
    error = DarkCrateColors.danger,
    onError = Color.White,
)

private val LightPalette = lightColorScheme(
    primary = LightCrateColors.accent,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFEDD5),
    onPrimaryContainer = Color(0xFF7C2D12),
    secondary = Color(0xFFC2410C),
    onSecondary = Color.White,
    background = LightCrateColors.shell,
    onBackground = LightCrateColors.text,
    surface = LightCrateColors.surface,
    onSurface = LightCrateColors.text,
    surfaceVariant = LightCrateColors.elevated,
    onSurfaceVariant = LightCrateColors.muted,
    surfaceContainer = LightCrateColors.frame,
    surfaceContainerLow = LightCrateColors.shell,
    surfaceContainerHigh = LightCrateColors.elevated,
    surfaceContainerHighest = LightCrateColors.elevated,
    outline = LightCrateColors.border,
    outlineVariant = LightCrateColors.divider,
    error = LightCrateColors.danger,
    onError = Color.White,
)

private val WorkbenchShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(4.dp),
    medium = RoundedCornerShape(6.dp),
    large = RoundedCornerShape(6.dp),
    extraLarge = RoundedCornerShape(8.dp),
)

@Composable
fun CrateTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val crateColors = if (darkTheme) DarkCrateColors else LightCrateColors
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val insets = WindowCompat.getInsetsController(window, view)
            insets.isAppearanceLightStatusBars = !darkTheme
            insets.isAppearanceLightNavigationBars = !darkTheme
        }
    }
    CompositionLocalProvider(LocalCrateColors provides crateColors) {
        MaterialTheme(
            colorScheme = if (darkTheme) DarkPalette else LightPalette,
            shapes = WorkbenchShapes,
            content = content
        )
    }
}
