package com.ywhdr.lanreader.core.data

import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import com.ywhdr.lanreader.core.model.ArchiveItem
import com.ywhdr.lanreader.core.model.CategoryItem
import com.ywhdr.lanreader.core.model.RecentReadEntry
import com.ywhdr.lanreader.core.model.SearchFilterState
import com.ywhdr.lanreader.core.model.ServerInfo
import com.ywhdr.lanreader.core.model.ServerProfile
import com.ywhdr.lanreader.core.model.StampAnnotation
import com.ywhdr.lanreader.core.model.TagSuggestion
import com.ywhdr.lanreader.core.model.TankoubonDetail
import com.ywhdr.lanreader.core.network.LrrApiClient
import com.ywhdr.lanreader.core.network.MinionJobStatus
import com.ywhdr.lanreader.core.network.PageThumbGenResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class LrrRepository(
  val apiClient: LrrApiClient,
  val preferencesRepository: PreferencesRepository,
  val localCacheRepository: LocalCacheRepository,
  private val onActiveProfileUpdated: (ServerProfile?) -> Unit = {},
) {
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

  private val _activeServer = MutableStateFlow<ServerProfile?>(null)
  val activeServer: StateFlow<ServerProfile?> = _activeServer.asStateFlow()

  private val _serverInfo = MutableStateFlow<ServerInfo?>(null)
  val serverInfo: StateFlow<ServerInfo?> = _serverInfo.asStateFlow()

  private val _connectionError = MutableStateFlow<String?>(null)
  val connectionError: StateFlow<String?> = _connectionError.asStateFlow()

  private val _categories = MutableStateFlow<List<CategoryItem>>(emptyList())
  val categories: StateFlow<List<CategoryItem>> = _categories.asStateFlow()

  private val _bookmarkCategoryId = MutableStateFlow<String?>(null)
  val bookmarkCategoryId: StateFlow<String?> = _bookmarkCategoryId.asStateFlow()

  private val _bookmarkedIds = MutableStateFlow<Set<String>>(emptySet())
  val bookmarkedIds: StateFlow<Set<String>> = _bookmarkedIds.asStateFlow()

  // Lightweight in-memory progress overrides so cards update immediately after closing reader
  private val _progressOverrides = MutableStateFlow<Map<String, Pair<Int, Boolean>>>(emptyMap())
  val progressOverrides: StateFlow<Map<String, Pair<Int, Boolean>>> = _progressOverrides.asStateFlow()

  private val _isRefreshingServer = MutableStateFlow(false)
  val isRefreshingServer: StateFlow<Boolean> = _isRefreshingServer.asStateFlow()

  init {
    scope.launch {
      localCacheRepository.initialize()
    }
    scope.launch {
      preferencesRepository.activeServer.collectLatest { profile ->
        val changed = _activeServer.value?.id != profile?.id ||
          _activeServer.value?.baseUrl != profile?.baseUrl ||
          _activeServer.value?.apiKey != profile?.apiKey ||
          _activeServer.value?.customHeaders != profile?.customHeaders
        // Update OkHttp/ApiClient profile synchronously BEFORE exposing to UI collectors
        onActiveProfileUpdated(profile)
        _activeServer.value = profile
        if (profile != null && changed) {
          _progressOverrides.value = emptyMap()
          localCacheRepository.loadTagsForServer(profile.id)
          refreshServerState()
        } else if (profile == null) {
          _serverInfo.value = null
          _categories.value = emptyList()
          _bookmarkCategoryId.value = null
          _bookmarkedIds.value = emptySet()
          _connectionError.value = null
        }
      }
    }
  }

  suspend fun refreshServerState(): Result<ServerInfo> {
    val profile = _activeServer.value ?: return Result.failure(IllegalStateException("未配置服务器"))
    _isRefreshingServer.value = true
    return try {
      val infoResult = apiClient.getServerInfo()
      infoResult.onSuccess { info ->
        _serverInfo.value = info
        _connectionError.value = null
        refreshCategoriesAndBookmarks()
        if (localCacheRepository.tagSuggestions.value.isEmpty()) {
          scope.launch { refreshTagCache(profile.id, info.excludedNamespaces) }
        }
      }.onFailure { err ->
        _connectionError.value = err.message ?: "无法连接到服务器"
      }
      infoResult
    } finally {
      _isRefreshingServer.value = false
    }
  }

  suspend fun refreshCategoriesAndBookmarks() {
    val cats = apiClient.getCategories().getOrNull()
    if (cats != null) {
      val sorted = cats.sortedWith(
        compareByDescending<CategoryItem> { it.pinned }.thenBy { it.name.lowercase() }
      )
      _categories.value = sorted
    }

    val bookmarkId = apiClient.getBookmarkLink().getOrNull()
    _bookmarkCategoryId.value = bookmarkId
    syncBookmarkedIdSet(bookmarkId)
  }

  private fun syncBookmarkedIdSet(bookmarkCatId: String?) {
    if (bookmarkCatId.isNullOrBlank()) {
      _bookmarkedIds.value = emptySet()
      return
    }
    val category = _categories.value.firstOrNull { it.id == bookmarkCatId }
    _bookmarkedIds.value = category?.archiveIds?.toSet() ?: emptySet()
  }

  suspend fun bindBookmarkCategory(categoryId: String): Result<Unit> {
    return apiClient.setBookmarkLink(categoryId).onSuccess {
      _bookmarkCategoryId.value = categoryId
      refreshCategoriesAndBookmarks()
    }
  }

  suspend fun createAndBindBookmarkCategory(name: String): Result<String> {
    return apiClient.createCategory(name = name, pinned = true).fold(
      onSuccess = { newId ->
        apiClient.setBookmarkLink(newId).map {
          _bookmarkCategoryId.value = newId
          refreshCategoriesAndBookmarks()
          newId
        }
      },
      onFailure = { Result.failure(it) },
    )
  }

  suspend fun toggleBookmark(archiveId: String): Result<Boolean> {
    val catId = _bookmarkCategoryId.value
      ?: return Result.failure(IllegalStateException("服务器尚未绑定收藏分类，请先在「收藏」页绑定"))
    val currentlyBookmarked = _bookmarkedIds.value.contains(archiveId)

    // Optimistic update
    _bookmarkedIds.update { if (currentlyBookmarked) it - archiveId else it + archiveId }

    val result = if (currentlyBookmarked) {
      apiClient.removeFromCategory(catId, archiveId)
    } else {
      apiClient.addToCategory(catId, archiveId)
    }

    return result.fold(
      onSuccess = {
        // Keep category archive list in sync
        _categories.update { list ->
          list.map { cat ->
            if (cat.id != catId) cat
            else cat.copy(
              archiveIds = if (currentlyBookmarked) {
                cat.archiveIds - archiveId
              } else {
                (cat.archiveIds + archiveId).distinct()
              }
            )
          }
        }
        Result.success(!currentlyBookmarked)
      },
      onFailure = { err ->
        // Rollback optimistic change
        _bookmarkedIds.update { if (currentlyBookmarked) it + archiveId else it - archiveId }
        Result.failure(err)
      },
    )
  }

  suspend fun refreshTagCache(
    serverId: String? = _activeServer.value?.id,
    excludedNamespaces: List<String> = _serverInfo.value?.excludedNamespaces.orEmpty(),
  ): Result<List<TagSuggestion>> {
    val id = serverId ?: return Result.failure(IllegalStateException("未配置服务器"))
    val excluded = excludedNamespaces.map { it.lowercase() }.toSet()
    return apiClient.getTagStats().map { raw ->
      raw.filterNot { it.namespace.lowercase() in excluded }
    }.onSuccess { filtered ->
      localCacheRepository.saveTagsForServer(id, filtered)
    }
  }

  fun searchPager(filter: SearchFilterState): Flow<PagingData<ArchiveItem>> {
    val info = _serverInfo.value
    val pageSize = info?.archivesPerPage?.coerceIn(10, 200) ?: 50
    return Pager(
      config = PagingConfig(
        pageSize = pageSize,
        initialLoadSize = pageSize,
        prefetchDistance = (pageSize / 3).coerceAtLeast(6),
        enablePlaceholders = false,
      ),
      pagingSourceFactory = {
        ArchivePagingSource(
          apiClient = apiClient,
          filter = filter,
          serverInfoProvider = { _serverInfo.value },
        )
      },
    ).flow
  }

  suspend fun getRandomArchives(filter: SearchFilterState, count: Int = 5): Result<List<ArchiveItem>> =
    apiClient.getRandomArchives(filter = filter, count = count, serverInfo = _serverInfo.value)

  suspend fun getArchiveMetadata(id: String): Result<ArchiveItem> = apiClient.getArchiveMetadata(id)

  suspend fun getArchiveCategories(id: String): Result<List<CategoryItem>> = apiClient.getArchiveCategories(id)

  suspend fun getArchiveFiles(id: String, force: Boolean = false): Result<List<String>> =
    apiClient.getArchiveFiles(id, force)

  suspend fun generatePageThumbnails(id: String): PageThumbGenResult =
    apiClient.generatePageThumbnails(id)

  suspend fun getMinionStatus(jobId: Int): Result<MinionJobStatus> =
    apiClient.getMinionStatus(jobId)

  suspend fun getTankoubonFull(id: String): Result<TankoubonDetail> =
    apiClient.getTankoubonFull(id)

  suspend fun getPageStamps(archiveId: String, zeroBasedPage: Int): Result<List<StampAnnotation>> =
    apiClient.getPageStamps(archiveId, zeroBasedPage)

  suspend fun syncProgress(
    id: String,
    title: String,
    zeroBasedPage: Int,
    pageCount: Int,
    isTankoubon: Boolean,
  ) {
    _progressOverrides.update { it + (id to (zeroBasedPage to false)) }
    val serverId = _activeServer.value?.id
    if (serverId != null) {
      localCacheRepository.recordRecentRead(
        RecentReadEntry(
          serverId = serverId,
          archiveId = id,
          title = title,
          currentPage = zeroBasedPage,
          pageCount = pageCount,
          isTankoubon = isTankoubon,
          updatedAtMillis = System.currentTimeMillis(),
        )
      )
    }

    val info = _serverInfo.value
    val apiKey = _activeServer.value?.apiKey.orEmpty()
    if (info == null || info.canSyncProgress(apiKey)) {
      apiClient.updateProgress(id = id, zeroBasedPage = zeroBasedPage, isTankoubon = isTankoubon)
    }
  }

  suspend fun clearNewFlag(id: String) {
    _progressOverrides.update { map ->
      val currentPage = map[id]?.first ?: 0
      map + (id to (currentPage to false))
    }
    apiClient.clearNewFlag(id)
  }

  fun thumbnailUrl(
    id: String,
    isTankoubon: Boolean = id.startsWith("TANK_"),
    zeroBasedPage: Int? = null,
    noFallback: Boolean = true,
  ): String? = apiClient.buildThumbnailUrl(
    id = id,
    isTankoubon = isTankoubon,
    zeroBasedPage = zeroBasedPage,
    noFallback = noFallback,
  )
}
