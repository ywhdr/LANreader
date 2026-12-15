package com.ywhdr.lanreader

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

@Serializable
data object HomeKey : NavKey

@Serializable
data class DetailKey(
  val archiveId: String,
  val isTankoubon: Boolean,
  val initialTitle: String = "",
  val initialPageCount: Int = 0,
  val initialProgress: Int = 0,
  val initialIsNew: Boolean = false,
  val transitionKey: String = archiveId,
) : NavKey

@Serializable
data class TagSearchKey(
  val query: String,
) : NavKey

@Serializable
data class ReaderKey(
  val archiveId: String,
  val title: String,
  val startPage: Int = 0,
  val isTankoubon: Boolean = false,
) : NavKey
