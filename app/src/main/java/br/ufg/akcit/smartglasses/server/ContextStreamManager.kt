package br.ufg.akcit.smartglasses.server

import android.graphics.Bitmap
import android.util.Log
import com.metaglass.proto.MediaPayload
import com.metaglass.proto.StatusCode
import com.metaglass.proto.StreamContextRequest
import com.metaglass.proto.streamContextRequest
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class ContextWindowInfo(
    val contextId: String,
    val framesReceived: Int,
    val framesSelected: Int,
    val isSuccess: Boolean,
    val errorMessage: String? = null,
    val timestamp: Long = System.currentTimeMillis(),
)

class ContextStreamManager(
    private val contextApi: ContextApi,
    private val scope: CoroutineScope,
) {
  companion object {
    private const val TAG = "IAGlasses:ContextStream"
    private const val TICK_INTERVAL_MS = 2000L
    private const val RECONNECT_DELAY_MS = 3000L
    private const val MAX_AUDIO_BUFFER_BYTES = 2 * 1024 * 1024 // 2MB safety guard
  }

  private val _isStreaming = MutableStateFlow(false)
  val isStreaming: StateFlow<Boolean> = _isStreaming.asStateFlow()

  private val _lastWindowResult = MutableStateFlow<ContextWindowInfo?>(null)
  val lastWindowResult: StateFlow<ContextWindowInfo?> = _lastWindowResult.asStateFlow()

  private val audioLock = Any()
  private val audioAccumulator = ByteArrayOutputStream()

  private var currentSessionId: String? = null
  private var mainJob: Job? = null
  private var requestChannel: Channel<StreamContextRequest>? = null

  /**
   * Feeds raw 16-bit 16kHz mono PCM chunks from the voice assistant/mic.
   */
  fun feedAudioPcm(chunk: ByteArray) {
    if (!_isStreaming.value) return
    synchronized(audioLock) {
      if (audioAccumulator.size() > MAX_AUDIO_BUFFER_BYTES) {
        audioAccumulator.reset()
      }
      audioAccumulator.write(chunk)
    }
  }

  private fun drainAudioPcm(): ByteArray? {
    return synchronized(audioLock) {
      if (audioAccumulator.size() > 0) {
        val data = audioAccumulator.toByteArray()
        audioAccumulator.reset()
        data
      } else {
        null
      }
    }
  }

  /**
   * Starts ambient context streaming for [sessionId].
   * Captures periodic frames via [getFrame] and streams continuous audio chunks.
   */
  fun start(sessionId: String, getFrame: suspend () -> Bitmap?) {
    if (currentSessionId == sessionId && _isStreaming.value) {
      return
    }
    stop()

    Log.i(TAG, "Starting ambient context stream for session: $sessionId")
    currentSessionId = sessionId

    mainJob =
        scope.launch(Dispatchers.IO) {
          while (isActive && currentSessionId == sessionId) {
            val channel = Channel<StreamContextRequest>(capacity = Channel.BUFFERED)
            requestChannel = channel
            _isStreaming.value = true

            try {
              coroutineScope {
                // Producer: ticks every TICK_INTERVAL_MS to grab frame + drain PCM
                val producer =
                    launch(Dispatchers.Default) {
                      try {
                        // First chunk: MUST carry session_id
                        val firstChunk = streamContextRequest {
                          this.sessionId = sessionId
                        }
                        channel.send(firstChunk)
                        Log.i(TAG, "Sent initial StreamContextRequest with session_id")

                        while (isActive) {
                          delay(TICK_INTERVAL_MS)

                          val frame =
                              try {
                                getFrame()
                              } catch (e: Exception) {
                                Log.w(TAG, "Failed to capture preview frame: ${e.message}")
                                null
                              }

                          val pcmData = drainAudioPcm()
                          val payloads = mutableListOf<MediaPayload>()

                          if (pcmData != null && pcmData.isNotEmpty()) {
                            payloads +=
                                PayloadBuilder.buildAudioL16Payload(
                                    pcmData,
                                    sampleRate = 16000,
                                    channels = 1,
                                )
                          }

                          if (frame != null) {
                            payloads += PayloadBuilder.buildFramePayload(frame)
                          }

                          if (payloads.isNotEmpty()) {
                            val req = streamContextRequest {
                              this.payloads.addAll(payloads)
                            }
                            channel.send(req)
                            Log.d(
                                TAG,
                                "Sent StreamContext chunk (${payloads.size} payloads: audio=${pcmData?.size ?: 0}B, frame=${frame != null})",
                            )
                          }
                        }
                      } catch (e: CancellationException) {
                        Log.d(TAG, "StreamContext producer cancelled")
                      } catch (e: Exception) {
                        Log.e(TAG, "Error in StreamContext producer loop", e)
                      } finally {
                        try {
                          channel.close()
                          Log.i(TAG, "Closed request channel; half-closed StreamContext")
                        } catch (e: Exception) {
                          Log.w(TAG, "Error closing request channel", e)
                        }
                      }
                    }

                // Consumer: collects responses from the orchestrator
                try {
                  val responseFlow = contextApi.streamContext(channel.receiveAsFlow())
                  responseFlow.collect { resp ->
                    val ok = resp.status.code == StatusCode.STATUS_CODE_OK
                    val errorMsg = if (ok) null else resp.status.message
                    Log.i(
                        TAG,
                        "StreamContext window closed: context_id=${resp.contextId}, frames_received=${resp.framesReceived}, frames_selected=${resp.framesSelected}, ok=$ok",
                    )
                    _lastWindowResult.value =
                        ContextWindowInfo(
                            contextId = resp.contextId,
                            framesReceived = resp.framesReceived,
                            framesSelected = resp.framesSelected,
                            isSuccess = ok,
                            errorMessage = errorMsg,
                        )
                  }
                  Log.i(TAG, "Context.StreamContext response flow completed")
                } catch (e: CancellationException) {
                  producer.cancel()
                  throw e
                } catch (e: Exception) {
                  Log.e(TAG, "Error in Context.StreamContext stream: ${e.message}")
                  producer.cancel()
                } finally {
                  _isStreaming.value = false
                }
              }
            } catch (e: CancellationException) {
              Log.d(TAG, "StreamContext session cancelled")
              break
            } catch (e: Exception) {
              Log.e(TAG, "StreamContext session iteration error: ${e.message}")
            } finally {
              _isStreaming.value = false
            }

            if (isActive && currentSessionId == sessionId) {
              Log.i(TAG, "StreamContext ended; reconnecting in ${RECONNECT_DELAY_MS}ms...")
              delay(RECONNECT_DELAY_MS)
            }
          }
        }
  }

  /**
   * Stops ambient context streaming cleanly.
   */
  fun stop() {
    if (mainJob == null && !_isStreaming.value) {
      return
    }
    Log.i(TAG, "Stopping ambient context stream")
    currentSessionId = null
    _isStreaming.value = false

    val job = mainJob
    mainJob = null
    job?.cancel()

    val ch = requestChannel
    requestChannel = null
    ch?.close()

    synchronized(audioLock) {
      audioAccumulator.reset()
    }
  }
}
