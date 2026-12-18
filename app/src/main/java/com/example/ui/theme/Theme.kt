package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.core.YamiAccentTheme

data class YamiThemeExtras(
    val accentTheme: YamiAccentTheme = YamiAccentTheme.CYAN,
    val outgoingBubbleStart: Color = YamiOutgoingBubbleStart,
    val outgoingBubbleEnd: Color = YamiOutgoingBubbleEnd,
)

val LocalYamiThemeExtras = staticCompositionLocalOf { YamiThemeExtras() }

private fun buildYamiColorScheme(accentTheme: YamiAccentTheme): ColorScheme {
    return when (accentTheme) {
        YamiAccentTheme.EMERALD -> darkColorScheme(
            primary = YamiEmeraldPrimary,
            onPrimary = Color.White,
            primaryContainer = YamiEmeraldContainer,
            onPrimaryContainer = YamiTextPrimary,
            secondary = YamiEmeraldDeep,
            onSecondary = Color.White,
            secondaryContainer = YamiSurfaceElevated,
            onSecondaryContainer = YamiTextPrimary,
            tertiary = YamiVioletAi,
            onTertiary = Color.White,
            tertiaryContainer = YamiVioletContainer,
            onTertiaryContainer = YamiTextPrimary,
            background = YamiBackground,
            onBackground = YamiTextPrimary,
            surface = YamiSurface,
            onSurface = YamiTextPrimary,
            surfaceVariant = YamiSurfaceElevated,
            onSurfaceVariant = YamiTextSecondary,
            surfaceContainerLowest = YamiBackground,
            surfaceContainerLow = YamiSurface,
            surfaceContainer = YamiSurfaceElevated,
            surfaceContainerHigh = YamiSurfaceHighest,
            outline = YamiDivider,
            outlineVariant = YamiDivider,
            error = YamiErrorRed,
            onError = Color.White,
        )

        YamiAccentTheme.GOLD -> darkColorScheme(
            primary = YamiGoldPrimary,
            onPrimary = Color(0xFF1A1200),
            primaryContainer = YamiGoldContainer,
            onPrimaryContainer = YamiTextPrimary,
            secondary = YamiGoldDeep,
            onSecondary = Color.White,
            secondaryContainer = YamiSurfaceElevated,
            onSecondaryContainer = YamiTextPrimary,
            tertiary = YamiVioletAi,
            onTertiary = Color.White,
            tertiaryContainer = YamiVioletContainer,
            onTertiaryContainer = YamiTextPrimary,
            background = YamiBackground,
            onBackground = YamiTextPrimary,
            surface = YamiSurface,
            onSurface = YamiTextPrimary,
            surfaceVariant = YamiSurfaceElevated,
            onSurfaceVariant = YamiTextSecondary,
            surfaceContainerLowest = YamiBackground,
            surfaceContainerLow = YamiSurface,
            surfaceContainer = YamiSurfaceElevated,
            surfaceContainerHigh = YamiSurfaceHighest,
            outline = YamiDivider,
            outlineVariant = YamiDivider,
            error = YamiErrorRed,
            onError = Color.White,
        )

        YamiAccentTheme.CORAL -> darkColorScheme(
            primary = YamiCoralPrimary,
            onPrimary = Color.White,
            primaryContainer = YamiCoralContainer,
            onPrimaryContainer = YamiTextPrimary,
            secondary = YamiCoralDeep,
            onSecondary = Color.White,
            secondaryContainer = YamiSurfaceElevated,
            onSecondaryContainer = YamiTextPrimary,
            tertiary = YamiVioletAi,
            onTertiary = Color.White,
            tertiaryContainer = YamiVioletContainer,
            onTertiaryContainer = YamiTextPrimary,
            background = YamiBackground,
            onBackground = YamiTextPrimary,
            surface = YamiSurface,
            onSurface = YamiTextPrimary,
            surfaceVariant = YamiSurfaceElevated,
            onSurfaceVariant = YamiTextSecondary,
            surfaceContainerLowest = YamiBackground,
            surfaceContainerLow = YamiSurface,
            surfaceContainer = YamiSurfaceElevated,
            surfaceContainerHigh = YamiSurfaceHighest,
            outline = YamiDivider,
            outlineVariant = YamiDivider,
            error = YamiErrorRed,
            onError = Color.White,
        )

        YamiAccentTheme.CYAN -> darkColorScheme(
            primary = YamiCyanPrimary,
            onPrimary = YamiOnCyan,
            primaryContainer = YamiCyanContainer,
            onPrimaryContainer = YamiTextPrimary,
            secondary = YamiCyanDeep,
            onSecondary = YamiOnCyan,
            secondaryContainer = YamiSurfaceElevated,
            onSecondaryContainer = YamiTextPrimary,
            tertiary = YamiVioletAi,
            onTertiary = YamiOnCyan,
            tertiaryContainer = YamiVioletContainer,
            onTertiaryContainer = YamiTextPrimary,
            background = YamiBackground,
            onBackground = YamiTextPrimary,
            surface = YamiSurface,
            onSurface = YamiTextPrimary,
            surfaceVariant = YamiSurfaceElevated,
            onSurfaceVariant = YamiTextSecondary,
            surfaceContainerLowest = YamiBackground,
            surfaceContainerLow = YamiSurface,
            surfaceContainer = YamiSurfaceElevated,
            surfaceContainerHigh = YamiSurfaceHighest,
            outline = YamiDivider,
            outlineVariant = YamiDivider,
            error = YamiErrorRed,
            onError = YamiOnCyan,
        )
    }
}

val YamiShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

@Composable
fun YamiTheme(
    accentTheme: YamiAccentTheme = YamiAccentTheme.CYAN,
    content: @Composable () -> Unit,
) {
    val extras = when (accentTheme) {
        YamiAccentTheme.EMERALD -> YamiThemeExtras(
            accentTheme = accentTheme,
            outgoingBubbleStart = Color(0xFF047857),
            outgoingBubbleEnd = Color(0xFF10B981),
        )
        YamiAccentTheme.GOLD -> YamiThemeExtras(
            accentTheme = accentTheme,
            outgoingBubbleStart = Color(0xFFB45309),
            outgoingBubbleEnd = Color(0xFFF59E0B),
        )
        YamiAccentTheme.CORAL -> YamiThemeExtras(
            accentTheme = accentTheme,
            outgoingBubbleStart = Color(0xFFBE123C),
            outgoingBubbleEnd = Color(0xFFFB7185),
        )
        YamiAccentTheme.CYAN -> YamiThemeExtras(
            accentTheme = accentTheme,
            outgoingBubbleStart = YamiOutgoingBubbleStart,
            outgoingBubbleEnd = YamiOutgoingBubbleEnd,
        )
    }

    CompositionLocalProvider(LocalYamiThemeExtras provides extras) {
        MaterialTheme(
            colorScheme = buildYamiColorScheme(accentTheme),
            typography = Typography,
            shapes = YamiShapes,
            content = content,
        )
    }
}
