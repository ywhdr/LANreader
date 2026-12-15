package com.ywhdr.lanreader

import android.content.Context
import android.view.accessibility.AccessibilityManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.CollectionsBookmark
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.material3.adaptive.navigationsuite.rememberNavigationSuiteScaffoldState
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.LocalNavAnimatedContentScope
import androidx.navigation3.ui.NavDisplay
import androidx.paging.compose.collectAsLazyPagingItems
import com.ywhdr.lanreader.core.AppContainer
import com.ywhdr.lanreader.core.model.AppPreferences
import com.ywhdr.lanreader.core.model.ArchiveItem
import com.ywhdr.lanreader.core.ui.AppUpdateDialog
import com.ywhdr.lanreader.core.ui.LocalAnimatedVisibilityScope
import com.ywhdr.lanreader.core.ui.LocalSharedTransitionScope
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
import com.ywhdr.lanreader.feature.search.TagSearchScreen
import com.ywhdr.lanreader.feature.search.TagSearchViewModel
import com.ywhdr.lanreader.feature.settings.SettingsScreen
import com.ywhdr.lanreader.feature.settings.SettingsViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first

private enum class HomeTab(
  val label: String,
  val icon: ImageVector,
) {
  Library("书库", Icons.Rounded.CollectionsBookmark),
  Bookmarks("收藏", Icons.Rounded.Bookmarks),
  Search("搜索", Icons.Rounded.Search),
  Settings("设置", Icons.Rounded.Settings),
}

