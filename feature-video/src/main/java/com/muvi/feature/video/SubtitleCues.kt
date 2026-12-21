package com.muvi.feature.video

/** One parsed subtitle cue for the draggable Compose overlay. */
internal data class SubtitleCue(val startMs: Long, val endMs: Long, val text: String)

/**
 * Minimal SRT / WebVTT parser. libVLC renders subtitles inside the video
 * surface, where they cannot be dragged or restyled live; parsing text
 * subtitle files ourselves lets the player show them in a Compose overlay
 * that the user can drag anywhere and customize instantly. Embedded tracks
 * and ASS/SSA files still render through libVLC (see PlayerController).
 */
internal object SubtitleCues {

    private val timing = Regex(
        """(\d{1,2}):(\d{2}):(\d{2})[,.](\d{1,3})\s*-->\s*(\d{1,2}):(\d{2}):(\d{2})[,.](\d{1,3})"""
    )
    private val timingShort = Regex(
        """(\d{1,2}):(\d{2})[,.](\d{1,3})\s*-->\s*(\d{1,2}):(\d{2})[,.](\d{1,3})"""
    )
    private val tags = Regex("""<[^>]+>|\{\\[^}]*\}""")

    fun parse(content: String): List<SubtitleCue> {
        val cues = mutableListOf<SubtitleCue>()
        val lines = content.replace("\r\n", "\n").replace('\r', '\n').lines()
        var i = 0
        while (i < lines.size) {
            val line = lines[i].trim()
            val match = timing.find(line)
            val short = if (match == null) timingShort.find(line) else null
            if (match == null && short == null) {
                i++
                continue
            }
            val start: Long
            val end: Long
            if (match != null) {
                val g = match.groupValues
                start = toMs(g[1], g[2], g[3], g[4])
                end = toMs(g[5], g[6], g[7], g[8])
            } else {
                val g = short!!.groupValues
                start = toMs("0", g[1], g[2], g[3])
                end = toMs("0", g[4], g[5], g[6])
            }
            i++
            val text = StringBuilder()
            while (i < lines.size && lines[i].isNotBlank()) {
                if (text.isNotEmpty()) text.append('\n')
                text.append(lines[i].trim())
                i++
            }
            val cleaned = text.toString().replace(tags, "").trim()
            if (cleaned.isNotEmpty() && end > start) {
                cues += SubtitleCue(start, end, cleaned)
            }
        }
        return cues.sortedBy { it.startMs }
    }

    /** Cue visible at [positionMs] (subtitle delay already applied by caller). */
    fun cueAt(cues: List<SubtitleCue>, positionMs: Long): SubtitleCue? {
        if (cues.isEmpty()) return null
        var lo = 0
        var hi = cues.size - 1
        var candidate: SubtitleCue? = null
        while (lo <= hi) {
            val mid = (lo + hi) / 2
            if (cues[mid].startMs <= positionMs) {
                candidate = cues[mid]
                lo = mid + 1
            } else {
                hi = mid - 1
            }
        }
        return candidate?.takeIf { positionMs < it.endMs }
    }

    private fun toMs(h: String, m: String, s: String, ms: String): Long =
        h.toLong() * 3_600_000L + m.toLong() * 60_000L + s.toLong() * 1_000L +
            ms.padEnd(3, '0').take(3).toLong()
}
