package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val PulseDarkColorScheme = darkColorScheme(
    primary = ElectricCyan,
    onPrimary = VoidObsidian,
    primaryContainer = CyanMuted,
    onPrimaryContainer = TextPrimary,
    secondary = EmeraldPulse,
    onSecondary = VoidObsidian,
    secondaryContainer = MintMuted,
    onSecondaryContainer = TextPrimary,
    tertiary = IndigoAura,
    onTertiary = TextPrimary,
    tertiaryContainer = IndigoDeep,
    onTertiaryContainer = TextPrimary,
    background = VoidObsidian,
    onBackground = TextPrimary,
    surface = DeepSlate,
    onSurface = TextPrimary,
    surfaceVariant = ElevatedSlate,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = VoidObsidian,
    surfaceContainerLow = DeepSlate,
    surfaceContainer = ElevatedSlate,
    surfaceContainerHigh = GlassCard,
    outline = OutlineSubtle,
    outlineVariant = OutlineSubtle.copy(alpha = 0.5f),
    error = CoralAlert,
    onError = VoidObsidian,
    errorContainer = CoralContainer,
    onErrorContainer = TextPrimary
)

private val PulseLightColorScheme = lightColorScheme(
    primary = LightCyanPrimary,
    onPrimary = LightSurface,
    primaryContainer = ColorTokens.LightCyanContainer,
    onPrimaryContainer = LightTextPrimary,
    secondary = LightEmeraldSecondary,
    onSecondary = LightSurface,
    background = LightCloudBg,
    onBackground = LightTextPrimary,
    surface = LightSurface,
    onSurface = LightTextPrimary,
    surfaceVariant = LightElevated,
    onSurfaceVariant = LightTextSecondary,
    error = CoralAlert,
    onError = LightSurface
)

private object ColorTokens {
    val LightCyanContainer = androidx.compose.ui.graphics.Color(0xFFC8F3FA)
}

val PulseShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun PulseVoiceTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) PulseDarkColorScheme else PulseLightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = PulseTypography,
        shapes = PulseShapes,
        content = content
    )
}
