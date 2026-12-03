package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.example.data.auth.AuthUser
import com.example.data.product.ProductFinderRepository
import com.example.domain.product.DetectedTextBlock
import com.example.domain.product.MatchConfidence
import com.example.domain.product.MlKitProductAnalyzer
import com.example.domain.product.NormalizedRect
import com.example.domain.product.ProductMatch
import com.example.ui.theme.QrSwiftTheme
import com.example.ui.theme.ThemeCustomization
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

class ProductFinderLogicTest {

    @Test
    fun `extractGtinOrSkuFromText detects EAN-13 and SKU patterns`() {
        assertEquals(
            "3017620422003",
            MlKitProductAnalyzer.extractGtinOrSkuFromText("Nutella Ferrero 400g\nEAN 3017620422003")
        )
        assertEquals(
            "WH-1000XM5",
            MlKitProductAnalyzer.extractGtinOrSkuFromText("Sony Wireless Headphones\nModel: WH-1000XM5")
        )
    }

    @Test
    fun `inferProductQueryFromBlocks prioritizes prominent packaging text`() {
        val blocks = listOf(
            DetectedTextBlock(
                text = "Ingredients: sugar, palm oil",
                bounds = NormalizedRect(0.1f, 0.7f, 0.4f, 0.75f)
            ),
            DetectedTextBlock(
                text = "Sony WH-1000XM5",
                bounds = NormalizedRect(0.1f, 0.1f, 0.9f, 0.35f)
            ),
            DetectedTextBlock(
                text = "Noise Canceling Headphones",
                bounds = NormalizedRect(0.1f, 0.38f, 0.85f, 0.48f)
            )
        )
        val inferred = MlKitProductAnalyzer.inferProductQueryFromBlocks(blocks)
        assertTrue(inferred.contains("Sony WH-1000XM5"))
        assertTrue(!inferred.contains("Ingredients"))
    }

    @Test
    fun `sanitizeHttpsUrl blocks unsafe schemes and preserves valid https urls`() {
        assertEquals(
            "https://www.sony.com/electronics/headphones",
            ProductFinderRepository.sanitizeHttpsUrl("https://www.sony.com/electronics/headphones", "Sony")
        )
        val fallback = ProductFinderRepository.sanitizeHttpsUrl("javascript:alert(1)", "Sony WH-1000XM5")
        assertTrue(fallback.startsWith("https://www.google.com/search"))
    }

    @Test
    fun `mergeMatches deduplicates products and preserves catalog image urls`() {
        val aiMatch = ProductMatch(
            id = "ai_1",
            name = "Nutella Hazelnut Spread",
            brand = "Ferrero",
            code = null,
            imageUrl = null,
            sourceWebsiteName = "Ferrero",
            sourceUrl = "https://www.nutella.com",
            confidence = MatchConfidence.HIGH
        )
        val catalogMatch = ProductMatch(
            id = "off_1",
            name = "Nutella Hazelnut Spread",
            brand = "Ferrero",
            code = "3017620422003",
            imageUrl = "https://images.openfoodfacts.org/nutella.jpg",
            sourceWebsiteName = "Open Food Facts",
            sourceUrl = "https://world.openfoodfacts.org/product/3017620422003",
            confidence = MatchConfidence.VERIFIED_BARCODE
        )
        val merged = ProductFinderRepository.mergeMatches(listOf(aiMatch), listOf(catalogMatch))
        assertEquals(1, merged.size)
        assertEquals("https://images.openfoodfacts.org/nutella.jpg", merged.first().imageUrl)
        assertEquals("3017620422003", merged.first().code)
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ProductFinderComposeUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `authenticated user opens product finder supports all three modes and opens camera permission overlay`() {
        val app = ApplicationProvider.getApplicationContext<QrSwiftApplication>()
        val signedInUser = AuthUser(
            uid = "test_user_1",
            displayName = "Munesh Tester",
            email = "munesh@example.com"
        )
        val testContainer = QrSwiftContainer(
            application = app,
            authRepositoryOverride = FakeAuthRepository(initialUser = signedInUser)
        )

        composeRule.setContent {
            QrSwiftTheme {
                QrSwiftApp(
                    container = testContainer,
                    themeCustomization = ThemeCustomization(),
                    skipBulkDuplicates = true
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("home_product_finder_button")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("product_finder_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("product_scan_to_select_banner").assertIsDisplayed()

        // Mode 2: Manual Barcode / EAN / SKU
        composeRule.onNodeWithTag("product_mode_1")
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("product_barcode_input")
            .performScrollTo()
            .assertIsDisplayed()
            .performTextInput("3017620422003")

        // Mode 3: Product Name
        composeRule.onNodeWithTag("product_mode_2")
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("product_name_input")
            .performScrollTo()
            .assertIsDisplayed()
            .performTextInput("Sony WH-1000XM5")

        // Mode 1: Scan to Select -> Camera Overlay
        composeRule.onNodeWithTag("scan_to_select_camera_button")
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("product_camera_overlay").assertIsDisplayed()
        composeRule.onNodeWithTag("product_camera_permission_card").assertIsDisplayed()
        composeRule.onNodeWithTag("product_camera_close_button").performClick()
        composeRule.waitForIdle()

        // Navigate back to Home cleanly
        composeRule.onNodeWithTag("product_finder_back_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("home_create_card")
            .performScrollTo()
            .assertIsDisplayed()
    }
}
