package com.example.util

import com.example.data.AppLanguage
import com.example.data.CartItem
import java.util.Locale

object OrderMessageFormatter {

    fun formatInr(amount: Double): String {
        return if (amount % 1.0 == 0.0) {
            "₹${amount.toLong()}"
        } else {
            String.format(Locale.US, "₹%.2f", amount)
        }
    }

    /**
     * Generates a complete WhatsApp order message for PKTSHOPPING (+91 91235 61239)
     * in Tamil or English containing customer details, itemized weights, quantities, prices,
     * delivery fee, total amount, and delivery address.
     */
    fun buildWhatsAppOrderMessage(
        orderId: String,
        customerName: String,
        customerPhone: String,
        deliveryAddress: String,
        notes: String,
        items: List<CartItem>,
        subtotal: Double,
        deliveryCharge: Double,
        totalAmount: Double,
        language: AppLanguage
    ): String {
        val sb = StringBuilder()
        if (language == AppLanguage.TAMIL) {
            sb.appendLine("*PKTSHOPPING – புதிய ஆர்டர்* 🌿")
            sb.appendLine("ஆர்டர் எண்: #${orderId.take(8).uppercase()}")
            sb.appendLine("----------------------------")
            sb.appendLine("*வாடிக்கையாளர்:* $customerName")
            sb.appendLine("*தொலைபேசி:* $customerPhone")
            sb.appendLine("*முகவரி:* $deliveryAddress")
            if (notes.isNotBlank()) {
                sb.appendLine("*குறிப்பு:* $notes")
            }
            sb.appendLine("----------------------------")
            sb.appendLine("*பொருட்கள்:*")
            items.forEachIndexed { idx, item ->
                val name = item.localizedName(AppLanguage.TAMIL)
                sb.appendLine(
                    "${idx + 1}. $name (${item.weightLabel}) × ${item.quantity} = ${formatInr(item.lineTotal)}"
                )
            }
            sb.appendLine("----------------------------")
            sb.appendLine("பொருட்கள் தொகை: ${formatInr(subtotal)}")
            val deliveryText = if (deliveryCharge <= 0.0) "இலவசம்" else formatInr(deliveryCharge)
            sb.appendLine("டெலிவரி கட்டணம்: $deliveryText")
            sb.appendLine("*மொத்த தொகை: ${formatInr(totalAmount)}*")
        } else {
            sb.appendLine("*PKTSHOPPING – New Order* 🌿")
            sb.appendLine("Order ID: #${orderId.take(8).uppercase()}")
            sb.appendLine("----------------------------")
            sb.appendLine("*Customer Name:* $customerName")
            sb.appendLine("*Phone:* $customerPhone")
            sb.appendLine("*Delivery Address:* $deliveryAddress")
            if (notes.isNotBlank()) {
                sb.appendLine("*Notes:* $notes")
            }
            sb.appendLine("----------------------------")
            sb.appendLine("*Order Items:*")
            items.forEachIndexed { idx, item ->
                val name = item.localizedName(AppLanguage.ENGLISH)
                sb.appendLine(
                    "${idx + 1}. $name (${item.weightLabel}) × ${item.quantity} @ ${formatInr(item.unitPrice)} = ${formatInr(item.lineTotal)}"
                )
            }
            sb.appendLine("----------------------------")
            sb.appendLine("Subtotal: ${formatInr(subtotal)}")
            val deliveryText = if (deliveryCharge <= 0.0) "FREE" else formatInr(deliveryCharge)
            sb.appendLine("Delivery Charge: $deliveryText")
            sb.appendLine("*Total Amount: ${formatInr(totalAmount)}*")
        }
        return sb.toString().trim()
    }
}
