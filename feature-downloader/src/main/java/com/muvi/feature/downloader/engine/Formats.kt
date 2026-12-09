package com.muvi.feature.downloader.engine

import org.json.JSONObject
import kotlin.math.roundToLong

/**
 * yt-dlp info JSON → typed [MediaInfo] with deduplicated, size-estimated options.
 * Ported from MUVI's format reader (phones decode vp9 well, DRM-protected formats are never offered).
 */
object Formats {
    private val youtubeId = Regex("^[\\w-]{11}$")

    private fun JSONObject.text(key: String): String? =
        if (!has(key) || isNull(key)) null else optString(key, "").takeIf { it.isNotBlank() && it != "none" && it != "null" }

    fun isCollection(info: JSONObject): Boolean =
        info.optString("_type") in setOf("playlist", "multi_video") && info.has("entries")

    fun thumbnail(info: JSONObject): String? {
        info.text("thumbnail")?.let { return it }
        info.optJSONArray("thumbnails")?.let { array ->
            for (index in array.length() - 1 downTo 0) {
                array.optJSONObject(index)?.text("url")?.let { return it }
            }
        }
        val url = info.text("webpage_url") ?: info.text("url")
        val host = url?.let { Providers.host(it) }
        if (info.text("ie_key") != "Youtube" && host != "youtube.com" && host != "youtu.be") return null
        val id = info.text("id")?.takeIf { youtubeId.matches(it) } ?: videoIdOf(url)
        return id?.let { "https://i.ytimg.com/vi/$it/mqdefault.jpg" }
    }

    fun videoIdOf(url: String?): String? {
        if (url == null) return null
        val host = Providers.host(url)
        val id = when (host) {
            "youtu.be" -> url.substringAfterLast('/').substringBefore('?')
            else -> url.substringAfter("v=", "").substringBefore('&').takeIf { it.isNotBlank() }
        }
        return id?.takeIf { youtubeId.matches(it) }
    }

    fun subtitles(info: JSONObject): List<SubtitleTrack> {
        val result = LinkedHashMap<String, SubtitleTrack>()
        info.optJSONObject("subtitles")?.keys()?.forEach { lang ->
            result[lang] = SubtitleTrack(lang, null, false)
        }
        info.optJSONObject("automatic_captions")?.keys()?.forEach { lang ->
            if (lang !in result) result[lang] = SubtitleTrack(lang, null, true)
        }
        return result.values.sortedBy { it.lang }.take(40)
    }

    private fun videoCodec(value: String?): String = when {
        value == null -> "other"
        value.startsWith("avc") || value.startsWith("h264") -> "h264"
        value.startsWith("hev") || value.startsWith("hvc") -> "hevc"
        value.startsWith("vp9") || value.startsWith("vp09") -> "vp9"
        value.startsWith("av01") || value.startsWith("av1") -> "av1"
        else -> "other"
    }

    private fun audioCodec(value: String?): String = when {
        value == null -> "other"
        value.startsWith("mp4a") || value.startsWith("aac") -> "aac"
        value.startsWith("opus") -> "opus"
        value.startsWith("mp3") -> "mp3"
        value.startsWith("vorbis") -> "vorbis"
        value.startsWith("flac") -> "flac"
        else -> "other"
    }

    private fun size(format: JSONObject, duration: Double?): Pair<Long?, Boolean> {
        format.optLong("filesize", 0L).takeIf { it > 0 }?.let { return it to false }
        format.optLong("filesize_approx", 0L).takeIf { it > 0 }?.let { return it to true }
        val tbr = format.optDouble("tbr", 0.0)
        if (tbr > 0 && duration != null && duration > 0) return ((tbr * 1000 / 8) * duration).roundToLong() to true
        return null to false
    }

