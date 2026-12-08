package com.ywhdr.lanreader.core.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import com.ywhdr.lanreader.BuildConfig
import com.ywhdr.lanreader.core.model.SemVer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

@Serializable
data class GitHubReleaseDto(
  @SerialName("tag_name") val tagName: String = "",
  val name: String = "",
  val body: String = "",
  val draft: Boolean = false,
  val prerelease: Boolean = false,
  @SerialName("html_url") val htmlUrl: String = "",
  @SerialName("published_at") val publishedAt: String = "",
  val assets: List<GitHubAssetDto> = emptyList(),
)

@Serializable
data class GitHubAssetDto(
  val id: Long = 0L,
  val name: String = "",
  val size: Long = 0L,
  val url: String = "",
  @SerialName("browser_download_url") val browserDownloadUrl: String = "",
)

data class AppReleaseInfo(
  val tagName: String,
  val versionName: String,
  val title: String,
  val releaseNotes: String,
  val isPrerelease: Boolean,
  val htmlUrl: String,
  val assetName: String,
  val assetSizeBytes: Long,
  val assetApiUrl: String,
  val browserDownloadUrl: String,
)

sealed interface UpdateState {
  data object Idle : UpdateState
  data object Checking : UpdateState
  data class UpToDate(val currentVersion: String) : UpdateState
  data class Available(val release: AppReleaseInfo) : UpdateState
  data class Downloading(
    val release: AppReleaseInfo,
    val bytesDownloaded: Long,
    val totalBytes: Long,
  ) : UpdateState {
    val progress: Float
      get() = if (totalBytes > 0L) (bytesDownloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
  }
  data class ReadyToInstall(val release: AppReleaseInfo, val apkFile: File) : UpdateState
  data class PermissionRequired(val release: AppReleaseInfo, val apkFile: File) : UpdateState
  data class Error(val message: String) : UpdateState
}

class AppUpdateManager(
  private val context: Context,
  private val json: Json,
  private val repoOwner: String = DEFAULT_REPO_OWNER,
  private val repoName: String = DEFAULT_REPO_NAME,
) {
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

  private val githubClient = OkHttpClient.Builder()
    .connectTimeout(15, TimeUnit.SECONDS)
    .readTimeout(60, TimeUnit.SECONDS)
    .followRedirects(true)
    .followSslRedirects(true)
    .build()

  private val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)
  val state: StateFlow<UpdateState> = _state.asStateFlow()

  private var downloadJob: Job? = null

  fun checkForUpdate(
    includePrerelease: Boolean,
    githubToken: String,
    silentIfUpToDate: Boolean = false,
  ) {
    if (_state.value is UpdateState.Checking || _state.value is UpdateState.Downloading) return
    scope.launch {
      if (!silentIfUpToDate) {
        _state.value = UpdateState.Checking
      }
      val result = fetchLatestRelease(includePrerelease = includePrerelease, token = githubToken)
      result.fold(
        onSuccess = { latest ->
          val currentVer = BuildConfig.VERSION_NAME
          if (latest != null && isNewerVersion(latest.versionName, currentVer)) {
            _state.value = UpdateState.Available(latest)
          } else if (!silentIfUpToDate) {
            _state.value = UpdateState.UpToDate(currentVer)
          }
        },
        onFailure = { err ->
          if (!silentIfUpToDate) {
            _state.value = UpdateState.Error(err.message ?: "检查更新失败")
          }
        },
      )
    }
  }

