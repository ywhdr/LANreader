package com.ywhdr.lanreader

import com.ywhdr.lanreader.core.model.ArchiveItem
import com.ywhdr.lanreader.core.model.SemVer
import com.ywhdr.lanreader.core.model.ServerInfo
import com.ywhdr.lanreader.core.network.ArchiveDto
import com.ywhdr.lanreader.core.network.ServerInfoDto
import com.ywhdr.lanreader.core.network.normalizeBaseUrl
import com.ywhdr.lanreader.feature.reader.PageSpread
import com.ywhdr.lanreader.feature.reader.ReaderPage
import com.ywhdr.lanreader.feature.reader.ReaderViewModel
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CoreLogicUnitTest {

  private val json = Json {
    ignoreUnknownKeys = true
    isLenient = true
    coerceInputValues = true
    explicitNulls = false
  }

  @Test
  fun parseTagsGroupsByNamespace() {
    val parsed = ArchiveItem.parseTags("artist:foo, female:glasses, language:chinese, webtoon, date_added:1700000000")
    assertEquals(listOf("foo"), parsed["artist"])
    assertEquals(listOf("glasses"), parsed["female"])
    assertEquals(listOf("chinese"), parsed["language"])
    assertEquals(listOf("webtoon"), parsed[""])
    assertEquals(listOf("1700000000"), parsed["date_added"])
  }

  @Test
  fun flexibleServerInfoParsesBothLegacyIntsAndModernBooleans() {
    val legacyJson = """
      {
        "name": "Home LRR",
        "version": "0.9.10",
        "has_password": 1,
        "nofun_mode": 0,
        "server_tracks_progress": 1,
        "archives_per_page": 50
      }
    """.trimIndent()
    val legacyInfo: ServerInfo = json.decodeFromString<ServerInfoDto>(legacyJson).toDomain()
    assertTrue(legacyInfo.hasPassword)
    assertFalse(legacyInfo.noFunMode)
    assertTrue(legacyInfo.serverTracksProgress)
    assertEquals(SemVer(0, 9, 10), legacyInfo.parsedVersion)

    val modernJson = """
      {
        "name": "Atomica",
        "version": "0.9.81",
        "has_password": true,
        "nofun_mode": true,
        "server_tracks_progress": true,
        "authenticated_progress": false,
        "archives_per_page": 100
      }
    """.trimIndent()
    val modernInfo: ServerInfo = json.decodeFromString<ServerInfoDto>(modernJson).toDomain()
    assertTrue(modernInfo.hasPassword)
    assertTrue(modernInfo.noFunMode)
    assertTrue(modernInfo.isAtLeast(0, 9, 30))
    assertEquals(100, modernInfo.archivesPerPage)
  }

  @Test
  fun archiveDtoConvertsOneBasedProgressAndTocToZeroBased() {
    val raw = """
      {
        "arcid": "abcdef0123456789",
        "title": "Sample Manga",
        "tags": "webtoon, artist:test",
        "isnew": "true",
        "pagecount": 20,
        "progress": 5,
        "toc": [{"name": "Chapter 1", "page": 1}, {"name": "Chapter 2", "page": 10}]
      }
    """.trimIndent()
    val item = json.decodeFromString<ArchiveDto>(raw).toDomain()
    assertEquals(4, item.progress)
    assertTrue(item.isNew)
    assertTrue(item.isWebtoon)
    assertEquals(0, item.toc[0].page)
    assertEquals(9, item.toc[1].page)
  }

  @Test
  fun normalizeBaseUrlAddsDefaultSchemeAndTrimsTrailingSlash() {
    assertEquals("http://example.local:3000", normalizeBaseUrl("example.local:3000/"))
    assertEquals("https://nas.example.com/lrr", normalizeBaseUrl("https://nas.example.com/lrr///"))
  }

  @Test
  fun dualPageSpreadBuilderRespectsCoverOffset() {
    val pages = (0 until 5).map { idx ->
      ReaderPage(idx, "arc1", idx, "http://example.local/page/$idx", null)
    }

    val withCoverOffset = ReaderViewModel.buildSpreads(pages, offsetCover = true)
    assertEquals(3, withCoverOffset.size)
    assertTrue(withCoverOffset[0] is PageSpread.Single)
    assertTrue(withCoverOffset[1] is PageSpread.Double)
    assertTrue(withCoverOffset[2] is PageSpread.Double)

    val withoutCoverOffset = ReaderViewModel.buildSpreads(pages, offsetCover = false)
    assertEquals(3, withoutCoverOffset.size)
    assertTrue(withoutCoverOffset[0] is PageSpread.Double)
    assertTrue(withoutCoverOffset[1] is PageSpread.Double)
    assertTrue(withoutCoverOffset[2] is PageSpread.Single)
  }

  @Test
  fun searchResponseDtoHandlesFlexibleTypesAndNulls() {
    val raw = """
      {
        "recordsTotal": "12",
        "recordsFiltered": 12,
        "data": [
          {
            "arcid": "1234567890",
            "title": "Flexible Archive",
            "tags": null,
            "summary": null,
            "isnew": 1,
            "pagecount": "32",
            "progress": "",
            "lastreadtime": null
          }
        ]
      }
    """.trimIndent()
    val dto = json.decodeFromString<com.ywhdr.lanreader.core.network.SearchResponseDto>(raw)
    assertEquals(1, dto.data.size)
    val item = dto.data[0].toDomain()
    assertEquals("Flexible Archive", item.title)
    assertEquals("", item.tagsRaw)
    assertTrue(item.isNew)
    assertEquals(32, item.pageCount)
    assertEquals(0, item.progress)
  }

  @Test
  fun appUpdateVersionComparisonAndReleaseSelection() {
    assertTrue(com.ywhdr.lanreader.core.update.AppUpdateManager.isNewerVersion("v0.1.3-debug", "0.1.2"))
    assertFalse(com.ywhdr.lanreader.core.update.AppUpdateManager.isNewerVersion("v0.1.3-debug", "0.1.3"))
    assertTrue(com.ywhdr.lanreader.core.update.AppUpdateManager.isNewerVersion("v0.1.3", "0.1.3-debug"))
    assertFalse(com.ywhdr.lanreader.core.update.AppUpdateManager.isNewerVersion("v0.1.1-debug", "0.1.2"))

    val releases = listOf(
      com.ywhdr.lanreader.core.update.GitHubReleaseDto(
        tagName = "v0.1.4-debug",
        name = "Pre 0.1.4",
        prerelease = true,
        assets = listOf(com.ywhdr.lanreader.core.update.GitHubAssetDto(1, "LANreader-v0.1.4-debug.apk", 1000, "api1", "url1")),
      ),
      com.ywhdr.lanreader.core.update.GitHubReleaseDto(
        tagName = "v0.1.2",
        name = "Stable 0.1.2",
        prerelease = false,
        assets = listOf(com.ywhdr.lanreader.core.update.GitHubAssetDto(2, "LANreader-v0.1.2.apk", 1000, "api2", "url2")),
      ),
    )

    val withPre = com.ywhdr.lanreader.core.update.AppUpdateManager.selectBestRelease(releases, includePrerelease = true)
    assertEquals("v0.1.4-debug", withPre?.tagName)

    val stableOnly = com.ywhdr.lanreader.core.update.AppUpdateManager.selectBestRelease(releases, includePrerelease = false)
    assertEquals("v0.1.2", stableOnly?.tagName)
  }

  @Test
  fun parseAtomFeedAndExpandedAssetsHtml() {
    val atom = """
      <feed>
        <entry>
          <link rel="alternate" type="text/html" href="https://github.com/ywhdr/LANreader/releases/tag/v0.1.4-debug"/>
          <title>LANreader v0.1.4 (Debug)</title>
          <content type="html">&lt;p&gt;Bypass rate limit &amp;amp; improve stability.&lt;/p&gt;</content>
        </entry>
      </feed>
    """.trimIndent()
    val entries = com.ywhdr.lanreader.core.update.AppUpdateManager.parseAtomReleases(atom)
    assertEquals(1, entries.size)
    assertEquals("v0.1.4-debug", entries[0].tagName)
    assertEquals("0.1.4-debug", entries[0].versionName)
    assertTrue(entries[0].isPrerelease)
    assertEquals("Bypass rate limit & improve stability.", entries[0].releaseNotes)

    val html = """<a href="/ywhdr/LANreader/releases/download/v0.1.4-debug/app-debug.apk">LANreader-v0.1.4-debug.apk</a>"""
    assertEquals(
      "/ywhdr/LANreader/releases/download/v0.1.4-debug/app-debug.apk",
      com.ywhdr.lanreader.core.update.AppUpdateManager.extractApkDownloadPath(html),
    )
  }

  @Test
  fun scrollDirectionTrackerRespectsThresholdsAndScrollability() {
    val tracker = com.ywhdr.lanreader.core.ui.ScrollDirectionTracker(
      hideThresholdPx = 100f,
      showThresholdPx = 50f,
    )

    // Non-scrollable list should never hide bars
    assertEquals(null, tracker.onVerticalDelta(-200f, canScrollBackward = false, canScrollForward = false))
    assertTrue(tracker.isVisible)

    // Small downward jitter below threshold should not hide
    assertEquals(null, tracker.onVerticalDelta(-60f, canScrollBackward = true, canScrollForward = true))
    assertTrue(tracker.isVisible)

    // Crossing hide threshold hides bars
    assertEquals(false, tracker.onVerticalDelta(-50f, canScrollBackward = true, canScrollForward = true))
    assertFalse(tracker.isVisible)

    // Small upward jitter below threshold stays hidden
    assertEquals(null, tracker.onVerticalDelta(30f, canScrollBackward = true, canScrollForward = true))
    assertFalse(tracker.isVisible)

    // Crossing show threshold reveals bars
    assertEquals(true, tracker.onVerticalDelta(25f, canScrollBackward = true, canScrollForward = true))
    assertTrue(tracker.isVisible)

    // Hiding again, then hitting top reveals bars immediately
    assertEquals(false, tracker.onVerticalDelta(-120f, canScrollBackward = true, canScrollForward = true))
    assertFalse(tracker.isVisible)
    assertEquals(true, tracker.onVerticalDelta(5f, canScrollBackward = false, canScrollForward = true))
    assertTrue(tracker.isVisible)
  }
}
