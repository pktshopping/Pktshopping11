package com.example.ui

import android.app.Activity
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.ContactPhone
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.ShoppingCart
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.ContactPhone
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.ShoppingCart
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.R
import com.example.data.AppLanguage
import com.example.data.LanguagePreferencesRepository
import com.example.data.Product
import com.example.data.StoreConfig
import com.example.data.StoreRepository
import com.example.data.rememberLocalizedContext
import com.example.ui.admin.AdminPanelScreen
import com.example.ui.components.AuthScreen
import com.example.ui.components.CartCheckoutScreen
import com.example.ui.components.ContactUsScreen
import com.example.ui.components.CustomerShopScreen
import com.example.ui.components.ProductDetailSheet
import com.example.ui.components.SecureStoreWebView
import com.example.ui.components.SplashOverlay
import com.example.ui.components.StoreErrorState
import com.example.ui.theme.HarvestGreen
import com.example.ui.theme.HarvestGreenDark
import com.example.ui.theme.PktShoppingTheme
import com.example.ui.theme.PureWhite
import com.example.ui.theme.TurmericGold
import com.example.util.ExternalIntents
import com.example.util.authStateFlow
import com.example.util.signOutUser
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch

enum class RootTab {
    SHOP,
    CART,
    WEBSITE,
    CONTACT
}

@Composable
fun PktShoppingApp(
    shellViewModel: MainViewModel = viewModel()
) {
    val shellState by shellViewModel.uiState.collectAsStateWithLifecycle()
    val currentUser by Firebase.auth.authStateFlow()
        .collectAsStateWithLifecycle(initialValue = Firebase.auth.currentUser)

    val localizedContext = rememberLocalizedContext(shellState.language)

    PktShoppingTheme(isTamil = shellState.language == AppLanguage.TAMIL) {
        Box(modifier = Modifier.fillMaxSize()) {
            val user = currentUser
            if (user == null) {
                AuthScreen(
                    localizedContext = localizedContext,
                    language = shellState.language,
                    onToggleLanguage = { shellViewModel.toggleLanguage() },
                    onAuthSuccess = { /* AuthStateFlow transitions automatically */ }
                )
            } else {
                // Key composition and ViewModel by authenticated UID for strict multi-account isolation
                key(user.uid) {
                    AuthenticatedStoreShell(
                        currentUserId = user.uid,
                        userEmail = user.email,
                        userDisplayName = user.displayName.orEmpty(),
                        shellViewModel = shellViewModel,
                        shellState = shellState
                    )
                }
            }

            // Branded PKTSHOPPING Splash Screen
            SplashOverlay(
                visible = shellState.showSplash,
                localizedContext = localizedContext
            )
        }
    }
}