  fun startDownloadAndInstall(
    release: AppReleaseInfo,
    githubToken: String,
  ) {
    downloadJob?.cancel()
    downloadJob = scope.launch {
      val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
      // Remove stale APKs from previous updates
      updatesDir.listFiles()?.forEach { file ->
        if (file.name != release.assetName) file.delete()
      }

      val targetFile = File(updatesDir, release.assetName.ifBlank { "LANreader-update.apk" })
      val partFile = File(updatesDir, "${targetFile.name}.part")

      // If exact file already downloaded & matches expected size, skip download
      if (targetFile.exists() && release.assetSizeBytes > 0 && targetFile.length() == release.assetSizeBytes) {
        triggerInstall(release, targetFile)
        return@launch
      }

      _state.value = UpdateState.Downloading(release, 0L, release.assetSizeBytes)

      try {
        val useApiAssetUrl = githubToken.isNotBlank() && release.assetApiUrl.isNotBlank()
        val downloadUrl = if (useApiAssetUrl) release.assetApiUrl else release.browserDownloadUrl
        val reqBuilder = Request.Builder()
          .url(downloadUrl)
          .header("User-Agent", "LANreader/${BuildConfig.VERSION_NAME}")
        if (useApiAssetUrl) {
          reqBuilder.header("Accept", "application/octet-stream")
          reqBuilder.header("Authorization", "Bearer ${githubToken.trim()}")
        }

        githubClient.newCall(reqBuilder.build()).execute().use { res ->
          if (!res.isSuccessful) {
            val hint = when (res.code) {
              401, 403, 404 -> "下载失败（HTTP ${res.code}），私有仓库请检查 GitHub Token 权限（需含 repo / contents:read）"
              else -> "下载安装包失败（HTTP ${res.code}）"
            }
            _state.value = UpdateState.Error(hint)
            return@launch
          }

          val body = res.body ?: run {
            _state.value = UpdateState.Error("安装包响应为空")
            return@launch
          }

          val totalBytes = body.contentLength().takeIf { it > 0L } ?: release.assetSizeBytes
          var downloaded = 0L
          var lastEmitTime = 0L

          body.byteStream().use { input ->
            FileOutputStream(partFile).use { output ->
              val buffer = ByteArray(16 * 1024)
              while (isActive) {
                val read = input.read(buffer)
                if (read == -1) break
                output.write(buffer, 0, read)
                downloaded += read
                val now = System.currentTimeMillis()
                if (now - lastEmitTime >= 100L || downloaded == totalBytes) {
                  lastEmitTime = now
                  _state.value = UpdateState.Downloading(release, downloaded, totalBytes)
                }
              }
            }
          }

          if (!isActive) {
            partFile.delete()
            return@launch
          }

          if (targetFile.exists()) targetFile.delete()
          if (!partFile.renameTo(targetFile)) {
            partFile.copyTo(targetFile, overwrite = true)
            partFile.delete()
          }

          triggerInstall(release, targetFile)
        }
      } catch (ce: CancellationException) {
        partFile.delete()
        throw ce
      } catch (t: Throwable) {
        partFile.delete()
        _state.value = UpdateState.Error(t.message ?: "下载更新失败")
      }
    }
  }

  fun cancelDownload() {
    downloadJob?.cancel()
    downloadJob = null
    val current = _state.value
    if (current is UpdateState.Downloading) {
      _state.value = UpdateState.Available(current.release)
    }
  }

  fun dismiss() {
    if (_state.value !is UpdateState.Downloading) {
      _state.value = UpdateState.Idle
    }
  }

  fun triggerInstall(release: AppReleaseInfo, apkFile: File) {
    if (!apkFile.exists()) {
      _state.value = UpdateState.Error("安装包文件不存在，请重新下载")
      return
    }
    if (!context.packageManager.canRequestPackageInstalls()) {
      _state.value = UpdateState.PermissionRequired(release, apkFile)
      return
    }

    _state.value = UpdateState.ReadyToInstall(release, apkFile)
    val uri: Uri = FileProvider.getUriForFile(
      context,
      "${context.packageName}.fileprovider",
      apkFile,
    )
    val intent = Intent(Intent.ACTION_VIEW).apply {
      setDataAndType(uri, "application/vnd.android.package-archive")
      addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
      addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(intent) }.onFailure { err ->
      _state.value = UpdateState.Error("无法拉起系统安装器：${err.message}")
    }
  }

  fun openUnknownSourcesSettings() {
    val intent = Intent(
      Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
      Uri.parse("package:${context.packageName}"),
    ).apply {
      addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(intent) }
  }

  private suspend fun fetchLatestRelease(
    includePrerelease: Boolean,
    token: String,
  ): Result<AppReleaseInfo?> = withContext(Dispatchers.IO) {
    try {
      // Public repo without Token: prefer github.com releases.atom + expanded_assets first
      // to completely avoid api.github.com's strict 60 req/hr shared-IP rate limit.
      if (token.isBlank()) {
        val atomResult = fetchLatestFromAtomFeed(includePrerelease)
        if (atomResult.isSuccess) return@withContext atomResult
      }

      val apiResult = fetchLatestFromGitHubApi(includePrerelease, token)
      if (apiResult.isSuccess) return@withContext apiResult

      // If API failed (e.g. 403/429 rate limit), fall back to Atom feed for public repos
      val fallbackAtom = fetchLatestFromAtomFeed(includePrerelease)
      if (fallbackAtom.isSuccess) return@withContext fallbackAtom

      apiResult
    } catch (ce: CancellationException) {
      throw ce
    } catch (t: Throwable) {
      Result.failure(t)
    }
  }

