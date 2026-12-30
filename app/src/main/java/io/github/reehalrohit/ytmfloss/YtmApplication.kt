package io.github.reehalrohit.ytmfloss

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import io.github.reehalrohit.ytmfloss.data.CrashReportStore
import io.github.reehalrohit.ytmfloss.data.OkHttpDownloader
import io.github.reehalrohit.ytmfloss.data.SettingsStore
import io.github.reehalrohit.ytmfloss.data.UpdateCheckJobService
import io.github.reehalrohit.ytmfloss.data.YouTubeThumbnailFallbackInterceptor
import java.io.File

/**
 * Custom Application providing a tuned, shared Coil [ImageLoader] that reuses
 * [OkHttpDownloader.sharedClient] for HTTP/2 pooling, caps image caches, and installs
 * local on-device crash reporting.
 */
class YtmApplication : Application(), ImageLoaderFactory {

    override fun onCreate() {
        super.onCreate()
        CrashReportStore.install(this)
        val autoUpdates = SettingsStore.getInstance(this).settings.value.autoCheckUpdates
        UpdateCheckJobService.scheduleOrCancel(this, autoUpdates)
    }

    override fun newImageLoader(): ImageLoader {
        val am = getSystemService(android.app.ActivityManager::class.java)
        val isLowRam = am?.isLowRamDevice == true
        return ImageLoader.Builder(this)
            .okHttpClient { OkHttpDownloader.getInstance().sharedClient }
            .components {
                add(YouTubeThumbnailFallbackInterceptor())
            }
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(if (isLowRam) 0.14 else 0.22)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(File(cacheDir, "image_cache"))
                    .maxSizeBytes(if (isLowRam) 32L * 1024L * 1024L else 64L * 1024L * 1024L)
                    .build()
            }
            // Opaque album art decodes identically in RGB_565 using half the RAM
            .allowRgb565(true)
            // YouTube thumbnail URLs are content-addressed; skip redundant revalidation round-trips
            .respectCacheHeaders(false)
            .bitmapFactoryMaxParallelism(if (isLowRam) 2 else 4)
            .crossfade(90)
            .build()
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= TRIM_MEMORY_BACKGROUND) {
            runCatching { coil.Coil.imageLoader(this).memoryCache?.clear() }
        }
    }
}
