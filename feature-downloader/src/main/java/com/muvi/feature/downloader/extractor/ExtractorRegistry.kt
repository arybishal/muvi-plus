package com.muvi.feature.downloader.extractor

import com.muvi.core.model.FeatureFlags

enum class AdapterCapability {
    DIRECT_HTTP,
    RESUME_RANGE,
    HLS_MANIFEST,
    DASH_MANIFEST,
}

sealed interface ExtractionResult {
    data class Supported(
        val adapterId: String,
        val title: String,
        val resolvedUrl: String,
        val formatLabel: String,
        val isAdaptiveStream: Boolean = false,
    ) : ExtractionResult

    data class Unsupported(val reason: String) : ExtractionResult
}

interface SourceAdapter {
    val id: String
    val priority: Int
    fun capabilities(): Set<AdapterCapability>
    fun canHandle(url: String): Boolean
    fun extract(url: String): ExtractionResult
}

/**
 * Handles HLS (.m3u8) and DASH (.mpd) manifest URLs when the experimental HLS/DASH flag is enabled.
 */
class HlsDashAdapter(private val enabled: () -> Boolean) : SourceAdapter {
    override val id: String = "hls_dash_spike"
    override val priority: Int = 10

    override fun capabilities(): Set<AdapterCapability> =
        setOf(AdapterCapability.HLS_MANIFEST, AdapterCapability.DASH_MANIFEST)

    override fun canHandle(url: String): Boolean {
        val path = url.trim().substringBefore('?').substringBefore('#').lowercase()
        return (url.startsWith("http://") || url.startsWith("https://")) &&
            (path.endsWith(".m3u8") || path.endsWith(".mpd"))
    }

    override fun extract(url: String): ExtractionResult {
        if (!enabled()) {
            return ExtractionResult.Unsupported("HLS/DASH manifest detected. Enable 'HLS / DASH streams' in Settings.")
        }
        val clean = url.trim()
        val path = clean.substringBefore('?').substringBefore('#').lowercase()
        val format = if (path.endsWith(".m3u8")) "HLS" else "DASH"
        val title = clean.substringBefore('?').substringAfterLast('/').ifBlank { "stream.$format" }
        return ExtractionResult.Supported(
            adapterId = id,
            title = title,
            resolvedUrl = clean,
            formatLabel = format,
            isAdaptiveStream = true,
        )
    }
}

/**
 * Default adapter for direct HTTP(S) media links with byte-range resume support.
 */
class DirectHttpAdapter : SourceAdapter {
    override val id: String = "direct_http"
    override val priority: Int = 100

    override fun capabilities(): Set<AdapterCapability> =
        setOf(AdapterCapability.DIRECT_HTTP, AdapterCapability.RESUME_RANGE)

    override fun canHandle(url: String): Boolean {
        val trimmed = url.trim()
        return trimmed.startsWith("http://") || trimmed.startsWith("https://")
    }

    override fun extract(url: String): ExtractionResult {
        val clean = url.trim()
        if (!canHandle(clean)) {
            return ExtractionResult.Unsupported("Only http:// and https:// URLs are supported.")
        }
        val title = clean.substringBefore('?').substringAfterLast('/').ifBlank { "download" }
        return ExtractionResult.Supported(
            adapterId = id,
            title = title,
            resolvedUrl = clean,
            formatLabel = "Direct HTTP",
            isAdaptiveStream = false,
        )
    }
}

class ExtractorRegistry(private val adapters: List<SourceAdapter>) {
    fun resolve(url: String): ExtractionResult {
        val clean = url.trim()
        val adapter = adapters.sortedBy { it.priority }.firstOrNull { it.canHandle(clean) }
            ?: return ExtractionResult.Unsupported("No compliant adapter available for this URL.")
        return adapter.extract(clean)
    }

    companion object {
        fun default(flagsProvider: () -> FeatureFlags): ExtractorRegistry = ExtractorRegistry(
            listOf(
                HlsDashAdapter { flagsProvider().enableHlsDash },
                DirectHttpAdapter(),
            )
        )
    }
}