    fun mediaInfo(url: String, info: JSONObject): MediaInfo {
        val duration = info.optDouble("duration", 0.0).takeIf { it.isFinite() && it > 0 }
        val extractor = info.text("extractor_key") ?: info.text("extractor")
        val audio = ArrayList<AudioOption>()
        val video = ArrayList<VideoOption>()
        val seenAudio = HashMap<String, Int>()
        val seenVideo = HashMap<String, Int>()

        val formats = info.optJSONArray("formats")
        if (formats != null) {
            for (index in 0 until formats.length()) {
                val format = formats.optJSONObject(index) ?: continue
                if (format.optBoolean("has_drm", false)) continue
                if (format.text("protocol")?.contains("mhtml") == true) continue
                val ext = (format.text("ext") ?: "").lowercase()
                if (ext !in setOf("mp4", "webm", "mkv", "m4a", "mp3", "opus", "ogg", "flac", "wav")) continue
                val vcodec = format.text("vcodec")
                val acodec = format.text("acodec")
                val (bytes, approx) = size(format, duration)
                val formatId = format.text("format_id") ?: continue
                val height = format.optInt("height", 0)
                if (vcodec != null && vcodec != "none" && height > 0) {
                    val fps = format.optDouble("fps", 0.0).takeIf { it > 0 }?.toInt()
                    val codec = videoCodec(vcodec)
                    val option = VideoOption(
                        id = formatId, height = height, width = format.optInt("width", 0).takeIf { it > 0 },
                        fps = fps, codec = codec, ext = ext, formatId = formatId,
                        hasAudio = acodec != null && acodec != "none", size = bytes, sizeApprox = approx,
                        tbr = format.optDouble("tbr", 0.0).takeIf { it > 0 },
                    )
                    val key = "$height-${fps ?: 0}-$codec-$ext"
                    val existing = seenVideo[key]
                    if (existing == null) { seenVideo[key] = video.size; video += option }
                    else if ((option.size ?: 0) > (video[existing].size ?: 0)) video[existing] = option
                } else if ((vcodec == null || vcodec == "none") && acodec != null && acodec != "none") {
                    val codec = audioCodec(acodec)
                    val abr = format.optDouble("abr", 0.0).takeIf { it > 0 }
                    val option = AudioOption(
                        id = formatId, formatId = formatId, codec = codec, ext = ext, abr = abr,
                        size = bytes, sizeApprox = approx, language = format.text("language")?.take(20),
                    )
                    val key = "$ext-${abr?.toInt() ?: 0}-$codec"
                    val existing = seenAudio[key]
                    if (existing == null) { seenAudio[key] = audio.size; audio += option }
                    else if ((option.size ?: 0) > (audio[existing].size ?: 0)) audio[existing] = option
                }
            }
        }

        val bestAudio = audio.maxByOrNull { it.size ?: 0 }?.size
        val videos = video.sortedWith(compareByDescending<VideoOption> { it.height }.thenByDescending { it.size ?: 0 })
            .map { if (!it.hasAudio && it.size != null && bestAudio != null) it.copy(size = it.size + bestAudio, sizeApprox = true) else it }
            .take(14)
        val audios = audio.sortedWith(compareByDescending<AudioOption> { it.abr ?: 0.0 }.thenByDescending { it.size ?: 0 }).take(8)

        return MediaInfo(
            url = url,
            webpageUrl = info.text("webpage_url") ?: url,
            title = cleanTitle(info.text("title") ?: info.text("fulltitle") ?: "Untitled"),
            uploader = info.text("uploader") ?: info.text("channel") ?: info.text("creator") ?: info.text("artist"),
            duration = duration,
            thumbnail = thumbnail(info),
            extractor = extractor,
            provider = Providers.name(url, extractor),
            isLive = info.optBoolean("is_live", false),
            video = videos,
            audio = audios,
            subtitles = subtitles(info),
            chapters = info.optJSONArray("chapters")?.length() ?: 0,
            playlistUrl = info.text("webpage_url_basename")?.takeIf { it.contains("watch") }?.let { info.text("webpage_url") },
        )
    }

    fun cleanTitle(raw: String): String =
        raw.replace(Regex("\\p{Cntrl}"), " ").replace(Regex("\\s+"), " ").trim().take(300).ifBlank { "Untitled" }
}
