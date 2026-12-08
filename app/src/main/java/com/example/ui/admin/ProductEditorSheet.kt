package com.example.ui.admin

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.AppLanguage
import com.example.data.Category
import com.example.data.PRESET_WEIGHT_OPTIONS
import com.example.data.Product
import com.example.data.WeightVariant
import com.example.ui.components.ProductPhotoView
import com.example.ui.theme.HarvestGreen
import com.example.ui.theme.HarvestGreenDark
import com.example.ui.theme.PureWhite
import com.example.ui.theme.TurmericGold
import com.example.util.ImageUtils
import kotlinx.coroutines.launch

private data class EditableVariant(
    val id: Long,
    val label: String,
    val priceText: String,
    val stockText: String,
    val available: Boolean
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProductEditorDialog(
    editingProduct: Product?,
    categories: List<Category>,
    language: AppLanguage,
    localizedContext: Context,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onSave: (
        productId: String?,
        categoryId: String,
        nameEn: String,
        nameTa: String,
        descEn: String,
        descTa: String,
        imageUrl: String,
        active: Boolean,
        featured: Boolean,
        variants: List<WeightVariant>
    ) -> Unit
) {
    val baseContext = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedCategoryId by remember(editingProduct, categories) {
        mutableStateOf(editingProduct?.categoryId?.takeIf { it.isNotBlank() } ?: categories.firstOrNull()?.id.orEmpty())
    }
    var nameEn by remember(editingProduct) { mutableStateOf(editingProduct?.nameEn.orEmpty()) }
    var nameTa by remember(editingProduct) { mutableStateOf(editingProduct?.nameTa.orEmpty()) }
    var descEn by remember(editingProduct) { mutableStateOf(editingProduct?.descriptionEn.orEmpty()) }
    var descTa by remember(editingProduct) { mutableStateOf(editingProduct?.descriptionTa.orEmpty()) }
    var imageUrl by remember(editingProduct) { mutableStateOf(editingProduct?.imageUrl.orEmpty()) }
    var active by remember(editingProduct) { mutableStateOf(editingProduct?.active ?: true) }
    var featured by remember(editingProduct) { mutableStateOf(editingProduct?.featured ?: false) }
    var customWeightInput by remember { mutableStateOf("") }
    var isProcessingPhoto by remember { mutableStateOf(false) }
    var validationError by remember { mutableStateOf<String?>(null) }

    var nextVariantId by remember { mutableStateOf(100L) }
    val variants = remember(editingProduct) {
        mutableStateListOf<EditableVariant>().apply {
            val existing = editingProduct?.variants.orEmpty()
            if (existing.isNotEmpty()) {
                existing.forEachIndexed { idx, v ->
                    add(
                        EditableVariant(
                            id = idx.toLong(),
                            label = v.label,
                            priceText = if (v.price % 1.0 == 0.0) v.price.toLong().toString() else v.price.toString(),
                            stockText = v.stock.toString(),
                            available = v.available
                        )
                    )
                }
            } else {
                add(EditableVariant(1L, "100g", "20", "50", true))
                add(EditableVariant(2L, "200g", "40", "40", true))
                add(EditableVariant(3L, "500g", "100", "25", true))
                add(EditableVariant(4L, "1kg", "200", "15", true))
            }
        }
    }

    // Zero-permission Android Photo Picker
    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            isProcessingPhoto = true
            validationError = null
            scope.launch {
                val res = ImageUtils.compressUriToDataUri(baseContext, uri)
                isProcessingPhoto = false
                res.onSuccess { encoded ->
                    imageUrl = encoded
                }.onFailure { err ->
                    validationError = err.localizedMessage ?: "Failed to process image"
                }
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .testTag("product_editor_dialog"),
            color = MaterialTheme.colorScheme.background
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header
                Surface(color = HarvestGreen, shadowElevation = 2.dp) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Rounded.Close, contentDescription = "Close", tint = PureWhite)
                        }
                        Text(
                            text = localizedContext.getString(
                                if (editingProduct == null) R.string.admin_add_product else R.string.admin_edit_product
                            ),
                            style = MaterialTheme.typography.titleLarge,
                            color = PureWhite,
                            modifier = Modifier.weight(1f).padding(horizontal = 8.dp)
                        )
                        Button(
                            onClick = {
                                val parsedVariants = variants.mapNotNull { row ->
                                    val lbl = row.label.trim()
                                    val price = row.priceText.trim().toDoubleOrNull()
                                    val stock = row.stockText.trim().toLongOrNull() ?: 0L
                                    if (lbl.isNotEmpty() && price != null && price >= 0.0) {
                                        WeightVariant(lbl, price, stock.coerceAtLeast(0L), row.available)
                                    } else {
                                        null
                                    }
                                }
                                when {
                                    selectedCategoryId.isBlank() ->
                                        validationError = "Please create/select a category first."
                                    nameEn.isBlank() ->
                                        validationError = "Please enter the English product name."
                                    parsedVariants.isEmpty() ->
                                        validationError = "Add at least one valid weight and price."
                                    else -> {
                                        validationError = null
                                        onSave(
                                            editingProduct?.id,
                                            selectedCategoryId,
                                            nameEn,
                                            nameTa.ifBlank { nameEn },
                                            descEn,
                                            descTa.ifBlank { descEn },
                                            imageUrl,
                                            active,
                                            featured,
                                            parsedVariants
                                        )
                                    }
                                }
                            },
                            enabled = !isSaving && !isProcessingPhoto,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.testTag("admin_save_product_button")
                        ) {
                            if (isSaving) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    color = TurmericGold,
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Text(localizedContext.getString(R.string.admin_save))
                            }
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    if (!validationError.isNullOrBlank()) {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = validationError!!,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }

                    // Photo picker + URL
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(84.dp)
                                        .clip(RoundedCornerShape(14.dp)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (isProcessingPhoto) {
                                        CircularProgressIndicator()
                                    } else {
                                        ProductPhotoView(
                                            imageUrl = imageUrl,
                                            contentDescription = localizedContext.getString(R.string.cd_product_photo),
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }
                                }

                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = {
                                            photoPicker.launch(
                                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                            )
                                        },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(46.dp)
                                            .testTag("admin_pick_photo_button"),
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(localizedContext.getString(R.string.admin_pick_photo))
                                    }

                                    // Quick built-in presets
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        listOf(
                                            "Masala" to "drawable:kulambu_masala",
                                            "Oil" to "drawable:chekku_oil",
                                            "Spices" to "drawable:store_banner"
                                        ).forEach { (label, key) ->
                                            FilterChip(
                                                selected = imageUrl == key,
                                                onClick = { imageUrl = key },
                                                label = { Text(label, style = MaterialTheme.typography.labelSmall) }
                                            )
                                        }
                                    }
                                }
                            }

                            OutlinedTextField(
                                value = if (imageUrl.startsWith("data:image/")) "" else imageUrl,
                                onValueChange = { imageUrl = it },
                                label = { Text(localizedContext.getString(R.string.admin_photo_url)) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp)
                            )
                        }
                    }

                    // Category Selection
                    Text(
                        text = localizedContext.getString(R.string.admin_select_category),
                        style = MaterialTheme.typography.titleSmall
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        categories.forEach { cat ->
                            FilterChip(
                                selected = selectedCategoryId == cat.id,
                                onClick = { selectedCategoryId = cat.id },
                                label = { Text(cat.localizedName(language)) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = HarvestGreen,
                                    selectedLabelColor = PureWhite
                                )
                            )
                        }
                    }

                    // Bilingual Name & Description Fields
                    OutlinedTextField(
                        value = nameEn,
                        onValueChange = { nameEn = it },
                        label = { Text(localizedContext.getString(R.string.admin_name_en)) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_product_name_en"),
                        shape = RoundedCornerShape(12.dp)
                    )

                    OutlinedTextField(
                        value = nameTa,
                        onValueChange = { nameTa = it },
                        label = { Text(localizedContext.getString(R.string.admin_name_ta)) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_product_name_ta"),
                        shape = RoundedCornerShape(12.dp)
                    )

                    OutlinedTextField(
                        value = descEn,
                        onValueChange = { descEn = it },
                        label = { Text(localizedContext.getString(R.string.admin_desc_en)) },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    )

                    OutlinedTextField(
                        value = descTa,
                        onValueChange = { descTa = it },
                        label = { Text(localizedContext.getString(R.string.admin_desc_ta)) },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    )

                    // Toggles
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(localizedContext.getString(R.string.admin_product_enabled), style = MaterialTheme.typography.bodyMedium)
                                Switch(checked = active, onCheckedChange = { active = it })
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(localizedContext.getString(R.string.admin_product_featured), style = MaterialTheme.typography.bodyMedium)
                                Switch(checked = featured, onCheckedChange = { featured = it })
                            }
                        }
                    }

                    // Weight & Pricing Manager
                    Text(
                        text = localizedContext.getString(R.string.admin_weights_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )

                    // Quick-add preset weight buttons: 50g, 100g, 200g, 250g, 400g, 500g, 1kg
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        PRESET_WEIGHT_OPTIONS.forEach { preset ->
                            val alreadyAdded = variants.any { it.label.equals(preset, ignoreCase = true) }
                            FilterChip(
                                selected = alreadyAdded,
                                onClick = {
                                    if (!alreadyAdded && variants.size < 15) {
                                        variants.add(
                                            EditableVariant(
                                                id = nextVariantId++,
                                                label = preset,
                                                priceText = "",
                                                stockText = "25",
                                                available = true
                                            )
                                        )
                                    }
                                },
                                label = { Text("+ $preset") }
                            )
                        }
                    }

                    // Custom weight add row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = customWeightInput,
                            onValueChange = { customWeightInput = it },
                            label = { Text(localizedContext.getString(R.string.admin_custom_weight_hint)) },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp)
                        )
                        Button(
                            onClick = {
                                val trimmed = customWeightInput.trim()
                                if (trimmed.isNotEmpty() && variants.size < 15) {
                                    variants.add(
                                        EditableVariant(
                                            id = nextVariantId++,
                                            label = trimmed,
                                            priceText = "",
                                            stockText = "20",
                                            available = true
                                        )
                                    )
                                    customWeightInput = ""
                                }
                            },
                            modifier = Modifier.height(52.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(localizedContext.getString(R.string.admin_add_custom_weight))
                        }
                    }

                    // Individual Weight Variant Cards
                    variants.forEachIndexed { index, row ->
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Surface(
                                        color = MaterialTheme.colorScheme.secondaryContainer,
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        Text(
                                            text = row.label,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = HarvestGreenDark,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                                        )
                                    }

                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Switch(
                                            checked = row.available,
                                            onCheckedChange = { checked ->
                                                variants[index] = row.copy(available = checked)
                                            }
                                        )
                                        IconButton(
                                            onClick = { if (variants.size > 1) variants.removeAt(index) },
                                            enabled = variants.size > 1
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.DeleteOutline,
                                                contentDescription = "Remove weight",
                                                tint = MaterialTheme.colorScheme.error
                                            )
                                        }
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    OutlinedTextField(
                                        value = row.priceText,
                                        onValueChange = { v -> variants[index] = row.copy(priceText = v) },
                                        label = { Text(localizedContext.getString(R.string.admin_price_label)) },
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(12.dp)
                                    )
                                    OutlinedTextField(
                                        value = row.stockText,
                                        onValueChange = { v -> variants[index] = row.copy(stockText = v) },
                                        label = { Text(localizedContext.getString(R.string.admin_stock_label)) },
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(12.dp)
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(24.dp))
                }
            }
        }
    }
}
