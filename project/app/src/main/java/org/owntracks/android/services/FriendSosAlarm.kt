package org.owntracks.android.services

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import timber.log.Timber

/**
 * When a friend sends an SOS (or the admin sends a test), this phone must be heard even if it's
 * locked or on silent: the same generated siren as "Sound alarm", on the alarm stream at full
 * volume (put back afterwards), with vibration, until someone taps Stop or [maxMs] passes.
 * FriendSosActivity shows over the lock screen while it sounds.
 */
@Singleton
class FriendSosAlarm @Inject constructor(@param:ApplicationContext private val context: Context) {
  /** What's sounding: shown by the full-screen alert. null when quiet. */
  data class Alert(val title: String, val body: String, val contactId: String?, val test: Boolean)

  private val mutableAlert = MutableStateFlow<Alert?>(null)
  val alert: StateFlow<Alert?>
    get() = mutableAlert

  private val handler = Handler(Looper.getMainLooper())
  private val audio by lazy { context.getSystemService(AudioManager::class.java) }
  private val vibrator: Vibrator? by lazy {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
      context.getSystemService(VibratorManager::class.java)?.defaultVibrator
    } else {
      @Suppress("DEPRECATION") context.getSystemService(Vibrator::class.java)
    }
  }
  private var track: AudioTrack? = null
  private var savedVolume: Int? = null
  private var wakeLock: PowerManager.WakeLock? = null
  private val timeout = Runnable { stop() }

  fun start(alert: Alert): Boolean =
      handler.post {
        mutableAlert.value = alert
        if (track == null) startSound()
        handler.removeCallbacks(timeout)
        handler.postDelayed(timeout, if (alert.test) TEST_MAX_MS else MAX_MS)
      }

  /** Stops the sound; with [contactId], only if that person's alert is the one sounding */
  fun stop(contactId: String? = null): Boolean =
      handler.post {
        val current = mutableAlert.value ?: return@post
        if (contactId != null && current.contactId != contactId) return@post
        handler.removeCallbacks(timeout)
        mutableAlert.value = null
        stopSound()
      }

  private fun startSound() {
    wakeLock =
        context
            .getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "trailkeep:friendsos")
            .apply { acquire(MAX_MS + 10_000) }
    try {
      savedVolume = audio.getStreamVolume(AudioManager.STREAM_ALARM)
      audio.setStreamVolume(AudioManager.STREAM_ALARM, audio.getStreamMaxVolume(AudioManager.STREAM_ALARM), 0)
    } catch (e: SecurityException) {
      Timber.w(e, "Not allowed to raise the alarm volume (Do Not Disturb?)")
    }
    val attributes =
        AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM) // the alarm stream plays in silent mode
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
    try {
      val samples = SosSiren.sirenWail(SosSiren.SAMPLE_RATE)
      track =
          AudioTrack.Builder()
              .setAudioAttributes(attributes)
              .setAudioFormat(
                  AudioFormat.Builder()
                      .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                      .setSampleRate(SosSiren.SAMPLE_RATE)
                      .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                      .build(),
              )
              .setTransferMode(AudioTrack.MODE_STATIC)
              .setBufferSizeInBytes(samples.size * 2)
              .build()
              .apply {
                write(samples, 0, samples.size)
                setLoopPoints(0, samples.size, -1)
                setVolume(AudioTrack.getMaxVolume())
                play()
              }
    } catch (e: Exception) {
      Timber.e(e, "Could not play the SOS alarm")
    }
    val pattern = longArrayOf(0, 900, 400)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      vibrator?.vibrate(VibrationEffect.createWaveform(pattern, 0), attributes)
    } else {
      @Suppress("DEPRECATION") vibrator?.vibrate(pattern, 0)
    }
  }

  private fun stopSound() {
    track?.run {
      try {
        stop()
      } catch (_: IllegalStateException) {}
      release()
    }
    track = null
    vibrator?.cancel()
    savedVolume?.let {
      try {
        audio.setStreamVolume(AudioManager.STREAM_ALARM, it, 0)
      } catch (e: SecurityException) {
        Timber.w(e, "Could not restore the alarm volume")
      }
    }
    savedVolume = null
    wakeLock?.takeIf { it.isHeld }?.release()
    wakeLock = null
  }

  companion object {
    /** A real SOS sounds until someone answers, but not forever: 5 minutes */
    const val MAX_MS = 5 * 60_000L
    /** A test is as loud as the real thing, but short: people may be away from their phones */
    const val TEST_MAX_MS = 5_000L
  }
}
