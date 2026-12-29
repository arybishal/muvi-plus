package com.muvi.feature.video

import com.muvi.core.model.VideoItem
import java.net.URLDecoder
import kotlin.math.abs

/**
 * Pure, Android-free player logic so it can be unit tested on the JVM:
 * time labels, double-tap seek accumulation, queue advance, buffered
 * segment maths and subtitle-size mapping.
 */

/** Elapsed/total label: "0:07", "12:34", "1:51:51". Negative input clamps to zero. */
internal fun formatPlayerTime(ms: Long): String {
    val totalSeconds = (ms / 1000L).coerceAtLeast(0L)
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        "%d:%02d:%02d".format(hours, minutes, seconds)
    } else {
        "%d:%02d".format(minutes, seconds)
    }
}

/**
 * Remaining-time label with a leading minus, e.g. "-1:51:51".
 * Unknown duration (<= 0) or a position past the end shows "-0:00".
 */
internal fun formatRemainingTime(positionMs: Long, durationMs: Long): String {
    if (durationMs <= 0L) return "-0:00"
    val remaining = (durationMs - positionMs).coerceAtLeast(0L)
    return "-" + formatPlayerTime(remaining)
}

/** Clamp a seek target into [0, duration]; unknown duration only clamps at zero. */
internal fun clampSeekTarget(targetMs: Long, durationMs: Long): Long =
    if (durationMs > 0L) targetMs.coerceIn(0L, durationMs) else targetMs.coerceAtLeast(0L)

/**
 * Accumulates repeated double-tap seeks in the same direction, the way
 * desktop-grade players do: taps inside [windowMs] of the previous one add
 * up (10s, 20s, 30s...), a tap in the opposite direction or after the window
 * restarts the count. Time is injected so the logic is deterministic in tests.
 */
internal class SeekAccumulator(
    private val stepMs: Long,
    private val windowMs: Long = 900L
) {
    private var lastTapAtMs: Long = Long.MIN_VALUE
    private var accumulatedMs: Long = 0L

    /** Register one double-tap; returns the signed total to show in the HUD. */
    fun onDoubleTap(forward: Boolean, nowMs: Long): Long {
        val step = if (forward) stepMs else -stepMs
        val sameDirection = accumulatedMs != 0L && (accumulatedMs > 0L) == forward
        val withinWindow = lastTapAtMs != Long.MIN_VALUE && nowMs - lastTapAtMs in 0..windowMs
        accumulatedMs = if (sameDirection && withinWindow) accumulatedMs + step else step
        lastTapAtMs = nowMs
        return accumulatedMs
    }

    fun reset() {
        lastTapAtMs = Long.MIN_VALUE
        accumulatedMs = 0L
    }
}

/**
 * Horizontal swipe-seek mapping. The old mapping was
 * dragFraction * duration, so a full-width swipe jumped the whole movie
 * (a small drag on a 1-hour file jumped many minutes). Now a full-width
 * swipe seeks at most ~90s on long videos, proportionally less on short
 * ones (15% of duration), with a dead zone so tiny accidental movement
 * seeks nothing. Preview only; the seek applies on release.
 */
internal fun swipeSeekDeltaMs(dragPx: Float, widthPx: Int, durationMs: Long): Long {
    if (widthPx <= 0 || durationMs <= 0L) return 0L
    val fraction = dragPx / widthPx.toFloat()
    val deadZone = 0.03f
    val magnitude = abs(fraction)
    if (magnitude <= deadZone) return 0L
    val effective = ((magnitude - deadZone) / (1f - deadZone)).coerceIn(0f, 1f)
    val maxSeekMs = minOf(90_000L, (durationMs * 15L / 100L).coerceAtLeast(1_000L))
    val delta = (effective * maxSeekMs).toLong()
    return if (fraction < 0f) -delta else delta
}

internal enum class QueueLoop { OFF, ONE, ALL }

/**
 * Index to play when the current item ends (or Next is pressed at the end).
 * Returns null when playback should stop. Loop ONE is handled by the caller
 * (restart same item) and also returns null here.
 */
internal fun nextQueueIndex(currentIndex: Int, queueSize: Int, loop: QueueLoop): Int? {
    if (queueSize <= 0 || currentIndex !in 0 until queueSize) return null
    if (currentIndex + 1 < queueSize) return currentIndex + 1
    return if (loop == QueueLoop.ALL && queueSize > 1) 0 else null
}

/** Previous index, or null at the start (loop ALL wraps to the last item). */
internal fun previousQueueIndex(currentIndex: Int, queueSize: Int, loop: QueueLoop): Int? {
    if (queueSize <= 0 || currentIndex !in 0 until queueSize) return null
    if (currentIndex > 0) return currentIndex - 1
    return if (loop == QueueLoop.ALL && queueSize > 1) queueSize - 1 else null
}

/**
 * End of the lighter "buffered" segment on the seek bar, as a 0..1 fraction.
 * libVLC reports cache fill (0..100%), not a buffered-ahead timestamp, so the
 * segment grows from the playhead towards the end as the cache fills; a full
 * cache (the normal case for local files) shows the whole bar buffered.
 */
