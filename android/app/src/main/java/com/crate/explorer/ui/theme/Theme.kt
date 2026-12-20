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

enum class Appearance { System, Dark, Light, Black, Dynamic }

@Immutable
data class CrateColors(
    val isDark: Boolean,
    val toolbar: Color,
    val breadcrumb: Color,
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
    val onAccent: Color,
    val secondary: Color,
    val accentSoft: Color,
    val accentBorder: Color,
    val danger: Color,
    val dangerSoft: Color,
)

private val DarkCrateColors = CrateColors(
    isDark = true,
    toolbar = Color(0xFF303942),
    breadcrumb = Color(0xFF252D35),
    shell = Color(0xFF161719),
    frame = Color(0xFF1C1E21),
    surface = Color(0xFF202225),
    elevated = Color(0xFF282B2F),
    input = Color(0xFF1A1C1F),
    border = Color(0xFF3A3E44),
    divider = Color(0xFF303339),
    text = Color(0xFFECEDEF),
    muted = Color(0xFFB0B4BA),
    faint = Color(0xFF9399A1),
    accent = Color(0xFFA1B4C3),
    onAccent = Color(0xFF1D252C),
    secondary = Color(0xFFA7B8CD),
    accentSoft = Color(0x23A1B4C3),
    accentBorder = Color(0x70A1B4C3),
    danger = Color(0xFFD5A0A0),
    dangerSoft = Color(0x22D5A0A0),
)

private val LightCrateColors = CrateColors(
    isDark = false,
    toolbar = Color(0xFF526475),
    breadcrumb = Color(0xFF465868),
    shell = Color(0xFFECEDEF),
    frame = Color(0xFFF6F6F7),
    surface = Color.White,
    elevated = Color(0xFFF4F5F6),
    input = Color.White,
    border = Color(0xFFC9CDD2),
    divider = Color(0xFFE1E3E6),
    text = Color(0xFF202328),
    muted = Color(0xFF505861),
    faint = Color(0xFF656D75),
    accent = Color(0xFF4C6479),
    onAccent = Color.White,
    secondary = Color(0xFF506B88),
    accentSoft = Color(0x184C6479),
    accentBorder = Color(0x644C6479),
    danger = Color(0xFFA0444A),
    dangerSoft = Color(0x18A0444A),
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

private val SlateShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun CrateTheme(
    appearance: Appearance = Appearance.System,
    content: @Composable () -> Unit
) {
    val darkTheme = when (appearance) {
        Appearance.Dark, Appearance.Black -> true
        Appearance.Light -> false
        else -> isSystemInDarkTheme()
    }
    val view = LocalView.current
    val base = if (darkTheme) DarkCrateColors else LightCrateColors
    val dynamic = if (appearance == Appearance.Dynamic && android.os.Build.VERSION.SDK_INT >= 31) {
        if (darkTheme) androidx.compose.material3.dynamicDarkColorScheme(view.context)
        else androidx.compose.material3.dynamicLightColorScheme(view.context)
    } else null
    val crateColors = when {
        dynamic != null -> base.copy(
            toolbar = if (darkTheme) dynamic.primaryContainer else dynamic.primary,
            breadcrumb = if (darkTheme) dynamic.surfaceContainerHighest else dynamic.secondary,
            shell = dynamic.background, frame = dynamic.surfaceContainerLow,
            surface = dynamic.surface, elevated = dynamic.surfaceContainerHigh,
            text = dynamic.onSurface, muted = dynamic.onSurfaceVariant, faint = dynamic.onSurfaceVariant,
            input = dynamic.surfaceContainerLowest, border = dynamic.outlineVariant,
            divider = dynamic.outlineVariant, accent = dynamic.primary, onAccent = dynamic.onPrimary,
            secondary = dynamic.tertiary, accentSoft = dynamic.primary.copy(alpha = .13f),
            accentBorder = dynamic.primary.copy(alpha = .45f), danger = dynamic.error,
        )
        appearance == Appearance.Black -> base.copy(
            toolbar = Color.Black, breadcrumb = Color(0xFF141414),
            shell = Color.Black, frame = Color.Black, surface = Color.Black,
            input = Color.Black, elevated = Color(0xFF151618)
        )
        else -> base
    }
    val palette = with(crateColors) {
        (if (darkTheme) darkColorScheme() else lightColorScheme()).copy(
            primary = accent, onPrimary = onAccent,
            primaryContainer = elevated, onPrimaryContainer = accent,
            secondary = secondary, onSecondary = shell, secondaryContainer = elevated,
            onSecondaryContainer = accent, tertiary = secondary, onTertiary = shell,
            tertiaryContainer = elevated, onTertiaryContainer = text,
            background = shell, onBackground = text,
            surface = surface, onSurface = text, surfaceVariant = elevated,
            onSurfaceVariant = muted, surfaceContainer = frame, surfaceContainerLow = shell,
            surfaceContainerHigh = elevated, surfaceContainerHighest = elevated,
            surfaceContainerLowest = shell, surfaceBright = elevated, surfaceDim = shell,
            outline = border, outlineVariant = divider, error = danger, onError = onAccent,
            errorContainer = dangerSoft, onErrorContainer = danger,
            inverseSurface = text, inverseOnSurface = shell, inversePrimary = shell,
            surfaceTint = accent,
        )
    }
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val insets = WindowCompat.getInsetsController(window, view)
            insets.isAppearanceLightStatusBars = false
            insets.isAppearanceLightNavigationBars = !darkTheme
        }
    }
    CompositionLocalProvider(LocalCrateColors provides crateColors) {
        MaterialTheme(
            colorScheme = palette,
            shapes = SlateShapes,
            content = content
        )
    }
}
