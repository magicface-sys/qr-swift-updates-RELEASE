package com.example.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.unit.sp

/**
 * Native Android system font families with built-in Noto fallbacks for
 * English, Hindi (Devanagari), Urdu (Arabic/Nastaliq), Unicode, and emojis.
 */
val QrSwiftSans = FontFamily.SansSerif
val QrSwiftMono = FontFamily.Monospace

val QrSwiftTypography = Typography(
    // Main hero headings: 28sp Bold
    displaySmall = TextStyle(
        fontFamily = QrSwiftSans,
        fontWeight = FontWeight.Bold,
        fontSize = 28.sp,
        lineHeight = 36.sp,
        letterSpacing = (-0.4).sp
    ),
    // Page headings: 26sp Bold
    headlineMedium = TextStyle(
        fontFamily = QrSwiftSans,
        fontWeight = FontWeight.Bold,
        fontSize = 26.sp,
        lineHeight = 33.sp,
        letterSpacing = (-0.35).sp
    ),
    // Screen header titles: 22sp SemiBold
    headlineSmall = TextStyle(
        fontFamily = QrSwiftSans,
        fontWeight = FontWeight.SemiBold,
        fontSize = 22.sp,
        lineHeight = 29.sp,
        letterSpacing = (-0.25).sp
    ),
    // Section headings: 20sp SemiBold
    titleLarge = TextStyle(
        fontFamily = QrSwiftSans,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 27.sp,
        letterSpacing = (-0.15).sp
    ),
    // Card & modal headings: 18sp SemiBold
    titleMedium = TextStyle(
        fontFamily = QrSwiftSans,
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp,
        lineHeight = 24.sp,
        letterSpacing = (-0.1).sp
    ),
    // Subsection labels: 15sp SemiBold
    titleSmall = TextStyle(
        fontFamily = QrSwiftSans,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 21.sp,
        letterSpacing = 0.sp
    ),
    // Primary body & input text: 16sp Normal (generous line height for Hindi/Urdu diacritics)
    bodyLarge = TextStyle(
        fontFamily = QrSwiftSans,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 25.sp,
        letterSpacing = 0.sp
    ),
    // Standard body copy: 15sp Normal
    bodyMedium = TextStyle(
        fontFamily = QrSwiftSans,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp,
        letterSpacing = 0.sp
    ),
    // Secondary / helper text: 13.5sp Normal (never excessively small)
    bodySmall = TextStyle(
        fontFamily = QrSwiftSans,
        fontWeight = FontWeight.Normal,
        fontSize = 13.5.sp,
        lineHeight = 19.sp,
        letterSpacing = 0.1.sp
    ),
    // Button labels: 15sp Medium
    labelLarge = TextStyle(
        fontFamily = QrSwiftSans,
        fontWeight = FontWeight.Medium,
        fontSize = 15.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.sp
    ),
    // Badge / chip labels: 13sp Medium
    labelMedium = TextStyle(
        fontFamily = QrSwiftSans,
        fontWeight = FontWeight.Medium,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.1.sp
    ),
    // Compact metadata / bottom nav labels: 12sp Medium
    labelSmall = TextStyle(
        fontFamily = QrSwiftSans,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.15.sp
    )
)

fun AppFontStyle.toFontFamily(): FontFamily = when (this) {
    AppFontStyle.DEFAULT -> FontFamily.SansSerif
    AppFontStyle.SERIF -> FontFamily.Serif
    AppFontStyle.MONOSPACE -> FontFamily.Monospace
    AppFontStyle.CURSIVE -> FontFamily.Cursive
    AppFontStyle.CONDENSED -> QrSwiftCondensed
}

private val QrSwiftCondensed: FontFamily by lazy {
    runCatching {
        FontFamily(android.graphics.Typeface.create("sans-serif-condensed", android.graphics.Typeface.NORMAL))
    }.getOrDefault(FontFamily.SansSerif)
}

fun clampTextScale(percent: Int): Int = percent.coerceIn(TEXT_SCALE_MIN, TEXT_SCALE_MAX)

private fun TextStyle.restyled(family: FontFamily, scale: Float): TextStyle = copy(
    fontFamily = family,
    fontSize = if (fontSize.isSpecified) fontSize * scale else fontSize,
    lineHeight = if (lineHeight.isSpecified) lineHeight * scale else lineHeight
)

/** App typography with the chosen font family and a text-size multiplier applied to every style. */
fun qrSwiftTypography(fontStyle: AppFontStyle, scalePercent: Int): Typography {
    val family = fontStyle.toFontFamily()
    val scale = clampTextScale(scalePercent) / 100f
    if (fontStyle == AppFontStyle.DEFAULT && scale == 1f) return QrSwiftTypography
    val t = QrSwiftTypography
    return t.copy(
        displayLarge = t.displayLarge.restyled(family, scale),
        displayMedium = t.displayMedium.restyled(family, scale),
        displaySmall = t.displaySmall.restyled(family, scale),
        headlineLarge = t.headlineLarge.restyled(family, scale),
        headlineMedium = t.headlineMedium.restyled(family, scale),
        headlineSmall = t.headlineSmall.restyled(family, scale),
        titleLarge = t.titleLarge.restyled(family, scale),
        titleMedium = t.titleMedium.restyled(family, scale),
        titleSmall = t.titleSmall.restyled(family, scale),
        bodyLarge = t.bodyLarge.restyled(family, scale),
        bodyMedium = t.bodyMedium.restyled(family, scale),
        bodySmall = t.bodySmall.restyled(family, scale),
        labelLarge = t.labelLarge.restyled(family, scale),
        labelMedium = t.labelMedium.restyled(family, scale),
        labelSmall = t.labelSmall.restyled(family, scale)
    )
}
