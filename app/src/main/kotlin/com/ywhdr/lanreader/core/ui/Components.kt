package com.ywhdr.lanreader.core.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.CollectionsBookmark
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Inbox
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.SuggestionChipDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.size.Precision
import com.ywhdr.lanreader.core.model.ArchiveItem

private val CardShape = RoundedCornerShape(14.dp)
private val GridCoverShape = RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp)
private val ThumbShape = RoundedCornerShape(10.dp)
private val BadgeShape = RoundedCornerShape(6.dp)
private val ListBadgeShape = RoundedCornerShape(bottomEnd = 8.dp)
private val BookmarkBadgeBg = Color.Black.copy(alpha = 0.55f)
private val BookmarkIconTint = Color(0xFFFFD54F)
private val CoverBottomScrim = Brush.verticalGradient(
  colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f))
)
private val ProgressTrackColor = Color.White.copy(alpha = 0.25f)

@Composable
fun rememberThumbnailImageRequest(
  thumbnailUrl: String?,
  widthPx: Int = 360,
  heightPx: Int = 510,
): ImageRequest? {
  val context = LocalContext.current
  return remember(thumbnailUrl, widthPx, heightPx) {
    thumbnailUrl?.let { url ->
      val cacheKey = "thumb:$url"
      ImageRequest.Builder(context)
        .data(url)
        .memoryCacheKey(cacheKey)
        .placeholderMemoryCacheKey(cacheKey)
        .size(widthPx, heightPx)
        .precision(Precision.INEXACT)
        .crossfade(false)
        .build()
    }
  }
}

@Composable
fun ArchiveGridCard(
  item: ArchiveItem,
  thumbnailUrl: String?,
  isBookmarked: Boolean,
  onClick: () -> Unit,
  sharedTransitionKey: String? = null,
  modifier: Modifier = Modifier,
) {
  val imageRequest = rememberThumbnailImageRequest(thumbnailUrl, widthPx = 360, heightPx = 510)

  Card(
    onClick = onClick,
    modifier = modifier.fillMaxWidth(),
    shape = CardShape,
    colors = CardDefaults.cardColors(
      containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ),
  ) {
    Column {
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .aspectRatio(0.71f)
          .background(MaterialTheme.colorScheme.surfaceContainerHighest),
      ) {
        AsyncImage(
          model = imageRequest,
          contentDescription = item.title,
          contentScale = ContentScale.Crop,
          modifier = Modifier
            .fillMaxSize()
            .sharedCoverElement(
              transitionKey = sharedTransitionKey,
              clipShape = GridCoverShape,
            ),
        )

        // Top badges row (lightweight Box + background instead of heavy nested Surface)
        if (item.isNew || item.isTankoubon || isBookmarked) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(6.dp)
              .align(Alignment.TopStart),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
              if (item.isNew) {
                Box(
                  modifier = Modifier
                    .background(MaterialTheme.colorScheme.primary, BadgeShape)
                    .padding(horizontal = 5.dp, vertical = 2.dp),
                ) {
                  Text(
                    text = "NEW",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onPrimary,
                  )
                }
              }
              if (item.isTankoubon) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  modifier = Modifier
                    .background(MaterialTheme.colorScheme.tertiaryContainer, BadgeShape)
                    .padding(horizontal = 5.dp, vertical = 2.dp),
                ) {
                  Icon(
                    imageVector = Icons.Rounded.CollectionsBookmark,
                    contentDescription = null,
                    modifier = Modifier.size(11.dp),
                    tint = MaterialTheme.colorScheme.onTertiaryContainer,
                  )
                  Spacer(Modifier.width(2.dp))
                  Text(
                    text = "合集",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                  )
                }
              }
            }

            if (isBookmarked) {
              Box(
                modifier = Modifier
                  .background(BookmarkBadgeBg, CircleShape)
                  .padding(4.dp),
              ) {
                Icon(
                  imageVector = Icons.Rounded.Bookmark,
                  contentDescription = "已收藏",
                  tint = BookmarkIconTint,
                  modifier = Modifier.size(14.dp),
                )
              }
            }
          }
        }

        // Bottom scrim + page count
        Box(
          modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .align(Alignment.BottomCenter)
            .background(CoverBottomScrim),
        )

        if (item.pageCount > 0) {
          val pageLabel = if (item.progress > 0) {
            "${item.progress + 1}/${item.pageCount}P"
          } else {
            "${item.pageCount}P"
          }
          Text(
            text = pageLabel,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White,
            modifier = Modifier
              .align(Alignment.BottomEnd)
              .padding(horizontal = 8.dp, vertical = 6.dp),
          )
        }

        if (item.progressFraction > 0f) {
          Box(
            modifier = Modifier
              .fillMaxWidth()
              .height(3.dp)
              .align(Alignment.BottomCenter)
              .background(ProgressTrackColor),
          ) {
            Box(
              modifier = Modifier
                .fillMaxWidth(item.progressFraction)
                .height(3.dp)
                .background(
                  if (item.isCompleted) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary
                ),
            )
          }
        }
      }

      Text(
        text = item.title,
        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
        maxLines = 2,
        minLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
      )
    }
  }
}

