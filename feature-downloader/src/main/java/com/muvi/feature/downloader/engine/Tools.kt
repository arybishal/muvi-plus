package com.muvi.feature.downloader.engine

import android.content.Context
import com.yausername.aria2c.Aria2c
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import java.io.File

/**
 * The three bundled engines: yt-dlp (with its Python runtime), ffmpeg (merge/convert/embed) and aria2c
 * (multi-connection transfers). Initialising extracts the packages on first launch; the yt-dlp program
 * itself is refreshed from the stable channel because sites change their players constantly.
 */
class Tools(private val context: Context) {
    private val prefs = context.getSharedPreferences("download-tools", Context.MODE_PRIVATE)

    @Volatile private var initialized = false
    @Volatile var aria2cAvailable = false
        private set
    @Volatile var ffmpegAvailable = false
        private set
    @Volatile var busy = false
        private set

    private val initLock = Any()
    private val updateLock = Any()

    fun ensureReady() {
        if (initialized) return
        synchronized(initLock) {
            if (initialized) return
            val started = System.currentTimeMillis()
            YoutubeDL.getInstance().init(context)
            ffmpegAvailable = runCatching { FFmpeg.getInstance().init(context); true }.getOrDefault(false)
            aria2cAvailable = runCatching { Aria2c.getInstance().init(context); true }.getOrDefault(false)
            initialized = true
            android.util.Log.i("MuviTools", "ensureReady took ${System.currentTimeMillis() - started} ms")
        }
    }

    /** The bundled CA file aria2c needs (it has no system certificate store). */
    fun caCertificate(): String? = File(
        context.noBackupFilesDir,
        "youtubedl-android/packages/python/usr/etc/tls/cert.pem",
    ).takeIf { it.isFile }?.absolutePath

    fun version(): String? = runCatching { YoutubeDL.getInstance().version(context) }.getOrNull()

    /** Refreshes yt-dlp from the channel in [channel] ("stable" or "nightly"). Blocking: call off the main thread. */
    fun update(channel: String = "stable", force: Boolean = false): Result<String?> {
        synchronized(updateLock) {
            if (busy) return Result.success(null)
            busy = true
        }
        return try {
            ensureReady()
            val updateChannel = if (channel == "nightly") YoutubeDL.UpdateChannel._NIGHTLY else YoutubeDL.UpdateChannel._STABLE
            YoutubeDL.getInstance().updateYoutubeDL(context, updateChannel)
            prefs.edit().putLong("updatedAt", System.currentTimeMillis()).putString("version", version()).apply()
            Result.success(version())
        } catch (error: Exception) {
            Result.failure(error)
        } finally {
            busy = false
        }
    }

    fun lastUpdatedAt(): Long = prefs.getLong("updatedAt", 0L)

    /** Refreshes the program once it is older than [staleMs] (a day by default). */
    fun updateIfStale(staleMs: Long = 24 * 60 * 60 * 1000L) {
        if (System.currentTimeMillis() - lastUpdatedAt() < staleMs) return
        update(force = true)
    }

    fun fingerprint(): String = "${version().orEmpty()}|$ffmpegAvailable|$aria2cAvailable"
}
