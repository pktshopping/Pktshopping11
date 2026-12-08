package com.example.ui.admin

import android.content.Context
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Chat
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.AppLanguage
import com.example.data.Category
import com.example.data.CustomerOrder
import com.example.data.OrderStatus
import com.example.data.Product
import com.example.data.StoreSettings
import com.example.data.WeightVariant
import com.example.ui.UiState
import com.example.ui.components.ProductPhotoView
import com.example.ui.theme.HarvestGreen
import com.example.ui.theme.HarvestGreenDark
import com.example.ui.theme.PureWhite
import com.example.ui.theme.TurmericGold
import com.example.ui.theme.WhatsAppGreen
import com.example.util.ExternalIntents
import com.example.util.OrderMessageFormatter
import java.text.SimpleDateFormat
import java.util.Locale

@Composable
fun AdminPanelScreen(
    localizedContext: Context,
    language: AppLanguage,
    isAdmin: Boolean,
    categoriesState: UiState<List<Category>>,
    productsState: UiState<List<Product>>,
    ordersState: UiState<List<CustomerOrder>>,
    deliverySettings: StoreSettings,
    isBusy: Boolean,
    initialOpenAddProduct: Boolean = false,
    onClose: () -> Unit,
    onSwitchGoogleAccount: () -> Unit,
    onSaveProduct: (String?, String, String, String, String, String, String, Boolean, Boolean, List<WeightVariant>, () -> Unit) -> Unit,
    onToggleProductActive: (String, Boolean) -> Unit,
    onDeleteProduct: (String) -> Unit,
    onSaveCategory: (String?, String, String, Long, Boolean, () -> Unit) -> Unit,
    onDeleteCategory: (String) -> Unit,
    onUpdateOrderStatus: (String, OrderStatus) -> Unit,
    onSaveDeliverySettings: (StoreSettings) -> Unit,
    onSeedStarterCatalog: () -> Unit,
    onBuildBackupJson: () -> String,
    onImportBackupJson: (String) -> Unit,
    onShowMessage: (String) -> Unit
) {
    BackHandler { onClose() }

    val baseContext = LocalContext.current
    var selectedTab by remember { mutableIntStateOf(0) }
    var showProductEditor by remember(initialOpenAddProduct) { mutableStateOf(initialOpenAddProduct) }
    var editingProduct by remember { mutableStateOf<Product?>(null) }
    var showCategoryDialog by remember { mutableStateOf(false) }
    var editingCategory by remember { mutableStateOf<Category?>(null) }
    var deletingProduct by remember { mutableStateOf<Product?>(null) }

    val categories = (categoriesState as? UiState.Success)?.data ?: emptyList()
    val products = (productsState as? UiState.Success)?.data ?: emptyList()
    val orders = (ordersState as? UiState.Success)?.data ?: emptyList()

    // Zero-permission SAF Backup Export (.json)
    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            runCatching {
                val json = onBuildBackupJson()
                baseContext.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(json.toByteArray(Charsets.UTF_8))
                }
            }.onSuccess {
                onShowMessage("Backup exported successfully!")
            }.onFailure {
                onShowMessage("Failed to save backup file")
            }
        }
    }

    // Zero-permission SAF Backup Import (.json)
    val importBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                baseContext.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            }.onSuccess { text ->
                if (!text.isNullOrBlank()) {
                    onImportBackupJson(text)
                }
            }.onFailure {
                onShowMessage("Unable to read selected backup file")
            }
        }
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .testTag("admin_panel_screen"),
        topBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(HarvestGreen)
                    .statusBarsPadding()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(58.dp)
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onClose, modifier = Modifier.testTag("admin_back_button")) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = localizedContext.getString(R.string.nav_back),
                            tint = PureWhite
                        )
                    }
                    Text(
                        text = localizedContext.getString(R.string.admin_panel_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = PureWhite,
                        modifier = Modifier.weight(1f)
                    )
                }

                if (isAdmin) {
                    val tabs = listOf(
                        "${localizedContext.getString(R.string.admin_tab_products)} (${products.size})",
                        "${localizedContext.getString(R.string.admin_tab_categories)} (${categories.size})",
                        "${localizedContext.getString(R.string.admin_tab_orders)} (${orders.size})",
                        localizedContext.getString(R.string.admin_tab_settings)
                    )
                    ScrollableTabRow(
                        selectedTabIndex = selectedTab,
                        containerColor = HarvestGreenDark,
                        contentColor = TurmericGold,
                        edgePadding = 12.dp
                    ) {
                        tabs.forEachIndexed { idx, title ->
                            Tab(
                                selected = selectedTab == idx,
                                onClick = { selectedTab = idx },
                                text = {
                                    Text(
                                        text = title,
                                        color = if (selectedTab == idx) TurmericGold else PureWhite.copy(alpha = 0.8f)
                                    )
                                },
                                modifier = Modifier.testTag("admin_tab_$idx")
                            )
                        }
                    }
                }
            }
        },
        floatingActionButton = {
            if (isAdmin && (selectedTab == 0 || selectedTab == 1)) {
                FloatingActionButton(
                    onClick = {
                        if (selectedTab == 0) {
                            editingProduct = null
                            showProductEditor = true
                        } else {
                            editingCategory = null
                            showCategoryDialog = true
                        }
                    },
                    containerColor = HarvestGreen,
                    contentColor = TurmericGold,
                    modifier = Modifier.testTag("admin_fab_add")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = localizedContext.getString(
                            if (selectedTab == 0) R.string.admin_add_product else R.string.admin_add_category
                        )
                    )
                }
            }
        }
    ) { innerPadding ->
        if (!isAdmin) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Card(
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(48.dp)
                        )
                        Text(
                            text = localizedContext.getString(R.string.admin_access_denied_title),
                            style = MaterialTheme.typography.headlineSmall,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = localizedContext.getString(R.string.admin_access_denied_body),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        Button(
                            onClick = onSwitchGoogleAccount,
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Text(localizedContext.getString(R.string.auth_switch_account))
                        }
                    }
                }
            }
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .background(MaterialTheme.colorScheme.background)
            ) {
                when (selectedTab) {
                    0 -> AdminProductsTab(
                        localizedContext = localizedContext,
                        language = language,
                        products = products,
                        onEdit = {
                            editingProduct = it
                            showProductEditor = true
                        },
                        onToggleActive = onToggleProductActive,
                        onRequestDelete = { deletingProduct = it },
                        onSeedStarterCatalog = onSeedStarterCatalog
                    )

                    1 -> AdminCategoriesTab(
                        localizedContext = localizedContext,
                        language = language,
                        categories = categories,
                        onEdit = {
                            editingCategory = it
                            showCategoryDialog = true
                        },
                        onDelete = onDeleteCategory
                    )

                    2 -> AdminOrdersTab(
                        localizedContext = localizedContext,
                        language = language,
                        orders = orders,
                        onUpdateStatus = onUpdateOrderStatus,
                        onCallCustomer = { phone ->
                            ExternalIntents.openValidatedExternalUri(
                                baseContext,
                                android.net.Uri.parse("tel:$phone")
                            )
                        },
                        onWhatsAppCustomer = { phone ->
                            val digits = phone.filter { it.isDigit() }
                            val waUri = android.net.Uri.parse("https://wa.me/$digits")
                            ExternalIntents.openValidatedExternalUri(baseContext, waUri)
                        }
                    )

                    3 -> AdminSettingsAndBackupTab(
                        localizedContext = localizedContext,
                        settings = deliverySettings,
                        isBusy = isBusy,
                        onSaveSettings = onSaveDeliverySettings,
                        onExportFile = {
                            exportBackupLauncher.launch("pktshopping_backup.json")
                        },
                        onShareBackup = {
                            val json = onBuildBackupJson()
                            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "application/json"
                                putExtra(Intent.EXTRA_SUBJECT, "PKTSHOPPING Store Backup")
                                putExtra(Intent.EXTRA_TEXT, json)
                            }
                            baseContext.startActivity(Intent.createChooser(sendIntent, "Share PKTSHOPPING Backup"))
                        },
                        onImportFile = {
                            importBackupLauncher.launch(arrayOf("application/json", "text/*"))
                        }
                    )
                }
            }
        }
    }

    if (showProductEditor && isAdmin) {
        ProductEditorDialog(
            editingProduct = editingProduct,
            categories = categories,
            language = language,
            localizedContext = localizedContext,
            isSaving = isBusy,
            onDismiss = { showProductEditor = false },
            onSave = { id, catId, nameEn, nameTa, descEn, descTa, imageUrl, active, featured, variants ->
                onSaveProduct(id, catId, nameEn, nameTa, descEn, descTa, imageUrl, active, featured, variants) {
                    showProductEditor = false
                }
            }
        )
    }

    if (showCategoryDialog && isAdmin) {
        CategoryEditorDialog(
            editingCategory = editingCategory,
            localizedContext = localizedContext,
            onDismiss = { showCategoryDialog = false },
            onSave = { id, nameEn, nameTa, sortOrder, active ->
                onSaveCategory(id, nameEn, nameTa, sortOrder, active) {
                    showCategoryDialog = false
                }
            }
        )
    }

    val toDelete = deletingProduct
    if (toDelete != null) {
        AlertDialog(
            onDismissRequest = { deletingProduct = null },
            title = { Text(localizedContext.getString(R.string.admin_delete)) },
            text = { Text("${toDelete.localizedName(language)}?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteProduct(toDelete.id)
                        deletingProduct = null
                    }
                ) {
                    Text(localizedContext.getString(R.string.admin_delete), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingProduct = null }) {
                    Text(localizedContext.getString(R.string.admin_cancel))
                }
            }
        )
    }
}

