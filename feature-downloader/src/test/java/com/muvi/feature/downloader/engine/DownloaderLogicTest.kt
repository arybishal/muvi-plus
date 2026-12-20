package com.muvi.feature.downloader.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class ProvidersTest {
    @Test fun extractsCaptionFirstShare() {
        assertEquals(
            "https://www.tiktok.com/@user/video/123",
            Providers.extractUrl("watch this!! https://www.tiktok.com/@user/video/123 so good"),
        )
    }

    @Test fun trimsTrailingPunctuationAndBrackets() {
        assertEquals("https://youtu.be/abc123", Providers.extractUrl("(see https://youtu.be/abc123)."))
        assertEquals("https://example.com/a_(b)", Providers.extractUrl("link: https://example.com/a_(b) ok"))
    }

    @Test fun validateAcceptsTextContainingUrl() {
        assertEquals(
            "https://www.youtube.com/watch?v=abc",
            Providers.validateUrl("Check this out https://www.youtube.com/watch?v=abc thanks"),
        )
    }

    @Test fun validateRejectsNoUrl() {
        try {
            Providers.validateUrl("no link here")
            fail("expected IllegalArgumentException")
        } catch (expected: IllegalArgumentException) {
            // expected
        }
        assertNull(Providers.extractUrl("www.example.com/no-scheme"))
    }
}

class ArgsPolicyTest {
    private fun argsOf(request: FormatRequest, options: DownloadOptions = DownloadOptions(), ffmpeg: Boolean = true) =
        ArgsPolicy.download(request, options, ffmpegAvailable = ffmpeg)

    private fun formatOf(args: List<Arg>): String? = args.firstOrNull { it.name == "--format" }?.value

    @Test fun audioPresetDownloadsAudioOnly() {
        val args = argsOf(ArgsPolicy.preset(DownloadPreset.MP3))
        assertEquals("ba/b", formatOf(args))
        assertTrue(args.any { it.name == "--extract-audio" })
    }

    @Test fun pinnedAudioFallsBackToBestAudio() {
        val args = argsOf(FormatRequest.Audio("m4a", "best", formatId = "140"))
        assertEquals("140/ba/b", formatOf(args))
    }

    @Test fun pinnedVideoFallsBackToPresetHeight() {
        val args = argsOf(FormatRequest.Video(maxHeight = 1080, formatId = "137"))
        assertEquals("137+bestaudio/137/bv*[height<=1080]+ba/b[height<=1080]/b", formatOf(args))
    }

    @Test fun formatSortPrefersResolutionOverCodec() {
        val sort = argsOf(FormatRequest.Video(maxHeight = 1080))
            .first { it.name == "--format-sort" }.value.orEmpty()
        assertTrue(sort.startsWith("res,fps"))
    }

    @Test fun noFfmpegDegradesToProgressiveAndSkipsEmbeds() {
        val options = DownloadOptions(embedThumbnail = true, embedMetadata = true, embedChapters = true)
        val args = argsOf(FormatRequest.Video(maxHeight = 720), options, ffmpeg = false)
        assertEquals("b[height<=720]/b", formatOf(args))
        assertFalse(args.any { it.name.startsWith("--embed") })
        assertFalse(args.any { it.name == "--merge-output-format" })
    }

    @Test fun noFfmpegAudioKeepsSiteFormat() {
        val args = argsOf(ArgsPolicy.preset(DownloadPreset.MP3), ffmpeg = false)
        assertFalse(args.any { it.name == "--extract-audio" })
    }

    @Test fun embedsOffByDefault() {
        val args = argsOf(FormatRequest.Video())
        assertFalse(args.any { it.name.startsWith("--embed") })
    }

    @Test fun outputHasNoNoWarnings() {
        assertFalse(ArgsPolicy.output("/tmp/x.%(ext)s").any { it.name == "--no-warnings" })
    }

    @Test fun escapeTemplateDoublesPercent() {
        assertEquals("100%% sure", ArgsPolicy.escapeTemplate("100% sure"))
    }

    @Test fun gentlerDefaults() {
        val settings = EngineSettings()
        assertEquals(2, settings.concurrency)
        assertEquals(4, settings.fragments)
        assertFalse(settings.turbo)
    }
}

class ErrorsTest {
    @Test fun botCheckIsActionableAndThrottled() {
        val raw = "ERROR: [youtube] abc: Sign in to confirm you're not a bot. Use --cookies-from-browser"
        assertEquals(ErrorMessages.BOT_MESSAGE, ErrorMessages.friendly(raw))
        assertTrue(ErrorMessages.throttled(raw))
        assertFalse(ErrorMessages.transient(raw))
        assertFalse(ErrorMessages.retryable(raw))
    }

    @Test fun ageGateIsNotRateLimit() {
        val raw = "ERROR: Sign in to confirm your age. This video may be inappropriate for some users."
        assertEquals(ErrorMessages.AGE_MESSAGE, ErrorMessages.friendly(raw))
    }

    @Test fun poTokenAnd403Messages() {
        assertEquals(
            ErrorMessages.PO_TOKEN_MESSAGE,
            ErrorMessages.friendly("WARNING: [youtube] The current session has been rejected (PO Token)"),
        )
        assertEquals(
            ErrorMessages.FORBIDDEN_MESSAGE,
            ErrorMessages.friendly("ERROR: unable to download video data: HTTP Error 403: Forbidden"),
        )
        assertTrue(ErrorMessages.throttled("HTTP Error 403: Forbidden"))
    }

