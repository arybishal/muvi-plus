package com.muvi.feature.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerLogicTest {

    @Test
    fun `elapsed time formatting`() {
        assertEquals("0:00", formatPlayerTime(0L))
        assertEquals("0:07", formatPlayerTime(7_400L))
        assertEquals("0:59", formatPlayerTime(59_999L))
        assertEquals("1:00", formatPlayerTime(60_000L))
        assertEquals("12:34", formatPlayerTime(754_000L))
        assertEquals("1:51:51", formatPlayerTime(6_711_000L))
        assertEquals("0:00", formatPlayerTime(-5_000L))
    }

    @Test
    fun `remaining time has minus prefix and clamps`() {
        // 2h movie, 8m09s in -> 1:51:51 left.
        assertEquals("-1:51:51", formatRemainingTime(489_000L, 7_200_000L))
        assertEquals("-0:30", formatRemainingTime(30_000L, 60_000L))
        assertEquals("-0:00", formatRemainingTime(60_000L, 60_000L))
        assertEquals("-0:00", formatRemainingTime(90_000L, 60_000L))
        assertEquals("-0:00", formatRemainingTime(10_000L, 0L))
        assertEquals("-0:00", formatRemainingTime(0L, -1L))
    }

    @Test
    fun `seek target clamping`() {
        assertEquals(0L, clampSeekTarget(-10_000L, 60_000L))
        assertEquals(60_000L, clampSeekTarget(90_000L, 60_000L))
        assertEquals(30_000L, clampSeekTarget(30_000L, 60_000L))
        assertEquals(90_000L, clampSeekTarget(90_000L, 0L))
        assertEquals(0L, clampSeekTarget(-1L, 0L))
    }

    @Test
    fun `double tap seek accumulates in same direction`() {
        val acc = SeekAccumulator(stepMs = 10_000L, windowMs = 900L)
        assertEquals(10_000L, acc.onDoubleTap(forward = true, nowMs = 0L))
        assertEquals(20_000L, acc.onDoubleTap(forward = true, nowMs = 500L))
        assertEquals(30_000L, acc.onDoubleTap(forward = true, nowMs = 1_200L))
    }

    @Test
    fun `double tap seek resets after window and on direction change`() {
        val acc = SeekAccumulator(stepMs = 10_000L, windowMs = 900L)
        assertEquals(-10_000L, acc.onDoubleTap(forward = false, nowMs = 0L))
        assertEquals(-20_000L, acc.onDoubleTap(forward = false, nowMs = 400L))
        // Opposite direction restarts instead of cancelling out.
        assertEquals(10_000L, acc.onDoubleTap(forward = true, nowMs = 600L))
        // Long pause restarts the count.
        assertEquals(10_000L, acc.onDoubleTap(forward = true, nowMs = 5_000L))
        acc.reset()
        assertEquals(10_000L, acc.onDoubleTap(forward = true, nowMs = 5_100L))
    }

    @Test
    fun `swipe seek is controlled not whole movie`() {
        val hour = 3_600_000L
        // Dead zone: tiny accidental movement seeks nothing.
        assertEquals(0L, swipeSeekDeltaMs(20f, 1000, hour))
        // Small swipe (~10% width) = a few seconds, not many minutes.
        val small = swipeSeekDeltaMs(100f, 1000, hour)
        assertTrue(small in 1_000L..10_000L)
        // Full-width swipe caps at ~90s even on a 1-hour video.
        assertEquals(90_000L, swipeSeekDeltaMs(1000f, 1000, hour))
        assertEquals(-90_000L, swipeSeekDeltaMs(-1000f, 1000, hour))
        // Short video: proportionally less (15% of 2 minutes = 18s).
        assertEquals(18_000L, swipeSeekDeltaMs(1000f, 1000, 120_000L))
    }

    @Test
    fun `double tap step follows settings seconds`() {
        val acc = SeekAccumulator(stepMs = 30_000L)
        assertEquals(30_000L, acc.onDoubleTap(forward = true, nowMs = 0L))
        assertEquals(60_000L, acc.onDoubleTap(forward = true, nowMs = 300L))
    }

    @Test
    fun `queue advance respects loop mode`() {
        assertEquals(1, nextQueueIndex(0, 3, QueueLoop.OFF))
        assertNull(nextQueueIndex(2, 3, QueueLoop.OFF))
        assertNull(nextQueueIndex(2, 3, QueueLoop.ONE))
        assertEquals(0, nextQueueIndex(2, 3, QueueLoop.ALL))
        assertNull(nextQueueIndex(0, 1, QueueLoop.ALL))
        assertNull(nextQueueIndex(0, 0, QueueLoop.ALL))
        assertNull(nextQueueIndex(5, 3, QueueLoop.ALL))

        assertEquals(1, previousQueueIndex(2, 3, QueueLoop.OFF))
        assertNull(previousQueueIndex(0, 3, QueueLoop.OFF))
        assertEquals(2, previousQueueIndex(0, 3, QueueLoop.ALL))
        assertNull(previousQueueIndex(0, 1, QueueLoop.ALL))
    }

    @Test
    fun `buffered segment grows from playhead with cache fill`() {
        assertEquals(0f, bufferedEndFraction(0L, 0L, 100f), 0.001f)
        // Local file, cache full: whole bar buffered.
        assertEquals(1f, bufferedEndFraction(30_000L, 60_000L, 100f), 0.001f)
        // Half-way played, empty cache: segment ends at the playhead.
        assertEquals(0.5f, bufferedEndFraction(30_000L, 60_000L, 0f), 0.001f)
        // Half-way played, half cache: three quarters buffered.
        assertEquals(0.75f, bufferedEndFraction(30_000L, 60_000L, 50f), 0.001f)
        assertEquals(1f, bufferedEndFraction(90_000L, 60_000L, 10f), 0.001f)
    }

    @Test
    fun `subtitle size words map to relative font size`() {
        assertEquals(20, subtitleSizeToRelFontSize("small"))
        assertEquals(16, subtitleSizeToRelFontSize("medium"))
        assertEquals(16, subtitleSizeToRelFontSize(""))
        assertEquals(12, subtitleSizeToRelFontSize("large"))
        assertEquals(9, subtitleSizeToRelFontSize("xlarge"))
        assertEquals(9, subtitleSizeToRelFontSize(" Extra Large "))
        assertEquals(14, subtitleSizeToRelFontSize("14"))
        assertEquals(16, subtitleSizeToRelFontSize("banana"))
        assertEquals("Small", subtitleSizeLabel("small"))
        assertEquals("Medium", subtitleSizeLabel("medium"))
        assertEquals("Extra large", subtitleSizeLabel("xlarge"))
    }

    @Test
    fun `external uri detection and titles`() {
        assertTrue(isExternalVideoUri("content://media/external/video/media/42"))
        assertTrue(isExternalVideoUri("file:///storage/emulated/0/Movies/a.mkv"))
        assertTrue(isExternalVideoUri("https://example.com/a.mp4"))
        assertFalse(isExternalVideoUri("9f2c1e"))
        assertFalse(isExternalVideoUri(""))

        assertEquals("My Movie", externalVideoTitle("content://x/My%20Movie.mkv"))
        assertEquals("clip", externalVideoTitle("file:///Movies/clip.mp4?token=1"))
        assertEquals("Video", externalVideoTitle("content://x/"))
        assertEquals("a+b", externalVideoTitle("file:///a%2Bb.mkv"))
    }

    @Test
    fun `delay labels`() {
        assertEquals("No delay", delayLabel(0L))
        assertEquals("+250ms", delayLabel(250L))
        assertEquals("-50ms", delayLabel(-50L))
        assertEquals("+500ms", delayLabel(500L))
        assertEquals("+1.50s", delayLabel(1_500L))
        assertEquals("-2.00s", delayLabel(-2_000L))
    }

    @Test
    fun `playback recovery stages advance then stop`() {
        assertEquals(1, nextPlaybackAttempt(0))
        assertEquals(2, nextPlaybackAttempt(1))
        assertEquals(null, nextPlaybackAttempt(2))
    }

    @Test
    fun `continue watching is most recently watched first, not newest file`() {
        fun v(id: String, added: Long, played: Long, pos: Long = 60_000L, dur: Long = 3_600_000L) =
            com.muvi.core.model.VideoItem(
                id = id, title = id, uri = "file:///$id", durationMs = dur,
                dateAdded = added, positionMs = pos, lastPlayedAt = played,
            )
        val oldFileWatchedLast = v("folder-movie", added = 100L, played = 9_000L)
        val newFileWatchedEarlier = v("front-movie", added = 5_000L, played = 1_000L)
        val finished = v("finished", added = 6_000L, played = 10_000L, pos = 3_599_000L)
        val barelyStarted = v("barely", added = 7_000L, played = 11_000L, pos = 2_000L)
        val ordered = continueWatchingOrder(
            listOf(newFileWatchedEarlier, finished, oldFileWatchedLast, barelyStarted, oldFileWatchedLast),
        )
        assertEquals(listOf("folder-movie", "front-movie"), ordered.map { it.id })
    }

    @Test
    fun `continue watching eligibility thresholds`() {
        assertFalse(isContinueWatching(3_000L, 3_600_000L))
        assertTrue(isContinueWatching(3_001L, 3_600_000L))
        assertFalse(isContinueWatching(3_595_000L, 3_600_000L)) // last 10s
        assertFalse(isContinueWatching(570_000L, 600_000L)) // 95%
        assertTrue(isContinueWatching(60_000L, 0L)) // unknown duration
    }

    @Test
    fun `front speed button cycles common speeds and wraps`() {
        assertEquals(1.25f, nextSpeed(1f))
        assertEquals(2f, nextSpeed(1.5f))
        assertEquals(0.5f, nextSpeed(2f)) // wraps
        assertEquals(1f, nextSpeed(0.9f)) // off-cycle -> next higher
        assertEquals(0.5f, nextSpeed(4f)) // sheet-only speed wraps to start
    }

    @Test
    fun `selection toggle count matches checked ids`() {
        var s = emptySet<String>()
        s = toggleSelectionSet(s, "a"); assertEquals(setOf("a"), s)
        s = toggleSelectionSet(s, "b"); assertEquals(2, s.size)
        s = toggleSelectionSet(s, "a"); assertEquals(setOf("b"), s)
    }

    @Test
    fun `shelves dedupe hero and each other`() {
        fun v(id: String) = com.muvi.core.model.VideoItem(
            id = id, title = id, uri = "file:///$id", durationMs = 1L, dateAdded = 1L,
        )
        val (cw, trend, recent) = dedupeShelves(
            heroId = "hero",
            continueWatching = listOf(v("hero"), v("c1")),
            trendingNow = listOf(v("hero"), v("c1"), v("t1")),
            recentlyAdded = listOf(v("t1"), v("r1")),
        )
        assertEquals(listOf("c1"), cw.map { it.id })
        assertEquals(listOf("t1"), trend.map { it.id })
        assertEquals(listOf("r1"), recent.map { it.id })
    }
    @Test
    fun `subtitle margin always safe from screen bottom`() {
        assertEquals(130, subtitleMarginPx(0.88f))
        assertTrue(subtitleMarginPx(0.97f) >= 64)
        assertTrue(subtitleMarginPx(1f) >= 64)
        assertTrue(subtitleMarginPx(0f) <= 864)
        // Dragging up must actually move embedded subtitles up.
        assertTrue(subtitleMarginPx(0.3f) > subtitleMarginPx(0.6f))
        assertTrue(subtitleMarginPx(0.6f) > subtitleMarginPx(0.88f))
    }
}
