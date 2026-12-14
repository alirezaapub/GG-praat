package com.example.ui.theme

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

@Immutable
data class AcousticColors(
    val waveform: Color,
    val pitch: Color,
    val formant: Color,
    val intensity: Color,
    val pulse: Color,
    val tierAccent: Color,
    val tierSurface: Color,
    val selectionFill: Color,
    val cursor: Color,
    val playhead: Color,
    val gridLine: Color,
    val zeroCross: Color,
    val canvasBackground: Color
)

val LightAcousticColors = AcousticColors(
    waveform = WaveformLight,
    pitch = PitchCyan,
    formant = FormantCrimson,
    intensity = IntensityAmber,
    pulse = PulseEmerald,
    tierAccent = TierViolet,
    tierSurface = Color(0xFFF5F7FF),
    selectionFill = SelectionHighlightLight,
    cursor = CursorRed,
    playhead = PlayheadEmerald,
    gridLine = GridLineLight,
    zeroCross = ZeroCrossGray,
    canvasBackground = LabSurface
)

val DarkAcousticColors = AcousticColors(
    waveform = WaveformDark,
    pitch = PitchCyanDark,
    formant = FormantCrimsonDark,
    intensity = IntensityAmberDark,
    pulse = PulseEmeraldDark,
    tierAccent = TierVioletDark,
    tierSurface = Color(0xFF172033),
    selectionFill = SelectionHighlightDark,
    cursor = Color(0xFFFB7185),
    playhead = PlayheadEmerald,
    gridLine = GridLineDark,
    zeroCross = Color(0xFF475569),
    canvasBackground = DarkLabSurface
)

val LocalAcousticColors = staticCompositionLocalOf { LightAcousticColors }

private val PraatLightColorScheme = lightColorScheme(
    primary = CobaltPrimary,
    onPrimary = Color.White,
    primaryContainer = CobaltContainer,
    onPrimaryContainer = OnCobaltContainer,
    secondary = TealSecondary,
    onSecondary = Color.White,
    secondaryContainer = TealContainer,
    onSecondaryContainer = OnTealContainer,
    tertiary = IndigoTertiary,
    onTertiary = Color.White,
    tertiaryContainer = IndigoContainer,
    onTertiaryContainer = OnIndigoContainer,
    background = LabAlabaster,
    onBackground = LabInk,
    surface = LabSurface,
    onSurface = LabInk,
    surfaceVariant = LabSurfaceVariant,
    onSurfaceVariant = LabInkMuted,
    outline = LabBorder,
    outlineVariant = LabBorder,
    error = ErrorCrimson,
    onError = Color.White,
    errorContainer = ErrorContainerLight,
    onErrorContainer = Color(0xFF7F1D1D)
)

private val PraatDarkColorScheme = darkColorScheme(
    primary = DarkCobaltPrimary,
    onPrimary = Color(0xFF082F49),
    primaryContainer = DarkCobaltContainer,
    onPrimaryContainer = Color(0xFFDBEAFE),
    secondary = Color(0xFF2DD4BF),
    onSecondary = Color(0xFF042F2E),
    secondaryContainer = Color(0xFF115E59),
    onSecondaryContainer = Color(0xFFCCFBF1),
    tertiary = TierVioletDark,
    onTertiary = Color(0xFF1E1B4B),
    tertiaryContainer = Color(0xFF312E81),
    onTertiaryContainer = Color(0xFFE0E7FF),
    background = DarkLabCanvas,
    onBackground = DarkLabInk,
    surface = DarkLabSurface,
    onSurface = DarkLabInk,
    surfaceVariant = DarkLabSurfaceVariant,
    onSurfaceVariant = DarkLabInkMuted,
    outline = DarkLabBorder,
    outlineVariant = DarkLabBorder,
    error = Color(0xFFF87171),
    onError = Color(0xFF450A0A)
)

val PraatShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun PraatStudioTheme(
    darkTheme: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) PraatDarkColorScheme else PraatLightColorScheme
    val acousticColors = if (darkTheme) DarkAcousticColors else LightAcousticColors

    CompositionLocalProvider(LocalAcousticColors provides acousticColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = PraatTypography,
            shapes = PraatShapes,
            content = content
        )
    }
}
