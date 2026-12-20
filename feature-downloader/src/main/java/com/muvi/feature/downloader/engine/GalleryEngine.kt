package com.muvi.feature.downloader.engine

import android.content.Context
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/**
 * The gallery engine on Android: gallery-dl is a pure-Python program run by the interpreter the download
 * engine library already ships (`libpython.so`, its packages extracted by the engine's init). The program
 * and its pure-Python dependencies are one zip, `assets/gallery/gdl.zip`, copied to `filesDir/gallery/`
 * and put on PYTHONPATH (zipimport).
 */
class GalleryEngine(private val context: Context, private val tools: Tools) {
    data class Output(val exit: Int, val stdout: String, val stderr: String, val timedOut: Boolean = false, val cancelled: Boolean = false)

    private val directory get() = File(context.filesDir, "gallery")

    /** Copies the packaged zip into the app's data when it is missing or differs from the packaged version; returns it. */
    @Synchronized
    fun installPackage(): File {
        val target = File(directory, ZIP)
        val marker = File(directory, MANIFEST)
        val packaged = context.assets.open("gallery/$MANIFEST").use { it.readBytes().toString(Charsets.UTF_8) }
        val installed = marker.takeIf { it.isFile }?.readText()
        if (installed == packaged && target.isFile) return target
        directory.mkdirs()
        val temporary = File(directory, "$ZIP.tmp")
        context.assets.open("gallery/$ZIP").use { input -> temporary.outputStream().use { input.copyTo(it) } }
        if (!temporary.renameTo(target)) {
            target.delete()
            if (!temporary.renameTo(target)) throw IOException("The gallery engine package could not be installed.")
        }
        marker.writeText(packaged)
        return target
    }

    /** Runs gallery-dl with [args] (after `-m gallery_dl`), serialized against engine updates. */
    fun run(args: List<String>, timeoutSeconds: Long, onLine: ((String) -> Unit)? = null, cancelled: () -> Boolean = { false }): Output =
        tools.withExecution { runInternal(args, timeoutSeconds, onLine, cancelled) }

    private fun runInternal(args: List<String>, timeoutSeconds: Long, onLine: ((String) -> Unit)?, cancelled: () -> Boolean): Output {
        val python = File(context.applicationInfo.nativeLibraryDir, "libpython.so")
        if (!python.isFile) throw IOException("The photo engine is not available on this device.")
        tools.ensureReady()
        val zip = installPackage()
        val builder = ProcessBuilder(listOf(python.absolutePath, "-m", "gallery_dl") + args)
        builder.environment().putAll(GalleryLogic.environment(context.applicationInfo.nativeLibraryDir, context.noBackupFilesDir.absolutePath, context.filesDir.absolutePath, zip.absolutePath, context.cacheDir.absolutePath))
        val process = builder.start()
        process.outputStream.close()
        val stdout = Collector(MAX_STDOUT)
        val stderr = Collector(1_000_000)
        val readers = listOf(
            Thread { pump(process.inputStream, stdout, onLine) }.apply { isDaemon = true; start() },
            Thread { pump(process.errorStream, stderr, null) }.apply { isDaemon = true; start() },
        )
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(timeoutSeconds)
        var timedOut = false
        var stopped = false
        try {
            while (!process.waitFor(100, TimeUnit.MILLISECONDS)) {
                if (cancelled()) { stopped = true; break }
                if (System.nanoTime() > deadline) { timedOut = true; break }
            }
        } catch (interrupted: InterruptedException) {
            stopped = true
            Thread.currentThread().interrupt()
        }
        if (timedOut || stopped) { process.destroyForcibly(); process.waitFor(2, TimeUnit.SECONDS) }
        readers.forEach { it.join(2000) }
        val exit = if (timedOut || stopped) -1 else process.exitValue()
        return Output(exit, stdout.text(), stderr.text(), timedOut, stopped)
    }