    @Test fun rateLimitWaitsMinutesNotSeconds() {
        val decision = RetryPolicy.next(0, "HTTP Error 429: Too Many Requests")
        assertTrue(decision != null && decision.delayMs >= 60_000)
        val botDecision = RetryPolicy.next(0, "Sign in to confirm you're not a bot")
        assertTrue(botDecision != null && botDecision.delayMs >= 60_000)
    }

    @Test fun permanentErrorsDoNotRetry() {
        assertNull(RetryPolicy.next(0, "ERROR: Private video. Sign in if you've been granted access"))
        assertNull(RetryPolicy.next(0, "ERROR: Unsupported URL: https://example.com/x"))
    }

    @Test fun detailKeepsDiagnosticWords() {
        val detail = ErrorMessages.detail("ERROR: [youtube] abc: Sign in to confirm you're not a bot")
        assertTrue(detail.contains("not a bot"))
    }
}

class CookiesTest {
    @Test fun countsValidNetscapeLines() {
        val text = """
            # Netscape HTTP Cookie File
            .youtube.com${'\t'}TRUE${'\t'}/${'\t'}TRUE${'\t'}1893456000${'\t'}SID${'\t'}value
            #HttpOnly_.youtube.com${'\t'}TRUE${'\t'}/${'\t'}TRUE${'\t'}1893456000${'\t'}HSID${'\t'}value
            garbage line
        """.trimIndent()
        assertEquals(2, Providers.countValidCookies(text))
        assertEquals(0, Providers.countValidCookies("hello world"))
    }
}

class EngineStateLogicTest {
    @Test fun phaseResolvesToReadyOrErrorNeverChecking() {
        assertEquals("ready", EngineStateLogic.phaseAfterAttempt(ytDlpReady = true, updateError = null))
        assertEquals("error", EngineStateLogic.phaseAfterAttempt(ytDlpReady = false, updateError = null))
        assertEquals("error", EngineStateLogic.phaseAfterAttempt(ytDlpReady = true, updateError = "boom"))
        assertEquals("error", EngineStateLogic.phaseAfterAttempt(ytDlpReady = false, updateError = "boom"))
    }

    @Test fun toolStateCheckingOnlyBeforeFirstAttempt() {
        assertEquals("checking", EngineStateLogic.toolState(null, initAttempted = false, phase = "checking"))
        assertEquals("unavailable", EngineStateLogic.toolState(null, initAttempted = true, phase = "error"))
        assertEquals("unavailable", EngineStateLogic.toolState(null, initAttempted = false, phase = "error"))
        assertEquals("ready", EngineStateLogic.toolState(true, initAttempted = true, phase = "ready"))
        assertEquals("unavailable", EngineStateLogic.toolState(false, initAttempted = true, phase = "ready"))
    }

    @Test fun describeShowsCauseChainWithRealClassNames() {
        val root = IllegalStateException("class X is not a concrete class")
        val wrapped = ExceptionInInitializerError(root)
        val text = EngineStateLogic.describe(wrapped)
        assertTrue(text.contains("ExceptionInInitializerError"))
        assertTrue(text.contains("IllegalStateException"))
        assertTrue(text.contains("not a concrete class"))
    }

    @Test fun describeHandlesErrorsWithoutMessage() {
        assertTrue(EngineStateLogic.describe(UnsatisfiedLinkError()).contains("UnsatisfiedLinkError"))
        assertTrue(EngineStateLogic.describe(IllegalStateException("init blew up")).contains("init blew up"))
    }
}

class YoutubeClientsTest {
    @Test fun chainStartsWithDefaultThenPoTokenFreeClients() {
        assertNull(YoutubeClients.attempts.first())
        assertEquals(listOf("visionos", "android_vr", "web_embedded"), YoutubeClients.attempts.drop(1).take(3))
        assertTrue(ArgsPolicy.youtubeClient(null).isEmpty())
        assertEquals(
            listOf(Arg("--extractor-args", "youtube:player_client=visionos")),
            ArgsPolicy.youtubeClient("visionos"),
        )
    }

    @Test fun botCheckAndSabRWorthClientFallback() {
        val bot = "ERROR: [youtube] m3GEpmRCrnc: Sign in to confirm you're not a bot."
        assertTrue(YoutubeClients.shouldFallback(bot))
        assertEquals(1, YoutubeClients.next(0, bot))
        assertTrue(YoutubeClients.shouldFallback("WARNING: [youtube] The current session has been rejected (PO Token)"))
        assertTrue(YoutubeClients.shouldFallback("ERROR: unable to download video data: HTTP Error 403: Forbidden"))
        assertTrue(YoutubeClients.shouldFallback("ERROR: [youtube] abc: No video formats found!"))
    }

    @Test fun permanentErrorsDoNotWalkTheChain() {
        assertNull(YoutubeClients.next(0, "ERROR: Private video. Sign in if you've been granted access"))
        assertNull(YoutubeClients.next(0, "ERROR: This video is unavailable"))
        assertNull(YoutubeClients.next(YoutubeClients.attempts.lastIndex, "Sign in to confirm you're not a bot"))
    }

    @Test fun scrubKeepsUrlsIntact() {
        val raw = "See https://github.com/yt-dlp/yt-dlp/wiki/FAQ#how-do-i-pass-cookies-to-yt-dlp for details"
        val scrubbed = ErrorMessages.scrub(raw)
        assertTrue(scrubbed.contains("https://github.com/yt-dlp/yt-dlp/wiki/FAQ"))
        assertFalse(scrubbed.contains("the engine"))
        // Local binary paths are still hidden.
        assertTrue(ErrorMessages.scrub("failed: /data/data/com.muvi.player/files/yt-dlp exited").contains("the engine"))
    }
}
