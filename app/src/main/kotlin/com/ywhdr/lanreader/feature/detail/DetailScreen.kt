package com.ywhdr.lanreader.feature.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.ywhdr.lanreader.core.model.ArchiveItem
import com.ywhdr.lanreader.core.ui.ArchiveListRow
import com.ywhdr.lanreader.core.ui.ErrorStateView
import com.ywhdr.lanreader.core.ui.LoadingStateView
import com.ywhdr.lanreader.core.ui.NamespaceTagGroups
import com.ywhdr.lanreader.core.ui.rememberThumbnailImageRequest
import com.ywhdr.lanreader.core.ui.sharedCoverElement

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DetailScreen(
  viewModel: DetailViewModel,
  onBack: () -> Unit,
  onStartReading: (archiveId: String, title: String, startPage: Int, isTankoubon: Boolean) -> Unit,
  onOpenVolume: (ArchiveItem, String) -> Unit,
  onTagClick: (String) -> Unit,
  transitionKey: String? = null,
  modifier: Modifier = Modifier,
) {
  val uiState by viewModel.uiState.collectAsState()
  val bookmarkedIds by viewModel.repository.bookmarkedIds.collectAsState()
  val progressOverrides by viewModel.repository.progressOverrides.collectAsState()
  val isBookmarked = viewModel.archiveId in bookmarkedIds
  val listState = rememberLazyListState()

  val snackbarHostState = remember { SnackbarHostState() }
  LaunchedEffect(uiState.message) {
    uiState.message?.let {
      snackbarHostState.showSnackbar(it)
      viewModel.consumeMessage()
    }
  }

  val archive = uiState.archive?.let { base ->
    val override = progressOverrides[base.id]
    if (override != null) base.copy(progress = override.first, isNew = override.second) else base
  }

  Scaffold(
    modifier = modifier,
    snackbarHost = { SnackbarHost(snackbarHostState) },
    topBar = {
      TopAppBar(
        title = {
          Text(
            text = archive?.title ?: if (viewModel.isTankoubon) "单行本详情" else "归档详情",
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        },
        navigationIcon = {
          IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回")
          }
        },
        actions = {
          if (archive != null) {
            if (!viewModel.isTankoubon && archive.isNew) {
              IconButton(onClick = viewModel::clearNewFlag) {
                Icon(Icons.Rounded.DoneAll, contentDescription = "标记已读")
              }
            }
            IconButton(onClick = viewModel::toggleBookmark) {
              Icon(
                imageVector = if (isBookmarked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                contentDescription = if (isBookmarked) "取消收藏" else "收藏",
                tint = if (isBookmarked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
              )
            }
          }
        },
      )
    },
  ) { innerPadding ->
    when {
      uiState.isLoading && archive == null -> {
        LoadingStateView(modifier = Modifier.padding(innerPadding))
      }
      uiState.error != null && archive == null -> {
        ErrorStateView(
          message = uiState.error!!,
          onRetry = viewModel::load,
          modifier = Modifier.padding(innerPadding),
        )
      }
      archive != null -> {
        val coverUrl = viewModel.repository.thumbnailUrl(archive.id, archive.isTankoubon)
        val coverRequest = rememberThumbnailImageRequest(coverUrl, widthPx = 360, heightPx = 510)
        val coverShape = remember { RoundedCornerShape(14.dp) }
        LazyColumn(
          state = listState,
          modifier = Modifier
            .fillMaxSize()
            .padding(innerPadding),
          contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
          verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
          // Hero header
          item(key = "hero") {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
              Card(
                shape = coverShape,
                modifier = Modifier
                  .width(126.dp)
                  .aspectRatio(0.71f)
                  .sharedCoverElement(
                    transitionKey = transitionKey,
                    clipShape = coverShape,
                  ),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHighest),
              ) {
                AsyncImage(
                  model = coverRequest,
                  contentDescription = archive.title,
                  contentScale = ContentScale.Crop,
                  modifier = Modifier.fillMaxSize(),
                )
              }

              Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Text(
                  text = archive.title,
                  style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                )

                val metaText = buildList {
                  if (archive.isTankoubon) {
                    val volCount = uiState.tankoubon?.archives?.size ?: archive.tankArchives.size
                    add("合集 · $volCount 卷")
                  }
                  if (archive.pageCount > 0) add("共 ${archive.pageCount} 页")
                  if (archive.isWebtoon) add("条漫")
                  if (archive.isNew) add("未读")
                }.joinToString(" · ")

                if (metaText.isNotEmpty()) {
                  Text(
                    text = metaText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }

                if (archive.progressFraction > 0f) {
                  Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                      text = "已读至第 ${archive.progress + 1} / ${archive.pageCount} 页",
                      style = MaterialTheme.typography.labelMedium,
                      color = MaterialTheme.colorScheme.primary,
                    )
                    LinearProgressIndicator(
                      progress = { archive.progressFraction },
                      modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(RoundedCornerShape(3.dp)),
                    )
                  }
                }

                Spacer(Modifier.height(2.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                  Button(
                    onClick = {
                      val start = if (archive.isCompleted) 0 else archive.progress
                      onStartReading(archive.id, archive.title, start, archive.isTankoubon)
                    },
                    modifier = Modifier.weight(1f),
                  ) {
                    Icon(Icons.AutoMirrored.Rounded.MenuBook, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                      when {
                        archive.isCompleted -> "重新阅读"
                        archive.progress > 0 -> "继续阅读"
                        else -> "开始阅读"
                      }
                    )
                  }
                }
              }
            }
          }

          // Inline loading/error indicator while full metadata loads below the Frame-1 hero
          if (uiState.isLoading) {
            item(key = "metadata_loading") {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(vertical = 4.dp),
              ) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                Text(
                  text = "正在加载标签与详情…",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
          } else if (uiState.error != null) {
            item(key = "metadata_error") {
              Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                shape = RoundedCornerShape(12.dp),
              ) {
                Row(
                  modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Text(
                    text = uiState.error!!,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.weight(1f),
                  )
                  FilledTonalButton(onClick = viewModel::load) {
                    Text("重试")
                  }
                }
              }
            }
          }

          // Summary
          if (archive.summary.isNotBlank()) {
            item(key = "summary") {
              Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                shape = RoundedCornerShape(14.dp),
              ) {
                Column(
                  modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                  verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                  Text("简介", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                  Text(archive.summary, style = MaterialTheme.typography.bodyMedium)
                }
              }
            }
          }

          // Categories
          if (uiState.categories.isNotEmpty()) {
            item(key = "categories") {
              Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("所属分类", style = MaterialTheme.typography.titleSmall)
                FlowRow(
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                  verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                  for (cat in uiState.categories) {
                    AssistChip(
                      onClick = {},
                      label = { Text(cat.name) },
                      leadingIcon = { Icon(Icons.Rounded.Folder, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    )
                  }
                }
              }
            }
          }

          // Tags
          if (archive.tagsByNamespace.isNotEmpty()) {
            item(key = "tags") {
              Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("标签（点击即可搜索）", style = MaterialTheme.typography.titleSmall)
                NamespaceTagGroups(
                  tagsByNamespace = archive.tagsByNamespace,
                  onTagClick = onTagClick,
                )
              }
            }
          }

          // Tankoubon volumes OR Archive page previews
          val tank = uiState.tankoubon
          if (tank != null && tank.archives.isNotEmpty()) {
            item(key = "volumes_header") {
              HorizontalDivider()
              Spacer(Modifier.height(8.dp))
              Text("包含分卷 (${tank.archives.size})", style = MaterialTheme.typography.titleMedium)
            }
            itemsIndexed(tank.archives, key = { _, vol -> vol.id }) { idx, vol ->
              val volTransitionKey = "tank_${archive.id}_${vol.id}"
              val volDisplay = progressOverrides[vol.id]?.let { (prog, isNew) ->
                vol.copy(progress = prog, isNew = isNew)
              } ?: vol
              ArchiveListRow(
                item = volDisplay.copy(title = "${idx + 1}. ${volDisplay.title}"),
                thumbnailUrl = viewModel.repository.thumbnailUrl(vol.id, false),
                isBookmarked = vol.id in bookmarkedIds,
                sharedTransitionKey = volTransitionKey,
                onClick = { onOpenVolume(volDisplay, volTransitionKey) },
              )
            }
          } else if (!archive.isTankoubon) {
            item(key = "preview_section") {
              HorizontalDivider()
              Spacer(Modifier.height(10.dp))
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text("页面预览", style = MaterialTheme.typography.titleMedium)
                if (!uiState.showPagePreviews) {
                  FilledTonalButton(onClick = viewModel::loadPagePreviews) {
                    Icon(Icons.Rounded.GridView, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("加载缩略图")
                  }
                }
              }
            }

            if (uiState.showPagePreviews) {
              if (uiState.previewGeneratingProgress != null) {
                item(key = "preview_progress") {
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                  ) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    Text(
                      text = uiState.previewGeneratingProgress!!,
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                }
              }

              val pageCount = archive.pageCount
              if (pageCount > 0) {
                val rows = (0 until pageCount).chunked(3)
                itemsIndexed(rows, key = { idx, _ -> "thumb_row_$idx" }) { _, rowPages ->
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                  ) {
                    for (pageIdx in rowPages) {
                      Box(
                        modifier = Modifier
                          .weight(1f)
                          .aspectRatio(0.72f)
                          .clip(RoundedCornerShape(10.dp))
                          .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                          .clickable {
                            onStartReading(archive.id, archive.title, pageIdx, false)
                          },
                      ) {
                        AsyncImage(
                          model = viewModel.repository.thumbnailUrl(
                            id = archive.id,
                            isTankoubon = false,
                            zeroBasedPage = pageIdx,
                            noFallback = true,
                          ),
                          contentDescription = "第 ${pageIdx + 1} 页",
                          contentScale = ContentScale.Crop,
                          modifier = Modifier.fillMaxSize(),
                        )
                        Surface(
                          color = Color.Black.copy(alpha = 0.62f),
                          shape = RoundedCornerShape(topStart = 8.dp),
                          modifier = Modifier.align(Alignment.BottomEnd),
                        ) {
                          Text(
                            text = "${pageIdx + 1}",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                          )
                        }
                      }
                    }
                    repeat(3 - rowPages.size) {
                      Spacer(Modifier.weight(1f))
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
}
