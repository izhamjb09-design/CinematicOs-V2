package com.cinematic.os

import android.graphics.ImageDecoder
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun Wallpaper(uri: String) {
    val context = LocalContext.current
    val image by produceState<ImageBitmap?>(null, uri) {
        value = if (uri.isEmpty()) null else withContext(Dispatchers.IO) {
            runCatching {
                val source = ImageDecoder.createSource(context.contentResolver, Uri.parse(uri))
                ImageDecoder.decodeBitmap(source) { d, info, _ ->
                    val screen = context.resources.displayMetrics
                    val scale = maxOf(screen.widthPixels.toFloat() / info.size.width, screen.heightPixels.toFloat() / info.size.height)
                    if (scale < 1f) d.setTargetSize(maxOf(1, (info.size.width * scale).toInt()), maxOf(1, (info.size.height * scale).toInt()))
                }.asImageBitmap()
            }.getOrNull()
        }
    }
    image?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
}
