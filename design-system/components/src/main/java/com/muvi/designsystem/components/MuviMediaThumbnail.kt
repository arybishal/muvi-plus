package com.muvi.designsystem.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.LruCache
import android.util.Size
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.muvi.designsystem.theme.MuviColors
import com.muvi.designsystem.theme.MuviRadius
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.io.File
import java.security.MessageDigest

/**
 * In-memory thumbnail store shared by every list.
 *
 * - One decode per URI, even when the same video shows on the hero, shelf and list at once.
 * - Bitmaps are decoded at the requested size, so scroll work stays small.
 * - Files with no artwork are remembered as misses, so a fling does not retry them.
 */
private object MuviThumbnailCache {
    private val cache = object : LruCache<String, Bitmap>(24 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }

    private val misses = object : LinkedHashMap<String, Boolean>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Boolean>?): Boolean = size > 512
    }

    private val inFlight = HashMap<String, Deferred<Bitmap?>>()
    private val loaderScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    // Bounded extraction: 95+ videos must not spawn 95 retrievers at once.
    private val gate = Semaphore(3)

    fun cached(key: String): Bitmap? = cache.get(key)?.takeIf { !it.isRecycled }

    private fun missed(key: String): Boolean = synchronized(misses) { misses.containsKey(key) }

    suspend fun load(key: String, loader: () -> Bitmap?): Bitmap? {
        cached(key)?.let { return it }
        if (missed(key)) return null
        val work = synchronized(inFlight) {
            inFlight[key] ?: loaderScope.async {
                val bitmap = gate.withPermit { runCatching { loader() }.getOrNull() }
                synchronized(inFlight) { inFlight.remove(key) }
                if (bitmap != null) {
                    cache.put(key, bitmap)
                } else {
                    synchronized(misses) { misses[key] = true }
                }
                bitmap
            }.also { started -> inFlight[key] = started }
        }
        return work.await()
    }
}

/** Optional last-resort frame extractor (e.g. bundled ffmpeg for MKV/HEVC
 * files the platform retriever cannot decode), registered by the app module. */
object MuviThumbnailFallback {
    @Volatile var extractor: ((Context, String, Size) -> Bitmap?)? = null
}

/**
 * Loads a local video frame or audio album-art thumbnail off the UI thread, with a size-aware
 * in-memory cache and one in-flight decode per image.
 */
@Composable
fun MuviMediaThumbnail(
    uri: String,
    isVideo: Boolean,
    fallbackIcon: ImageVector,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = MuviRadius.sm,
    fallbackBrush: Brush? = null,
    requestedSize: Size = if (isVideo) Size(320, 180) else Size(240, 240),
    overlay: (@Composable BoxScope.() -> Unit)? = null
) {
    val context = LocalContext.current
    val cacheKey = "${if (isVideo) "v" else "a"}:${requestedSize.width}x${requestedSize.height}:$uri"
    val bitmap by produceState<Bitmap?>(initialValue = MuviThumbnailCache.cached(cacheKey), key1 = cacheKey) {
        if (value != null) return@produceState
        value = MuviThumbnailCache.load(cacheKey) {
            loadLocalThumbnail(context, uri, isVideo, requestedSize)
        }
    }

    val imageBitmap = remember(bitmap) { bitmap?.asImageBitmap() }
    val shape = RoundedCornerShape(cornerRadius)
    val baseModifier = modifier
        .clip(shape)
        .let { m ->
            if (fallbackBrush != null) m.background(fallbackBrush) else m.background(MuviColors.SurfaceElevated)
        }
        .border(1.dp, MuviColors.BorderSubtle, shape)
    Box(
        modifier = baseModifier,
        contentAlignment = Alignment.Center
    ) {
        if (imageBitmap != null) {
            Image(
                bitmap = imageBitmap,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Icon(
                imageVector = fallbackIcon,
                contentDescription = null,
                tint = if (fallbackBrush != null) Color.White else MuviColors.Accent,
                modifier = Modifier.size(22.dp)
            )
        }
        if (overlay != null) {
            overlay()
        }
    }
}

private fun loadLocalThumbnail(context: Context, rawUri: String, isVideo: Boolean, requested: Size): Bitmap? {
    val parsed = runCatching { Uri.parse(rawUri) }.getOrNull() ?: return null

    // Disk cache first: reopening the app shows thumbnails instantly instead
    // of re-extracting every frame. Key includes file size/mtime when known.
    val cacheFile = thumbnailCacheFile(context, rawUri, parsed, requested)
    cacheFile?.takeIf { it.isFile && it.length() > 0 }?.let { file ->
        BitmapFactory.decodeFile(file.absolutePath)?.takeIf { !isNearBlack(it) }?.let { return it }
    }

    val bitmap = extractThumbnail(context, parsed, isVideo, requested) ?: return null
    if (cacheFile != null) {
        runCatching {
            cacheFile.parentFile?.mkdirs()
            val tmp = File(cacheFile.parentFile, cacheFile.name + ".tmp")
            tmp.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 82, it) }
            if (!tmp.renameTo(cacheFile)) tmp.delete()
        }
    }
    return bitmap
}

private fun thumbnailCacheFile(context: Context, rawUri: String, parsed: Uri, requested: Size): File? =
    runCatching {
        val stamp = if (parsed.scheme == "file") {
            val f = File(parsed.path ?: "")
            if (f.exists()) ":${f.length()}:${f.lastModified()}" else ""
        } else ""
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("$rawUri:${requested.width}x${requested.height}$stamp".toByteArray())
            .joinToString("") { "%02x".format(it) }
        File(File(context.cacheDir, "thumbs"), "$digest.jpg")
    }.getOrNull()

