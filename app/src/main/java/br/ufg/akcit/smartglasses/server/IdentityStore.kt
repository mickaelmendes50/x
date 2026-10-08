package br.ufg.akcit.smartglasses.server

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

data class DeviceIdentity(val deviceId: String, val userId: String)

private val Context.identityDataStore: DataStore<Preferences> by
    preferencesDataStore(name = "iaglasses_identity")

class IdentityStore(context: Context) {
  private val dataStore = context.applicationContext.identityDataStore

  /** Null until both ids exist — a partially-written identity is treated as absent. */
  val identityFlow: Flow<DeviceIdentity?> =
      dataStore.data.map { prefs ->
        val deviceId = prefs[KEY_DEVICE_ID]
        val userId = prefs[KEY_USER_ID]
        if (deviceId.isNullOrBlank() || userId.isNullOrBlank()) null
        else DeviceIdentity(deviceId, userId)
      }

  suspend fun save(identity: DeviceIdentity) {
    dataStore.edit { prefs ->
      prefs[KEY_DEVICE_ID] = identity.deviceId
      prefs[KEY_USER_ID] = identity.userId
    }
  }

  suspend fun clear() {
    dataStore.edit { it.clear() }
  }

  private companion object {
    val KEY_DEVICE_ID = stringPreferencesKey("device_id")
    val KEY_USER_ID = stringPreferencesKey("user_id")
  }
}
