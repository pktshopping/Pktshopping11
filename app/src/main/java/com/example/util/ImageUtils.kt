package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import com.example.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

object ImageUtils {
    private const val DATA_URI_PREFIX = "data:image/jpeg;base64,"
    private const val MAX_DIMENSION_PX = 420
    private const val MAX_BASE64_LENGTH = 90_000

    /**
     * Compresses a photo selected from Android Photo Picker into a lightweight JPEG data URI
     * so products sync across customer phones via Cloud Firestore for free with zero paid storage.
     */
    suspend fun compressUriToDataUri(context: Context, uri: Uri): Result<String> = withContext(Dispatchers.IO) {
        try {
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, boundsOpts)
            }
            val srcW = boundsOpts.outWidth
            val srcH = boundsOpts.outHeight
            if (srcW <= 0 || srcH <= 0) {
                return@withContext Result.failure(IllegalArgumentException("Unable to read selected image."))
            }

            var sampleSize = 1
            while (max(srcW / sampleSize, srcH / sampleSize) > MAX_DIMENSION_PX * 2) {
                sampleSize *= 2
            }

            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val decoded = context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            } ?: return@withContext Result.failure(IllegalArgumentException("Unable to decode image."))

            val scale = minOf(
                MAX_DIMENSION_PX.toFloat() / decoded.width,
                MAX_DIMENSION_PX.toFloat() / decoded.height,
                1f
            )
            val targetW = max(1, (decoded.width * scale).roundToInt())
            val targetH = max(1, (decoded.height * scale).roundToInt())
            val scaled = if (scale < 1f) {
                Bitmap.createScaledBitmap(decoded, targetW, targetH, true).also {
                    if (it !== decoded) decoded.recycle()
                }
            } else {
                decoded
            }

            var quality = 72
            var encoded: String
            do {
                val out = ByteArrayOutputStream()
                scaled.compress(Bitmap.CompressFormat.JPEG, quality, out)
                encoded = DATA_URI_PREFIX + Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
                quality -= 10
            } while (encoded.length > MAX_BASE64_LENGTH && quality >= 30)

            scaled.recycle()

            if (encoded.length > MAX_BASE64_LENGTH) {
                Result.failure(IllegalArgumentException("Photo is still too large after compression."))
            } else {
                Result.success(encoded)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun decodeDataUriBitmap(imageUrl: String): Bitmap? {
        if (!imageUrl.startsWith("data:image/")) return null
        val commaIndex = imageUrl.indexOf(',')
        if (commaIndex == -1 || commaIndex >= imageUrl.lastIndex) return null
        return try {
            val bytes = Base64.decode(imageUrl.substring(commaIndex + 1), Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        } catch (_: Exception) {
            null
        }
    }

    fun resolveBundledDrawableRes(imageUrl: String): Int? {
        return when (imageUrl.trim()) {
            "drawable:kulambu_masala" -> R.drawable.img_kulambu_masala_1796716609327
            "drawable:chekku_oil" -> R.drawable.img_chekku_oil_1796716609955
            "drawable:store_banner" -> R.drawable.img_store_banner_1796715515159
            "drawable:logo" -> R.drawable.img_pktshopping_logo_1796715514280
            else -> null
        }
    }
}
