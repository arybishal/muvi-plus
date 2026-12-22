package com.muvi.feature.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AspectMathTest {

    private fun assertCovers(videoW: Int, videoH: Int, screenW: Int, screenH: Int) {
        val factor = coverScaleFactor(videoW, videoH, screenW, screenH)
        val (fitW, fitH) = fitSize(videoW, videoH, screenW, screenH)
        val scaledW = fitW * factor
        val scaledH = fitH * factor
        // Covers both dimensions (no black bars)...
        assertTrue("width $scaledW < screen $screenW", scaledW >= screenW - 0.5f)
        assertTrue("height $scaledH < screen $screenH", scaledH >= screenH - 0.5f)
        // ...exactly touches at least one edge (no excess zoom)...
        assertTrue(
            "neither edge touches: ${scaledW}x$scaledH vs ${screenW}x$screenH",
            kotlin.math.abs(scaledW - screenW) < 1f ||
                kotlin.math.abs(scaledH - screenH) < 1f
        )
        // ...and keeps the video aspect ratio (no distortion).
        assertEquals(
            videoW.toFloat() / videoH.toFloat(),
            scaledW / scaledH,
            0.001f
        )
    }

    @Test
    fun `16-9 video covers portrait phone`() {
        // User's case: 1080p episode on a tall portrait screen.
        assertCovers(1920, 1080, 1080, 2400)
    }

    @Test
    fun `16-9 video covers landscape phone`() {
        assertCovers(1920, 1080, 2400, 1080)
    }

    @Test
    fun `portrait video covers landscape and portrait`() {
        assertCovers(1080, 1920, 2400, 1080)
        assertCovers(1080, 1920, 1080, 2400)
    }

    @Test
    fun `4-3 and square videos cover both orientations`() {
        assertCovers(1440, 1080, 1080, 2400)
        assertCovers(1440, 1080, 2400, 1080)
        assertCovers(1080, 1080, 1080, 2400)
        assertCovers(1080, 1080, 2400, 1080)
    }

    @Test
    fun `matching ratio needs no scaling`() {
        assertEquals(1f, coverScaleFactor(1920, 1080, 1920, 1080), 0.0001f)
        assertEquals(1f, coverScaleFactor(1080, 2400, 1080, 2400), 0.0001f)
    }

    @Test
    fun `unknown sizes fall back to 1`() {
        assertEquals(1f, coverScaleFactor(0, 0, 1080, 2400), 0.0001f)
        assertEquals(1f, coverScaleFactor(1920, 1080, 0, 0), 0.0001f)
    }

    @Test
    fun `display size applies SAR and rotation`() {
        assertEquals(1920 to 1080, displayVideoSize(1920, 1080))
        assertEquals(1080 to 1920, displayVideoSize(1920, 1080, orientation = 6))
        assertEquals(1440 to 1080, displayVideoSize(720, 1080, sarNum = 2, sarDen = 1))
        assertEquals(0 to 0, displayVideoSize(0, 1080))
    }
}