  private fun fetchLatestFromGitHubApi(
    includePrerelease: Boolean,
    token: String,
  ): Result<AppReleaseInfo?> {
    val url = "https://api.github.com/repos/$repoOwner/$repoName/releases?per_page=15"
    val reqBuilder = Request.Builder()
      .url(url)
      .header("Accept", "application/vnd.github+json")
      .header("User-Agent", "LANreader/${BuildConfig.VERSION_NAME}")
    if (token.isNotBlank()) {
      reqBuilder.header("Authorization", "Bearer ${token.trim()}")
    }

    return githubClient.newCall(reqBuilder.build()).execute().use { res ->
      val body = res.body?.string().orEmpty()
      if (!res.isSuccessful) {
        val msg = when (res.code) {
          401 -> "GitHub Token 无效或已过期（401）"
          403, 429 -> "GitHub API 达到限流上限（HTTP ${res.code}，共用代理 IP 常见）"
          404 -> "未找到仓库版本（404）"
          else -> "检查更新失败（HTTP ${res.code}）"
        }
        return@use Result.failure(IllegalStateException(msg))
      }

      val releases = json.decodeFromString<List<GitHubReleaseDto>>(body)
      Result.success(selectBestRelease(releases, includePrerelease))
    }
  }

  private fun fetchLatestFromAtomFeed(includePrerelease: Boolean): Result<AppReleaseInfo?> {
    val feedUrl = "https://github.com/$repoOwner/$repoName/releases.atom"
    val req = Request.Builder()
      .url(feedUrl)
      .header("Accept", "application/atom+xml, application/xml, text/xml")
      .header("User-Agent", "LANreader/${BuildConfig.VERSION_NAME}")
      .build()

    val entries = githubClient.newCall(req).execute().use { res ->
      val xml = res.body?.string().orEmpty()
      if (!res.isSuccessful) {
        return Result.failure(IllegalStateException("无法获取发布列表（HTTP ${res.code}）"))
      }
      parseAtomReleases(xml)
    }

    val bestEntry = entries
      .filter { includePrerelease || !it.isPrerelease }
      .maxWithOrNull { a, b ->
        val cmp = SemVer.parse(a.versionName).compareTo(SemVer.parse(b.versionName))
        if (cmp != 0) cmp else a.isPrerelease.compareTo(b.isPrerelease) * -1
      } ?: return Result.success(null)

    val assetsUrl = "https://github.com/$repoOwner/$repoName/releases/expanded_assets/${bestEntry.tagName}"
    val assetsReq = Request.Builder()
      .url(assetsUrl)
      .header("User-Agent", "LANreader/${BuildConfig.VERSION_NAME}")
      .build()

    val apkPath = githubClient.newCall(assetsReq).execute().use { res ->
      val html = res.body?.string().orEmpty()
      if (!res.isSuccessful) return Result.failure(IllegalStateException("无法获取安装包链接（HTTP ${res.code}）"))
      extractApkDownloadPath(html)
    } ?: return Result.success(null)

    val fullDownloadUrl = if (apkPath.startsWith("http://") || apkPath.startsWith("https://")) {
      apkPath
    } else {
      "https://github.com$apkPath"
    }
    val apkName = fullDownloadUrl.substringAfterLast('/').ifBlank { "LANreader-${bestEntry.tagName}.apk" }

    return Result.success(
      AppReleaseInfo(
        tagName = bestEntry.tagName,
        versionName = bestEntry.versionName,
        title = bestEntry.title,
        releaseNotes = bestEntry.releaseNotes,
        isPrerelease = bestEntry.isPrerelease,
        htmlUrl = bestEntry.htmlUrl,
        assetName = apkName,
        assetSizeBytes = 0L,
        assetApiUrl = "",
        browserDownloadUrl = fullDownloadUrl,
      )
    )
  }