@OptIn(ExperimentalSharedTransitionApi::class, ExperimentalMaterial3Api::class)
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

  // Hoist Paging items, scroll states, and top/bottom bar visibility above NavDisplay so returning
  // from Detail/Reader/TagSearch renders Frame 1 at the exact prior scroll & chrome position,
  // enabling pixel-accurate shared-element return transitions ("从哪里来，回哪里去").
  val libraryPagingItems = libraryVm.archives.collectAsLazyPagingItems()
  val libraryGridState = rememberLazyGridState()
  val libraryListState = rememberLazyListState()
  val libraryTopAppBarState = rememberTopAppBarState()

  val bookmarksPagingItems = bookmarksVm.bookmarkedArchives.collectAsLazyPagingItems()
  val bookmarksGridState = rememberLazyGridState()

  val searchPagingItems = searchVm.results.collectAsLazyPagingItems()
  val searchResultsGridState = rememberLazyGridState()
  val searchHistoryListState = rememberLazyListState()

  val navigationSuiteState = rememberNavigationSuiteScaffoldState()
  val isCompactWidth = LocalConfiguration.current.screenWidthDp < 600
  val isTouchExplorationEnabled = rememberTouchExplorationEnabled()
  var isChromeVisible by rememberSaveable { mutableStateOf(true) }
  var libraryScrollToTopTick by remember { mutableIntStateOf(0) }
  var searchScrollToTopTick by remember { mutableIntStateOf(0) }

  var previousTab by remember { mutableStateOf(currentTab) }
  LaunchedEffect(currentTab) {
    if (currentTab != previousTab) {
      previousTab = currentTab
      isChromeVisible = true
    }
  }

  val shouldShowNavigation = isChromeVisible || !isCompactWidth || isTouchExplorationEnabled
  LaunchedEffect(shouldShowNavigation) {
    if (shouldShowNavigation) {
      navigationSuiteState.show()
    } else {
      navigationSuiteState.hide()
    }
  }

  // Keep DetailViewModel instances alive while on backStack (+ brief grace period for exit animations)
  // so returning from Reader / TagSearch / Tankoubon Volume has Frame-1 data for shared-element return.
  val activeDetailKeys = backStack.filterIsInstance<DetailKey>().map {
    "${it.archiveId}_${it.isTankoubon}_${it.transitionKey}"
  }.toSet()
  val detailViewModels = remember { mutableMapOf<String, DetailViewModel>() }
  LaunchedEffect(activeDetailKeys) {
    delay(600)
    detailViewModels.keys.retainAll(activeDetailKeys)
  }

  // Keep TagSearch paging + scroll state alive while the TagSearchKey remains on the back stack.
  val activeTagQueries = backStack.filterIsInstance<TagSearchKey>().map { it.query }.distinct()
  val tagViewModels = remember { mutableMapOf<String, TagSearchViewModel>() }
  LaunchedEffect(activeTagQueries) {
    delay(600)
    tagViewModels.keys.retainAll(activeTagQueries.toSet())
  }
  val tagSearchStates = activeTagQueries.associateWith { query ->
    key(query) {
      val vm = tagViewModels.getOrPut(query) { TagSearchViewModel(container.repository, query) }
      val items = vm.results.collectAsLazyPagingItems()
      val gridState = rememberLazyGridState()
      Triple(vm, items, gridState)
    }
  }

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

  fun openDetail(item: ArchiveItem, transitionKey: String) {
    backStack.add(
      DetailKey(
        archiveId = item.id,
        isTankoubon = item.isTankoubon,
        initialTitle = item.title,
        initialPageCount = item.pageCount,
        initialProgress = item.progress,
        initialIsNew = item.isNew,
        transitionKey = transitionKey,
      )
    )
  }

  SharedTransitionLayout {
    CompositionLocalProvider(LocalSharedTransitionScope provides this) {
      NavDisplay(
        backStack = backStack,
        onBack = { backStack.removeLastOrNull() },
        transitionSpec = {
          fadeIn(animationSpec = tween(240)) togetherWith fadeOut(animationSpec = tween(180))
        },
        popTransitionSpec = {
          fadeIn(animationSpec = tween(200)) togetherWith fadeOut(animationSpec = tween(220))
        },
        predictivePopTransitionSpec = { _ ->
          fadeIn(animationSpec = tween(200)) togetherWith fadeOut(animationSpec = tween(220))
        },
        entryProvider = entryProvider {
          entry<HomeKey> {
            CompositionLocalProvider(LocalAnimatedVisibilityScope provides LocalNavAnimatedContentScope.current) {
              NavigationSuiteScaffold(
                state = navigationSuiteState,
                navigationSuiteItems = {
                  HomeTab.entries.forEach { tab ->
                    item(
                      icon = { Icon(tab.icon, contentDescription = tab.label) },
                      label = { Text(tab.label) },
                      selected = currentTab == tab,
                      onClick = {
                        if (currentTab == tab) {
                          isChromeVisible = true
                          when (tab) {
                            HomeTab.Library -> libraryScrollToTopTick++
                            HomeTab.Search -> searchScrollToTopTick++
                            else -> Unit
                          }
                        } else {
                          currentTab = tab
                        }
                      },
                    )
                  }
                },
              ) {
                when (currentTab) {
                  HomeTab.Library -> LibraryScreen(
                    viewModel = libraryVm,
                    pagingItems = libraryPagingItems,
                    gridState = libraryGridState,
                    listState = libraryListState,
                    topAppBarState = libraryTopAppBarState,
                    isChromeVisible = isChromeVisible,
                    onChromeVisibilityChange = { visible -> isChromeVisible = visible },
                    scrollToTopTick = libraryScrollToTopTick,
                    onOpenArchive = ::openDetail,
                    onOpenSettings = { currentTab = HomeTab.Settings },
                  )
                  HomeTab.Bookmarks -> BookmarksScreen(
                    viewModel = bookmarksVm,
                    pagingItems = bookmarksPagingItems,
                    gridState = bookmarksGridState,
                    onOpenArchive = ::openDetail,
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
                    pagingItems = searchPagingItems,
                    resultsGridState = searchResultsGridState,
                    historyListState = searchHistoryListState,
                    isChromeVisible = isChromeVisible,
                    onChromeVisibilityChange = { visible -> isChromeVisible = visible },
                    scrollToTopTick = searchScrollToTopTick,
                    onOpenArchive = ::openDetail,
                    onOpenSettings = { currentTab = HomeTab.Settings },
                  )
                  HomeTab.Settings -> SettingsScreen(viewModel = settingsVm)
                }
              }
            }
          }

          entry<DetailKey> { key ->
            // Commit back only on gesture completion so starting/cancelling an edge swipe
            // does not prematurely trigger SharedTransitionLayout's return animation.
            BackHandler(enabled = backStack.lastOrNull() == key) {
              backStack.removeLastOrNull()
            }
            CompositionLocalProvider(LocalAnimatedVisibilityScope provides LocalNavAnimatedContentScope.current) {
              val cacheKey = "${key.archiveId}_${key.isTankoubon}_${key.transitionKey}"
              val detailVm = remember(cacheKey) {
                detailViewModels.getOrPut(cacheKey) {
                  DetailViewModel(
                    repository = container.repository,
                    archiveId = key.archiveId,
                    isTankoubon = key.isTankoubon,
                    initialTitle = key.initialTitle,
                    initialPageCount = key.initialPageCount,
                    initialProgress = key.initialProgress,
                    initialIsNew = key.initialIsNew,
                  )
                }
              }
              DetailScreen(
                viewModel = detailVm,
                transitionKey = key.transitionKey,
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
                onOpenVolume = ::openDetail,
                onTagClick = { tagQuery ->
                  backStack.add(TagSearchKey(query = tagQuery))
                },
              )
            }
          }

          entry<TagSearchKey> { key ->
            BackHandler(enabled = backStack.lastOrNull() == key) {
              backStack.removeLastOrNull()
            }
            CompositionLocalProvider(LocalAnimatedVisibilityScope provides LocalNavAnimatedContentScope.current) {
              val liveTriple = tagSearchStates[key.query]
              val retainedTriple = remember(key.query) { liveTriple }
              val stateTriple = liveTriple ?: retainedTriple
              val tagVm = stateTriple?.first ?: remember(key.query) {
                tagViewModels.getOrPut(key.query) { TagSearchViewModel(container.repository, key.query) }
              }
              val tagItems = stateTriple?.second ?: tagVm.results.collectAsLazyPagingItems()
              val tagGridState = stateTriple?.third ?: rememberLazyGridState()

              TagSearchScreen(
                viewModel = tagVm,
                pagingItems = tagItems,
                gridState = tagGridState,
                onBack = { backStack.removeLastOrNull() },
                onOpenArchive = ::openDetail,
              )
            }
          }

          entry<ReaderKey> { key ->
            BackHandler(enabled = backStack.lastOrNull() == key) {
              backStack.removeLastOrNull()
            }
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
    }
  }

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

@Composable
private fun rememberTouchExplorationEnabled(): Boolean {
  val context = LocalContext.current
  val am = remember(context) {
    context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
  }
  var enabled by remember(am) { mutableStateOf(am?.isTouchExplorationEnabled == true) }
  DisposableEffect(am) {
    if (am == null) return@DisposableEffect onDispose {}
    val listener = AccessibilityManager.TouchExplorationStateChangeListener { isEnabled ->
      enabled = isEnabled
    }
    am.addTouchExplorationStateChangeListener(listener)
    onDispose { am.removeTouchExplorationStateChangeListener(listener) }
  }
  return enabled
}

@Suppress("UNCHECKED_CAST")
private fun <T : ViewModel> simpleFactory(creator: () -> T): ViewModelProvider.Factory =
  object : ViewModelProvider.Factory {
    override fun <VM : ViewModel> create(modelClass: Class<VM>): VM = creator() as VM
  }
