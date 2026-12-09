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
import android.os.PowerManager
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

    private fun active(): List<Job> = engine?.jobs?.value?.filter { it.status.active }.orEmpty()

    @Suppress("DEPRECATION")
    private fun acquireLocks() {
        try {
            if (wakeLock == null) {
                wakeLock = getSystemService(PowerManager::class.java)
                    ?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "muvi:downloads")?.apply { setReferenceCounted(false) }
            }
            if (wakeLock?.isHeld == false) wakeLock?.acquire(LOCK_TIMEOUT_MS)
            if (wifiLock == null) {
                wifiLock = (applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager)
                    ?.createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "muvi:downloads")?.apply { setReferenceCounted(false) }
            }
            if (wifiLock?.isHeld == false) wifiLock?.acquire()
        } catch (_: Exception) { /* Locks are an optimisation; downloads continue without them. */ }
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
        } catch (_: RuntimeException) {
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
        running = false
        handler.removeCallbacks(ticker)
        releaseLocks()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun channels() {
        if (Build.VERSION.SDK_INT >= 26) {
            getSystemService(NotificationManager::class.java)
                .createNotificationChannel(NotificationChannel(CHANNEL_ID, "Downloads", NotificationManager.IMPORTANCE_LOW))
        }
    }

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
        private const val CHANNEL_ID = "muvi_downloads"
        private const val NOTIFICATION_ID = 2201
        private const val EXTRA_JOB = "jobId"
        private const val REFRESH_MS = 1000L
        private const val IDLE_GRACE_MS = 1500L
        private const val LOCK_TIMEOUT_MS = 6 * 60 * 60 * 1000L

        @Volatile private var running = false

        /** Starts the foreground service before committing queue work. */
        fun beginWork(context: Context) {
            if (running) return
            val started = runCatching {
                ContextCompat.startForegroundService(context, Intent(context, DownloadService::class.java))
            }.isSuccess
            if (started) running = true
        }

        fun stop(context: Context) {
            if (!running) return
            running = false
            runCatching { context.stopService(Intent(context, DownloadService::class.java)) }
        }
    }
}
