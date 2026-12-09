package com.ywhdr.lanreader.feature.reader

import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import coil3.SingletonImageLoader
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.size.Precision
import com.ywhdr.lanreader.core.data.LrrRepository
import com.ywhdr.lanreader.core.model.AppPreferences
import com.ywhdr.lanreader.core.model.ReaderBackground
import com.ywhdr.lanreader.core.model.ReadingMode
import com.ywhdr.lanreader.core.model.StampAnnotation
import com.ywhdr.lanreader.core.model.ToCEntry
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@Immutable
data class ReaderPage(
  val globalIndex: Int,
  val archiveId: String,
  val localPageIndex: Int,
  val imageUrl: String,
  val thumbnailUrl: String?,
)

@Immutable
sealed interface PageSpread {
  val primaryPageIndex: Int

  @Immutable
  data class Single(val page: ReaderPage) : PageSpread {
    override val primaryPageIndex: Int get() = page.globalIndex
  }

  @Immutable
  data class Double(val first: ReaderPage, val second: ReaderPage) : PageSpread {
    override val primaryPageIndex: Int get() = first.globalIndex
  }
}

@Immutable
data class ReaderUiState(
  val isLoading: Boolean = true,
  val error: String? = null,
  val title: String = "",
  val pages: List<ReaderPage> = emptyList(),
  val toc: List<ToCEntry> = emptyList(),
  val currentPage: Int = 0,
  val readingMode: ReadingMode = ReadingMode.RightToLeft,
  val dualPageLandscape: Boolean = true,
  val dualPageOffsetCover: Boolean = true,
  val background: ReaderBackground = ReaderBackground.Black,
  val keepScreenOn: Boolean = true,
  val volumeKeyNavigation: Boolean = false,
  val preloadAheadCount: Int = 3,
  val showStamps: Boolean = true,
  val currentStamps: List<StampAnnotation> = emptyList(),
  val message: String? = null,
)

