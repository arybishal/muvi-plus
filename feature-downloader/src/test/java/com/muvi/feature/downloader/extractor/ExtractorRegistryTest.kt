package com.muvi.feature.downloader.extractor

import com.muvi.core.model.FeatureFlags
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExtractorRegistryTest {
    @Test
    fun directHttpResolvesToSupported() {
        val registry = ExtractorRegistry.default { FeatureFlags(enableExperimentalExtractor = true) }
        val result = registry.resolve("https://example.com/media/sample.mp4?token=1")
        assertTrue(result is ExtractionResult.Supported)
        val supported = result as ExtractionResult.Supported
        assertEquals("direct_http", supported.adapterId)
        assertEquals("sample.mp4", supported.title)
        assertFalse(supported.isAdaptiveStream)
    }

    @Test
    fun hlsBlockedWhenFlagDisabled() {
        val registry = ExtractorRegistry.default { FeatureFlags(enableExperimentalExtractor = true, enableHlsDash = false) }
        val result = registry.resolve("https://example.com/live/master.m3u8")
        assertTrue(result is ExtractionResult.Unsupported)
    }

    @Test
    fun hlsAndDashDetectedWhenFlagEnabled() {
        val registry = ExtractorRegistry.default { FeatureFlags(enableExperimentalExtractor = true, enableHlsDash = true) }
        val hls = registry.resolve("https://example.com/live/master.m3u8?q=hd") as ExtractionResult.Supported
        assertEquals("hls_dash_spike", hls.adapterId)
        assertEquals("HLS", hls.formatLabel)
        assertTrue(hls.isAdaptiveStream)

        val dash = registry.resolve("https://example.com/vod/manifest.mpd") as ExtractionResult.Supported
        assertEquals("DASH", dash.formatLabel)
        assertTrue(dash.isAdaptiveStream)
    }

    @Test
    fun nonHttpSchemeReturnsUnsupported() {
        val registry = ExtractorRegistry.default { FeatureFlags(enableExperimentalExtractor = true) }
        val result = registry.resolve("ftp://example.com/file.mp4")
        assertTrue(result is ExtractionResult.Unsupported)
    }
}
