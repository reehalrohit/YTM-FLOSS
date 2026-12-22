package com.musicplayer.app

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.musicplayer.app.data.OkHttpDownloader
import java.io.File

/**
 * Custom Application providing a tuned, shared Coil [ImageLoader] that reuses
 * [OkHttpDownloader.sharedClient] for HTTP/2 pooling and caps image caches.
 */
class YtmApplication : Application(), ImageLoaderFactory {

    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .okHttpClient { OkHttpDownloader.getInstance().sharedClient }
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.20)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(File(cacheDir, "image_cache"))
                    .maxSizeBytes(64L * 1024L * 1024L) // 64 MB
                    .build()
            }
            // YouTube thumbnail URLs are content-addressed; skip redundant revalidation round-trips
            .respectCacheHeaders(false)
            .crossfade(120)
            .build()
    }
}
