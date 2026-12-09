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

    fun cached(key: String): Bitmap? = cache.get(key)?.takeIf { !it.isRecycled }

    private fun missed(key: String): Boolean = synchronized(misses) { misses.containsKey(key) }

    suspend fun load(key: String, loader: () -> Bitmap?): Bitmap? {
        cached(key)?.let { return it }
        if (missed(key)) return null
        val work = synchronized(inFlight) {
            inFlight[key] ?: loaderScope.async {
                val bitmap = runCatching { loader() }.getOrNull()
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
    if (Build.VERSION.SDK_INT >= 29 && parsed.scheme == "content") {
        val thumb = runCatching { context.contentResolver.loadThumbnail(parsed, requested, null) }.getOrNull()
        if (thumb != null) return thumb
    }

    val retriever = MediaMetadataRetriever()
    return runCatching {
        if (parsed.scheme == "file" && !parsed.path.isNullOrBlank()) {
            retriever.setDataSource(parsed.path)
        } else {
            retriever.setDataSource(context, parsed)
        }
        if (isVideo) {
            // Ask the retriever for a small frame. A full 4K frame costs memory and decode time.
            if (Build.VERSION.SDK_INT >= 27) {
                retriever.getScaledFrameAtTime(
                    1_000_000L,
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                    requested.width,
                    requested.height,
                )
            } else {
                retriever.getFrameAtTime(1_000_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    ?: retriever.frameAtTime
            }
        } else {
            val bytes = retriever.embeddedPicture ?: return@runCatching null
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
            opts.inSampleSize = calculateInSampleSize(opts.outWidth, opts.outHeight, requested.width, requested.height)
            opts.inJustDecodeBounds = false
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
        }
    }.getOrNull().also {
        runCatching { retriever.release() }
    }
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
