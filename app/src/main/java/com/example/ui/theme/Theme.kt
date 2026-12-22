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
import com.example.core.ChatBackgroundStyle
import com.example.core.YamiAccentTheme

data class YamiThemeExtras(
    val accentTheme: YamiAccentTheme = YamiAccentTheme.CYAN,
    val outgoingBubbleStart: Color = YamiOutgoingBubbleStart,
    val outgoingBubbleEnd: Color = YamiOutgoingBubbleEnd,
)

data class YamiThemePreviewPalette(
    val background: Color,
    val surface: Color,
    val primary: Color,
    val bubbleEnd: Color,
)

fun themePreviewPalette(theme: YamiAccentTheme): YamiThemePreviewPalette = when (theme) {
    YamiAccentTheme.OCEAN -> YamiThemePreviewPalette(
        background = YamiOceanBackground,
        surface = YamiOceanSurface,
        primary = YamiOceanPrimary,
        bubbleEnd = YamiOceanDeep,
    )
    YamiAccentTheme.FOREST -> YamiThemePreviewPalette(
        background = YamiForestBackground,
        surface = YamiForestSurface,
        primary = YamiForestPrimary,
        bubbleEnd = YamiForestDeep,
    )
    YamiAccentTheme.EMERALD -> YamiThemePreviewPalette(
        background = YamiEmeraldBackground,
        surface = YamiEmeraldSurface,
        primary = YamiEmeraldPrimary,
        bubbleEnd = YamiEmeraldDeep,
    )
    YamiAccentTheme.NEON -> YamiThemePreviewPalette(
        background = YamiNeonBackground,
        surface = YamiNeonSurface,
        primary = YamiNeonPrimary,
        bubbleEnd = YamiNeonDeep,
    )
    YamiAccentTheme.SUNSET -> YamiThemePreviewPalette(
        background = YamiSunsetBackground,
        surface = YamiSunsetSurface,
        primary = YamiSunsetPrimary,
        bubbleEnd = YamiSunsetDeep,
    )
    YamiAccentTheme.GOLD -> YamiThemePreviewPalette(
        background = YamiGoldBackground,
        surface = YamiGoldSurface,
        primary = YamiGoldPrimary,
        bubbleEnd = YamiGoldDeep,
    )
    YamiAccentTheme.AMETHYST -> YamiThemePreviewPalette(
        background = YamiAmethystBackground,
        surface = YamiAmethystSurface,
        primary = YamiAmethystPrimary,
        bubbleEnd = YamiAmethystDeep,
    )
    YamiAccentTheme.CYAN -> YamiThemePreviewPalette(
        background = YamiBackground,
        surface = YamiSurface,
        primary = YamiCyanPrimary,
        bubbleEnd = YamiOutgoingBubbleStart,
    )
}

fun chatBackgroundGradient(style: ChatBackgroundStyle, themeFallback: Color): Pair<Color, Color> =
    when (style) {
        ChatBackgroundStyle.DEFAULT -> themeFallback to themeFallback
        ChatBackgroundStyle.SLATE -> Color(0xFF18222F) to Color(0xFF0E1520)
        ChatBackgroundStyle.ABYSS -> Color(0xFF0A2A43) to Color(0xFF051321)
        ChatBackgroundStyle.PINE -> Color(0xFF0F3025) to Color(0xFF071913)
        ChatBackgroundStyle.DUSK -> Color(0xFF33202E) to Color(0xFF180E18)
        ChatBackgroundStyle.BURGUNDY -> Color(0xFF3B1420) to Color(0xFF1A0910)
        ChatBackgroundStyle.CARBON -> Color(0xFF1C1C1F) to Color(0xFF0B0B0D)
        ChatBackgroundStyle.LAVENDER -> Color(0xFF261A4A) to Color(0xFF120C29)
    }

val LocalYamiThemeExtras = staticCompositionLocalOf { YamiThemeExtras() }

