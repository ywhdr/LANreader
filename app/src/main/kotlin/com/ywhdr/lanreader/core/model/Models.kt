package com.ywhdr.lanreader.core.model

import androidx.compose.runtime.Immutable
import kotlinx.serialization.Serializable

@Immutable
@Serializable
data class CustomHeader(
  val name: String,
  val value: String,
)

@Immutable
@Serializable
data class ServerProfile(
  val id: String,
  val name: String,
  val baseUrl: String,
  val apiKey: String = "",
  val customHeaders: List<CustomHeader> = emptyList(),
)

@Immutable
@Serializable
data class ServerInfo(
  val name: String = "LANraragi",
  val motd: String = "",
  val version: String = "0.0.0",
  val versionName: String = "",
  val hasPassword: Boolean = false,
  val noFunMode: Boolean = false,
  val serverTracksProgress: Boolean = true,
  val authenticatedProgress: Boolean = false,
  val archivesPerPage: Int = 50,
  val totalPagesRead: Int = 0,
  val excludedNamespaces: List<String> = emptyList(),
) {
  val parsedVersion: SemVer by lazy { SemVer.parse(version) }

  fun isAtLeast(major: Int, minor: Int, patch: Int): Boolean =
    parsedVersion >= SemVer(major, minor, patch)

  fun canWrite(apiKey: String): Boolean = !hasPassword || apiKey.isNotBlank()

  fun canSyncProgress(apiKey: String): Boolean =
    serverTracksProgress && (!authenticatedProgress || apiKey.isNotBlank())
}

data class SemVer(val major: Int, val minor: Int, val patch: Int) : Comparable<SemVer> {
  override fun compareTo(other: SemVer): Int {
    if (major != other.major) return major.compareTo(other.major)
    if (minor != other.minor) return minor.compareTo(other.minor)
    return patch.compareTo(other.patch)
  }

  companion object {
    private val REGEX = Regex("""^(\d+)\.(\d+)\.(\d+)""")
    fun parse(raw: String): SemVer {
      val match = REGEX.find(raw.trim()) ?: return SemVer(0, 0, 0)
      return SemVer(
        major = match.groupValues[1].toIntOrNull() ?: 0,
        minor = match.groupValues[2].toIntOrNull() ?: 0,
        patch = match.groupValues[3].toIntOrNull() ?: 0,
      )
    }
  }
}

@Immutable
@Serializable
data class ToCEntry(
  val name: String,
  val page: Int, // 0-based page index
)

@Immutable
@Serializable
data class ArchiveItem(
  val id: String,
  val title: String,
  val tagsRaw: String = "",
  val summary: String = "",
  val isNew: Boolean = false,
  val pageCount: Int = 0,
  val progress: Int = 0, // 0-based current page; 0 if unread
  val lastReadTime: Long = 0L,
  val toc: List<ToCEntry> = emptyList(),
  val isTankoubon: Boolean = id.startsWith("TANK_"),
  val tankArchives: List<String> = emptyList(),
) {
  val tagsByNamespace: Map<String, List<String>> by lazy { parseTags(tagsRaw) }

  val isWebtoon: Boolean by lazy {
    tagsRaw.contains("webtoon", ignoreCase = true) ||
      tagsRaw.contains("long_strip", ignoreCase = true) ||
      tagsRaw.contains("long strip", ignoreCase = true)
  }

  val dateAddedSeconds: Long by lazy {
    tagsByNamespace["date_added"]?.firstOrNull()?.toLongOrNull() ?: 0L
  }

  val progressFraction: Float
    get() = when {
      pageCount <= 0 -> 0f
      progress <= 0 -> 0f
      else -> ((progress + 1).toFloat() / pageCount.toFloat()).coerceIn(0f, 1f)
    }

  val isCompleted: Boolean
    get() = pageCount > 0 && progress >= pageCount - 1

  val isInProgress: Boolean
    get() = progress > 0 && !isCompleted

  companion object {
    fun parseTags(raw: String): Map<String, List<String>> {
      if (raw.isBlank()) return emptyMap()
      val grouped = linkedMapOf<String, MutableList<String>>()
      for (entry in raw.split(',')) {
        val trimmed = entry.trim()
        if (trimmed.isEmpty()) continue
        val colonIdx = trimmed.indexOf(':')
        if (colonIdx > 0 && colonIdx < trimmed.length - 1) {
          val ns = trimmed.substring(0, colonIdx).trim().lowercase()
          val value = trimmed.substring(colonIdx + 1).trim()
          if (value.isNotEmpty()) {
            grouped.getOrPut(ns) { mutableListOf() }.add(value)
          }
        } else {
          grouped.getOrPut("") { mutableListOf() }.add(trimmed)
        }
      }
      return grouped
    }
  }
}

