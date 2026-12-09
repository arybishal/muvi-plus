package com.muvi.feature.settings

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

data class AppRelease(
    val version: String,
    val notes: String,
    val apkUrl: String,
    val pageUrl: String,
)

object AppUpdate {
    suspend fun check(repo: String, currentVersion: String): Result<AppRelease?> = withContext(Dispatchers.IO) {
        runCatching {
            val conn = (URL("https://api.github.com/repos/$repo/releases/latest").openConnection() as HttpURLConnection).apply {
                connectTimeout = 10000
                readTimeout = 10000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "MUVI-Update")
            }
            conn.connect()
            if (conn.responseCode != 200) {
                conn.disconnect()
                error("Update check failed (HTTP ${conn.responseCode})")
            }
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            conn.disconnect()
            val json = JSONObject(body)
            val tag = json.optString("tag_name", "").trim()
            val version = tag.removePrefix("v").removePrefix("V")
            val notes = json.optString("body", "").trim()
            val pageUrl = json.optString("html_url", "https://github.com/$repo/releases/latest")
            val apkUrl = findApkUrl(json) ?: ""
            if (version.isBlank()) return@runCatching null
            if (isNewer(version, currentVersion)) AppRelease(version, notes, apkUrl, pageUrl) else null
        }
    }

    suspend fun download(context: Context, release: AppRelease, onProgress: (Int) -> Unit): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            if (release.apkUrl.isBlank()) error("No APK found in the latest release.")
            val dir = File(context.cacheDir, "updates").apply { mkdirs() }
            dir.listFiles()?.forEach { it.delete() }
            val file = File(dir, "muvi-${release.version}.apk")
            val conn = (URL(release.apkUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15000
                readTimeout = 20000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "MUVI-Update")
            }
            conn.connect()
            if (conn.responseCode != 200) { conn.disconnect(); error("Download failed (HTTP ${conn.responseCode})") }
            val total = conn.contentLengthLong
            conn.inputStream.use { input ->
                file.outputStream().use { out ->
                    val buf = ByteArray(16 * 1024)
                    var read = 0L
                    var n: Int
                    var last = -1
                    while (input.read(buf).also { n = it } >= 0) {
                        out.write(buf, 0, n)
                        read += n
                        val pct = if (total > 0) ((read * 100) / total).toInt() else -1
                        if (pct != last) { last = pct; onProgress(pct) }
                    }
                }
            }
            conn.disconnect()
            file
        }
    }

    fun install(context: Context, file: File) {
        val uri: Uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    private fun findApkUrl(json: JSONObject): String? {
        val assets = json.optJSONArray("assets") ?: return null
        for (i in 0 until assets.length()) {
            val a = assets.optJSONObject(i) ?: continue
            val name = a.optString("name", "")
            val url = a.optString("browser_download_url", "")
            if (name.endsWith(".apk", ignoreCase = true) && url.isNotBlank()) return url
        }
        return null
    }

    private fun isNewer(latest: String, current: String): Boolean {
        val l = latest.split('.', '-', '_').mapNotNull { it.toIntOrNull() }
        val c = current.removePrefix("v").removePrefix("V").split('.', '-', '_').mapNotNull { it.toIntOrNull() }
        val n = maxOf(l.size, c.size)
        for (i in 0 until n) {
            val lv = l.getOrElse(i) { 0 }
            val cv = c.getOrElse(i) { 0 }
            if (lv != cv) return lv > cv
        }
        return false
    }
}
