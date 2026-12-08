package com.example.data

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import org.json.JSONArray
import org.json.JSONObject

class StoreRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    companion object {
        const val OWNER_ADMIN_EMAIL = "vinoth92.08@gmail.com"
        const val DELIVERY_SETTINGS_DOC_ID = "delivery"
    }

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("Please sign in with Google first.")
    }

    suspend fun checkIsCurrentUserAdmin(): Boolean {
        val user = auth.currentUser ?: return false
        if (user.isEmailVerified && user.email.equals(OWNER_ADMIN_EMAIL, ignoreCase = true)) {
            return true
        }
        return try {
            val doc = db.collection("admins").document(user.uid).get().await()
            doc.exists()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, "admins/${user.uid}")
            false
        }
    }

    fun observeCategories(includeInactive: Boolean): Flow<List<Category>> = flow {
        val uid = requireUserId()
        val path = "categories"
        val query = if (includeInactive) {
            db.collection(path)
        } else {
            db.collection(path).whereEqualTo("active", true)
        }
        emitAll(
            query.snapshots()
                .map { snapshot ->
                    snapshot.toObjects(Category::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedWith(compareBy<Category> { it.sortOrder }.thenBy { it.nameEn.lowercase() })
                }
                .catch { error ->
                    logStreamErrorIfActive(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    fun observeProducts(includeInactive: Boolean): Flow<List<Product>> = flow {
        val uid = requireUserId()
        val path = "products"
        val query = if (includeInactive) {
            db.collection(path)
        } else {
            db.collection(path).whereEqualTo("active", true)
        }
        emitAll(
            query.snapshots()
                .map { snapshot ->
                    snapshot.toObjects(Product::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedWith(
                            compareByDescending<Product> { it.featured }
                                .thenByDescending { it.createdAt ?: Timestamp(0, 0) }
                        )
                }
                .catch { error ->
                    logStreamErrorIfActive(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    fun observeDeliverySettings(): Flow<StoreSettings> = flow {
        val uid = requireUserId()
        val path = "store_settings/$DELIVERY_SETTINGS_DOC_ID"
        emitAll(
            db.collection("store_settings")
                .document(DELIVERY_SETTINGS_DOC_ID)
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(
                            StoreSettings::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        ) ?: StoreSettings()
                    } else {
                        StoreSettings()
                    }
                }
                .catch { error ->
                    logStreamErrorIfActive(error, OperationType.GET, path, uid)
                    throw error
                }
        )
    }

    fun observeOrders(isAdmin: Boolean, userId: String): Flow<List<CustomerOrder>> = flow {
        val uid = requireUserId()
        val path = "orders"
        val query = if (isAdmin) {
            db.collection(path)
        } else {
            db.collection(path).whereEqualTo("userId", userId)
        }
        emitAll(
            query.snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        CustomerOrder::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    logStreamErrorIfActive(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    suspend fun saveCategory(
        categoryId: String?,
        nameEn: String,
        nameTa: String,
        sortOrder: Long,
        active: Boolean
    ): Result<String> {
        val cleanEn = nameEn.trim()
        val cleanTa = nameTa.trim().ifBlank { cleanEn }
        if (cleanEn.isEmpty() || cleanEn.length > 80) {
            return Result.failure(IllegalArgumentException("Category English name must be 1–80 characters."))
        }
        if (cleanTa.isEmpty() || cleanTa.length > 120) {
            return Result.failure(IllegalArgumentException("Category Tamil name must be 1–120 characters."))
        }
        val safeOrder = sortOrder.coerceIn(0L, 10000L)
        var docPath = "categories/${categoryId ?: "new"}"
        var opType = OperationType.CREATE
        return try {
            requireUserId()
            val docRef = if (categoryId.isNullOrBlank()) {
                db.collection("categories").document()
            } else {
                db.collection("categories").document(categoryId)
            }
            docPath = docRef.path
            val alreadyExists = !categoryId.isNullOrBlank() && docRef.get().await().exists()
            opType = if (alreadyExists) OperationType.UPDATE else OperationType.CREATE
            if (!alreadyExists) {
                val payload = mapOf(
                    "nameEn" to cleanEn,
                    "nameTa" to cleanTa,
                    "sortOrder" to safeOrder,
                    "active" to active,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
            } else {
                val updates = mapOf(
                    "nameEn" to cleanEn,
                    "nameTa" to cleanTa,
                    "sortOrder" to safeOrder,
                    "active" to active,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.update(updates).await()
            }
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, opType, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteCategory(categoryId: String): Result<Unit> {
        val docPath = "categories/$categoryId"
        return try {
            requireUserId()
            require(categoryId.isNotBlank()) { "Category ID cannot be blank" }
            db.collection("categories").document(categoryId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveProduct(
        productId: String?,
        categoryId: String,
        nameEn: String,
        nameTa: String,
        descriptionEn: String,
        descriptionTa: String,
        imageUrl: String,
        active: Boolean,
        featured: Boolean,
        variants: List<WeightVariant>
    ): Result<String> {
        val cleanEn = nameEn.trim()
        val cleanTa = nameTa.trim().ifBlank { cleanEn }
        val cleanDescEn = descriptionEn.trim().take(1500)
        val cleanDescTa = descriptionTa.trim().ifBlank { cleanDescEn }.take(2000)
        val cleanImage = imageUrl.trim()
        val cleanVariants = variants
            .filter { it.label.isNotBlank() && it.price >= 0.0 }
            .take(15)

        if (categoryId.isBlank()) {
            return Result.failure(IllegalArgumentException("Please select a category."))
        }
        if (cleanEn.isEmpty() || cleanEn.length > 120) {
            return Result.failure(IllegalArgumentException("English product name must be 1–120 characters."))
        }
        if (cleanTa.isEmpty() || cleanTa.length > 160) {
            return Result.failure(IllegalArgumentException("Tamil product name must be 1–160 characters."))
        }
        if (cleanImage.length > 120000) {
            return Result.failure(IllegalArgumentException("Selected image is too large. Please pick another photo."))
        }
        if (cleanVariants.isEmpty()) {
            return Result.failure(IllegalArgumentException("Add at least one weight and price option."))
        }

        var docPath = "products/${productId ?: "new"}"
        var opType = OperationType.CREATE
        return try {
            requireUserId()
            val docRef = if (productId.isNullOrBlank()) {
                db.collection("products").document()
            } else {
                db.collection("products").document(productId)
            }
            docPath = docRef.path
            val alreadyExists = !productId.isNullOrBlank() && docRef.get().await().exists()
            opType = if (alreadyExists) OperationType.UPDATE else OperationType.CREATE
            val variantMaps = cleanVariants.map { it.toMap() }
            if (!alreadyExists) {
                val payload = mapOf(
                    "categoryId" to categoryId,
                    "nameEn" to cleanEn,
                    "nameTa" to cleanTa,
                    "descriptionEn" to cleanDescEn,
                    "descriptionTa" to cleanDescTa,
                    "imageUrl" to cleanImage,
                    "active" to active,
                    "featured" to featured,
                    "variants" to variantMaps,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
            } else {
                val updates = mapOf(
                    "categoryId" to categoryId,
                    "nameEn" to cleanEn,
                    "nameTa" to cleanTa,
                    "descriptionEn" to cleanDescEn,
                    "descriptionTa" to cleanDescTa,
                    "imageUrl" to cleanImage,
                    "active" to active,
                    "featured" to featured,
                    "variants" to variantMaps,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.update(updates).await()
            }
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, opType, docPath)
            Result.failure(e)
        }
    }

    suspend fun toggleProductActive(productId: String, active: Boolean): Result<Unit> {
        val docPath = "products/$productId"
        return try {
            requireUserId()
            require(productId.isNotBlank()) { "Product ID cannot be blank" }
            db.collection("products").document(productId).update(
                mapOf(
                    "active" to active,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteProduct(productId: String): Result<Unit> {
        val docPath = "products/$productId"
        return try {
            requireUserId()
            require(productId.isNotBlank()) { "Product ID cannot be blank" }
            db.collection("products").document(productId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveDeliverySettings(settings: StoreSettings): Result<Unit> {
        val docPath = "store_settings/$DELIVERY_SETTINGS_DOC_ID"
        if (settings.deliveryCharge < 0 || settings.deliveryCharge > 50000) {
            return Result.failure(IllegalArgumentException("Invalid delivery charge."))
        }
        if (settings.freeDeliveryAbove < 0 || settings.freeDeliveryAbove > 1000000) {
            return Result.failure(IllegalArgumentException("Invalid free delivery threshold."))
        }
        return try {
            requireUserId()
            val payload = mapOf(
                "deliveryCharge" to settings.deliveryCharge,
                "freeDeliveryAbove" to settings.freeDeliveryAbove,
                "homeDeliveryEnabled" to settings.homeDeliveryEnabled,
                "serviceAreaEn" to settings.serviceAreaEn.trim().ifBlank { "Pattukkottai" }.take(200),
                "serviceAreaTa" to settings.serviceAreaTa.trim().ifBlank { "பட்டுக்கோட்டை" }.take(300),
                "businessAddressEn" to settings.businessAddressEn.trim().ifBlank { StoreConfig.ADDRESS_ENGLISH }.take(300),
                "businessAddressTa" to settings.businessAddressTa.trim().ifBlank { "கீழப்பாளையம், பட்டுக்கோட்டை, தமிழ்நாடு" }.take(400),
                "whatsappNumber" to settings.whatsappNumber.trim().ifBlank { StoreConfig.PHONE_DISPLAY }.take(25),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("store_settings").document(DELIVERY_SETTINGS_DOC_ID).set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun placeOrder(
        customerName: String,
        customerPhone: String,
        deliveryAddress: String,
        notes: String,
        cartItems: List<CartItem>,
        deliveryCharge: Double,
        language: AppLanguage
    ): Result<String> {
        val cleanName = customerName.trim()
        val cleanPhone = customerPhone.trim()
        val cleanAddress = deliveryAddress.trim()
        val cleanNotes = notes.trim().take(300)

        if (cleanName.isEmpty() || cleanName.length > 100) {
            return Result.failure(IllegalArgumentException("Please enter your name."))
        }
        if (cleanPhone.length < 7 || cleanPhone.length > 25) {
            return Result.failure(IllegalArgumentException("Please enter a valid phone number."))
        }
        if (cleanAddress.length < 5 || cleanAddress.length > 400) {
            return Result.failure(IllegalArgumentException("Please enter your complete delivery address."))
        }
        if (cartItems.isEmpty() || cartItems.size > 50) {
            return Result.failure(IllegalArgumentException("Your cart is empty."))
        }

        val subtotal = cartItems.sumOf { it.lineTotal }
        val safeDelivery = deliveryCharge.coerceIn(0.0, 50000.0)
        val total = subtotal + safeDelivery

        val lineItems = cartItems.map { item ->
            OrderLineItem(
                productId = item.productId,
                productNameEn = item.productNameEn,
                productNameTa = item.productNameTa,
                weightLabel = item.weightLabel,
                unitPrice = item.unitPrice,
                quantity = item.quantity.toLong(),
                lineTotal = item.lineTotal
            ).toMap()
        }

        var docPath = "orders/new"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("orders").document()
            docPath = docRef.path
            val payload = mutableMapOf<String, Any>(
                "userId" to uid,
                "customerName" to cleanName,
                "customerPhone" to cleanPhone,
                "deliveryAddress" to cleanAddress,
                "items" to lineItems,
                "subtotal" to subtotal,
                "deliveryCharge" to safeDelivery,
                "totalAmount" to total,
                "status" to OrderStatus.NEW.name,
                "languageCode" to language.code,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (cleanNotes.isNotEmpty()) {
                payload["notes"] = cleanNotes
            }
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateOrderStatus(orderId: String, status: OrderStatus): Result<Unit> {
        val docPath = "orders/$orderId"
        return try {
            requireUserId()
            require(orderId.isNotBlank()) { "Order ID cannot be blank" }
            db.collection("orders").document(orderId).update(
                mapOf(
                    "status" to status.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    /**
     * One-tap starter catalog for Admin so PKTSHOPPING has authentic Masala, Wood-Pressed Oil,
     * Pickles, and Grocery categories and sample editable items ready immediately.
     */
    suspend fun seedStarterCatalog(): Result<Unit> {
        return try {
            requireUserId()
            val masalaId = saveCategory(
                categoryId = "cat_masala",
                nameEn = "Masala Powders",
                nameTa = "மசாலா பொடிகள்",
                sortOrder = 1L,
                active = true
            ).getOrThrow()
            val oilId = saveCategory(
                categoryId = "cat_oil",
                nameEn = "Wood-Pressed Oils",
                nameTa = "மரச்செக்கு எண்ணெய்கள்",
                sortOrder = 2L,
                active = true
            ).getOrThrow()
            val pickleId = saveCategory(
                categoryId = "cat_pickles",
                nameEn = "Homemade Pickles",
                nameTa = "வீட்டு ஊறுகாய்",
                sortOrder = 3L,
                active = true
            ).getOrThrow()
            val groceryId = saveCategory(
                categoryId = "cat_grocery",
                nameEn = "Traditional Grocery",
                nameTa = "பாரம்பரிய மளிகை",
                sortOrder = 4L,
                active = true
            ).getOrThrow()

            saveProduct(
                productId = "prod_kulambu_masala",
                categoryId = masalaId,
                nameEn = "Kulambu Masala",
                nameTa = "குழம்பு மசாலா",
                descriptionEn = "Freshly roasted and ground Pattukkottai homemade kulambu chilli masala made with sun-dried chilies, coriander, turmeric, and aromatic spices.",
                descriptionTa = "வெயிலில் உலர்த்திய மிளகாய், மல்லி, மஞ்சள் மற்றும் நறுமண மசாலாக்களால் தயாரிக்கப்பட்ட பட்டுக்கோட்டை வீட்டு குழம்பு மசாலா.",
                imageUrl = "drawable:kulambu_masala",
                active = true,
                featured = true,
                variants = listOf(
                    WeightVariant("100g", 20.0, 50L, true),
                    WeightVariant("200g", 40.0, 40L, true),
                    WeightVariant("400g", 80.0, 30L, true),
                    WeightVariant("500g", 100.0, 25L, true),
                    WeightVariant("1kg", 200.0, 20L, true)
                )
            ).getOrThrow()

            saveProduct(
                productId = "prod_sambar_powder",
                categoryId = masalaId,
                nameEn = "Pure Sambar Powder",
                nameTa = "தூய சாம்பார் பொடி",
                descriptionEn = "Aromatic traditional Tamil Nadu sambar podi blended from farm-fresh dals and spices with zero artificial colors.",
                descriptionTa = "செயற்கை நிறமிகள் இல்லாமல் இயற்கையான பருப்பு மற்றும் மசாலாக்களால் அரைத்த பாரம்பரிய சாம்பார் பொடி.",
                imageUrl = "drawable:store_banner",
                active = true,
                featured = true,
                variants = listOf(
                    WeightVariant("50g", 15.0, 60L, true),
                    WeightVariant("100g", 28.0, 50L, true),
                    WeightVariant("250g", 65.0, 35L, true),
                    WeightVariant("500g", 125.0, 20L, true)
                )
            ).getOrThrow()

            saveProduct(
                productId = "prod_groundnut_oil",
                categoryId = oilId,
                nameEn = "Mara Chekku Groundnut Oil",
                nameTa = "மரச்செக்கு கடலை எண்ணெய்",
                descriptionEn = "100% pure cold-pressed wood-extracted groundnut oil from Keelapalaiyam, Pattukkottai. Unrefined and rich in natural aroma.",
                descriptionTa = "கீழப்பாளையம், பட்டுக்கோட்டையில் பாரம்பரிய மரச்செக்கில் ஆட்டிய 100% சுத்தமான கடலை எண்ணெய்.",
                imageUrl = "drawable:chekku_oil",
                active = true,
                featured = true,
                variants = listOf(
                    WeightVariant("500ml", 145.0, 40L, true),
                    WeightVariant("1L", 280.0, 35L, true),
                    WeightVariant("5L", 1350.0, 10L, true)
                )
            ).getOrThrow()

            saveProduct(
                productId = "prod_gingelly_oil",
                categoryId = oilId,
                nameEn = "Mara Chekku Gingelly Oil",
                nameTa = "மரச்செக்கு நல்லெண்ணெய்",
                descriptionEn = "Pure wood-pressed black sesame oil blended with palm jaggery for authentic South Indian cooking.",
                descriptionTa = "பனை வெல்லம் சேர்த்து மரச்செக்கில் ஆட்டிய சுத்தமான கருப்பு எள் நல்லெண்ணெய்.",
                imageUrl = "drawable:chekku_oil",
                active = true,
                featured = false,
                variants = listOf(
                    WeightVariant("250ml", 105.0, 30L, true),
                    WeightVariant("500ml", 200.0, 30L, true),
                    WeightVariant("1L", 390.0, 20L, true)
                )
            ).getOrThrow()

            saveProduct(
                productId = "prod_mango_pickle",
                categoryId = pickleId,
                nameEn = "Traditional Mango Pickle",
                nameTa = "பாரம்பரிய மாங்காய் ஊறுகாய்",
                descriptionEn = "Tangy sun-cured tender mango pickle prepared with cold-pressed gingelly oil and homemade masala.",
                descriptionTa = "மரச்செக்கு நல்லெண்ணெய் மற்றும் வீட்டு மசாலாவுடன் தயாரித்த சுவையான மாங்காய் ஊறுகாய்.",
                imageUrl = "drawable:store_banner",
                active = true,
                featured = false,
                variants = listOf(
                    WeightVariant("200g", 65.0, 35L, true),
                    WeightVariant("500g", 150.0, 25L, true)
                )
            ).getOrThrow()

            saveProduct(
                productId = "prod_turmeric_powder",
                categoryId = groceryId,
                nameEn = "Pure Erode Turmeric Powder",
                nameTa = "சுத்தமான மஞ்சள் தூள்",
                descriptionEn = "High-curcumin farm-sourced turmeric fingers finely milled for everyday cooking and wellness.",
                descriptionTa = "இயற்கையான விரலி மஞ்சளை சுத்தமாக அரைத்து தயாரித்த மஞ்சள் தூள்.",
                imageUrl = "drawable:kulambu_masala",
                active = true,
                featured = false,
                variants = listOf(
                    WeightVariant("100g", 30.0, 50L, true),
                    WeightVariant("250g", 70.0, 40L, true),
                    WeightVariant("500g", 135.0, 25L, true)
                )
            ).getOrThrow()

            saveDeliverySettings(StoreSettings()).getOrThrow()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "starter_catalog")
            Result.failure(e)
        }
    }

    fun buildBackupJson(
        categories: List<Category>,
        products: List<Product>,
        orders: List<CustomerOrder>,
        settings: StoreSettings
    ): String {
        val root = JSONObject()
        root.put("app", "PKTSHOPPING – Masala & Oil")
        root.put("exportedAtMillis", System.currentTimeMillis())

        val settingsObj = JSONObject().apply {
            put("deliveryCharge", settings.deliveryCharge)
            put("freeDeliveryAbove", settings.freeDeliveryAbove)
            put("homeDeliveryEnabled", settings.homeDeliveryEnabled)
            put("serviceAreaEn", settings.serviceAreaEn)
            put("serviceAreaTa", settings.serviceAreaTa)
            put("businessAddressEn", settings.businessAddressEn)
            put("businessAddressTa", settings.businessAddressTa)
            put("whatsappNumber", settings.whatsappNumber)
        }
        root.put("storeSettings", settingsObj)

        val catArray = JSONArray()
        categories.forEach { cat ->
            catArray.put(JSONObject().apply {
                put("id", cat.id)
                put("nameEn", cat.nameEn)
                put("nameTa", cat.nameTa)
                put("sortOrder", cat.sortOrder)
                put("active", cat.active)
            })
        }
        root.put("categories", catArray)

        val prodArray = JSONArray()
        products.forEach { prod ->
            val variantsArr = JSONArray()
            prod.variants.forEach { v ->
                variantsArr.put(JSONObject().apply {
                    put("label", v.label)
                    put("price", v.price)
                    put("stock", v.stock)
                    put("available", v.available)
                })
            }
            prodArray.put(JSONObject().apply {
                put("id", prod.id)
                put("categoryId", prod.categoryId)
                put("nameEn", prod.nameEn)
                put("nameTa", prod.nameTa)
                put("descriptionEn", prod.descriptionEn)
                put("descriptionTa", prod.descriptionTa)
                put("imageUrl", prod.imageUrl)
                put("active", prod.active)
                put("featured", prod.featured)
                put("variants", variantsArr)
            })
        }
        root.put("products", prodArray)

        val orderArray = JSONArray()
        orders.forEach { order ->
            val itemsArr = JSONArray()
            order.items.forEach { item ->
                itemsArr.put(JSONObject().apply {
                    put("productId", item.productId)
                    put("productNameEn", item.productNameEn)
                    put("productNameTa", item.productNameTa)
                    put("weightLabel", item.weightLabel)
                    put("unitPrice", item.unitPrice)
                    put("quantity", item.quantity)
                    put("lineTotal", item.lineTotal)
                })
            }
            orderArray.put(JSONObject().apply {
                put("id", order.id)
                put("customerName", order.customerName)
                put("customerPhone", order.customerPhone)
                put("deliveryAddress", order.deliveryAddress)
                put("notes", order.notes)
                put("subtotal", order.subtotal)
                put("deliveryCharge", order.deliveryCharge)
                put("totalAmount", order.totalAmount)
                put("status", order.status)
                put("items", itemsArr)
            })
        }
        root.put("orders", orderArray)
        return root.toString(2)
    }

    suspend fun importCatalogFromBackupJson(jsonText: String): Result<Int> {
        return try {
            requireUserId()
            val root = JSONObject(jsonText)
            val catIdMap = mutableMapOf<String, String>()
            var importedCount = 0

            val catArr = root.optJSONArray("categories") ?: JSONArray()
            for (i in 0 until catArr.length()) {
                val obj = catArr.getJSONObject(i)
                val oldId = obj.optString("id", "").takeIf { it.matches(Regex("^[a-zA-Z0-9_\\-]+$")) }
                val newId = saveCategory(
                    categoryId = oldId,
                    nameEn = obj.optString("nameEn", "Category"),
                    nameTa = obj.optString("nameTa", obj.optString("nameEn", "பிரிவு")),
                    sortOrder = obj.optLong("sortOrder", i.toLong()),
                    active = obj.optBoolean("active", true)
                ).getOrThrow()
                if (!oldId.isNullOrBlank()) catIdMap[oldId] = newId
                importedCount++
            }

            val prodArr = root.optJSONArray("products") ?: JSONArray()
            for (i in 0 until prodArr.length()) {
                val obj = prodArr.getJSONObject(i)
                val rawCatId = obj.optString("categoryId", "")
                val resolvedCatId = catIdMap[rawCatId] ?: rawCatId
                val vArr = obj.optJSONArray("variants") ?: JSONArray()
                val variants = mutableListOf<WeightVariant>()
                for (j in 0 until vArr.length()) {
                    val vObj = vArr.getJSONObject(j)
                    variants.add(
                        WeightVariant(
                            label = vObj.optString("label", "100g"),
                            price = vObj.optDouble("price", 0.0),
                            stock = vObj.optLong("stock", 0L),
                            available = vObj.optBoolean("available", true)
                        )
                    )
                }
                if (resolvedCatId.isNotBlank() && variants.isNotEmpty()) {
                    val prodId = obj.optString("id", "").takeIf { it.matches(Regex("^[a-zA-Z0-9_\\-]+$")) }
                    saveProduct(
                        productId = prodId,
                        categoryId = resolvedCatId,
                        nameEn = obj.optString("nameEn", "Product"),
                        nameTa = obj.optString("nameTa", obj.optString("nameEn", "பொருள்")),
                        descriptionEn = obj.optString("descriptionEn", ""),
                        descriptionTa = obj.optString("descriptionTa", ""),
                        imageUrl = obj.optString("imageUrl", ""),
                        active = obj.optBoolean("active", true),
                        featured = obj.optBoolean("featured", false),
                        variants = variants
                    ).getOrThrow()
                    importedCount++
                }
            }

            val settingsObj = root.optJSONObject("storeSettings")
            if (settingsObj != null) {
                saveDeliverySettings(
                    StoreSettings(
                        deliveryCharge = settingsObj.optDouble("deliveryCharge", 30.0),
                        freeDeliveryAbove = settingsObj.optDouble("freeDeliveryAbove", 499.0),
                        homeDeliveryEnabled = settingsObj.optBoolean("homeDeliveryEnabled", true),
                        serviceAreaEn = settingsObj.optString("serviceAreaEn", "Pattukkottai & Nearby Areas"),
                        serviceAreaTa = settingsObj.optString("serviceAreaTa", "பட்டுக்கோட்டை மற்றும் அருகிலுள்ள பகுதிகள்"),
                        businessAddressEn = settingsObj.optString("businessAddressEn", StoreConfig.ADDRESS_ENGLISH),
                        businessAddressTa = settingsObj.optString("businessAddressTa", "கீழப்பாளையம், பட்டுக்கோட்டை, தமிழ்நாடு, இந்தியா"),
                        whatsappNumber = settingsObj.optString("whatsappNumber", StoreConfig.PHONE_DISPLAY)
                    )
                ).getOrThrow()
            }

            Result.success(importedCount)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "backup_import")
            Result.failure(e)
        }
    }

    private fun logStreamErrorIfActive(
        error: Throwable,
        operationType: OperationType,
        path: String,
        expectedUid: String
    ) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == expectedUid) {
            handleFirestoreError(exceptionToLog, operationType, path)
        }
    }
}