private fun buildYamiColorScheme(accentTheme: YamiAccentTheme): ColorScheme {
    return when (accentTheme) {
        YamiAccentTheme.OCEAN -> darkColorScheme(
            primary = YamiOceanPrimary,
            onPrimary = Color(0xFF032030),
            primaryContainer = YamiOceanContainer,
            onPrimaryContainer = YamiTextPrimary,
            secondary = YamiOceanDeep,
            onSecondary = Color.White,
            secondaryContainer = YamiOceanElevated,
            onSecondaryContainer = YamiTextPrimary,
            tertiary = Color(0xFF38BDF8),
            onTertiary = Color(0xFF032030),
            tertiaryContainer = YamiOceanContainer,
            onTertiaryContainer = YamiTextPrimary,
            background = YamiOceanBackground,
            onBackground = YamiTextPrimary,
            surface = YamiOceanSurface,
            onSurface = YamiTextPrimary,
            surfaceVariant = YamiOceanElevated,
            onSurfaceVariant = Color(0xFF9AC0D8),
            surfaceContainerLowest = YamiOceanBackground,
            surfaceContainerLow = YamiOceanSurface,
            surfaceContainer = YamiOceanElevated,
            surfaceContainerHigh = YamiOceanHighest,
            outline = YamiOceanDivider,
            outlineVariant = YamiOceanDivider,
            error = YamiErrorRed,
            onError = Color.White,
        )

        YamiAccentTheme.FOREST -> darkColorScheme(
            primary = YamiForestPrimary,
            onPrimary = Color(0xFF04210D),
            primaryContainer = YamiForestContainer,
            onPrimaryContainer = YamiTextPrimary,
            secondary = YamiForestDeep,
            onSecondary = Color.White,
            secondaryContainer = YamiForestElevated,
            onSecondaryContainer = YamiTextPrimary,
            tertiary = Color(0xFFA3E635),
            onTertiary = Color(0xFF122603),
            tertiaryContainer = YamiForestContainer,
            onTertiaryContainer = YamiTextPrimary,
            background = YamiForestBackground,
            onBackground = YamiTextPrimary,
            surface = YamiForestSurface,
            onSurface = YamiTextPrimary,
            surfaceVariant = YamiForestElevated,
            onSurfaceVariant = Color(0xFFA5CCB0),
            surfaceContainerLowest = YamiForestBackground,
            surfaceContainerLow = YamiForestSurface,
            surfaceContainer = YamiForestElevated,
            surfaceContainerHigh = YamiForestHighest,
            outline = YamiForestDivider,
            outlineVariant = YamiForestDivider,
            error = YamiErrorRed,
            onError = Color.White,
        )

        YamiAccentTheme.EMERALD -> darkColorScheme(
            primary = YamiEmeraldPrimary,
            onPrimary = Color(0xFF03221C),
            primaryContainer = YamiEmeraldContainer,
            onPrimaryContainer = YamiTextPrimary,
            secondary = YamiEmeraldDeep,
            onSecondary = Color.White,
            secondaryContainer = YamiEmeraldElevated,
            onSecondaryContainer = YamiTextPrimary,
            tertiary = Color(0xFF2DD4BF),
            onTertiary = Color(0xFF042420),
            tertiaryContainer = YamiEmeraldContainer,
            onTertiaryContainer = YamiTextPrimary,
            background = YamiEmeraldBackground,
            onBackground = YamiTextPrimary,
            surface = YamiEmeraldSurface,
            onSurface = YamiTextPrimary,
            surfaceVariant = YamiEmeraldElevated,
            onSurfaceVariant = Color(0xFF91C8C1),
            surfaceContainerLowest = YamiEmeraldBackground,
            surfaceContainerLow = YamiEmeraldSurface,
            surfaceContainer = YamiEmeraldElevated,
            surfaceContainerHigh = YamiEmeraldHighest,
            outline = YamiEmeraldDivider,
            outlineVariant = YamiEmeraldDivider,
            error = YamiErrorRed,
            onError = Color.White,
        )

        YamiAccentTheme.NEON -> darkColorScheme(
            primary = YamiNeonPrimary,
            onPrimary = Color.White,
            primaryContainer = YamiNeonContainer,
            onPrimaryContainer = YamiTextPrimary,
            secondary = YamiNeonDeep,
            onSecondary = Color.White,
            secondaryContainer = YamiNeonElevated,
            onSecondaryContainer = YamiTextPrimary,
            tertiary = Color(0xFF22D3EE),
            onTertiary = Color(0xFF052029),
            tertiaryContainer = YamiNeonContainer,
            onTertiaryContainer = YamiTextPrimary,
            background = YamiNeonBackground,
            onBackground = YamiTextPrimary,
            surface = YamiNeonSurface,
            onSurface = YamiTextPrimary,
            surfaceVariant = YamiNeonElevated,
            onSurfaceVariant = Color(0xFFBBA8DC),
            surfaceContainerLowest = YamiNeonBackground,
            surfaceContainerLow = YamiNeonSurface,
            surfaceContainer = YamiNeonElevated,
            surfaceContainerHigh = YamiNeonHighest,
            outline = YamiNeonDivider,
            outlineVariant = YamiNeonDivider,
            error = YamiErrorRed,
            onError = Color.White,
        )

        YamiAccentTheme.SUNSET -> darkColorScheme(
            primary = YamiSunsetPrimary,
            onPrimary = Color(0xFF2B0E04),
            primaryContainer = YamiSunsetContainer,
            onPrimaryContainer = YamiTextPrimary,
            secondary = YamiSunsetDeep,
            onSecondary = Color.White,
            secondaryContainer = YamiSunsetElevated,
            onSecondaryContainer = YamiTextPrimary,
            tertiary = Color(0xFFFBBF24),
            onTertiary = Color(0xFF2B1C00),
            tertiaryContainer = YamiSunsetContainer,
            onTertiaryContainer = YamiTextPrimary,
            background = YamiSunsetBackground,
            onBackground = YamiTextPrimary,
            surface = YamiSunsetSurface,
            onSurface = YamiTextPrimary,
            surfaceVariant = YamiSunsetElevated,
            onSurfaceVariant = Color(0xFFD1B0A4),
            surfaceContainerLowest = YamiSunsetBackground,
            surfaceContainerLow = YamiSunsetSurface,
            surfaceContainer = YamiSunsetElevated,
            surfaceContainerHigh = YamiSunsetHighest,
            outline = YamiSunsetDivider,
            outlineVariant = YamiSunsetDivider,
            error = YamiErrorRed,
            onError = Color.White,
        )

        YamiAccentTheme.GOLD -> darkColorScheme(
            primary = YamiGoldPrimary,
            onPrimary = Color(0xFF281D04),
            primaryContainer = YamiGoldContainer,
            onPrimaryContainer = YamiTextPrimary,
            secondary = YamiGoldDeep,
            onSecondary = Color.White,
            secondaryContainer = YamiGoldElevated,
            onSecondaryContainer = YamiTextPrimary,
            tertiary = Color(0xFFFDE68A),
            onTertiary = Color(0xFF261C05),
            tertiaryContainer = YamiGoldContainer,
            onTertiaryContainer = YamiTextPrimary,
            background = YamiGoldBackground,
            onBackground = YamiTextPrimary,
            surface = YamiGoldSurface,
            onSurface = YamiTextPrimary,
            surfaceVariant = YamiGoldElevated,
            onSurfaceVariant = Color(0xFFCBBE9E),
            surfaceContainerLowest = YamiGoldBackground,
            surfaceContainerLow = YamiGoldSurface,
            surfaceContainer = YamiGoldElevated,
            surfaceContainerHigh = YamiGoldHighest,
            outline = YamiGoldDivider,
            outlineVariant = YamiGoldDivider,
            error = YamiErrorRed,
            onError = Color.White,
        )

        YamiAccentTheme.AMETHYST -> darkColorScheme(
            primary = YamiAmethystPrimary,
            onPrimary = Color(0xFF1E0B42),
            primaryContainer = YamiAmethystContainer,
            onPrimaryContainer = YamiTextPrimary,
            secondary = YamiAmethystDeep,
            onSecondary = Color.White,
            secondaryContainer = YamiAmethystElevated,
            onSecondaryContainer = YamiTextPrimary,
            tertiary = Color(0xFFE879F9),
            onTertiary = Color(0xFF2B0733),
            tertiaryContainer = YamiAmethystContainer,
            onTertiaryContainer = YamiTextPrimary,
            background = YamiAmethystBackground,
            onBackground = YamiTextPrimary,
            surface = YamiAmethystSurface,
            onSurface = YamiTextPrimary,
            surfaceVariant = YamiAmethystElevated,
            onSurfaceVariant = Color(0xFFBBAED6),
            surfaceContainerLowest = YamiAmethystBackground,
            surfaceContainerLow = YamiAmethystSurface,
            surfaceContainer = YamiAmethystElevated,
            surfaceContainerHigh = YamiAmethystHighest,
            outline = YamiAmethystDivider,
            outlineVariant = YamiAmethystDivider,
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
        YamiAccentTheme.OCEAN -> YamiThemeExtras(
            accentTheme = accentTheme,
            outgoingBubbleStart = Color(0xFF0369A1),
            outgoingBubbleEnd = Color(0xFF06B6D4),
        )
        YamiAccentTheme.FOREST -> YamiThemeExtras(
            accentTheme = accentTheme,
            outgoingBubbleStart = Color(0xFF15803D),
            outgoingBubbleEnd = Color(0xFF4ADE80),
        )
        YamiAccentTheme.EMERALD -> YamiThemeExtras(
            accentTheme = accentTheme,
            outgoingBubbleStart = Color(0xFF0F766E),
            outgoingBubbleEnd = Color(0xFF10B981),
        )
        YamiAccentTheme.NEON -> YamiThemeExtras(
            accentTheme = accentTheme,
            outgoingBubbleStart = Color(0xFF7E22CE),
            outgoingBubbleEnd = Color(0xFFEC4899),
        )
        YamiAccentTheme.SUNSET -> YamiThemeExtras(
            accentTheme = accentTheme,
            outgoingBubbleStart = Color(0xFFBE123C),
            outgoingBubbleEnd = Color(0xFFFF7A45),
        )
        YamiAccentTheme.GOLD -> YamiThemeExtras(
            accentTheme = accentTheme,
            outgoingBubbleStart = Color(0xFFB45309),
            outgoingBubbleEnd = Color(0xFFF5B942),
        )
        YamiAccentTheme.AMETHYST -> YamiThemeExtras(
            accentTheme = accentTheme,
            outgoingBubbleStart = Color(0xFF6D28D9),
            outgoingBubbleEnd = Color(0xFFA78BFA),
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
