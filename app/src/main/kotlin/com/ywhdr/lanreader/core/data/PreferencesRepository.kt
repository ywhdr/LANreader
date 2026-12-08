package com.ywhdr.lanreader.core.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.ywhdr.lanreader.core.model.AppPreferences
import com.ywhdr.lanreader.core.model.ServerProfile
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID

private val Context.lanReaderDataStore: DataStore<Preferences> by preferencesDataStore(name = "lanreader_prefs")

class PreferencesRepository(
  private val context: Context,
  private val json: Json,
) {
  private val keyServers = stringPreferencesKey("servers_json")
  private val keyActiveServerId = stringPreferencesKey("active_server_id")
  private val keyAppPreferences = stringPreferencesKey("app_preferences_json")

  val servers: Flow<List<ServerProfile>> = context.lanReaderDataStore.data.map { prefs ->
    val raw = prefs[keyServers] ?: return@map emptyList()
    runCatching { json.decodeFromString<List<ServerProfile>>(raw) }.getOrDefault(emptyList())
  }

  val activeServerId: Flow<String?> = context.lanReaderDataStore.data.map { prefs ->
    prefs[keyActiveServerId]
  }

  val activeServer: Flow<ServerProfile?> = combine(servers, activeServerId) { list, activeId ->
    list.firstOrNull { it.id == activeId } ?: list.firstOrNull()
  }

  val appPreferences: Flow<AppPreferences> = context.lanReaderDataStore.data.map { prefs ->
    val raw = prefs[keyAppPreferences] ?: return@map AppPreferences()
    runCatching { json.decodeFromString<AppPreferences>(raw) }.getOrDefault(AppPreferences())
  }

  suspend fun saveServer(profile: ServerProfile, setActive: Boolean = true): ServerProfile {
    val withId = if (profile.id.isBlank()) {
      profile.copy(id = UUID.randomUUID().toString())
    } else {
      profile
    }
    context.lanReaderDataStore.edit { prefs ->
      val current = prefs[keyServers]?.let {
        runCatching { json.decodeFromString<List<ServerProfile>>(it) }.getOrDefault(emptyList())
      } ?: emptyList()

      val updated = if (current.any { it.id == withId.id }) {
        current.map { if (it.id == withId.id) withId else it }
      } else {
        current + withId
      }
      prefs[keyServers] = json.encodeToString(updated)
      if (setActive || prefs[keyActiveServerId].isNullOrBlank()) {
        prefs[keyActiveServerId] = withId.id
      }
    }
    return withId
  }

  suspend fun setActiveServer(serverId: String) {
    context.lanReaderDataStore.edit { prefs ->
      prefs[keyActiveServerId] = serverId
    }
  }

  suspend fun deleteServer(serverId: String) {
    context.lanReaderDataStore.edit { prefs ->
      val current = prefs[keyServers]?.let {
        runCatching { json.decodeFromString<List<ServerProfile>>(it) }.getOrDefault(emptyList())
      } ?: emptyList()
      val updated = current.filterNot { it.id == serverId }
      prefs[keyServers] = json.encodeToString(updated)
      if (prefs[keyActiveServerId] == serverId) {
        val nextId = updated.firstOrNull()?.id
        if (nextId != null) {
          prefs[keyActiveServerId] = nextId
        } else {
          prefs.remove(keyActiveServerId)
        }
      }
    }
  }

  suspend fun updatePreferences(transform: (AppPreferences) -> AppPreferences) {
    context.lanReaderDataStore.edit { prefs ->
      val current = prefs[keyAppPreferences]?.let {
        runCatching { json.decodeFromString<AppPreferences>(it) }.getOrDefault(AppPreferences())
      } ?: AppPreferences()
      prefs[keyAppPreferences] = json.encodeToString(transform(current))
    }
  }
}