@Composable
fun ArchiveListRow(
  item: ArchiveItem,
  thumbnailUrl: String?,
  isBookmarked: Boolean,
  onClick: () -> Unit,
  onBookmarkClick: (() -> Unit)? = null,
  sharedTransitionKey: String? = null,
  modifier: Modifier = Modifier,
) {
  val imageRequest = rememberThumbnailImageRequest(thumbnailUrl, widthPx = 360, heightPx = 510)

  Card(
    onClick = onClick,
    modifier = modifier.fillMaxWidth(),
    shape = CardShape,
    colors = CardDefaults.cardColors(
      containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(10.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Box(
        modifier = Modifier
          .width(74.dp)
          .aspectRatio(0.72f)
          .sharedCoverElement(
            transitionKey = sharedTransitionKey,
            clipShape = ThumbShape,
          )
          .clip(ThumbShape)
          .background(MaterialTheme.colorScheme.surfaceContainerHighest),
      ) {
        AsyncImage(
          model = imageRequest,
          contentDescription = item.title,
          contentScale = ContentScale.Crop,
          modifier = Modifier.fillMaxSize(),
        )
        if (item.isNew) {
          Box(
            modifier = Modifier
              .align(Alignment.TopStart)
              .background(MaterialTheme.colorScheme.primary, ListBadgeShape)
              .padding(horizontal = 4.dp, vertical = 1.dp),
          ) {
            Text(
              text = "NEW",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onPrimary,
            )
          }
        }
      }

      Spacer(Modifier.width(12.dp))

      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        Text(
          text = item.title,
          style = MaterialTheme.typography.titleSmall,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )

        val artist = item.tagsByNamespace["artist"]?.firstOrNull()
          ?: item.tagsByNamespace["group"]?.firstOrNull()
        val language = item.tagsByNamespace["language"]?.firstOrNull()
        val subtitle = listOfNotNull(
          if (item.isTankoubon) "单行本合集" else null,
          artist,
          language,
        ).joinToString(" · ")
        if (subtitle.isNotBlank()) {
          Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }

        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          if (item.pageCount > 0) {
            Text(
              text = if (item.progress > 0) "已读 ${item.progress + 1}/${item.pageCount} 页" else "${item.pageCount} 页",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.primary,
            )
          }
          if (item.progressFraction > 0f) {
            LinearProgressIndicator(
              progress = { item.progressFraction },
              modifier = Modifier
                .weight(1f)
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp)),
            )
          }
        }
      }

      if (onBookmarkClick != null) {
        IconButton(onClick = onBookmarkClick) {
          Icon(
            imageVector = if (isBookmarked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
            contentDescription = if (isBookmarked) "取消收藏" else "收藏",
            tint = if (isBookmarked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NamespaceTagGroups(
  tagsByNamespace: Map<String, List<String>>,
  onTagClick: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val hiddenNamespaces = setOf("date_added", "timestamp")
  val displayEntries = tagsByNamespace.entries.filterNot { it.key in hiddenNamespaces }
  if (displayEntries.isEmpty()) return

  Column(
    modifier = modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    for ((namespace, values) in displayEntries) {
      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
          text = namespaceDisplayName(namespace),
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          for (value in values) {
            val fullTag = if (namespace.isNotBlank()) "$namespace:$value" else value
            val searchQuery = if (fullTag.contains(' ')) "\"$fullTag\"$" else "$fullTag$"
            SuggestionChip(
              onClick = { onTagClick(searchQuery) },
              label = {
                Text(
                  text = value,
                  style = MaterialTheme.typography.labelMedium,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              },
              colors = SuggestionChipDefaults.suggestionChipColors(
                containerColor = namespaceChipColor(namespace),
              ),
              border = null,
            )
          }
        }
      }
    }
  }
}

private fun namespaceDisplayName(ns: String): String = when (ns.lowercase()) {
  "" -> "标签"
  "artist" -> "作者 (artist)"
  "group" -> "社团 (group)"
  "parody" -> "原作 (parody)"
  "character" -> "角色 (character)"
  "language" -> "语言 (language)"
  "female" -> "女性 (female)"
  "male" -> "男性 (male)"
  "mixed" -> "混合 (mixed)"
  "other" -> "其他 (other)"
  "source" -> "来源 (source)"
  else -> ns
}

@Composable
private fun namespaceChipColor(ns: String): Color = when (ns.lowercase()) {
  "artist", "group" -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.75f)
  "parody", "character" -> MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.75f)
  "language" -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.85f)
  else -> MaterialTheme.colorScheme.surfaceContainerHigh
}

@Composable
fun LoadingStateView(
  message: String = "加载中…",
  modifier: Modifier = Modifier,
) {
  Box(
    modifier = modifier.fillMaxSize(),
    contentAlignment = Alignment.Center,
  ) {
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      CircularProgressIndicator()
      Text(
        text = message,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@Composable
fun EmptyStateView(
  title: String,
  subtitle: String = "",
  icon: ImageVector = Icons.Rounded.Inbox,
  actionLabel: String? = null,
  onAction: (() -> Unit)? = null,
  modifier: Modifier = Modifier,
) {
  Box(
    modifier = modifier
      .fillMaxSize()
      .padding(32.dp),
    contentAlignment = Alignment.Center,
  ) {
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        modifier = Modifier.size(52.dp),
        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
      )
      Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        textAlign = TextAlign.Center,
      )
      if (subtitle.isNotBlank()) {
        Text(
          text = subtitle,
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          textAlign = TextAlign.Center,
        )
      }
      if (actionLabel != null && onAction != null) {
        Spacer(Modifier.height(4.dp))
        FilledTonalButton(onClick = onAction) {
          Text(actionLabel)
        }
      }
    }
  }
}

@Composable
fun ErrorStateView(
  message: String,
  onRetry: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Box(
    modifier = modifier
      .fillMaxSize()
      .padding(32.dp),
    contentAlignment = Alignment.Center,
  ) {
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Icon(
        imageVector = Icons.Rounded.ErrorOutline,
        contentDescription = null,
        modifier = Modifier.size(48.dp),
        tint = MaterialTheme.colorScheme.error,
      )
      Text(
        text = message.ifBlank { "加载失败，请检查网络连接" },
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
      )
      Button(onClick = onRetry) {
        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text("重试")
      }
    }
  }
}

@Composable
fun NoServerConfiguredView(
  onConfigureClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  EmptyStateView(
    title = "连接到你的 LANraragi",
    subtitle = "添加服务器地址与 API Key（可选）即可在线浏览与同步阅读进度",
    icon = Icons.Rounded.Settings,
    actionLabel = "配置服务器",
    onAction = onConfigureClick,
    modifier = modifier,
  )
}

@Composable
fun PagingFooterItem(
  isLoading: Boolean,
  errorMessage: String?,
  onRetry: () -> Unit,
) {
  Box(
    modifier = Modifier
      .fillMaxWidth()
      .padding(16.dp),
    contentAlignment = Alignment.Center,
  ) {
    when {
      isLoading -> CircularProgressIndicator(modifier = Modifier.size(28.dp), strokeWidth = 2.5.dp)
      errorMessage != null -> Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
          .clip(RoundedCornerShape(10.dp))
          .clickable(onClick = onRetry)
          .padding(horizontal = 12.dp, vertical = 8.dp),
      ) {
        Text(
          text = errorMessage,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.error,
        )
        Text(
          text = "重试",
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.primary,
        )
      }
    }
  }
}
