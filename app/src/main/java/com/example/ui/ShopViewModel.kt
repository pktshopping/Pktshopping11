package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AppLanguage
import com.example.data.CartItem
import com.example.data.Category
import com.example.data.CustomerOrder
import com.example.data.LanguagePreferencesRepository
import com.example.data.OrderStatus
import com.example.data.Product
import com.example.data.StoreRepository
import com.example.data.StoreSettings
import com.example.data.WeightVariant
import com.example.util.OrderMessageFormatter
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

sealed interface ShopEvent {
    data class ShowMessage(val message: String) : ShopEvent
    data class LaunchWhatsAppOrder(val message: String) : ShopEvent
}

data class CheckoutFormState(
    val customerName: String = "",
    val customerPhone: String = "",
    val deliveryAddress: String = "",
    val notes: String = ""
)

@OptIn(ExperimentalCoroutinesApi::class)
class ShopViewModel(
    private val repository: StoreRepository,
    private val languageRepository: LanguagePreferencesRepository,
    val currentUserId: String,
    initialUserName: String = ""
) : ViewModel() {

    private val _isAdminResolved = MutableStateFlow<Boolean?>(null)
    val isAdmin: StateFlow<Boolean> = _isAdminResolved
        .map { it == true }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    val language: StateFlow<AppLanguage> = languageRepository.selectedLanguage
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), AppLanguage.ENGLISH)

    val categoriesState: StateFlow<UiState<List<Category>>> = _isAdminResolved
        .flatMapLatest { adminFlag ->
            if (adminFlag == null) {
                flowOf<UiState<List<Category>>>(UiState.Loading)
            } else {
                repository.observeCategories(includeInactive = adminFlag)
                    .map<List<Category>, UiState<List<Category>>> { UiState.Success(it) }
                    .catch { error -> emit(unwrapFirestoreFlowError(error, "Failed to load categories")) }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val productsState: StateFlow<UiState<List<Product>>> = _isAdminResolved
        .flatMapLatest { adminFlag ->
            if (adminFlag == null) {
                flowOf<UiState<List<Product>>>(UiState.Loading)
            } else {
                repository.observeProducts(includeInactive = adminFlag)
                    .map<List<Product>, UiState<List<Product>>> { UiState.Success(it) }
                    .catch { error -> emit(unwrapFirestoreFlowError(error, "Failed to load products")) }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val deliverySettings: StateFlow<StoreSettings> = repository.observeDeliverySettings()
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            Log.w(TAG, "Error observing delivery settings", firestoreError ?: error)
            emit(StoreSettings())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), StoreSettings())

    val ordersState: StateFlow<UiState<List<CustomerOrder>>> = _isAdminResolved
        .flatMapLatest { adminFlag ->
            if (adminFlag == null) {
                flowOf<UiState<List<CustomerOrder>>>(UiState.Loading)
            } else {
                repository.observeOrders(isAdmin = adminFlag, userId = currentUserId)
                    .map<List<CustomerOrder>, UiState<List<CustomerOrder>>> { UiState.Success(it) }
                    .catch { error -> emit(unwrapFirestoreFlowError(error, "Failed to load orders")) }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _selectedCategoryId = MutableStateFlow<String?>(null)
    val selectedCategoryId: StateFlow<String?> = _selectedCategoryId.asStateFlow()

    private val _cartItems = MutableStateFlow<List<CartItem>>(emptyList())
    val cartItems: StateFlow<List<CartItem>> = _cartItems.asStateFlow()

    private val _checkoutForm = MutableStateFlow(CheckoutFormState(customerName = initialUserName))
    val checkoutForm: StateFlow<CheckoutFormState> = _checkoutForm.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _events = MutableSharedFlow<ShopEvent>(extraBufferCapacity = 16)
    val events: SharedFlow<ShopEvent> = _events.asSharedFlow()

    init {
        viewModelScope.launch {
            _isAdminResolved.value = repository.checkIsCurrentUserAdmin()
        }
    }

    fun toggleLanguage() {
        setLanguage(language.value.toggled())
    }

    fun setLanguage(lang: AppLanguage) {
        viewModelScope.launch {
            languageRepository.setLanguage(lang)
        }
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun selectCategory(categoryId: String?) {
        _selectedCategoryId.value = categoryId
    }

    fun addToCart(product: Product, variant: WeightVariant, quantity: Int) {
        if (quantity <= 0 || !variant.inStock()) return
        val key = "${product.id}__${variant.label}"
        _cartItems.update { current ->
            val existingIndex = current.indexOfFirst { it.key == key }
            if (existingIndex >= 0) {
                current.mapIndexed { idx, item ->
                    if (idx == existingIndex) {
                        val updatedQty = (item.quantity + quantity).coerceAtMost(variant.stock.toInt().coerceAtLeast(1))
                        item.copy(quantity = updatedQty, unitPrice = variant.price, maxStock = variant.stock)
                    } else {
                        item
                    }
                }
            } else {
                current + CartItem(
                    productId = product.id,
                    productNameEn = product.nameEn,
                    productNameTa = product.nameTa,
                    imageUrl = product.imageUrl,
                    weightLabel = variant.label,
                    unitPrice = variant.price,
                    maxStock = variant.stock,
                    quantity = quantity.coerceAtMost(variant.stock.toInt().coerceAtLeast(1))
                )
            }
        }
    }

    fun updateCartItemQuantity(itemKey: String, delta: Int) {
        _cartItems.update { current ->
            current.mapNotNull { item ->
                if (item.key != itemKey) {
                    item
                } else {
                    val nextQty = item.quantity + delta
                    if (nextQty <= 0) null
                    else item.copy(quantity = nextQty.coerceAtMost(item.maxStock.toInt().coerceAtLeast(1)))
                }
            }
        }
    }

    fun removeCartItem(itemKey: String) {
        _cartItems.update { current -> current.filterNot { it.key == itemKey } }
    }

    fun updateCheckoutForm(transform: (CheckoutFormState) -> CheckoutFormState) {
        _checkoutForm.update(transform)
    }

    fun placeOrderAndLaunchWhatsApp() {
        val items = _cartItems.value
        val form = _checkoutForm.value
        val settings = deliverySettings.value
        val lang = language.value
        if (items.isEmpty()) {
            _events.tryEmit(ShopEvent.ShowMessage("Your cart is empty"))
            return
        }
        val subtotal = items.sumOf { it.lineTotal }
        val deliveryFee = settings.computeDeliveryFee(subtotal)
        val total = subtotal + deliveryFee

        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.placeOrder(
                customerName = form.customerName,
                customerPhone = form.customerPhone,
                deliveryAddress = form.deliveryAddress,
                notes = form.notes,
                cartItems = items,
                deliveryCharge = deliveryFee,
                language = lang
            )
            _isBusy.value = false
            result.onSuccess { orderId ->
                val message = OrderMessageFormatter.buildWhatsAppOrderMessage(
                    orderId = orderId,
                    customerName = form.customerName.trim(),
                    customerPhone = form.customerPhone.trim(),
                    deliveryAddress = form.deliveryAddress.trim(),
                    notes = form.notes.trim(),
                    items = items,
                    subtotal = subtotal,
                    deliveryCharge = deliveryFee,
                    totalAmount = total,
                    language = lang
                )
                _cartItems.value = emptyList()
                _checkoutForm.update { it.copy(notes = "") }
                _events.tryEmit(ShopEvent.LaunchWhatsAppOrder(message))
            }.onFailure { err ->
                _events.tryEmit(ShopEvent.ShowMessage(err.localizedMessage ?: "Unable to place order"))
            }
        }
    }

    // --- ADMIN OPERATIONS ---

    fun saveCategory(
        categoryId: String?,
        nameEn: String,
        nameTa: String,
        sortOrder: Long,
        active: Boolean,
        onSuccess: () -> Unit
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.saveCategory(categoryId, nameEn, nameTa, sortOrder, active)
            _isBusy.value = false
            result.onSuccess {
                _events.tryEmit(ShopEvent.ShowMessage("Category saved"))
                onSuccess()
            }.onFailure { err ->
                _events.tryEmit(ShopEvent.ShowMessage(err.localizedMessage ?: "Failed to save category"))
            }
        }
    }

    fun deleteCategory(categoryId: String) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.deleteCategory(categoryId)
            _isBusy.value = false
            result.onSuccess {
                _events.tryEmit(ShopEvent.ShowMessage("Category deleted"))
            }.onFailure { err ->
                _events.tryEmit(ShopEvent.ShowMessage(err.localizedMessage ?: "Failed to delete category"))
            }
        }
    }

    fun saveProduct(
        productId: String?,
        categoryId: String,
        nameEn: String,
        nameTa: String,
        descriptionEn: String,
        descriptionTa: String,
        imageUrl: String,
        active: Boolean,
        featured: Boolean,
        variants: List<WeightVariant>,
        onSuccess: () -> Unit
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.saveProduct(
                productId = productId,
                categoryId = categoryId,
                nameEn = nameEn,
                nameTa = nameTa,
                descriptionEn = descriptionEn,
                descriptionTa = descriptionTa,
                imageUrl = imageUrl,
                active = active,
                featured = featured,
                variants = variants
            )
            _isBusy.value = false
            result.onSuccess {
                _events.tryEmit(ShopEvent.ShowMessage("Product saved"))
                onSuccess()
            }.onFailure { err ->
                _events.tryEmit(ShopEvent.ShowMessage(err.localizedMessage ?: "Failed to save product"))
            }
        }
    }

    fun toggleProductActive(productId: String, active: Boolean) {
        viewModelScope.launch {
            val result = repository.toggleProductActive(productId, active)
            result.onFailure { err ->
                _events.tryEmit(ShopEvent.ShowMessage(err.localizedMessage ?: "Failed to update product"))
            }
        }
    }

    fun deleteProduct(productId: String) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.deleteProduct(productId)
            _isBusy.value = false
            result.onSuccess {
                _events.tryEmit(ShopEvent.ShowMessage("Product deleted"))
            }.onFailure { err ->
                _events.tryEmit(ShopEvent.ShowMessage(err.localizedMessage ?: "Failed to delete product"))
            }
        }
    }

    fun updateOrderStatus(orderId: String, status: OrderStatus) {
        viewModelScope.launch {
            val result = repository.updateOrderStatus(orderId, status)
            result.onSuccess {
                _events.tryEmit(ShopEvent.ShowMessage("Order updated: ${status.localizedLabel(language.value)}"))
            }.onFailure { err ->
                _events.tryEmit(ShopEvent.ShowMessage(err.localizedMessage ?: "Failed to update order"))
            }
        }
    }

    fun saveDeliverySettings(settings: StoreSettings) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.saveDeliverySettings(settings)
            _isBusy.value = false
            result.onSuccess {
                _events.tryEmit(ShopEvent.ShowMessage("Delivery settings saved"))
            }.onFailure { err ->
                _events.tryEmit(ShopEvent.ShowMessage(err.localizedMessage ?: "Failed to save settings"))
            }
        }
    }

    fun seedStarterCatalog() {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.seedStarterCatalog()
            _isBusy.value = false
            result.onSuccess {
                _events.tryEmit(ShopEvent.ShowMessage("Starter Masala & Oil catalog added!"))
            }.onFailure { err ->
                _events.tryEmit(ShopEvent.ShowMessage(err.localizedMessage ?: "Failed to add starter catalog"))
            }
        }
    }

    fun buildBackupJson(): String {
        val categories = (categoriesState.value as? UiState.Success)?.data ?: emptyList()
        val products = (productsState.value as? UiState.Success)?.data ?: emptyList()
        val orders = (ordersState.value as? UiState.Success)?.data ?: emptyList()
        return repository.buildBackupJson(categories, products, orders, deliverySettings.value)
    }

    fun importBackupJson(jsonText: String) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.importCatalogFromBackupJson(jsonText)
            _isBusy.value = false
            result.onSuccess { count ->
                _events.tryEmit(ShopEvent.ShowMessage("Imported $count items from backup"))
            }.onFailure { err ->
                _events.tryEmit(ShopEvent.ShowMessage(err.localizedMessage ?: "Invalid backup JSON file"))
            }
        }
    }

    private fun <T> unwrapFirestoreFlowError(error: Throwable, fallback: String): UiState<T> {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val rootError = firestoreError ?: error
        Log.w(TAG, fallback, rootError)
        return UiState.Error(rootError.localizedMessage ?: fallback)
    }

    private companion object {
        const val TAG = "ShopViewModel"
        const val STOP_TIMEOUT_MS = 5000L
    }
}
