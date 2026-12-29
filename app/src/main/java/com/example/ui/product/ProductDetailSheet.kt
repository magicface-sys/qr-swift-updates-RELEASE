package com.example.ui.product

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.ShoppingBag
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage
import com.example.R
import com.example.domain.product.MatchConfidence
import com.example.domain.product.ProductMatch
import com.example.ui.components.AndroidIntentHelper
import com.example.ui.components.Premium3DButton
import com.example.ui.components.Premium3DButtonStyle
import com.example.ui.components.Premium3DCard
import com.example.ui.components.Premium3DIconButton
import com.example.ui.components.StatusPillBadge
import com.example.ui.theme.PureWhite
import com.example.ui.theme.QrSwiftMono
import com.example.ui.theme.QrSwiftTokens
import com.example.ui.theme.RecentTileEnd
import com.example.ui.theme.RecentTileStart

/**
 * Full Product Details bottom sheet displayed when the user selects a product match.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ProductDetailSheet(
    match: ProductMatch,
    fallbackBitmap: Bitmap?,
    onDismiss: () -> Unit,
    onCreateQrForProduct: (String) -> Unit,
    onFeedbackMessage: (String) -> Unit
) {
    val colors = QrSwiftTokens.colors
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val confidenceStyle = when (match.confidence) {
        MatchConfidence.VERIFIED_BARCODE, MatchConfidence.HIGH ->
            colors.successSoft to colors.successOnSoft
        MatchConfidence.MEDIUM ->
            colors.accentSoft to colors.accentOnSoft
        MatchConfidence.LOW ->
            colors.secondarySurface to colors.textSecondary
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.canvasBackground,
        dragHandle = null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 18.dp)
                .testTag("product_detail_sheet"),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    StatusPillBadge(
                        text = match.matchStatusLabel,
                        containerColor = confidenceStyle.first,
                        contentColor = confidenceStyle.second,
                        icon = Icons.Outlined.Verified
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = match.name,
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.textPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = listOfNotNull(
                            match.brand.takeIf { it.isNotBlank() },
                            match.model?.takeIf { it.isNotBlank() }?.let { "Model $it" }
                        ).joinToString(" • "),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Premium3DIconButton(
                    icon = Icons.Outlined.Close,
                    contentDescription = stringResource(R.string.action_close),
                    onClick = onDismiss,
                    tint = colors.textSecondary,
                    testTag = "product_detail_close_button"
                )
            }

            // Product Photo Card (loads live HTTPS product image via Coil, or captured photo fallback)
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = colors.elevatedSurface,
                border = BorderStroke(1.dp, colors.border),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(210.dp)
            ) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    if (!match.imageUrl.isNullOrBlank()) {
                        SubcomposeAsyncImage(
                            model = match.localImagePath?.let { java.io.File(it) }?.takeIf { it.exists() } ?: match.imageUrl,
                            contentDescription = match.name,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(12.dp),
                            error = {
                                ProductDetailFallbackVisual(
                                    fallbackBitmap = fallbackBitmap,
                                    contentDescription = match.name
                                )
                            }
                        )
                    } else {
                        ProductDetailFallbackVisual(
                            fallbackBitmap = fallbackBitmap,
                            contentDescription = match.name
                        )
                    }
                }
            }

            // Key Identifiers Card (Brand, Model, EAN/UPC/GTIN/SKU, Category, Price)
            Premium3DCard(
                cornerRadius = 18.dp,
                elevation = 4.dp,
                contentPadding = PaddingValues(16.dp)
            ) {
                SelectionContainer {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        DetailInfoRow(label = "Brand", value = match.brand)
                        if (!match.model.isNullOrBlank()) {
                            HorizontalDivider(color = colors.border.copy(alpha = 0.5f))
                            DetailInfoRow(label = "Model", value = match.model, mono = true)
                        }
                        if (!match.code.isNullOrBlank()) {
                            HorizontalDivider(color = colors.border.copy(alpha = 0.5f))
                            DetailInfoRow(label = "EAN / UPC / SKU", value = match.code, mono = true)
                        }
                        if (!match.category.isNullOrBlank()) {
                            HorizontalDivider(color = colors.border.copy(alpha = 0.5f))
                            DetailInfoRow(label = "Category", value = match.category)
                        }
                        if (!match.priceHint.isNullOrBlank()) {
                            HorizontalDivider(color = colors.border.copy(alpha = 0.5f))
                            DetailInfoRow(label = "Price Reference", value = match.priceHint)
                        }
                        HorizontalDivider(color = colors.border.copy(alpha = 0.5f))
                        DetailInfoRow(label = "Source Website", value = match.sourceWebsiteName)
                    }
                }
            }

            if (match.description.isNotBlank() || match.highlights.isNotEmpty()) {
                Premium3DCard(
                    cornerRadius = 18.dp,
                    elevation = 4.dp,
                    contentPadding = PaddingValues(16.dp)
                ) {
                    if (match.description.isNotBlank()) {
                        Text(
                            text = "Product Overview",
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.textPrimary
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        SelectionContainer {
                            Text(
                                text = match.description,
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textSecondary
                            )
                        }
                    }

                    if (match.highlights.isNotEmpty()) {
                        if (match.description.isNotBlank()) Spacer(modifier = Modifier.height(12.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            match.highlights.forEach { tag ->
                                StatusPillBadge(
                                    text = tag,
                                    containerColor = colors.secondarySurface,
                                    contentColor = colors.textPrimary,
                                    borderColor = colors.border
                                )
                            }
                        }
                    }
                }
            }

            // Primary Actions: Open Source Website, Create QR, Copy Details
            Premium3DButton(
                text = "Open on ${match.sourceWebsiteName}",
                icon = Icons.AutoMirrored.Outlined.OpenInNew,
                style = Premium3DButtonStyle.PRIMARY,
                onClick = {
                    val opened = AndroidIntentHelper.openVerifiedHttpUrl(context, match.sourceUrl)
                    if (!opened) {
                        onFeedbackMessage("Could not open source website link.")
                    }
                },
                testTag = "product_detail_open_source_button",
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Premium3DButton(
                    text = "Create QR",
                    icon = Icons.Outlined.QrCode2,
                    style = Premium3DButtonStyle.SECONDARY,
                    onClick = {
                        val qrPayload = match.sourceUrl.ifBlank {
                            listOfNotNull(match.brand, match.name, match.code).joinToString(" | ")
                        }
                        onDismiss()
                        onCreateQrForProduct(qrPayload)
                    },
                    testTag = "product_detail_create_qr_button",
                    modifier = Modifier.weight(1f)
                )
                Premium3DButton(
                    text = "Copy Details",
                    icon = Icons.Outlined.ContentCopy,
                    style = Premium3DButtonStyle.SECONDARY,
                    onClick = {
                        val summaryText = buildString {
                            appendLine(match.name)
                            appendLine("Brand: ${match.brand}")
                            if (!match.model.isNullOrBlank()) appendLine("Model: ${match.model}")
                            if (!match.code.isNullOrBlank()) appendLine("Code: ${match.code}")
                            appendLine("Source: ${match.sourceUrl}")
                        }.trim()
                        if (AndroidIntentHelper.copyTextToClipboard(context, "Product Details", summaryText)) {
                            onFeedbackMessage("Product details copied")
                        }
                    },
                    testTag = "product_detail_copy_button",
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun ProductDetailFallbackVisual(
    fallbackBitmap: Bitmap?,
    contentDescription: String
) {
    if (fallbackBitmap != null && !fallbackBitmap.isRecycled) {
        val imageBitmap = remember(fallbackBitmap) { fallbackBitmap.asImageBitmap() }
        Image(
            bitmap = imageBitmap,
            contentDescription = contentDescription,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .padding(10.dp)
                .clip(RoundedCornerShape(14.dp))
        )
    } else {
        Box(
            modifier = Modifier
                .size(72.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(Brush.verticalGradient(listOf(RecentTileStart, RecentTileEnd))),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Outlined.ShoppingBag,
                contentDescription = contentDescription,
                tint = PureWhite,
                modifier = Modifier.size(34.dp)
            )
        }
    }
}

@Composable
private fun DetailInfoRow(
    label: String,
    value: String,
    mono: Boolean = false
) {
    val colors = QrSwiftTokens.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = colors.textMuted
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = value,
            style = if (mono) {
                MaterialTheme.typography.labelLarge.copy(fontFamily = QrSwiftMono)
            } else {
                MaterialTheme.typography.labelLarge
            },
            color = colors.textPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}
