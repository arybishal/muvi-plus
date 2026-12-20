package com.muvi.feature.downloader.engine

import android.content.Context
import android.util.Log
import com.yausername.aria2c.Aria2c
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import java.io.File
import java.util.concurrent.locks.ReentrantReadWriteLock
import kotlin.concurrent.read
import kotlin.concurrent.write

/**
 * The three bundled engines: yt-dlp (with its Python runtime), ffmpeg (merge/convert/embed) and aria2c
 * (multi-connection transfers). Initialising extracts the packages on first launch; the yt-dlp program
 * itself is refreshed from its channel because sites change their players constantly — the bundled copy
 * goes stale within weeks, so the first inspect/download of a process waits for init + the update check
 * (see [ensureReadyAndUpdated]) instead of racing it with an old binary.
 *
 * Update vs execute are serialized with a read/write lock: any number of yt-dlp executions may run
 * (read), an update waits for them and blocks new ones (write) so the payload is never replaced mid-run.
 */
class Tools(private val context: Context) {
    private val prefs = context.getSharedPreferences("download-tools", Context.MODE_PRIVATE)

    /** True once an init attempt has finished (successfully or not) — UI must never sit on "checking". */
    @Volatile private var initialized = false
    @Volatile var ytDlpReady = false
        private set
    /** Why yt-dlp init failed, if it did. Surfaced in Settings instead of crashing/stalling. */
    @Volatile var initError: String? = null
        private set
    @Volatile var aria2cAvailable = false
        private set
    @Volatile var ffmpegAvailable = false
        private set
    @Volatile var busy = false
        private set
    @Volatile var lastUpdateError: String? = null
        private set
    @Volatile private var updateCheckedThisProcess = false

    private val initLock = Any()
    private val updateLock = Any()
    private val gateLock = Any()
    private val executionLock = ReentrantReadWriteLock()

    /**
     * Initialises yt-dlp/ffmpeg/aria2c. NEVER throws: a native init failure (YoutubeDLException,
     * UnsatisfiedLinkError, extraction IO error, ...) is recorded in [initError] and reported via the
     * return value, so callers can show an error state. Previously YoutubeDL.init was unguarded: the
     * background warm-up swallowed the failure leaving every tool stuck on "checking", and the manual
     * "Update download engine" tap re-ran init on a pool thread where the uncaught exception killed
     * the whole process (app closed by itself).
     * [retry] re-attempts init after a previous failure (manual update tap).
     */
    fun ensureReady(retry: Boolean = false): Boolean {
        if (ytDlpReady) return true
        if (initialized && !retry) return false
        synchronized(initLock) {
            if (ytDlpReady) return true
            if (initialized && !retry) return false
            val started = System.currentTimeMillis()
            try {
                YoutubeDL.getInstance().init(context)
                ytDlpReady = true
                initError = null
            } catch (error: Throwable) {
                ytDlpReady = false
                initError = EngineStateLogic.describe(error)
                Log.e(TAG, "yt-dlp init failed", error)
            }
            ffmpegAvailable = runCatching { FFmpeg.getInstance().init(context); true }.getOrDefault(false)
            aria2cAvailable = runCatching { Aria2c.getInstance().init(context); true }.getOrDefault(false)
            initialized = true
            Log.i(TAG, "ensureReady took ${System.currentTimeMillis() - started} ms ytDlp=$ytDlpReady ffmpeg=$ffmpegAvailable aria2c=$aria2cAvailable")
            return ytDlpReady
        }
    }

    val isInitialized: Boolean get() = initialized

    /** Runs a yt-dlp execution under the read lock so an update can never replace the payload mid-run. */
    fun <T> withExecution(block: () -> T): T = executionLock.read(block)

    /**
     * Gate for the first inspect/download of the process: blocks until the engine is initialised and,
     * when [autoUpdate] is on and the last successful update is stale, until the update attempt has
     * finished. A failed update does not block work — it is recorded in [lastUpdateError] and surfaced
     * in the UI while the bundled engine is used. Later calls return immediately.
     */
    fun ensureReadyAndUpdated(
        channel: String,
        autoUpdate: Boolean,
        onStatus: ((String) -> Unit)? = null,
    ) {
        if (initialized && updateCheckedThisProcess) return
        synchronized(gateLock) {
            if (!initialized) onStatus?.invoke("Preparing download engine…")
            if (!ensureReady()) {
                // Init failed: surface it, don't retry on every inspect/download, never throw.
                lastUpdateError = initError
                updateCheckedThisProcess = true
                return
            }
            if (updateCheckedThisProcess) return
            // First run ever (never updated): always refresh once — the bundled engine is stale
            // by construction. After that the user's auto-update toggle governs.
            if ((autoUpdate || lastUpdatedAt() == 0L) && isStale()) {
                onStatus?.invoke("Updating download engine…")
                val result = update(channel, force = false)
                if (result.isFailure) {
                    Log.w(TAG, "engine update failed, continuing with bundled: ${result.exceptionOrNull()?.message}")
                }
            }
            updateCheckedThisProcess = true
        }
    }

