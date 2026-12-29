package com.muvi.feature.video

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.NetworkInterface

internal val ExtrasOrange = Color(0xFFFF7A1A)

/** Quality/HDR badge from real stats + title tokens (HDR only when named). */
internal fun qualityBadge(title: String, width: Int, height: Int): String? {
    val t = title.uppercase()
    val res = when {
        height >= 2000 || width >= 3800 -> "4K"
        height >= 1400 -> "1440p"
        height >= 1000 -> "1080p"
        height >= 700 -> "720p"
        height >= 400 -> "480p"
        else -> null
    }
    val hdr = when {
        "DOLBY VISION" in t || Regex("\\bDV\\b").containsMatchIn(t) -> "Dolby Vision"
        "HDR10+" in t -> "HDR10+"
        "HDR" in t -> "HDR"
        else -> null
    }
    return listOfNotNull(res, hdr).joinToString(" · ").ifBlank { null }
}

/** Intro chapter containing [posMs], or null. Named intro/opening, or a
 *  short first chapter starting near 0 (heuristic, only in first 4 min). */
internal fun introChapter(chapters: List<ChapterInfo>, posMs: Long): ChapterInfo? {
    if (chapters.isEmpty() || posMs > 4 * 60_000L) return null
    val sorted = chapters.sortedBy { it.timeOffsetMs }
    val current = sorted.lastOrNull { it.timeOffsetMs <= posMs } ?: return null
    val name = current.name.lowercase()
    val named = listOf("intro", "opening", "op ", "theme").any { it in name }
    val next = sorted.firstOrNull { it.timeOffsetMs > current.timeOffsetMs }
    val shortFirst = current == sorted.first() && current.timeOffsetMs < 30_000L &&
        next != null && next.timeOffsetMs - current.timeOffsetMs in 20_000L..180_000L &&
        sorted.size > 2
    return if (named || shortFirst) current else null
}

internal fun introEndMs(chapters: List<ChapterInfo>, intro: ChapterInfo): Long =
    chapters.filter { it.timeOffsetMs > intro.timeOffsetMs }
        .minOfOrNull { it.timeOffsetMs } ?: (intro.timeOffsetMs + 90_000L)

@Composable
internal fun ExtrasPill(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Row(
        modifier = modifier.clip(CircleShape).background(Color(0xCC16161D))
            .border(1.dp, Color.White.copy(alpha = 0.3f), CircleShape)
            .clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text, color = Color.White, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
    }
}

