package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp

private val AuraDarkColorScheme = darkColorScheme(
    primary = GoldenSunPrimary,
    onPrimary = GoldenSunOnPrimary,
    primaryContainer = GoldenSunContainer,
    onPrimaryContainer = GoldenSunOnContainer,
    secondary = SageMistSecondary,
    onSecondary = SageMistOnSecondary,
    secondaryContainer = SageMistContainer,
    onSecondaryContainer = SageMistOnContainer,
    tertiary = DawnCoralTertiary,
    onTertiary = DawnCoralOnTertiary,
    background = ForestObsidian,
    onBackground = IvoryText,
    surface = DeepMossSurface,
    onSurface = IvoryText,
    surfaceVariant = ElevatedPineCard,
    onSurfaceVariant = MutedSageText,
    outline = MistOutline,
    outlineVariant = ElevatedPineCard,
    error = ErrorCoral,
    onError = OnErrorCoral
)

private val AuraLightColorScheme = lightColorScheme(
    primary = LightForestPrimary,
    onPrimary = LightSurfaceCard,
    secondary = LightAmberSecondary,
    onSecondary = LightSurfaceCard,
    background = LightMistBackground,
    onBackground = LightInkText,
    surface = LightSurfaceCard,
    onSurface = LightInkText,
    onSurfaceVariant = LightMutedText
)

val AuraShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun AuraHudTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) AuraDarkColorScheme else AuraLightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = AuraTypography,
        shapes = AuraShapes,
        content = content
    )
}