@Composable
private fun AdminProductsTab(
    localizedContext: Context,
    language: AppLanguage,
    products: List<Product>,
    onEdit: (Product) -> Unit,
    onToggleActive: (String, Boolean) -> Unit,
    onRequestDelete: (Product) -> Unit,
    onSeedStarterCatalog: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (products.isEmpty()) {
            item(key = "seed_card") {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = localizedContext.getString(R.string.shop_empty_admin_body),
                            style = MaterialTheme.typography.bodyMedium,
                            color = HarvestGreenDark
                        )
                        Button(
                            onClick = onSeedStarterCatalog,
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(localizedContext.getString(R.string.admin_load_starter))
                        }
                    }
                }
            }
        }

        items(products, key = { it.id }) { product ->
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    ProductPhotoView(
                        imageUrl = product.imageUrl,
                        contentDescription = product.localizedName(language),
                        modifier = Modifier
                            .size(68.dp)
                            .clip(RoundedCornerShape(12.dp))
                    )
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            text = product.localizedName(language),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = product.variants.joinToString(", ") {
                                "${it.label}: ${OrderMessageFormatter.formatInr(it.price)}"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Switch(
                                checked = product.active,
                                onCheckedChange = { onToggleActive(product.id, it) }
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            IconButton(onClick = { onEdit(product) }) {
                                Icon(Icons.Rounded.Edit, contentDescription = "Edit", tint = MaterialTheme.colorScheme.primary)
                            }
                            IconButton(onClick = { onRequestDelete(product) }) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete", tint = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(72.dp)) }
    }
}

@Composable
private fun AdminCategoriesTab(
    localizedContext: Context,
    language: AppLanguage,
    categories: List<Category>,
    onEdit: (Category) -> Unit,
    onDelete: (String) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items(categories, key = { it.id }) { cat ->
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = cat.nameEn, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(text = cat.nameTa, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = { onEdit(cat) }) {
                        Icon(Icons.Rounded.Edit, contentDescription = "Edit category", tint = MaterialTheme.colorScheme.primary)
                    }
                    IconButton(onClick = { onDelete(cat.id) }) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete category", tint = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
        item { Spacer(modifier = Modifier.height(72.dp)) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AdminOrdersTab(
    localizedContext: Context,
    language: AppLanguage,
    orders: List<CustomerOrder>,
    onUpdateStatus: (String, OrderStatus) -> Unit,
    onCallCustomer: (String) -> Unit,
    onWhatsAppCustomer: (String) -> Unit
) {
    if (orders.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            Text(
                text = localizedContext.getString(R.string.orders_empty_title),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        items(orders, key = { it.id }) { order ->
            val currentStatus = order.statusEnum()
            val dateText = remember(order.createdAt) {
                val d = order.createdAt?.toDate()
                if (d != null) SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()).format(d) else ""
            }
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "#${order.id.take(8).uppercase()} • ${order.customerName}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = OrderMessageFormatter.formatInr(order.totalAmount),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    if (dateText.isNotBlank()) {
                        Text(text = dateText, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }

                    Text(text = "${order.customerPhone} • ${order.deliveryAddress}", style = MaterialTheme.typography.bodyMedium)

                    order.items.forEach { item ->
                        Text(
                            text = "• ${item.localizedName(language)} (${item.weightLabel}) × ${item.quantity} = ${OrderMessageFormatter.formatInr(item.lineTotal)}",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { onCallCustomer(order.customerPhone) },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.height(40.dp)
                        ) {
                            Icon(Icons.Rounded.Call, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(localizedContext.getString(R.string.action_call_store), style = MaterialTheme.typography.labelSmall)
                        }
                        Button(
                            onClick = { onWhatsAppCustomer(order.customerPhone) },
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = WhatsAppGreen, contentColor = PureWhite),
                            modifier = Modifier.height(40.dp)
                        ) {
                            Icon(Icons.Rounded.Chat, contentDescription = null, tint = TurmericGold, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(localizedContext.getString(R.string.nav_whatsapp), style = MaterialTheme.typography.labelSmall)
                        }
                    }

                    HorizontalDivider()

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        OrderStatus.entries.forEach { st ->
                            FilterChip(
                                selected = currentStatus == st,
                                onClick = { if (currentStatus != st) onUpdateStatus(order.id, st) },
                                label = { Text(st.localizedLabel(language), style = MaterialTheme.typography.labelSmall) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = HarvestGreen,
                                    selectedLabelColor = PureWhite
                                )
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminSettingsAndBackupTab(
    localizedContext: Context,
    settings: StoreSettings,
    isBusy: Boolean,
    onSaveSettings: (StoreSettings) -> Unit,
    onExportFile: () -> Unit,
    onShareBackup: () -> Unit,
    onImportFile: () -> Unit
) {
    var deliveryFee by remember(settings) { mutableStateOf(settings.deliveryCharge.toLong().toString()) }
    var freeAbove by remember(settings) { mutableStateOf(settings.freeDeliveryAbove.toLong().toString()) }
    var homeDeliveryEnabled by remember(settings) { mutableStateOf(settings.homeDeliveryEnabled) }
    var areaEn by remember(settings) { mutableStateOf(settings.serviceAreaEn) }
    var areaTa by remember(settings) { mutableStateOf(settings.serviceAreaTa) }
    var addrEn by remember(settings) { mutableStateOf(settings.businessAddressEn) }
    var addrTa by remember(settings) { mutableStateOf(settings.businessAddressTa) }
    var whatsapp by remember(settings) { mutableStateOf(settings.whatsappNumber) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = localizedContext.getString(R.string.admin_delivery_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(localizedContext.getString(R.string.admin_home_delivery_toggle))
                    Switch(checked = homeDeliveryEnabled, onCheckedChange = { homeDeliveryEnabled = it })
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = deliveryFee,
                        onValueChange = { deliveryFee = it },
                        label = { Text(localizedContext.getString(R.string.admin_delivery_fee_label)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    )
                    OutlinedTextField(
                        value = freeAbove,
                        onValueChange = { freeAbove = it },
                        label = { Text(localizedContext.getString(R.string.admin_free_above_label)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    )
                }

                OutlinedTextField(
                    value = areaEn,
                    onValueChange = { areaEn = it },
                    label = { Text(localizedContext.getString(R.string.admin_service_area_en)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )
                OutlinedTextField(
                    value = areaTa,
                    onValueChange = { areaTa = it },
                    label = { Text(localizedContext.getString(R.string.admin_service_area_ta)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )
                OutlinedTextField(
                    value = addrEn,
                    onValueChange = { addrEn = it },
                    label = { Text(localizedContext.getString(R.string.admin_address_en)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )
                OutlinedTextField(
                    value = addrTa,
                    onValueChange = { addrTa = it },
                    label = { Text(localizedContext.getString(R.string.admin_address_ta)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )
                OutlinedTextField(
                    value = whatsapp,
                    onValueChange = { whatsapp = it },
                    label = { Text(localizedContext.getString(R.string.admin_whatsapp_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )

                Button(
                    onClick = {
                        onSaveSettings(
                            StoreSettings(
                                deliveryCharge = deliveryFee.toDoubleOrNull() ?: 30.0,
                                freeDeliveryAbove = freeAbove.toDoubleOrNull() ?: 499.0,
                                homeDeliveryEnabled = homeDeliveryEnabled,
                                serviceAreaEn = areaEn,
                                serviceAreaTa = areaTa,
                                businessAddressEn = addrEn,
                                businessAddressTa = addrTa,
                                whatsappNumber = whatsapp
                            )
                        )
                    },
                    enabled = !isBusy,
                    modifier = Modifier.fillMaxWidth().height(50.dp).testTag("admin_save_settings_button"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text(localizedContext.getString(R.string.admin_save_settings))
                }
            }
        }

        // Free Backup & Export Section
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = localizedContext.getString(R.string.admin_backup_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = localizedContext.getString(R.string.admin_backup_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Button(
                    onClick = onExportFile,
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("admin_export_backup_button"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Rounded.CloudDownload, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(localizedContext.getString(R.string.admin_export_file))
                }

                OutlinedButton(
                    onClick = onShareBackup,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Rounded.Share, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(localizedContext.getString(R.string.admin_share_backup))
                }

                OutlinedButton(
                    onClick = onImportFile,
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("admin_import_backup_button"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Rounded.CloudUpload, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(localizedContext.getString(R.string.admin_import_backup))
                }
            }
        }
    }
}

@Composable
private fun CategoryEditorDialog(
    editingCategory: Category?,
    localizedContext: Context,
    onDismiss: () -> Unit,
    onSave: (String?, String, String, Long, Boolean) -> Unit
) {
    var nameEn by remember(editingCategory) { mutableStateOf(editingCategory?.nameEn.orEmpty()) }
    var nameTa by remember(editingCategory) { mutableStateOf(editingCategory?.nameTa.orEmpty()) }
    var sortOrder by remember(editingCategory) { mutableStateOf((editingCategory?.sortOrder ?: 1L).toString()) }
    var active by remember(editingCategory) { mutableStateOf(editingCategory?.active ?: true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                localizedContext.getString(
                    if (editingCategory == null) R.string.admin_add_category else R.string.admin_edit_category
                )
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = nameEn,
                    onValueChange = { nameEn = it },
                    label = { Text(localizedContext.getString(R.string.admin_cat_name_en)) },
                    singleLine = true
                )
                OutlinedTextField(
                    value = nameTa,
                    onValueChange = { nameTa = it },
                    label = { Text(localizedContext.getString(R.string.admin_cat_name_ta)) },
                    singleLine = true
                )
                OutlinedTextField(
                    value = sortOrder,
                    onValueChange = { sortOrder = it },
                    label = { Text(localizedContext.getString(R.string.admin_sort_order)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(localizedContext.getString(R.string.admin_product_enabled))
                    Switch(checked = active, onCheckedChange = { active = it })
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (nameEn.isNotBlank()) {
                        onSave(
                            editingCategory?.id,
                            nameEn,
                            nameTa.ifBlank { nameEn },
                            sortOrder.toLongOrNull() ?: 1L,
                            active
                        )
                    }
                }
            ) {
                Text(localizedContext.getString(R.string.admin_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(localizedContext.getString(R.string.admin_cancel))
            }
        }
    )
}
