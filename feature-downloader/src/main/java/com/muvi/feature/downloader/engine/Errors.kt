package com.muvi.feature.downloader.engine

/** Raw engine output → one clear sentence with the next step. Raw detail stays available via [detail]. */
object ErrorMessages {
    const val RATE_LIMIT_MESSAGE = "The site is limiting downloads right now. Wait a few minutes, then try again."
    const val BOT_MESSAGE =
        "YouTube is asking for a sign-in check (bot check) on this network, even after trying its other player clients. " +
            "Wait a while, switch network (Wi-Fi/mobile data) and retry. As a last resort, export a Netscape cookies.txt " +
            "from a browser signed in to YouTube and add it in Download settings, then retry."
    const val AGE_MESSAGE =
        "This video is age-restricted. Add sign-in cookies from an account that can watch it in Download settings, then retry."
    const val PO_TOKEN_MESSAGE =
        "The site refused this download session (PO-token / SABR check). Update the download engine in Download settings, or add sign-in cookies, then retry."
    const val FORBIDDEN_MESSAGE =
        "The site refused the download (403). Update the download engine in Download settings, wait a little, or add sign-in cookies, then retry."
    const val LOGIN_MESSAGE =
        "This link needs a sign-in. Add sign-in cookies in Download settings, then retry."

    private fun rx(pattern: String) = Regex(pattern, RegexOption.IGNORE_CASE)

    private val botCheck = rx(
        "sign in to confirm you.?re not a bot|confirm you.?re not a bot|not a bot|captcha|bot check|unusual traffic",
    )
    private val ageGate = rx(
        "confirm your age|age.?restrict|inappropriate for some users|sign in to confirm your age",
    )
    private val poToken = rx("po.?token|sabr|missing a url|no video formats found.*pot|gvs po token")
    private val forbidden = rx("http error 403|403: forbidden|forbidden")
    private val rateLimit = rx("http error 429|too many requests|rate.?limit|try again later")
    private val permanent = rx(
        "private video|members.only|this video is unavailable|video unavailable|has been removed|does not exist|" +
            "unsupported url|no video formats found|not available in your country|geo.?restrict|drm|" +
            "no space left|requested format is not available|is not a valid url",
    )
    private val signIn = rx("sign in|login required|log in required|account required|cookies.*(needed|required)|use --cookies")

    /** Maps the failure to an actionable message. Order matters: specific gates before generic sign-in. */
    fun friendly(raw: String?, exhausted: Boolean = false): String {
        val text = raw.orEmpty()
        return when {
            text.isBlank() -> "The download failed. Try again."
            botCheck.containsMatchIn(text) -> BOT_MESSAGE
            ageGate.containsMatchIn(text) -> AGE_MESSAGE
            poToken.containsMatchIn(text) -> PO_TOKEN_MESSAGE
            rateLimit.containsMatchIn(text) -> RATE_LIMIT_MESSAGE
            forbidden.containsMatchIn(text) -> FORBIDDEN_MESSAGE
            rx("private video|members.only").containsMatchIn(text) ->
                "This video is private or members-only. Add sign-in cookies in Download settings if your account can watch it."
            rx("no space left|enospc|not enough space").containsMatchIn(text) ->
                "There isn't enough free space to save this download."
            rx("not available in your country|geo.?restrict").containsMatchIn(text) ->
                "This video isn't available in your region."
            rx("unsupported url").containsMatchIn(text) -> "This site isn't supported."
            rx("has been removed|does not exist|video unavailable|this video is unavailable").containsMatchIn(text) ->
                "This video is no longer available."
            rx("requested format is not available").containsMatchIn(text) ->
                "That exact quality isn't available any more. Pick another quality and retry."
            rx("ffmpeg|ffprobe").containsMatchIn(text) && rx("not found|no such|failed|error|cannot|unable").containsMatchIn(text) ->
                "Merging/converting isn't available on this device, so this format can't be saved. Try a lower quality or turn off embeds in Extras."
            rx("timed out|timeout").containsMatchIn(text) ->
                "This took too long and timed out. Check your connection and try again."
            signIn.containsMatchIn(text) -> LOGIN_MESSAGE
            else -> scrub(text).take(300).ifBlank { "The download failed. Try again." }
        }
    }

    /** Removes engine/tool binary paths and "ERROR:" / "[extractor]" prefixes; keeps the diagnostic words. */
    fun scrub(raw: String?): String {
        var text = raw.orEmpty()
        text = Regex("^(ERROR:\\s*)+", RegexOption.MULTILINE).replace(text, "")
        text = Regex("""(?m)^\[[\w.:-]+]\s*""").replace(text, "")
        // Local binary paths only — never mangle URLs (https://github.com/yt-dlp/... stays intact).
        text = text.replace(Regex("""(?<![\w:/])(?:/[\w.\-]+)+/(?:yt-dlp|ffmpeg|aria2c|python[\d.]*)"""), "the engine")
        return text.replace(Regex("\\s+"), " ").trim()
    }

    /** Bot checks / rate limits / 403s must never be hammered by quick in-place retries. */
    fun throttled(raw: String?): Boolean {
        val text = raw.orEmpty()
        return botCheck.containsMatchIn(text) || rateLimit.containsMatchIn(text) ||
            poToken.containsMatchIn(text) || forbidden.containsMatchIn(text)
    }

    fun isBotCheck(raw: String?): Boolean = botCheck.containsMatchIn(raw.orEmpty())

    /**
     * Failures another YouTube player client may get past: bot check, PO-token/SABR refusal,
     * 403, or an extraction that returned no usable formats (SABR-only / DRM'd client).
     */
    fun clientFallbackWorthy(raw: String?): Boolean {
        val text = raw.orEmpty()
        return botCheck.containsMatchIn(text) || poToken.containsMatchIn(text) ||
            forbidden.containsMatchIn(text) ||
            rx("no video formats found|no downloadable formats|requested format is not available|" +
                "only images are available|sign in to confirm").containsMatchIn(text)
    }

    fun transient(raw: String?): Boolean =
        !throttled(raw) && rx(
            "needs to be reloaded|http error 5[0-9][0-9]|temporarily unavailable|service unavailable|connection reset|eof occurred",
        ).containsMatchIn(raw.orEmpty())

    fun retryable(raw: String?): Boolean = !permanent.containsMatchIn(raw.orEmpty()) && !throttled(raw)

    /** Full failure text for the diagnostics view, bounded in size. */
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
 * Bot-check / rate-limit failures wait minutes, never seconds, so retries don't prolong a block.
 */
object RetryPolicy {
    const val MAX = 3

    private val backoffMs = longArrayOf(5_000, 20_000, 60_000)
    private val rateLimitMs = longArrayOf(2 * 60_000, 10 * 60_000, 30 * 60_000)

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

    fun waitingText(secondsLeft: Long, retry: Int): String {
        val seconds = secondsLeft.coerceAtLeast(0)
        val wait = if (seconds >= 120) "${(seconds + 59) / 60} min" else "$seconds s"
        return "Retrying in $wait ($retry of $MAX)"
    }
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
