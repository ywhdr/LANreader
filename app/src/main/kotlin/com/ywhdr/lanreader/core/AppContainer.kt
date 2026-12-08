package com.ywhdr.lanreader.core

import android.content.Context
import com.ywhdr.lanreader.core.data.LocalCacheRepository
import com.ywhdr.lanreader.core.data.LrrRepository
import com.ywhdr.lanreader.core.data.PreferencesRepository
import com.ywhdr.lanreader.core.model.ServerProfile
import com.ywhdr.lanreader.core.network.LrrApiClient
import com.ywhdr.lanreader.core.network.ServerAuthInterceptor
import com.ywhdr.lanreader.core.network.Thumbnail202Interceptor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/**
 * Application-scoped dependency container (zero static global singletons, multi-server ready).
 */
class AppContainer(context: Context) {
  private val appContext = context.applicationContext
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

  val json: Json = Json {
    ignoreUnknownKeys = true
    isLenient = true
    coerceInputValues = true
    explicitNulls = false
  }

  val preferencesRepository = PreferencesRepository(appContext, json)
  val localCacheRepository = LocalCacheRepository(appContext, json)

  private val activeProfileRef = AtomicReference<ServerProfile?>(null)

  init {
    scope.launch {
      preferencesRepository.activeServer.collectLatest { profile ->
        activeProfileRef.set(profile)
      }
    }
  }

  val okHttpClient: OkHttpClient = OkHttpClient.Builder()
    .connectTimeout(8, TimeUnit.SECONDS)
    .readTimeout(60, TimeUnit.SECONDS)
    .writeTimeout(30, TimeUnit.SECONDS)
    .dispatcher(Dispatcher().apply {
      maxRequests = 32
      maxRequestsPerHost = 12
    })
    .addInterceptor(ServerAuthInterceptor { activeProfileRef.get() })
    .addInterceptor(Thumbnail202Interceptor({ activeProfileRef.get() }, json))
    .build()

  val apiClient = LrrApiClient(
    okHttpClient = okHttpClient,
    json = json,
    activeProfileProvider = { activeProfileRef.get() },
  )

  val repository = LrrRepository(
    apiClient = apiClient,
    preferencesRepository = preferencesRepository,
    localCacheRepository = localCacheRepository,
  )
}
