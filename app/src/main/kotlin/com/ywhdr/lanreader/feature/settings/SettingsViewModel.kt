package com.ywhdr.lanreader.feature.settings

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import coil3.SingletonImageLoader
import com.ywhdr.lanreader.core.data.LrrRepository
import com.ywhdr.lanreader.core.model.AppPreferences
import com.ywhdr.lanreader.core.model.ReaderBackground
import com.ywhdr.lanreader.core.model.ReadingMode
import com.ywhdr.lanreader.core.model.ServerInfo
import com.ywhdr.lanreader.core.model.ServerProfile
import com.ywhdr.lanreader.core.model.ThemeMode
import com.ywhdr.lanreader.core.update.AppUpdateManager
import com.ywhdr.lanreader.core.update.UpdateState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class SettingsViewModel(
  val repository: LrrRepository,
  val updateManager: AppUpdateManager,
) : ViewModel() {

  val updateState: StateFlow<UpdateState> = updateManager.state

  private val _testResult = MutableStateFlow<Result<ServerInfo>?>(null)
  val testResult: StateFlow<Result<ServerInfo>?> = _testResult.asStateFlow()

  private val _isTesting = MutableStateFlow(false)
  val isTesting: StateFlow<Boolean> = _isTesting.asStateFlow()

  private val _message = MutableStateFlow<String?>(null)
  val message: StateFlow<String?> = _message.asStateFlow()

  private val _isRefreshingTags = MutableStateFlow(false)
  val isRefreshingTags: StateFlow<Boolean> = _isRefreshingTags.asStateFlow()

  fun testServerConnection(profile: ServerProfile) {
    viewModelScope.launch {
      _isTesting.value = true
      _testResult.value = null
      _testResult.value = repository.apiClient.testConnection(profile)
      _isTesting.value = false
    }
  }

  fun clearTestResult() {
    _testResult.value = null
  }

  fun saveServer(profile: ServerProfile, setActive: Boolean = true) {
    viewModelScope.launch {
      repository.preferencesRepository.saveServer(profile, setActive = setActive)
      _message.value = "已保存服务器「${profile.name}」"
    }
  }

  fun selectServer(serverId: String) {
    viewModelScope.launch {
      repository.preferencesRepository.setActiveServer(serverId)
      _message.value = "已切换当前服务器"
    }
  }

  fun deleteServer(serverId: String) {
    viewModelScope.launch {
      repository.preferencesRepository.deleteServer(serverId)
      _message.value = "已删除服务器配置"
    }
  }

  fun updatePreferences(transform: (AppPreferences) -> AppPreferences) {
    viewModelScope.launch {
      repository.preferencesRepository.updatePreferences(transform)
    }
  }

  fun setThemeMode(mode: ThemeMode) = updatePreferences { it.copy(themeMode = mode) }
  fun setDynamicColor(enabled: Boolean) = updatePreferences { it.copy(dynamicColor = enabled) }
  fun setDefaultReadingMode(mode: ReadingMode) = updatePreferences { it.copy(defaultReadingMode = mode) }
  fun setAutoWebtoon(enabled: Boolean) = updatePreferences { it.copy(autoWebtoon = enabled) }
  fun setDualPageLandscape(enabled: Boolean) = updatePreferences { it.copy(dualPageLandscape = enabled) }
  fun setDualPageOffsetCover(enabled: Boolean) = updatePreferences { it.copy(dualPageOffsetCover = enabled) }
  fun setReaderBackground(bg: ReaderBackground) = updatePreferences { it.copy(readerBackground = bg) }
  fun setKeepScreenOn(enabled: Boolean) = updatePreferences { it.copy(keepScreenOn = enabled) }
  fun setVolumeKeyNavigation(enabled: Boolean) = updatePreferences { it.copy(volumeKeyNavigation = enabled) }
  fun setShowStamps(enabled: Boolean) = updatePreferences { it.copy(showStamps = enabled) }
  fun setAutoCheckUpdates(enabled: Boolean) = updatePreferences { it.copy(autoCheckUpdates = enabled) }
  fun setIncludePrereleaseUpdates(enabled: Boolean) = updatePreferences { it.copy(includePrereleaseUpdates = enabled) }
  fun setGithubUpdateToken(token: String) {
    updatePreferences { it.copy(githubUpdateToken = token.trim()) }
    _message.value = if (token.isBlank()) "已清除 GitHub Token" else "已保存 GitHub Token"
  }

  fun checkForUpdates() {
    viewModelScope.launch {
      val prefs = repository.preferencesRepository.appPreferences.first()
      updateManager.checkForUpdate(
        includePrerelease = prefs.includePrereleaseUpdates,
        githubToken = prefs.githubUpdateToken,
        silentIfUpToDate = false,
      )
    }
  }

  fun refreshTagCache() {
    viewModelScope.launch {
      _isRefreshingTags.value = true
      repository.refreshTagCache()
        .onSuccess { tags -> _message.value = "标签词库已刷新（共 ${tags.size} 条）" }
        .onFailure { err -> _message.value = err.message ?: "刷新标签失败" }
      _isRefreshingTags.value = false
    }
  }

  fun clearImageCache(context: Context) {
    viewModelScope.launch {
      withContext(Dispatchers.IO) {
        val loader = SingletonImageLoader.get(context)
        loader.memoryCache?.clear()
        loader.diskCache?.clear()
      }
      _message.value = "已清理图片内存与磁盘缓存"
    }
  }

  fun clearTagCaches() {
    viewModelScope.launch {
      repository.localCacheRepository.clearTagCaches()
      _message.value = "已清理本地标签缓存"
    }
  }

  fun consumeMessage() {
    _message.value = null
  }
}
