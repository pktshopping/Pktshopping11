package com.example.ui.components

import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.ShoppingCart
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.AppLanguage
import com.example.data.Product
import com.example.data.WeightVariant
import com.example.ui.theme.HarvestGreen
import com.example.ui.theme.HarvestGreenDark
import com.example.ui.theme.PureWhite
import com.example.ui.theme.TurmericGold
import com.example.util.OrderMessageFormatter

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ProductDetailSheet(
    product: Product,
    language: AppLanguage,
    localizedContext: Context,
    onDismiss: () -> Unit,
    onAddToCart: (WeightVariant, Int) -> Unit,
    onBuyNow: (WeightVariant, Int) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val variants = product.variants
    val defaultIndex = remember(product.id) {
        variants.indexOfFirst { it.inStock() }.takeIf { it >= 0 } ?: 0
    }
    var selectedIndex by remember(product.id) { mutableIntStateOf(defaultIndex) }
    var quantity by remember(product.id, selectedIndex) { mutableIntStateOf(1) }

    val selectedVariant = variants.getOrNull(selectedIndex)
    val inStock = selectedVariant?.inStock() == true
    val maxQty = (selectedVariant?.stock ?: 0L).toInt().coerceAtLeast(1)
    val lineTotal = (selectedVariant?.price ?: 0.0) * quantity

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
                .testTag("product_detail_sheet"),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(210.dp)
                    .clip(RoundedCornerShape(20.dp))
            ) {
                ProductPhotoView(
                    imageUrl = product.imageUrl,
                    contentDescription = product.localizedName(language),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(210.dp)
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                        .size(40.dp)
                        .clip(RoundedCornerShape(50))
                ) {
                    Surface(
                        color = HarvestGreenDark.copy(alpha = 0.72f),
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.size(36.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Close",
                                tint = PureWhite,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }

            // Bilingual product names
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = product.localizedName(language),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                val secondaryName = if (language == AppLanguage.TAMIL) product.nameEn else product.nameTa
                if (secondaryName.isNotBlank() && secondaryName != product.localizedName(language)) {
                    Text(
                        text = secondaryName,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Description
            val desc = product.localizedDescription(language)
            if (desc.isNotBlank()) {
                Text(
                    text = desc,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Weight selection
            Text(
                text = localizedContext.getString(R.string.product_select_weight),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                variants.forEachIndexed { idx, variant ->
                    val isSelected = idx == selectedIndex
                    val variantInStock = variant.inStock()
                    Surface(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { selectedIndex = idx }
                            .testTag("weight_option_${variant.label}"),
                        shape = RoundedCornerShape(14.dp),
                        color = when {
                            isSelected -> HarvestGreen
                            !variantInStock -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                            else -> MaterialTheme.colorScheme.surfaceVariant
                        },
                        border = BorderStroke(
                            width = if (isSelected) 2.dp else 1.dp,
                            color = if (isSelected) TurmericGold else MaterialTheme.colorScheme.outline
                        )
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = variant.label,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = if (isSelected) PureWhite else MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = OrderMessageFormatter.formatInr(variant.price),
                                style = MaterialTheme.typography.labelMedium,
                                color = if (isSelected) TurmericGold else MaterialTheme.colorScheme.primary
                            )
                            if (!variantInStock) {
                                Text(
                                    text = localizedContext.getString(R.string.shop_out_of_stock),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isSelected) PureWhite.copy(alpha = 0.8f) else MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
            }

            // Stock + Quantity row
            if (selectedVariant != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            text = localizedContext.getString(R.string.product_select_quantity),
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = if (inStock) {
                                localizedContext.getString(R.string.shop_in_stock, selectedVariant.stock.toInt())
                            } else {
                                localizedContext.getString(R.string.shop_out_of_stock)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (inStock) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                        ) {
                            IconButton(
                                onClick = { if (quantity > 1) quantity-- },
                                enabled = inStock && quantity > 1,
                                modifier = Modifier
                                    .size(44.dp)
                                    .testTag("qty_minus_button")
                            ) {
                                Icon(Icons.Rounded.Remove, contentDescription = "Decrease quantity")
                            }
                        }

                        Text(
                            text = quantity.toString(),
                            style = MaterialTheme.typography.titleLarge,
                            modifier = Modifier.padding(horizontal = 8.dp)
                        )

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                        ) {
                            IconButton(
                                onClick = { if (quantity < maxQty) quantity++ },
                                enabled = inStock && quantity < maxQty,
                                modifier = Modifier
                                    .size(44.dp)
                                    .testTag("qty_plus_button")
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = "Increase quantity")
                            }
                        }
                    }
                }

                // Line Total summary bar
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${selectedVariant.label} × $quantity",
                            style = MaterialTheme.typography.titleSmall,
                            color = HarvestGreenDark
                        )
                        Text(
                            text = OrderMessageFormatter.formatInr(lineTotal),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = HarvestGreenDark
                        )
                    }
                }

                // Action buttons: Add to Cart + Buy Now
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { onAddToCart(selectedVariant, quantity) },
                        enabled = inStock,
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("add_to_cart_button"),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ShoppingCart,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = localizedContext.getString(R.string.product_add_to_cart),
                            style = MaterialTheme.typography.labelLarge
                        )
                    }

                    Button(
                        onClick = { onBuyNow(selectedVariant, quantity) },
                        enabled = inStock,
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("buy_now_button"),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = HarvestGreen,
                            contentColor = PureWhite
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.FlashOn,
                            contentDescription = null,
                            tint = TurmericGold,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = localizedContext.getString(R.string.product_buy_now),
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }
        }
    }
}