private fun extractThumbnail(context: Context, parsed: Uri, isVideo: Boolean, requested: Size): Bitmap? {
    if (!isVideo) {
        val retriever = MediaMetadataRetriever()
        return runCatching {
            if (parsed.scheme == "file" && !parsed.path.isNullOrBlank()) retriever.setDataSource(parsed.path)
            else retriever.setDataSource(context, parsed)
            val bytes = retriever.embeddedPicture ?: return@runCatching null
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
            opts.inSampleSize = calculateInSampleSize(opts.outWidth, opts.outHeight, requested.width, requested.height)
            opts.inJustDecodeBounds = false
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
        }.getOrNull().also { runCatching { retriever.release() } }
    }

    // Video: extract a real frame away from the (usually black) opening.
    // MediaStore's loadThumbnail was tried first before and returned the
    // black t=0 frame, which is why every thumbnail was a black box; it is
    // now only a fallback and near-black results are rejected everywhere.
    val retriever = MediaMetadataRetriever()
    val frame = runCatching {
        if (parsed.scheme == "file" && !parsed.path.isNullOrBlank()) retriever.setDataSource(parsed.path)
        else retriever.setDataSource(context, parsed)
        val durationMs = retriever
            .extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        val candidatesUs = thumbnailCandidateTimesUs(durationMs)
        var best: Bitmap? = null
        for (timeUs in candidatesUs) {
            val candidate = runCatching {
                if (Build.VERSION.SDK_INT >= 27) {
                    retriever.getScaledFrameAtTime(
                        timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                        requested.width, requested.height,
                    )
                } else {
                    retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                }
            }.getOrNull() ?: continue
            if (!isNearBlack(candidate)) { best = candidate; break }
            if (best == null) best = candidate
        }
        // Embedded cover art (common in MKV) beats a black frame.
        if (best == null || isNearBlack(best)) {
            retriever.embeddedPicture?.let { bytes ->
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                    ?.takeIf { !isNearBlack(it) }?.let { best = it }
            }
        }
        best?.takeIf { !isNearBlack(it) }
    }.getOrNull().also { runCatching { retriever.release() } }
    if (frame != null) return scaleDown(frame, requested)

    // Fallback: MediaStore thumbnail, still rejecting black frames.
    if (Build.VERSION.SDK_INT >= 29 && parsed.scheme == "content") {
        val thumb = runCatching { context.contentResolver.loadThumbnail(parsed, requested, null) }.getOrNull()
        if (thumb != null && !isNearBlack(thumb)) return thumb
    }
    // Last resort (MKV/HEVC the platform retriever cannot decode): bundled
    // ffmpeg extractor registered by the app, if available.
    val fallback = MuviThumbnailFallback.extractor
        ?.let { runCatching { it(context, parsed.toString(), requested) }.getOrNull() }
    return fallback?.takeIf { !isNearBlack(it) }?.let { scaleDown(it, requested) }
}

/** Frame times to try: ~10% in first, then fixed early points, then deeper. */
internal fun thumbnailCandidateTimesUs(durationMs: Long): List<Long> {
    if (durationMs <= 0L) return listOf(5_000_000L, 1_000_000L)
    val pointsMs = listOf(
        durationMs / 10,
        5_000L, 15_000L, 30_000L,
        durationMs / 4, durationMs / 2,
    )
    return pointsMs.map { it.coerceIn(500L, (durationMs - 500L).coerceAtLeast(500L)) }
        .distinct().map { it * 1000L }
}

/** True when sampled pixels are essentially all black (opening fade/logo). */
internal fun isNearBlack(bitmap: Bitmap): Boolean {
    if (bitmap.width == 0 || bitmap.height == 0) return true
    val stepX = (bitmap.width / 16).coerceAtLeast(1)
    val stepY = (bitmap.height / 16).coerceAtLeast(1)
    var total = 0L
    var count = 0
    var y = stepY / 2
    while (y < bitmap.height) {
        var x = stepX / 2
        while (x < bitmap.width) {
            val pixel = runCatching { bitmap.getPixel(x, y) }.getOrDefault(0)
            total += ((pixel shr 16 and 0xFF) * 299 + (pixel shr 8 and 0xFF) * 587 +
                (pixel and 0xFF) * 114) / 1000
            count++
            x += stepX
        }
        y += stepY
    }
    return count == 0 || total / count < 14
}

private fun scaleDown(bitmap: Bitmap, requested: Size): Bitmap {
    if (bitmap.width <= requested.width && bitmap.height <= requested.height) return bitmap
    val scale = minOf(
        requested.width.toFloat() / bitmap.width,
        requested.height.toFloat() / bitmap.height,
    ).coerceAtMost(1f)
    if (scale <= 0f) return bitmap
    return runCatching {
        Bitmap.createScaledBitmap(
            bitmap,
            (bitmap.width * scale).toInt().coerceAtLeast(1),
            (bitmap.height * scale).toInt().coerceAtLeast(1),
            true,
        )
    }.getOrDefault(bitmap)
}

private fun calculateInSampleSize(width: Int, height: Int, reqW: Int, reqH: Int): Int {
    var sample = 1
    if (height > reqH || width > reqW) {
        val halfH = height / 2
        val halfW = width / 2
        while ((halfH / sample) >= reqH && (halfW / sample) >= reqW) {
            sample *= 2
        }
    }
    return sample
}
