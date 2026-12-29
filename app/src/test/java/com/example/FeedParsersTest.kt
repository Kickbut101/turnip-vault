package com.example

import com.example.data.local.DefaultSources
import com.example.data.remote.FeedParsers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class FeedParsersTest {

    @Test
    fun normalizeGitHubInput_handlesShortAndFullUrls() {
        val short = FeedParsers.normalizeGitHubInput("K11MCH1/AdrenoToolsDrivers")
        assertNotNull(short)
        assertEquals("https://api.github.com/repos/K11MCH1/AdrenoToolsDrivers/releases?per_page=15", short!!.first)
        assertEquals("https://github.com/K11MCH1/AdrenoToolsDrivers/releases.atom", short.second)

        val full = FeedParsers.normalizeGitHubInput("https://github.com/MrPurple666/purple-turnip/releases")
        assertNotNull(full)
        assertEquals("https://api.github.com/repos/MrPurple666/purple-turnip/releases?per_page=15", full!!.first)
    }

    @Test
    fun parseGitHubReleases_extractsZipAssetsAndSkipsNonDriverFiles() {
        val source = DefaultSources.builtIn.first()
        val json = """
            [
              {
                "tag_name": "v26.1.0-r2",
                "name": "Turnip v26.1.0 r2",
                "html_url": "https://github.com/K11MCH1/AdrenoToolsDrivers/releases/tag/v26.1.0-r2",
                "published_at": "2026-12-20T12:00:00Z",
                "body": "Adreno 740 / 7xx improvements",
                "draft": false,
                "prerelease": false,
                "assets": [
                  {
                    "name": "turnip_v26.1.0_r2.adpkg.zip",
                    "browser_download_url": "https://github.com/K11MCH1/AdrenoToolsDrivers/releases/download/v26.1.0-r2/turnip_v26.1.0_r2.adpkg.zip",
                    "size": 3100000
                  },
                  {
                    "name": "checksums.sha256.txt",
                    "browser_download_url": "https://github.com/K11MCH1/AdrenoToolsDrivers/releases/download/v26.1.0-r2/checksums.sha256.txt",
                    "size": 128
                  }
                ]
              }
            ]
        """.trimIndent()
        val parsed = FeedParsers.parseGitHubReleases(source, json)
        assertEquals(1, parsed.size)
        assertEquals("turnip_v26.1.0_r2.adpkg.zip", parsed[0].assetName)
        assertEquals("v26.1.0-r2", parsed[0].versionCodeLabel)
        assertTrue(parsed[0].archTags.contains("A7xx"))
    }

    @Test
    fun parseRssOrAtomFeed_parsesGitHubAtomEntry() {
        val source = DefaultSources.builtIn.first { it.id == "rss_k11mch1_atom" }
        val xml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <feed xmlns="http://www.w3.org/2005/Atom">
              <title>Release notes from AdrenoToolsDrivers</title>
              <entry>
                <id>tag:github.com,2008:Repository/123/v26.1.0-r3</id>
                <updated>2026-12-28T10:00:00Z</updated>
                <link rel="alternate" type="text/html" href="https://github.com/K11MCH1/AdrenoToolsDrivers/releases/tag/v26.1.0-r3"/>
                <title>Mesa Turnip v26.1.0 r3</title>
                <content type="html">&lt;p&gt;Ayn Thor Adreno 740 fixes&lt;/p&gt;</content>
              </entry>
            </feed>
        """.trimIndent()
        val parsed = FeedParsers.parseRssOrAtomFeed(source, xml)
        assertEquals(1, parsed.size)
        assertEquals("Mesa Turnip v26.1.0 r3", parsed[0].title)
        assertTrue(parsed[0].changelog.contains("Adreno 740"))
    }

    @Test
    fun parseJsonRepoFeed_extractsDriversAndFiltersUnsafeUrls() {
        val source = DefaultSources.builtIn.first()
        val json = """
            {
              "drivers": [
                {
                  "name": "Turnip v26.1.0 r2 A7xx",
                  "version": "v26.1.0-r2",
                  "download_url": "https://example.com/turnip_26.1.0_r2.adpkg.zip",
                  "arch": "A7xx",
                  "size": 2450000
                },
                {
                  "name": "Unsafe HTTP Driver",
                  "version": "v25.0.0",
                  "download_url": "http://insecure.example.com/driver.zip"
                }
              ]
            }
        """.trimIndent()
        val parsed = FeedParsers.parseJsonRepoFeed(source, json)
        assertEquals(1, parsed.size)
        assertEquals("Turnip v26.1.0 r2 A7xx", parsed[0].title)
        assertTrue(parsed[0].archTags.contains("A7xx"))
    }

    @Test
    fun compareVersions_handlesMesaAndRevisionTags() {
        assertTrue(FeedParsers.compareVersions("v26.1.0-r2", "v25.3.0-r9") > 0)
        assertTrue(FeedParsers.compareVersions("v26.1.0-r3", "v26.1.0-r2") > 0)
        assertTrue(FeedParsers.compareVersions("r30", "r28") > 0)
        assertTrue(FeedParsers.compareVersions("v25.3.0", "v26.0.0") < 0)
        assertEquals(0, FeedParsers.compareVersions("v26.1.0", "v26.1.0"))
    }

    @Test
    fun sanitizeFileName_blocksPathTraversal() {
        val sanitized = FeedParsers.sanitizeFileName("../../evil/turnip_v26.zip")
        assertFalse(sanitized.contains(".."))
        assertFalse(sanitized.contains("/"))
        assertEquals("turnip_v26.zip", sanitized)
    }

    @Test
    fun buildTrackKey_separatesWinlatorAndQualcommFromTurnip() {
        val base = FeedParsers.buildTrackKey("K11MCH1", "Mesa_Turnip_v26.zip", isWinlator = false)
        val winlator = FeedParsers.buildTrackKey("K11MCH1", "Winlator_Turnip_v26.zip", isWinlator = true)
        val qcom = FeedParsers.buildTrackKey("K11MCH1", "Qualcomm_v805.adpkg.zip", isWinlator = false)
        assertTrue(base != winlator)
        assertTrue(base != qcom)
    }
}
