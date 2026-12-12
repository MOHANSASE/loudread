package com.loudread.alarm

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.core.app.NotificationCompat
import kotlin.concurrent.thread
import kotlin.math.sin

class AlarmRingingService : Service() {

    companion object {
        const val ACTION_MUTE_SIREN = "com.loudread.alarm.MUTE_SIREN"
        const val ACTION_RESUME_SIREN = "com.loudread.alarm.RESUME_SIREN"
        const val ACTION_DISMISS = "com.loudread.alarm.DISMISS"
        private const val CHANNEL_ID = "loudread_alarm_channel"
        private const val NOTIF_ID = 9001

        @Volatile
        var isPausedForSpeech: Boolean = false
    }

    @Volatile
    private var isRunning = false
    private var wakeLock: PowerManager.WakeLock? = null
    private var vibrator: Vibrator? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_MUTE_SIREN -> {
                isPausedForSpeech = true
                return START_STICKY
            }
            ACTION_RESUME_SIREN -> {
                isPausedForSpeech = false
                return START_STICKY
            }
            ACTION_DISMISS -> {
                stopSelf()
                return START_NOT_STICKY
            }
        }

        val config = AlarmStorage.load(this)
        val phrase = intent?.getStringExtra("phrase") ?: config.phrase
        val label = intent?.getStringExtra("label") ?: config.label
        val loudness = intent?.getIntExtra("loudness", config.loudnessThreshold) ?: config.loudnessThreshold
        val match = intent?.getIntExtra("match", config.matchThreshold) ?: config.matchThreshold

        acquireWakeLock()
        createNotificationChannel()

        val fullScreenIntent = Intent(this, RingingActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            putExtra("phrase", phrase)
            putExtra("label", label)
            putExtra("loudness", loudness)
            putExtra("match", match)
        }
        val fullScreenPi = PendingIntent.getActivity(
            this,
            0,
            fullScreenIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification: Notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("LoudRead Alarm: $label")
            .setContentText("Read your message out loud to stop the alarm!")
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setOngoing(true)
            .setFullScreenIntent(fullScreenPi, true)
            .build()

        startForeground(NOTIF_ID, notification)
        startActivity(fullScreenIntent)

        if (!isRunning) {
            isRunning = true
            isPausedForSpeech = false
            startSynthesizedSirenLoop()
        }

        return START_STICKY
    }

    private fun startSynthesizedSirenLoop() {
        vibrator = getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        thread(start = true, name = "AlarmSirenThread") {
            val sampleRate = 22050
            val bufferSize = sampleRate / 2
            val audioTrack = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(bufferSize * 2)
                .build()

            val samples = ShortArray(bufferSize)
            var phase = 0.0
            var highTone = true
            audioTrack.play()

            while (isRunning) {
                if (isPausedForSpeech) {
                    Thread.sleep(120)
                    continue
                }
                val freq = if (highTone) 880.0 else 587.33
                highTone = !highTone
                for (i in 0 until bufferSize) {
                    samples[i] = (sin(phase) * 26000).toInt().toShort()
                    phase += 2.0 * Math.PI * freq / sampleRate
                }
                audioTrack.write(samples, 0, bufferSize)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vibrator?.vibrate(VibrationEffect.createOneShot(250, VibrationEffect.DEFAULT_AMPLITUDE))
                }
            }

            try {
                audioTrack.stop()
                audioTrack.release()
            } catch (_: Exception) {}
        }
    }

    private fun acquireWakeLock() {
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = pm.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP,
            "LoudReadAlarm::RingingWakeLock"
        ).apply {
            acquire(10 * 60 * 1000L)
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "LoudRead Active Alarms",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Full-screen voice-lock alarm notifications"
                setSound(null, null)
            }
            val nm = getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(channel)
        }
    }

    override fun onDestroy() {
        isRunning = false
        vibrator?.cancel()
        wakeLock?.let { if (it.isHeld) it.release() }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
