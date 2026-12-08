package com.example.util

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.example.data.StoreConfig

object ExternalIntents {

    /**
     * Opens WhatsApp directly to PKTSHOPPING (+91 91235 61239) with a pre-filled bilingual order message.
     * Falls back cleanly to opening the HTTPS wa.me link in the system browser if WhatsApp is not installed.
     * Returns true if opened in WhatsApp/browser, false if no handler exists.
     */
    fun openWhatsAppOrder(context: Context, prefillMessage: String): Boolean {
        val encodedText = Uri.encode(prefillMessage)
        val waUri = Uri.parse("https://wa.me/${StoreConfig.WHATSAPP_DIGITS}?text=$encodedText")

        // Prefer installed WhatsApp or WhatsApp Business directly for fastest order experience
        val candidatePackages = listOf("com.whatsapp", "com.whatsapp.w4b")
        for (pkg in candidatePackages) {
            val directIntent = Intent(Intent.ACTION_VIEW, waUri).apply {
                setPackage(pkg)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (directIntent.resolveActivity(context.packageManager) != null) {
                return tryStartActivity(context, directIntent)
            }
        }

        // Fallback to any available browser or handler for wa.me
        val browserIntent = Intent(Intent.ACTION_VIEW, waUri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return tryStartActivity(context, browserIntent)
    }

    /**
     * Opens the system phone dialer with PKTSHOPPING's number (+91 91235 61239).
     * Uses ACTION_DIAL which requires zero runtime permissions.
     */
    fun dialStorePhone(context: Context): Boolean {
        val intent = Intent(Intent.ACTION_DIAL, Uri.parse(StoreConfig.PHONE_URI)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return tryStartActivity(context, intent)
    }

    /**
     * Opens the store address (Keelapalaiyam, Pattukkottai, Tamil Nadu, India) in Maps or browser.
     */
    fun openStoreInMaps(context: Context): Boolean {
        val encodedQuery = Uri.encode(StoreConfig.MAPS_QUERY)
        val geoIntent = Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=$encodedQuery")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (geoIntent.resolveActivity(context.packageManager) != null) {
            return tryStartActivity(context, geoIntent)
        }
        val webMapsIntent = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("https://www.google.com/maps/search/?api=1&query=$encodedQuery")
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return tryStartActivity(context, webMapsIntent)
    }

    /**
     * Safely opens validated external URI schemes (tel:, mailto:, upi:, whatsapp:, https:).
     * Blocks unsafe schemes such as file:, content:, javascript:, or arbitrary intent:.
     */
    fun openValidatedExternalUri(context: Context, uri: Uri): Boolean {
        val scheme = uri.scheme?.lowercase() ?: return false
        if (scheme == "https" || scheme in StoreConfig.ALLOWED_EXTERNAL_SCHEMES) {
            val action = if (scheme == "tel") Intent.ACTION_DIAL else Intent.ACTION_VIEW
            val intent = Intent(action, uri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            return tryStartActivity(context, intent)
        }
        return false
    }

    fun copyToClipboard(context: Context, label: String, text: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText(label, text))
    }

    private fun tryStartActivity(context: Context, intent: Intent): Boolean {
        return try {
            context.startActivity(intent)
            true
        } catch (_: ActivityNotFoundException) {
            false
        } catch (_: SecurityException) {
            false
        }
    }
}
