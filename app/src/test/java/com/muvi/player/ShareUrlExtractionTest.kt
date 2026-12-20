package com.muvi.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ShareUrlExtractionTest {
    @Test fun plainUrl() {
        assertEquals(
            "https://www.youtube.com/watch?v=abc123",
            extractFirstUrl("https://www.youtube.com/watch?v=abc123")
        )
    }

    @Test fun captionFirstShare() {
        assertEquals(
            "https://vt.tiktok.com/ZS123/",
            extractFirstUrl("Watch this! https://vt.tiktok.com/ZS123/ so funny")
        )
    }

    @Test fun trailingPunctuationTrimmed() {
        assertEquals(
            "https://example.com/video",
            extractFirstUrl("see (https://example.com/video).")
        )
    }

    @Test fun noUrl() {
        assertNull(extractFirstUrl("just some text"))
    }
}
