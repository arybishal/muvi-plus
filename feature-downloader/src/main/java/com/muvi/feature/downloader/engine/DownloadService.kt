package com.muvi.feature.downloader.engine

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.content.pm.PackageManager
import android.net.Uri
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat

/** Holds the running engine for the service and notifications (set by the application). */
object DownloadEngineHolder {
    @Volatile var engine: MediaEngine? = null
}

/**
 * Keeps the process alive while any job is active and owns the single progress notification
 * (aggregate percent, speed and count), with pause/cancel actions.
 */
class DownloadService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private val engine get() = DownloadEngineHolder.engine
    @Volatile private var destroyed = false
    private var lastKey: Any? = null
    private var idleSince = 0L
    private var wakeLock: PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null
    private var warnedWakeLock = false
    private var warnedWifiLock = false

    private fun active(): List<Job> = engine?.jobs?.value?.filter { it.status.active }.orEmpty()

    @Suppress("DEPRECATION")
    private fun acquireLocks() {
        // WifiLock needs CHANGE_WIFI_STATE and WakeLock needs WAKE_LOCK in the app manifest
        // (coordinator-owned). Check first so a missing permission is a logged no-op, not a
        // silently swallowed SecurityException on every tick.
        try {
            if (ContextCompat.checkSelfPermission(this, android.Manifest.permission.WAKE_LOCK) == PackageManager.PERMISSION_GRANTED) {
                if (wakeLock == null) {
                    wakeLock = getSystemService(PowerManager::class.java)
                        ?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "muvi:downloads")?.apply { setReferenceCounted(false) }
                }
                if (wakeLock?.isHeld == false) wakeLock?.acquire(LOCK_TIMEOUT_MS)
            } else if (!warnedWakeLock) {
                warnedWakeLock = true
                Log.w(TAG, "WAKE_LOCK not granted; downloads may pause when the screen is off")
            }
            if (ContextCompat.checkSelfPermission(this, android.Manifest.permission.CHANGE_WIFI_STATE) == PackageManager.PERMISSION_GRANTED) {
                if (wifiLock == null) {
                    wifiLock = (applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager)
                        ?.createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "muvi:downloads")?.apply { setReferenceCounted(false) }
                }
                if (wifiLock?.isHeld == false) wifiLock?.acquire()
            } else if (!warnedWifiLock) {
                warnedWifiLock = true
                Log.w(TAG, "CHANGE_WIFI_STATE not granted; Wi-Fi may sleep during downloads")
            }
        } catch (error: Exception) {
            Log.w(TAG, "could not acquire download locks: ${error.message}")
        }
    }

    private fun releaseLocks() {
        runCatching { if (wakeLock?.isHeld == true) wakeLock?.release() }
        runCatching { if (wifiLock?.isHeld == true) wifiLock?.release() }
    }

    private val ticker = object : Runnable {
        override fun run() {
            if (destroyed) return
            val jobs = active()
            if (jobs.isEmpty()) {
                if (idleSince == 0L) idleSince = System.currentTimeMillis()
                if (System.currentTimeMillis() - idleSince >= IDLE_GRACE_MS) {
                    synchronized(companionLock) { workDesired = false }
                    releaseLocks()
                    ServiceCompat.stopForeground(this@DownloadService, ServiceCompat.STOP_FOREGROUND_REMOVE)
                    stopSelf()
                    return
                }
            } else {
                idleSince = 0L
                acquireLocks()
                val key = jobs.map { listOf(it.id, it.status, it.percent.toInt(), it.speed?.div(50_000), it.phase) }
                if (key != lastKey) {
                    lastKey = key
                    val manager = getSystemService(NotificationManager::class.java)
                    runCatching { manager?.notify(NOTIFICATION_ID, progressNotification(jobs)) }
                }
            }
            handler.postDelayed(this, REFRESH_MS)
        }
    }

    override fun onCreate() {
        super.onCreate()
        running = true
        channels()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        try {
            ServiceCompat.startForeground(
                this, NOTIFICATION_ID, progressNotification(active()),
                if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0,
            )
        } catch (error: RuntimeException) {
            Log.w(TAG, "startForeground failed: ${error.message}")
            stopSelf()
            return START_NOT_STICKY
        }
        lastKey = null
        acquireLocks()
        val id = intent?.getStringExtra(EXTRA_JOB)
        val action = intent?.action
        if (id != null && action != null && engine != null) {
            engine?.let { current ->
                when (action) {
                    ACTION_CANCEL -> current.cancel(id)
                    ACTION_PAUSE -> current.pause(id)
                    ACTION_RESUME -> current.resume(id)
                    ACTION_RETRY -> current.retry(id)
                }
            }
        }
        handler.removeCallbacks(ticker)
        handler.postDelayed(ticker, 100)
        return START_NOT_STICKY
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        // Android 15 limits dataSync services: pause (not cancel) so partial files resume later.
        destroyed = true
        releaseLocks()
        val items = active()
        Thread { items.forEach { runCatching { engine?.pause(it.id) } } }.start()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        destroyed = true
        handler.removeCallbacks(ticker)
        releaseLocks()
        super.onDestroy()
        // If jobs are still active (e.g. stop raced an enqueue), bring the service back so an
        // enqueued job always has its foreground service.
        synchronized(companionLock) {
            running = false
            val now = System.currentTimeMillis()
            if (workDesired && DownloadEngineHolder.engine?.hasActiveJobs() == true &&
                now - lastRestartAt > 10_000L
            ) {
                lastRestartAt = now
                beginWorkLocked(applicationContext)
            } else {
                workDesired = false
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun channels() = ensureChannels(this)

    private fun progressNotification(jobs: List<Job>): Notification {
        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setOnlyAlertOnce(true)
            .setOngoing(jobs.isNotEmpty())
            .setContentTitle(titleFor(jobs))
            .setContentText(textFor(jobs))
        val first = jobs.maxByOrNull { it.speed ?: 0 }
        if (first != null) {
            builder.setProgress(100, first.percent.toInt().coerceIn(0, 100), false)
            builder.addAction(0, "Pause", action(ACTION_PAUSE, first.id))
            builder.addAction(0, "Cancel", action(ACTION_CANCEL, first.id))
        }
        return builder.build()
    }

    private fun titleFor(jobs: List<Job>): String = when {
        jobs.isEmpty() -> "Downloads"
        jobs.size == 1 -> jobs.first().title
        else -> "Downloading ${jobs.size} items"
    }

    private fun textFor(jobs: List<Job>): String {
        if (jobs.isEmpty()) return "Finished"
        val first = jobs.first()
        val parts = mutableListOf<String>()
        if (jobs.size == 1) {
            first.phase?.let { parts += it }
            if (first.percent > 0) parts += "${first.percent.toInt()}%"
            first.speed?.takeIf { it > 0 }?.let { parts += "${it / (1024 * 1024)} MB/s" }
        } else {
            parts += "${jobs.count { it.percent > 0 }} of ${jobs.size}"
        }
        return parts.joinToString(" · ").ifBlank { "Starting…" }
    }

    private fun action(action: String, id: String): PendingIntent {
        val intent = Intent(this, DownloadService::class.java).setAction(action).putExtra(EXTRA_JOB, id)
        return PendingIntent.getService(this, action.hashCode() + id.hashCode(), intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    companion object {
        const val ACTION_CANCEL = "com.muvi.downloader.CANCEL"
        const val ACTION_PAUSE = "com.muvi.downloader.PAUSE"
        const val ACTION_RESUME = "com.muvi.downloader.RESUME"
        const val ACTION_RETRY = "com.muvi.downloader.RETRY"
        private const val TAG = "MuviDownloadSvc"
        private const val CHANNEL_ID = "muvi_downloads"
        private const val COMPLETED_CHANNEL_ID = "muvi_downloads_done"
        private const val NOTIFICATION_ID = 2201
        private const val EXTRA_JOB = "jobId"
        private const val REFRESH_MS = 1000L
        private const val IDLE_GRACE_MS = 1500L
        private const val LOCK_TIMEOUT_MS = 6 * 60 * 60 * 1000L

        private val companionLock = Any()
        @Volatile private var running = false
        @Volatile private var workDesired = false
        @Volatile private var lastRestartAt = 0L

        /**
         * Ensures the foreground service is (being) started for active work. Always issues the
         * start request — startForegroundService on a running service just re-delivers
         * onStartCommand — so an enqueue that races a stop can never be left without an FGS.
         */
        fun beginWork(context: Context) {
            synchronized(companionLock) { beginWorkLocked(context) }
        }

        private fun beginWorkLocked(context: Context) {
            workDesired = true
            val started = runCatching {
                ContextCompat.startForegroundService(context, Intent(context, DownloadService::class.java))
            }.onFailure { Log.w(TAG, "could not start download service: ${it.message}") }.isSuccess
            if (started) running = true
        }

        /** Stops only when no job is active; a job enqueued in the meantime keeps its service. */
        fun stop(context: Context) {
            synchronized(companionLock) {
                if (DownloadEngineHolder.engine?.hasActiveJobs() == true) {
                    beginWorkLocked(context)
                    return
                }
                workDesired = false
                if (!running) return
                running = false
                runCatching { context.stopService(Intent(context, DownloadService::class.java)) }
            }
        }

        private fun ensureChannels(context: Context) {
            if (Build.VERSION.SDK_INT >= 26) {
                val manager = context.getSystemService(NotificationManager::class.java) ?: return
                manager.createNotificationChannel(
                    NotificationChannel(CHANNEL_ID, "Downloads", NotificationManager.IMPORTANCE_LOW),
                )
                manager.createNotificationChannel(
                    NotificationChannel(COMPLETED_CHANNEL_ID, "Download complete", NotificationManager.IMPORTANCE_DEFAULT),
                )
            }
        }

        /** "Download complete" notification; tapping opens the app (file is in Download/MUVI + Library). */
        fun notifyCompleted(context: Context, title: String, fileUri: Uri?) {
            runCatching {
                ensureChannels(context)
                val launch = context.packageManager.getLaunchIntentForPackage(context.packageName)
                val pending = launch?.let {
                    PendingIntent.getActivity(
                        context, title.hashCode(), it,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                    )
                }
                val notification = NotificationCompat.Builder(context, COMPLETED_CHANNEL_ID)
                    .setSmallIcon(android.R.drawable.stat_sys_download_done)
                    .setContentTitle("Download complete")
                    .setContentText(title)
                    .setStyle(NotificationCompat.BigTextStyle().bigText("$title\nSaved to Download/MUVI"))
                    .setAutoCancel(true)
                    .apply { if (pending != null) setContentIntent(pending) }
                    .build()
                context.getSystemService(NotificationManager::class.java)
                    ?.notify(COMPLETED_ID_BASE + (title.hashCode() and 0x3FF), notification)
            }.onFailure { Log.w(TAG, "completion notification failed: ${it.message}") }
        }

        private const val COMPLETED_ID_BASE = 2400
    }
}
