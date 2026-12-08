package com.ywhdr.lanreader.feature.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.PagingData
import androidx.paging.cachedIn
import androidx.paging.map
import com.ywhdr.lanreader.core.data.LrrRepository
import com.ywhdr.lanreader.core.model.ArchiveItem
import com.ywhdr.lanreader.core.model.SearchFilterState
import com.ywhdr.lanreader.core.model.SortBy
import com.ywhdr.lanreader.core.model.SortOrder
import com.ywhdr.lanreader.core.model.TagSuggestion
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
class SearchViewModel(
  val repository: LrrRepository,
) : ViewModel() {

  private val _inputText = MutableStateFlow("")
  val inputText: StateFlow<String> = _inputText.asStateFlow()

  private val _submittedQuery = MutableStateFlow("")
  val submittedQuery: StateFlow<String> = _submittedQuery.asStateFlow()

  private val _suggestions = MutableStateFlow<List<TagSuggestion>>(emptyList())
  val suggestions: StateFlow<List<TagSuggestion>> = _suggestions.asStateFlow()

  private val _filter = MutableStateFlow(SearchFilterState())
  val filter: StateFlow<SearchFilterState> = _filter.asStateFlow()

  val searchHistory: StateFlow<List<String>> = repository.localCacheRepository.searchHistory

  val results: Flow<PagingData<ArchiveItem>> = combine(
    repository.activeServer,
    _submittedQuery,
    _filter,
  ) { server, query, filterState ->
    Triple(server, query, filterState)
  }.flatMapLatest { (server, query, filterState) ->
    if (server == null || query.isBlank()) {
      flowOf(PagingData.empty())
    } else {
      repository.searchPager(filterState.copy(query = query))
    }
  }.cachedIn(viewModelScope)
    .combine(repository.progressOverrides) { pagingData, overrides ->
      if (overrides.isEmpty()) pagingData
      else pagingData.map { item ->
        val override = overrides[item.id] ?: return@map item
        item.copy(progress = override.first, isNew = override.second)
      }
    }

  fun onInputChanged(value: String) {
    _inputText.value = value
    val activeToken = extractActiveToken(value)
    _suggestions.value = if (activeToken.length >= 1) {
      repository.localCacheRepository.suggestTags(activeToken, limit = 16)
    } else {
      emptyList()
    }
  }

  fun applyTagSuggestion(tag: TagSuggestion) {
    val current = _inputText.value
    val lastComma = current.lastIndexOf(',')
    val prefix = if (lastComma >= 0) current.substring(0, lastComma + 1) + " " else ""
    val token = current.substring(lastComma + 1).trimStart()
    val isNegated = token.startsWith("-")
    val formatted = (if (isNegated) "-" else "") + tag.formattedForSearch()
    val updated = "$prefix$formatted, "
    _inputText.value = updated
    _suggestions.value = emptyList()
  }

  fun submitSearch(rawQuery: String = _inputText.value) {
    val cleaned = rawQuery.trim().trimEnd(',').trim()
    _inputText.value = cleaned
    _suggestions.value = emptyList()
    _submittedQuery.value = cleaned
    if (cleaned.isNotBlank()) {
      viewModelScope.launch {
        repository.localCacheRepository.recordSearchQuery(cleaned)
      }
    }
  }

  fun searchDirect(query: String) {
    _inputText.value = query
    submitSearch(query)
  }

  fun clearQuery() {
    _inputText.value = ""
    _submittedQuery.value = ""
    _suggestions.value = emptyList()
  }

  fun removeHistoryItem(query: String) {
    viewModelScope.launch {
      repository.localCacheRepository.removeSearchQuery(query)
    }
  }

  fun clearHistory() {
    viewModelScope.launch {
      repository.localCacheRepository.clearSearchHistory()
    }
  }

  fun toggleNewOnly() {
    _filter.update { it.copy(newOnly = !it.newOnly) }
  }

  fun toggleHideCompleted() {
    _filter.update { it.copy(hideCompleted = !it.hideCompleted) }
  }

  fun toggleGroupTanks() {
    _filter.update { it.copy(groupTankoubons = !it.groupTankoubons) }
  }

  fun toggleSort() {
    _filter.update {
      if (it.sortBy == SortBy.DateAdded) {
        it.copy(sortBy = SortBy.Title, sortOrder = SortOrder.Ascending)
      } else {
        it.copy(sortBy = SortBy.DateAdded, sortOrder = SortOrder.Descending)
      }
    }
  }

  private fun extractActiveToken(raw: String): String {
    val lastComma = raw.lastIndexOf(',')
    val segment = if (lastComma >= 0) raw.substring(lastComma + 1) else raw
    return segment.trim()
  }
}
