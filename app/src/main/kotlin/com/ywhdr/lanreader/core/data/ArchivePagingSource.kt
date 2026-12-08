package com.ywhdr.lanreader.core.data

import androidx.paging.PagingSource
import androidx.paging.PagingState
import com.ywhdr.lanreader.core.model.ArchiveItem
import com.ywhdr.lanreader.core.model.SearchFilterState
import com.ywhdr.lanreader.core.model.ServerInfo
import com.ywhdr.lanreader.core.network.LrrApiClient

/**
 * Direct online PagingSource backed by LANraragi `/api/search`.
 * LANraragi controls page size via `archives_per_page` and paginates by `start` offset.
 */
class ArchivePagingSource(
  private val apiClient: LrrApiClient,
  private val filter: SearchFilterState,
  private val serverInfoProvider: () -> ServerInfo?,
) : PagingSource<Int, ArchiveItem>() {

  override fun getRefreshKey(state: PagingState<Int, ArchiveItem>): Int? {
    val anchor = state.anchorPosition ?: return null
    val pageSize = serverInfoProvider()?.archivesPerPage?.coerceAtLeast(1) ?: 50
    return (anchor / pageSize) * pageSize
  }

  override suspend fun load(params: LoadParams<Int>): LoadResult<Int, ArchiveItem> {
    val start = params.key ?: 0
    val info = serverInfoProvider()
    val result = apiClient.searchArchives(filter = filter, start = start, serverInfo = info)
    return result.fold(
      onSuccess = { page ->
        val items = page.items
        val nextStart = start + items.size
        val nextKey = if (items.isEmpty() || nextStart >= page.filteredRecords) null else nextStart
        val prevKey = if (start <= 0) null else (start - (info?.archivesPerPage ?: 50)).coerceAtLeast(0)
        LoadResult.Page(
          data = items,
          prevKey = prevKey,
          nextKey = nextKey,
        )
      },
      onFailure = { error ->
        LoadResult.Error(error)
      },
    )
  }
}