@Composable
private fun AuthenticatedStoreShell(
    currentUserId: String,
    userEmail: String?,
    userDisplayName: String,
    shellViewModel: MainViewModel,
    shellState: MainUiState
) {
    val baseContext = LocalContext.current
    val credentialManager = remember(baseContext) { CredentialManager.create(baseContext) }
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val shopViewModel: ShopViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                ShopViewModel(
                    repository = StoreRepository(db),
                    languageRepository = LanguagePreferencesRepository(app),
                    currentUserId = currentUserId,
                    initialUserName = userDisplayName
                )
            }
        }
    )

    val isAdmin by shopViewModel.isAdmin.collectAsStateWithLifecycle()
    val language by shopViewModel.language.collectAsStateWithLifecycle()
    val categoriesState by shopViewModel.categoriesState.collectAsStateWithLifecycle()
    val productsState by shopViewModel.productsState.collectAsStateWithLifecycle()
    val ordersState by shopViewModel.ordersState.collectAsStateWithLifecycle()
    val deliverySettings by shopViewModel.deliverySettings.collectAsStateWithLifecycle()
    val searchQuery by shopViewModel.searchQuery.collectAsStateWithLifecycle()
    val selectedCategoryId by shopViewModel.selectedCategoryId.collectAsStateWithLifecycle()
    val cartItems by shopViewModel.cartItems.collectAsStateWithLifecycle()
    val checkoutForm by shopViewModel.checkoutForm.collectAsStateWithLifecycle()
    val isBusy by shopViewModel.isBusy.collectAsStateWithLifecycle()

    val localizedContext = rememberLocalizedContext(language)

    var activeTab by remember { mutableStateOf(RootTab.SHOP) }
    var selectedProductForDetail by remember { mutableStateOf<Product?>(null) }
    var showAdminPanel by remember { mutableStateOf(false) }
    var openAdminAddProduct by remember { mutableStateOf(false) }
    var lastBackPressTime by remember { mutableLongStateOf(0L) }

    val showMessage: (String) -> Unit = { msg ->
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(msg)
        }
    }

    LaunchedEffect(shopViewModel) {
        shopViewModel.events.collect { event ->
            when (event) {
                is ShopEvent.ShowMessage -> showMessage(event.message)
                is ShopEvent.LaunchWhatsAppOrder -> {
                    val opened = ExternalIntents.openWhatsAppOrder(baseContext, event.message)
                    if (!opened) {
                        showMessage(localizedContext.getString(R.string.msg_action_unavailable))
                    }
                }
            }
        }
    }

    val launchWhatsAppDirect: () -> Unit = {
        val prefill = localizedContext.getString(R.string.whatsapp_prefill_message)
        val launched = ExternalIntents.openWhatsAppOrder(baseContext, prefill)
        if (!launched) showMessage(localizedContext.getString(R.string.msg_action_unavailable))
    }

    val launchCallStore: () -> Unit = {
        val launched = ExternalIntents.dialStorePhone(baseContext)
        if (!launched) showMessage(localizedContext.getString(R.string.msg_action_unavailable))
    }

    val launchMaps: () -> Unit = {
        val launched = ExternalIntents.openStoreInMaps(baseContext)
        if (!launched) showMessage(localizedContext.getString(R.string.msg_action_unavailable))
    }

    val copyAddress: () -> Unit = {
        ExternalIntents.copyToClipboard(
            context = baseContext,
            label = localizedContext.getString(R.string.contact_address_label),
            text = deliverySettings.businessAddressEn.ifBlank { StoreConfig.ADDRESS_ENGLISH }
        )
        showMessage(localizedContext.getString(R.string.msg_address_copied))
    }

    val performSignOut: () -> Unit = {
        showAdminPanel = false
        signOutUser(credentialManager = credentialManager, scope = scope)
    }

    if (showAdminPanel) {
        AdminPanelScreen(
            localizedContext = localizedContext,
            language = language,
            isAdmin = isAdmin,
            categoriesState = categoriesState,
            productsState = productsState,
            ordersState = ordersState,
            deliverySettings = deliverySettings,
            isBusy = isBusy,
            initialOpenAddProduct = openAdminAddProduct,
            onClose = {
                showAdminPanel = false
                openAdminAddProduct = false
            },
            onSwitchGoogleAccount = performSignOut,
            onSaveProduct = shopViewModel::saveProduct,
            onToggleProductActive = shopViewModel::toggleProductActive,
            onDeleteProduct = shopViewModel::deleteProduct,
            onSaveCategory = shopViewModel::saveCategory,
            onDeleteCategory = shopViewModel::deleteCategory,
            onUpdateOrderStatus = shopViewModel::updateOrderStatus,
            onSaveDeliverySettings = shopViewModel::saveDeliverySettings,
            onSeedStarterCatalog = shopViewModel::seedStarterCatalog,
            onBuildBackupJson = shopViewModel::buildBackupJson,
            onImportBackupJson = shopViewModel::importBackupJson,
            onShowMessage = showMessage
        )
        return
    }

    BackHandler(enabled = !shellState.showSplash) {
        when {
            selectedProductForDetail != null -> selectedProductForDetail = null
            activeTab == RootTab.WEBSITE && shellState.canGoBack -> shellViewModel.navigateBack()
            activeTab != RootTab.SHOP -> activeTab = RootTab.SHOP
            else -> {
                val now = System.currentTimeMillis()
                if (now - lastBackPressTime < 2000L) {
                    (baseContext as? Activity)?.finish()
                } else {
                    lastBackPressTime = now
                    showMessage(localizedContext.getString(R.string.msg_press_back_again))
                }
            }
        }
    }

    val cartBadgeCount = cartItems.sumOf { it.quantity }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                PktTopAppBar(
                    localizedContext = localizedContext,
                    language = language,
                    isAdmin = isAdmin,
                    isWebLoading = activeTab == RootTab.WEBSITE && shellState.isWebLoading,
                    webProgress = shellState.webProgress,
                    isOnline = shellState.isOnline,
                    onOpenAdmin = {
                        openAdminAddProduct = false
                        showAdminPanel = true
                    },
                    onToggleLanguage = { shopViewModel.toggleLanguage() }
                )
            },
            bottomBar = {
                if (!useRail) {
                    PktBottomBar(
                        localizedContext = localizedContext,
                        activeTab = activeTab,
                        cartBadgeCount = cartBadgeCount,
                        onSelectTab = { activeTab = it }
                    )
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    PktNavigationRail(
                        localizedContext = localizedContext,
                        activeTab = activeTab,
                        cartBadgeCount = cartBadgeCount,
                        onSelectTab = { activeTab = it }
                    )
                }

                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    // Keep website WebView mounted once Website tab is opened so user browsing state persists
                    var websiteMounted by remember { mutableStateOf(false) }
                    if (activeTab == RootTab.WEBSITE) {
                        websiteMounted = true
                    }

                    if (websiteMounted) {
                        Column(modifier = Modifier.fillMaxSize()) {
                            // Compact Website Controls Bar (Back / Home / Reload)
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outline)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        IconButton(
                                            onClick = { shellViewModel.navigateBack() },
                                            enabled = shellState.canGoBack,
                                            modifier = Modifier.testTag("web_back_button")
                                        ) {
                                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = localizedContext.getString(R.string.nav_back))
                                        }
                                        IconButton(
                                            onClick = { shellViewModel.navigateHome() },
                                            modifier = Modifier.testTag("web_home_button")
                                        ) {
                                            Icon(Icons.Rounded.Home, contentDescription = localizedContext.getString(R.string.nav_home))
                                        }
                                    }
                                    Text(
                                        text = "laketomart.com",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    IconButton(
                                        onClick = { shellViewModel.reloadStore() },
                                        modifier = Modifier.testTag("web_reload_button")
                                    ) {
                                        Icon(Icons.Rounded.Refresh, contentDescription = localizedContext.getString(R.string.action_reload))
                                    }
                                }
                            }

                            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                                SecureStoreWebView(
                                    webCommands = shellViewModel.webCommands,
                                    onPageStarted = shellViewModel::onPageStarted,
                                    onPageFinished = shellViewModel::onPageFinished,
                                    onProgressChanged = shellViewModel::onProgressChanged,
                                    onMainFrameError = shellViewModel::onMainFrameError,
                                    onExternalLaunchFailed = {
                                        showMessage(localizedContext.getString(R.string.msg_action_unavailable))
                                    }
                                )
                                if (shellState.webError != WebLoadError.None) {
                                    StoreErrorState(
                                        error = shellState.webError,
                                        localizedContext = localizedContext,
                                        onRetry = { shellViewModel.reloadStore() },
                                        onWhatsAppOrder = launchWhatsAppDirect,
                                        onCallStore = launchCallStore
                                    )
                                }
                            }
                        }
                    }

                    when (activeTab) {
                        RootTab.SHOP -> {
                            CustomerShopScreen(
                                localizedContext = localizedContext,
                                language = language,
                                isAdmin = isAdmin,
                                categoriesState = categoriesState,
                                productsState = productsState,
                                deliverySettings = deliverySettings,
                                searchQuery = searchQuery,
                                selectedCategoryId = selectedCategoryId,
                                onSearchChange = shopViewModel::updateSearchQuery,
                                onSelectCategory = shopViewModel::selectCategory,
                                onProductClick = { selectedProductForDetail = it },
                                onOpenWebsite = { activeTab = RootTab.WEBSITE },
                                onWhatsAppDirect = launchWhatsAppDirect,
                                onSeedStarterCatalog = { shopViewModel.seedStarterCatalog() },
                                onOpenAdminAddProduct = {
                                    openAdminAddProduct = true
                                    showAdminPanel = true
                                }
                            )
                        }

                        RootTab.CART -> {
                            CartCheckoutScreen(
                                localizedContext = localizedContext,
                                language = language,
                                cartItems = cartItems,
                                deliverySettings = deliverySettings,
                                checkoutForm = checkoutForm,
                                ordersState = ordersState,
                                isSubmitting = isBusy,
                                onUpdateQuantity = shopViewModel::updateCartItemQuantity,
                                onRemoveItem = shopViewModel::removeCartItem,
                                onUpdateForm = shopViewModel::updateCheckoutForm,
                                onPlaceOrderWhatsApp = { shopViewModel.placeOrderAndLaunchWhatsApp() },
                                onGoToShop = { activeTab = RootTab.SHOP }
                            )
                        }

                        RootTab.WEBSITE -> { /* Mounted above */ }

                        RootTab.CONTACT -> {
                            ContactUsScreen(
                                localizedContext = localizedContext,
                                selectedLanguage = language,
                                deliverySettings = deliverySettings,
                                userEmail = userEmail,
                                isAdmin = isAdmin,
                                onSelectLanguage = shopViewModel::setLanguage,
                                onWhatsAppOrder = launchWhatsAppDirect,
                                onCallStore = launchCallStore,
                                onOpenMaps = launchMaps,
                                onCopyAddress = copyAddress,
                                onBrowseWebsite = { activeTab = RootTab.WEBSITE },
                                onOpenAdminPanel = {
                                    openAdminAddProduct = false
                                    showAdminPanel = true
                                },
                                onSignOut = performSignOut
                            )
                        }
                    }
                }
            }
        }
    }

    val detailProduct = selectedProductForDetail
    if (detailProduct != null) {
        ProductDetailSheet(
            product = detailProduct,
            language = language,
            localizedContext = localizedContext,
            onDismiss = { selectedProductForDetail = null },
            onAddToCart = { variant, qty ->
                shopViewModel.addToCart(detailProduct, variant, qty)
                selectedProductForDetail = null
                showMessage(localizedContext.getString(R.string.product_added_to_cart))
            },
            onBuyNow = { variant, qty ->
                shopViewModel.addToCart(detailProduct, variant, qty)
                selectedProductForDetail = null
                activeTab = RootTab.CART
            }
        )
    }
}

