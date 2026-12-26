package com.muvi.core.common

/**
 * Parsed, human-readable form of a raw file name.
 *
 * "Spring.Fever.S01E07.1080p.WEB-DL.x264.mkv" becomes
 * title "Spring Fever — S01E07", details "1080p • WEB-DL".
 * The original name is always kept for the Details sheet.
 */
data class CleanTitle(
    val title: String,
    val quality: String? = null,
    val source: String? = null,
    val year: String? = null,
    val episode: String? = null,
) {
    /** "1080p • WEB-DL • 2024" — only the parts that were found. */
    fun detailsLine(sizeLabel: String? = null): String =
        listOfNotNull(quality, source, year, sizeLabel).joinToString(" • ")

    /** Quality/source only (Compact rows). */
    fun qualitySourceLine(): String =
        listOfNotNull(quality, source).joinToString(" • ")
}

private val EXTENSIONS = setOf(
    "mkv", "mp4", "avi", "mov", "webm", "m4v", "3gp", "ts", "m2ts", "wmv", "flv", "mpg", "mpeg",
)

// S01E07 / S1E7 / s01e07e08 (first episode wins)
private val SEASON_EPISODE = Regex("""(?i)(?<![A-Za-z0-9])S(\d{1,2})E(\d{1,3})(?:E\d{1,3})?(?![0-9])""")
// 1x07
private val SEASON_X_EPISODE = Regex("""(?<![A-Za-z0-9])(\d{1,2})x(\d{2,3})(?![0-9])""")
// Standalone E07 / EP07 (anime style), only when no season form matched.
private val EPISODE_ONLY = Regex("""(?i)(?<![A-Za-z0-9])EP?(\d{1,4})(?![0-9])""")

private val QUALITY = Regex("""(?i)(?<![A-Za-z0-9])(2160p|1440p|1080p|720p|576p|480p|360p|4K|UHD|FHD|HD)(?![A-Za-z0-9])""")
private val SOURCE = Regex(
    """(?i)(?<![A-Za-z0-9])(WEB[-_. ]?DL|WEBRip|BluRay|BDRip|BRRip|HDRip|HDTV|DVDRip|CAMRip|HDTS|REMUX)(?![A-Za-z0-9])"""
)
private val YEAR = Regex("""(?<![0-9])(19\d{2}|20[0-3]\d)(?![0-9])""")

// Release-group / codec / audio noise stripped from the readable title.
private val NOISE = Regex(
    """(?i)(?<![A-Za-z0-9])(x264|x265|h\.?264|h\.?265|hevc|avc|av1|xvid|divx|10bit|8bit|hdr10\+?|hdr|dv|dolby|vision|atmos|aac|ac3|eac3|dts(?:-hd)?|mp3|opus|flac|truehd|5\.1|7\.1|2\.0|dual|multi|subbed|dubbed|esub|msub|proper|repack|internal|limited|uncut|extended|theatrical|directors?|cut|amzn|nf|dsnp|hmax|atvp|hulu|zee5|sonyliv|hotstar|jio|voot|mxplayer)(?![A-Za-z0-9])"""
)

private val GENERIC_FOLDERS = setOf(
    "download", "downloads", "movie", "movies", "video", "videos", "dcim",
    "camera", "screenrecorder", "screen recordings", "muvi", "telegram",
    "whatsapp", "media", "storage", "emulated", "0", "android",
)

/** "barbarians s2" -> "Barbarians S2"; generic folders give null. */
private fun folderShowName(folder: String?): String? {
    val raw = folder?.trim()?.substringAfterLast('/')?.trim().orEmpty()
    if (raw.isBlank() || raw.lowercase() in GENERIC_FOLDERS) return null
    val cleaned = cleanWords(raw)
    if (cleaned.isBlank() || cleaned.lowercase() in GENERIC_FOLDERS) return null
    return cleaned.split(" ").joinToString(" ") { w ->
        when {
            w.matches(Regex("""(?i)s\d{1,2}""")) -> w.uppercase()
            w.all { it.isLowerCase() || !it.isLetter() } ->
                w.replaceFirstChar { it.uppercase() }
            else -> w
        }
    }
}

