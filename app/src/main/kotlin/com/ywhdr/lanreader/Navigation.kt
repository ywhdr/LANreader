package com.ywhdr.lanreader

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.CollectionsBookmark
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import com.ywhdr.lanreader.core.AppContainer
import com.ywhdr.lanreader.core.model.AppPreferences
import com.ywhdr.lanreader.core.ui.AppUpdateDialog
import kotlinx.coroutines.flow.first
import com.ywhdr.lanreader.feature.bookmarks.BookmarksScreen
import com.ywhdr.lanreader.feature.bookmarks.BookmarksViewModel
import com.ywhdr.lanreader.feature.detail.DetailScreen
import com.ywhdr.lanreader.feature.detail.DetailViewModel
import com.ywhdr.lanreader.feature.library.LibraryScreen
import com.ywhdr.lanreader.feature.library.LibraryViewModel
import com.ywhdr.lanreader.feature.reader.ReaderScreen
import com.ywhdr.lanreader.feature.reader.ReaderViewModel
import com.ywhdr.lanreader.feature.search.SearchScreen
import com.ywhdr.lanreader.feature.search.SearchViewModel
import com.ywhdr.lanreader.feature.settings.SettingsScreen
import com.ywhdr.lanreader.feature.settings.SettingsViewModel

private enum class HomeTab(
  val label: String,
  val icon: ImageVector,
) {
  Library("书库", Icons.Rounded.CollectionsBookmark),
  Bookmarks("收藏", Icons.Rounded.Bookmarks),
  Search("搜索", Icons.Rounded.Search),
  Settings("设置", Icons.Rounded.Settings),
}

@Composable
fun MainNavigation(container: AppContainer) {
  val backStack = rememberNavBackStack(HomeKey)
  var currentTab by rememberSaveable { mutableStateOf(HomeTab.Library) }
  var pendingSearchQuery by rememberSaveable { mutableStateOf<String?>(null) }

  val libraryVm: LibraryViewModel = viewModel(
    factory = simpleFactory { LibraryViewModel(container.repository) }
  )
  val bookmarksVm: BookmarksViewModel = viewModel(
    factory = simpleFactory { BookmarksViewModel(container.repository) }
  )
  val searchVm: SearchViewModel = viewModel(
    factory = simpleFactory { SearchViewModel(container.repository) }
  )
  val settingsVm: SettingsViewModel = viewModel(
    factory = simpleFactory { SettingsViewModel(container.repository, container.appUpdateManager) }
  )

  val prefs by container.preferencesRepository.appPreferences.collectAsState(initial = AppPreferences())
  val updateState by container.appUpdateManager.state.collectAsState()

  LaunchedEffect(Unit) {
    val initialPrefs = container.preferencesRepository.appPreferences.first()
    if (initialPrefs.autoCheckUpdates) {
      container.appUpdateManager.checkForUpdate(
        includePrerelease = initialPrefs.includePrereleaseUpdates,
        githubToken = initialPrefs.githubUpdateToken,
        silentIfUpToDate = true,
      )
    }
  }

  NavDisplay(
    backStack = backStack,
    onBack = { backStack.removeLastOrNull() },
    entryProvider = entryProvider {
      entry<HomeKey> {
        NavigationSuiteScaffold(
          navigationSuiteItems = {
            HomeTab.entries.forEach { tab ->
              item(
                icon = { Icon(tab.icon, contentDescription = tab.label) },
                label = { Text(tab.label) },
                selected = currentTab == tab,
                onClick = { currentTab = tab },
              )
            }
          },
        ) {
          when (currentTab) {
            HomeTab.Library -> LibraryScreen(
              viewModel = libraryVm,
              onOpenArchive = { item ->
                backStack.add(DetailKey(archiveId = item.id, isTankoubon = item.isTankoubon))
              },
              onOpenSettings = { currentTab = HomeTab.Settings },
            )
            HomeTab.Bookmarks -> BookmarksScreen(
              viewModel = bookmarksVm,
              onOpenArchive = { item ->
                backStack.add(DetailKey(archiveId = item.id, isTankoubon = item.isTankoubon))
              },
              onContinueRead = { archiveId, title, page, isTank ->
                backStack.add(
                  ReaderKey(
                    archiveId = archiveId,
                    title = title,
                    startPage = page,
                    isTankoubon = isTank,
                  )
                )
              },
              onOpenSettings = { currentTab = HomeTab.Settings },
            )
            HomeTab.Search -> SearchScreen(
              viewModel = searchVm,
              initialQuery = pendingSearchQuery,
              onInitialQueryConsumed = { pendingSearchQuery = null },
              onOpenArchive = { item ->
                backStack.add(DetailKey(archiveId = item.id, isTankoubon = item.isTankoubon))
              },
              onOpenSettings = { currentTab = HomeTab.Settings },
            )
            HomeTab.Settings -> SettingsScreen(viewModel = settingsVm)
          }
        }
      }

      entry<DetailKey> { key ->
        val detailVm = remember(key.archiveId, key.isTankoubon) {
          DetailViewModel(
            repository = container.repository,
            archiveId = key.archiveId,
            isTankoubon = key.isTankoubon,
          )
        }
        DetailScreen(
          viewModel = detailVm,
          onBack = { backStack.removeLastOrNull() },
          onStartReading = { archiveId, title, startPage, isTank ->
            backStack.add(
              ReaderKey(
                archiveId = archiveId,
                title = title,
                startPage = startPage,
                isTankoubon = isTank,
              )
            )
          },
          onOpenVolume = { vol ->
            backStack.add(DetailKey(archiveId = vol.id, isTankoubon = vol.isTankoubon))
          },
          onTagClick = { tagQuery ->
            pendingSearchQuery = tagQuery
            currentTab = HomeTab.Search
            while (backStack.size > 1) {
              backStack.removeLastOrNull()
            }
          },
        )
      }

      entry<ReaderKey> { key ->
        val readerVm = remember(key.archiveId, key.startPage, key.isTankoubon) {
          ReaderViewModel(
            repository = container.repository,
            archiveId = key.archiveId,
            initialTitle = key.title,
            startPage = key.startPage,
            isTankoubon = key.isTankoubon,
          )
        }
        ReaderScreen(
          viewModel = readerVm,
          onBack = { backStack.removeLastOrNull() },
        )
      }
    },
  )

  AppUpdateDialog(
    state = updateState,
    onDownload = { rel ->
      container.appUpdateManager.startDownloadAndInstall(rel, prefs.githubUpdateToken)
    },
    onCancelDownload = { container.appUpdateManager.cancelDownload() },
    onInstall = { rel, file -> container.appUpdateManager.triggerInstall(rel, file) },
    onOpenInstallPermission = { container.appUpdateManager.openUnknownSourcesSettings() },
    onDismiss = { container.appUpdateManager.dismiss() },
  )
}

@Suppress("UNCHECKED_CAST")
private fun <T : ViewModel> simpleFactory(creator: () -> T): ViewModelProvider.Factory =
  object : ViewModelProvider.Factory {
    override fun <VM : ViewModel> create(modelClass: Class<VM>): VM = creator() as VM
  }
