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
            entries.firstOrNull { it.name == raw } ?: LIGHT
    }
}

/** Full-surface colours of a preset theme (picture-style palettes). Null on the plain accent schemes. */
data class ThemePalette(
    val canvas: Color,
    val glowTop: Color,
    val bottom: Color,
    val surface: Color,
    val elevated: Color,
    val secondary: Color,
    val input: Color
)

private fun c(hex: Long) = Color(0xFF000000 or hex)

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
    val buttonBottom: Color,
    val darkPalette: ThemePalette? = null,
    val lightPalette: ThemePalette? = null,
    /** Colours shown as the preview strip in Customize Themes. */
    val swatches: List<Color> = emptyList()
) {
    SOLAR_AMBER(
        displayName = "Solar Amber",
        description = "Porcelain obsidian with warm solar amber glow",
        darkAccent = Color(0xFFFF931A),
        darkSecondary = Color(0xFFF78D21),
        darkAccentSoft = Color(0xFF33210D),
        darkAccentOnSoft = Color(0xFFFFD099),
        lightAccent = Color(0xFFD96F00),
        lightSecondary = Color(0xFF202B37),
        lightAccentSoft = Color(0xFFFFF0DD),
        lightAccentOnSoft = Color(0xFF9A4E00),
        buttonTop = Color(0xFF2B3948),
        buttonBottom = Color(0xFF202B37)
    ),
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
    ),
    CRIMSON_VELVET(
        displayName = "Crimson Velvet",
        description = "Deep wine red with velvet rose glow",
        darkAccent = c(0xE88A8F), darkSecondary = c(0x6B1E23), darkAccentSoft = c(0x4A1A20), darkAccentOnSoft = c(0xFAD4D6),
        lightAccent = c(0x8B2A30), lightSecondary = c(0x6B1E23), lightAccentSoft = c(0xF6D9DB), lightAccentOnSoft = c(0x4A1015),
        buttonTop = c(0x8B2A30), buttonBottom = c(0x6B1E23),
        darkPalette = ThemePalette(c(0x1E080B), c(0x4A171B), c(0x2C0F12), c(0x3A1418), c(0x4A1A20), c(0x6B1E23), c(0x24090C)),
        lightPalette = ThemePalette(c(0xF7E6E7), c(0xFCF1F1), c(0xE9C4C7), c(0xF6E0E2), c(0xFDF5F5), c(0xEFD0D3), c(0xF2D6D8)),
        swatches = listOf(c(0x2C0F12), c(0x6B1E23), c(0x8B2A30), c(0xE88A8F), c(0xFAD4D6))
    ),
    EMERALD_DEPTH(
        displayName = "Emerald Depth",
        description = "Dark forest emerald with fresh leaf accents",
        darkAccent = c(0x5FD08A), darkSecondary = c(0x28623A), darkAccentSoft = c(0x1B3F37), darkAccentOnSoft = c(0xCFF5DD),
        lightAccent = c(0x1F7A45), lightSecondary = c(0x28623A), lightAccentSoft = c(0xD5F0DE), lightAccentOnSoft = c(0x124A28),
        buttonTop = c(0x2F7D4A), buttonBottom = c(0x28623A),
        darkPalette = ThemePalette(c(0x0F2027), c(0x17402F), c(0x0A1519), c(0x12302B), c(0x1B3F37), c(0x28623A), c(0x0B1A1F)),
        lightPalette = ThemePalette(c(0xE3F3E8), c(0xF1FAF4), c(0xC6E4D0), c(0xE8F6EC), c(0xF5FBF7), c(0xD9EFE0), c(0xDDF0E4)),
        swatches = listOf(c(0x0F2027), c(0x1B3F37), c(0x28623A), c(0x5FD08A), c(0xCFF5DD))
    ),
    MINIMAL_GREEN(
        displayName = "Minimal Green",
        description = "Quiet creator-brand greens, mint highlights",
        darkAccent = c(0x8EB69B), darkSecondary = c(0x235347), darkAccentSoft = c(0x235347), darkAccentOnSoft = c(0xDAF1DE),
        lightAccent = c(0x235347), lightSecondary = c(0x163832), lightAccentSoft = c(0xDAF1DE), lightAccentOnSoft = c(0x0B2B26),
        buttonTop = c(0x235347), buttonBottom = c(0x163832),
        darkPalette = ThemePalette(c(0x051F20), c(0x0B2B26), c(0x031416), c(0x0B2B26), c(0x163832), c(0x235347), c(0x031A1B)),
        lightPalette = ThemePalette(c(0xDAF1DE), c(0xEEF8F0), c(0xC6E3CE), c(0xEAF6EC), c(0xF6FBF7), c(0xE2F1E6), c(0xE0F1E4)),
        swatches = listOf(c(0x051F20), c(0x163832), c(0x235347), c(0x8EB69B), c(0xDAF1DE))
    ),
    LUNA(
        displayName = "Luna",
        description = "Moonlit ocean blues from ice to midnight",
        darkAccent = c(0x54ACBF), darkSecondary = c(0x26658C), darkAccentSoft = c(0x0A3A63), darkAccentOnSoft = c(0xA7EBF2),
        lightAccent = c(0x26658C), lightSecondary = c(0x54ACBF), lightAccentSoft = c(0xD6F5F9), lightAccentOnSoft = c(0x023859),
        buttonTop = c(0x26658C), buttonBottom = c(0x023859),
        darkPalette = ThemePalette(c(0x011C40), c(0x023859), c(0x010F26), c(0x06294F), c(0x0A3A63), c(0x26658C), c(0x011530)),
        lightPalette = ThemePalette(c(0xD6F5F9), c(0xEAFBFD), c(0xA7EBF2), c(0xE6F8FA), c(0xF2FCFD), c(0xDDF3F6), c(0xE0F6F9)),
        swatches = listOf(c(0x011C40), c(0x023859), c(0x26658C), c(0x54ACBF), c(0xA7EBF2))
    ),
    TEAL_EMBER(
        displayName = "Teal & Ember",
        description = "Night teal with warm sand and ember orange",
        darkAccent = c(0xE07A35), darkSecondary = c(0x7FB3B8), darkAccentSoft = c(0x0F3D3E), darkAccentOnSoft = c(0xEADCC8),
        lightAccent = c(0xC6601F), lightSecondary = c(0x2E6F73), lightAccentSoft = c(0xF7E9DC), lightAccentOnSoft = c(0x7A3A10),
        buttonTop = c(0xC6601F), buttonBottom = c(0x9A4A14),
        darkPalette = ThemePalette(c(0x0A0F14), c(0x0F3D3E), c(0x070B0F), c(0x101C22), c(0x0F3D3E), c(0x2E6F73), c(0x080C10)),
        lightPalette = ThemePalette(c(0xEADCC8), c(0xF6EFE3), c(0x7FB3B8), c(0xF1E6D5), c(0xFAF5EC), c(0xE2D5C0), c(0xEADFCC)),
        swatches = listOf(c(0x0A0F14), c(0x0F3D3E), c(0x2E6F73), c(0xEADCC8), c(0xC6601F))
    ),
    VIOLET_NIGHT(
        displayName = "Violet Night",
        description = "Glowing purple from midnight to lilac",
        darkAccent = c(0x9D71E8), darkSecondary = c(0x6A2FC8), darkAccentSoft = c(0x25134D), darkAccentOnSoft = c(0xD1B8FF),
        lightAccent = c(0x6A2FC8), lightSecondary = c(0x9D71E8), lightAccentSoft = c(0xEBDFFF), lightAccentOnSoft = c(0x25134D),
        buttonTop = c(0x6A2FC8), buttonBottom = c(0x4B1FA0),
        darkPalette = ThemePalette(c(0x0B0720), c(0x25134D), c(0x070414), c(0x160C33), c(0x25134D), c(0x3A1F78), c(0x080518)),
        lightPalette = ThemePalette(c(0xF2E9FF), c(0xF8F3FF), c(0xD1B8FF), c(0xF6F0FF), c(0xFBF8FF), c(0xEBDFFF), c(0xEDE3FF)),
        swatches = listOf(c(0x0B0720), c(0x25134D), c(0x6A2FC8), c(0x9D71E8), c(0xD1B8FF))
    ),
    DESERT_BLUSH(
        displayName = "Desert Blush",
        description = "Warm neutrals, earthy elegance, soft radiance",
        darkAccent = c(0xCDAFB0), darkSecondary = c(0x9F7E82), darkAccentSoft = c(0x4F3B3D), darkAccentOnSoft = c(0xFAF1E8),
        lightAccent = c(0x6E5053), lightSecondary = c(0x9F7E82), lightAccentSoft = c(0xEAD7CF), lightAccentOnSoft = c(0x3F2E2F),
        buttonTop = c(0x9F7E82), buttonBottom = c(0x6E5053),
        darkPalette = ThemePalette(c(0x2A1E1F), c(0x3F2E2F), c(0x1E1516), c(0x3F2E2F), c(0x4F3B3D), c(0x6E5053), c(0x241A1B)),
        lightPalette = ThemePalette(c(0xFAF1E8), c(0xFFF8F2), c(0xEAD7CF), c(0xF6E9E1), c(0xFFF8F2), c(0xF0E0D8), c(0xF3E6DD)),
        swatches = listOf(c(0x3F2E2F), c(0x6E5053), c(0x9F7E82), c(0xCDAFB0), c(0xFAF1E8))
    ),
    SAGE_LEAF(
        displayName = "Sage Leaf",
        description = "Calm sage and olive greens",
        darkAccent = c(0xB6C99B), darkSecondary = c(0x88976C), darkAccentSoft = c(0x36412A), darkAccentOnSoft = c(0xE7F5DC),
        lightAccent = c(0x728156), lightSecondary = c(0x88976C), lightAccentSoft = c(0xCFE1B9), lightAccentOnSoft = c(0x3F4A2C),
        buttonTop = c(0x88976C), buttonBottom = c(0x728156),
        darkPalette = ThemePalette(c(0x1D2416), c(0x2A3320), c(0x141A0F), c(0x2A3320), c(0x36412A), c(0x4A5738), c(0x182012)),
        lightPalette = ThemePalette(c(0xE7F5DC), c(0xF3FAEC), c(0xCFE1B9), c(0xEEF7E6), c(0xF6FBF1), c(0xE1EFD5), c(0xE4F1D9)),
        swatches = listOf(c(0x728156), c(0x88976C), c(0x98A77C), c(0xB6C99B), c(0xE7F5DC))
    ),
    GOLDEN_HOUR(
        displayName = "Golden Hour",
        description = "Rich bronze to soft gold gradient",
        darkAccent = c(0xFFEB97), darkSecondary = c(0xC9A24B), darkAccentSoft = c(0x583714), darkAccentOnSoft = c(0xFFEB97),
        lightAccent = c(0x583714), lightSecondary = c(0x8A5E1F), lightAccentSoft = c(0xFFEB97), lightAccentOnSoft = c(0x583714),
        buttonTop = c(0xC9A24B), buttonBottom = c(0x8A5E1F),
        darkPalette = ThemePalette(c(0x241608), c(0x3A2410), c(0x180F05), c(0x3A2410), c(0x583714), c(0x6E4A1E), c(0x1D1206)),
        lightPalette = ThemePalette(c(0xFFF4C7), c(0xFFF9DF), c(0xE8D08A), c(0xFFF1BD), c(0xFFF8DC), c(0xF5E6A8), c(0xF8EBB5)),
        swatches = listOf(c(0x583714), c(0x8A5E1F), c(0xC9A24B), c(0xFFEB97))
    );

    companion object {
        fun fromNameOrDefault(raw: String?): AccentScheme =
            entries.firstOrNull { it.name == raw } ?: SOLAR_AMBER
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
    val themeMode: ThemeMode = ThemeMode.LIGHT,
    val accentScheme: AccentScheme = AccentScheme.SOLAR_AMBER,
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
    // Porcelain Obsidian & Solar Amber brand tokens
    val obsidianSurface: Color,
    val obsidianDeep: Color,
    val amberAccent: Color,
    val amberGlow: Color,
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
    val dp = accentScheme.darkPalette
    val lp = accentScheme.lightPalette
    val shadowScale = when (interfaceStyle) {
        InterfaceStyle.BALANCED_3D -> 1f
        InterfaceStyle.MINIMAL_FLAT -> 0.15f
        InterfaceStyle.HIGH_CONTRAST -> 0.75f
    }
    val effectiveAmber = if (accentScheme == AccentScheme.SOLAR_AMBER) SolarAmber else {
        if (isDark) accentScheme.darkAccent else accentScheme.lightAccent
    }
    val effectiveGlow = if (accentScheme == AccentScheme.SOLAR_AMBER) SolarAmberGlow else accentScheme.buttonTop

    return if (isDark) {
        val borderColor = when (interfaceStyle) {
            InterfaceStyle.HIGH_CONTRAST -> Color(0xFF53657B)
            InterfaceStyle.MINIMAL_FLAT -> Color(0xFF283545)
            InterfaceStyle.BALANCED_3D -> DarkBorder
        }
        val borderStrongColor = when (interfaceStyle) {
            InterfaceStyle.HIGH_CONTRAST -> Color(0xFF7B90AA)
            else -> DarkBorderStrong
        }
        QrSwiftExtendedColors(
            isDark = true,
            accentScheme = accentScheme,
            interfaceStyle = interfaceStyle,
            canvasBackground = dp?.canvas ?: if (interfaceStyle == InterfaceStyle.HIGH_CONTRAST) Color(0xFF06090F) else DarkCanvasBackground,
            canvasGlowTop = if (interfaceStyle == InterfaceStyle.MINIMAL_FLAT) (dp?.canvas ?: DarkCanvasBackground) else (dp?.glowTop ?: DarkCanvasGlowTop),
            canvasBottom = dp?.bottom ?: DarkCanvasBottom,
            primarySurface = dp?.surface ?: DarkPrimarySurface,
            elevatedSurface = dp?.elevated ?: DarkElevatedSurface,
            secondarySurface = dp?.secondary ?: DarkSecondarySurface,
            obsidianSurface = ObsidianSurface,
            obsidianDeep = ObsidianDeep,
            amberAccent = effectiveAmber,
            amberGlow = effectiveGlow,
            mainBackground = dp?.surface ?: DarkPrimarySurface,
            secondaryBackground = dp?.canvas ?: DarkCanvasBackground,
            cardBackground = dp?.elevated ?: DarkElevatedSurface,
            textPrimary = DarkTextPrimary,
            textSecondary = if (interfaceStyle == InterfaceStyle.HIGH_CONTRAST) Color(0xFFDAE2ED) else DarkTextSecondary,
            textMuted = if (interfaceStyle == InterfaceStyle.HIGH_CONTRAST) Color(0xFFAAB8CC) else DarkTextMuted,
            accent = accentScheme.darkAccent,
            secondaryAccent = accentScheme.darkSecondary,
            accentSoft = accentScheme.darkAccentSoft,
            accentOnSoft = accentScheme.darkAccentOnSoft,
            border = borderColor,
            borderStrong = borderStrongColor,
            inputBackground = dp?.input ?: DarkInputBackground,
            placeholder = DarkPlaceholder,
            disabledText = DarkDisabledText,
            disabledBackground = DarkDisabledBackground,
            primaryButtonBg = accentScheme.buttonBottom,
            primaryButtonTop = accentScheme.buttonTop,
            primaryButtonText = PureWhite,
            secondaryButtonBg = dp?.elevated ?: DarkElevatedSurface,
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
            accentShadow = effectiveGlow.copy(alpha = 0.42f * shadowScale)
        )
    } else {
        val borderColor = when (interfaceStyle) {
            InterfaceStyle.HIGH_CONTRAST -> Color(0xFF8C9BB0)
            InterfaceStyle.MINIMAL_FLAT -> Color(0xFFD5DCE4)
            InterfaceStyle.BALANCED_3D -> LightBorder
        }
        val borderStrongColor = when (interfaceStyle) {
            InterfaceStyle.HIGH_CONTRAST -> Color(0xFF4F5E72)
            else -> LightBorderStrong
        }
        QrSwiftExtendedColors(
            isDark = false,
            accentScheme = accentScheme,
            interfaceStyle = interfaceStyle,
            canvasBackground = lp?.canvas ?: if (interfaceStyle == InterfaceStyle.HIGH_CONTRAST) Color(0xFFFFFFFF) else LightCanvasBackground,
            canvasGlowTop = if (interfaceStyle == InterfaceStyle.MINIMAL_FLAT) (lp?.canvas ?: LightCanvasBackground) else (lp?.glowTop ?: LightCanvasGlowTop),
            canvasBottom = lp?.bottom ?: LightCanvasBottom,
            primarySurface = lp?.surface ?: LightPrimarySurface,
            elevatedSurface = lp?.surface ?: LightPrimarySurface,
            secondarySurface = lp?.secondary ?: LightSecondarySurface,
            obsidianSurface = ObsidianSurface,
            obsidianDeep = ObsidianDeep,
            amberAccent = effectiveAmber,
            amberGlow = effectiveGlow,
            mainBackground = lp?.surface ?: LightPrimarySurface,
            secondaryBackground = lp?.canvas ?: LightCanvasBackground,
            cardBackground = lp?.surface ?: LightPrimarySurface,
            textPrimary = if (interfaceStyle == InterfaceStyle.HIGH_CONTRAST) Color(0xFF06090F) else LightTextPrimary,
            textSecondary = if (interfaceStyle == InterfaceStyle.HIGH_CONTRAST) Color(0xFF283444) else LightTextSecondary,
            textMuted = if (interfaceStyle == InterfaceStyle.HIGH_CONTRAST) Color(0xFF445163) else LightTextMuted,
            accent = accentScheme.lightAccent,
            secondaryAccent = accentScheme.lightSecondary,
            accentSoft = accentScheme.lightAccentSoft,
            accentOnSoft = accentScheme.lightAccentOnSoft,
            border = borderColor,
            borderStrong = borderStrongColor,
            inputBackground = lp?.input ?: LightInputBackground,
            placeholder = LightPlaceholder,
            disabledText = LightDisabledText,
            disabledBackground = LightDisabledBackground,
            primaryButtonBg = accentScheme.buttonBottom,
            primaryButtonTop = accentScheme.buttonTop,
            primaryButtonText = PureWhite,
            secondaryButtonBg = lp?.surface ?: LightPrimarySurface,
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
            accentShadow = effectiveGlow.copy(alpha = 0.36f * shadowScale)
        )
    }
}

private val DefaultExtendedColors = buildExtendedColors(
    isDark = false,
    accentScheme = AccentScheme.SOLAR_AMBER,
    interfaceStyle = InterfaceStyle.BALANCED_3D
)

val LocalQrSwiftColors = staticCompositionLocalOf { DefaultExtendedColors }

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
    themeMode: ThemeMode = ThemeMode.LIGHT,
    accentScheme: AccentScheme = AccentScheme.SOLAR_AMBER,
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
            onPrimary = extendedColors.obsidianDeep,
            primaryContainer = extendedColors.accentSoft,
            onPrimaryContainer = extendedColors.accentOnSoft,
            secondary = extendedColors.secondaryAccent,
            onSecondary = extendedColors.obsidianDeep,
            secondaryContainer = extendedColors.secondarySurface,
            onSecondaryContainer = extendedColors.textPrimary,
            tertiary = extendedColors.success,
            onTertiary = extendedColors.obsidianDeep,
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
            primary = extendedColors.amberAccent,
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
            inverseSurface = extendedColors.obsidianSurface,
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
