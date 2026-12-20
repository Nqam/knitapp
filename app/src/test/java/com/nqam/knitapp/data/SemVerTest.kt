package com.nqam.knitapp.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SemVerTest {

    @Test
    fun `parses tags with or without v prefix`() {
        assertEquals(SemVer(1, 0, 0), SemVer.parse("v1.0.0"))
        assertEquals(SemVer(1, 2, 3), SemVer.parse("1.2.3"))
        assertEquals(SemVer(2, 1, 0), SemVer.parse("V2.1.0-beta"))
        assertNotNull(SemVer.parse("1.0"))
    }

    @Test
    fun `compares semantic versions accurately`() {
        assertTrue(SemVer(1, 0, 1) > SemVer(1, 0, 0))
        assertTrue(SemVer(1, 2, 0) > SemVer(1, 1, 9))
        assertTrue(SemVer(2, 0, 0) > SemVer(1, 9, 9))
        assertEquals(0, SemVer(1, 0, 0).compareTo(SemVer(1, 0, 0)))
    }

    @Test
    fun `selectReleaseApkAsset ignores debug and ci artifacts`() {
        val assets = listOf(
            GitHubAssetDto(name = "knitapp-v1.0.4-ci.apk", browserDownloadUrl = "https://example.com/ci.apk"),
            GitHubAssetDto(name = "app-debug.apk", browserDownloadUrl = "https://example.com/debug.apk"),
            GitHubAssetDto(name = "knitapp-v1.0.4.apk", browserDownloadUrl = "https://example.com/release.apk"),
        )
        val chosen = GitHubUpdateManager.selectReleaseApkAsset(assets)
        assertNotNull(chosen)
        assertEquals("knitapp-v1.0.4.apk", chosen?.name)
    }
}
