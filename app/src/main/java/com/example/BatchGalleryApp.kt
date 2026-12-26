package com.example

import android.app.Application
import android.graphics.Bitmap
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.VideoFrameDecoder
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.example.data.local.AppDatabase
import com.example.data.local.BatchPreferencesRepository
import com.example.data.local.FavoritesRepository
import com.example.data.media.MediaStoreRepository

class BatchGalleryApp : Application(), ImageLoaderFactory {

    lateinit var favoritesRepository: FavoritesRepository
        private set

    lateinit var batchPreferencesRepository: BatchPreferencesRepository
        private set

    lateinit var mediaStoreRepository: MediaStoreRepository
        private set

    override fun onCreate() {
        super.onCreate()
        val database = AppDatabase.getInstance(this)
        favoritesRepository = FavoritesRepository(database.favoriteDao())
        batchPreferencesRepository = BatchPreferencesRepository(this)
        mediaStoreRepository = MediaStoreRepository(this)
    }

    /**
     * Memory-safe Coil ImageLoader tuned for Samsung Galaxy A12 (4 GB RAM):
     * - Caps RAM cache at 12% of app heap so 10,000+ thumbnails never OOM
     * - Uses RGB_565 bitmaps for thumbnails (half the memory of ARGB_8888)
     * - Caps disk cache at 120 MB
     * - Supports video frame extraction via coil-video
     */
    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .components {
                add(VideoFrameDecoder.Factory())
            }
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.12)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("media_thumb_cache"))
                    .maxSizeBytes(120L * 1024L * 1024L)
                    .build()
            }
            .bitmapConfig(Bitmap.Config.RGB_565)
            .crossfade(120)
            .respectCacheHeaders(false)
            .build()
    }
}
