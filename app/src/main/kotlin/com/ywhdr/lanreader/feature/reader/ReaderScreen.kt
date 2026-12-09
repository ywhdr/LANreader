package com.ywhdr.lanreader.feature.reader

import android.app.Activity
import android.content.res.Configuration
import android.view.WindowManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Comment
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.size.Dimension
import coil3.size.Precision
import coil3.size.Size
import com.ywhdr.lanreader.core.model.ReaderBackground
import com.ywhdr.lanreader.core.model.ReadingMode
import com.ywhdr.lanreader.core.model.StampAnnotation
import com.ywhdr.lanreader.core.model.ToCEntry
import com.ywhdr.lanreader.core.ui.ErrorStateView
import com.ywhdr.lanreader.core.ui.LoadingStateView
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import me.saket.telephoto.zoomable.coil3.ZoomableAsyncImage
import me.saket.telephoto.zoomable.rememberZoomableImageState
import me.saket.telephoto.zoomable.rememberZoomableState
import me.saket.telephoto.zoomable.zoomable
import kotlin.math.roundToInt

/**
 * Callback registry allowing MainActivity to forward hardware volume key events
 * to the active ReaderScreen when volume-key page turning is enabled.
 */
object ReaderVolumeKeyBridge {
  var onVolumeUp: (() -> Boolean)? = null
  var onVolumeDown: (() -> Boolean)? = null
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderScreen(
  viewModel: ReaderViewModel,
  onBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val uiState by viewModel.uiState.collectAsState()
  val bookmarkedIds by viewModel.repository.bookmarkedIds.collectAsState()
  val isBookmarked = viewModel.archiveId in bookmarkedIds

  val context = LocalContext.current
  val view = LocalView.current
  val config = LocalConfiguration.current
  val scope = rememberCoroutineScope()
  val snackbarHostState = remember { SnackbarHostState() }

  var showControls by remember { mutableStateOf(false) }
  var showSettingsSheet by remember { mutableStateOf(false) }
  var showTocSheet by remember { mutableStateOf(false) }
  var activeStamp by remember { mutableStateOf<StampAnnotation?>(null) }
  var jumpToPageCallback by remember { mutableStateOf<(Int) -> Unit>({}) }
  var viewportSize by remember { mutableStateOf(IntSize.Zero) }

  val isLandscape = config.orientation == Configuration.ORIENTATION_LANDSCAPE
  val useDualPage = isLandscape && uiState.dualPageLandscape && uiState.readingMode != ReadingMode.Webtoon
  val isRtl = uiState.readingMode == ReadingMode.RightToLeft

  val bgColor = when (uiState.background) {
    ReaderBackground.Black -> Color.Black
    ReaderBackground.DarkGray -> Color(0xFF1A1B20)
    ReaderBackground.White -> Color.White
  }

  // Immersive full-screen system bar control + keep screen on
  DisposableEffect(view, showControls, uiState.keepScreenOn) {
    val window = (view.context as? Activity)?.window
    if (window != null) {
      val controller = WindowCompat.getInsetsController(window, view)
      controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
      if (showControls) {
        controller.show(WindowInsetsCompat.Type.systemBars())
      } else {
        controller.hide(WindowInsetsCompat.Type.systemBars())
      }
      if (uiState.keepScreenOn) {
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
      } else {
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
      }
    }
    onDispose {
      val win = (view.context as? Activity)?.window
      if (win != null) {
        WindowCompat.getInsetsController(win, view).show(WindowInsetsCompat.Type.systemBars())
        win.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
      }
    }
  }

  DisposableEffect(Unit) {
    onDispose {
      viewModel.flushProgressSync()
    }
  }

  LaunchedEffect(uiState.message) {
    uiState.message?.let {
      snackbarHostState.showSnackbar(it)
      viewModel.consumeMessage()
    }
  }

  // Preload neighboring pages whenever currentPage changes
  LaunchedEffect(uiState.currentPage, uiState.pages.size, viewportSize) {
    if (uiState.pages.isNotEmpty()) {
      viewModel.preloadAround(uiState.currentPage, context, viewportSize.width, viewportSize.height)
    }
  }

  Box(
    modifier = modifier
      .fillMaxSize()
      .background(bgColor)
      .onSizeChanged { viewportSize = it },
  ) {
    when {
      uiState.isLoading -> {
        LoadingStateView(message = "正在加载页面列表…")
      }
      uiState.error != null -> {
        ErrorStateView(
          message = uiState.error!!,
          onRetry = viewModel::loadReaderData,
        )
      }
      uiState.pages.isNotEmpty() -> {
        val pages = uiState.pages

        // Expose jump lambdas for slider, ToC, and volume keys
        var stepNextCallback by remember { mutableStateOf<() -> Boolean>({ false }) }
        var stepPrevCallback by remember { mutableStateOf<() -> Boolean>({ false }) }

        DisposableEffect(uiState.volumeKeyNavigation, stepNextCallback, stepPrevCallback) {
          if (uiState.volumeKeyNavigation) {
            ReaderVolumeKeyBridge.onVolumeDown = { stepNextCallback() }
            ReaderVolumeKeyBridge.onVolumeUp = { stepPrevCallback() }
          } else {
            ReaderVolumeKeyBridge.onVolumeDown = null
            ReaderVolumeKeyBridge.onVolumeUp = null
          }
          onDispose {
            ReaderVolumeKeyBridge.onVolumeDown = null
            ReaderVolumeKeyBridge.onVolumeUp = null
          }
        }

        if (uiState.readingMode == ReadingMode.Webtoon) {
          val listState = rememberLazyListState(initialFirstVisibleItemIndex = uiState.currentPage)
          val pageRatios = remember(viewModel.archiveId) { mutableStateMapOf<Int, Float>() }

          LaunchedEffect(listState) {
            snapshotFlow { listState.firstVisibleItemIndex }
              .distinctUntilChanged()
              .collect { idx -> viewModel.onPageChanged(idx) }
          }

          jumpToPageCallback = { target ->
            scope.launch { listState.scrollToItem(target.coerceIn(0, pages.lastIndex)) }
          }
          stepNextCallback = {
            val next = (uiState.currentPage + 1).coerceAtMost(pages.lastIndex)
            scope.launch { listState.animateScrollToItem(next) }
            true
          }
          stepPrevCallback = {
            val prev = (uiState.currentPage - 1).coerceAtLeast(0)
            scope.launch { listState.animateScrollToItem(prev) }
            true
          }

          LazyColumn(
            state = listState,
            modifier = Modifier
              .fillMaxSize()
              .pointerInput(Unit) {
                detectTapGestures(onTap = { showControls = !showControls })
              },
          ) {
            items(
              items = pages,
              key = { it.globalIndex },
              contentType = { "webtoon_page" },
            ) { page ->
              val knownRatio = pageRatios[page.globalIndex]
              val targetWidthPx = viewportSize.width.coerceAtLeast(720)
              val req = remember(page.imageUrl, targetWidthPx) {
                ImageRequest.Builder(context)
                  .data(page.imageUrl)
                  .size(Size(Dimension.Pixels(targetWidthPx), Dimension.Undefined))
                  .precision(Precision.INEXACT)
                  .crossfade(false)
                  .build()
              }
              val itemModifier = if (knownRatio != null && knownRatio > 0.05f) {
                Modifier
                  .fillMaxWidth()
                  .aspectRatio(knownRatio)
              } else {
                Modifier
                  .fillMaxWidth()
                  .defaultMinSize(minHeight = 420.dp)
              }
              AsyncImage(
                model = req,
                contentDescription = "第 ${page.globalIndex + 1} 页",
                contentScale = ContentScale.FillWidth,
                onSuccess = { success ->
                  val w = success.result.image.width
                  val h = success.result.image.height
                  if (w > 0 && h > 0) {
                    pageRatios[page.globalIndex] = w.toFloat() / h.toFloat()
                  }
                },
                modifier = itemModifier,
              )
            }
          }
        } else if (useDualPage) {
          val spreads = remember(pages, uiState.dualPageOffsetCover) {
            ReaderViewModel.buildSpreads(pages, uiState.dualPageOffsetCover)
          }
          val initialSpread = remember(spreads) {
            ReaderViewModel.spreadIndexForPage(spreads, uiState.currentPage)
          }
          val pagerState = rememberPagerState(initialPage = initialSpread) { spreads.size }

          LaunchedEffect(pagerState, spreads) {
            snapshotFlow { pagerState.currentPage }
              .distinctUntilChanged()
              .collect { spreadIdx ->
                spreads.getOrNull(spreadIdx)?.let { spread ->
                  viewModel.onPageChanged(spread.primaryPageIndex)
                }
              }
          }

          jumpToPageCallback = { target ->
            val targetSpread = ReaderViewModel.spreadIndexForPage(spreads, target)
            scope.launch { pagerState.scrollToPage(targetSpread) }
          }
          stepNextCallback = {
            if (pagerState.currentPage < spreads.lastIndex) {
              scope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }
              true
            } else false
          }
          stepPrevCallback = {
            if (pagerState.currentPage > 0) {
              scope.launch { pagerState.animateScrollToPage(pagerState.currentPage - 1) }
              true
            } else false
          }

          val widthPx = viewportSize.width.toFloat().coerceAtLeast(1f)
          HorizontalPager(
            state = pagerState,
            reverseLayout = isRtl,
            beyondViewportPageCount = 1,
            key = { spreads[it].primaryPageIndex },
            modifier = Modifier.fillMaxSize(),
          ) { spreadIdx ->
            val spread = spreads[spreadIdx]
            val zoomState = rememberZoomableState()
            Row(
              modifier = Modifier
                .fillMaxSize()
                .zoomable(
                  state = zoomState,
                  onClick = { offset ->
                    handleTapZone(
                      xFraction = offset.x / widthPx,
                      isRtl = isRtl,
                      onPrev = { stepPrevCallback() },
                      onNext = { stepNextCallback() },
                      onCenter = { showControls = !showControls },
                    )
                  },
                ),
              horizontalArrangement = Arrangement.Center,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              when (spread) {
                is PageSpread.Single -> {
                  AsyncImage(
                    model = spread.page.imageUrl,
                    contentDescription = "第 ${spread.page.globalIndex + 1} 页",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize(),
                  )
                }
                is PageSpread.Double -> {
                  val leftPage = if (isRtl) spread.second else spread.first
                  val rightPage = if (isRtl) spread.first else spread.second
                  AsyncImage(
                    model = leftPage.imageUrl,
                    contentDescription = "第 ${leftPage.globalIndex + 1} 页",
                    contentScale = ContentScale.Fit,
                    alignment = Alignment.CenterEnd,
                    modifier = Modifier
                      .weight(1f)
                      .fillMaxHeight(),
                  )
                  AsyncImage(
                    model = rightPage.imageUrl,
                    contentDescription = "第 ${rightPage.globalIndex + 1} 页",
                    contentScale = ContentScale.Fit,
                    alignment = Alignment.CenterStart,
                    modifier = Modifier
                      .weight(1f)
                      .fillMaxHeight(),
                  )
                }
              }
            }
          }
        } else {
          // Single-page subsampling zoomable HorizontalPager (zero BoxWithConstraints subcomposition per page)
          val pagerState = rememberPagerState(initialPage = uiState.currentPage.coerceIn(0, pages.lastIndex)) { pages.size }

          LaunchedEffect(pagerState) {
            snapshotFlow { pagerState.currentPage }
              .distinctUntilChanged()
              .collect { pageIdx -> viewModel.onPageChanged(pageIdx) }
          }

          jumpToPageCallback = { target ->
            scope.launch { pagerState.scrollToPage(target.coerceIn(0, pages.lastIndex)) }
          }
          stepNextCallback = {
            if (pagerState.currentPage < pages.lastIndex) {
              scope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }
              true
            } else false
          }
          stepPrevCallback = {
            if (pagerState.currentPage > 0) {
              scope.launch { pagerState.animateScrollToPage(pagerState.currentPage - 1) }
              true
            } else false
          }

          val widthPx = viewportSize.width.toFloat().coerceAtLeast(1f)
          HorizontalPager(
            state = pagerState,
            reverseLayout = isRtl,
            beyondViewportPageCount = 1,
            key = { pages[it].globalIndex },
            modifier = Modifier.fillMaxSize(),
          ) { pageIdx ->
            val page = pages[pageIdx]
            val zoomableImageState = rememberZoomableImageState()
            val req = remember(page.imageUrl) {
              ImageRequest.Builder(context)
                .data(page.imageUrl)
                .crossfade(false)
                .build()
            }
            ZoomableAsyncImage(
              model = req,
              contentDescription = "第 ${pageIdx + 1} 页",
              state = zoomableImageState,
              contentScale = ContentScale.Fit,
              onClick = { offset ->
                handleTapZone(
                  xFraction = offset.x / widthPx,
                  isRtl = isRtl,
                  onPrev = { stepPrevCallback() },
                  onNext = { stepNextCallback() },
                  onCenter = { showControls = !showControls },
                )
              },
              modifier = Modifier.fillMaxSize(),
            )
          }

          // Stamps overlay rendered outside HorizontalPager so page flips don't recompose pager items
          if (uiState.showStamps && uiState.currentStamps.isNotEmpty() && viewportSize.width > 0 && viewportSize.height > 0) {
            val maxW = viewportSize.width
            val maxH = viewportSize.height
            for (stamp in uiState.currentStamps) {
              Surface(
                onClick = { activeStamp = stamp },
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.88f),
                shadowElevation = 4.dp,
                modifier = Modifier
                  .offset {
                    IntOffset(
                      x = ((stamp.xPercent / 100f) * maxW).roundToInt() - 28,
                      y = ((stamp.yPercent / 100f) * maxH).roundToInt() - 28,
                    )
                  }
                  .size(28.dp),
              ) {
                Box(contentAlignment = Alignment.Center) {
                  Icon(
                    Icons.AutoMirrored.Rounded.Comment,
                    contentDescription = "批注",
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(16.dp),
                  )
                }
              }
            }
          }
        }

        // Subtle floating page badge when controls are hidden
        AnimatedVisibility(
          visible = !showControls,
          enter = fadeIn(),
          exit = fadeOut(),
          modifier = Modifier
            .align(Alignment.BottomEnd)
            .navigationBarsPadding()
            .padding(12.dp),
        ) {
          Surface(
            color = Color.Black.copy(alpha = 0.5f),
            shape = RoundedCornerShape(10.dp),
          ) {
            Text(
              text = "${uiState.currentPage + 1} / ${pages.size}",
              style = MaterialTheme.typography.labelSmall,
              color = Color.White.copy(alpha = 0.9f),
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            )
          }
        }

        // Top immersive control bar
        AnimatedVisibility(
          visible = showControls,
          enter = slideInVertically { -it } + fadeIn(),
          exit = slideOutVertically { -it } + fadeOut(),
          modifier = Modifier.align(Alignment.TopCenter),
        ) {
          Box(
            modifier = Modifier
              .fillMaxWidth()
              .background(
                Brush.verticalGradient(
                  colors = listOf(Color.Black.copy(alpha = 0.82f), Color.Black.copy(alpha = 0.55f), Color.Transparent)
                )
              )
              .statusBarsPadding()
              .padding(horizontal = 4.dp, vertical = 6.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              IconButton(
                onClick = {
                  viewModel.flushProgressSync()
                  onBack()
                },
              ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回", tint = Color.White)
              }
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = uiState.title,
                  style = MaterialTheme.typography.titleSmall,
                  color = Color.White,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                Text(
                  text = "第 ${uiState.currentPage + 1} / ${pages.size} 页",
                  style = MaterialTheme.typography.labelSmall,
                  color = Color.White.copy(alpha = 0.8f),
                )
              }
              if (uiState.toc.isNotEmpty()) {
                IconButton(onClick = { showTocSheet = true }) {
                  Icon(Icons.AutoMirrored.Rounded.FormatListBulleted, contentDescription = "目录", tint = Color.White)
                }
              }
              IconButton(onClick = viewModel::toggleBookmark) {
                Icon(
                  imageVector = if (isBookmarked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                  contentDescription = "收藏",
                  tint = if (isBookmarked) Color(0xFFFFD54F) else Color.White,
                )
              }
              IconButton(onClick = { showSettingsSheet = true }) {
                Icon(Icons.Rounded.Tune, contentDescription = "阅读设置", tint = Color.White)
              }
            }
          }
        }

        // Bottom immersive scrubber bar with live thumbnail preview
        AnimatedVisibility(
          visible = showControls,
          enter = slideInVertically { it } + fadeIn(),
          exit = slideOutVertically { it } + fadeOut(),
          modifier = Modifier.align(Alignment.BottomCenter),
        ) {
          ReaderBottomScrubber(
            pages = pages,
            currentPage = uiState.currentPage,
            isRtl = isRtl,
            onJumpToPage = { page ->
              jumpToPageCallback(page)
              viewModel.onPageChanged(page)
            },
          )
        }
      }
    }

    // Active stamp popup card
    activeStamp?.let { stamp ->
      Surface(
        color = Color.Black.copy(alpha = 0.45f),
        modifier = Modifier
          .fillMaxSize()
          .clickable { activeStamp = null },
      ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(24.dp)) {
          Card(shape = RoundedCornerShape(16.dp)) {
            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
              Text("页面批注", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
              Text(stamp.content, style = MaterialTheme.typography.bodyMedium)
            }
          }
        }
      }
    }

    SnackbarHost(
      hostState = snackbarHostState,
      modifier = Modifier
        .align(Alignment.BottomCenter)
        .navigationBarsPadding()
        .padding(bottom = 84.dp),
    )
  }

  if (showSettingsSheet) {
    ReaderSettingsSheet(
      state = uiState,
      onModeChange = viewModel::setReadingMode,
      onDualPageChange = viewModel::setDualPageLandscape,
      onDualOffsetChange = viewModel::setDualPageOffsetCover,
      onBgChange = viewModel::setBackground,
      onKeepScreenOnChange = viewModel::setKeepScreenOn,
      onVolumeKeyChange = viewModel::setVolumeKeyNavigation,
      onShowStampsChange = viewModel::setShowStamps,
      onDismiss = { showSettingsSheet = false },
    )
  }

  if (showTocSheet) {
    ReaderTocSheet(
      entries = uiState.toc,
      currentPage = uiState.currentPage,
      onSelectPage = { target ->
        showTocSheet = false
        jumpToPageCallback(target)
        viewModel.onPageChanged(target)
      },
      onDismiss = { showTocSheet = false },
    )
  }
}

