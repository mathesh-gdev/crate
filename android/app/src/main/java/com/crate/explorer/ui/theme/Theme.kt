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
    toolbar = Color(0xFF154D50),
    breadcrumb = Color(0xFF103C40),
    shell = Color(0xFF0B1110),
    frame = Color(0xFF101A18),
    surface = Color(0xFF121E1B),
    elevated = Color(0xFF182522),
    input = Color(0xFF0B1512),
    border = Color(0xFF2E443E),
    divider = Color(0xFF23342F),
    text = Color(0xFFEDF7F3),
    muted = Color(0xFFA5BDB5),
    faint = Color(0xFF859F96),
    accent = Color(0xFF38E8AE),
    onAccent = Color(0xFF03291E),
    secondary = Color(0xFF82C2FF),
    accentSoft = Color(0x2338E8AE),
    accentBorder = Color(0x7038E8AE),
    danger = Color(0xFFFF938F),
    dangerSoft = Color(0x22FF938F),
)

private val LightCrateColors = CrateColors(
    isDark = false,
    toolbar = Color(0xFF007E86),
    breadcrumb = Color(0xFF00686F),
    shell = Color(0xFFEAF3EF),
    frame = Color(0xFFF5FAF8),
    surface = Color.White,
    elevated = Color(0xFFF3F9F6),
    input = Color.White,
    border = Color(0xFFC2D7CF),
    divider = Color(0xFFDFEBE6),
    text = Color(0xFF10251F),
    muted = Color(0xFF415F54),
    faint = Color(0xFF546F65),
    accent = Color(0xFF006B50),
    onAccent = Color.White,
    secondary = Color(0xFF235F9C),
    accentSoft = Color(0x1800916A),
    accentBorder = Color(0x64006B50),
    danger = Color(0xFFAC2731),
    dangerSoft = Color(0x18AC2731),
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

private val CarbonShapes = Shapes(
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
            input = Color.Black, elevated = Color(0xFF101614)
        )
        else -> base
    }
    val palette = with(crateColors) {
        (if (darkTheme) darkColorScheme() else lightColorScheme()).copy(
            primary = accent, onPrimary = onAccent,
            primaryContainer = elevated, onPrimaryContainer = accent,
            secondary = secondary, onSecondary = shell, secondaryContainer = elevated,
            onSecondaryContainer = accent, background = shell, onBackground = text,
            surface = surface, onSurface = text, surfaceVariant = elevated,
            onSurfaceVariant = muted, surfaceContainer = frame, surfaceContainerLow = shell,
            surfaceContainerHigh = elevated, surfaceContainerHighest = elevated,
            outline = border, outlineVariant = divider, error = danger, onError = onAccent,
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
            shapes = CarbonShapes,
            content = content
        )
    }
}
