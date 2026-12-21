package com.muvi.feature.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SubtitleCuesTest {

    @Test
    fun `parses srt cues and strips tags`() {
        val cues = SubtitleCues.parse(
            """
            1
            00:00:01,000 --> 00:00:03,500
            <i>Hello</i> world

            2
            00:01:02,250 --> 00:01:05,000
            Second line
            continues here
            """.trimIndent()
        )
        assertEquals(2, cues.size)
        assertEquals(1_000L, cues[0].startMs)
        assertEquals(3_500L, cues[0].endMs)
        assertEquals("Hello world", cues[0].text)
        assertEquals(62_250L, cues[1].startMs)
        assertEquals("Second line\ncontinues here", cues[1].text)
    }

    @Test
    fun `parses vtt cues`() {
        val cues = SubtitleCues.parse(
            """
            WEBVTT

            00:04.000 --> 00:06.000
            VTT line
            """.trimIndent()
        )
        assertEquals(1, cues.size)
        assertEquals(4_000L, cues[0].startMs)
        assertEquals("VTT line", cues[0].text)
    }

    @Test
    fun `cueAt respects start and end`() {
        val cues = listOf(
            SubtitleCue(1_000L, 2_000L, "a"),
            SubtitleCue(3_000L, 4_000L, "b")
        )
        assertNull(SubtitleCues.cueAt(cues, 500L))
        assertEquals("a", SubtitleCues.cueAt(cues, 1_500L)?.text)
        assertNull(SubtitleCues.cueAt(cues, 2_500L))
        assertEquals("b", SubtitleCues.cueAt(cues, 3_999L)?.text)
        assertNull(SubtitleCues.cueAt(cues, 4_000L))
    }
}
