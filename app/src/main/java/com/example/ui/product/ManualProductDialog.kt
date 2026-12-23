package com.example.ui.product

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.product.UserProductInput

/**
 * Form for a barcode that no database knows. Saved only on this phone. Only the product name is required;
 * everything else stays "not listed" unless the person fills it in (nothing is guessed).
 */
@Composable
fun ManualProductDialog(
    barcode: String,
    isSaving: Boolean,
    onSave: (UserProductInput) -> Unit,
    onDismiss: () -> Unit
) {
    var name by rememberSaveable { mutableStateOf("") }
    var brand by rememberSaveable { mutableStateOf("") }
    var manufacturer by rememberSaveable { mutableStateOf("") }
    var quantity by rememberSaveable { mutableStateOf("") }
    var category by rememberSaveable { mutableStateOf("") }
    var origin by rememberSaveable { mutableStateOf("") }
    var mrp by rememberSaveable { mutableStateOf("") }
    var imageUrl by rememberSaveable { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        title = { Text("Add product") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()).testTag("manual_product_dialog"),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Barcode $barcode. Saved on this phone only.", style = MaterialTheme.typography.bodySmall)
                ManualField("Product name (required)", name, { name = it }, "manual_product_name")
                ManualField("Brand", brand, { brand = it }, "manual_product_brand")
                ManualField("Manufacturer", manufacturer, { manufacturer = it }, "manual_product_manufacturer")
                ManualField("Quantity, e.g. 500 g", quantity, { quantity = it }, "manual_product_quantity")
                ManualField("Category", category, { category = it }, "manual_product_category")
                ManualField("Country of origin", origin, { origin = it }, "manual_product_origin")
                ManualField("MRP", mrp, { mrp = it }, "manual_product_mrp")
                ManualField("Image link (https://…)", imageUrl, { imageUrl = it }, "manual_product_image")
            }
        },
        confirmButton = {
            TextButton(
                enabled = !isSaving && name.isNotBlank(),
                onClick = {
                    onSave(
                        UserProductInput(
                            name = name,
                            brand = brand,
                            manufacturer = manufacturer,
                            quantity = quantity,
                            category = category,
                            countryOfOrigin = origin,
                            mrp = mrp,
                            imageUrl = imageUrl
                        )
                    )
                },
                modifier = Modifier.testTag("manual_product_save")
            ) { Text(if (isSaving) "Saving…" else "Save") }
        },
        dismissButton = {
            TextButton(enabled = !isSaving, onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun ManualField(label: String, value: String, onChange: (String) -> Unit, tag: String) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth().testTag(tag)
    )
}
