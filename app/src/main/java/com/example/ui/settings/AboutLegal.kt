package com.example.ui.settings

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.ui.theme.QrSwiftTokens
import java.security.MessageDigest

/** One heading and its paragraphs, shown in the About tab. */
data class LegalSection(val title: String, val paragraphs: List<String>)

object AboutLegalText {
    val privacyPolicy: List<LegalSection> = listOf(
        LegalSection("What stays on your phone", listOf(
            "Your settings, saved products, QR history, container and bin lists, Picking Acc. lists and scan mode are stored on this phone only.",
            "Photos you take or pick for Smart Detectors, Product Finder or Container are read on the phone to find text and codes. The photos themselves are never uploaded."
        )),
        LegalSection("Using the app without an account", listOf(
            "Creating and scanning QR codes, Picking Acc., Generate Container and local history work without signing in."
        )),
        LegalSection("When you sign in", listOf(
            "Signing in with Google (Firebase Authentication) unlocks Bulk QR, import and export, Google Sheets, synced themes and Product Finder. Your name, email and profile picture come from your Google account and are used to run those features.",
            "You can sign out or delete your account from your profile at any time."
        )),
        LegalSection("Sharing with the app owner (optional, off by default)", listOf(
            "Sharing switches are off until you turn them on, and they need a signed-in account. With them on, the app may send what it learned about items you looked up, such as codes, names and links you choose to contribute, so other users' results improve.",
            "Platform or company names and learning data are sent only if you switch on contribution. Turn the switches off and nothing further is sent."
        )),
        LegalSection("Product lookups", listOf(
            "To find product details the app may send a barcode or a product name you typed to public product databases such as Open Food Facts and similar Open Facts services. Those services have their own policies.",
            "Results are saved on your phone so the same search works offline. You can clear them in Product Finder."
        )),
        LegalSection("Ads and analytics", listOf(
            "This version shows no ads. If ads are added in a later version, this policy and the store listing will be updated before they appear."
        )),
        LegalSection("Your choices", listOf(
            "You can clear saved products, reset any list to its default, switch sharing off, sign out, or delete your account from inside the app.",
            "Questions about privacy: use the support email shown above."
        ))
    )

    val disclaimer: List<String> = listOf(
        "BigBee helps with quick picking. It reads text, codes and labels with the camera and suggests results. Detection is not perfect: always check a container ID, bin location, SKU or EAN against the real item before acting on it.",
        "Product names, images and details can come from third-party databases and from entries made by users. They may be incomplete, out of date or wrong. BigBee does not guarantee their accuracy.",
        "QR codes and IDs you create, including Picking Acc. codes, are made from the formats you set. Make sure they match your own system before printing or using them.",
        "BigBee is an independent app. It is not affiliated with, endorsed by or sponsored by BigBasket, Flipkart, Amazon, Google or any other company. Their names are used only to describe what a code or label refers to, and belong to their owners.",
        "The app is provided as it is, without warranty of any kind, and the developer is not liable for losses from its use to the extent the law allows. This text is a plain-language notice, not legal advice."
    )

    /** SHA-256 of the certificate this installed app was signed with, as AA:BB:..., or null when it cannot be read. */
    fun signingCertificateSha256(context: Context): String? = runCatching {
        val pm = context.packageManager
        val bytes = if (Build.VERSION.SDK_INT >= 28) {
            val info = pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
            val s = info.signingInfo ?: return null
            (if (s.hasMultipleSigners()) s.apkContentsSigners else s.signingCertificateHistory).firstOrNull()?.toByteArray()
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES).signatures?.firstOrNull()?.toByteArray()
        } ?: return null
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString(":") { "%02X".format(it) }
    }.getOrNull()
}

/** Expandable Privacy policy, App certificate and Disclaimer for the About tab. */
@Composable
fun AboutLegalSections(versionLabel: String, packageName: String) {
    val colors = QrSwiftTokens.colors
    val context = LocalContext.current

    @Composable
    fun Expand(title: String, tag: String, content: @Composable () -> Unit) {
        var open by remember { mutableStateOf(false) }
        Column(Modifier.fillMaxWidth()) {
            Row(
                Modifier.fillMaxWidth().clickable { open = !open }.padding(vertical = 8.dp).testTag(tag),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(title, style = MaterialTheme.typography.titleSmall, color = colors.textPrimary, modifier = Modifier.weight(1f))
                Text(if (open) "Hide" else "Read", style = MaterialTheme.typography.labelMedium, color = colors.accent)
            }
            AnimatedVisibility(open) { Column(Modifier.padding(bottom = 8.dp)) { content() } }
        }
    }

    HorizontalDivider(color = colors.border, modifier = Modifier.padding(vertical = 10.dp))
    Expand("Privacy policy", "about_privacy_policy") {
        SelectionContainer {
            Column {
                AboutLegalText.privacyPolicy.forEach { sec ->
                    Text(sec.title, style = MaterialTheme.typography.labelLarge, color = colors.textPrimary, modifier = Modifier.padding(top = 8.dp))
                    sec.paragraphs.forEach {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary, modifier = Modifier.padding(top = 4.dp))
                    }
                }
            }
        }
    }
    HorizontalDivider(color = colors.border)
    Expand("App certificate", "about_certificate") {
        val sha = remember { AboutLegalText.signingCertificateSha256(context) }
        SelectionContainer {
            Column {
                Text("Package", style = MaterialTheme.typography.labelLarge, color = colors.textPrimary)
                Text(packageName, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                Spacer(Modifier.height(6.dp))
                Text("Version", style = MaterialTheme.typography.labelLarge, color = colors.textPrimary)
                Text(versionLabel, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                Spacer(Modifier.height(6.dp))
                Text("Signing certificate (SHA-256)", style = MaterialTheme.typography.labelLarge, color = colors.textPrimary)
                Text(
                    sha ?: "Not available on this device.",
                    style = MaterialTheme.typography.bodySmall, color = colors.textSecondary,
                    modifier = Modifier.testTag("about_certificate_sha")
                )
                Text(
                    "Compare this with the fingerprint published by the developer to confirm this copy of the app is genuine.",
                    style = MaterialTheme.typography.bodySmall, color = colors.textSecondary, modifier = Modifier.padding(top = 6.dp)
                )
            }
        }
    }
    HorizontalDivider(color = colors.border)
    Expand("Disclaimer", "about_disclaimer") {
        SelectionContainer {
            Column {
                AboutLegalText.disclaimer.forEach {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary, modifier = Modifier.padding(top = 4.dp))
                }
            }
        }
    }
}
