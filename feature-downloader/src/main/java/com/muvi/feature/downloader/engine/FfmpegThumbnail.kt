package com.muvi.feature.downloader.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.MediaStore
import android.util.Size
import com.yausername.ffmpeg.FFmpeg
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Last-resort video thumbnail extraction with the bundled ffmpeg, for
 * MKV/HEVC files Android's MediaMetadataRetriever cannot decode (black or
 * missing thumbnails). Bounded: one frame, small scale, hard timeout,
 * caller already limits concurrency and caches the result on disk.
 */
object FfmpegThumbnail {

    fun extract(context: Context, rawUri: String, requested: Size): Bitmap? {
        val path = resolvePath(context, rawUri) ?: return null
        if (!File(path).isFile) return null
        runCatching { FFmpeg.getInstance().init(context) }
        val binary = ffmpegBinary(context) ?: return null
        val out = File(context.cacheDir, "thumb-ffmpeg-${System.nanoTime()}.jpg")
        try {
            for (seekSec in listOf(30, 10, 60)) {
                val ok = runFfmpeg(context, binary, path, seekSec, requested, out)
                if (ok && out.isFile && out.length() > 0) {
                    BitmapFactory.decodeFile(out.absolutePath)?.let { return it }
                }
            }
            return null
        } finally {
            runCatching { out.delete() }
        }
    }

    private fun runFfmpeg(
        context: Context, binary: File, path: String, seekSec: Int, requested: Size, out: File,
    ): Boolean = runCatching {
        val width = requested.width.coerceIn(160, 720)
        val builder = ProcessBuilder(
            binary.absolutePath,
            "-hide_banner", "-loglevel", "error",
            "-ss", seekSec.toString(),
            "-i", path,
            "-frames:v", "1",
            "-vf", "scale=$width:-2",
            "-q:v", "4",
            "-y", out.absolutePath,
        ).redirectErrorStream(true)
        val packages = File(context.noBackupFilesDir, "youtubedl-android/packages")
        builder.environment()["LD_LIBRARY_PATH"] =
            "${File(packages, "ffmpeg/usr/lib").absolutePath}:${context.applicationInfo.nativeLibraryDir}"
        val process = builder.start()
        process.inputStream.readBytes()
        val finished = process.waitFor(20, TimeUnit.SECONDS)
        if (!finished) process.destroyForcibly()
        finished && process.exitValue() == 0
    }.getOrDefault(false)

    private fun ffmpegBinary(context: Context): File? {
        val packages = File(context.noBackupFilesDir, "youtubedl-android/packages")
        val candidates = listOf(
            File(packages, "ffmpeg/usr/bin/ffmpeg"),
            File(context.applicationInfo.nativeLibraryDir, "libffmpeg.so"),
            File(context.applicationInfo.nativeLibraryDir, "ffmpeg"),
        )
        return candidates.firstOrNull { it.isFile }
    }

    private fun resolvePath(context: Context, rawUri: String): String? {
        val uri = runCatching { Uri.parse(rawUri) }.getOrNull() ?: return null
        if (uri.scheme == "file") return uri.path
        if (uri.scheme != "content") return null
        return runCatching {
            context.contentResolver.query(
                uri, arrayOf(MediaStore.MediaColumns.DATA), null, null, null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        }.getOrNull()
    }
}
