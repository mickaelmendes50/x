package br.ufg.akcit.smartglasses.server

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import br.ufg.akcit.smartglasses.BuildConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

data class ServerTarget(val host: String, val port: Int)

private val Context.serverSettingsDataStore: DataStore<Preferences> by
    preferencesDataStore(name = "server_settings")

class ServerSettingsStore(context: Context) {
  private val dataStore = context.applicationContext.serverSettingsDataStore

  val default: ServerTarget =
      ServerTarget(BuildConfig.SERVER_HOST, BuildConfig.SERVER_PORT)

  val targetFlow: Flow<ServerTarget> =
      dataStore.data.map { prefs ->
        ServerTarget(
            host = prefs[KEY_HOST] ?: default.host,
            port = prefs[KEY_PORT] ?: default.port,
        )
      }

  suspend fun setTarget(host: String, port: Int) {
    dataStore.edit { prefs ->
      prefs[KEY_HOST] = host
      prefs[KEY_PORT] = port
    }
  }

  suspend fun resetToDefault() {
    dataStore.edit { it.clear() }
  }

  companion object {
    private val KEY_HOST = stringPreferencesKey("server_host")
    private val KEY_PORT = intPreferencesKey("server_port")
  }
}
