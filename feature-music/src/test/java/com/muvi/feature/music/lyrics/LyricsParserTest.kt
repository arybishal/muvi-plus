package com.muvi.feature.music.lyrics

import org.junit.Assert.assertEquals
import org.junit.Test

class LyricsParserTest {
    @Test
    fun parsesAndSortsLrcTimestamps() {
        val raw = """
            [ti:Sample Song]
            [00:12.50]Second line
            [00:05.00][00:25.100]Chorus line
        """.trimIndent()

        val parsed = LyricsParser.parseLrc(raw)
        assertEquals(3, parsed.size)
        assertEquals(5_000L, parsed[0].timeMs)
        assertEquals("Chorus line", parsed[0].text)
        assertEquals(12_500L, parsed[1].timeMs)
        assertEquals("Second line", parsed[1].text)
        assertEquals(25_100L, parsed[2].timeMs)
        assertEquals("Chorus line", parsed[2].text)
    }

    @Test
    fun findsActiveLineForPlaybackPosition() {
        val lines = listOf(
            LyricLine(1_000L, "Line 1"),
            LyricLine(5_000L, "Line 2"),
            LyricLine(9_000L, "Line 3"),
        )
        assertEquals(-1, LyricsParser.activeLineIndex(lines, 500L))
        assertEquals(0, LyricsParser.activeLineIndex(lines, 1_000L))
        assertEquals(1, LyricsParser.activeLineIndex(lines, 7_500L))
        assertEquals(2, LyricsParser.activeLineIndex(lines, 15_000L))
    }
}
