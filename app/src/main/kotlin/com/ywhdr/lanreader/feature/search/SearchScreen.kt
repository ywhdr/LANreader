package com.ywhdr.lanreader.feature.search

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.LocalOffer
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.DockedSearchBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SearchBarDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.dp
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.paging.compose.itemContentType
import androidx.paging.compose.itemKey
import com.ywhdr.lanreader.core.model.ArchiveItem
import com.ywhdr.lanreader.core.model.SortBy
import com.ywhdr.lanreader.core.ui.ArchiveGridCard
import com.ywhdr.lanreader.core.ui.EmptyStateView
import com.ywhdr.lanreader.core.ui.ErrorStateView
import com.ywhdr.lanreader.core.ui.LoadingStateView
import com.ywhdr.lanreader.core.ui.NoServerConfiguredView
import com.ywhdr.lanreader.core.ui.PagingFooterItem
import com.ywhdr.lanreader.core.ui.rememberScrollBarNestedScrollConnection

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchScreen(
  viewModel: SearchViewModel,
  initialQuery: String?,
  onInitialQueryConsumed: () -> Unit,
  onOpenArchive: (ArchiveItem, String) -> Unit,
  onOpenSettings: () -> Unit,
  pagingItems: LazyPagingItems<ArchiveItem> = viewModel.results.collectAsLazyPagingItems(),
  resultsGridState: LazyGridState = rememberLazyGridState(),
  historyListState: LazyListState = rememberLazyListState(),
  isChromeVisible: Boolean = true,
  onChromeVisibilityChange: (Boolean) -> Unit = {},
  scrollToTopTick: Int = 0,
  modifier: Modifier = Modifier,
) {
  val activeServer by viewModel.repository.activeServer.collectAsState()
  val bookmarkedIds by viewModel.repository.bookmarkedIds.collectAsState()
  val progressOverrides by viewModel.repository.progressOverrides.collectAsState()
  val inputText by viewModel.inputText.collectAsState()
  val submittedQuery by viewModel.submittedQuery.collectAsState()
  val suggestions by viewModel.suggestions.collectAsState()
  val history by viewModel.searchHistory.collectAsState()
  val filter by viewModel.filter.collectAsState()

  var searchExpanded by rememberSaveable { mutableStateOf(false) }

  val showingResults = submittedQuery.isNotBlank()
  val hasScrollableList = activeServer != null && !searchExpanded && if (showingResults) {
    pagingItems.itemCount > 0
  } else {
    history.isNotEmpty()
  }
  val isAtTop by remember(showingResults, resultsGridState, historyListState) {
    derivedStateOf {
      if (showingResults) !resultsGridState.canScrollBackward else !historyListState.canScrollBackward
    }
  }

  val scrollBarConnection = rememberScrollBarNestedScrollConnection(
    enabled = hasScrollableList,
    isVisible = isChromeVisible,
    canScrollBackward = {
      if (showingResults) resultsGridState.canScrollBackward else historyListState.canScrollBackward
    },
    canScrollForward = {
      if (showingResults) resultsGridState.canScrollForward else historyListState.canScrollForward
    },
    onVisibilityChange = onChromeVisibilityChange,
  )

  LaunchedEffect(isAtTop) {
    if (isAtTop) {
      onChromeVisibilityChange(true)
    }
  }

  var previousExpanded by remember { mutableStateOf(searchExpanded) }
  var previousQuery by remember { mutableStateOf(submittedQuery) }
  LaunchedEffect(searchExpanded, submittedQuery) {
    if (searchExpanded != previousExpanded || submittedQuery != previousQuery) {
      previousExpanded = searchExpanded
      previousQuery = submittedQuery
      onChromeVisibilityChange(true)
    }
  }

  LaunchedEffect(scrollToTopTick) {
    if (scrollToTopTick > 0) {
      onChromeVisibilityChange(true)
      if (showingResults) {
        resultsGridState.animateScrollToItem(0)
      } else {
        historyListState.animateScrollToItem(0)
      }
    }
  }

  LaunchedEffect(initialQuery) {
    if (!initialQuery.isNullOrBlank()) {
      searchExpanded = false
      onChromeVisibilityChange(true)
      viewModel.searchDirect(initialQuery)
      onInitialQueryConsumed()
    }
  }

  Scaffold(
    modifier = modifier.nestedScroll(scrollBarConnection),
  ) { innerPadding ->
    if (activeServer == null) {
      NoServerConfiguredView(
        onConfigureClick = onOpenSettings,
        modifier = Modifier.padding(innerPadding),
      )
      return@Scaffold
    }

    val topPadding = innerPadding.calculateTopPadding()
    val bottomPadding = innerPadding.calculateBottomPadding()

    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(top = topPadding),
    ) {
      AnimatedVisibility(
        visible = isChromeVisible || searchExpanded,
        enter = expandVertically(expandFrom = Alignment.Top) + fadeIn(),
        exit = shrinkVertically(shrinkTowards = Alignment.Top) + fadeOut(),
      ) {
        Column {
          DockedSearchBar(
            inputField = {
              SearchBarDefaults.InputField(
                query = inputText,
                onQueryChange = {
                  viewModel.onInputChanged(it)
                  if (!searchExpanded) searchExpanded = true
                },
                onSearch = {
                  searchExpanded = false
                  viewModel.submitSearch(it)
                },
                expanded = searchExpanded,
                onExpandedChange = { searchExpanded = it },
                placeholder = { Text("搜索标题或标签（如 artist:foo, -tag）") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                  if (inputText.isNotEmpty()) {
                    IconButton(onClick = { viewModel.clearQuery() }) {
                      Icon(Icons.Rounded.Close, contentDescription = "清除")
                    }
                  }
                },
              )
            },
            expanded = searchExpanded,
            onExpandedChange = { searchExpanded = it },
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 16.dp, vertical = 10.dp),
          ) {
            if (suggestions.isNotEmpty()) {
              LazyColumn(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(vertical = 4.dp),
              ) {
                items(suggestions, key = { "${it.namespace}:${it.text}" }) { tag ->
                  ListItem(
                    headlineContent = { Text(tag.fullTag) },
                    leadingContent = {
                      Icon(
                        Icons.Rounded.LocalOffer,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                      )
                    },
                    trailingContent = {
                      Text(
                        text = "${tag.weight}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                      )
                    },
                    modifier = Modifier.clickable { viewModel.applyTagSuggestion(tag) },
                  )
                }
              }
            } else if (history.isNotEmpty()) {
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text("搜索历史", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                TextButton(onClick = viewModel::clearHistory) {
                  Icon(Icons.Rounded.DeleteSweep, contentDescription = null, modifier = Modifier.size(16.dp))
                  Spacer(Modifier.width(4.dp))
                  Text("清空")
                }
              }
              LazyColumn {
                items(history, key = { it }) { item ->
                  ListItem(
                    headlineContent = { Text(item) },
                    leadingContent = { Icon(Icons.Rounded.History, contentDescription = null) },
                    trailingContent = {
                      IconButton(onClick = { viewModel.removeHistoryItem(item) }) {
                        Icon(Icons.Rounded.Close, contentDescription = "删除")
                      }
                    },
                    modifier = Modifier.clickable {
                      searchExpanded = false
                      viewModel.searchDirect(item)
                    },
                  )
                }
              }
            } else {
              Text(
                text = "输入关键词或标签开始搜索，支持多标签逗号分隔、-排除标签、\"精确匹配\"$",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(16.dp),
              )
            }
          }

          // Quick filter chips
          LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            item {
              FilterChip(
                selected = filter.sortBy == SortBy.Title,
                onClick = viewModel::toggleSort,
                label = { Text(if (filter.sortBy == SortBy.DateAdded) "按时间" else "按标题") },
                leadingIcon = { Icon(Icons.AutoMirrored.Rounded.Sort, contentDescription = null, modifier = Modifier.size(16.dp)) },
              )
            }
            item {
              FilterChip(
                selected = filter.newOnly,
                onClick = viewModel::toggleNewOnly,
                label = { Text("仅未读") },
              )
            }
            item {
              FilterChip(
                selected = filter.hideCompleted,
                onClick = viewModel::toggleHideCompleted,
                label = { Text("隐藏已读完") },
              )
            }
            item {
              FilterChip(
                selected = filter.groupTankoubons,
                onClick = viewModel::toggleGroupTanks,
                label = { Text("聚合单行本") },
              )
            }
          }

          HorizontalDivider(modifier = Modifier.padding(top = 4.dp))
        }
      }

      if (submittedQuery.isBlank()) {
        if (history.isNotEmpty()) {
          Column(modifier = Modifier.fillMaxSize()) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text("最近搜索", style = MaterialTheme.typography.titleSmall)
              TextButton(onClick = viewModel::clearHistory) {
                Text("清空")
              }
            }
            LazyColumn(
              state = historyListState,
              contentPadding = PaddingValues(bottom = bottomPadding + 12.dp),
            ) {
              items(history, key = { "main_$it" }) { query ->
                ListItem(
                  headlineContent = { Text(query) },
                  leadingContent = { Icon(Icons.Rounded.History, contentDescription = null) },
                  trailingContent = {
                    IconButton(onClick = { viewModel.removeHistoryItem(query) }) {
                      Icon(Icons.Rounded.Close, contentDescription = "移除")
                    }
                  },
                  modifier = Modifier.clickable { viewModel.searchDirect(query) },
                )
              }
            }
          }
        } else {
          EmptyStateView(
            title = "全库实时搜索",
            subtitle = "直连 LANraragi 服务端索引，输入关键词或 namespace:tag 即刻检索",
            icon = Icons.Rounded.Search,
          )
        }
      } else {
        val refreshState = pagingItems.loadState.refresh
        when {
          refreshState is LoadState.Loading && pagingItems.itemCount == 0 -> {
            LoadingStateView("正在搜索…")
          }
          refreshState is LoadState.Error && pagingItems.itemCount == 0 -> {
            ErrorStateView(
              message = refreshState.error.message ?: "搜索失败",
              onRetry = { pagingItems.retry() },
            )
          }
          else -> {
            if (pagingItems.itemCount == 0 && refreshState is LoadState.NotLoading) {
              EmptyStateView(
                title = "未找到匹配结果",
                subtitle = "尝试更换关键词或检查搜索语法",
                icon = Icons.Rounded.Search,
              )
            } else {
              LazyVerticalGrid(
                state = resultsGridState,
                columns = GridCells.Adaptive(minSize = 148.dp),
                contentPadding = PaddingValues(
                  start = 12.dp,
                  end = 12.dp,
                  top = 12.dp,
                  bottom = bottomPadding + 12.dp,
                ),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize(),
              ) {
                items(
                  count = pagingItems.itemCount,
                  key = pagingItems.itemKey { it.id },
                  contentType = pagingItems.itemContentType { "search_grid" },
                ) { index ->
                  val rawItem = pagingItems[index] ?: return@items
                  val item = progressOverrides[rawItem.id]?.let { (prog, isNew) ->
                    rawItem.copy(progress = prog, isNew = isNew)
                  } ?: rawItem
                  val thumbUrl = remember(item.id, item.isTankoubon, activeServer?.baseUrl) {
                    viewModel.repository.thumbnailUrl(item.id, item.isTankoubon)
                  }
                  val transitionKey = "search_${item.id}"
                  ArchiveGridCard(
                    item = item,
                    thumbnailUrl = thumbUrl,
                    isBookmarked = item.id in bookmarkedIds,
                    sharedTransitionKey = transitionKey,
                    onClick = remember(item.id, item.title, item.pageCount, item.progress, item.isNew) {
                      { onOpenArchive(item, transitionKey) }
                    },
                  )
                }

                val appendState = pagingItems.loadState.append
                if (appendState is LoadState.Loading || appendState is LoadState.Error) {
                  item(span = { GridItemSpan(maxLineSpan) }) {
                    PagingFooterItem(
                      isLoading = appendState is LoadState.Loading,
                      errorMessage = (appendState as? LoadState.Error)?.error?.message,
                      onRetry = { pagingItems.retry() },
                    )
                  }
                }
              }
            }
          }
        }
      }
    }
  }
}
