package com.ywhdr.lanreader.feature.bookmarks

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.paging.compose.itemContentType
import androidx.paging.compose.itemKey
import coil3.compose.AsyncImage
import com.ywhdr.lanreader.core.model.ArchiveItem
import com.ywhdr.lanreader.core.model.CategoryItem
import com.ywhdr.lanreader.core.model.RecentReadEntry
import com.ywhdr.lanreader.core.ui.ArchiveGridCard
import com.ywhdr.lanreader.core.ui.EmptyStateView
import com.ywhdr.lanreader.core.ui.ErrorStateView
import com.ywhdr.lanreader.core.ui.LoadingStateView
import com.ywhdr.lanreader.core.ui.NoServerConfiguredView
import com.ywhdr.lanreader.core.ui.PagingFooterItem
import com.ywhdr.lanreader.core.ui.rememberThumbnailImageRequest

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BookmarksScreen(
  viewModel: BookmarksViewModel,
  onOpenArchive: (ArchiveItem, String) -> Unit,
  onContinueRead: (archiveId: String, title: String, page: Int, isTankoubon: Boolean) -> Unit,
  onOpenSettings: () -> Unit,
  pagingItems: LazyPagingItems<ArchiveItem> = viewModel.bookmarkedArchives.collectAsLazyPagingItems(),
  gridState: LazyGridState = rememberLazyGridState(),
  modifier: Modifier = Modifier,
) {
  val activeServer by viewModel.repository.activeServer.collectAsState()
  val categories by viewModel.repository.categories.collectAsState()
  val bookmarkCatId by viewModel.repository.bookmarkCategoryId.collectAsState()
  val bookmarkedIds by viewModel.repository.bookmarkedIds.collectAsState()
  val progressOverrides by viewModel.repository.progressOverrides.collectAsState()
  val recentReads by viewModel.recentReadsForCurrentServer.collectAsState()
  val isBinding by viewModel.isBinding.collectAsState()
  val message by viewModel.message.collectAsState()

  val snackbarHostState = remember { SnackbarHostState() }
  var showBindDialog by remember { mutableStateOf(false) }

  val linkedCategory = remember(categories, bookmarkCatId) {
    categories.firstOrNull { it.id == bookmarkCatId }
  }

  LaunchedEffect(message) {
    message?.let {
      snackbarHostState.showSnackbar(it)
      viewModel.consumeMessage()
    }
  }

  Scaffold(
    modifier = modifier,
    snackbarHost = { SnackbarHost(snackbarHostState) },
    topBar = {
      TopAppBar(
        title = {
          Column {
            Text("收藏与记录")
            if (linkedCategory != null) {
              Text(
                text = "云端同步分类：${linkedCategory.name}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        },
        actions = {
          if (activeServer != null) {
            IconButton(onClick = { showBindDialog = true }) {
              Icon(Icons.Rounded.Link, contentDescription = "绑定云端收藏分类")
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

    val isRefreshing = pagingItems.loadState.refresh is LoadState.Loading
    PullToRefreshBox(
      isRefreshing = isRefreshing && pagingItems.itemCount > 0,
      onRefresh = {
        viewModel.refresh()
        pagingItems.refresh()
      },
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding),
    ) {
      LazyVerticalGrid(
        state = gridState,
        columns = GridCells.Adaptive(minSize = 148.dp),
        contentPadding = PaddingValues(12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize(),
      ) {
        // Section 1: Continue Reading carousel
        if (recentReads.isNotEmpty()) {
          item(span = { GridItemSpan(maxLineSpan) }) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
              Text(
                text = "继续阅读",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(horizontal = 4.dp),
              )
              LazyRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(horizontal = 2.dp),
              ) {
                items(recentReads, key = { it.archiveId }) { entry ->
                  ContinueReadingCard(
                    entry = entry,
                    thumbnailUrl = viewModel.repository.thumbnailUrl(entry.archiveId, entry.isTankoubon),
                    onClick = {
                      onContinueRead(entry.archiveId, entry.title, entry.currentPage, entry.isTankoubon)
                    },
                  )
                }
              }
              Spacer(Modifier.height(6.dp))
            }
          }
        }

        // Section 2: Cloud Bookmarks header
        item(span = { GridItemSpan(maxLineSpan) }) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 4.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = linkedCategory?.let { "云端收藏 · ${it.name}" } ?: "云端收藏",
              style = MaterialTheme.typography.titleMedium,
            )
            if (linkedCategory == null) {
              TextButton(onClick = { showBindDialog = true }) {
                Text("配置绑定")
              }
            }
          }
        }

        if (bookmarkCatId.isNullOrBlank()) {
          item(span = { GridItemSpan(maxLineSpan) }) {
            Card(
              modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
              colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            ) {
              Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                Icon(
                  Icons.Rounded.BookmarkAdd,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.size(32.dp),
                )
                Text("尚未启用 LANraragi 云端书签分类", style = MaterialTheme.typography.titleSmall)
                Text(
                  "将一个静态分类绑定为书签分类后，收藏的漫画将与 LANraragi 网页端及其他客户端自动实时同步。",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FilledTonalButton(
                  onClick = { showBindDialog = true },
                  enabled = !isBinding,
                ) {
                  Text("选择或新建收藏分类")
                }
              }
            }
          }
        } else {
          val refreshState = pagingItems.loadState.refresh
          when {
            refreshState is LoadState.Loading && pagingItems.itemCount == 0 -> {
              item(span = { GridItemSpan(maxLineSpan) }) {
                Box(Modifier.fillMaxWidth().height(200.dp)) {
                  LoadingStateView("正在同步云端收藏…")
                }
              }
            }
            refreshState is LoadState.Error && pagingItems.itemCount == 0 -> {
              item(span = { GridItemSpan(maxLineSpan) }) {
                Box(Modifier.fillMaxWidth().height(220.dp)) {
                  ErrorStateView(
                    message = refreshState.error.message ?: "无法加载收藏列表",
                    onRetry = { pagingItems.retry() },
                  )
                }
              }
            }
            else -> {
              if (pagingItems.itemCount == 0 && refreshState is LoadState.NotLoading) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                  Box(Modifier.fillMaxWidth().height(220.dp)) {
                    EmptyStateView(
                      title = "收藏夹还是空的",
                      subtitle = "在漫画详情页或阅读器中点一下书签图标即可同步收藏",
                      icon = Icons.Rounded.Bookmarks,
                    )
                  }
                }
              } else {
                items(
                  count = pagingItems.itemCount,
                  key = pagingItems.itemKey { it.id },
                  contentType = pagingItems.itemContentType { "bookmark_grid" },
                ) { index ->
                  val rawItem = pagingItems[index] ?: return@items
                  val item = progressOverrides[rawItem.id]?.let { (prog, isNew) ->
                    rawItem.copy(progress = prog, isNew = isNew)
                  } ?: rawItem
                  val thumbUrl = remember(item.id, item.isTankoubon, activeServer?.baseUrl) {
                    viewModel.repository.thumbnailUrl(item.id, item.isTankoubon)
                  }
                  val transitionKey = "bm_${item.id}"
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

  if (showBindDialog) {
    BindBookmarkCategoryDialog(
      staticCategories = categories.filter { it.isStatic },
      currentCategoryId = bookmarkCatId,
      isBusy = isBinding,
      onBindExisting = { catId ->
        showBindDialog = false
        viewModel.bindExistingCategory(catId)
      },
      onCreateAndBind = { name ->
        showBindDialog = false
        viewModel.createAndBindBookmarkCategory(name)
      },
      onDismiss = { showBindDialog = false },
    )
  }
}

@Composable
private fun ContinueReadingCard(
  entry: RecentReadEntry,
  thumbnailUrl: String?,
  onClick: () -> Unit,
) {
  val fraction = if (entry.pageCount > 0) {
    ((entry.currentPage + 1).toFloat() / entry.pageCount.toFloat()).coerceIn(0f, 1f)
  } else 0f

  Card(
    onClick = onClick,
    modifier = Modifier.width(116.dp),
    shape = RoundedCornerShape(12.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
  ) {
    Column {
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .aspectRatio(0.75f)
          .background(MaterialTheme.colorScheme.surfaceContainerHighest),
      ) {
        AsyncImage(
          model = rememberThumbnailImageRequest(thumbnailUrl, widthPx = 360, heightPx = 510),
          contentDescription = entry.title,
          contentScale = ContentScale.Crop,
          modifier = Modifier.fillMaxSize(),
        )
        if (fraction > 0f) {
          LinearProgressIndicator(
            progress = { fraction },
            modifier = Modifier
              .fillMaxWidth()
              .height(3.dp)
              .align(Alignment.BottomCenter),
            trackColor = Color.Black.copy(alpha = 0.35f),
          )
        }
      }
      Column(modifier = Modifier.padding(8.dp)) {
        Text(
          text = entry.title,
          style = MaterialTheme.typography.labelMedium,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = if (entry.pageCount > 0) "第 ${entry.currentPage + 1}/${entry.pageCount} 页" else "第 ${entry.currentPage + 1} 页",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.primary,
        )
      }
    }
  }
}

@Composable
private fun BindBookmarkCategoryDialog(
  staticCategories: List<CategoryItem>,
  currentCategoryId: String?,
  isBusy: Boolean,
  onBindExisting: (String) -> Unit,
  onCreateAndBind: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  var newCategoryName by remember { mutableStateOf("收藏") }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("绑定云端收藏分类") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (staticCategories.isNotEmpty()) {
          Text("选择已有静态分类：", style = MaterialTheme.typography.labelLarge)
          Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            for (cat in staticCategories.take(6)) {
              val isCurrent = cat.id == currentCategoryId
              OutlinedButton(
                onClick = { onBindExisting(cat.id) },
                enabled = !isBusy,
                modifier = Modifier.fillMaxWidth(),
              ) {
                Text(if (isCurrent) "${cat.name}（当前已绑定）" else cat.name)
              }
            }
          }
        }
        Text("或新建一个静态分类并绑定：", style = MaterialTheme.typography.labelLarge)
        OutlinedTextField(
          value = newCategoryName,
          onValueChange = { newCategoryName = it },
          label = { Text("分类名称") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
      }
    },
    confirmButton = {
      Button(
        onClick = { onCreateAndBind(newCategoryName) },
        enabled = !isBusy && newCategoryName.isNotBlank(),
      ) {
        Text("新建并绑定")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("取消") }
    },
  )
}