    fun isStale(staleMs: Long = STALE_MS): Boolean =
        System.currentTimeMillis() - lastUpdatedAt() >= staleMs

    /** The bundled CA file aria2c needs (it has no system certificate store). */
    fun caCertificate(): String? = File(
        context.noBackupFilesDir,
        "youtubedl-android/packages/python/usr/etc/tls/cert.pem",
    ).takeIf { it.isFile }?.absolutePath

    /** Engine version; only meaningful after [ensureReady] (null before/without init). */
    fun version(): String? =
        if (!ytDlpReady) prefs.getString("version", null)
        else runCatching { YoutubeDL.getInstance().version(context) }.getOrNull() ?: prefs.getString("version", null)

    /**
     * Refreshes yt-dlp from [channel] ("stable" or "nightly"). Blocking: call off the main thread.
     * Concurrent callers queue on the lock and each actually runs — success is never reported for work
     * that did not happen. [force] = false skips the network only when the last update is still fresh,
     * and says so by returning the current version after checking; [force] = true always updates.
     * Waits for running downloads/inspects to finish first (write lock).
     */
    fun update(channel: String = "stable", force: Boolean = false): Result<String?> {
        synchronized(updateLock) {
            busy = true
            return try {
                // Manual update also retries a previously failed init; any failure is a Result, never a crash.
                if (!ensureReady(retry = force)) {
                    val failure = IllegalStateException(initError ?: "Download engine could not start on this device.")
                    lastUpdateError = failure.message
                    Result.failure(failure)
                } else if (!force && !isStale()) {
                    lastUpdateError = null
                    Result.success(version())
                } else {
                    val updateChannel =
                        if (channel == "nightly") YoutubeDL.UpdateChannel._NIGHTLY else YoutubeDL.UpdateChannel._STABLE
                    val before = version()
                    val status = executionLock.write {
                        YoutubeDL.getInstance().updateYoutubeDL(context, updateChannel)
                    }
                    val after = version()
                    Log.i(TAG, "engine update channel=$channel status=$status version $before -> $after")
                    check(!after.isNullOrBlank()) { "Download engine update did not produce a usable version." }
                    prefs.edit()
                        .putLong("updatedAt", System.currentTimeMillis())
                        .putString("version", version())
                        .apply()
                    lastUpdateError = null
                    updateCheckedThisProcess = true
                    Result.success(version())
                }
            } catch (error: Throwable) {
                // Throwable, not Exception: native/linkage Errors must not kill the process either.
                lastUpdateError = ErrorMessages.detail(error.message).ifBlank { EngineStateLogic.describe(error) }
                Log.e(TAG, "engine update failed", error)
                Result.failure(if (error is Exception) error else IllegalStateException(lastUpdateError, error))
            } finally {
                busy = false
            }
        }
    }

    fun lastUpdatedAt(): Long = prefs.getLong("updatedAt", 0L)

    /** Refreshes the program once it is older than [staleMs] (a day by default). */
    fun updateIfStale(channel: String = "stable", staleMs: Long = STALE_MS): Result<String?> =
        if (System.currentTimeMillis() - lastUpdatedAt() < staleMs) Result.success(version())
        else update(channel, force = true)

    fun fingerprint(): String = "${version().orEmpty()}|$ffmpegAvailable|$aria2cAvailable"

    companion object {
        private const val TAG = "MuviTools"
        const val STALE_MS = 24 * 60 * 60 * 1000L
    }
}

/** Pure phase/state mapping for the engine UI, unit-tested without Android/native code. */
internal object EngineStateLogic {
    /** Terminal phase after an init/update attempt — never leaves the UI on "checking". */
    fun phaseAfterAttempt(ytDlpReady: Boolean, updateError: String?): String =
        if (ytDlpReady && updateError == null) "ready" else "error"

    /** Tool row state: "checking" only while no init attempt has finished and no error is shown. */
    fun toolState(available: Boolean?, initAttempted: Boolean, phase: String): String = when {
        available == true -> "ready"
        available == false -> "unavailable"
        initAttempted || phase == "error" -> "unavailable"
        else -> "checking"
    }

    /**
     * Human, copyable description of any failure: real exception class, message and the
     * whole cause chain (e.g. ExceptionInInitializerError caused by the reflective
     * Commons Compress failure), never just an obfuscated class name like "yo0".
     */
    fun describe(error: Throwable): String {
        val parts = mutableListOf<String>()
        var current: Throwable? = error
        var depth = 0
        while (current != null && depth < 5) {
            val name = current.javaClass.name
            val msg = ErrorMessages.detail(current.message).ifBlank { current.message?.trim().orEmpty() }
            parts += if (msg.isNotBlank() && msg != name && msg != current.javaClass.simpleName) {
                "$name: $msg"
            } else {
                name
            }
            current = current.cause?.takeIf { it !== current }
            depth++
        }
        return parts.joinToString(" <- caused by ")
            .ifBlank { "Download engine failed to start." }
    }
}
