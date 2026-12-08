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
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull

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

internal fun JsonElement?.asFlexibleLong(default: Long = 0L): Long {
  val prim = this as? JsonPrimitive ?: return default
  prim.longOrNull?.let { return it }
  return prim.content.toLongOrNull() ?: default
}

internal fun JsonElement?.asFlexibleString(default: String = ""): String {
  if (this == null || this is JsonNull) return default
  val prim = this as? JsonPrimitive ?: return default
  return if (prim.isString) prim.content else prim.content
}

@Serializable
data class ServerInfoDto(
  val name: JsonElement? = null,
  val motd: JsonElement? = null,
  val version: JsonElement? = null,
  @SerialName("version_name") val versionName: JsonElement? = null,
  @SerialName("has_password") val hasPassword: JsonElement? = null,
  @SerialName("nofun_mode") val noFunMode: JsonElement? = null,
  @SerialName("server_tracks_progress") val serverTracksProgress: JsonElement? = null,
  @SerialName("authenticated_progress") val authenticatedProgress: JsonElement? = null,
  @SerialName("archives_per_page") val archivesPerPage: JsonElement? = null,
  @SerialName("total_pages_read") val totalPagesRead: JsonElement? = null,
  @SerialName("excluded_namespaces") val excludedNamespaces: List<String> = emptyList(),
) {
  fun toDomain(): ServerInfo = ServerInfo(
    name = name.asFlexibleString("LANraragi").ifBlank { "LANraragi" },
    motd = motd.asFlexibleString(),
    version = version.asFlexibleString("0.0.0"),
    versionName = versionName.asFlexibleString(),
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
  val name: JsonElement? = null,
  val page: JsonElement? = null,
)

@Serializable
data class ArchiveDto(
  val arcid: JsonElement? = null,
  val title: JsonElement? = null,
  val tags: JsonElement? = null,
  val summary: JsonElement? = null,
  val isnew: JsonElement? = null,
  val pagecount: JsonElement? = null,
  val progress: JsonElement? = null,
  val lastreadtime: JsonElement? = null,
  val toc: List<ToCDto>? = null,
) {
  fun toDomain(): ArchiveItem {
    val idStr = arcid.asFlexibleString()
    val rawProgress = progress.asFlexibleInt(0)
    val zeroBasedProgress = if (rawProgress > 0) rawProgress - 1 else 0
    return ArchiveItem(
      id = idStr,
      title = title.asFlexibleString().ifBlank { idStr },
      tagsRaw = tags.asFlexibleString(),
      summary = summary.asFlexibleString(),
      isNew = isnew.asFlexibleBoolean(false),
      pageCount = pagecount.asFlexibleInt(0),
      progress = zeroBasedProgress,
      lastReadTime = lastreadtime.asFlexibleLong(0L),
      toc = toc.orEmpty().map {
        ToCEntry(
          name = it.name.asFlexibleString(),
          page = (it.page.asFlexibleInt(1) - 1).coerceAtLeast(0),
        )
      },
      isTankoubon = idStr.startsWith("TANK_"),
    )
  }
}

@Serializable
data class SearchResponseDto(
  val recordsTotal: JsonElement? = null,
  val recordsFiltered: JsonElement? = null,
  val data: List<ArchiveDto> = emptyList(),
)

@Serializable
data class RandomSearchResponseDto(
  val recordsTotal: JsonElement? = null,
  val data: List<ArchiveDto> = emptyList(),
)

@Serializable
data class ArchiveFilesResponseDto(
  val pages: List<String> = emptyList(),
  val job: JsonElement? = null,
  val error: JsonElement? = null,
)

@Serializable
data class ArchiveCategoriesResponseDto(
  val categories: List<CategoryDto> = emptyList(),
)

@Serializable
data class CategoryDto(
  val id: JsonElement? = null,
  val name: JsonElement? = null,
  val search: JsonElement? = null,
  val pinned: JsonElement? = null,
  val archives: List<String> = emptyList(),
) {
  fun toDomain(): CategoryItem = CategoryItem(
    id = id.asFlexibleString(),
    name = name.asFlexibleString(),
    search = search.asFlexibleString(),
    pinned = pinned.asFlexibleBoolean(false),
    archiveIds = archives,
  )
}

@Serializable
data class BookmarkLinkResponseDto(
  @SerialName("category_id") val categoryId: JsonElement? = null,
  val success: JsonElement? = null,
  val error: JsonElement? = null,
)

@Serializable
data class CreateCategoryResponseDto(
  @SerialName("category_id") val categoryId: JsonElement? = null,
  val success: JsonElement? = null,
  val error: JsonElement? = null,
)

@Serializable
data class TagStatDto(
  val namespace: JsonElement? = null,
  val text: JsonElement? = null,
  val weight: JsonElement? = null,
) {
  fun toDomain(): TagSuggestion = TagSuggestion(
    namespace = namespace.asFlexibleString().lowercase(),
    text = text.asFlexibleString(),
    weight = weight.asFlexibleInt(0),
  )
}

@Serializable
data class TankoubonFullWrapperDto(
  val result: TankoubonFullDto? = null,
  val total: JsonElement? = null,
  val filtered: JsonElement? = null,
)

@Serializable
data class TankoubonFullDto(
  val id: JsonElement? = null,
  val name: JsonElement? = null,
  val summary: JsonElement? = null,
  val tags: JsonElement? = null,
  val progress: JsonElement? = null,
  val archives: List<String> = emptyList(),
  @SerialName("full_data") val fullData: List<ArchiveDto> = emptyList(),
)

@Serializable
data class TankoubonTagsResponseDto(
  val tags: JsonElement? = null,
)

@Serializable
data class MinionJobDto(
  val state: JsonElement? = null,
  val error: JsonElement? = null,
  val notes: Map<String, JsonElement> = emptyMap(),
)

@Serializable
data class StampDto(
  val id: JsonElement? = null,
  val content: JsonElement? = null,
  val position: List<Float> = emptyList(),
) {
  fun toDomain(): StampAnnotation = StampAnnotation(
    id = id.asFlexibleString(),
    content = content.asFlexibleString(),
    xPercent = position.getOrElse(0) { 50f }.coerceIn(0f, 100f),
    yPercent = position.getOrElse(1) { 50f }.coerceIn(0f, 100f),
  )
}

@Serializable
data class PageStampsResponseDto(
  val stamps: List<StampDto> = emptyList(),
)
