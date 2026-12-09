package com.muvi.feature.downloader.engine

/** Raw engine output → one clear sentence with the next step; tool names never reach the UI. */
object ErrorMessages {
    const val RATE_LIMIT_MESSAGE = "The site is limiting downloads right now. Wait a few minutes, then try again."
    const val BOT_MESSAGE = "The site wants a sign-in check. Wait a little, or add cookies in Downloads settings, then retry."

    private val rateLimit = Regex(
        "http error 429|too many requests|rate.?limit|sign in to confirm you.?re not a bot|confirm your age|try again later",
        RegexOption.IGNORE_CASE,
    )
    private val permanent = Regex(
        "private video|members.only|this video is unavailable|video unavailable|has been removed|does not exist|" +
            "unsupported url|no video formats found|not available in your country|geo.?restrict|drm|" +
            "no space left|requested format is not available|is not a valid url",
        RegexOption.IGNORE_CASE,
    )
    private val signIn = Regex("sign in|login required|log in|account|age.?restrict|cookies", RegexOption.IGNORE_CASE)

    /** Maps the failure to an actionable message. */
    fun friendly(raw: String?, exhausted: Boolean = false): String {
        val text = raw.orEmpty()
        return when {
            text.isBlank() -> "The download failed. Try again."
            rateLimit.containsMatchIn(text) -> if (exhausted) RATE_LIMIT_MESSAGE else RATE_LIMIT_MESSAGE
            Regex("private video|members.only", RegexOption.IGNORE_CASE).containsMatchIn(text) -> "This video is private or members-only."
            Regex("no space left|enospc|not enough space", RegexOption.IGNORE_CASE).containsMatchIn(text) -> "There isn't enough free space to save this download."
            Regex("not available in your country|geo.?restrict", RegexOption.IGNORE_CASE).containsMatchIn(text) -> "This video isn't available in your region."
            Regex("unsupported url", RegexOption.IGNORE_CASE).containsMatchIn(text) -> "This site isn't supported."
            Regex("has been removed|does not exist|video unavailable|this video is unavailable", RegexOption.IGNORE_CASE).containsMatchIn(text) -> "This video is no longer available."
            Regex("timed out|timeout", RegexOption.IGNORE_CASE).containsMatchIn(text) -> "The download timed out. Try again."
            signIn.containsMatchIn(text) && Regex("error", RegexOption.IGNORE_CASE).containsMatchIn(text) -> "This site needs a sign-in to download it."
            else -> scrub(text).take(300).ifBlank { "The download failed. Try again." }
        }
    }

    /** Removes engine/tool names and "ERROR:" / "[extractor]" prefixes from any raw text. */
    fun scrub(raw: String?): String {
        var text = raw.orEmpty()
        text = Regex("^(ERROR:\\s*)+", RegexOption.MULTILINE).replace(text, "")
        text = Regex("""(?m)^\[[\w.:-]+]\s*""").replace(text, "")
        text = text.replace(Regex("""(?:/[\w.\-]+)+/(?:yt-dlp|ffmpeg|aria2c|python[\d.]*)"""), "the engine")
        return text.replace(Regex("\\s+"), " ").trim()
    }

    /** Rate limits and bot checks must never be hammered by quick in-place retries. */
    fun throttled(raw: String?): Boolean = rateLimit.containsMatchIn(raw.orEmpty())

    fun transient(raw: String?): Boolean =
        !throttled(raw) && Regex(
            "needs to be reloaded|http error 5[0-9][0-9]|temporarily unavailable|service unavailable|try again",
            RegexOption.IGNORE_CASE,
        ).containsMatchIn(raw.orEmpty())

    fun retryable(raw: String?): Boolean = !permanent.containsMatchIn(raw.orEmpty()) && !throttled(raw)

    /** Full failure text for the "Error details" sheet, bounded in size. */
    fun detail(raw: String?, limit: Int = 4000): String {
        val lines = raw.orEmpty().lineSequence().filter { it.isNotBlank() }.toList().takeLast(40)
        return lines.joinToString("\n") { scrub(it) }.take(limit)
    }

    /** The first meaningful failure line of a run, for logs and classification. */
    fun firstError(raw: String?): String? =
        raw.orEmpty().lineSequence().firstOrNull { it.contains("ERROR", true) }?.let(::scrub)
}

/**
 * Automatic retries: which failures deserve another attempt and how long to wait.
 * Four tries in total; YouTube throttling waits much longer so a burst of retries doesn't prolong a block.
 */
object RetryPolicy {
    const val MAX = 3

    private val backoffMs = longArrayOf(3_000, 12_000, 45_000)
    private val rateLimitMs = longArrayOf(60_000, 5 * 60_000, 15 * 60_000)

    fun backoffMs(retry: Int): Long = backoffMs[(retry - 1).coerceIn(0, backoffMs.lastIndex)]

    fun rateLimitBackoffMs(retry: Int): Long = rateLimitMs[(retry - 1).coerceIn(0, rateLimitMs.lastIndex)]

    enum class Kind { RETRYABLE, PERMANENT, RATE_LIMITED }

    data class Decision(val retry: Int, val delayMs: Long, val rateLimited: Boolean)

    /** Decides what to do after a failed attempt; null when the failure is permanent or the budget is spent. */
    fun next(retriesUsed: Int, raw: String?): Decision? {
        if (retriesUsed >= MAX) return null
        val retry = retriesUsed + 1
        if (ErrorMessages.throttled(raw)) return Decision(retry, rateLimitBackoffMs(retry), true)
        if (!ErrorMessages.retryable(raw)) return null
        return Decision(retry, backoffMs(retry), false)
    }

    fun waitingText(secondsLeft: Long, retry: Int): String = "Retrying in ${secondsLeft.coerceAtLeast(0)} s ($retry of $MAX)"
}

/**
 * Scheduling rules that keep bursts of YouTube jobs gentle on the provider: after a rate limit, at most
 * two YouTube transfers run for thirty minutes. Other sites always keep the user's concurrency.
 */
object Pacing {
    const val RATE_LIMITED_CONCURRENCY = 2
    const val CAP_MS = 30 * 60_000L

    @Volatile var cappedUntil: Long = 0L

    fun isYouTube(url: String): Boolean = Providers.isYouTubeHost(url)

    fun capEnd(now: Long): Long = maxOf(cappedUntil, now + CAP_MS)

    fun canStart(youtube: Boolean, runningYouTube: Int, running: Int, limit: Int, now: Long): Boolean {
        if (running >= limit) return false
        if (youtube && now < cappedUntil && runningYouTube >= RATE_LIMITED_CONCURRENCY) return false
        return true
    }
}
