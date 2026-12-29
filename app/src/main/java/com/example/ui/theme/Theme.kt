package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.data.model.ThemeMode

@Immutable
data class VaultExtendedColors(
    val border: Color,
    val warning: Color,
    val warningContainer: Color,
    val cyan: Color,
    val cyanContainer: Color,
    val limeContainer: Color,
    val errorContainerSoft: Color,
    val subtleText: Color
)

private val DarkExtended = VaultExtendedColors(
    border = VaultBorder,
    warning = SignalAmber,
    warningContainer = SignalAmberDark,
    cyan = ElectricCyan,
    cyanContainer = ElectricCyanDark,
    limeContainer = VoltLimeDark,
    errorContainerSoft = SignalCoralDark,
    subtleText = InkSubtle
)

private val LightExtended = VaultExtendedColors(
    border = DaylightBorder,
    warning = Color(0xFFB36200),
    warningContainer = Color(0xFFFFF0DB),
    cyan = DaylightSecondary,
    cyanContainer = Color(0xFFD9F2FA),
    limeContainer = Color(0xFFE5F6CC),
    errorContainerSoft = Color(0xFFFFE5E5),
    subtleText = Color(0xFF707E90)
)

val LocalVaultColors = staticCompositionLocalOf { DarkExtended }

private val VaultDarkColorScheme = darkColorScheme(
    primary = VoltLime,
    onPrimary = Color(0xFF101904),
    primaryContainer = VoltLimeDark,
    onPrimaryContainer = VoltLime,
    secondary = ElectricCyan,
    onSecondary = Color(0xFF041A22),
    secondaryContainer = ElectricCyanDark,
    onSecondaryContainer = ElectricCyan,
    tertiary = SignalAmber,
    onTertiary = Color(0xFF221502),
    tertiaryContainer = SignalAmberDark,
    onTertiaryContainer = SignalAmber,
    background = VaultObsidian,
    onBackground = InkLight,
    surface = VaultSurface,
    onSurface = InkLight,
    surfaceVariant = VaultSurfaceElevated,
    onSurfaceVariant = InkMuted,
    surfaceContainerLowest = VaultObsidian,
    surfaceContainerLow = VaultSurface,
    surfaceContainer = VaultSurfaceElevated,
    surfaceContainerHigh = VaultSurfaceHigh,
    outline = VaultBorder,
    outlineVariant = VaultSurfaceHigh,
    error = SignalCoral,
    onError = Color(0xFF280507),
    errorContainer = SignalCoralDark,
    onErrorContainer = SignalCoral
)

private val VaultLightColorScheme = lightColorScheme(
    primary = DaylightPrimary,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE3F5C7),
    onPrimaryContainer = Color(0xFF1D4000),
    secondary = DaylightSecondary,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD5F0F9),
    onSecondaryContainer = Color(0xFF003B4F),
    tertiary = Color(0xFFB36200),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFEFDA),
    onTertiaryContainer = Color(0xFF5A2F00),
    background = DaylightCanvas,
    onBackground = DaylightInk,
    surface = DaylightSurface,
    onSurface = DaylightInk,
    surfaceVariant = DaylightSurfaceElevated,
    onSurfaceVariant = DaylightMuted,
    outline = DaylightBorder,
    error = Color(0xFFC93030),
    onError = Color.White,
    errorContainer = Color(0xFFFFE5E5),
    onErrorContainer = Color(0xFF6B1010)
)

private val VaultShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun TurnipVaultTheme(
    themeMode: ThemeMode = ThemeMode.AMOLED_DARK,
    content: @Composable () -> Unit
) {
    val useDark = when (themeMode) {
        ThemeMode.AMOLED_DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val colors = if (useDark) VaultDarkColorScheme else VaultLightColorScheme
    val extended = if (useDark) DarkExtended else LightExtended

    CompositionLocalProvider(LocalVaultColors provides extended) {
        MaterialTheme(
            colorScheme = colors,
            typography = AppTypography,
            shapes = VaultShapes,
            content = content
        )
    }
}
