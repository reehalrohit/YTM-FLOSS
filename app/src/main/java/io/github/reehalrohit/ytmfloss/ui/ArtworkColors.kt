package io.github.reehalrohit.ytmfloss.ui

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.core.graphics.drawable.toBitmap
import androidx.palette.graphics.Palette
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val paletteColorCache = object : LinkedHashMap<String, Color>(32, 0.75f, true) {
    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Color>?): Boolean {
        return size > 48
    }
}

@Composable
fun rememberArtworkAccentColor(
    artworkUrl: String?,
    enabled: Boolean,
    fallback: Color = YtmAccent
): Color {
    val context = LocalContext.current
    var extracted by remember(artworkUrl, enabled) {
        mutableStateOf(
            if (enabled && !artworkUrl.isNullOrBlank()) {
                synchronized(paletteColorCache) { paletteColorCache[artworkUrl] } ?: fallback
            } else {
                fallback
            }
        )
    }

    LaunchedEffect(artworkUrl, enabled) {
        if (!enabled || artworkUrl.isNullOrBlank()) {
            extracted = fallback
            return@LaunchedEffect
        }
        val cached = synchronized(paletteColorCache) { paletteColorCache[artworkUrl] }
        if (cached != null) {
            extracted = cached
            return@LaunchedEffect
        }
        val color = extractAccentColor(context, artworkUrl) ?: fallback
        synchronized(paletteColorCache) { paletteColorCache[artworkUrl] = color }
        extracted = color
    }

    return extracted
}

private suspend fun extractAccentColor(context: Context, url: String): Color? =
    withContext(Dispatchers.IO) {
        runCatching {
            val request = ImageRequest.Builder(context)
                .data(url)
                .allowHardware(false)
                .size(64)
                .build()
            val result = context.imageLoader.execute(request) as? SuccessResult ?: return@runCatching null
            val bitmap: Bitmap = result.drawable.toBitmap(width = 64, height = 64)
            val palette = Palette.from(bitmap).maximumColorCount(8).generate()
            val rawRgb = palette.getVibrantColor(
                palette.getLightVibrantColor(
                    palette.getMutedColor(
                        palette.getDominantColor(0)
                    )
                )
            )
            if (rawRgb == 0) return@runCatching null
            // Blend slightly toward accent-readable luminance on dark surfaces
            val base = Color(rawRgb)
            lerp(base, Color.White, 0.08f)
        }.getOrNull()
    }
