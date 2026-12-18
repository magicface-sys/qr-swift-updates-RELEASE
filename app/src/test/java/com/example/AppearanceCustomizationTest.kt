package com.example

import com.example.data.appearance.BackgroundImageStore
import com.example.ui.theme.AppFontStyle
import com.example.ui.theme.QrSwiftTypography
import com.example.ui.theme.TEXT_SCALE_MAX
import com.example.ui.theme.TEXT_SCALE_MIN
import com.example.ui.theme.ThemeCustomization
import com.example.ui.theme.clampTextScale
import com.example.ui.theme.qrSwiftTypography
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class AppearanceCustomizationTest {

    @Test
    fun defaultsKeepOriginalTypography() {
        assertSame(QrSwiftTypography, qrSwiftTypography(AppFontStyle.DEFAULT, 100))
    }

    @Test
    fun scaleMultipliesFontAndLineHeight() {
        val scaled = qrSwiftTypography(AppFontStyle.DEFAULT, 120)
        assertEquals(QrSwiftTypography.bodyLarge.fontSize.value * 1.2f, scaled.bodyLarge.fontSize.value, 0.01f)
        assertEquals(QrSwiftTypography.titleMedium.lineHeight.value * 1.2f, scaled.titleMedium.lineHeight.value, 0.01f)
    }

    @Test
    fun fontStyleChangesFamily() {
        val serif = qrSwiftTypography(AppFontStyle.SERIF, 100)
        assertEquals(androidx.compose.ui.text.font.FontFamily.Serif, serif.bodyMedium.fontFamily)
    }

    @Test
    fun scaleIsClamped() {
        assertEquals(TEXT_SCALE_MIN, clampTextScale(10))
        assertEquals(TEXT_SCALE_MAX, clampTextScale(500))
        assertEquals(100, clampTextScale(100))
    }

    @Test
    fun unknownFontNameFallsBackToDefault() {
        assertEquals(AppFontStyle.DEFAULT, AppFontStyle.fromNameOrDefault("nope"))
        assertEquals(AppFontStyle.DEFAULT, AppFontStyle.fromNameOrDefault(null))
        assertEquals(AppFontStyle.MONOSPACE, AppFontStyle.fromNameOrDefault("MONOSPACE"))
    }

    @Test
    fun backgroundFlagFollowsVersion() {
        assertFalse(ThemeCustomization().hasBackgroundImage)
        assertTrue(ThemeCustomization(backgroundImageVersion = 5L).hasBackgroundImage)
    }

    @Test
    fun imageDownsamplingTargetsMaxEdge() {
        assertEquals(1f, BackgroundImageStore.scaleFor(1200, 800), 0f)
        assertEquals(0.5f, BackgroundImageStore.scaleFor(3200, 2000), 0.001f)
        assertEquals(1, BackgroundImageStore.sampleSizeFor(1600, 900))
        assertEquals(2, BackgroundImageStore.sampleSizeFor(3200, 1800))
        assertEquals(4, BackgroundImageStore.sampleSizeFor(6400, 4800))
    }
}
