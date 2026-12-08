package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class Category(
    @DocumentId val id: String = "",
    val nameEn: String = "",
    val nameTa: String = "",
    val sortOrder: Long = 0L,
    val active: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun localizedName(language: AppLanguage): String =
        if (language == AppLanguage.TAMIL && nameTa.isNotBlank()) nameTa else nameEn.ifBlank { nameTa }
}

@Keep
@IgnoreExtraProperties
data class WeightVariant(
    val label: String = "100g",
    val price: Double = 0.0,
    val stock: Long = 0L,
    val available: Boolean = true
) {
    fun inStock(): Boolean = available && stock > 0L

    fun toMap(): Map<String, Any> = mapOf(
        "label" to label.trim(),
        "price" to price,
        "stock" to stock,
        "available" to available
    )
}

@Keep
@IgnoreExtraProperties
data class Product(
    @DocumentId val id: String = "",
    val categoryId: String = "",
    val nameEn: String = "",
    val nameTa: String = "",
    val descriptionEn: String = "",
    val descriptionTa: String = "",
    val imageUrl: String = "",
    val active: Boolean = true,
    val featured: Boolean = false,
    val variants: List<WeightVariant> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun localizedName(language: AppLanguage): String =
        if (language == AppLanguage.TAMIL && nameTa.isNotBlank()) nameTa else nameEn.ifBlank { nameTa }

    fun localizedDescription(language: AppLanguage): String =
        if (language == AppLanguage.TAMIL && descriptionTa.isNotBlank()) descriptionTa else descriptionEn.ifBlank { descriptionTa }

    fun lowestPrice(): Double = variants.minOfOrNull { it.price } ?: 0.0

    fun hasAnyStock(): Boolean = variants.any { it.inStock() }
}

@Keep
@IgnoreExtraProperties
data class OrderLineItem(
    val productId: String = "",
    val productNameEn: String = "",
    val productNameTa: String = "",
    val weightLabel: String = "",
    val unitPrice: Double = 0.0,
    val quantity: Long = 1L,
    val lineTotal: Double = 0.0
) {
    fun localizedName(language: AppLanguage): String =
        if (language == AppLanguage.TAMIL && productNameTa.isNotBlank()) productNameTa else productNameEn.ifBlank { productNameTa }

    fun toMap(): Map<String, Any> = mapOf(
        "productId" to productId,
        "productNameEn" to productNameEn,
        "productNameTa" to productNameTa,
        "weightLabel" to weightLabel,
        "unitPrice" to unitPrice,
        "quantity" to quantity,
        "lineTotal" to lineTotal
    )
}

enum class OrderStatus(val labelEn: String, val labelTa: String) {
    NEW("New Order", "புதிய ஆர்டர்"),
    CONFIRMED("Confirmed", "உறுதி செய்யப்பட்டது"),
    PACKED("Packed", "பேக் செய்யப்பட்டது"),
    OUT_FOR_DELIVERY("Out for Delivery", "டெலிவரிக்கு புறப்பட்டது"),
    DELIVERED("Delivered", "வழங்கப்பட்டது"),
    CANCELLED("Cancelled", "ரத்து செய்யப்பட்டது");

    fun localizedLabel(language: AppLanguage): String =
        if (language == AppLanguage.TAMIL) labelTa else labelEn

    companion object {
        fun fromRaw(raw: String?): OrderStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: NEW
    }
}

@Keep
@IgnoreExtraProperties
data class CustomerOrder(
    @DocumentId val id: String = "",
    val userId: String = "",
    val customerName: String = "",
    val customerPhone: String = "",
    val deliveryAddress: String = "",
    val notes: String = "",
    val items: List<OrderLineItem> = emptyList(),
    val subtotal: Double = 0.0,
    val deliveryCharge: Double = 0.0,
    val totalAmount: Double = 0.0,
    val status: String = OrderStatus.NEW.name,
    val languageCode: String = "en",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun statusEnum(): OrderStatus = OrderStatus.fromRaw(status)
}

@Keep
@IgnoreExtraProperties
data class StoreSettings(
    val deliveryCharge: Double = 30.0,
    val freeDeliveryAbove: Double = 499.0,
    val homeDeliveryEnabled: Boolean = true,
    val serviceAreaEn: String = "Pattukkottai & Nearby Areas",
    val serviceAreaTa: String = "பட்டுக்கோட்டை மற்றும் அருகிலுள்ள பகுதிகள்",
    val businessAddressEn: String = StoreConfig.ADDRESS_ENGLISH,
    val businessAddressTa: String = "கீழப்பாளையம், பட்டுக்கோட்டை, தமிழ்நாடு, இந்தியா",
    val whatsappNumber: String = StoreConfig.PHONE_DISPLAY,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun localizedServiceArea(language: AppLanguage): String =
        if (language == AppLanguage.TAMIL && serviceAreaTa.isNotBlank()) serviceAreaTa else serviceAreaEn

    fun localizedAddress(language: AppLanguage): String =
        if (language == AppLanguage.TAMIL && businessAddressTa.isNotBlank()) businessAddressTa else businessAddressEn

    fun computeDeliveryFee(subtotal: Double): Double {
        if (!homeDeliveryEnabled || subtotal <= 0.0) return 0.0
        if (freeDeliveryAbove > 0.0 && subtotal >= freeDeliveryAbove) return 0.0
        return deliveryCharge.coerceAtLeast(0.0)
    }
}

data class CartItem(
    val productId: String,
    val productNameEn: String,
    val productNameTa: String,
    val imageUrl: String,
    val weightLabel: String,
    val unitPrice: Double,
    val maxStock: Long,
    val quantity: Int
) {
    val key: String get() = "${productId}__${weightLabel}"
    val lineTotal: Double get() = unitPrice * quantity

    fun localizedName(language: AppLanguage): String =
        if (language == AppLanguage.TAMIL && productNameTa.isNotBlank()) productNameTa else productNameEn.ifBlank { productNameTa }
}

val PRESET_WEIGHT_OPTIONS = listOf("50g", "100g", "200g", "250g", "400g", "500g", "1kg")
