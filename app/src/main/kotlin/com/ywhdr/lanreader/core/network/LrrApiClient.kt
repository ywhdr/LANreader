package com.ywhdr.lanreader.core.network

import com.ywhdr.lanreader.core.model.ArchiveItem
import com.ywhdr.lanreader.core.model.CategoryItem
import com.ywhdr.lanreader.core.model.SearchFilterState
import com.ywhdr.lanreader.core.model.ServerInfo
import com.ywhdr.lanreader.core.model.ServerProfile
import com.ywhdr.lanreader.core.model.StampAnnotation
import com.ywhdr.lanreader.core.model.TagSuggestion
import com.ywhdr.lanreader.core.model.TankoubonDetail
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Call
import okhttp3.Callback
import okhttp3.FormBody
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class SearchResultPage(
  val items: List<ArchiveItem>,
  val totalRecords: Int,
  val filteredRecords: Int,
)

sealed interface PageThumbGenResult {
  data object Complete : PageThumbGenResult
  data class Queued(val jobId: Int) : PageThumbGenResult
  data class Failed(val message: String) : PageThumbGenResult
}

data class MinionJobStatus(
  val state: String,
  val totalPages: Int,
  val processedPages: Set<Int>, // 0-based
)

class LrrApiException(
  val httpCode: Int,
  override val message: String,
) : IOException(message)

/**
 * Runs every API call (HTTP execution, response body streaming, and JSON decoding)
 * on [Dispatchers.IO] while never swallowing coroutine [CancellationException].
 */
private suspend inline fun <T> safeApiCall(crossinline block: suspend () -> T): Result<T> =
  withContext(Dispatchers.IO) {
    try {
      Result.success(block())
    } catch (ce: CancellationException) {
      throw ce
    } catch (t: Throwable) {
      Result.failure(t)
    }
  }