class ReaderViewModel(
  val repository: LrrRepository,
  val archiveId: String,
  initialTitle: String,
  private val startPage: Int,
  val isTankoubon: Boolean,
) : ViewModel() {

  private val _uiState = MutableStateFlow(
    ReaderUiState(
      title = initialTitle,
      currentPage = startPage.coerceAtLeast(0),
    )
  )
  val uiState: StateFlow<ReaderUiState> = _uiState.asStateFlow()

  private var syncJob: Job? = null
  private val stampsCache = mutableMapOf<Pair<String, Int>, List<StampAnnotation>>()
  private val preloadedIndices = mutableSetOf<Int>()

  init {
    loadReaderData()
  }

  fun loadReaderData() {
    viewModelScope.launch {
      _uiState.update { it.copy(isLoading = true, error = null) }
      val prefs: AppPreferences = repository.preferencesRepository.appPreferences.first()

      if (isTankoubon) {
        repository.getTankoubonFull(archiveId).fold(
          onSuccess = { tank ->
            val volumePagesList = coroutineScope {
              tank.archives.map { vol ->
                async {
                  val urls = repository.getArchiveFiles(vol.id).getOrDefault(emptyList())
                  vol to urls
                }
              }.awaitAll()
            }

            val flatPages = mutableListOf<ReaderPage>()
            val mergedToc = mutableListOf<ToCEntry>()
            var offset = 0
            for ((vol, urls) in volumePagesList) {
              mergedToc.add(ToCEntry(vol.title, offset))
              for (entry in vol.toc) {
                mergedToc.add(ToCEntry("  ${entry.name}", offset + entry.page))
              }
              urls.forEachIndexed { localIdx, url ->
                flatPages.add(
                  ReaderPage(
                    globalIndex = offset + localIdx,
                    archiveId = vol.id,
                    localPageIndex = localIdx,
                    imageUrl = url,
                    thumbnailUrl = repository.thumbnailUrl(vol.id, false, localIdx, noFallback = true),
                  )
                )
              }
              offset += urls.size
            }

            if (flatPages.isEmpty()) {
              _uiState.update { it.copy(isLoading = false, error = "该单行本没有可读取的页面") }
              return@launch
            }

            val initialPage = startPage.coerceIn(0, flatPages.lastIndex)
            val resolvedMode = if (prefs.autoWebtoon && tank.isWebtoon) {
              ReadingMode.Webtoon
            } else {
              prefs.defaultReadingMode
            }

            _uiState.update {
              it.copy(
                isLoading = false,
                title = tank.name,
                pages = flatPages,
                toc = mergedToc,
                currentPage = initialPage,
                readingMode = resolvedMode,
                dualPageLandscape = prefs.dualPageLandscape,
                dualPageOffsetCover = prefs.dualPageOffsetCover,
                background = prefs.readerBackground,
                keepScreenOn = prefs.keepScreenOn,
                volumeKeyNavigation = prefs.volumeKeyNavigation,
                preloadAheadCount = prefs.preloadAheadCount,
                showStamps = prefs.showStamps,
              )
            }
            // Clear new flags for volumes inside tank
            tank.archives.filter { it.isNew }.forEach { vol ->
              launch { repository.clearNewFlag(vol.id) }
            }
            scheduleProgressSync(initialPage)
            loadStampsForCurrentPage(initialPage)
          },
          onFailure = { err ->
            _uiState.update { it.copy(isLoading = false, error = err.message ?: "无法加载单行本") }
          },
        )
      } else {
        coroutineScope {
          val metaDeferred = async { repository.getArchiveMetadata(archiveId).getOrNull() }
          val filesDeferred = async { repository.getArchiveFiles(archiveId) }

          val meta = metaDeferred.await()
          filesDeferred.await().fold(
            onSuccess = { urls ->
              if (urls.isEmpty()) {
                _uiState.update { it.copy(isLoading = false, error = "未在归档中发现可显示的图像页面") }
                return@coroutineScope
              }
              val flatPages = urls.mapIndexed { idx, url ->
                ReaderPage(
                  globalIndex = idx,
                  archiveId = archiveId,
                  localPageIndex = idx,
                  imageUrl = url,
                  thumbnailUrl = repository.thumbnailUrl(archiveId, false, idx, noFallback = true),
                )
              }
              val initialPage = startPage.coerceIn(0, flatPages.lastIndex)
              val resolvedMode = if (prefs.autoWebtoon && meta?.isWebtoon == true) {
                ReadingMode.Webtoon
              } else {
                prefs.defaultReadingMode
              }

              _uiState.update {
                it.copy(
                  isLoading = false,
                  title = meta?.title ?: it.title,
                  pages = flatPages,
                  toc = meta?.toc.orEmpty(),
                  currentPage = initialPage,
                  readingMode = resolvedMode,
                  dualPageLandscape = prefs.dualPageLandscape,
                  dualPageOffsetCover = prefs.dualPageOffsetCover,
                  background = prefs.readerBackground,
                  keepScreenOn = prefs.keepScreenOn,
                  volumeKeyNavigation = prefs.volumeKeyNavigation,
                  preloadAheadCount = prefs.preloadAheadCount,
                  showStamps = prefs.showStamps,
                )
              }
              if (meta == null || meta.isNew) {
                launch { repository.clearNewFlag(archiveId) }
              }
              scheduleProgressSync(initialPage)
              loadStampsForCurrentPage(initialPage)
            },
            onFailure = { err ->
              _uiState.update { it.copy(isLoading = false, error = err.message ?: "提取页面列表失败") }
            },
          )
        }
      }
    }
  }

  fun onPageChanged(newPageIndex: Int) {
    val state = _uiState.value
    if (state.pages.isEmpty()) return
    val clamped = newPageIndex.coerceIn(0, state.pages.lastIndex)
    if (clamped == state.currentPage) return

    _uiState.update { it.copy(currentPage = clamped) }
    scheduleProgressSync(clamped)
    loadStampsForCurrentPage(clamped)
  }

  fun preloadAround(pageIndex: Int, context: Context, viewportWidthPx: Int = 0, viewportHeightPx: Int = 0) {
    val state = _uiState.value
    if (state.pages.isEmpty()) return
    val loader = SingletonImageLoader.get(context)
    val start = (pageIndex - 1).coerceAtLeast(0)
    val end = (pageIndex + state.preloadAheadCount).coerceAtMost(state.pages.lastIndex)
    for (idx in start..end) {
      if (preloadedIndices.add(idx)) {
        val url = state.pages[idx].imageUrl
        val reqBuilder = ImageRequest.Builder(context)
          .data(url)
          .diskCachePolicy(CachePolicy.ENABLED)
          .memoryCachePolicy(CachePolicy.ENABLED)
          .precision(Precision.INEXACT)
          .crossfade(false)
        if (viewportWidthPx > 0 && viewportHeightPx > 0 && state.readingMode != ReadingMode.Webtoon) {
          reqBuilder.size(viewportWidthPx, viewportHeightPx)
        }
        loader.enqueue(reqBuilder.build())
      }
    }
  }

  private fun scheduleProgressSync(pageIndex: Int) {
    syncJob?.cancel()
    syncJob = viewModelScope.launch {
      delay(500)
      syncProgressNow(pageIndex)
    }
  }

  fun flushProgressSync() {
    val state = _uiState.value
    if (state.pages.isEmpty()) return
    syncJob?.cancel()
    viewModelScope.launch {
      syncProgressNow(state.currentPage)
    }
  }

  private suspend fun syncProgressNow(pageIndex: Int) {
    val state = _uiState.value
    if (state.pages.isEmpty()) return
    repository.syncProgress(
      id = archiveId,
      title = state.title,
      zeroBasedPage = pageIndex,
      pageCount = state.pages.size,
      isTankoubon = isTankoubon,
    )
  }

  private fun loadStampsForCurrentPage(pageIndex: Int) {
    val state = _uiState.value
    if (!state.showStamps) {
      _uiState.update { it.copy(currentStamps = emptyList()) }
      return
    }
    val page = state.pages.getOrNull(pageIndex) ?: return
    val key = page.archiveId to page.localPageIndex
    stampsCache[key]?.let { cached ->
      _uiState.update { it.copy(currentStamps = cached) }
      return
    }
    viewModelScope.launch {
      val stamps = repository.getPageStamps(page.archiveId, page.localPageIndex).getOrDefault(emptyList())
      stampsCache[key] = stamps
      if (_uiState.value.currentPage == pageIndex) {
        _uiState.update { it.copy(currentStamps = stamps) }
      }
    }
  }

  fun setReadingMode(mode: ReadingMode) {
    _uiState.update { it.copy(readingMode = mode) }
  }

  fun setDualPageLandscape(enabled: Boolean) {
    _uiState.update { it.copy(dualPageLandscape = enabled) }
  }

  fun setDualPageOffsetCover(enabled: Boolean) {
    _uiState.update { it.copy(dualPageOffsetCover = enabled) }
  }

  fun setBackground(bg: ReaderBackground) {
    _uiState.update { it.copy(background = bg) }
  }

  fun setKeepScreenOn(enabled: Boolean) {
    _uiState.update { it.copy(keepScreenOn = enabled) }
  }

  fun setVolumeKeyNavigation(enabled: Boolean) {
    _uiState.update { it.copy(volumeKeyNavigation = enabled) }
  }

  fun setShowStamps(enabled: Boolean) {
    _uiState.update { it.copy(showStamps = enabled) }
    if (enabled) {
      loadStampsForCurrentPage(_uiState.value.currentPage)
    } else {
      _uiState.update { it.copy(currentStamps = emptyList()) }
    }
  }

  fun toggleBookmark() {
    viewModelScope.launch {
      repository.toggleBookmark(archiveId)
        .onSuccess { added ->
          _uiState.update { it.copy(message = if (added) "已加入云端收藏" else "已取消云端收藏") }
        }
        .onFailure { err ->
          _uiState.update { it.copy(message = err.message ?: "收藏失败") }
        }
    }
  }

  fun consumeMessage() {
    _uiState.update { it.copy(message = null) }
  }

  override fun onCleared() {
    flushProgressSync()
    super.onCleared()
  }

  companion object {
    fun buildSpreads(pages: List<ReaderPage>, offsetCover: Boolean): List<PageSpread> {
      if (pages.isEmpty()) return emptyList()
      val result = mutableListOf<PageSpread>()
      var i = 0
      if (offsetCover) {
        result.add(PageSpread.Single(pages[0]))
        i = 1
      }
      while (i < pages.size) {
        if (i + 1 < pages.size) {
          result.add(PageSpread.Double(pages[i], pages[i + 1]))
          i += 2
        } else {
          result.add(PageSpread.Single(pages[i]))
          i += 1
        }
      }
      return result
    }

    fun spreadIndexForPage(spreads: List<PageSpread>, pageIndex: Int): Int {
      val idx = spreads.indexOfFirst { spread ->
        when (spread) {
          is PageSpread.Single -> spread.page.globalIndex == pageIndex
          is PageSpread.Double -> spread.first.globalIndex == pageIndex || spread.second.globalIndex == pageIndex
        }
      }
      return idx.coerceAtLeast(0)
    }
  }
}