@Composable
private fun PktTopAppBar(
    localizedContext: Context,
    language: AppLanguage,
    isAdmin: Boolean,
    isWebLoading: Boolean,
    webProgress: Int,
    isOnline: Boolean,
    onOpenAdmin: () -> Unit,
    onToggleLanguage: () -> Unit
) {
    val animatedProgress by animateFloatAsState(
        targetValue = (webProgress / 100f).coerceIn(0.08f, 1f),
        label = "webview_progress"
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(HarvestGreen)
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(60.dp)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(HarvestGreenDark)
                    .border(1.5.dp, TurmericGold, CircleShape)
                    .padding(1.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_pktshopping_logo_1796715514280),
                    contentDescription = localizedContext.getString(R.string.cd_brand_logo),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().clip(CircleShape)
                )
            }

            Spacer(modifier = Modifier.width(10.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = localizedContext.getString(R.string.app_name),
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = PureWhite,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = localizedContext.getString(R.string.brand_subtitle),
                    style = MaterialTheme.typography.labelSmall,
                    color = TurmericGold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Quick Admin shortcut in top bar for verified Admin
            if (isAdmin) {
                IconButton(
                    onClick = onOpenAdmin,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("top_bar_admin_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AdminPanelSettings,
                        contentDescription = localizedContext.getString(R.string.admin_panel_title),
                        tint = TurmericGold
                    )
                }
            }

            Surface(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .height(38.dp)
                    .clip(RoundedCornerShape(50))
                    .clickable(onClick = onToggleLanguage)
                    .testTag("language_toggle_button"),
                color = TurmericGold,
                shape = RoundedCornerShape(50),
                border = BorderStroke(1.dp, PureWhite.copy(alpha = 0.45f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Translate,
                        contentDescription = localizedContext.getString(R.string.action_switch_language),
                        tint = HarvestGreenDark,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = language.toggled().badgeLabel,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = HarvestGreenDark
                    )
                }
            }
        }

        if (isWebLoading) {
            LinearProgressIndicator(
                progress = { animatedProgress },
                modifier = Modifier.fillMaxWidth().height(3.dp),
                color = TurmericGold,
                trackColor = HarvestGreenDark
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp)
                    .background(TurmericGold.copy(alpha = 0.5f))
            )
        }

        AnimatedVisibility(
            visible = !isOnline,
            enter = expandVertically(),
            exit = shrinkVertically()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(HarvestGreenDark)
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(Icons.Rounded.WifiOff, contentDescription = null, tint = TurmericGold, modifier = Modifier.size(15.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = localizedContext.getString(R.string.banner_offline_status),
                    style = MaterialTheme.typography.labelSmall,
                    color = PureWhite
                )
            }
        }
    }
}

