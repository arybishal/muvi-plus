package com.muvi.feature.music.lyrics

import android.net.Uri
import com.muvi.core.model.MusicItem
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class LyricLine(
    val timeMs: Long,
    val text: String,
)

object LyricsParser {
    private val TIMESTAMP_REGEX = Regex("""\[(\d{1,2}):(\d{2})(?:\.(\d{1,3}))?]""")

    fun parseLrc(raw: String): List<LyricLine> {
        val result = mutableListOf<LyricLine>()
        raw.lineSequence().forEach { line ->
            val matches = TIMESTAMP_REGEX.findAll(line).toList()
            if (matches.isEmpty()) return@forEach
            val text = TIMESTAMP_REGEX.replace(line, "").trim()
            if (text.isEmpty()) return@forEach
            matches.forEach { m ->
                val min = m.groupValues[1].toLongOrNull() ?: 0L
                val sec = m.groupValues[2].toLongOrNull() ?: 0L
                val fracRaw = m.groupValues[3]
                val ms = when (fracRaw.length) {
                    0 -> 0L
                    1 -> (fracRaw.toLongOrNull() ?: 0L) * 100L
                    2 -> (fracRaw.toLongOrNull() ?: 0L) * 10L
                    else -> fracRaw.take(3).toLongOrNull() ?: 0L
                }
                result += LyricLine(timeMs = min * 60_000L + sec * 1_000L + ms, text = text)
            }
        }
        return result.sortedBy { it.timeMs }
    }

    fun activeLineIndex(lines: List<LyricLine>, positionMs: Long): Int {
        if (lines.isEmpty()) return -1
        var active = -1
        for (i in lines.indices) {
            if (lines[i].timeMs <= positionMs) active = i else break
        }
        return active
    }
}

object LyricsRepository {
    /** Reads and parses the sidecar .lrc off the UI thread. */
    suspend fun loadForTrack(item: MusicItem): List<LyricLine> = withContext(Dispatchers.IO) {
        val uri = runCatching { Uri.parse(item.uri) }.getOrNull() ?: return@withContext emptyList()
        val path = if (uri.scheme == "file") uri.path else null
        if (path.isNullOrBlank()) return@withContext emptyList()
        val audioFile = File(path)
        val lrcFile = File(audioFile.parentFile, "${audioFile.nameWithoutExtension}.lrc")
        if (!lrcFile.exists() || !lrcFile.canRead()) return@withContext emptyList()
        runCatching { LyricsParser.parseLrc(lrcFile.readText()) }.getOrDefault(emptyList())
    }
}
