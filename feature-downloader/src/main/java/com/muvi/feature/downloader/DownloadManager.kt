package com.muvi.feature.downloader

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Environment
import android.webkit.MimeTypeMap
import com.muvi.core.data.MediaRepository
import com.muvi.core.model.DownloadJob
import com.muvi.core.model.DownloadState
import com.muvi.core.model.FeatureFlags
import com.muvi.core.model.MediaKind
import com.muvi.feature.downloader.extractor.ExtractionResult
import com.muvi.feature.downloader.extractor.ExtractorRegistry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID

class DownloadManager(private val context: Context, private val repo: MediaRepository) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _jobs = MutableStateFlow<List<DownloadJob>>(emptyList())
    val jobs: StateFlow<List<DownloadJob>> = _jobs.asStateFlow()
    private var running: Job? = null
    private val paused = mutableSetOf<String>()
    private val canceled = mutableSetOf<String>()

    init { scope.launch { refresh() } }

    suspend fun refresh() { _jobs.value = repo.downloads() }

    fun inspectUrl(url: String, flags: FeatureFlags): ExtractionResult {
        return ExtractorRegistry.default { flags }.resolve(url)
    }

    fun isWifiConnected(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
    }

    fun enqueue(rawUrl: String): String? {
        val url = rawUrl.trim()
        if (!(url.startsWith("http://") || url.startsWith("https://"))) return null
        val id = UUID.randomUUID().toString()
        val name = guessName(url)
        val job = DownloadJob(id = id, sourceUrl = url, fileName = name, state = DownloadState.QUEUED, kind = guessKind(name))
        scope.launch {
            repo.upsertDownload(job)
            refresh()
            pump()
        }
        return id
    }

    fun pause(id: String) { paused += id }
    fun resume(id: String) {
        scope.launch {
            paused -= id
            val job = repo.getDownload(id) ?: return@launch
            if (job.state == DownloadState.PAUSED || job.state == DownloadState.FAILED) {
                repo.updateDownloadState(id, DownloadState.QUEUED, null)
                refresh(); pump()
            }
        }
    }
    fun cancel(id: String) {
        canceled += id
        scope.launch {
            val job = repo.getDownload(id)
            repo.updateDownloadState(id, DownloadState.CANCELED, "Canceled")
            job?.let { partialFile(it.fileName).delete() }
            refresh()
        }
    }

    private fun pump() {
        if (running?.isActive == true) return
        running = scope.launch {
            while (true) {
                val next = repo.nextQueuedDownload() ?: break
                download(next)
            }
            DownloadForegroundService.stop(context)
        }
    }

    private suspend fun download(job: DownloadJob) {
        val file = partialFile(job.fileName)
        var downloaded = if (file.exists()) file.length() else 0L
        try {
            repo.updateDownloadProgress(job.id, downloaded, null, DownloadState.RUNNING)
            refresh()
            DownloadForegroundService.update(context, "Downloading ${job.fileName}", "Starting...")
            val conn = (URL(job.sourceUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15000
                readTimeout = 20000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "MUVI/0.1")
                if (downloaded > 0) setRequestProperty("Range", "bytes=$downloaded-")
            }
            conn.connect()
            val code = conn.responseCode
            val isResume = code == HttpURLConnection.HTTP_PARTIAL && downloaded > 0
            if (!isResume) { downloaded = 0; if (file.exists()) file.delete() }
            if (code !in listOf(HttpURLConnection.HTTP_OK, HttpURLConnection.HTTP_PARTIAL)) {
                throw IllegalStateException("HTTP $code")
            }
            val total = parseTotal(conn, downloaded, isResume)
            val outDir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir
            outDir.mkdirs()
            RandomAccessFile(file, "rw").use { raf ->
                if (isResume) raf.seek(downloaded) else raf.setLength(0)
                conn.inputStream.use { input ->
                    val buf = ByteArray(16 * 1024)
                    var lastSave = 0L
                    while (true) {
                        if (canceled.remove(job.id)) {
                            file.delete(); repo.updateDownloadState(job.id, DownloadState.CANCELED, "Canceled"); refresh(); return
                        }
                        if (paused.remove(job.id)) {
                            repo.updateDownloadProgress(job.id, downloaded, total, DownloadState.PAUSED); refresh(); return
                        }
                        val n = input.read(buf)
                        if (n < 0) break
                        raf.write(buf, 0, n)
                        downloaded += n
                        val now = System.currentTimeMillis()
                        if (now - lastSave > 400) {
                            lastSave = now
                            repo.updateDownloadProgress(job.id, downloaded, total, DownloadState.RUNNING)
                            updateLocal(job.id, downloaded, total, DownloadState.RUNNING)
                            val pct = if (total != null && total > 0) ((downloaded * 100) / total).toInt() else -1
                            DownloadForegroundService.update(context, "Downloading ${job.fileName}", if (pct >= 0) "$pct%" else "${downloaded / 1024} KB", pct, 100)
                        }
                    }
                }
            }
            val finalName = uniqueName(outDir, job.fileName)
            val finalFile = File(outDir, finalName)
            if (!file.renameTo(finalFile)) { file.copyTo(finalFile, overwrite = true); file.delete() }
            val finalUri = finalFile.toURI().toString()
            val kind = guessKind(finalName)
            repo.completeDownload(job.id, finalUri, finalName, kind, finalFile.length())
            repo.registerDownloadedFile(job.id, finalName, finalUri, kind, finalFile.length())
            refresh()
        } catch (e: Exception) {
            repo.updateDownloadState(job.id, DownloadState.FAILED, e.message ?: "Download failed")
            refresh()
        }
    }

    private fun updateLocal(id: String, bytes: Long, total: Long?, state: DownloadState) {
        _jobs.value = _jobs.value.map { if (it.id == id) it.copy(bytesDownloaded = bytes, totalBytes = total, state = state) else it }
    }

    private fun partialFile(name: String): File {
        val dir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir
        dir.mkdirs()
        return File(dir, "$name.part")
    }

    private fun parseTotal(conn: HttpURLConnection, downloaded: Long, isResume: Boolean): Long? {
        val len = conn.getHeaderFieldLong("Content-Length", -1L)
        val range = conn.getHeaderField("Content-Range")
        if (isResume && range != null) {
            val total = range.substringAfter('/').toLongOrNull()
            if (total != null) return total
        }
        if (len > 0) return if (isResume) downloaded + len else len
        return null
    }

    private fun guessName(url: String): String {
        val raw = url.substringBefore('?').substringAfterLast('/').ifBlank { "download-${System.currentTimeMillis()}" }
        return raw.replace(Regex("[^A-Za-z0-9._-]"), "_").take(80).ifBlank { "download" }
    }
    private fun guessKind(name: String): MediaKind {
        val ext = name.substringAfterLast('.', "").lowercase()
        val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: ""
        return when {
            mime.startsWith("video/") || ext in setOf("mp4","mkv","webm","mov","3gp") -> MediaKind.VIDEO
            mime.startsWith("audio/") || ext in setOf("mp3","m4a","aac","wav","ogg","flac") -> MediaKind.MUSIC
            else -> MediaKind.OTHER
        }
    }
    private fun uniqueName(dir: File, name: String): String {
        var candidate = name
        var i = 1
        while (File(dir, candidate).exists()) {
            val dot = name.lastIndexOf('.')
            candidate = if (dot > 0) name.substring(0, dot) + "-$i" + name.substring(dot) else "$name-$i"
            i++
        }
        return candidate
    }
}