  companion object {
    const val DEFAULT_REPO_OWNER = "ywhdr"
    const val DEFAULT_REPO_NAME = "LANreader"

    fun normalizeVersion(tagOrVersion: String): String =
      tagOrVersion.trim().removePrefix("v").removePrefix("V")

    fun isNewerVersion(remoteVersion: String, currentVersion: String): Boolean {
      val remoteSemVer = SemVer.parse(normalizeVersion(remoteVersion))
      val currentSemVer = SemVer.parse(normalizeVersion(currentVersion))
      if (remoteSemVer != currentSemVer) {
        return remoteSemVer > currentSemVer
      }
      // Same numeric version: stable beats prerelease (e.g. 0.1.3 > 0.1.3-debug)
      val remoteIsPre = remoteVersion.contains('-')
      val currentIsPre = currentVersion.contains('-')
      return !remoteIsPre && currentIsPre
    }

    fun selectBestRelease(
      releases: List<GitHubReleaseDto>,
      includePrerelease: Boolean,
    ): AppReleaseInfo? {
      val filtered = releases.filter { !it.draft && (includePrerelease || !it.prerelease) }
      val best = filtered
        .mapNotNull { rel ->
          val apk = rel.assets.firstOrNull { it.name.endsWith(".apk", ignoreCase = true) }
            ?: return@mapNotNull null
          AppReleaseInfo(
            tagName = rel.tagName,
            versionName = normalizeVersion(rel.tagName),
            title = rel.name.ifBlank { rel.tagName },
            releaseNotes = rel.body.trim(),
            isPrerelease = rel.prerelease,
            htmlUrl = rel.htmlUrl,
            assetName = apk.name,
            assetSizeBytes = apk.size,
            assetApiUrl = apk.url,
            browserDownloadUrl = apk.browserDownloadUrl,
          )
        }
        .maxWithOrNull { a, b ->
          val cmp = SemVer.parse(a.versionName).compareTo(SemVer.parse(b.versionName))
          if (cmp != 0) cmp else a.isPrerelease.compareTo(b.isPrerelease) * -1
        }
      return best
    }

    fun formatBytes(bytes: Long): String {
      if (bytes <= 0L) return "0 B"
      val mb = bytes / (1024.0 * 1024.0)
      return if (mb >= 1.0) String.format("%.1f MB", mb) else String.format("%.0f KB", bytes / 1024.0)
    }

    internal data class AtomReleaseEntry(
      val tagName: String,
      val versionName: String,
      val title: String,
      val releaseNotes: String,
      val htmlUrl: String,
      val isPrerelease: Boolean,
    )

    internal fun parseAtomReleases(xml: String): List<AtomReleaseEntry> {
      val entryRegex = Regex("""<entry>([\s\S]*?)</entry>""")
      val linkRegex = Regex("""<link[^>]*href="([^"]*/releases/tag/([^"]+))"""")
      val titleRegex = Regex("""<title[^>]*>([\s\S]*?)</title>""")
      val contentRegex = Regex("""<content[^>]*>([\s\S]*?)</content>""")

      return entryRegex.findAll(xml).mapNotNull { match ->
        val block = match.groupValues[1]
        val linkMatch = linkRegex.find(block) ?: return@mapNotNull null
        val htmlUrl = linkMatch.groupValues[1]
        val tagName = linkMatch.groupValues[2].trim()
        val title = unescapeXml(titleRegex.find(block)?.groupValues?.get(1)?.trim().orEmpty())
          .ifBlank { tagName }
        val rawContent = unescapeXml(contentRegex.find(block)?.groupValues?.get(1)?.trim().orEmpty())
        val plainNotes = unescapeXml(
          rawContent
            .replace(Regex("""<br\s*/?>""", RegexOption.IGNORE_CASE), "\n")
            .replace(Regex("""</p>""", RegexOption.IGNORE_CASE), "\n")
            .replace(Regex("""<[^>]+>"""), "")
            .trim()
        )

        AtomReleaseEntry(
          tagName = tagName,
          versionName = normalizeVersion(tagName),
          title = title,
          releaseNotes = plainNotes,
          htmlUrl = htmlUrl,
          isPrerelease = tagName.contains('-'),
        )
      }.toList()
    }

    internal fun extractApkDownloadPath(html: String): String? {
      val apkRegex = Regex("""href="([^"]*/releases/download/[^"]+\.apk)"""", RegexOption.IGNORE_CASE)
      return apkRegex.find(html)?.groupValues?.get(1)
    }

    private fun unescapeXml(text: String): String = text
      .replace("&lt;", "<")
      .replace("&gt;", ">")
      .replace("&quot;", "\"")
      .replace("&#39;", "'")
      .replace("&apos;", "'")
      .replace("&amp;", "&")
  }
}
