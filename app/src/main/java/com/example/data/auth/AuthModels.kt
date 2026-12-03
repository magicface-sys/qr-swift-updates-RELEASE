package com.example.data.auth

import androidx.annotation.Keep
import com.example.ui.theme.AccentScheme
import com.example.ui.theme.InterfaceStyle
import com.example.ui.theme.ThemeCustomization
import com.example.ui.theme.ThemeMode
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

data class AuthUser(
    val uid: String,
    val displayName: String,
    val email: String? = null,
    val photoUrl: String? = null
)

enum class ProtectedFeature(
    val title: String,
    val subtitle: String,
    val benefitSummary: String
) {
    BULK_QR(
        title = "Bulk QR Generation",
        subtitle = "Generate, manage, and download multiple QR codes in one batch.",
        benefitSummary = "Unlock 500+ batch QR creation, duplicate filtering, and ZIP/PDF batch exports."
    ),
    IMPORT_EXPORT(
        title = "Import & Export QR Data",
        subtitle = "Import CSV & Excel sheets and export QR records to CSV, Excel, PDF, and PNG.",
        benefitSummary = "Preserve multilingual data accuracy across CSV, Excel (.xlsx), PDF, and PNG formats."
    ),
    CUSTOMIZE_THEMES(
        title = "Customize Themes",
        subtitle = "Personalize color schemes, interface styles, and sync preferences to your account.",
        benefitSummary = "Save your custom accent palette and 3D/Flat/High-Contrast interface style across sessions."
    ),
    PRODUCT_FINDER(
        title = "Product Finder",
        subtitle = "Search by EAN/UPC/GTIN/SKU, product name, or Scan to Select visual search.",
        benefitSummary = "Identify products via Camera, Gallery, barcode lookup, and Google Lens visual search."
    )
}

sealed interface PendingFeatureIntent {
    val feature: ProtectedFeature

    data object OpenBulkQr : PendingFeatureIntent {
        override val feature: ProtectedFeature = ProtectedFeature.BULK_QR
    }

    data object OpenImportExport : PendingFeatureIntent {
        override val feature: ProtectedFeature = ProtectedFeature.IMPORT_EXPORT
    }

    data object OpenCustomizeThemes : PendingFeatureIntent {
        override val feature: ProtectedFeature = ProtectedFeature.CUSTOMIZE_THEMES
    }

    data class OpenProductFinder(val launchCameraImmediately: Boolean = false) : PendingFeatureIntent {
        override val feature: ProtectedFeature = ProtectedFeature.PRODUCT_FINDER
    }
}

@Keep
@IgnoreExtraProperties
data class UserAccountProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String? = null,
    val photoUrl: String? = null,
    val themeMode: String = ThemeMode.DARK.name,
    val accentScheme: String = AccentScheme.ELECTRIC_INDIGO.name,
    val interfaceStyle: String = InterfaceStyle.BALANCED_3D.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toThemeCustomization(): ThemeCustomization = ThemeCustomization(
        themeMode = ThemeMode.fromNameOrDefault(themeMode),
        accentScheme = AccentScheme.fromNameOrDefault(accentScheme),
        interfaceStyle = InterfaceStyle.fromNameOrDefault(interfaceStyle)
    )
}

class AuthCancelledException(message: String = "Sign-in was cancelled.") : Exception(message)

class RecentLoginRequiredException(
    message: String = "Please sign in with Google again before deleting your account."
) : Exception(message)