@Immutable
@Serializable
data class TankoubonDetail(
  val id: String,
  val name: String,
  val summary: String = "",
  val tagsRaw: String = "",
  val progress: Int = 0, // 0-based
  val archives: List<ArchiveItem> = emptyList(),
) {
  val totalPages: Int get() = archives.sumOf { it.pageCount }
  val isWebtoon: Boolean get() = archives.any { it.isWebtoon } || tagsRaw.contains("webtoon", ignoreCase = true)
}

@Immutable
@Serializable
data class CategoryItem(
  val id: String,
  val name: String,
  val search: String = "",
  val pinned: Boolean = false,
  val archiveIds: List<String> = emptyList(),
) {
  val isStatic: Boolean get() = search.isBlank()
  val isDynamic: Boolean get() = search.isNotBlank()
}

@Immutable
@Serializable
data class TagSuggestion(
  val namespace: String,
  val text: String,
  val weight: Int,
) {
  val fullTag: String get() = if (namespace.isNotBlank()) "$namespace:$text" else text

  fun formattedForSearch(): String {
    val raw = fullTag
    return if (raw.contains(' ')) "\"$raw\"$" else "$raw$"
  }
}

@Immutable
@Serializable
data class RecentReadEntry(
  val serverId: String,
  val archiveId: String,
  val title: String,
  val currentPage: Int,
  val pageCount: Int,
  val isTankoubon: Boolean,
  val updatedAtMillis: Long,
)

@Immutable
@Serializable
data class StampAnnotation(
  val id: String,
  val content: String,
  val xPercent: Float,
  val yPercent: Float,
)

enum class ThemeMode {
  System,
  Light,
  Dark,
  Oled,
}

enum class LibraryLayoutMode {
  Grid,
  List,
}

enum class SortBy(val apiValue: String) {
  Title("title"),
  DateAdded("date_added"),
}

enum class SortOrder(val apiValue: String) {
  Ascending("asc"),
  Descending("desc"),
}

enum class ReadingMode {
  LeftToRight,
  RightToLeft,
  Webtoon,
}

enum class ReaderBackground {
  Black,
  DarkGray,
  White,
}

@Immutable
@Serializable
data class AppPreferences(
  val themeMode: ThemeMode = ThemeMode.System,
  val dynamicColor: Boolean = true,
  val libraryLayout: LibraryLayoutMode = LibraryLayoutMode.Grid,
  val gridColumns: Int = 0, // 0 = adaptive auto
  val sortBy: SortBy = SortBy.DateAdded,
  val sortOrder: SortOrder = SortOrder.Descending,
  val groupTankoubons: Boolean = true,
  val defaultReadingMode: ReadingMode = ReadingMode.RightToLeft,
  val autoWebtoon: Boolean = true,
  val dualPageLandscape: Boolean = true,
  val dualPageOffsetCover: Boolean = true,
  val readerBackground: ReaderBackground = ReaderBackground.Black,
  val keepScreenOn: Boolean = true,
  val volumeKeyNavigation: Boolean = false,
  val preloadAheadCount: Int = 3,
  val showStamps: Boolean = true,
  val autoCheckUpdates: Boolean = true,
  val includePrereleaseUpdates: Boolean = true,
  val githubUpdateToken: String = "",
)

@Immutable
data class SearchFilterState(
  val query: String = "",
  val categoryId: String = "",
  val sortBy: SortBy = SortBy.DateAdded,
  val sortOrder: SortOrder = SortOrder.Descending,
  val newOnly: Boolean = false,
  val untaggedOnly: Boolean = false,
  val hideCompleted: Boolean = false,
  val groupTankoubons: Boolean = true,
)
