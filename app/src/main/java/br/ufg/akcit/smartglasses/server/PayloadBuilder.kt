package br.ufg.akcit.smartglasses.server

import android.graphics.Bitmap
import com.google.protobuf.ByteString
import com.metaglass.proto.MediaPayload
import com.metaglass.proto.mediaPayload
import java.io.ByteArrayOutputStream

object PayloadBuilder {
  private const val QUERY_JPEG_QUALITY = 85
  private const val STREAM_JPEG_QUALITY = 75
  private const val CONTEXT_HINT_KEY = "context_hint"
  private const val CONTEXT_HINT_QUERY = "user_query"
  private const val CONTEXT_HINT_SCENE = "visual_scene"

  fun buildQueryPayloads(
      wavBytes: ByteArray,
      sampleRate: Int = 16000,
      photo: Bitmap? = null,
      commandText: String? = null,
  ): List<MediaPayload> {
    val payloads = mutableListOf<MediaPayload>()
    if (!commandText.isNullOrBlank()) {
      payloads += textPayload(commandText.trim())
    }
    payloads += audioPayload(wavBytes, sampleRate)
    photo?.let { payloads += queryImagePayload(it) }
    return payloads
  }

  /**
   * Raw 16-bit little-endian mono PCM payload for ambient context streaming.
   * Required by Context.StreamContext proto spec: mime_type "audio/l16".
   */
  fun buildAudioL16Payload(
      pcmBytes: ByteArray,
      sampleRate: Int = 16000,
      channels: Int = 1,
  ): MediaPayload = mediaPayload {
    data = ByteString.copyFrom(pcmBytes)
    mimeType = "audio/l16"
    metadata["sample_rate"] = sampleRate.toString()
    metadata["channels"] = channels.toString()
  }

  /**
   * Ambient camera scene frame payload for Context.StreamContext.
   */
  fun buildFramePayload(
      bitmap: Bitmap,
      quality: Int = STREAM_JPEG_QUALITY,
  ): MediaPayload {
    val stream = ByteArrayOutputStream()
    bitmap.compress(Bitmap.CompressFormat.JPEG, quality, stream)
    return mediaPayload {
      data = ByteString.copyFrom(stream.toByteArray())
      mimeType = "image/jpeg"
      metadata[CONTEXT_HINT_KEY] = CONTEXT_HINT_SCENE
      metadata["width"] = bitmap.width.toString()
      metadata["height"] = bitmap.height.toString()
    }
  }

  private fun textPayload(text: String): MediaPayload = mediaPayload {
    data = ByteString.copyFromUtf8(text)
    mimeType = "text/plain"
    metadata[CONTEXT_HINT_KEY] = CONTEXT_HINT_QUERY
  }

  private fun audioPayload(wavBytes: ByteArray, sampleRate: Int): MediaPayload = mediaPayload {
    data = ByteString.copyFrom(wavBytes)
    mimeType = "audio/wav"
    metadata[CONTEXT_HINT_KEY] = CONTEXT_HINT_QUERY
    metadata["sample_rate"] = sampleRate.toString()
  }

  private fun queryImagePayload(bitmap: Bitmap): MediaPayload {
    val stream = ByteArrayOutputStream()
    bitmap.compress(Bitmap.CompressFormat.JPEG, QUERY_JPEG_QUALITY, stream)
    return mediaPayload {
      data = ByteString.copyFrom(stream.toByteArray())
      mimeType = "image/jpeg"
      metadata[CONTEXT_HINT_KEY] = CONTEXT_HINT_QUERY
      metadata["width"] = bitmap.width.toString()
      metadata["height"] = bitmap.height.toString()
    }
  }
}
