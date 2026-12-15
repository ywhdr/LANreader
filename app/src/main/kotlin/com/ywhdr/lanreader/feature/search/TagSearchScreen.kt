package com.ywhdr.lanreader.feature.search

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.LoadState
import androidx.paging.PagingData
import androidx.paging.cachedIn
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.paging.compose.itemContentType
import androidx.paging.compose.itemKey
import com.ywhdr.lanreader.core.data.LrrRepository
import com.ywhdr.lanreader.core.model.ArchiveItem
import com.ywhdr.lanreader.core.model.SearchFilterState
import com.ywhdr.lanreader.core.ui.ArchiveGridCard
import com.ywhdr.lanreader.core.ui.EmptyStateView
import com.ywhdr.lanreader.core.ui.ErrorStateView
import com.ywhdr.lanreader.core.ui.LoadingStateView
import com.ywhdr.lanreader.core.ui.PagingFooterItem
import kotlinx.coroutines.flow.Flow

class TagSearchViewModel(
  val repository: LrrRepository,
  val query: String,
) : ViewModel() {
  val results: Flow<PagingData<ArchiveItem>> = repository
    .searchPager(SearchFilterState(query = query))
    .cachedIn(viewModelScope)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TagSearchScreen(
  viewModel: TagSearchViewModel,
  onBack: () -> Unit,
  onOpenArchive: (ArchiveItem, String) -> Unit,
  pagingItems: LazyPagingItems<ArchiveItem> = viewModel.results.collectAsLazyPagingItems(),
  gridState: LazyGridState = rememberLazyGridState(),
  modifier: Modifier = Modifier,
) {
  val activeServer by viewModel.repository.activeServer.collectAsState()
  val bookmarkedIds by viewModel.repository.bookmarkedIds.collectAsState()
  val progressOverrides by viewModel.repository.progressOverrides.collectAsState()
  val scrollBehavior = TopAppBarDefaults.enterAlwaysScrollBehavior()
  val displayTitle = remember(viewModel.query) {
    viewModel.query.trim().removeSuffix("$").trim('"')
  }

  Scaffold(
    modifier = modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
    topBar = {
      TopAppBar(
        scrollBehavior = scrollBehavior,
        title = {
          Text(
            text = displayTitle,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        },
        navigationIcon = {
          IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回")
          }
        },
      )
    },
  ) { innerPadding ->
    val refreshState = pagingItems.loadState.refresh
    when {
      refreshState is LoadState.Loading && pagingItems.itemCount == 0 -> {
        LoadingStateView("正在搜索标签…", modifier = Modifier.padding(innerPadding))
      }
      refreshState is LoadState.Error && pagingItems.itemCount == 0 -> {
        ErrorStateView(
          message = refreshState.error.message ?: "搜索失败",
          onRetry = { pagingItems.retry() },
          modifier = Modifier.padding(innerPadding),
        )
      }
      pagingItems.itemCount == 0 && refreshState is LoadState.NotLoading -> {
        EmptyStateView(
          title = "未找到匹配结果",
          subtitle = "该标签下暂无其他归档",
          icon = Icons.Rounded.Search,
          modifier = Modifier.padding(innerPadding),
        )
      }
      else -> {
        LazyVerticalGrid(
          state = gridState,
          columns = GridCells.Adaptive(minSize = 148.dp),
          contentPadding = PaddingValues(
            start = 12.dp,
            end = 12.dp,
            top = 8.dp,
            bottom = innerPadding.calculateBottomPadding() + 12.dp,
          ),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
          modifier = Modifier
            .fillMaxSize()
            .padding(top = innerPadding.calculateTopPadding()),
        ) {
          items(
            count = pagingItems.itemCount,
            key = pagingItems.itemKey { it.id },
            contentType = pagingItems.itemContentType { "tag_search_grid" },
          ) { index ->
            val rawItem = pagingItems[index] ?: return@items
            val item = progressOverrides[rawItem.id]?.let { (prog, isNew) ->
              rawItem.copy(progress = prog, isNew = isNew)
            } ?: rawItem
            val thumbUrl = remember(item.id, item.isTankoubon, activeServer?.baseUrl) {
              viewModel.repository.thumbnailUrl(item.id, item.isTankoubon)
            }
            val transitionKey = "tag_${viewModel.query}_${item.id}"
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
