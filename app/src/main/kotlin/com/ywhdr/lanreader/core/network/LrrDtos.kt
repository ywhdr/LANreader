package com.ywhdr.lanreader.core.network

import com.ywhdr.lanreader.core.model.ArchiveItem
import com.ywhdr.lanreader.core.model.CategoryItem
import com.ywhdr.lanreader.core.model.ServerInfo
import com.ywhdr.lanreader.core.model.StampAnnotation
import com.ywhdr.lanreader.core.model.TagSuggestion
import com.ywhdr.lanreader.core.model.ToCEntry
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull

internal fun JsonElement?.asFlexibleBoolean(default: Boolean = false): Boolean {
  val prim = this as? JsonPrimitive ?: return default
  prim.booleanOrNull?.let { return it }
  prim.intOrNull?.let { return it != 0 }
  return when (prim.content.lowercase()) {
    "true", "1", "yes" -> true
    "false", "0", "no", "" -> false
    else -> default
  }
}

internal fun JsonElement?.asFlexibleInt(default: Int = 0): Int {
  val prim = this as? JsonPrimitive ?: return default
  prim.intOrNull?.let { return it }
  return prim.content.toIntOrNull() ?: default
}

@Serializable
data class ServerInfoDto(
  val name: String = "LANraragi",
  val motd: String? = null,
  val version: String = "0.0.0",
  @SerialName("version_name") val versionName: String? = null,
  @SerialName("has_password") val hasPassword: JsonElement? = null,
  @SerialName("nofun_mode") val noFunMode: JsonElement? = null,
  @SerialName("server_tracks_progress") val serverTracksProgress: JsonElement? = null,
  @SerialName("authenticated_progress") val authenticatedProgress: JsonElement? = null,
  @SerialName("archives_per_page") val archivesPerPage: JsonElement? = null,
  @SerialName("total_pages_read") val totalPagesRead: JsonElement? = null,
  @SerialName("excluded_namespaces") val excludedNamespaces: List<String> = emptyList(),
) {
  fun toDomain(): ServerInfo = ServerInfo(
    name = name,
    motd = motd.orEmpty(),
    version = version,
    versionName = versionName.orEmpty(),
    hasPassword = hasPassword.asFlexibleBoolean(false),
    noFunMode = noFunMode.asFlexibleBoolean(false),
    serverTracksProgress = serverTracksProgress.asFlexibleBoolean(true),
    authenticatedProgress = authenticatedProgress.asFlexibleBoolean(false),
    archivesPerPage = archivesPerPage.asFlexibleInt(50).coerceAtLeast(1),
    totalPagesRead = totalPagesRead.asFlexibleInt(0),
    excludedNamespaces = excludedNamespaces,
  )
}

@Serializable
data class ToCDto(
  val name: String = "",
  val page: Int = 1,
)

@Serializable
data class ArchiveDto(
  val arcid: String = "",
  val title: String = "",
  val tags: String = "",
  val summary: String? = null,
  val isnew: JsonElement? = null,
  val pagecount: Int? = null,
  val progress: Int? = null,
  val lastreadtime: Long? = null,
  val toc: List<ToCDto>? = null,
) {
  fun toDomain(): ArchiveItem {
    val rawProgress = progress ?: 0
    val zeroBasedProgress = if (rawProgress > 0) rawProgress - 1 else 0
    return ArchiveItem(
      id = arcid,
      title = title.ifBlank { arcid },
      tagsRaw = tags,
      summary = summary.orEmpty(),
      isNew = isnew.asFlexibleBoolean(false),
      pageCount = pagecount ?: 0,
      progress = zeroBasedProgress,
      lastReadTime = lastreadtime ?: 0L,
      toc = toc.orEmpty().map { ToCEntry(name = it.name, page = (it.page - 1).coerceAtLeast(0)) },
      isTankoubon = arcid.startsWith("TANK_"),
    )
  }
}

@Serializable
data class SearchResponseDto(
  val recordsTotal: Int = 0,
  val recordsFiltered: Int = 0,
  val data: List<ArchiveDto> = emptyList(),
)

@Serializable
data class RandomSearchResponseDto(
  val recordsTotal: Int = 0,
  val data: List<ArchiveDto> = emptyList(),
)

@Serializable
data class ArchiveFilesResponseDto(
  val pages: List<String> = emptyList(),
  val job: Int? = null,
  val error: String? = null,
)

@Serializable
data class ArchiveCategoriesResponseDto(
  val categories: List<CategoryDto> = emptyList(),
)

@Serializable
data class CategoryDto(
  val id: String = "",
  val name: String = "",
  val search: String? = null,
  val pinned: JsonElement? = null,
  val archives: List<String> = emptyList(),
) {
  fun toDomain(): CategoryItem = CategoryItem(
    id = id,
    name = name,
    search = search.orEmpty(),
    pinned = pinned.asFlexibleBoolean(false),
    archiveIds = archives,
  )
}

@Serializable
data class BookmarkLinkResponseDto(
  @SerialName("category_id") val categoryId: String? = null,
  val success: JsonElement? = null,
  val error: String? = null,
)

@Serializable
data class CreateCategoryResponseDto(
  @SerialName("category_id") val categoryId: String = "",
  val success: JsonElement? = null,
  val error: String? = null,
)

@Serializable
data class TagStatDto(
  val namespace: String = "",
  val text: String = "",
  val weight: Int = 0,
) {
  fun toDomain(): TagSuggestion = TagSuggestion(
    namespace = namespace.lowercase(),
    text = text,
    weight = weight,
  )
}

@Serializable
data class TankoubonFullWrapperDto(
  val result: TankoubonFullDto? = null,
  val total: Int = 0,
  val filtered: Int = 0,
)

@Serializable
data class TankoubonFullDto(
  val id: String = "",
  val name: String = "",
  val summary: String? = null,
  val tags: String? = null,
  val progress: Int? = null,
  val archives: List<String> = emptyList(),
  @SerialName("full_data") val fullData: List<ArchiveDto> = emptyList(),
)

@Serializable
data class TankoubonTagsResponseDto(
  val tags: String = "",
)

@Serializable
data class MinionJobDto(
  val state: String = "",
  val error: String? = null,
  val notes: Map<String, JsonElement> = emptyMap(),
)

@Serializable
data class StampDto(
  val id: String = "",
  val content: String = "",
  val position: List<Float> = emptyList(),
) {
  fun toDomain(): StampAnnotation = StampAnnotation(
    id = id,
    content = content,
    xPercent = position.getOrElse(0) { 50f }.coerceIn(0f, 100f),
    yPercent = position.getOrElse(1) { 50f }.coerceIn(0f, 100f),
  )
}

@Serializable
data class PageStampsResponseDto(
  val stamps: List<StampDto> = emptyList(),
)