@Composable
internal fun StatsOverlayBox(controller: PlayerController, modifier: Modifier = Modifier) {
    LaunchedEffect(Unit) { while (isActive) { controller.refreshStats(); delay(1000) } }
    val s = controller.stats
    Column(
        modifier.clip(RoundedCornerShape(10.dp)).background(Color(0xB3000000)).padding(10.dp)
    ) {
        Text("Stats", color = ExtrasOrange, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        Text(
            "${if (s.width > 0) "${s.width}×${s.height}" else "-"} · ${s.videoCodec.ifBlank { "-" }}",
            color = Color.White, fontSize = 12.sp
        )
        Text(
            "${if (s.inputBitrateKbps > 0) "${s.inputBitrateKbps} kbps" else "-"} · " +
                "${if (s.frameRate > 0f) "%.2f fps".format(s.frameRate) else "-"} · dropped ${s.droppedFrames}",
            color = Color.White, fontSize = 12.sp
        )
        Text("Audio ${s.audioCodec.ifBlank { "-" }} ${if (s.sampleRate > 0) "${s.sampleRate} Hz" else ""}",
            color = Color.White, fontSize = 12.sp)
    }
}

/** Seek-preview thumbnail for a local/content video at [timeMs]. */
@Composable
internal fun SeekPreviewThumb(context: Context, uri: String?, timeMs: Long, modifier: Modifier = Modifier) {
    var bmp by remember(uri) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(uri, timeMs / 2000) {
        if (uri.isNullOrBlank()) return@LaunchedEffect
        bmp = withContext(Dispatchers.IO) {
            runCatching {
                val r = MediaMetadataRetriever()
                try {
                    if (uri.startsWith("content://") || uri.startsWith("file://")) {
                        r.setDataSource(context, Uri.parse(uri))
                    } else r.setDataSource(uri)
                    r.getFrameAtTime(timeMs * 1000, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                } finally { runCatching { r.release() } }
            }.getOrNull()
        }
    }
    bmp?.let {
        Image(
            it.asImageBitmap(), contentDescription = null, contentScale = ContentScale.Crop,
            modifier = modifier.width(128.dp).height(72.dp).clip(RoundedCornerShape(8.dp))
                .border(1.dp, Color.White.copy(alpha = 0.4f), RoundedCornerShape(8.dp))
        )
    }
}

// ---- Watch party (LAN, no server) -------------------------------------------
// Host broadcasts "MUVI1|playing|posMs|title" by UDP every second; guests
// join with the host code (its LAN IP) and follow play/pause/seek.

internal fun lanIp(): String? = runCatching {
    NetworkInterface.getNetworkInterfaces().toList()
        .flatMap { it.inetAddresses.toList() }
        .firstOrNull { !it.isLoopbackAddress && it.hostAddress?.contains('.') == true }
        ?.hostAddress
}.getOrNull()

internal class WatchParty {
    @Volatile var hosting = false
    @Volatile var joinedHost: String? = null
    private var thread: Thread? = null
    fun stop() { hosting = false; joinedHost = null; thread?.interrupt(); thread = null }
    fun host(state: () -> String) {
        stop(); hosting = true
        thread = Thread {
            runCatching {
                DatagramSocket().use { sock ->
                    sock.broadcast = true
                    val addr = InetAddress.getByName("255.255.255.255")
                    while (hosting) {
                        val bytes = state().toByteArray()
                        sock.send(DatagramPacket(bytes, bytes.size, addr, 47821))
                        Thread.sleep(1000)
                    }
                }
            }
        }.apply { isDaemon = true; start() }
    }
    fun join(hostIp: String, onState: (Boolean, Long) -> Unit) {
        stop(); joinedHost = hostIp
        thread = Thread {
            runCatching {
                DatagramSocket(47821).use { sock ->
                    sock.soTimeout = 3000
                    val buf = ByteArray(1024)
                    while (joinedHost != null) {
                        val pkt = DatagramPacket(buf, buf.size)
                        runCatching { sock.receive(pkt) }.getOrNull() ?: continue
                        if (pkt.address.hostAddress != hostIp) continue
                        val parts = String(pkt.data, 0, pkt.length).split("|")
                        if (parts.size >= 3 && parts[0] == "MUVI1") {
                            onState(parts[1] == "1", parts[2].toLongOrNull() ?: -1L)
                        }
                    }
                }
            }
        }.apply { isDaemon = true; start() }
    }
}

/** SSDP discovery of DLNA renderers / TVs on the LAN. */
internal suspend fun discoverDlna(): List<String> = withContext(Dispatchers.IO) {
    val found = linkedSetOf<String>()
    runCatching {
        DatagramSocket().use { sock ->
            sock.soTimeout = 2500
            val msg = ("M-SEARCH * HTTP/1.1\r\nHOST: 239.255.255.250:1900\r\n" +
                "MAN: \"ssdp:discover\"\r\nMX: 2\r\n" +
                "ST: urn:schemas-upnp-org:device:MediaRenderer:1\r\n\r\n").toByteArray()
            val addr = InetAddress.getByName("239.255.255.250")
            sock.send(DatagramPacket(msg, msg.size, addr, 1900))
            val buf = ByteArray(2048)
            val end = System.currentTimeMillis() + 3000
            while (System.currentTimeMillis() < end) {
                val pkt = DatagramPacket(buf, buf.size)
                runCatching { sock.receive(pkt) }.getOrNull() ?: break
                val text = String(pkt.data, 0, pkt.length)
                val server = text.lineSequence()
                    .firstOrNull { it.startsWith("SERVER:", true) }
                    ?.substringAfter(':')?.trim()
                found += "${pkt.address.hostAddress}${if (server.isNullOrBlank()) "" else " · $server"}"
            }
        }
    }
    found.toList()
}
