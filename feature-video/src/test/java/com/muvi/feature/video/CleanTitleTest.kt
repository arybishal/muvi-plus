package com.muvi.feature.video

import com.muvi.core.common.ViewPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CleanTitleTest {

    @Test
    fun seriesFileBecomesCleanTitleWithDetails() {
        val parsed = parseCleanTitle("Spring.Fever.S01E07.1080p.WEB-DL.x264.mkv")
        assertEquals("Spring Fever — S01E07", parsed.title)
        assertEquals("1080p", parsed.quality)
        assertEquals("WEB-DL", parsed.source)
        assertEquals("1080p • WEB-DL • 1.3 GB", parsed.detailsLine("1.3 GB"))
    }

    @Test
    fun seasonXEpisodeForm() {
        val parsed = parseCleanTitle("One_Piece_1x07_720p_WEBRip.mp4")
        assertEquals("One Piece — S01E07", parsed.title)
        assertEquals("720p", parsed.quality)
        assertEquals("WEBRip", parsed.source)
    }

    @Test
    fun episodeOnlyForm() {
        val parsed = parseCleanTitle("Hanuman E04 480p HDRip.mkv")
        assertEquals("Hanuman — E04", parsed.title)
        assertEquals("480p", parsed.quality)
    }

    @Test
    fun movieYearMovesToDetails() {
        val parsed = parseCleanTitle("Dune.Part.Two.2024.2160p.BluRay.x265.HEVC.mkv")
        assertEquals("Dune Part Two", parsed.title)
        assertEquals("4K", parsed.quality)
        assertEquals("BluRay", parsed.source)
        assertEquals("2024", parsed.year)
    }

    @Test
    fun numericMovieTitleKeepsItsYear() {
        val parsed = parseCleanTitle("1917.2019.1080p.WEB-DL.mkv")
        assertEquals("1917", parsed.title)
        assertEquals("2019", parsed.year)
    }

    @Test
    fun screenRecordingStaysReadable() {
        val parsed = parseCleanTitle("Screenrecorder-2024-12-24-16-38-05.mp4")
        assertEquals(true, parsed.title.startsWith("Screenrecorder"))
        assertNull(parsed.episode)
        assertNull(parsed.quality)
    }

    @Test
    fun plainNameUnchanged() {
        val parsed = parseCleanTitle("Family trip Pokhara.mp4")
        assertEquals("Family trip Pokhara", parsed.title)
        assertEquals("", parsed.detailsLine())
    }

    @Test
    fun neverEmpty() {
        assertEquals("Video", parseCleanTitle("").title)
        assertEquals(true, parseCleanTitle("1080p.mkv").title.isNotBlank())
    }

    @Test
    fun viewPreferenceResolveAndFolderKeys() {
        assertEquals("LIST", ViewPreferences.resolve(null))
        assertEquals("LIST", ViewPreferences.resolve("bogus"))
        assertEquals("GRID", ViewPreferences.resolve("GRID"))
        assertEquals("COMPACT", ViewPreferences.resolve("COMPACT"))
        // Same folder -> same key (case/space-insensitive), different
        // folder -> different key, so views persist per folder.
        assertEquals(
            ViewPreferences.folderKey("spring fever"),
            ViewPreferences.folderKey(" Spring Fever "),
        )
        assertEquals(
            true,
            ViewPreferences.folderKey("spring fever") != ViewPreferences.folderKey("OnePiece"),
        )
    }

    @Test
    fun episodeOnlyFileUsesFolderShowName() {
        assertEquals(
            "Barbarians S2 — E02",
            parseCleanTitle("e02.mkv", folder = "barbarians s2").title,
        )
        assertEquals(
            "Barbarians S2 — E01",
            parseCleanTitle("E01.mp4", folder = "Barbarians S2").title,
        )
        // Generic folder: no fake show name, episode still readable.
        assertEquals("E02", parseCleanTitle("e02.mkv", folder = "Download").title)
        // Real title in filename wins over folder.
        assertEquals(
            "Spring Fever — S01E07",
            parseCleanTitle("Spring.Fever.S01E07.1080p.mkv", folder = "barbarians s2").title,
        )
    }
}
