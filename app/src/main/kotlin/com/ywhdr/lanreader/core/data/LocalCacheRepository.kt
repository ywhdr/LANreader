package com.ywhdr.lanreader.core.data

import android.content.Context
import com.ywhdr.lanreader.core.model.RecentReadEntry
import com.ywhdr.lanreader.core.model.TagSuggestion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

/**
 * Lightweight file-backed local cache for search history, tag autocomplete dictionary,
 * and recent reading history. Avoids heavy full-library SQLite syncing.
 */
class LocalCacheRepository(
  context: Context,
  private val json: Json,
) {
  private val cacheRoot = File(context.noBackupFilesDir, "lanreader_cache").apply { mkdirs() }
  private val historyFile = File(cacheRoot, "search_history.json")
  private val recentReadsFile = File(cacheRoot, "recent_reads.json")
  private val tagsDir = File(cacheRoot, "tags").apply { mkdirs() }

  private val ioMutex = Mutex()

  private val _searchHistory = MutableStateFlow<List<String>>(emptyList())
  val searchHistory: StateFlow<List<String>> = _searchHistory.asStateFlow()

  private val _recentReads = MutableStateFlow<List<RecentReadEntry>>(emptyList())
  val recentReads: StateFlow<List<RecentReadEntry>> = _recentReads.asStateFlow()

  private val _tagSuggestions = MutableStateFlow<List<TagSuggestion>>(emptyList())
  val tagSuggestions: StateFlow<List<TagSuggestion>> = _tagSuggestions.asStateFlow()

  private var loadedTagServerId: String? = null

  suspend fun initialize() = withContext(Dispatchers.IO) {
    ioMutex.withLock {
      _searchHistory.value = readJsonFile(historyFile, emptyList())
      _recentReads.value = readJsonFile(recentReadsFile, emptyList())
    }
  }

  suspend fun loadTagsForServer(serverId: String) = withContext(Dispatchers.IO) {
    if (loadedTagServerId == serverId && _tagSuggestions.value.isNotEmpty()) return@withContext
    val file = File(tagsDir, "${sanitizeFileName(serverId)}.json")
    val tags: List<TagSuggestion> = ioMutex.withLock { readJsonFile(file, emptyList()) }
    loadedTagServerId = serverId
    _tagSuggestions.value = tags
  }

  suspend fun saveTagsForServer(serverId: String, tags: List<TagSuggestion>) = withContext(Dispatchers.IO) {
    val file = File(tagsDir, "${sanitizeFileName(serverId)}.json")
    ioMutex.withLock { writeJsonFile(file, tags) }
    loadedTagServerId = serverId
    _tagSuggestions.value = tags
  }

  fun suggestTags(queryFragment: String, limit: Int = 15): List<TagSuggestion> {
    val trimmed = queryFragment.trim().trimStart('-', '"')
    if (trimmed.isEmpty()) return emptyList()
    val hasColon = trimmed.contains(':')
    val lower = trimmed.lowercase()
    return _tagSuggestions.value
      .asSequence()
      .filter { tag ->
        if (hasColon) {
          tag.fullTag.lowercase().contains(lower)
        } else {
          tag.text.lowercase().contains(lower) || tag.fullTag.lowercase().contains(lower)
        }
      }
      .take(limit)
      .toList()
  }

  suspend fun recordSearchQuery(query: String) = withContext(Dispatchers.IO) {
    val trimmed = query.trim()
    if (trimmed.isEmpty()) return@withContext
    val updated = (listOf(trimmed) + _searchHistory.value.filterNot { it.equals(trimmed, ignoreCase = true) })
      .take(MAX_SEARCH_HISTORY)
    _searchHistory.value = updated
    ioMutex.withLock { writeJsonFile(historyFile, updated) }
  }

  suspend fun removeSearchQuery(query: String) = withContext(Dispatchers.IO) {
    val updated = _searchHistory.value.filterNot { it == query }
    _searchHistory.value = updated
    ioMutex.withLock { writeJsonFile(historyFile, updated) }
  }

  suspend fun clearSearchHistory() = withContext(Dispatchers.IO) {
    _searchHistory.value = emptyList()
    ioMutex.withLock { writeJsonFile(historyFile, emptyList<String>()) }
  }

  suspend fun recordRecentRead(entry: RecentReadEntry) = withContext(Dispatchers.IO) {
    val updated = (listOf(entry) + _recentReads.value.filterNot {
      it.serverId == entry.serverId && it.archiveId == entry.archiveId
    }).take(MAX_RECENT_READS)
    _recentReads.value = updated
    ioMutex.withLock { writeJsonFile(recentReadsFile, updated) }
  }

  suspend fun clearTagCaches() = withContext(Dispatchers.IO) {
    ioMutex.withLock {
      tagsDir.listFiles()?.forEach { it.delete() }
    }
    loadedTagServerId = null
    _tagSuggestions.value = emptyList()
  }

  private inline fun <reified T> readJsonFile(file: File, fallback: T): T {
    if (!file.exists()) return fallback
    return runCatching {
      json.decodeFromString<T>(file.readText(Charsets.UTF_8))
    }.getOrDefault(fallback)
  }

  private inline fun <reified T> writeJsonFile(file: File, value: T) {
    val tmp = File(file.parentFile, "${file.name}.tmp")
    runCatching {
      tmp.writeText(json.encodeToString(value), Charsets.UTF_8)
      if (!tmp.renameTo(file)) {
        file.writeText(json.encodeToString(value), Charsets.UTF_8)
        tmp.delete()
      }
    }
  }

  private fun sanitizeFileName(raw: String): String =
    raw.replace(Regex("""[^a-zA-Z0-9_-]"""), "_")

  companion object {
    private const val MAX_SEARCH_HISTORY = 30
    private const val MAX_RECENT_READS = 40
  }
}
