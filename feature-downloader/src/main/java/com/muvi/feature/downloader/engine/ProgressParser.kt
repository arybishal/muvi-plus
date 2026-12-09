package com.muvi.feature.downloader.engine

import kotlin.math.roundToLong

/**
 * Engine / aria2c output lines → aggregated transfer progress and human processing phases.
 * Reads MUVI's progress template (`[muvi] status|downloaded|total|estimate|speed|eta|format`)
 * and the post-processing lines yt-dlp prints while merging, converting and embedding.
 */
class ProgressParser(private val expectedSize: Long? = null) {
    data class Snapshot(
        val percent: Float,
        val speed: Long?,
        val eta: Long?,
        val downloadedBytes: Long?,
        val totalBytes: Long?,
        val phase: String?,
        val processing: Boolean,
    )

    private var percent = 0f
    private var speed: Long? = null
    private var eta: Long? = null
    private var downloaded: Long? = null
    private var total: Long? = null
    private var phase: String? = null
    private var processing = false

    val sawTransfer: Boolean get() = downloaded != null

    val snapshot: Snapshot
        get() = Snapshot(minOf(percent, 99f), speed, eta, downloaded, total, phase, processing)

    private val phasePatterns = listOf(
        "[Merger]" to "Merging",
        "[ExtractAudio]" to "Converting audio",
        "[EmbedThumbnail]" to "Embedding cover art",
        "[Metadata]" to "Adding metadata",
        "[EmbedSubtitle]" to "Embedding subtitles",
        "[SponsorBlock]" to "Checking SponsorBlock",
        "[ModifyChapters]" to "Removing sponsor segments",
        "[FixupM3u8]" to "Fixing container",
        "[FixupM4a]" to "Fixing audio container",
        "[VideoConvertor]" to "Converting video",
        "[VideoRemuxer]" to "Remuxing",
    )

    /** Returns true when the line changed the visible state. */
    fun accept(raw: String): Boolean {
        val line = raw.trim()
        if (line.isEmpty()) return false
        val index = line.indexOf(ArgsPolicy.PROGRESS_PREFIX)
        if (index >= 0) {
            val payload = line.substring(index + ArgsPolicy.PROGRESS_PREFIX.length).trim()
            val parts = payload.split('|')
            if (parts.size >= 6) {
                val status = parts[0]
                val gotBytes = parts[1].toLongOrNull()?.takeIf { it >= 0 }
                val totalBytes = parts[2].toLongOrNull()?.takeIf { it > 0 }
                val estimate = parts[3].toLongOrNull()?.takeIf { it > 0 }
                val currentSpeed = parts[4].toDoubleOrNull()?.takeIf { it > 0 }?.roundToLong()
                val currentEta = parts[5].toDoubleOrNull()?.takeIf { it > 0 }?.roundToLong()
                val denominator = totalBytes ?: estimate ?: expectedSize
                gotBytes?.let { downloaded = it }
                denominator?.let { total = it }
                speed = currentSpeed
                eta = currentEta
                processing = status == "finished"
                if (status == "finished") {
                    percent = 99f
                } else if (denominator != null && denominator > 0 && gotBytes != null) {
                    percent = ((gotBytes.toDouble() / denominator) * 100).toFloat().coerceIn(0f, 99f)
                }
                if (status == "finished") speed = null
                return true
            }
        }
        val phaseHit = phasePatterns.firstOrNull { line.startsWith(it.first) || line.contains(it.first) }
        if (phaseHit != null) {
            processing = true
            phase = phaseHit.second
            return true
        }
        if (line.startsWith("[download]") && line.contains("Destination:")) {
            phase = "Starting"
            return true
        }
        return false
    }

    fun phaseOnly(text: String) {
        phase = text
    }
}
