package com.ywhdr.lanreader.feature.bookmarks

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.PagingData
import androidx.paging.cachedIn
import androidx.paging.map
import com.ywhdr.lanreader.core.data.LrrRepository
import com.ywhdr.lanreader.core.model.ArchiveItem
import com.ywhdr.lanreader.core.model.RecentReadEntry
import com.ywhdr.lanreader.core.model.SearchFilterState
import com.ywhdr.lanreader.core.model.SortBy
import com.ywhdr.lanreader.core.model.SortOrder
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class BookmarksViewModel(
  val repository: LrrRepository,
) : ViewModel() {

  private val refreshNonce = MutableStateFlow(0)

  private val _isBinding = MutableStateFlow(false)
  val isBinding: StateFlow<Boolean> = _isBinding.asStateFlow()

  private val _message = MutableStateFlow<String?>(null)
  val message: StateFlow<String?> = _message.asStateFlow()

  val recentReadsForCurrentServer: StateFlow<List<RecentReadEntry>> = combine(
    repository.activeServer,
    repository.localCacheRepository.recentReads,
  ) { server, allRecents ->
    if (server == null) emptyList()
    else allRecents.filter { it.serverId == server.id }
  }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val bookmarkedArchives: Flow<PagingData<ArchiveItem>> = combine(
    repository.activeServer,
    repository.bookmarkCategoryId,
    refreshNonce,
  ) { server, catId, _ ->
    server to catId
  }.flatMapLatest { (server, catId) ->
    if (server == null || catId.isNullOrBlank()) {
      flowOf(PagingData.empty())
    } else {
      repository.searchPager(
        SearchFilterState(
          categoryId = catId,
          sortBy = SortBy.DateAdded,
          sortOrder = SortOrder.Descending,
          groupTankoubons = true,
        )
      )
    }
  }.cachedIn(viewModelScope)
    .combine(repository.progressOverrides) { pagingData, overrides ->
      if (overrides.isEmpty()) pagingData
      else pagingData.map { item ->
        val override = overrides[item.id] ?: return@map item
        item.copy(progress = override.first, isNew = override.second)
      }
    }

  fun refresh() {
    viewModelScope.launch {
      repository.refreshCategoriesAndBookmarks()
      refreshNonce.update { it + 1 }
    }
  }

  fun bindExistingCategory(categoryId: String) {
    viewModelScope.launch {
      _isBinding.value = true
      repository.bindBookmarkCategory(categoryId)
        .onSuccess {
          _message.value = "已绑定云端收藏分类"
          refreshNonce.update { it + 1 }
        }
        .onFailure { err -> _message.value = err.message ?: "绑定失败（需要管理员 API Key）" }
      _isBinding.value = false
    }
  }

  fun createAndBindBookmarkCategory(name: String) {
    val trimmed = name.trim()
    if (trimmed.isEmpty()) return
    viewModelScope.launch {
      _isBinding.value = true
      repository.createAndBindBookmarkCategory(trimmed)
        .onSuccess {
          _message.value = "已创建并绑定收藏分类「$trimmed」"
          refreshNonce.update { it + 1 }
        }
        .onFailure { err -> _message.value = err.message ?: "创建失败（需要管理员 API Key）" }
      _isBinding.value = false
    }
  }

  fun consumeMessage() {
    _message.value = null
  }
}
