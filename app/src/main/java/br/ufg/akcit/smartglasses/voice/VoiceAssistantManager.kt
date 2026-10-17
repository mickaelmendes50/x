package br.ufg.akcit.smartglasses.voice

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.util.Log
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.sqrt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.vosk.Model
import org.vosk.Recognizer

enum class VoiceState {
  IDLE,
  INITIALIZING,
  LISTENING_WAKE_WORD,
  LISTENING_COMMAND,
  PROCESSING,
  SPEAKING,
  ERROR,
}

data class VoiceAssistantUiState(
    val state: VoiceState = VoiceState.IDLE,
    val amplitude: Float = 0f,
    val isListening: Boolean = false,
    val errorMessage: String? = null,
)

class VoiceAssistantManager(
    private val context: Context,
    private val scope: CoroutineScope,
    val soundFeedback: SoundFeedbackHelper = SoundFeedbackHelper(),
    private val modelManager: VoskModelManager = VoskModelManager(context),
    var onQuestionCaptured: ((wavBytes: ByteArray, commandText: String) -> Unit)? = null,
    var onAudioPcmChunk: ((ByteArray) -> Unit)? = null,
) {
  companion object {
    private const val TAG = "VoiceAssistantMgr"
    private const val SAMPLE_RATE = 16000f
    private const val SILENCE_THRESHOLD_AMPLITUDE = 0.035f
    private const val SILENCE_DURATION_MS = 1400L
    private const val NO_SPEECH_TIMEOUT_MS = 5000L
    private const val MAX_SPEECH_TIMEOUT_MS = 10000L
    private const val BEEP_GRACE_PERIOD_MS = 350L
    private const val WAKE_WORD_GRAMMAR =
        "[\"olá óculos\", \"ola oculos\", \"óculos\", \"oculos\", \"hey assistente\", \"ei assistente\", \"[unk]\"]"
  }

  private val _uiState = MutableStateFlow(VoiceAssistantUiState())
  val uiState: StateFlow<VoiceAssistantUiState> = _uiState.asStateFlow()

  private var audioRecord: AudioRecord? = null
  private var listeningJob: Job? = null
  private var loadedModel: Model? = null

  @Volatile private var requestPushToTalk = false
  @Volatile private var requestCancel = false
  @Volatile private var requestFollowUp = false

  fun start() {
    if (listeningJob?.isActive == true) return

    _uiState.update { it.copy(state = VoiceState.INITIALIZING, isListening = true, errorMessage = null) }

    listeningJob =
        scope.launch(Dispatchers.Default) {
          try {
            if (loadedModel == null) {
              loadedModel = modelManager.getOrInitModel()
            }
            runListeningLoop(loadedModel!!)
          } catch (e: CancellationException) {
            Log.d(TAG, "Voice listening loop cancelled")
          } catch (e: Exception) {
            Log.e(TAG, "Error in voice listening loop", e)
            soundFeedback.playErrorTone()
            _uiState.update {
              it.copy(
                  state = VoiceState.ERROR,
                  isListening = false,
                  errorMessage = e.message ?: "Erro no assistente de voz",
              )
            }
          } finally {
            cleanupAudio()
          }
        }
  }

  fun stop() {
    listeningJob?.cancel()
    listeningJob = null
    cleanupAudio()
    _uiState.update {
      it.copy(state = VoiceState.IDLE, isListening = false, amplitude = 0f, errorMessage = null)
    }
  }

  fun triggerPushToTalk() {
    requestPushToTalk = true
  }

  fun cancelCommand() {
    requestCancel = true
  }

  fun setProcessing() {
    _uiState.update {
      it.copy(state = VoiceState.PROCESSING, amplitude = 0f)
    }
  }

  fun setSpeaking() {
    _uiState.update {
      it.copy(state = VoiceState.SPEAKING, amplitude = 0f)
    }
  }

  fun setProcessingFinished() {
    _uiState.update {
      it.copy(state = VoiceState.LISTENING_WAKE_WORD, amplitude = 0f)
    }
  }

  fun startFollowUpListening() {
    _uiState.update {
      it.copy(state = VoiceState.LISTENING_COMMAND, amplitude = 0f)
    }
    requestFollowUp = true
  }

  @SuppressLint("MissingPermission")
  private fun ensureAudioRecord(): AudioRecord? {
    if (audioRecord != null && audioRecord?.state == AudioRecord.STATE_INITIALIZED) {
      if (audioRecord?.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
        audioRecord?.startRecording()
      }
      return audioRecord
    }
    val channelConfig = AudioFormat.CHANNEL_IN_MONO
    val audioEncoding = AudioFormat.ENCODING_PCM_16BIT
    val minBufferSize =
        AudioRecord.getMinBufferSize(SAMPLE_RATE.toInt(), channelConfig, audioEncoding)
    val bufferSize = maxOf(minBufferSize, 4096)
    return try {
      val record =
          AudioRecord(
              MediaRecorder.AudioSource.VOICE_RECOGNITION,
              SAMPLE_RATE.toInt(),
              channelConfig,
              audioEncoding,
              bufferSize,
          )
      if (record.state == AudioRecord.STATE_INITIALIZED) {
        record.startRecording()
        audioRecord = record
        record
      } else {
        record.release()
        null
      }
    } catch (e: Exception) {
      Log.e(TAG, "Failed to initialize AudioRecord", e)
      null
    }
  }

  private fun cleanupAudio() {
    try {
      if (audioRecord?.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
        audioRecord?.stop()
      }
      audioRecord?.release()
      audioRecord = null
    } catch (e: Exception) {
      Log.e(TAG, "Error cleaning up AudioRecord", e)
    }
  }

  private suspend fun runListeningLoop(model: Model) {
    val audioBuffer = ByteArray(2048)
    val wavWriter = WavWriter(SAMPLE_RATE.toInt())

    var inCommandMode = false
    var currentRecognizer = Recognizer(model, SAMPLE_RATE, WAKE_WORD_GRAMMAR)

    _uiState.update {
      it.copy(state = VoiceState.LISTENING_WAKE_WORD, isListening = true)
    }

    var commandStartTime = 0L
    var hasSpoken = false
    var lastSpeechTimestamp = 0L
    var lastPartialText = ""

    while (scope.isActive && _uiState.value.isListening) {
      if (requestCancel) {
        requestCancel = false
        requestFollowUp = false
        inCommandMode = false
        hasSpoken = false
        lastSpeechTimestamp = 0L
        lastPartialText = ""
        wavWriter.reset()
        currentRecognizer.close()
        currentRecognizer = Recognizer(model, SAMPLE_RATE, WAKE_WORD_GRAMMAR)
        soundFeedback.playCancelTone()
        _uiState.update { it.copy(state = VoiceState.LISTENING_WAKE_WORD, amplitude = 0f) }
        continue
      }

      if (requestPushToTalk) {
        requestPushToTalk = false
        requestFollowUp = false
        inCommandMode = true
        hasSpoken = false
        lastSpeechTimestamp = 0L
        lastPartialText = ""
        commandStartTime = System.currentTimeMillis()
        wavWriter.reset()
        currentRecognizer.close()
        currentRecognizer = Recognizer(model, SAMPLE_RATE)
        soundFeedback.playWakeBeep()
        _uiState.update { it.copy(state = VoiceState.LISTENING_COMMAND, amplitude = 0f) }
      }

      if (requestFollowUp) {
        requestFollowUp = false
        inCommandMode = true
        hasSpoken = false
        lastSpeechTimestamp = 0L
        lastPartialText = ""
        commandStartTime = System.currentTimeMillis()
        wavWriter.reset()
        currentRecognizer.close()
        currentRecognizer = Recognizer(model, SAMPLE_RATE)
        soundFeedback.playWakeBeep()
        _uiState.update { it.copy(state = VoiceState.LISTENING_COMMAND, amplitude = 0f) }
      }

      val record = ensureAudioRecord()
      if (record == null) {
        delay(100L)
        continue
      }

      val read = withContext(Dispatchers.IO) {
        record.read(audioBuffer, 0, audioBuffer.size)
      }

      if (read <= 0) {
        continue
      }

      val amplitude = calculateRmsAmplitude(audioBuffer, read)
      _uiState.update { it.copy(amplitude = amplitude) }

      if (_uiState.value.state != VoiceState.SPEAKING) {
        onAudioPcmChunk?.invoke(audioBuffer.copyOf(read))
      }

      if (_uiState.value.state == VoiceState.PROCESSING || _uiState.value.state == VoiceState.SPEAKING) {
        // Pausa processamento de novos comandos enquanto o anterior é tratado ou tocado
        delay(50L)
        continue
      }

      if (!inCommandMode) {
        // ── ETAPA 1: Ouvindo Wake Word ("Olá Óculos") ──────────
        val isFinal = currentRecognizer.acceptWaveForm(audioBuffer, read)
        val textToCheck =
            if (isFinal) {
              extractTextFromJson(currentRecognizer.result)
            } else {
              extractPartialFromJson(currentRecognizer.partialResult)
            }

        if (isWakeWordMatch(textToCheck)) {
          Log.i(TAG, "Wake word detectada: '$textToCheck'")
          soundFeedback.playWakeBeep()

          inCommandMode = true
          hasSpoken = false
          lastSpeechTimestamp = 0L
          lastPartialText = ""
          commandStartTime = System.currentTimeMillis()
          wavWriter.reset()
          currentRecognizer.close()
          currentRecognizer = Recognizer(model, SAMPLE_RATE)

          _uiState.update { it.copy(state = VoiceState.LISTENING_COMMAND, amplitude = 0f) }
        }
      } else {
        // ── ETAPA 2: Gravando Pergunta do Usuário ───────────────
        wavWriter.appendBytes(audioBuffer, 0, read)

        val now = System.currentTimeMillis()
        val isGracePeriod = (now - commandStartTime) < BEEP_GRACE_PERIOD_MS
        val isVoiceDetected = !isGracePeriod && (amplitude >= SILENCE_THRESHOLD_AMPLITUDE)

        currentRecognizer.acceptWaveForm(audioBuffer, read)
        val partial = extractPartialFromJson(currentRecognizer.partialResult).trim()
        if (partial.isNotBlank()) {
          lastPartialText = partial
        }

        if (isVoiceDetected) {
          hasSpoken = true
          lastSpeechTimestamp = now
        }

        val silenceDuration = if (hasSpoken) now - lastSpeechTimestamp else 0L
        val maxDurationReached = (now - commandStartTime) >= MAX_SPEECH_TIMEOUT_MS
        val silenceDetected = hasSpoken && (silenceDuration >= SILENCE_DURATION_MS)

        val noSpeechTimeout = !hasSpoken && (now - commandStartTime) >= NO_SPEECH_TIMEOUT_MS

        if (noSpeechTimeout) {
          Log.i(TAG, "Nenhuma fala detectada após timeout (${NO_SPEECH_TIMEOUT_MS}ms). Voltando para wake word.")
          wavWriter.reset()
          inCommandMode = false
          hasSpoken = false
          lastPartialText = ""

          currentRecognizer.close()
          currentRecognizer = Recognizer(model, SAMPLE_RATE, WAKE_WORD_GRAMMAR)

          _uiState.update { it.copy(state = VoiceState.LISTENING_WAKE_WORD, amplitude = 0f) }
          continue
        }

        if (silenceDetected || maxDurationReached) {
          Log.i(TAG, "Fim da fala detectado (silêncio=${silenceDuration}ms, maxTimeout=$maxDurationReached)")
          soundFeedback.playConfirmTone()

          val resultText = extractTextFromJson(currentRecognizer.result).trim()
          val finalCommandText = if (resultText.isNotBlank()) resultText else lastPartialText
          Log.i(TAG, "Vosk comando reconhecido: '$finalCommandText'")

          val wavBytes = wavWriter.toWavBytes()
          wavWriter.reset()
          inCommandMode = false
          hasSpoken = false
          lastPartialText = ""

          currentRecognizer.close()
          currentRecognizer = Recognizer(model, SAMPLE_RATE, WAKE_WORD_GRAMMAR)

          _uiState.update { it.copy(state = VoiceState.PROCESSING, amplitude = 0f) }

          val callback = onQuestionCaptured
          if (callback != null) {
            callback(wavBytes, finalCommandText)
          } else {
            scope.launch {
              delay(2000L)
              setProcessingFinished()
            }
          }
        }
      }
    }
  }

  private fun isWakeWordMatch(text: String): Boolean {
    val lower = text.lowercase().trim()
    return lower.contains("olá óculos") ||
        lower.contains("ola oculos") ||
        lower.contains("óculos") ||
        lower.contains("oculos") ||
        lower.contains("ei assistente") ||
        lower.contains("hey assistente")
  }

  private fun extractTextFromJson(json: String): String =
      try {
        JSONObject(json).optString("text", "")
      } catch (e: Exception) {
        ""
      }

  private fun extractPartialFromJson(json: String): String =
      try {
        JSONObject(json).optString("partial", "")
      } catch (e: Exception) {
        ""
      }

  private fun calculateRmsAmplitude(buffer: ByteArray, length: Int): Float {
    if (length < 2) return 0f
    var sum = 0.0
    val shortCount = length / 2
    val byteBuffer = ByteBuffer.wrap(buffer, 0, length).order(ByteOrder.LITTLE_ENDIAN)
    for (i in 0 until shortCount) {
      val sample = byteBuffer.short / 32768.0
      sum += sample * sample
    }
    val rms = sqrt(sum / shortCount).toFloat()
    return (rms * 4.5f).coerceIn(0f, 1f)
  }
}
