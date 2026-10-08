package br.ufg.akcit.smartglasses.server

import android.os.Build
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

sealed interface ServerConnectionState {
  data object Disconnected : ServerConnectionState

  data object Connecting : ServerConnectionState

  data class Connected(val sessionId: String, val userId: String) : ServerConnectionState

  data class Failed(val message: String) : ServerConnectionState
}

class ServerConnectionManager(
    private val sessionApi: SessionApi,
    private val identityStore: IdentityStore,
    private val scope: CoroutineScope,
) {
  companion object {
    private const val TAG = "IAGlasses:ConnMgr"
    private const val HEARTBEAT_INTERVAL_MS = 25_000L
    private const val DEVICE_NAME = "IAGlasses"
    private val DEVICE_MODEL = "${Build.MANUFACTURER} ${Build.MODEL}"
  }

  private val _state = MutableStateFlow<ServerConnectionState>(ServerConnectionState.Disconnected)
  val state: StateFlow<ServerConnectionState> = _state.asStateFlow()

  private var heartbeatJob: Job? = null
  private var activeSessionId: String? = null

  suspend fun connect() {
    if (_state.value is ServerConnectionState.Connecting || _state.value is ServerConnectionState.Connected) {
      return
    }
    _state.value = ServerConnectionState.Connecting
    try {
      val identity = ensureIdentity()
      val sessionId = createSessionWithSelfHeal(identity)
      activeSessionId = sessionId
      _state.value = ServerConnectionState.Connected(sessionId, identity.userId)
      Log.i(TAG, "Connected to orchestrator with session=$sessionId")
      startHeartbeat(sessionId)
    } catch (e: Exception) {
      Log.e(TAG, "connect() failed", e)
      val errorMsg = e.message ?: "Falha ao conectar ao servidor"
      _state.value = ServerConnectionState.Failed(errorMsg)
    }
  }

  suspend fun disconnect() {
    heartbeatJob?.cancel()
    heartbeatJob = null
    val sessionId = activeSessionId
    activeSessionId = null
    _state.value = ServerConnectionState.Disconnected
    if (sessionId != null) {
      runCatching { sessionApi.endSession(sessionId) }
          .onFailure { Log.w(TAG, "EndSession failed (disconnecting anyway)", it) }
    }
  }

  private suspend fun ensureIdentity(): DeviceIdentity {
    identityStore.identityFlow.first()?.let { return it }
    val deviceId = sessionApi.registerDevice(DEVICE_NAME, DEVICE_MODEL)
    val userId = sessionApi.createUser(deviceId)
    val identity = DeviceIdentity(deviceId, userId)
    identityStore.save(identity)
    return identity
  }

  private suspend fun createSessionWithSelfHeal(identity: DeviceIdentity): String =
      try {
        sessionApi.createSession(identity.userId)
      } catch (e: ServerApiException) {
        if (!e.looksLikeStaleIdentity()) throw e
        Log.w(TAG, "CreateSession failed for a stale identity — re-registering", e)
        identityStore.clear()
        val fresh = ensureIdentity()
        sessionApi.createSession(fresh.userId)
      }

  private fun startHeartbeat(sessionId: String) {
    heartbeatJob?.cancel()
    heartbeatJob =
        scope.launch {
          while (isActive) {
            delay(HEARTBEAT_INTERVAL_MS)
            try {
              sessionApi.heartbeat(sessionId)
            } catch (e: Exception) {
              Log.w(TAG, "Heartbeat failed", e)
            }
          }
        }
  }
}

private fun ServerApiException.looksLikeStaleIdentity(): Boolean =
    serverMessage.contains("not found", ignoreCase = true)
