package com.muvi.feature.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdateTest {

    @Test
    fun `newer patch minor and major versions are detected`() {
        assertTrue(AppUpdate.isNewerVersion("0.3.4", "0.3.3"))
        assertTrue(AppUpdate.isNewerVersion("0.4.0", "0.3.9"))
        assertTrue(AppUpdate.isNewerVersion("1.0.0", "0.9.9"))
        assertTrue(AppUpdate.isNewerVersion("v1.0.0", "0.3.3"))
    }

    @Test
    fun `same or older versions are not updates`() {
        assertFalse(AppUpdate.isNewerVersion("0.3.3", "0.3.3"))
        assertFalse(AppUpdate.isNewerVersion("v0.3.3", "0.3.3"))
        assertFalse(AppUpdate.isNewerVersion("0.3.2", "0.3.3"))
        assertFalse(AppUpdate.isNewerVersion("0.9.9", "1.0.0"))
    }

    @Test
    fun `numeric segments compare numerically not lexically`() {
        assertTrue(AppUpdate.isNewerVersion("1.10.0", "1.9.0"))
        assertFalse(AppUpdate.isNewerVersion("1.9.0", "1.10.0"))
    }

    @Test
    fun `missing segments count as zero`() {
        assertFalse(AppUpdate.isNewerVersion("1.0", "1.0.0"))
        assertTrue(AppUpdate.isNewerVersion("1.0.1", "1.0"))
    }

    @Test
    fun `release beats its prereleases`() {
        assertTrue(AppUpdate.isNewerVersion("1.0.0", "1.0.0-beta.2"))
        assertFalse(AppUpdate.isNewerVersion("1.0.0-beta.2", "1.0.0"))
        assertTrue(AppUpdate.isNewerVersion("1.0.0-beta.10", "1.0.0-beta.2"))
        assertTrue(AppUpdate.isNewerVersion("1.0.0-rc.1", "1.0.0-beta.9"))
    }

    @Test
    fun `build metadata is ignored`() {
        assertFalse(AppUpdate.isNewerVersion("1.0.0+42", "1.0.0"))
    }

    private fun asset(name: String) = ReleaseAsset(name, "https://example.com/$name")

    @Test
    fun `apk asset matching device abi wins`() {
        val assets = listOf(
            asset("MUVI-Plus-1.0.0-armeabi-v7a.apk"),
            asset("MUVI-Plus-1.0.0-arm64-v8a.apk"),
            asset("MUVI-Plus-1.0.0-universal.apk"),
        )
        val picked = AppUpdate.pickApkAsset(assets, listOf("arm64-v8a", "armeabi-v7a"))
        assertEquals("MUVI-Plus-1.0.0-arm64-v8a.apk", picked?.name)
    }

    @Test
    fun `abi preference order is respected`() {
        val assets = listOf(
            asset("muvi-arm64.apk"),
            asset("muvi-armeabi-v7a.apk"),
        )
        val picked = AppUpdate.pickApkAsset(assets, listOf("armeabi-v7a"))
        assertEquals("muvi-armeabi-v7a.apk", picked?.name)
    }

    @Test
    fun `universal apk is fallback when no abi matches`() {
        val assets = listOf(
            asset("muvi-x86_64.apk"),
            asset("muvi-universal.apk"),
        )
        val picked = AppUpdate.pickApkAsset(assets, listOf("arm64-v8a"))
        assertEquals("muvi-universal.apk", picked?.name)
    }

    @Test
    fun `unlabelled apk counts as universal`() {
        val assets = listOf(asset("MUVI_Plus_V1.0.0.apk"))
        val picked = AppUpdate.pickApkAsset(assets, listOf("arm64-v8a"))
        assertEquals("MUVI_Plus_V1.0.0.apk", picked?.name)
    }

    @Test
    fun `x86 does not match x86_64 asset`() {
        val assets = listOf(asset("muvi-x86_64.apk"), asset("muvi-x86.apk"))
        val picked = AppUpdate.pickApkAsset(assets, listOf("x86"))
        assertEquals("muvi-x86.apk", picked?.name)
    }

    @Test
    fun `no apk asset returns null`() {
        assertNull(
            AppUpdate.pickApkAsset(
                listOf(asset("notes.txt"), asset("muvi.aab")),
                listOf("arm64-v8a"),
            ),
        )
        assertNull(AppUpdate.pickApkAsset(emptyList(), listOf("arm64-v8a")))
    }

    @Test
    fun `minimal feature lines one line no heading`() {
        val lines = AppUpdate.minimalFeatureLines(
            "# MUVI Plus v1.0.30\nInstalls over v1.0.29.\nKey features:\n" +
            "- **View icon cycle** — long explanation here.\n- Plain header icons")
        assertEquals(listOf("View icon cycle", "Plain header icons"), lines)
    }
}