fun parseCleanTitle(rawName: String, folder: String? = null): CleanTitle {
    val original = rawName.trim()
    if (original.isEmpty()) return CleanTitle(title = "Video")

    var name = original
    val ext = name.substringAfterLast('.', "").lowercase()
    if (ext in EXTENSIONS) name = name.dropLast(ext.length + 1)
    // Drop a trailing [group] / (group) release tag.
    name = name.replace(Regex("""[\[(][^\])]{1,30}[\])]\s*$"""), "").trim()

    val quality = QUALITY.find(name)?.value?.let { normalizeQuality(it) }
    val source = SOURCE.find(name)?.value?.let { normalizeSource(it) }
    val year = YEAR.findAll(name).lastOrNull()?.value

    // Episode marker: everything before it is the show name.
    var episode: String? = null
    var titlePart = name
    val se = SEASON_EPISODE.find(name)
    val sx = if (se == null) SEASON_X_EPISODE.find(name) else null
    val ep = if (se == null && sx == null) EPISODE_ONLY.find(name) else null
    when {
        se != null -> {
            episode = "S%02dE%02d".format(se.groupValues[1].toInt(), se.groupValues[2].toInt())
            titlePart = name.substring(0, se.range.first)
        }
        sx != null -> {
            episode = "S%02dE%02d".format(sx.groupValues[1].toInt(), sx.groupValues[2].toInt())
            titlePart = name.substring(0, sx.range.first)
        }
        ep != null -> {
            episode = "E%02d".format(ep.groupValues[1].toInt())
            titlePart = name.substring(0, ep.range.first)
        }
        else -> {
            // Movie style: title is everything before the year / quality /
            // source tag, whichever comes first.
            val cut = listOfNotNull(
                year?.let { YEAR.findAll(name).lastOrNull()?.range?.first },
                QUALITY.find(name)?.range?.first,
                SOURCE.find(name)?.range?.first,
            ).filter { it > 0 }.minOrNull()
            if (cut != null) titlePart = name.substring(0, cut)
        }
    }

    var cleaned = cleanWords(titlePart)
    // A release year inside the title part (Show 2024 S01E01) moves to
    // the details line instead of cluttering the title. Plain names and
    // screen recordings (no episode/quality/source) keep their date.
    if (year != null && (episode != null || quality != null || source != null)) {
        cleaned = cleaned.replace(Regex("""\b$year\b"""), " ")
            .replace(Regex("""\s+"""), " ").trim('-', ' ')
    }
    // Episode-only file ("e02.mkv") in a show folder ("barbarians s2"):
    // the folder is the show name -> "Barbarians S2 — E02".
    val showFromFolder = folderShowName(folder)
    val base = when {
        cleaned.isNotBlank() -> cleaned
        showFromFolder != null -> showFromFolder
        episode != null -> episode
        else -> cleanWords(name).ifBlank { original }
    }
    val title = when {
        episode != null && base != episode -> "$base — $episode"
        else -> base
    }
    return CleanTitle(
        title = title,
        quality = quality,
        source = source,
        // Year is already cut out of a movie title; show it in details.
        // For series it is usually the show year, also useful in details.
        year = year,
        episode = episode,
    )
}

private fun cleanWords(text: String): String {
    var t = text
    t = NOISE.replace(t, " ")
    t = QUALITY.replace(t, " ")
    t = SOURCE.replace(t, " ")
    // Dots/underscores/dashes between words become spaces; keep real
    // hyphens inside words readable by spacing them too (file names).
    t = t.replace(Regex("""[._]+"""), " ")
    t = t.replace(Regex("""\s*[-–—]\s*"""), " - ")
    t = t.replace(Regex("""[\[\](){}]"""), " ")
    t = t.replace(Regex("""\s+"""), " ").trim()
    t = t.trim('-', ' ', '·', '|')
    // Screen recordings: "Screenrecorder 2024 12 24 16 38 05" stays
    // readable as-is; just drop a leading all-caps shout.
    return t
}

private fun normalizeQuality(raw: String): String = when (raw.uppercase()) {
    "4K", "UHD", "2160P" -> "4K"
    "FHD", "1080P" -> "1080p"
    "HD", "720P" -> "720p"
    else -> raw.lowercase()
}

private fun normalizeSource(raw: String): String {
    val flat = raw.uppercase().replace(Regex("""[-_. ]"""), "")
    return when (flat) {
        "WEBDL" -> "WEB-DL"
        "WEBRIP" -> "WEBRip"
        "BLURAY" -> "BluRay"
        "BDRIP" -> "BDRip"
        "BRRIP" -> "BRRip"
        "HDRIP" -> "HDRip"
        "HDTV" -> "HDTV"
        "DVDRIP" -> "DVDRip"
        "CAMRIP" -> "CAMRip"
        "HDTS" -> "HDTS"
        "REMUX" -> "REMUX"
        else -> raw
    }
}