@Composable
private fun PktBottomBar(
    localizedContext: Context,
    activeTab: RootTab,
    cartBadgeCount: Int,
    onSelectTab: (RootTab) -> Unit
) {
    val itemColors = NavigationBarItemDefaults.colors(
        selectedIconColor = HarvestGreenDark,
        selectedTextColor = MaterialTheme.colorScheme.primary,
        indicatorColor = MaterialTheme.colorScheme.secondaryContainer,
        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
    )

    NavigationBar(
        containerColor = MaterialTheme.colorScheme.surface,
        tonalElevation = 4.dp,
        modifier = Modifier.testTag("bottom_navigation_bar")
    ) {
        NavigationBarItem(
            selected = activeTab == RootTab.SHOP,
            onClick = { onSelectTab(RootTab.SHOP) },
            modifier = Modifier.testTag("nav_shop_button"),
            icon = {
                Icon(
                    imageVector = if (activeTab == RootTab.SHOP) Icons.Rounded.Storefront else Icons.Outlined.Storefront,
                    contentDescription = localizedContext.getString(R.string.nav_shop)
                )
            },
            label = { Text(localizedContext.getString(R.string.nav_shop), maxLines = 1) },
            colors = itemColors
        )

        NavigationBarItem(
            selected = activeTab == RootTab.CART,
            onClick = { onSelectTab(RootTab.CART) },
            modifier = Modifier.testTag("nav_cart_button"),
            icon = {
                BadgedBox(
                    badge = {
                        if (cartBadgeCount > 0) {
                            Badge(containerColor = HarvestGreen, contentColor = TurmericGold) {
                                Text(cartBadgeCount.toString())
                            }
                        }
                    }
                ) {
                    Icon(
                        imageVector = if (activeTab == RootTab.CART) Icons.Rounded.ShoppingCart else Icons.Outlined.ShoppingCart,
                        contentDescription = localizedContext.getString(R.string.nav_cart)
                    )
                }
            },
            label = { Text(localizedContext.getString(R.string.nav_cart), maxLines = 1) },
            colors = itemColors
        )

        NavigationBarItem(
            selected = activeTab == RootTab.WEBSITE,
            onClick = { onSelectTab(RootTab.WEBSITE) },
            modifier = Modifier.testTag("nav_website_button"),
            icon = {
                Icon(
                    imageVector = if (activeTab == RootTab.WEBSITE) Icons.Rounded.Public else Icons.Outlined.Public,
                    contentDescription = localizedContext.getString(R.string.nav_website)
                )
            },
            label = { Text(localizedContext.getString(R.string.nav_website), maxLines = 1) },
            colors = itemColors
        )

        NavigationBarItem(
            selected = activeTab == RootTab.CONTACT,
            onClick = { onSelectTab(RootTab.CONTACT) },
            modifier = Modifier.testTag("nav_contact_button"),
            icon = {
                Icon(
                    imageVector = if (activeTab == RootTab.CONTACT) Icons.Rounded.ContactPhone else Icons.Outlined.ContactPhone,
                    contentDescription = localizedContext.getString(R.string.nav_contact)
                )
            },
            label = { Text(localizedContext.getString(R.string.nav_contact), maxLines = 1) },
            colors = itemColors
        )
    }
}

