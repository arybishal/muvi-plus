package com.muvi.player

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

/**
 * MUVI Plus application: manual DI container + a bounded Coil image loader
 * for video/download thumbnails. No music startup work anymore.
 */
class MuviApp : Application(), ImageLoaderFactory {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        com.muvi.feature.downloader.engine.DownloadEngineHolder.engine = container.downloads
        // MKV/HEVC thumbnails the platform retriever cannot decode fall back
        // to the bundled ffmpeg (bounded + disk-cached by the thumbnail loader).
        com.muvi.designsystem.components.MuviThumbnailFallback.extractor = { ctx, uri, size ->
            com.muvi.feature.downloader.engine.FfmpegThumbnail.extract(ctx, uri, size)
        }
    }

    override fun newImageLoader(): ImageLoader {
        val client = OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .build()
        return ImageLoader.Builder(this)
            .okHttpClient(client)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.15)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("image_cache"))
                    .maxSizeBytes(128L * 1024 * 1024)
                    .build()
            }
            .respectCacheHeaders(false)
            .allowHardware(!android.os.Build.SUPPORTED_ABIS.any { it.contains("x86") })
            .crossfade(150)
            .build()
    }
}
