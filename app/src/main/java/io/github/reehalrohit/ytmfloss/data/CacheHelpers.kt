package io.github.reehalrohit.ytmfloss.data

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import java.io.File

/**
 * Thread-safe bounded LRU cache with per-entry TTL expiration.
 * Pure Kotlin (no Android deps) so it is directly unit-testable.
 */
class TtlLruCache<K, V>(
    private val maxEntries: Int,
    private val ttlMs: Long,
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) {
    init {
        require(maxEntries > 0) { "maxEntries must be > 0" }
        require(ttlMs > 0L) { "ttlMs must be > 0" }
    }

    private data class Entry<V>(val value: V, val expiresAtMs: Long)

    private val map = object : LinkedHashMap<K, Entry<V>>(maxEntries, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<K, Entry<V>>?): Boolean {
            return size > maxEntries
        }
    }

    @Synchronized
    fun get(key: K): V? {
        val entry = map[key] ?: return null
        if (clockMs() >= entry.expiresAtMs) {
            map.remove(key)
            return null
        }
        return entry.value
    }

    @Synchronized
    fun put(key: K, value: V) {
        map[key] = Entry(value = value, expiresAtMs = clockMs() + ttlMs)
    }

    @Synchronized
    fun remove(key: K) {
        map.remove(key)
    }

    @Synchronized
    fun clear() {
        map.clear()
    }

    @Synchronized
    fun size(): Int = map.size
}

/**
 * Process-wide bounded disk cache for streamed audio chunks.
 * Only one SimpleCache instance may exist per directory in a process.
 */
@OptIn(UnstableApi::class)
object AudioCacheProvider {
    private const val CACHE_DIR_NAME = "audio_cache"
    private const val MAX_CACHE_BYTES = 128L * 1024L * 1024L // 128 MB

    @Volatile
    private var cache: SimpleCache? = null

    fun get(context: Context): SimpleCache {
        return cache ?: synchronized(this) {
            cache ?: run {
                val appContext = context.applicationContext
                val dir = File(appContext.cacheDir, CACHE_DIR_NAME)
                val evictor = LeastRecentlyUsedCacheEvictor(MAX_CACHE_BYTES)
                val dbProvider = StandaloneDatabaseProvider(appContext)
                SimpleCache(dir, evictor, dbProvider).also { cache = it }
            }
        }
    }

    fun getCacheSizeBytes(context: Context): Long {
        val existing = cache
        if (existing != null) {
            return runCatching { existing.cacheSpace }.getOrDefault(0L)
        }
        val dir = File(context.applicationContext.cacheDir, CACHE_DIR_NAME)
        if (!dir.exists()) return 0L
        return runCatching {
            dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
        }.getOrDefault(0L)
    }

    fun clearCache(context: Context) {
        val existing = cache
        if (existing != null) {
            runCatching {
                existing.keys.toList().forEach { key ->
                    runCatching { existing.removeResource(key) }
                }
            }
            return
        }
        val dir = File(context.applicationContext.cacheDir, CACHE_DIR_NAME)
        runCatching { dir.deleteRecursively() }
    }
}
