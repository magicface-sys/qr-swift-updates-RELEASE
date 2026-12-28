package com.example.ui.product

import android.text.format.DateUtils
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage
import com.example.data.product.ProductRefreshMode
import com.example.data.product.SavedProductItem
import com.example.ui.components.Premium3DButton
import com.example.ui.components.Premium3DButtonStyle
import com.example.ui.components.Premium3DCard
import com.example.ui.components.Premium3DSectionHeader
import com.example.ui.theme.QrSwiftTokens
import java.io.File

/** Cached / last updated / offline badges and the manual Refresh button shown above a result. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun CacheStatusRow(
    fromCache: Boolean,
    cachedAt: Long?,
    stale: Boolean,
    onRefresh: () -> Unit
) {
    val colors = QrSwiftTokens.colors
    val updated = cachedAt?.let {
        DateUtils.getRelativeTimeSpanString(it, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS).toString()
    }
    Premium3DCard(
        cornerRadius = 18.dp,
        elevation = 3.dp,
        contentPadding = PaddingValues(14.dp),
        testTag = "product_cache_status"
    ) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (fromCache) {
                StatusChip("Cached", "product_chip_cached")
                StatusChip("Available offline", "product_chip_offline")
            } else {
                StatusChip("Fresh from online", "product_chip_fresh")
                StatusChip("Saved for offline use", "product_chip_offline")
            }
            if (updated != null) StatusChip("Last updated $updated", "product_chip_updated")
            if (stale) StatusChip("May be out of date", "product_chip_stale")
        }
        Spacer(Modifier.height(10.dp))
        Premium3DButton(
            text = "Refresh",
            icon = Icons.Outlined.Refresh,
            style = Premium3DButtonStyle.SECONDARY,
            onClick = onRefresh,
            testTag = "product_refresh_button",
            modifier = Modifier.fillMaxWidth()
        )
        Text(
            "Refresh asks the online catalogs again. If it fails, your saved copy is kept.",
            style = MaterialTheme.typography.labelSmall,
            color = colors.textSecondary,
            modifier = Modifier.padding(top = 6.dp)
        )
    }
}

@Composable
private fun StatusChip(text: String, tag: String) {
    val colors = QrSwiftTokens.colors
    Box(
        Modifier.clip(RoundedCornerShape(50)).background(colors.accentSoft)
            .padding(horizontal = 10.dp, vertical = 5.dp).testTag(tag)
    ) {
        Text(text, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold), color = colors.accentOnSoft)
    }
}

/** Saved Products, Recently Searched, refresh setting and Clear Product Cache. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun SavedProductsPanel(
    refreshMode: ProductRefreshMode,
    recent: List<SavedProductItem>,
    saved: List<SavedProductItem>,
    onSetRefreshMode: (ProductRefreshMode) -> Unit,
    onOpen: (SavedProductItem) -> Unit,
    onDelete: (SavedProductItem) -> Unit,
    onClear: () -> Unit
) {
    val colors = QrSwiftTokens.colors
    var expanded by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }

    Premium3DSectionHeader(title = "Saved products (${saved.size})")
    Premium3DCard(
        cornerRadius = 20.dp,
        elevation = 4.dp,
        contentPadding = PaddingValues(16.dp),
        testTag = "product_saved_panel"
    ) {
        Text("Products you search are kept on this phone until you delete them, so they open instantly and work offline.",
            style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
        Spacer(Modifier.height(10.dp))
        Text("When to look for newer information", style = MaterialTheme.typography.labelLarge, color = colors.textPrimary)
        Spacer(Modifier.height(6.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ProductRefreshMode.entries.forEach { mode ->
                val on = mode == refreshMode
                Box(
                    Modifier.clip(RoundedCornerShape(50))
                        .background(if (on) colors.accent else colors.accentSoft)
                        .clickable { onSetRefreshMode(mode) }
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                        .testTag("product_refresh_mode_${mode.name.lowercase()}")
                ) {
                    Text(
                        mode.label,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (on) colors.primaryButtonText else colors.accentOnSoft
                    )
                }
            }
        }

        if (recent.isNotEmpty()) {
            Spacer(Modifier.height(14.dp))
            Text("Recently searched", style = MaterialTheme.typography.labelLarge, color = colors.textPrimary)
            Spacer(Modifier.height(6.dp))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.testTag("product_recent_list")) {
                recent.take(5).forEach { SavedRow(it, onOpen, null) }
            }
        }

        Spacer(Modifier.height(14.dp))
        if (saved.isEmpty()) {
            Text("Nothing saved yet. Search a product and it will appear here.",
                style = MaterialTheme.typography.bodySmall, color = colors.textSecondary,
                modifier = Modifier.testTag("product_saved_empty"))
        } else {
            Premium3DButton(
                text = if (expanded) "Hide saved products" else "Show saved products",
                style = Premium3DButtonStyle.SECONDARY,
                onClick = { expanded = !expanded },
                testTag = "product_saved_toggle",
                modifier = Modifier.fillMaxWidth()
            )
            if (expanded) {
                Spacer(Modifier.height(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.testTag("product_saved_list")) {
                    saved.take(MAX_SHOWN).forEach { SavedRow(it, onOpen, onDelete) }
                    if (saved.size > MAX_SHOWN) {
                        Text("Showing $MAX_SHOWN of ${saved.size}. Search by name to find the rest.",
                            style = MaterialTheme.typography.labelSmall, color = colors.textSecondary)
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Premium3DButton(
                text = "Clear product cache",
                style = Premium3DButtonStyle.DESTRUCTIVE,
                onClick = { confirmClear = true },
                testTag = "product_clear_cache_button",
                modifier = Modifier.fillMaxWidth()
            )
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Clear product cache?") },
            text = { Text("All saved products and their downloaded images will be removed from this phone. Products you added yourself are kept.") },
            confirmButton = {
                TextButton(onClick = { confirmClear = false; onClear() }, modifier = Modifier.testTag("product_clear_cache_confirm")) {
                    Text("Clear")
                }
            },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun SavedRow(item: SavedProductItem, onOpen: (SavedProductItem) -> Unit, onDelete: ((SavedProductItem) -> Unit)?) {
    val colors = QrSwiftTokens.colors
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(colors.secondarySurface)
            .clickable { onOpen(item) }.padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)).background(colors.accentSoft), contentAlignment = Alignment.Center) {
            val model: Any? = item.imageModel?.let { if (it.startsWith("/")) File(it).takeIf(File::exists) else it }
            if (model != null) {
                SubcomposeAsyncImage(model = model, contentDescription = item.name, contentScale = ContentScale.Crop,
                    modifier = Modifier.size(40.dp), error = { Text(item.name.take(1).uppercase(), color = colors.accentOnSoft) })
            } else {
                Text(item.name.take(1).uppercase(), color = colors.accentOnSoft, fontWeight = FontWeight.Bold)
            }
        }
        Column(Modifier.weight(1f)) {
            Text(item.name, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(listOfNotNull(item.brand, item.code).joinToString(" • ").ifBlank { item.source },
                style = MaterialTheme.typography.labelSmall, color = colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (onDelete != null && item.memoryId != null) {
            IconButton(onClick = { onDelete(item) }) {
                Icon(Icons.Outlined.Close, contentDescription = "Remove ${item.name}", tint = colors.textSecondary)
            }
        }
    }
}

private const val MAX_SHOWN = 50
