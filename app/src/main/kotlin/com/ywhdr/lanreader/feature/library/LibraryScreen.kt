package com.ywhdr.lanreader.feature.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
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
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarState
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.paging.compose.itemContentType
import androidx.paging.compose.itemKey
import com.ywhdr.lanreader.core.model.AppPreferences
import com.ywhdr.lanreader.core.model.ArchiveItem
import com.ywhdr.lanreader.core.model.CategoryItem
import com.ywhdr.lanreader.core.model.LibraryLayoutMode
import com.ywhdr.lanreader.core.model.SearchFilterState
import com.ywhdr.lanreader.core.model.SortBy
import com.ywhdr.lanreader.core.model.SortOrder
import com.ywhdr.lanreader.core.ui.ArchiveGridCard
import com.ywhdr.lanreader.core.ui.ArchiveListRow
import com.ywhdr.lanreader.core.ui.EmptyStateView
import com.ywhdr.lanreader.core.ui.ErrorStateView
import com.ywhdr.lanreader.core.ui.LoadingStateView
import com.ywhdr.lanreader.core.ui.NoServerConfiguredView
import com.ywhdr.lanreader.core.ui.PagingFooterItem
import com.ywhdr.lanreader.core.ui.rememberScrollBarNestedScrollConnection

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
  viewModel: LibraryViewModel,
  onOpenArchive: (ArchiveItem, String) -> Unit,
  onOpenSettings: () -> Unit,
  pagingItems: LazyPagingItems<ArchiveItem> = viewModel.archives.collectAsLazyPagingItems(),
  gridState: LazyGridState = rememberLazyGridState(),
  listState: LazyListState = rememberLazyListState(),
  topAppBarState: TopAppBarState = rememberTopAppBarState(),
  isChromeVisible: Boolean = true,
  onChromeVisibilityChange: (Boolean) -> Unit = {},
  scrollToTopTick: Int = 0,
  modifier: Modifier = Modifier,
) {
  val activeServer by viewModel.repository.activeServer.collectAsState()
  val serverInfo by viewModel.repository.serverInfo.collectAsState()
  val categories by viewModel.repository.categories.collectAsState()
  val bookmarkedIds by viewModel.repository.bookmarkedIds.collectAsState()
  val progressOverrides by viewModel.repository.progressOverrides.collectAsState()
  val prefs by viewModel.repository.preferencesRepository.appPreferences.collectAsState(initial = AppPreferences())
  val filter by viewModel.filter.collectAsState()
  val randomResult by viewModel.randomResult.collectAsState()
  val isLoadingRandom by viewModel.isLoadingRandom.collectAsState()
  val snackbarMsg by viewModel.snackbarMessage.collectAsState()

  val snackbarHostState = remember { SnackbarHostState() }
  val scrollBehavior = TopAppBarDefaults.enterAlwaysScrollBehavior(topAppBarState)

  var showFilterSheet by remember { mutableStateOf(false) }
  var showRandomSheet by remember { mutableStateOf(false) }

  val isGrid = prefs.libraryLayout == LibraryLayoutMode.Grid
  val hasScrollableList = activeServer != null && pagingItems.itemCount > 0 && !showFilterSheet && !showRandomSheet
  val isAtTop by remember(isGrid, gridState, listState) {
    derivedStateOf {
      if (isGrid) !gridState.canScrollBackward else !listState.canScrollBackward
    }
  }

  val bottomBarScrollConnection = rememberScrollBarNestedScrollConnection(
    enabled = hasScrollableList,
    isVisible = isChromeVisible,
    canScrollBackward = { if (isGrid) gridState.canScrollBackward else listState.canScrollBackward },
    canScrollForward = { if (isGrid) gridState.canScrollForward else listState.canScrollForward },
    onVisibilityChange = onChromeVisibilityChange,
  )

  LaunchedEffect(isAtTop) {
    if (isAtTop) {
      onChromeVisibilityChange(true)
    }
  }

  var previousFilter by remember { mutableStateOf(filter) }
  var previousLayout by remember { mutableStateOf(prefs.libraryLayout) }
  LaunchedEffect(filter, prefs.libraryLayout) {
    if (filter != previousFilter || prefs.libraryLayout != previousLayout) {
      previousFilter = filter
      previousLayout = prefs.libraryLayout
      topAppBarState.heightOffset = 0f
      onChromeVisibilityChange(true)
    }
  }

  LaunchedEffect(scrollToTopTick) {
    if (scrollToTopTick > 0) {
      topAppBarState.heightOffset = 0f
      onChromeVisibilityChange(true)
      if (isGrid) {
        gridState.animateScrollToItem(0)
      } else {
        listState.animateScrollToItem(0)
      }
    }
  }

  LaunchedEffect(snackbarMsg) {
    snackbarMsg?.let {
      snackbarHostState.showSnackbar(it)
      viewModel.consumeSnackbar()
    }
  }

  Scaffold(
    modifier = modifier
      .nestedScroll(scrollBehavior.nestedScrollConnection)
      .nestedScroll(bottomBarScrollConnection),
    snackbarHost = { SnackbarHost(snackbarHostState) },
    topBar = {
      TopAppBar(
        scrollBehavior = scrollBehavior,
        title = {
          Column {
            Text(
              text = serverInfo?.name?.ifBlank { activeServer?.name } ?: activeServer?.name ?: "LANreader",
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            if (serverInfo != null) {
              Text(
                text = "LANraragi v${serverInfo!!.version}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        },
        actions = {
          if (activeServer != null) {
            IconButton(
              onClick = {
                showRandomSheet = true
                viewModel.fetchRandomPicks()
              },
            ) {
              Icon(Icons.Rounded.Shuffle, contentDescription = "随机推荐")
            }
            IconButton(onClick = { viewModel.toggleLayoutMode(prefs.libraryLayout) }) {
              Icon(
                imageVector = if (prefs.libraryLayout == LibraryLayoutMode.Grid) {
                  Icons.AutoMirrored.Rounded.ViewList
                } else {
                  Icons.Rounded.GridView
                },
                contentDescription = "切换视图",
              )
            }
            IconButton(onClick = { showFilterSheet = true }) {
              Icon(Icons.Rounded.FilterList, contentDescription = "排序与筛选")
            }
          }
        },
      )
    },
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
    val isRefreshing = pagingItems.loadState.refresh is LoadState.Loading
    val refreshState = pagingItems.loadState.refresh

    PullToRefreshBox(
      isRefreshing = isRefreshing && pagingItems.itemCount > 0,
      onRefresh = {
        viewModel.refresh()
        pagingItems.refresh()
      },
      modifier = Modifier
        .fillMaxSize()
        .padding(top = topPadding),
    ) {
      when {
        refreshState is LoadState.Loading && pagingItems.itemCount == 0 -> {
          Column(modifier = Modifier.fillMaxSize().padding(bottom = bottomPadding)) {
            if (categories.isNotEmpty()) {
              CategoryFilterStrip(
                categories = categories,
                selectedCategoryId = filter.categoryId,
                onSelectCategory = viewModel::selectCategory,
              )
            }
            LoadingStateView("正在拉取书库…")
          }
        }
        refreshState is LoadState.Error && pagingItems.itemCount == 0 -> {
          val detail = refreshState.error.message?.takeIf { it.isNotBlank() }
            ?: "无法加载书库 (${refreshState.error::class.simpleName})"
          Column(modifier = Modifier.fillMaxSize().padding(bottom = bottomPadding)) {
            if (categories.isNotEmpty()) {
              CategoryFilterStrip(
                categories = categories,
                selectedCategoryId = filter.categoryId,
                onSelectCategory = viewModel::selectCategory,
              )
            }
            ErrorStateView(
              message = detail,
              onRetry = { pagingItems.retry() },
            )
          }
        }
        else -> {
          if (pagingItems.itemCount == 0 && refreshState is LoadState.NotLoading) {
            Column(modifier = Modifier.fillMaxSize().padding(bottom = bottomPadding)) {
              if (categories.isNotEmpty()) {
                CategoryFilterStrip(
                  categories = categories,
                  selectedCategoryId = filter.categoryId,
                  onSelectCategory = viewModel::selectCategory,
                )
              }
              EmptyStateView(
                title = "当前筛选下没有漫画",
                subtitle = "试试切换分类或放宽筛选条件",
              )
            }
          } else if (isGrid) {
            val columns = if (prefs.gridColumns > 0) {
              GridCells.Fixed(prefs.gridColumns)
            } else {
              GridCells.Adaptive(minSize = 148.dp)
            }
            LazyVerticalGrid(
              state = gridState,
              columns = columns,
              contentPadding = PaddingValues(
                start = 12.dp,
                end = 12.dp,
                top = 4.dp,
                bottom = bottomPadding + 12.dp,
              ),
              horizontalArrangement = Arrangement.spacedBy(10.dp),
              verticalArrangement = Arrangement.spacedBy(10.dp),
              modifier = Modifier.fillMaxSize(),
            ) {
              if (categories.isNotEmpty()) {
                item(
                  key = "category_strip",
                  span = { GridItemSpan(maxLineSpan) },
                  contentType = "category_strip",
                ) {
                  CategoryFilterStrip(
                    categories = categories,
                    selectedCategoryId = filter.categoryId,
                    onSelectCategory = viewModel::selectCategory,
                    horizontalPadding = 4.dp,
                  )
                }
              }

              items(
                count = pagingItems.itemCount,
                key = pagingItems.itemKey { it.id },
                contentType = pagingItems.itemContentType { "archive_grid" },
              ) { index ->
                val rawItem = pagingItems[index] ?: return@items
                val item = progressOverrides[rawItem.id]?.let { (prog, isNew) ->
                  rawItem.copy(progress = prog, isNew = isNew)
                } ?: rawItem
                val thumbUrl = remember(item.id, item.isTankoubon, activeServer?.baseUrl) {
                  viewModel.repository.thumbnailUrl(item.id, item.isTankoubon)
                }
                val transitionKey = "lib_${item.id}"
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
          } else {
            LazyColumn(
              state = listState,
              contentPadding = PaddingValues(
                start = 12.dp,
                end = 12.dp,
                top = 4.dp,
                bottom = bottomPadding + 12.dp,
              ),
              verticalArrangement = Arrangement.spacedBy(10.dp),
              modifier = Modifier.fillMaxSize(),
            ) {
              if (categories.isNotEmpty()) {
                item(key = "category_strip", contentType = "category_strip") {
                  CategoryFilterStrip(
                    categories = categories,
                    selectedCategoryId = filter.categoryId,
                    onSelectCategory = viewModel::selectCategory,
                    horizontalPadding = 4.dp,
                  )
                }
              }

              items(
                count = pagingItems.itemCount,
                key = pagingItems.itemKey { it.id },
                contentType = pagingItems.itemContentType { "archive_list" },
              ) { index ->
                val rawItem = pagingItems[index] ?: return@items
                val item = progressOverrides[rawItem.id]?.let { (prog, isNew) ->
                  rawItem.copy(progress = prog, isNew = isNew)
                } ?: rawItem
                val thumbUrl = remember(item.id, item.isTankoubon, activeServer?.baseUrl) {
                  viewModel.repository.thumbnailUrl(item.id, item.isTankoubon)
                }
                val transitionKey = "lib_${item.id}"
                ArchiveListRow(
                  item = item,
                  thumbnailUrl = thumbUrl,
                  isBookmarked = item.id in bookmarkedIds,
                  sharedTransitionKey = transitionKey,
                  onClick = remember(item.id, item.title, item.pageCount, item.progress, item.isNew) {
                    { onOpenArchive(item, transitionKey) }
                  },
                  onBookmarkClick = remember(item.id) { { viewModel.toggleBookmark(item.id) } },
                )
              }

              val appendState = pagingItems.loadState.append
              if (appendState is LoadState.Loading || appendState is LoadState.Error) {
                item {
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

  if (showFilterSheet) {
    LibraryFilterSheet(
      filter = filter,
      onSortChange = viewModel::updateSort,
      onNewOnlyChange = viewModel::toggleNewOnly,
      onUntaggedOnlyChange = viewModel::toggleUntaggedOnly,
      onHideCompletedChange = viewModel::toggleHideCompleted,
      onGroupTanksChange = viewModel::toggleGroupTankoubons,
      onDismiss = { showFilterSheet = false },
    )
  }

  if (showRandomSheet) {
    RandomPicksSheet(
      items = randomResult,
      isLoading = isLoadingRandom,
      bookmarkedIds = bookmarkedIds,
      thumbnailUrlProvider = { viewModel.repository.thumbnailUrl(it.id, it.isTankoubon) },
      onRefresh = { viewModel.fetchRandomPicks() },
      onSelect = { item ->
        showRandomSheet = false
        onOpenArchive(item, "random_${item.id}")
      },
      onDismiss = {
        showRandomSheet = false
        viewModel.clearRandomPicks()
      },
    )
  }
}

@Composable
private fun CategoryFilterStrip(
  categories: List<CategoryItem>,
  selectedCategoryId: String,
  onSelectCategory: (String) -> Unit,
  horizontalPadding: androidx.compose.ui.unit.Dp = 16.dp,
) {
  LazyRow(
    contentPadding = PaddingValues(horizontal = horizontalPadding, vertical = 4.dp),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    item(key = "cat_all") {
      FilterChip(
        selected = selectedCategoryId.isEmpty(),
        onClick = { onSelectCategory("") },
        label = { Text("全部") },
        leadingIcon = if (selectedCategoryId.isEmpty()) {
          { Icon(Icons.Rounded.Check, contentDescription = null) }
        } else null,
      )
    }
    items(categories, key = { it.id }) { cat ->
      val selected = selectedCategoryId == cat.id
      FilterChip(
        selected = selected,
        onClick = { onSelectCategory(if (selected) "" else cat.id) },
        label = { Text(cat.name) },
        leadingIcon = if (selected) {
          { Icon(Icons.Rounded.Check, contentDescription = null) }
        } else null,
      )
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LibraryFilterSheet(
  filter: SearchFilterState,
  onSortChange: (SortBy, SortOrder) -> Unit,
  onNewOnlyChange: (Boolean) -> Unit,
  onUntaggedOnlyChange: (Boolean) -> Unit,
  onHideCompletedChange: (Boolean) -> Unit,
  onGroupTanksChange: (Boolean) -> Unit,
  onDismiss: () -> Unit,
) {
  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 20.dp)
        .padding(bottom = 28.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      Text("排序与筛选", style = MaterialTheme.typography.titleLarge)

      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("排序依据", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
          SegmentedButton(
            selected = filter.sortBy == SortBy.DateAdded,
            onClick = { onSortChange(SortBy.DateAdded, filter.sortOrder) },
            shape = SegmentedButtonDefaults.itemShape(0, 2),
          ) { Text("添加时间") }
          SegmentedButton(
            selected = filter.sortBy == SortBy.Title,
            onClick = { onSortChange(SortBy.Title, filter.sortOrder) },
            shape = SegmentedButtonDefaults.itemShape(1, 2),
          ) { Text("标题") }
        }
      }

      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("排序顺序", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
          SegmentedButton(
            selected = filter.sortOrder == SortOrder.Descending,
            onClick = { onSortChange(filter.sortBy, SortOrder.Descending) },
            shape = SegmentedButtonDefaults.itemShape(0, 2),
          ) { Text("降序（最新/Z-A）") }
          SegmentedButton(
            selected = filter.sortOrder == SortOrder.Ascending,
            onClick = { onSortChange(filter.sortBy, SortOrder.Ascending) },
            shape = SegmentedButtonDefaults.itemShape(1, 2),
          ) { Text("升序（最旧/A-Z）") }
        }
      }

      HorizontalDivider()

      FilterSwitchRow("仅看未读 (NEW)", filter.newOnly, onNewOnlyChange)
      FilterSwitchRow("隐藏已读完", filter.hideCompleted, onHideCompletedChange)
      FilterSwitchRow("仅看未打标签", filter.untaggedOnly, onUntaggedOnlyChange)
      FilterSwitchRow("聚合单行本 (Tankoubon)", filter.groupTankoubons, onGroupTanksChange)
    }
  }
}

@Composable
private fun FilterSwitchRow(
  title: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(title, style = MaterialTheme.typography.bodyLarge)
    Switch(checked = checked, onCheckedChange = onCheckedChange)
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RandomPicksSheet(
  items: List<ArchiveItem>,
  isLoading: Boolean,
  bookmarkedIds: Set<String>,
  thumbnailUrlProvider: (ArchiveItem) -> String?,
  onRefresh: () -> Unit,
  onSelect: (ArchiveItem) -> Unit,
  onDismiss: () -> Unit,
) {
  ModalBottomSheet(onDismissRequest = onDismiss) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp)
        .padding(bottom = 24.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text("随机推荐", style = MaterialTheme.typography.titleLarge)
        IconButton(onClick = onRefresh) {
          Icon(Icons.Rounded.Shuffle, contentDescription = "换一批")
        }
      }
      Spacer(Modifier.height(8.dp))
      if (isLoading) {
        Box(
          modifier = Modifier
            .fillMaxWidth()
            .height(220.dp),
          contentAlignment = Alignment.Center,
        ) {
          LoadingStateView("正在随机抽取…")
        }
      } else if (items.isEmpty()) {
        Box(
          modifier = Modifier
            .fillMaxWidth()
            .height(160.dp),
          contentAlignment = Alignment.Center,
        ) {
          Text("没有可抽取的归档", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
      } else {
        LazyColumn(
          verticalArrangement = Arrangement.spacedBy(10.dp),
          contentPadding = PaddingValues(bottom = 12.dp),
        ) {
          items(items, key = { it.id }) { item ->
            ArchiveListRow(
              item = item,
              thumbnailUrl = thumbnailUrlProvider(item),
              isBookmarked = item.id in bookmarkedIds,
              onClick = { onSelect(item) },
            )
          }
        }
      }
    }
  }
}
