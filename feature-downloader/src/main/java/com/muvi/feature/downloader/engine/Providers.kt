package com.muvi.feature.downloader.engine

import java.net.URI

/** URL knowledge: validation, provider names and platform output folders. */
object Providers {
    private val urlInText = Regex("""https?://[^\s<>"'`]+""", RegexOption.IGNORE_CASE)

    /**
     * First http(s) URL inside any shared/pasted text (caption-first shares, "check this: <url> !!"),
     * or null. Trailing sentence punctuation and unbalanced closing brackets are trimmed.
     * Coordinator note: MainActivity (onCreate + onNewIntent) should pass the raw shared text to
     * DownloadsScreen/engine as-is — validateUrl/extractUrl here do the extraction.
     */
    fun extractUrl(text: String?): String? {
        val match = urlInText.find(text.orEmpty()) ?: return null
        var url = match.value
        while (url.isNotEmpty() && url.last() in ".,;:!?") url = url.dropLast(1)
        while (url.endsWith(")") && url.count { it == ')' } > url.count { it == '(' }) url = url.dropLast(1)
        while (url.endsWith("]") && url.count { it == ']' } > url.count { it == '[' }) url = url.dropLast(1)
        while (url.endsWith("}") && url.count { it == '}' } > url.count { it == '{' }) url = url.dropLast(1)
        return url.takeIf { it.length in 8..4096 }
    }

    /** The normalised http(s) link extracted from [value]; throws [IllegalArgumentException] with the message the app shows. */
    fun validateUrl(value: String): String {
        val url = extractUrl(value)
        require(url != null && host(url).let { it.contains('.') || it == "localhost" }) {
            "Paste a complete HTTP or HTTPS link."
        }
        return url
    }

    /** Lower-case host without a leading "www." or "m."; empty when the text is not a URL. */
    fun host(url: String): String = runCatching {
        URI(url.trim()).host.orEmpty().lowercase().removePrefix("www.").removePrefix("m.")
    }.getOrDefault("")

    private val names = listOf(
        "youtube.com" to "YouTube", "youtu.be" to "YouTube", "music.youtube.com" to "YouTube Music",
        "tiktok.com" to "TikTok", "facebook.com" to "Facebook", "fb.watch" to "Facebook",
        "instagram.com" to "Instagram", "x.com" to "X", "twitter.com" to "X", "reddit.com" to "Reddit",
        "vimeo.com" to "Vimeo", "soundcloud.com" to "SoundCloud", "twitch.tv" to "Twitch",
        "pinterest.com" to "Pinterest", "tumblr.com" to "Tumblr", "dailymotion.com" to "Dailymotion",
        "bandcamp.com" to "Bandcamp", "bilibili.com" to "Bilibili", "imgur.com" to "Imgur",
        "spotify.com" to "Spotify", "deezer.com" to "Deezer", "music.apple.com" to "Apple Music",
    )

    /** Human provider name for a link, preferring the extractor the engine reported. */
    fun name(url: String, extractor: String? = null): String {
        val host = host(url)
        names.firstOrNull { (domain, _) -> host == domain || host.endsWith(".$domain") }?.let { return it.second }
        extractor?.takeIf { it.isNotBlank() }?.let { key ->
            names.firstOrNull { (domain, _) -> key.lowercase().contains(domain.substringBefore('.')) }?.let { return it.second }
            return prettyKey(key)
        }
        return prettyKey(host.substringBefore('.').ifBlank { "Link" })
    }

    private fun prettyKey(value: String): String =
        value.replace("_", " ").replace("-", " ").trim().split(' ').filter { it.isNotBlank() }
            .joinToString(" ") { word -> word.replaceFirstChar { it.uppercase() } }

    /** Platform output folder name. */
    fun folder(url: String): String = safeName(name(url))

    private val illegal = Regex("[\\\\/:*?\"<>|\\p{Cntrl}]")
    // Keep letters (any language), digits and a few punctuation marks only.
    // Titles like "FULL MOVIE ... \u2714 #viral #..." produced names with
    // checkmarks/hashtags that break URI/path handling in players and scanners.
    private val unsafeSymbols = Regex("[^\\p{L}\\p{N} ._()\\[\\]&',+\\-]")

    /** A file/folder name that is safe on every file system and in URIs. */
    fun safeName(value: String, max: Int = 80): String =
        value.replace(illegal, " ").replace(unsafeSymbols, " ")
            .replace(Regex("\\s+"), " ").trim().trim('.').take(max).trim().trim('.')
            .ifBlank { "download" }

    /** Hosts whose posts are mostly images: the gallery engine reads them first. */
    fun isGalleryHost(url: String): Boolean = host(url) in setOf(
        "instagram.com", "pinterest.com", "x.com", "twitter.com", "tumblr.com",
        "flickr.com", "imgur.com", "deviantart.com", "reddit.com",
    )

    fun isYouTubeHost(url: String): Boolean = host(url) in setOf("youtube.com", "youtu.be", "music.youtube.com")

    /**
     * Hosts that only ever carry video/audio: when media extraction fails there, a photo
     * (gallery-dl) check can never succeed — it only hangs the sheet on "Checking for
     * photos…" and buries the real error (bot-check, private, no formats). Those links
     * surface the media error directly, with Retry / Download anyway.
     */
    fun isVideoOnlyHost(url: String): Boolean = host(url) in setOf(
        "youtube.com", "youtu.be", "music.youtube.com", "tiktok.com", "vimeo.com",
        "twitch.tv", "dailymotion.com", "soundcloud.com", "spotify.com", "deezer.com",
        "music.apple.com", "bilibili.com", "facebook.com", "fb.watch", "bandcamp.com",
    )

    /** Counts well-formed Netscape cookie lines (7 tab-separated fields, numeric expiry). */
    fun countValidCookies(text: String): Int =
        text.lineSequence().count { raw ->
            val line = raw.trim()
            if (line.isEmpty()) return@count false
            val body = line.removePrefix("#HttpOnly_")
            if (body.startsWith("#")) return@count false
            val fields = body.split("\t")
            fields.size >= 7 && fields[0].contains('.') && fields[4].toLongOrNull() != null &&
                fields[5].isNotBlank()
        }

    /** Links that are always collections; the engine still trusts the extractor's own _type for everything else. */
    fun isCollectionUrl(url: String): Boolean {
        val host = host(url)
        return url.contains("/playlist") || url.contains("list=") || url.contains("/sets/") ||
            (isYouTubeHost(url) && (url.contains("/@") || url.contains("/channel/") || url.contains("/c/"))) ||
            (host == "soundcloud.com" && url.contains("/sets/"))
    }
}
