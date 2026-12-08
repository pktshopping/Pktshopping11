package com.example.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.util.ImageUtils

@Composable
fun ProductPhotoView(
    imageUrl: String,
    contentDescription: String,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop
) {
    val bundledRes = remember(imageUrl) { ImageUtils.resolveBundledDrawableRes(imageUrl) }
    val dataBitmap = remember(imageUrl) { ImageUtils.decodeDataUriBitmap(imageUrl) }

    when {
        bundledRes != null -> {
            Image(
                painter = painterResource(id = bundledRes),
                contentDescription = contentDescription,
                contentScale = contentScale,
                modifier = modifier
            )
        }

        dataBitmap != null -> {
            Image(
                bitmap = dataBitmap.asImageBitmap(),
                contentDescription = contentDescription,
                contentScale = contentScale,
                modifier = modifier
            )
        }

        imageUrl.startsWith("https://", ignoreCase = true) -> {
            AsyncImage(
                model = imageUrl,
                contentDescription = contentDescription,
                contentScale = contentScale,
                placeholder = painterResource(id = R.drawable.img_store_banner_1796715515159),
                error = painterResource(id = R.drawable.img_store_banner_1796715515159),
                modifier = modifier
            )
        }

        else -> {
            Box(
                modifier = modifier.background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_pktshopping_logo_1796715514280),
                    contentDescription = contentDescription,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(64.dp)
                )
            }
        }
    }
}
