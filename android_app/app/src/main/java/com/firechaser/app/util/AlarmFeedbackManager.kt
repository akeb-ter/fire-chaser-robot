package com.firechaser.app.util

import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import kotlinx.coroutines.*

class AlarmFeedbackManager(private val context: Context) {
    private var isAlarmActive = false
    private var alarmJob: Job? = null
    private var toneGenerator: ToneGenerator? = null

    private val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val vibratorManager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
        vibratorManager?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }

    init {
        try {
            toneGenerator = ToneGenerator(AudioManager.STREAM_ALARM, 100)
        } catch (_: Exception) {}
    }

    fun startEmergencyAlarm(coroutineScope: CoroutineScope) {
        if (isAlarmActive) return
        isAlarmActive = true

        // Continuous high-urgency vibration pattern
        vibrator?.let { v ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val timings = longArrayOf(0, 250, 150, 250, 400)
                val amplitudes = intArrayOf(0, 255, 0, 255, 0)
                v.vibrate(VibrationEffect.createWaveform(timings, amplitudes, 0))
            } else {
                @Suppress("DEPRECATION")
                v.vibrate(longArrayOf(0, 250, 150, 250, 400), 0)
            }
        }

        // Periodic high-pitched dual beep tone
        alarmJob = coroutineScope.launch(Dispatchers.IO) {
            while (isActive && isAlarmActive) {
                try {
                    toneGenerator?.startTone(ToneGenerator.TONE_CDMA_EMERGENCY_RINGBACK, 300)
                } catch (_: Exception) {}
                delay(800)
            }
        }
    }

    fun stopEmergencyAlarm() {
        isAlarmActive = false
        alarmJob?.cancel()
        alarmJob = null
        try {
            toneGenerator?.stopTone()
        } catch (_: Exception) {}
        vibrator?.cancel()
    }

    fun release() {
        stopEmergencyAlarm()
        toneGenerator?.release()
        toneGenerator = null
    }
}