private fun handleTapZone(
  xFraction: Float,
  isRtl: Boolean,
  onPrev: () -> Unit,
  onNext: () -> Unit,
  onCenter: () -> Unit,
) {
  when {
    xFraction < 0.25f -> if (isRtl) onNext() else onPrev()
    xFraction > 0.75f -> if (isRtl) onPrev() else onNext()
    else -> onCenter()
  }
}

@Composable
private fun ReaderBottomScrubber(
  pages: List<ReaderPage>,
  currentPage: Int,
  isRtl: Boolean,
  onJumpToPage: (Int) -> Unit,
) {
  var isDragging by remember { mutableStateOf(false) }
  var sliderValue by remember(currentPage) { mutableFloatStateOf(currentPage.toFloat()) }
  val previewIndex = sliderValue.roundToInt().coerceIn(0, pages.lastIndex)

  Column(
    modifier = Modifier
      .fillMaxWidth()
      .background(
        Brush.verticalGradient(
          colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.65f), Color.Black.copy(alpha = 0.88f))
        )
      )
      .navigationBarsPadding()
      .padding(horizontal = 16.dp, vertical = 12.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    if (isDragging) {
      Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF1E1F24)),
        modifier = Modifier
          .width(108.dp)
          .padding(bottom = 10.dp),
      ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
          AsyncImage(
            model = pages[previewIndex].thumbnailUrl ?: pages[previewIndex].imageUrl,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
              .fillMaxWidth()
              .aspectRatio(0.72f),
          )
          Text(
            text = "${previewIndex + 1} / ${pages.size}",
            style = MaterialTheme.typography.labelMedium,
            color = Color.White,
            modifier = Modifier.padding(vertical = 4.dp),
          )
        }
      }
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      val leftLabel = if (isRtl) "${pages.size}" else "${previewIndex + 1}"
      val rightLabel = if (isRtl) "${previewIndex + 1}" else "${pages.size}"

      Text(leftLabel, style = MaterialTheme.typography.labelMedium, color = Color.White)

      val layoutDir = if (isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr
      CompositionLocalProvider(LocalLayoutDirection provides layoutDir) {
        Slider(
          value = sliderValue,
          onValueChange = {
            isDragging = true
            sliderValue = it
          },
          onValueChangeFinished = {
            isDragging = false
            onJumpToPage(sliderValue.roundToInt())
          },
          valueRange = 0f..pages.lastIndex.toFloat().coerceAtLeast(1f),
          modifier = Modifier.weight(1f),
        )
      }

      Text(rightLabel, style = MaterialTheme.typography.labelMedium, color = Color.White)
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReaderSettingsSheet(
  state: ReaderUiState,
  onModeChange: (ReadingMode) -> Unit,
  onDualPageChange: (Boolean) -> Unit,
  onDualOffsetChange: (Boolean) -> Unit,
  onBgChange: (ReaderBackground) -> Unit,
  onKeepScreenOnChange: (Boolean) -> Unit,
  onVolumeKeyChange: (Boolean) -> Unit,
  onShowStampsChange: (Boolean) -> Unit,
  onDismiss: () -> Unit,
) {
  ModalBottomSheet(onDismissRequest = onDismiss) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 20.dp)
        .padding(bottom = 28.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Text("阅读设置", style = MaterialTheme.typography.titleLarge)

      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("翻页模式", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
          val modes = listOf(
            ReadingMode.RightToLeft to "日漫 RTL",
            ReadingMode.LeftToRight to "普通 LTR",
            ReadingMode.Webtoon to "条漫竖滑",
          )
          modes.forEachIndexed { idx, (mode, label) ->
            SegmentedButton(
              selected = state.readingMode == mode,
              onClick = { onModeChange(mode) },
              shape = SegmentedButtonDefaults.itemShape(idx, modes.size),
            ) { Text(label) }
          }
        }
      }

      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("背景色", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
          val bgs = listOf(
            ReaderBackground.Black to "纯黑",
            ReaderBackground.DarkGray to "深灰",
            ReaderBackground.White to "白色",
          )
          bgs.forEachIndexed { idx, (bg, label) ->
            SegmentedButton(
              selected = state.background == bg,
              onClick = { onBgChange(bg) },
              shape = SegmentedButtonDefaults.itemShape(idx, bgs.size),
            ) { Text(label) }
          }
        }
      }

      ReaderToggleRow("横屏原生双页", state.dualPageLandscape, onDualPageChange)
      ReaderToggleRow("双页封面单页偏移", state.dualPageOffsetCover, onDualOffsetChange)
      ReaderToggleRow("保持屏幕常亮", state.keepScreenOn, onKeepScreenOnChange)
      ReaderToggleRow("音量键翻页", state.volumeKeyNavigation, onVolumeKeyChange)
      ReaderToggleRow("显示页面批注 (Stamps)", state.showStamps, onShowStampsChange)
    }
  }
}

@Composable
private fun ReaderToggleRow(
  label: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(label, style = MaterialTheme.typography.bodyLarge)
    Switch(checked = checked, onCheckedChange = onCheckedChange)
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReaderTocSheet(
  entries: List<ToCEntry>,
  currentPage: Int,
  onSelectPage: (Int) -> Unit,
  onDismiss: () -> Unit,
) {
  ModalBottomSheet(onDismissRequest = onDismiss) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(bottom = 24.dp),
    ) {
      Text(
        text = "目录 / 分卷",
        style = MaterialTheme.typography.titleLarge,
        modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
      )
      LazyColumn(contentPadding = PaddingValues(vertical = 4.dp)) {
        items(entries) { entry ->
          val isCurrent = entry.page == currentPage
          ListItem(
            headlineContent = {
              Text(
                text = entry.name,
                color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
              )
            },
            trailingContent = {
              Text("第 ${entry.page + 1} 页", style = MaterialTheme.typography.labelMedium)
            },
            modifier = Modifier.clickable { onSelectPage(entry.page) },
          )
        }
      }
    }
  }
}
