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
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK;

    companion object {
        fun fromNameOrDefault(raw: String?): ThemeMode =
            entries.firstOrNull { it.name == raw } ?: DARK
    }
}

enum class AccentScheme(
    val displayName: String,
    val description: String,
    val darkAccent: Color,
    val darkSecondary: Color,
    val darkAccentSoft: Color,
    val darkAccentOnSoft: Color,
    val lightAccent: Color,
    val lightSecondary: Color,
    val lightAccentSoft: Color,
    val lightAccentOnSoft: Color,
    val buttonTop: Color,
    val buttonBottom: Color
) {
    ELECTRIC_INDIGO(
        displayName = "Electric Indigo",
        description = "Signature luminous cyan & electric indigo",
        darkAccent = Color(0xFF38BDF8),
        darkSecondary = Color(0xFF6366F1),
        darkAccentSoft = Color(0xFF1B2B57),
        darkAccentOnSoft = Color(0xFFBAE6FD),
        lightAccent = Color(0xFF2563EB),
        lightSecondary = Color(0xFF6366F1),
        lightAccentSoft = Color(0xFFE8EFFF),
        lightAccentOnSoft = Color(0xFF1D4ED8),
        buttonTop = Color(0xFF3B82F6),
        buttonBottom = Color(0xFF4F46E5)
    ),
    OCEAN_BLUE(
        displayName = "Ocean Blue",
        description = "Crisp deep cerulean & sky highlights",
        darkAccent = Color(0xFF38BDF8),
        darkSecondary = Color(0xFF0284C7),
        darkAccentSoft = Color(0xFF12304C),
        darkAccentOnSoft = Color(0xFFE0F2FE),
        lightAccent = Color(0xFF0284C7),
        lightSecondary = Color(0xFF0EA5E9),
        lightAccentSoft = Color(0xFFE0F2FE),
        lightAccentOnSoft = Color(0xFF0369A1),
        buttonTop = Color(0xFF0EA5E9),
        buttonBottom = Color(0xFF0369A1)
    ),
    EMERALD_CYAN(
        displayName = "Emerald Cyan",
        description = "Fresh vibrant teal & emerald depth",
        darkAccent = Color(0xFF34D399),
        darkSecondary = Color(0xFF06B6D4),
        darkAccentSoft = Color(0xFF103534),
        darkAccentOnSoft = Color(0xFFA7F3D0),
        lightAccent = Color(0xFF059669),
        lightSecondary = Color(0xFF0891B2),
        lightAccentSoft = Color(0xFFD1FAE5),
        lightAccentOnSoft = Color(0xFF065F46),
        buttonTop = Color(0xFF10B981),
        buttonBottom = Color(0xFF047857)
    ),
    SUNSET_CORAL(
        displayName = "Sunset Coral",
        description = "Warm coral orange & vibrant rose glow",
        darkAccent = Color(0xFFFB923C),
        darkSecondary = Color(0xFFF43F5E),
        darkAccentSoft = Color(0xFF3F2028),
        darkAccentOnSoft = Color(0xFFFED7AA),
        lightAccent = Color(0xFFEA580C),
        lightSecondary = Color(0xFFE11D48),
        lightAccentSoft = Color(0xFFFFEDD5),
        lightAccentOnSoft = Color(0xFF9A3412),
        buttonTop = Color(0xFFF97316),
        buttonBottom = Color(0xFFE11D48)
    ),
    ROYAL_AMETHYST(
        displayName = "Royal Amethyst",
        description = "Rich violet & luminous orchid accents",
        darkAccent = Color(0xFFC084FC),
        darkSecondary = Color(0xFF8B5CF6),
        darkAccentSoft = Color(0xFF2E1E54),
        darkAccentOnSoft = Color(0xFFF3E8FF),
        lightAccent = Color(0xFF7C3AED),
        lightSecondary = Color(0xFFA855F7),
        lightAccentSoft = Color(0xFFF3E8FF),
        lightAccentOnSoft = Color(0xFF5B21B6),
        buttonTop = Color(0xFF9333EA),
        buttonBottom = Color(0xFF6D28D9)
    );

    companion object {
        fun fromNameOrDefault(raw: String?): AccentScheme =
            entries.firstOrNull { it.name == raw } ?: ELECTRIC_INDIGO
    }
}