@Composable
private fun PktNavigationRail(
    localizedContext: Context,
    activeTab: RootTab,
    cartBadgeCount: Int,
    onSelectTab: (RootTab) -> Unit
) {
    val itemColors = NavigationRailItemDefaults.colors(
        selectedIconColor = HarvestGreenDark,
        selectedTextColor = MaterialTheme.colorScheme.primary,
        indicatorColor = MaterialTheme.colorScheme.secondaryContainer,
        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
    )

    NavigationRail(
        containerColor = MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .navigationBarsPadding()
            .testTag("side_navigation_rail")
    ) {
        Spacer(modifier = Modifier.height(12.dp))
        NavigationRailItem(
            selected = activeTab == RootTab.SHOP,
            onClick = { onSelectTab(RootTab.SHOP) },
            icon = { Icon(Icons.Rounded.Storefront, contentDescription = localizedContext.getString(R.string.nav_shop)) },
            label = { Text(localizedContext.getString(R.string.nav_shop)) },
            colors = itemColors
        )
        NavigationRailItem(
            selected = activeTab == RootTab.CART,
            onClick = { onSelectTab(RootTab.CART) },
            icon = {
                BadgedBox(
                    badge = {
                        if (cartBadgeCount > 0) {
                            Badge(containerColor = HarvestGreen, contentColor = TurmericGold) {
                                Text(cartBadgeCount.toString())
                            }
                        }
                    }
                ) {
                    Icon(Icons.Rounded.ShoppingCart, contentDescription = localizedContext.getString(R.string.nav_cart))
                }
            },
            label = { Text(localizedContext.getString(R.string.nav_cart)) },
            colors = itemColors
        )
        NavigationRailItem(
            selected = activeTab == RootTab.WEBSITE,
            onClick = { onSelectTab(RootTab.WEBSITE) },
            icon = { Icon(Icons.Rounded.Public, contentDescription = localizedContext.getString(R.string.nav_website)) },
            label = { Text(localizedContext.getString(R.string.nav_website)) },
            colors = itemColors
        )
        NavigationRailItem(
            selected = activeTab == RootTab.CONTACT,
            onClick = { onSelectTab(RootTab.CONTACT) },
            icon = { Icon(Icons.Rounded.ContactPhone, contentDescription = localizedContext.getString(R.string.nav_contact)) },
            label = { Text(localizedContext.getString(R.string.nav_contact)) },
            colors = itemColors
        )
    }
}
