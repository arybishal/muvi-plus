package com.muvi.feature.downloader.engine

import org.json.JSONArray
import org.json.JSONObject

/**
 * Photo posts on the phone (images and carousels from Instagram, Pinterest, X…): what the gallery
 * engine's `-j` listing becomes in the app, what a choice asks for and how it is worded.
 */
object PhotoPosts {
    /** The post as the app's media model: previews instead of formats. */
    fun media(post: GalleryRead.Post, url: String): MediaInfo = MediaInfo(
        url = url, webpageUrl = url, title = post.title, uploader = post.uploader, duration = null,
        thumbnail = post.previews.firstOrNull(), extractor = "gallery-dl:${post.category}",
        provider = Providers.name(url), isLive = false, video = emptyList(), audio = emptyList(),
        subtitles = emptyList(), chapters = 0, playlistUrl = null,
        gallery = GalleryPost(post.count, post.previews, post.items.map { GalleryItem(it.position, it.url, it.photo) }, post.truncated),
    )

    /** The positions a choice downloads: every one of the post unless some are left out. */
    fun chosen(count: Int, leftOut: Collection<Int>): List<Int> = (1..count).filter { it !in leftOut }

    /** The request for the [chosen] positions; all of them are asked for as "everything". */
    fun request(count: Int, chosen: List<Int>): FormatRequest.Gallery =
        FormatRequest.Gallery(count, chosen.takeIf { it.size < count } ?: null)

    /** The engine's `--range` for the request; null downloads everything. */
    fun range(request: FormatRequest.Gallery): String? {
        val items = request.items ?: return null
        if (items.isEmpty()) return null
        val sorted = items.filter { it in 1..request.count }.distinct().sorted()
        if (sorted.isEmpty()) return null
        if (sorted.size == request.count) return null
        return compress(sorted)
    }

    private fun compress(values: List<Int>): String {
        val parts = mutableListOf<String>()
        var start = values.first()
        var previous = start
        for (value in values.drop(1)) {
            if (value == previous + 1) { previous = value; continue }
            parts += if (start == previous) "$start" else if (previous == start + 1) "$start,$previous" else "$start-$previous"
            start = value
            previous = value
        }
        parts += if (start == previous) "$start" else if (previous == start + 1) "$start,$previous" else "$start-$previous"
        return parts.joinToString(",")
    }

    fun label(request: FormatRequest.Gallery): String {
        val chosen = request.items ?: chosen(request.count, emptyList())
        val files = chosen.size
        return if (files == 1) "1 photo" else "$files photos"
    }
}

/** The gallery engine's listing, read from its `-j` output. */
object GalleryRead {
    data class Item(val position: Int, val url: String, val photo: Boolean)

    data class Post(
        val title: String,
        val uploader: String?,
        val previews: List<String>,
        val items: List<Item>,
        val category: String,
        val truncated: Boolean,
    ) {
        val count: Int get() = items.size
    }

    private val photoExtensions = setOf("jpg", "jpeg", "png", "webp", "gif", "bmp", "heic", "avif", "tif", "tiff")

    private fun text(json: JSONObject, vararg keys: String): String? {
        for (key in keys) {
            if (!json.has(key) || json.isNull(key)) continue
            val value = json.optString(key, "").trim()
            if (value.isNotEmpty() && value != "null") return value
        }
        return null
    }

    /** Reads the listing; null when it holds no files. */
    fun read(listing: String, url: String, limit: Int = 200): Post? {
        val trimmed = listing.trim()
        if (!trimmed.startsWith("[")) return null
        val root = runCatching { JSONArray(trimmed) }.getOrNull() ?: return null
        val items = ArrayList<Item>()
        val previews = ArrayList<String>()
        var title: String? = null
        var uploader: String? = null
        var category = ""
        var position = 0

        for (index in 0 until root.length()) {
            val entry = root.optJSONObject(index)
                ?: root.optJSONArray(index)?.optJSONObject(1)
                ?: continue
            val file = text(entry, "url", "file_url")
            if (file == null) continue
            val extension = (text(entry, "extension") ?: file.substringAfterLast('.', "").substringBefore('?')).lowercase()
            val num = entry.optInt("num", 0).takeIf { it > 0 } ?: (position + 1)
            position = num
            if (items.none { it.url == file }) {
                items += Item(num, file, extension !in setOf("mp4", "webm", "mov", "m4v", "mkv"))
            }
            if (previews.size < 4) previews += file
            if (title == null) title = text(entry, "title", "caption", "description", "content")
            if (uploader == null) uploader = text(entry, "username", "user", "author", "user_name", "uploader", "channel")
            if (category.isEmpty()) category = text(entry, "category") ?: ""
        }
        if (items.isEmpty()) return null
        val cleaned = items.mapIndexed { index, item -> item.copy(position = index + 1) }
        val provider = Providers.name(url)
        return Post(
            title = Formats.cleanTitle(title ?: uploader?.let { "Post by $it" } ?: "$provider post"),
            uploader = uploader,
            previews = previews,
            items = cleaned,
            category = category,
            truncated = cleaned.size >= limit,
        )
    }
}
