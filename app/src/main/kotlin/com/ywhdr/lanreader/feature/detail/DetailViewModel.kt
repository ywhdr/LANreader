package com.ywhdr.lanreader.feature.detail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ywhdr.lanreader.core.data.LrrRepository
import com.ywhdr.lanreader.core.model.ArchiveItem
import com.ywhdr.lanreader.core.model.CategoryItem
import com.ywhdr.lanreader.core.model.TankoubonDetail
import com.ywhdr.lanreader.core.network.PageThumbGenResult
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class DetailUiState(
  val isLoading: Boolean = true,
  val error: String? = null,
  val archive: ArchiveItem? = null,
  val tankoubon: TankoubonDetail? = null,
  val categories: List<CategoryItem> = emptyList(),
  val previewThumbsReady: Boolean = false,
  val previewGeneratingProgress: String? = null,
  val showPagePreviews: Boolean = false,
  val message: String? = null,
)

class DetailViewModel(
  val repository: LrrRepository,
  val archiveId: String,
  val isTankoubon: Boolean,
  initialTitle: String = "",
  initialPageCount: Int = 0,
  initialProgress: Int = 0,
  initialIsNew: Boolean = false,
) : ViewModel() {

  private val _uiState = MutableStateFlow(
    DetailUiState(
      isLoading = true,
      archive = if (initialTitle.isNotBlank()) {
        val override = repository.progressOverrides.value[archiveId]
        ArchiveItem(
          id = archiveId,
          title = initialTitle,
          pageCount = initialPageCount,
          progress = override?.first ?: initialProgress,
          isNew = override?.second ?: initialIsNew,
          isTankoubon = isTankoubon,
        )
      } else null,
    )
  )
  val uiState: StateFlow<DetailUiState> = _uiState.asStateFlow()

  init {
    load()
  }

  fun load() {
    viewModelScope.launch {
      _uiState.update { it.copy(isLoading = true, error = null) }
      if (isTankoubon) {
        repository.getTankoubonFull(archiveId)
          .onSuccess { tank ->
            _uiState.update {
              it.copy(
                isLoading = false,
                tankoubon = tank,
                archive = ArchiveItem(
                  id = tank.id,
                  title = tank.name,
                  tagsRaw = tank.tagsRaw,
                  summary = tank.summary,
                  pageCount = tank.totalPages,
                  progress = tank.progress,
                  isTankoubon = true,
                  tankArchives = tank.archives.map { a -> a.id },
                ),
              )
            }
          }
          .onFailure { err ->
            _uiState.update { it.copy(isLoading = false, error = err.message ?: "加载单行本失败") }
          }
      } else {
        repository.getArchiveMetadata(archiveId)
          .onSuccess { arc ->
            val cats = repository.getArchiveCategories(archiveId).getOrDefault(emptyList())
            val override = repository.progressOverrides.value[archiveId]
            val merged = if (override != null) {
              arc.copy(progress = override.first, isNew = override.second)
            } else arc
            _uiState.update {
              it.copy(
                isLoading = false,
                archive = merged,
                categories = cats,
              )
            }
          }
          .onFailure { err ->
            _uiState.update { it.copy(isLoading = false, error = err.message ?: "加载归档详情失败") }
          }
      }
    }
  }

  fun toggleBookmark() {
    viewModelScope.launch {
      repository.toggleBookmark(archiveId)
        .onSuccess { added ->
          _uiState.update { it.copy(message = if (added) "已加入云端收藏" else "已从云端收藏移除") }
        }
        .onFailure { err ->
          _uiState.update { it.copy(message = err.message ?: "操作失败") }
        }
    }
  }

  fun clearNewFlag() {
    if (isTankoubon) return
    viewModelScope.launch {
      repository.clearNewFlag(archiveId)
      _uiState.update { state ->
        state.copy(
          archive = state.archive?.copy(isNew = false),
          message = "已清除未读标记",
        )
      }
    }
  }

  fun loadPagePreviews() {
    if (isTankoubon) return
    _uiState.update { it.copy(showPagePreviews = true) }
    if (_uiState.value.previewThumbsReady) return

    viewModelScope.launch {
      val currentArc = _uiState.value.archive
      if (currentArc != null && currentArc.pageCount <= 0) {
        // Trigger file list extraction so we know exact page count
        val pages = repository.getArchiveFiles(archiveId).getOrNull()
        if (!pages.isNullOrEmpty()) {
          _uiState.update { state ->
            state.copy(archive = state.archive?.copy(pageCount = pages.size))
          }
        }
      }

      when (val gen = repository.generatePageThumbnails(archiveId)) {
        PageThumbGenResult.Complete -> {
          _uiState.update { it.copy(previewThumbsReady = true, previewGeneratingProgress = null) }
        }
        is PageThumbGenResult.Queued -> {
          _uiState.update { it.copy(previewGeneratingProgress = "服务端正在生成缩略图…") }
          var done = false
          while (isActive && !done) {
            delay(350)
            val status = repository.getMinionStatus(gen.jobId).getOrNull() ?: break
            if (status.totalPages > 0) {
              _uiState.update {
                it.copy(
                  previewGeneratingProgress = "正在生成缩略图 ${status.processedPages.size}/${status.totalPages}",
                )
              }
            }
            if (status.state == "finished" || status.state == "failed") {
              done = true
            }
          }
          _uiState.update { it.copy(previewThumbsReady = true, previewGeneratingProgress = null) }
        }
        is PageThumbGenResult.Failed -> {
          // Even if bulk endpoint isn't supported on older server, still show thumbnails on demand
          _uiState.update { it.copy(previewThumbsReady = true, previewGeneratingProgress = null) }
        }
      }
    }
  }

  fun consumeMessage() {
    _uiState.update { it.copy(message = null) }
  }
}
