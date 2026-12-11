package com.example.ui.exam

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.Ringtone
import android.media.RingtoneManager
import android.media.ToneGenerator
import android.os.Build
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Manages the loud repeating anti-cheat alarm on the media stream.
 * Raises STREAM_MUSIC to maximum volume and plays a repeating urgent beep
 * via ToneGenerator (with RingtoneManager fallback).
 */
class ExamAlarmManager {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var alarmJob: Job? = null
    private var toneGenerator: ToneGenerator? = null
    private var fallbackRingtone: Ringtone? = null

    @Volatile
    private var isRinging: Boolean = false

    @Synchronized
    fun startAlarm(context: Context) {
        if (isRinging) return
        isRinging = true

        maximizeMediaVolume(context.applicationContext)

        val generator = try {
            ToneGenerator(AudioManager.STREAM_MUSIC, ToneGenerator.MAX_VOLUME)
        } catch (_: RuntimeException) {
            null
        }

        if (generator != null) {
            toneGenerator = generator
            alarmJob = scope.launch {
                while (isActive && isRinging) {
                    try {
                        generator.startTone(ToneGenerator.TONE_CDMA_EMERGENCY_RINGBACK, 700)
                    } catch (_: RuntimeException) {
                        break
                    }
                    delay(950L)
                }
            }
        } else {
            startFallbackRingtone(context.applicationContext)
        }
    }

    @Synchronized
    fun stopAlarm() {
        isRinging = false
        alarmJob?.cancel()
        alarmJob = null

        try {
            toneGenerator?.stopTone()
            toneGenerator?.release()
        } catch (_: RuntimeException) {
            // Ignore release errors on shutdown
        }
        toneGenerator = null

        try {
            fallbackRingtone?.stop()
        } catch (_: RuntimeException) {
            // Ignore stop errors
        }
        fallbackRingtone = null
    }

    private fun maximizeMediaVolume(context: Context) {
        try {
            val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
            val maxVolume = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, maxVolume, 0)
        } catch (_: SecurityException) {
            // Ignore if system Do Not Disturb restricts programmatic volume changes
        }
    }

    private fun startFallbackRingtone(context: Context) {
        try {
            val alarmUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
                ?: return

            val ringtone = RingtoneManager.getRingtone(context, alarmUri) ?: return
            ringtone.audioAttributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                ringtone.isLooping = true
            }
            fallbackRingtone = ringtone
            ringtone.play()
        } catch (_: Exception) {
            // Best-effort fallback
        }
    }
}
