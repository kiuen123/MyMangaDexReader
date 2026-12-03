package com.example.mymangadexreader.data.secret

import android.content.Context
import coil.ImageLoader
import coil.annotation.ExperimentalCoilApi
import coil.disk.DiskCache
import coil.memory.MemoryCache
import coil.util.DebugLogger
import com.example.mymangadexreader.BuildConfig
import java.io.File

/**
 * Dedicated Coil ImageLoader for Secret Mode using NhentaiNetworkClient (DoH + cf_clearance)
 * and an isolated disk cache directory wiped on lock().
 */
object NhentaiImageLoader {
    private const val SECRET_CACHE_DIR = "secret_coil_cache"
    private const val MAX_DISK_CACHE_BYTES = 150L * 1024L * 1024L

    @Volatile
    private var instance: ImageLoader? = null

    init {
        SecretModeManager.registerCleanupHook { ctx ->
            clearCaches(ctx)
        }
    }

    fun get(context: Context): ImageLoader {
        instance?.let { return it }
        return synchronized(this) {
            instance ?: buildLoader(context.applicationContext).also { instance = it }
        }
    }

    private fun buildLoader(appContext: Context): ImageLoader {
        val cacheDir = File(appContext.cacheDir, SECRET_CACHE_DIR)
        return ImageLoader.Builder(appContext)
            .okHttpClient { NhentaiNetworkClient.imageOkHttpClient }
            .memoryCache {
                MemoryCache.Builder(appContext)
                    .maxSizePercent(0.18)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir)
                    .maxSizeBytes(MAX_DISK_CACHE_BYTES)
                    .build()
            }
            .apply {
                if (BuildConfig.DEBUG) logger(DebugLogger())
            }
            .crossfade(true)
            .build()
    }

    @OptIn(ExperimentalCoilApi::class)
    fun clearCaches(context: Context?) {
        val loader = instance
        if (loader != null) {
            runCatching { loader.memoryCache?.clear() }
            runCatching { loader.diskCache?.clear() }
        }
        if (context != null) {
            runCatching {
                val dir = File(context.applicationContext.cacheDir, SECRET_CACHE_DIR)
                if (dir.exists()) dir.deleteRecursively()
            }
        }
    }
}