internal fun bufferedEndFraction(positionMs: Long, durationMs: Long, bufferingPercent: Float): Float {
    if (durationMs <= 0L) return 0f
    val played = (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    val fill = (bufferingPercent / 100f).coerceIn(0f, 1f)
    return (played + (1f - played) * fill).coerceIn(0f, 1f)
}

/**
 * Map the settings subtitle-size word to libVLC's freetype relative font
 * size, where a SMALLER number renders LARGER text (default 16).
 * Accepts small/medium/large/xlarge (and a raw number as a fallback).
 */
internal fun subtitleSizeToRelFontSize(size: String): Int = when (size.trim().lowercase()) {
    "small", "s" -> 20
    "medium", "normal", "default", "m", "" -> 16
    "large", "l" -> 12
    "xlarge", "extra_large", "extra large", "xl" -> 9
    else -> size.trim().toIntOrNull()?.coerceIn(6, 40) ?: 16
}

/** Human label for a subtitle-size word, for the overflow menu. */
internal fun subtitleSizeLabel(size: String): String = when (size.trim().lowercase()) {
    "small", "s" -> "Small"
    "large", "l" -> "Large"
    "xlarge", "extra_large", "extra large", "xl" -> "Extra large"
    else -> "Medium"
}

/** True when a player route id is actually an external URI, not a database id. */
internal fun isExternalVideoUri(id: String): Boolean =
    id.startsWith("content://") || id.startsWith("file://") ||
        id.startsWith("http://") || id.startsWith("https://")

/**
 * Display title for an external URI: decoded last path segment without its
 * extension, e.g. "content://.../My%20Movie.mkv" -> "My Movie".
 */
internal fun externalVideoTitle(uriString: String): String {
    val withoutQuery = uriString.substringBefore('?').substringBefore('#')
    if (withoutQuery.endsWith('/')) return "Video"
    val lastSegment = withoutQuery.trimEnd('/').substringAfterLast('/')
    val decoded = runCatching { URLDecoder.decode(lastSegment, "UTF-8") }
        .getOrDefault(lastSegment)
    val title = decoded.substringBeforeLast('.', decoded).trim()
    return title.ifBlank { "Video" }
}

/**
 * Playback recovery stages when the engine reports an error:
 * 0 = normal (real path / fd, hardware decode), 1 = software decode,
 * 2 = copy to app cache and play the real seekable file with software decode.
 * Downloaded/merged MP4s can fail at 0/1 (moov at end over a non-seekable
 * descriptor, special-char names); stage 2 removes both variables.
 */
internal fun nextPlaybackAttempt(current: Int): Int? = if (current < 2) current + 1 else null

/** Signed delay label such as "+0.50s", "-250ms" or "No delay". */
internal fun delayLabel(delayMs: Long): String = when {
    delayMs == 0L -> "No delay"
    abs(delayMs) >= 1000L -> "%s%.2fs".format(if (delayMs > 0) "+" else "-", abs(delayMs) / 1000f)
    else -> "%s%dms".format(if (delayMs > 0) "+" else "-", abs(delayMs))
}

/**
 * Continue Watching eligibility: watched more than a few seconds and not
 * finished (last 10s or past 95% counts as finished and drops out).
 */
internal fun isContinueWatching(positionMs: Long, durationMs: Long, durationSeenMs: Long = 0L): Boolean {
    if (positionMs <= 3_000L) return false
    val dur = durationMs.takeIf { it > 0L } ?: durationSeenMs
    if (dur <= 0L) return true
    return positionMs < dur - 10_000L && positionMs < dur * 95L / 100L
}

/**
 * Continue Watching order: most recently watched first, whichever screen
 * playback started from. Ties/legacy rows fall back to date added.
 * Deduped per video, capped.
 */
internal fun continueWatchingOrder(items: List<VideoItem>, cap: Int = 20): List<VideoItem> =
    items.filter { isContinueWatching(it.positionMs, it.durationMs, it.durationSeenMs) }
        .sortedWith(compareByDescending<VideoItem> { it.lastPlayedAt }.thenByDescending { it.dateAdded })
        .distinctBy { it.id }
        .take(cap)

/** Front speed-button cycle: common speeds only; full list stays in the sheet (long-press). */
internal val SpeedCyclePresets = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f)

/** Next speed in the front-button cycle; off-cycle speeds jump to the next higher preset. */
internal fun nextSpeed(current: Float): Float =
    SpeedCyclePresets.firstOrNull { it > current + 0.001f } ?: SpeedCyclePresets.first()

/** Toggle one id in a selection set; count always equals visible checks. */
internal fun toggleSelectionSet(selected: Set<String>, id: String): Set<String> =
    if (id in selected) selected - id else selected + id

/**
 * Dedupe cinema shelves: hero never repeats in Continue, and no video
 * appears in two shelves (Continue > Trending > Recently added).
 */
internal fun dedupeShelves(
    heroId: String?,
    continueWatching: List<VideoItem>,
    trendingNow: List<VideoItem>,
    recentlyAdded: List<VideoItem>,
): Triple<List<VideoItem>, List<VideoItem>, List<VideoItem>> {
    val seen = mutableSetOf<String>()
    heroId?.let { seen += it }
    fun take(list: List<VideoItem>): List<VideoItem> =
        list.filter { seen.add(it.id) }
    return Triple(take(continueWatching), take(trendingNow), take(recentlyAdded))
}

/**
 * libVLC --sub-margin (px from bottom, 1080p reference) for a subtitle
 * centre at [posYFraction] of screen height. Always a safe margin so
 * fullscreen/Fill cropping never pushes subtitles below the screen.
 */
internal fun subtitleMarginPx(posYFraction: Float): Int =
    ((1f - posYFraction.coerceIn(0.08f, 0.92f)) * 1080f).toInt().coerceIn(64, 540)