enum class InterfaceStyle(
    val displayName: String,
    val description: String
) {
    BALANCED_3D(
        displayName = "Balanced 3D",
        description = "Floating elevated surfaces with soft depth"
    ),
    MINIMAL_FLAT(
        displayName = "Minimal Flat",
        description = "Crisp low-elevation cards and clean borders"
    ),
    HIGH_CONTRAST(
        displayName = "High Contrast",
        description = "Reinforced rims and maximum legibility"
    );

    companion object {
        fun fromNameOrDefault(raw: String?): InterfaceStyle =
            entries.firstOrNull { it.name == raw } ?: BALANCED_3D
    }
}

enum class AppFontStyle(val displayName: String, val sample: String) {
    DEFAULT("Default", "Clean modern sans"),
    SERIF("Serif", "Classic editorial serif"),
    MONOSPACE("Monospace", "Fixed-width code style"),
    CURSIVE("Handwriting", "Friendly handwritten feel"),
    CONDENSED("Condensed", "Compact and space-saving");

    companion object {
        fun fromNameOrDefault(raw: String?): AppFontStyle =
            entries.firstOrNull { it.name == raw } ?: DEFAULT
    }
}

const val TEXT_SCALE_MIN = 85
const val TEXT_SCALE_MAX = 130
const val TEXT_SCALE_DEFAULT = 100
const val BG_DIM_DEFAULT = 40

/**
 * Appearance options. The first three are synced to the user's account; the font,
 * text size and background image options are device-local (an image cannot follow
 * the account to another phone).
 */
@Immutable
data class ThemeCustomization(
    val themeMode: ThemeMode = ThemeMode.DARK,
    val accentScheme: AccentScheme = AccentScheme.ELECTRIC_INDIGO,
    val interfaceStyle: InterfaceStyle = InterfaceStyle.BALANCED_3D,
    val fontStyle: AppFontStyle = AppFontStyle.DEFAULT,
    val textScalePercent: Int = TEXT_SCALE_DEFAULT,
    /** 0 = no custom background; otherwise a version stamp of the saved image. */
    val backgroundImageVersion: Long = 0L,
    val backgroundDimPercent: Int = BG_DIM_DEFAULT
) {
    val hasBackgroundImage: Boolean get() = backgroundImageVersion != 0L
}

@Immutable
data class QrSwiftExtendedColors(
    val isDark: Boolean,
    val accentScheme: AccentScheme,
    val interfaceStyle: InterfaceStyle,
    // Atmospheric Layered Surface System
    val canvasBackground: Color,
    val canvasGlowTop: Color,
    val canvasBottom: Color,
    val primarySurface: Color,
    val elevatedSurface: Color,
    val secondarySurface: Color,
    // Semantic aliases
    val mainBackground: Color,
    val secondaryBackground: Color,
    val cardBackground: Color,
    // Typography
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    // Brand Accents
    val accent: Color,
    val secondaryAccent: Color,
    val accentSoft: Color,
    val accentOnSoft: Color,
    // Borders & Inputs
    val border: Color,
    val borderStrong: Color,
    val inputBackground: Color,
    val placeholder: Color,
    val disabledText: Color,
    val disabledBackground: Color,
    // Buttons
    val primaryButtonBg: Color,
    val primaryButtonTop: Color,
    val primaryButtonText: Color,
    val secondaryButtonBg: Color,
    val secondaryButtonText: Color,
    val secondaryButtonBorder: Color,
    // Semantic Status
    val destructive: Color,
    val destructiveSoft: Color,
    val destructiveOnSoft: Color,
    val success: Color,
    val successSoft: Color,
    val successOnSoft: Color,
    // 3D Depth & Edge Highlight Tokens
    val highlightEdge: Color,
    val ambientShadow: Color,
    val spotShadow: Color,
    val accentShadow: Color,
    /** True when a custom wallpaper is drawn behind the app; page canvases must not paint over it. */
    val hasBackgroundImage: Boolean = false
)