    /** The `-j` listing of [url] (up to 200 items). */
    fun inspect(url: String, cookiesFile: String? = null, timeoutSeconds: Long = 45, cancelled: () -> Boolean = { false }): String {
        val output = run(GalleryLogic.inspectArgs(url, cookiesFile), timeoutSeconds, cancelled = cancelled)
        if (output.stdout.isBlank() && output.stderr.isNotBlank()) {
            throw IllegalStateException(GalleryLogic.errorText(output.stderr, output.timedOut))
        }
        if (output.timedOut) throw IllegalStateException("Reading this link timed out. Try again.")
        return output.stdout
    }

    private class Collector(private val limit: Int) {
        private val buffer = ByteArrayOutputStream()
        @Synchronized fun add(bytes: ByteArray, length: Int) {
            val room = limit - buffer.size()
            if (room > 0) buffer.write(bytes, 0, minOf(room, length))
        }
        @Synchronized fun text(): String = buffer.toString(Charsets.UTF_8.name())
    }

    private fun pump(stream: InputStream, into: Collector, onLine: ((String) -> Unit)?) {
        try {
            if (onLine == null) {
                val bytes = ByteArray(8192)
                while (true) {
                    val n = stream.read(bytes)
                    if (n < 0) break
                    into.add(bytes, n)
                }
            } else {
                stream.bufferedReader(Charsets.UTF_8).forEachLine { raw ->
                    val line = raw.trim()
                    val bytes = (line + "\n").toByteArray(Charsets.UTF_8)
                    into.add(bytes, bytes.size)
                    onLine(line)
                }
            }
        } catch (_: IOException) { }
    }

    companion object {
        private const val ZIP = "gdl.zip"
        private const val MANIFEST = "gdl.json"
        private const val MAX_STDOUT = 50 * 1024 * 1024
    }
}

/** The pure parts of [GalleryEngine]: the command line, the environment and the printed paths. */
object GalleryLogic {
    fun packageSha(manifest: String?): String? =
        manifest?.let { Regex("\"sha256\"\\s*:\\s*\"([0-9a-f]{64})\"").find(it)?.groupValues?.get(1) }

    private fun base(cookiesFile: String?): List<String> =
        listOf("--config-ignore", "--retries", "2", "--http-timeout", "15") +
            (if (cookiesFile != null) listOf("--cookies", cookiesFile) else emptyList())

    fun inspectArgs(url: String, cookiesFile: String?): List<String> =
        base(cookiesFile) + listOf("-j", "--range", "1-200", "--", url)

    /** Downloads into [folder]; [range] selects positions (null = all). The engine prints each saved file's path. */
    fun downloadArgs(url: String, folder: String, range: String?, cookiesFile: String?): List<String> =
        base(cookiesFile) + listOf("-D", folder) + (if (range != null) listOf("--range", range) else emptyList()) + listOf("--", url)

    fun errorText(stderr: String, timedOut: Boolean): String = when {
        timedOut -> "The download timed out."
        stderr.isBlank() -> "No images were downloaded from this link."
        else -> Regex("""(?m)^\[[\w.-]+]\[error]\s*""").replace(stderr, "ERROR: ")
    }

    /** A path the engine printed for a saved file, or null for any other line. */
    fun savedPath(line: String): String? = line.removePrefix("#").trim().takeIf { it.startsWith("/") }

    fun environment(nativeLibraryDir: String, noBackupDir: String, filesDir: String, zipPath: String, cacheDir: String): Map<String, String> {
        val packages = "$noBackupDir/youtubedl-android/packages"
        val python = "$packages/python/usr"
        return mapOf(
            "PYTHONHOME" to python,
            "LD_LIBRARY_PATH" to "$python/lib:$packages/ffmpeg/usr/lib:$nativeLibraryDir",
            "SSL_CERT_FILE" to "$python/etc/tls/cert.pem",
            "PYTHONPATH" to zipPath,
            "PYTHONDONTWRITEBYTECODE" to "1",
            "PYTHONIOENCODING" to "utf-8",
            "HOME" to filesDir,
            "TMPDIR" to cacheDir,
        )
    }

    fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val bytes = ByteArray(65536)
            while (true) {
                val n = input.read(bytes)
                if (n < 0) break
                digest.update(bytes, 0, n)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}
