package com.ywhdr.lanreader.core.network

import android.util.Base64
import com.ywhdr.lanreader.core.model.ServerProfile
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.Request
import okhttp3.Response

fun encodeLanraragiApiKey(apiKey: String): String {
  if (apiKey.isBlank()) return ""
  val encoded = Base64.encodeToString(apiKey.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
  return "Bearer $encoded"
}

fun Request.Builder.applyServerHeaders(profile: ServerProfile): Request.Builder {
  if (profile.apiKey.isNotBlank()) {
    header("Authorization", encodeLanraragiApiKey(profile.apiKey))
  }
  for (custom in profile.customHeaders) {
    if (custom.name.isNotBlank()) {
      header(custom.name.trim(), custom.value)
    }
  }
  return this
}

/**
 * Dynamically injects active server Authorization and custom reverse-proxy headers
 * on every outgoing request (API calls + Coil image loads).
 */
class ServerAuthInterceptor(
  private val activeProfileProvider: () -> ServerProfile?,
) : Interceptor {
  override fun intercept(chain: Interceptor.Chain): Response {
    val original = chain.request()
    // Respect requests that already opted into explicit headers (e.g. connection testing).
    if (original.header(HEADER_SKIP_AUTO_AUTH) == "true") {
      val cleaned = original.newBuilder().removeHeader(HEADER_SKIP_AUTO_AUTH).build()
      return chain.proceed(cleaned)
    }

    val profile = activeProfileProvider() ?: return chain.proceed(original)
    val builder = original.newBuilder()
    if (original.header("Authorization") == null && profile.apiKey.isNotBlank()) {
      builder.header("Authorization", encodeLanraragiApiKey(profile.apiKey))
    }
    for (custom in profile.customHeaders) {
      val name = custom.name.trim()
      if (name.isNotBlank() && original.header(name) == null) {
        builder.header(name, custom.value)
      }
    }
    return chain.proceed(builder.build())
  }

  companion object {
    const val HEADER_SKIP_AUTO_AUTH = "X-LANreader-Skip-Auto-Auth"
  }
}

/**
 * LANraragi's `/thumbnail?no_fallback=true` returns HTTP 202 Accepted with `{ "job": <minionId> }`
 * when a thumbnail is not generated yet. This interceptor transparently polls the Minion job
 * until finished and retries the thumbnail fetch so Coil displays covers seamlessly.
 */
class Thumbnail202Interceptor(
  private val activeProfileProvider: () -> ServerProfile?,
  private val json: Json,
) : Interceptor {

  override fun intercept(chain: Interceptor.Chain): Response {
    val request = chain.request()
    val response = chain.proceed(request)

    if (response.code != 202 || !request.url.encodedPath.endsWith("/thumbnail")) {
      return response
    }

    val bodyText = runCatching { response.body?.string().orEmpty() }.getOrDefault("")
    val jobId = runCatching {
      json.parseToJsonElement(bodyText).jsonObject["job"]?.jsonPrimitive?.intOrNull
    }.getOrNull() ?: return response

    val profile = activeProfileProvider() ?: return response
    val baseUrl = normalizeBaseUrl(profile.baseUrl).toHttpUrlOrNull() ?: return response
    response.close()

    val jobUrl = baseUrl.newBuilder()
      .addPathSegment("api")
      .addPathSegment("minion")
      .addPathSegment(jobId.toString())
      .build()

    var finished = false
    repeat(32) {
      try {
        Thread.sleep(250)
      } catch (_: InterruptedException) {
        return chain.proceed(request)
      }
      val statusReq = Request.Builder()
        .url(jobUrl)
        .applyServerHeaders(profile)
        .header(ServerAuthInterceptor.HEADER_SKIP_AUTO_AUTH, "true")
        .build()

      val statusRes = runCatching { chain.proceed(statusReq) }.getOrNull() ?: return@repeat
      val statusBody = statusRes.use { res ->
        if (!res.isSuccessful) return@use null
        res.body?.string()
      } ?: return@repeat

      val state = runCatching {
        json.parseToJsonElement(statusBody).jsonObject["state"]?.jsonPrimitive?.content
      }.getOrNull()

      when (state) {
        "finished" -> {
          finished = true
          return@repeat
        }
        "failed" -> return chain.proceed(request)
      }
    }

    // Retry original thumbnail request once job finishes (or after timeout).
    val retryUrl = if (finished) {
      request.url
    } else {
      request.url.newBuilder().removeAllQueryParameters("no_fallback").build()
    }
    return chain.proceed(request.newBuilder().url(retryUrl).build())
  }
}

fun normalizeBaseUrl(raw: String): String {
  val trimmed = raw.trim().trimEnd('/')
  if (trimmed.isEmpty()) return ""
  return if (trimmed.startsWith("http://", ignoreCase = true) ||
    trimmed.startsWith("https://", ignoreCase = true)
  ) {
    trimmed
  } else {
    "http://$trimmed"
  }
}