private fun buildExtendedColors(
    isDark: Boolean,
    accentScheme: AccentScheme,
    interfaceStyle: InterfaceStyle
): QrSwiftExtendedColors {
    val shadowScale = when (interfaceStyle) {
        InterfaceStyle.BALANCED_3D -> 1f
        InterfaceStyle.MINIMAL_FLAT -> 0.15f
        InterfaceStyle.HIGH_CONTRAST -> 0.75f
    }

    return if (isDark) {
        val borderColor = when (interfaceStyle) {
            InterfaceStyle.HIGH_CONTRAST -> Color(0xFF4F65B3)
            InterfaceStyle.MINIMAL_FLAT -> Color(0xFF2A3664)
            InterfaceStyle.BALANCED_3D -> DarkBorder
        }
        val borderStrongColor = when (interfaceStyle) {
            InterfaceStyle.HIGH_CONTRAST -> Color(0xFF7B93E8)
            else -> DarkBorderStrong
        }
        QrSwiftExtendedColors(
            isDark = true,
            accentScheme = accentScheme,
            interfaceStyle = interfaceStyle,
            canvasBackground = if (interfaceStyle == InterfaceStyle.HIGH_CONTRAST) Color(0xFF040714) else DarkCanvasBackground,
            canvasGlowTop = if (interfaceStyle == InterfaceStyle.MINIMAL_FLAT) DarkCanvasBackground else DarkCanvasGlowTop,
            canvasBottom = DarkCanvasBottom,
            primarySurface = DarkPrimarySurface,
            elevatedSurface = DarkElevatedSurface,
            secondarySurface = DarkSecondarySurface,
            mainBackground = DarkPrimarySurface,
            secondaryBackground = DarkCanvasBackground,
            cardBackground = DarkElevatedSurface,
            textPrimary = DarkTextPrimary,
            textSecondary = if (interfaceStyle == InterfaceStyle.HIGH_CONTRAST) Color(0xFFD9E2FF) else DarkTextSecondary,
            textMuted = if (interfaceStyle == InterfaceStyle.HIGH_CONTRAST) Color(0xFFA8B7DE) else DarkTextMuted,
            accent = accentScheme.darkAccent,
            secondaryAccent = accentScheme.darkSecondary,
            accentSoft = accentScheme.darkAccentSoft,
            accentOnSoft = accentScheme.darkAccentOnSoft,
            border = borderColor,
            borderStrong = borderStrongColor,
            inputBackground = DarkInputBackground,
            placeholder = DarkPlaceholder,
            disabledText = DarkDisabledText,
            disabledBackground = DarkDisabledBackground,
            primaryButtonBg = accentScheme.buttonBottom,
            primaryButtonTop = accentScheme.buttonTop,
            primaryButtonText = PureWhite,
            secondaryButtonBg = DarkElevatedSurface,
            secondaryButtonText = DarkTextPrimary,
            secondaryButtonBorder = borderStrongColor,
            destructive = DarkError,
            destructiveSoft = DarkErrorSoft,
            destructiveOnSoft = DarkErrorOnSoft,
            success = DarkSuccess,
            successSoft = DarkSuccessSoft,
            successOnSoft = DarkSuccessOnSoft,
            highlightEdge = DarkHighlightEdge.copy(alpha = DarkHighlightEdge.alpha * shadowScale),
            ambientShadow = DarkAmbientShadow.copy(alpha = DarkAmbientShadow.alpha * shadowScale),
            spotShadow = DarkSpotShadow.copy(alpha = DarkSpotShadow.alpha * shadowScale),
            accentShadow = accentScheme.buttonBottom.copy(alpha = 0.42f * shadowScale)
        )
    } else {
        val borderColor = when (interfaceStyle) {
            InterfaceStyle.HIGH_CONTRAST -> Color(0xFF8C9BB8)
            InterfaceStyle.MINIMAL_FLAT -> Color(0xFFD6DCEB)
            InterfaceStyle.BALANCED_3D -> LightBorder
        }
        val borderStrongColor = when (interfaceStyle) {
            InterfaceStyle.HIGH_CONTRAST -> Color(0xFF566586)
            else -> LightBorderStrong
        }
        QrSwiftExtendedColors(
            isDark = false,
            accentScheme = accentScheme,
            interfaceStyle = interfaceStyle,
            canvasBackground = if (interfaceStyle == InterfaceStyle.HIGH_CONTRAST) Color(0xFFFFFFFF) else LightCanvasBackground,
            canvasGlowTop = if (interfaceStyle == InterfaceStyle.MINIMAL_FLAT) LightCanvasBackground else LightCanvasGlowTop,
            canvasBottom = LightCanvasBottom,
            primarySurface = LightPrimarySurface,
            elevatedSurface = LightPrimarySurface,
            secondarySurface = LightSecondarySurface,
            mainBackground = LightPrimarySurface,
            secondaryBackground = LightCanvasBackground,
            cardBackground = LightPrimarySurface,
            textPrimary = if (interfaceStyle == InterfaceStyle.HIGH_CONTRAST) Color(0xFF090D1A) else LightTextPrimary,
            textSecondary = if (interfaceStyle == InterfaceStyle.HIGH_CONTRAST) Color(0xFF2E3852) else LightTextSecondary,
            textMuted = if (interfaceStyle == InterfaceStyle.HIGH_CONTRAST) Color(0xFF475575) else LightTextMuted,
            accent = accentScheme.lightAccent,
            secondaryAccent = accentScheme.lightSecondary,
            accentSoft = accentScheme.lightAccentSoft,
            accentOnSoft = accentScheme.lightAccentOnSoft,
            border = borderColor,
            borderStrong = borderStrongColor,
            inputBackground = LightInputBackground,
            placeholder = LightPlaceholder,
            disabledText = LightDisabledText,
            disabledBackground = LightDisabledBackground,
            primaryButtonBg = accentScheme.buttonBottom,
            primaryButtonTop = accentScheme.buttonTop,
            primaryButtonText = PureWhite,
            secondaryButtonBg = LightPrimarySurface,
            secondaryButtonText = LightTextPrimary,
            secondaryButtonBorder = borderStrongColor,
            destructive = LightError,
            destructiveSoft = LightErrorSoft,
            destructiveOnSoft = LightErrorOnSoft,
            success = LightSuccess,
            successSoft = LightSuccessSoft,
            successOnSoft = LightSuccessOnSoft,
            highlightEdge = LightHighlightEdge.copy(alpha = LightHighlightEdge.alpha * shadowScale),
            ambientShadow = LightAmbientShadow.copy(alpha = LightAmbientShadow.alpha * shadowScale),
            spotShadow = LightSpotShadow.copy(alpha = LightSpotShadow.alpha * shadowScale),
            accentShadow = accentScheme.buttonBottom.copy(alpha = 0.28f * shadowScale)
        )
    }
}

