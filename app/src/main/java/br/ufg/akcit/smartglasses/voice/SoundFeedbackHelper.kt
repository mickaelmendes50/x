package br.ufg.akcit.smartglasses.voice

import android.media.AudioManager
import android.media.ToneGenerator
import android.util.Log

/**
 * Low-latency audio feedback helper using ToneGenerator (beeps).
 */
class SoundFeedbackHelper {

  private val tag = "SoundFeedbackHelper"
  private var toneGenerator: ToneGenerator? = null

  init {
    try {
      toneGenerator = ToneGenerator(AudioManager.STREAM_MUSIC, 100)
    } catch (e: Exception) {
      Log.e(tag, "Failed to initialize ToneGenerator for STREAM_MUSIC", e)
      try {
        toneGenerator = ToneGenerator(AudioManager.STREAM_SYSTEM, 100)
      } catch (e2: Exception) {
        Log.e(tag, "Failed to initialize ToneGenerator for STREAM_SYSTEM", e2)
      }
    }
  }

  /** Plays an immediate wake-up beep (confirming wake word recognized). */
  fun playWakeBeep() {
    try {
      toneGenerator?.startTone(ToneGenerator.TONE_PROP_BEEP2, 180)
    } catch (e: Exception) {
      Log.e(tag, "Error playing wake beep", e)
    }
  }

  /** Plays a confirmation tone (e.g. question/command captured). */
  fun playConfirmTone() {
    try {
      toneGenerator?.startTone(ToneGenerator.TONE_PROP_ACK, 150)
    } catch (e: Exception) {
      Log.e(tag, "Error playing confirm tone", e)
    }
  }

  /** Plays a cancel/abort tone. */
  fun playCancelTone() {
    try {
      toneGenerator?.startTone(ToneGenerator.TONE_PROP_PROMPT, 120)
    } catch (e: Exception) {
      Log.e(tag, "Error playing cancel tone", e)
    }
  }

  /** Plays an error tone. */
  fun playErrorTone() {
    try {
      toneGenerator?.startTone(ToneGenerator.TONE_PROP_NACK, 250)
    } catch (e: Exception) {
      Log.e(tag, "Error playing error tone", e)
    }
  }

  fun release() {
    try {
      toneGenerator?.release()
      toneGenerator = null
    } catch (e: Exception) {
      Log.e(tag, "Error releasing ToneGenerator", e)
    }
  }
}
