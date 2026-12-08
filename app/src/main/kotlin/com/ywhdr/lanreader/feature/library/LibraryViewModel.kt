package com.ywhdr.lanreader.feature.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.PagingData
import androidx.paging.cachedIn
import androidx.paging.map
import com.ywhdr.lanreader.core.data.LrrRepository
import com.ywhdr.lanreader.core.model.ArchiveItem
import com.ywhdr.lanreader.core.model.LibraryLayoutMode
import com.ywhdr.lanreader.core.model.SearchFilterState
import com.ywhdr.lanreader.core.model.SortBy
import com.ywhdr.lanreader.core.model.SortOrder
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class LibraryViewModel(
  val repository: LrrRepository,
) : ViewModel() {

  private val _filter = MutableStateFlow(SearchFilterState())
  val filter: StateFlow<SearchFilterState> = _filter.asStateFlow()

  private val refreshNonce = MutableStateFlow(0)

  private val _randomResult = MutableStateFlow<List<ArchiveItem>>(emptyList())
  val randomResult: StateFlow<List<ArchiveItem>> = _randomResult.asStateFlow()

  private val _isLoadingRandom = MutableStateFlow(false)
  val isLoadingRandom: StateFlow<Boolean> = _isLoadingRandom.asStateFlow()

  private val _snackbarMessage = MutableStateFlow<String?>(null)
  val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

  init {
    viewModelScope.launch {
      repository.preferencesRepository.appPreferences.collect { prefs ->
        _filter.update { current ->
          current.copy(
            sortBy = prefs.sortBy,
            sortOrder = prefs.sortOrder,
            groupTankoubons = prefs.groupTankoubons,
          )
        }
      }
    }
  }

  val archives: Flow<PagingData<ArchiveItem>> = combine(
    repository.activeServer,
    repository.serverInfo,
    _filter,
    refreshNonce,
  ) { server, _, filterState, _ ->
    server to filterState
  }.flatMapLatest { (server, filterState) ->
    if (server == null) {
      flowOf(PagingData.empty())
    } else {
      repository.searchPager(filterState)
    }
  }.cachedIn(viewModelScope)
    .combine(repository.progressOverrides) { pagingData, overrides ->
      if (overrides.isEmpty()) pagingData
      else pagingData.map { item ->
        val override = overrides[item.id] ?: return@map item
        item.copy(progress = override.first, isNew = override.second)
      }
    }

  fun selectCategory(categoryId: String) {
    _filter.update { it.copy(categoryId = categoryId) }
  }

  fun updateSort(sortBy: SortBy, sortOrder: SortOrder) {
    _filter.update { it.copy(sortBy = sortBy, sortOrder = sortOrder) }
    viewModelScope.launch {
      repository.preferencesRepository.updatePreferences {
        it.copy(sortBy = sortBy, sortOrder = sortOrder)
      }
    }
  }

  fun toggleNewOnly(enabled: Boolean) {
    _filter.update { it.copy(newOnly = enabled) }
  }

  fun toggleUntaggedOnly(enabled: Boolean) {
    _filter.update { it.copy(untaggedOnly = enabled) }
  }

  fun toggleHideCompleted(enabled: Boolean) {
    _filter.update { it.copy(hideCompleted = enabled) }
  }

  fun toggleGroupTankoubons(enabled: Boolean) {
    _filter.update { it.copy(groupTankoubons = enabled) }
    viewModelScope.launch {
      repository.preferencesRepository.updatePreferences { it.copy(groupTankoubons = enabled) }
    }
  }

  fun toggleLayoutMode(current: LibraryLayoutMode) {
    val next = if (current == LibraryLayoutMode.Grid) LibraryLayoutMode.List else LibraryLayoutMode.Grid
    viewModelScope.launch {
      repository.preferencesRepository.updatePreferences { it.copy(libraryLayout = next) }
    }
  }

  fun refresh() {
    viewModelScope.launch {
      repository.refreshServerState()
      refreshNonce.update { it + 1 }
    }
  }

  fun fetchRandomPicks(count: Int = 8) {
    viewModelScope.launch {
      _isLoadingRandom.value = true
      repository.getRandomArchives(_filter.value, count = count)
        .onSuccess { list -> _randomResult.value = list }
        .onFailure { err -> _snackbarMessage.value = err.message ?: "随机获取失败" }
      _isLoadingRandom.value = false
    }
  }

  fun clearRandomPicks() {
    _randomResult.value = emptyList()
  }

  fun toggleBookmark(archiveId: String) {
    viewModelScope.launch {
      repository.toggleBookmark(archiveId).onFailure { err ->
        _snackbarMessage.value = err.message
      }
    }
  }

  fun consumeSnackbar() {
    _snackbarMessage.value = null
  }
}