class LrrApiClient(
  val okHttpClient: OkHttpClient,
  val json: Json,
  private val activeProfileProvider: () -> ServerProfile?,
) {
  private fun requireProfile(): ServerProfile =
    activeProfileProvider() ?: throw LrrApiException(-1, "未配置 LANraragi 服务器")

  private fun baseUrlBuilder(profile: ServerProfile = requireProfile()): HttpUrl.Builder {
    val normalized = normalizeBaseUrl(profile.baseUrl)
    val parsed = normalized.toHttpUrlOrNull()
      ?: throw LrrApiException(-1, "无效的服务器地址: ${profile.baseUrl}")
    return parsed.newBuilder()
  }

  fun buildThumbnailUrl(
    id: String,
    isTankoubon: Boolean = id.startsWith("TANK_"),
    zeroBasedPage: Int? = null,
    noFallback: Boolean = true,
  ): String? {
    val profile = activeProfileProvider() ?: return null
    val base = normalizeBaseUrl(profile.baseUrl)
    if (base.isEmpty()) return null
    // Fast O(1) string path avoids OkHttp HttpUrl parsing inside LazyGrid scroll frames
    val path = if (isTankoubon) {
      "$base/api/tankoubons/$id/thumbnail"
    } else {
      "$base/api/archives/$id/thumbnail"
    }
    return buildString(path.length + 32) {
      append(path)
      var hasQuery = false
      if (!isTankoubon && zeroBasedPage != null) {
        append("?page=")
        append(zeroBasedPage + 1)
        hasQuery = true
      }
      if (noFallback) {
        append(if (hasQuery) "&no_fallback=true" else "?no_fallback=true")
      }
    }
  }

  fun resolvePageUrl(rawServerPath: String): String? {
    val profile = activeProfileProvider() ?: return null
    val base = normalizeBaseUrl(profile.baseUrl)
    if (base.isEmpty()) return null
    val cleanPath = rawServerPath.trim().removePrefix(".")
    if (cleanPath.startsWith("http://", ignoreCase = true) ||
      cleanPath.startsWith("https://", ignoreCase = true)
    ) {
      return cleanPath
    }
    val baseHttp = base.toHttpUrlOrNull() ?: return "$base$cleanPath"
    val basePathPrefix = baseHttp.encodedPath.trimEnd('/')
    val origin = "${baseHttp.scheme}://${baseHttp.host}${if (baseHttp.port != HttpUrl.defaultPort(baseHttp.scheme)) ":${baseHttp.port}" else ""}"
    return if (basePathPrefix.isNotEmpty() && cleanPath.startsWith("$basePathPrefix/")) {
      "$origin$cleanPath"
    } else if (cleanPath.startsWith("/")) {
      "$base$cleanPath"
    } else {
      "$base/$cleanPath"
    }
  }

  suspend fun testConnection(profile: ServerProfile): Result<ServerInfo> = safeApiCall {
    val url = baseUrlBuilder(profile)
      .addPathSegment("api")
      .addPathSegment("info")
      .build()
    val request = Request.Builder()
      .url(url)
      .applyServerHeaders(profile)
      .header(ServerAuthInterceptor.HEADER_SKIP_AUTO_AUTH, "true")
      .get()
      .build()
    val body = executeString(request)
    json.decodeFromString<ServerInfoDto>(body).toDomain()
  }

  suspend fun getServerInfo(): Result<ServerInfo> = safeApiCall {
    val url = baseUrlBuilder()
      .addPathSegment("api")
      .addPathSegment("info")
      .build()
    val body = executeString(Request.Builder().url(url).get().build())
    json.decodeFromString<ServerInfoDto>(body).toDomain()
  }

  suspend fun searchArchives(
    filter: SearchFilterState,
    start: Int,
    serverInfo: ServerInfo?,
  ): Result<SearchResultPage> = safeApiCall {
    val url = baseUrlBuilder()
      .addPathSegment("api")
      .addPathSegment("search")
      .apply {
        addQueryParameter("filter", filter.query)
        if (filter.categoryId.isNotBlank()) addQueryParameter("category", filter.categoryId)
        addQueryParameter("start", start.toString())
        addQueryParameter("sortby", filter.sortBy.apiValue)
        addQueryParameter("order", filter.sortOrder.apiValue)
        if (filter.newOnly) addQueryParameter("newonly", "true")
        if (filter.untaggedOnly) addQueryParameter("untaggedonly", "true")
        if (serverInfo != null && serverInfo.isAtLeast(0, 9, 30)) {
          addQueryParameter("groupby_tanks", filter.groupTankoubons.toString())
        }
        if (filter.hideCompleted) {
          addQueryParameter("hidecompleted", "true")
        }
      }
      .build()

    val response = executeRaw(Request.Builder().url(url).get().build())
    response.use { res ->
      if (res.code == 204) {
        return@safeApiCall SearchResultPage(emptyList(), 0, 0)
      }
      val body = res.body?.string().orEmpty()
      if (!res.isSuccessful) {
        throw parseApiError(res.code, body)
      }
      val dto = json.decodeFromString<SearchResponseDto>(body)
      SearchResultPage(
        items = dto.data.map { it.toDomain() },
        totalRecords = dto.recordsTotal.asFlexibleInt(0),
        filteredRecords = dto.recordsFiltered.asFlexibleInt(dto.data.size),
      )
    }
  }

  suspend fun getRandomArchives(
    filter: SearchFilterState,
    count: Int = 5,
    serverInfo: ServerInfo? = null,
  ): Result<List<ArchiveItem>> = safeApiCall {
    val url = baseUrlBuilder()
      .addPathSegment("api")
      .addPathSegment("search")
      .addPathSegment("random")
      .apply {
        if (filter.query.isNotBlank()) addQueryParameter("filter", filter.query)
        if (filter.categoryId.isNotBlank()) addQueryParameter("category", filter.categoryId)
        addQueryParameter("count", count.coerceIn(1, 50).toString())
        if (filter.newOnly) addQueryParameter("newonly", "true")
        if (filter.untaggedOnly) addQueryParameter("untaggedonly", "true")
        if (serverInfo != null && serverInfo.isAtLeast(0, 9, 30)) {
          addQueryParameter("groupby_tanks", filter.groupTankoubons.toString())
        }
        if (filter.hideCompleted) {
          addQueryParameter("hidecompleted", "true")
        }
      }
      .build()

    val body = executeString(Request.Builder().url(url).get().build())
    json.decodeFromString<RandomSearchResponseDto>(body).data.map { it.toDomain() }
  }

  suspend fun getArchiveMetadata(id: String): Result<ArchiveItem> = safeApiCall {
    val url = baseUrlBuilder()
      .addPathSegment("api")
      .addPathSegment("archives")
      .addPathSegment(id)
      .addPathSegment("metadata")
      .build()
    val body = executeString(Request.Builder().url(url).get().build())
    json.decodeFromString<ArchiveDto>(body).toDomain()
  }

  suspend fun getArchiveCategories(id: String): Result<List<CategoryItem>> = safeApiCall {
    val url = baseUrlBuilder()
      .addPathSegment("api")
      .addPathSegment("archives")
      .addPathSegment(id)
      .addPathSegment("categories")
      .build()
    val body = executeString(Request.Builder().url(url).get().build())
    json.decodeFromString<ArchiveCategoriesResponseDto>(body).categories.map { it.toDomain() }
  }

  suspend fun getArchiveFiles(id: String, force: Boolean = false): Result<List<String>> = safeApiCall {
    val url = baseUrlBuilder()
      .addPathSegment("api")
      .addPathSegment("archives")
      .addPathSegment(id)
      .addPathSegment("files")
      .apply {
        if (force) addQueryParameter("force", "true")
      }
      .build()
    val body = executeString(Request.Builder().url(url).get().build())
    val dto = json.decodeFromString<ArchiveFilesResponseDto>(body)
    val errText = dto.error.asFlexibleString()
    if (errText.isNotBlank()) {
      throw LrrApiException(500, errText)
    }
    val jobId = dto.job.asFlexibleInt(-1)
    if (force && jobId > 0) {
      waitForMinionJob(jobId)
    }
    dto.pages.mapNotNull { resolvePageUrl(it) }
  }

  suspend fun generatePageThumbnails(id: String): PageThumbGenResult = safeApiCall {
    val url = baseUrlBuilder()
      .addPathSegment("api")
      .addPathSegment("archives")
      .addPathSegment(id)
      .addPathSegment("files")
      .addPathSegment("thumbnails")
      .build()
    val response = executeRaw(Request.Builder().url(url).post(emptyRequestBody()).build())
    response.use { res ->
      val body = res.body?.string().orEmpty()
      when (res.code) {
        200 -> PageThumbGenResult.Complete
        202 -> {
          val jobId = runCatching {
            json.parseToJsonElement(body).jsonObject["job"]?.jsonPrimitive?.intOrNull
          }.getOrNull()
          if (jobId != null) PageThumbGenResult.Queued(jobId) else PageThumbGenResult.Complete
        }
        else -> PageThumbGenResult.Failed("HTTP ${res.code}")
      }
    }
  }.getOrElse { PageThumbGenResult.Failed(it.message ?: "生成缩略图失败") }

  suspend fun getMinionStatus(jobId: Int): Result<MinionJobStatus> = safeApiCall {
    val url = baseUrlBuilder()
      .addPathSegment("api")
      .addPathSegment("minion")
      .addPathSegment(jobId.toString())
      .build()
    val body = executeString(Request.Builder().url(url).get().build())
    val dto = json.decodeFromString<MinionJobDto>(body)
    val totalPages = dto.notes["total_pages"].asFlexibleInt(0)
    val processed = buildSet {
      for ((k, v) in dto.notes) {
        val pageNum = k.toIntOrNull() ?: continue
        if (v.asFlexibleString() == "processed") {
          add(pageNum - 1)
        }
      }
    }
    MinionJobStatus(state = dto.state.asFlexibleString(), totalPages = totalPages, processedPages = processed)
  }

  private suspend fun waitForMinionJob(jobId: Int) {
    repeat(60) {
      delay(250)
      val status = getMinionStatus(jobId).getOrNull() ?: return
      if (status.state == "finished" || status.state == "failed") return
    }
  }

  suspend fun updateProgress(
    id: String,
    zeroBasedPage: Int,
    isTankoubon: Boolean = id.startsWith("TANK_"),
  ): Result<Unit> = safeApiCall {
    val oneBasedPage = (zeroBasedPage + 1).coerceAtLeast(1)
    val url = baseUrlBuilder()
      .addPathSegment("api")
      .addPathSegment(if (isTankoubon) "tankoubons" else "archives")
      .addPathSegment(id)
      .addPathSegment("progress")
      .addPathSegment(oneBasedPage.toString())
      .build()
    executeString(Request.Builder().url(url).put(emptyRequestBody()).build())
  }

  suspend fun clearNewFlag(id: String): Result<Unit> = safeApiCall {
    val url = baseUrlBuilder()
      .addPathSegment("api")
      .addPathSegment("archives")
      .addPathSegment(id)
      .addPathSegment("isnew")
      .build()
    executeString(Request.Builder().url(url).delete().build())
  }

  suspend fun setNewFlag(id: String): Result<Unit> = safeApiCall {
    val url = baseUrlBuilder()
      .addPathSegment("api")
      .addPathSegment("archives")
      .addPathSegment(id)
      .addPathSegment("isnew")
      .build()
    executeString(Request.Builder().url(url).put(emptyRequestBody()).build())
  }

  suspend fun getCategories(): Result<List<CategoryItem>> = safeApiCall {
    val url = baseUrlBuilder()
      .addPathSegment("api")
      .addPathSegment("categories")
      .build()
    val body = executeString(Request.Builder().url(url).get().build())
    json.decodeFromString<List<CategoryDto>>(body).map { it.toDomain() }
  }

  suspend fun getBookmarkLink(): Result<String?> = safeApiCall {
    val url = baseUrlBuilder()
      .addPathSegment("api")
      .addPathSegment("categories")
      .addPathSegment("bookmark_link")
      .build()
    val body = executeString(Request.Builder().url(url).get().build())
    json.decodeFromString<BookmarkLinkResponseDto>(body).categoryId.asFlexibleString().takeIf { it.isNotBlank() }
  }

  suspend fun setBookmarkLink(categoryId: String): Result<Unit> = safeApiCall {
    val url = baseUrlBuilder()
      .addPathSegment("api")
      .addPathSegment("categories")
      .addPathSegment("bookmark_link")
      .addPathSegment(categoryId)
      .build()
    executeString(Request.Builder().url(url).put(emptyRequestBody()).build())
  }

  suspend fun createCategory(name: String, search: String? = null, pinned: Boolean = false): Result<String> = safeApiCall {
    val url = baseUrlBuilder()
      .addPathSegment("api")
      .addPathSegment("categories")
      .build()
    val form = FormBody.Builder()
      .add("name", name)
      .apply {
        if (!search.isNullOrBlank()) add("search", search)
        if (pinned) add("pinned", "true")
      }
      .build()
    val body = executeString(Request.Builder().url(url).put(form).build())
    val dto = json.decodeFromString<CreateCategoryResponseDto>(body)
    val createdId = dto.categoryId.asFlexibleString()
    if (createdId.isBlank()) {
      throw LrrApiException(500, dto.error.asFlexibleString("创建分类失败"))
    }
    createdId
  }

  suspend fun addToCategory(categoryId: String, archiveId: String): Result<Unit> = safeApiCall {
    val url = baseUrlBuilder()
      .addPathSegment("api")
      .addPathSegment("categories")
      .addPathSegment(categoryId)
      .addPathSegment(archiveId)
      .build()
    executeString(Request.Builder().url(url).put(emptyRequestBody()).build())
  }

  suspend fun removeFromCategory(categoryId: String, archiveId: String): Result<Unit> = safeApiCall {
    val url = baseUrlBuilder()
      .addPathSegment("api")
      .addPathSegment("categories")
      .addPathSegment(categoryId)
      .addPathSegment(archiveId)
      .build()
    executeString(Request.Builder().url(url).delete().build())
  }

  suspend fun getTagStats(): Result<List<TagSuggestion>> = safeApiCall {
    val url = baseUrlBuilder()
      .addPathSegment("api")
      .addPathSegment("database")
      .addPathSegment("stats")
      .build()
    val body = executeString(Request.Builder().url(url).get().build())
    json.decodeFromString<List<TagStatDto>>(body)
      .map { it.toDomain() }
      .sortedByDescending { it.weight }
  }

  suspend fun getTankoubonFull(id: String): Result<TankoubonDetail> = safeApiCall {
    val url = baseUrlBuilder()
      .addPathSegment("api")
      .addPathSegment("tankoubons")
      .addPathSegment(id)
      .addPathSegment("full")
      .addQueryParameter("page", "-1")
      .build()
    val body = executeString(Request.Builder().url(url).get().build())
    val wrapper = json.decodeFromString<TankoubonFullWrapperDto>(body)
    val tank = wrapper.result ?: throw LrrApiException(404, "未找到该单行本")

    val fullArchives = if (tank.fullData.isNotEmpty()) {
      tank.fullData.map { it.toDomain() }
    } else {
      tank.archives.mapNotNull { arcId -> getArchiveMetadata(arcId).getOrNull() }
    }

    val rawProgress = tank.progress.asFlexibleInt(0)
    val zeroBased = if (rawProgress > 0) rawProgress - 1 else 0
    val mergedTags = getTankoubonTags(id).getOrNull() ?: tank.tags.asFlexibleString()

    TankoubonDetail(
      id = tank.id.asFlexibleString().ifBlank { id },
      name = tank.name.asFlexibleString().ifBlank { id },
      summary = tank.summary.asFlexibleString(),
      tagsRaw = mergedTags,
      progress = zeroBased,
      archives = fullArchives,
    )
  }

  suspend fun getTankoubonTags(id: String): Result<String> = safeApiCall {
    val url = baseUrlBuilder()
      .addPathSegment("api")
      .addPathSegment("tankoubons")
      .addPathSegment(id)
      .addPathSegment("tags")
      .build()
    val body = executeString(Request.Builder().url(url).get().build())
    json.decodeFromString<TankoubonTagsResponseDto>(body).tags.asFlexibleString()
  }

  suspend fun getPageStamps(archiveId: String, zeroBasedPage: Int): Result<List<StampAnnotation>> = safeApiCall {
    val url = baseUrlBuilder()
      .addPathSegment("api")
      .addPathSegment("archives")
      .addPathSegment(archiveId)
      .addPathSegment("stamps")
      .addPathSegment((zeroBasedPage + 1).toString())
      .build()
    val body = executeString(Request.Builder().url(url).get().build())
    json.decodeFromString<PageStampsResponseDto>(body).stamps.map { it.toDomain() }
  }

  private fun emptyRequestBody(): RequestBody = ByteArray(0).toRequestBody(null, 0, 0)

  private suspend fun executeString(request: Request): String = withContext(Dispatchers.IO) {
    val response = executeRaw(request)
    response.use { res ->
      val body = res.body?.string().orEmpty()
      if (!res.isSuccessful) {
        throw parseApiError(res.code, body)
      }
      body
    }
  }

  private suspend fun executeRaw(request: Request): Response = withContext(Dispatchers.IO) {
    okHttpClient.newCall(request).await()
  }

  private fun parseApiError(code: Int, body: String): LrrApiException {
    val serverMessage = runCatching {
      val obj = json.parseToJsonElement(body).jsonObject
      obj["error"]?.jsonPrimitive?.content
        ?: obj["errors"]?.jsonArray?.firstOrNull()?.jsonObject?.let { err ->
          val path = err["path"]?.jsonPrimitive?.content.orEmpty()
          val msg = err["message"]?.jsonPrimitive?.content.orEmpty()
          if (path.isNotBlank()) "$path: $msg" else msg
        }
    }.getOrNull()
    val message = when {
      !serverMessage.isNullOrBlank() -> "HTTP $code: $serverMessage"
      code == 401 -> "鉴权失败（401），请检查 API Key 或服务器 No-Fun 模式设置"
      code == 403 -> "拒绝访问（403），请检查自定义 Header 或反代权限"
      code == 404 -> "接口或资源不存在（404），请确认 LANraragi 地址和子路径"
      else -> "服务器响应错误（HTTP $code）"
    }
    return LrrApiException(code, message)
  }

  private suspend fun Call.await(): Response = suspendCancellableCoroutine { cont ->
    cont.invokeOnCancellation { cancel() }
    enqueue(object : Callback {
      override fun onFailure(call: Call, e: IOException) {
        if (!cont.isCancelled) cont.resumeWithException(e)
      }

      override fun onResponse(call: Call, response: Response) {
        cont.resume(response)
      }
    })
  }
}