private val DefaultDarkExtendedColors = buildExtendedColors(
    isDark = true,
    accentScheme = AccentScheme.ELECTRIC_INDIGO,
    interfaceStyle = InterfaceStyle.BALANCED_3D
)

val LocalQrSwiftColors = staticCompositionLocalOf { DefaultDarkExtendedColors }

object QrSwiftTokens {
    val colors: QrSwiftExtendedColors
        @Composable get() = LocalQrSwiftColors.current
}

val QrSwiftShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun QrSwiftTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    accentScheme: AccentScheme = AccentScheme.ELECTRIC_INDIGO,
    interfaceStyle: InterfaceStyle = InterfaceStyle.BALANCED_3D,
    fontStyle: AppFontStyle = AppFontStyle.DEFAULT,
    textScalePercent: Int = TEXT_SCALE_DEFAULT,
    hasBackgroundImage: Boolean = false,
    content: @Composable () -> Unit
) {
    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val extendedColors = buildExtendedColors(
        isDark = darkTheme,
        accentScheme = accentScheme,
        interfaceStyle = interfaceStyle
    ).copy(hasBackgroundImage = hasBackgroundImage)
    val typography = remember(fontStyle, textScalePercent) {
        qrSwiftTypography(fontStyle, textScalePercent)
    }

    val colorScheme = if (darkTheme) {
        darkColorScheme(
            primary = extendedColors.accent,
            onPrimary = extendedColors.canvasBackground,
            primaryContainer = extendedColors.accentSoft,
            onPrimaryContainer = extendedColors.accentOnSoft,
            secondary = extendedColors.secondaryAccent,
            onSecondary = PureWhite,
            secondaryContainer = extendedColors.secondarySurface,
            onSecondaryContainer = extendedColors.textPrimary,
            tertiary = extendedColors.success,
            onTertiary = extendedColors.canvasBackground,
            tertiaryContainer = extendedColors.successSoft,
            onTertiaryContainer = extendedColors.successOnSoft,
            error = extendedColors.destructive,
            onError = extendedColors.canvasBackground,
            errorContainer = extendedColors.destructiveSoft,
            onErrorContainer = extendedColors.destructiveOnSoft,
            background = extendedColors.canvasBackground,
            onBackground = extendedColors.textPrimary,
            surface = extendedColors.elevatedSurface,
            onSurface = extendedColors.textPrimary,
            surfaceVariant = extendedColors.secondarySurface,
            onSurfaceVariant = extendedColors.textSecondary,
            surfaceContainer = extendedColors.primarySurface,
            outline = extendedColors.borderStrong,
            outlineVariant = extendedColors.border,
            inverseSurface = extendedColors.textPrimary,
            inverseOnSurface = extendedColors.canvasBackground
        )
    } else {
        lightColorScheme(
            primary = extendedColors.accent,
            onPrimary = PureWhite,
            primaryContainer = extendedColors.accentSoft,
            onPrimaryContainer = extendedColors.accentOnSoft,
            secondary = extendedColors.secondaryAccent,
            onSecondary = PureWhite,
            secondaryContainer = extendedColors.secondarySurface,
            onSecondaryContainer = extendedColors.textPrimary,
            tertiary = extendedColors.success,
            onTertiary = PureWhite,
            tertiaryContainer = extendedColors.successSoft,
            onTertiaryContainer = extendedColors.successOnSoft,
            error = extendedColors.destructive,
            onError = PureWhite,
            errorContainer = extendedColors.destructiveSoft,
            onErrorContainer = extendedColors.destructiveOnSoft,
            background = extendedColors.canvasBackground,
            onBackground = extendedColors.textPrimary,
            surface = extendedColors.primarySurface,
            onSurface = extendedColors.textPrimary,
            surfaceVariant = extendedColors.secondarySurface,
            onSurfaceVariant = extendedColors.textSecondary,
            surfaceContainer = extendedColors.secondarySurface,
            outline = extendedColors.borderStrong,
            outlineVariant = extendedColors.border,
            inverseSurface = extendedColors.textPrimary,
            inverseOnSurface = PureWhite
        )
    }

    CompositionLocalProvider(LocalQrSwiftColors provides extendedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = typography,
            shapes = QrSwiftShapes,
            content = content
        )
    }
}
