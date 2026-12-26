package com.quizwake.alarm

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat

class AlarmService : Service() {

    private var mediaPlayer: MediaPlayer? = null
    private var vibrator: Vibrator? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private val handler = Handler(Looper.getMainLooper())
    private var currentVolume = 0.2f
    private var activeAlarmId: String? = null
    private var lockVolumeButtons = true
    private var rampVolume = true

    private val volumeTick = object : Runnable {
        override fun run() {
            if (rampVolume && currentVolume < 1.0f) {
                currentVolume = (currentVolume + 0.08f).coerceAtMost(1.0f)
                mediaPlayer?.setVolume(currentVolume, currentVolume)
            }
            if (lockVolumeButtons) {
                enforceAlarmStreamVolume(minRatio = if (rampVolume) currentVolume else 0.9f)
            }
            handler.postDelayed(this, 1800)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }

        val alarmId = intent?.getStringExtra("alarm_id") ?: ""
        val isTest = intent?.getBooleanExtra("is_test", false) ?: false
        activeAlarmId = alarmId

        val store = QuizWakeStore(this)
        val alarm = store.getAlarmById(alarmId) ?: AlarmConfig(label = if (isTest) "Test Alarm" else "Alarm")

        lockVolumeButtons = alarm.lockVolumeButtons
        rampVolume = alarm.volumeRamp
        currentVolume = if (rampVolume) 0.25f else 1.0f

        acquireWakeLock()
        createNotificationChannel()
        startForeground(NOTIF_ID, buildNotification(alarm, isTest))
        startAlarmAudio(alarm)
        if (alarm.vibrate) startVibration()

        handler.removeCallbacks(volumeTick)
        handler.postDelayed(volumeTick, 1500)

        // Launch lock-screen quiz UI immediately
        val ringIntent = Intent(this, AlarmRingActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            putExtra("alarm_id", alarm.id)
            putExtra("is_test", isTest)
        }
        startActivity(ringIntent)

        return START_STICKY
    }

    fun boostVolume() {
        currentVolume = 1.0f
        mediaPlayer?.setVolume(1.0f, 1.0f)
        enforceAlarmStreamVolume(1.0f)
    }

    private fun enforceAlarmStreamVolume(minRatio: Float) {
        val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val max = am.getStreamMaxVolume(AudioManager.STREAM_ALARM)
        val target = (max * minRatio).toInt().coerceAtLeast(1)
        val cur = am.getStreamVolume(AudioManager.STREAM_ALARM)
        if (cur < target) {
            runCatching { am.setStreamVolume(AudioManager.STREAM_ALARM, target, 0) }
        }
    }

    private fun startAlarmAudio(alarm: AlarmConfig) {
        stopAudio()
        val uri: Uri = if (alarm.customSoundUri.isNotBlank()) {
            Uri.parse(alarm.customSoundUri)
        } else {
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
        }

        mediaPlayer = MediaPlayer().apply {
            setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            runCatching {
                setDataSource(this@AlarmService, uri)
                isLooping = true
                setVolume(currentVolume, currentVolume)
                prepare()
                start()
            }.onFailure {
                val fallback = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                reset()
                setDataSource(this@AlarmService, fallback)
                isLooping = true
                prepare()
                start()
            }
        }
    }

    private fun startVibration() {
        vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        }
        val pattern = longArrayOf(0, 600, 300, 600, 300)
        vibrator?.vibrate(VibrationEffect.createWaveform(pattern, 0))
    }

    private fun acquireWakeLock() {
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "QuizWake::AlarmLock").apply {
            acquire(15 * 60_000L)
        }
    }

    private fun buildNotification(alarm: AlarmConfig, isTest: Boolean): Notification {
        val fullScreenIntent = Intent(this, AlarmRingActivity::class.java).apply {
            putExtra("alarm_id", alarm.id)
            putExtra("is_test", isTest)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        val pi = PendingIntent.getActivity(
            this,
            901,
            fullScreenIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_alarm)
            .setContentTitle(alarm.label)
            .setContentText("Solve the quiz to dismiss this alarm")
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setOngoing(true)
            .setAutoCancel(false)
            .setFullScreenIntent(pi, true)
            .setContentIntent(pi)
            .build()
    }

    private fun createNotificationChannel() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val ch = NotificationChannel(
            CHANNEL_ID,
            "Active Alarm",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Locked ringing alarm alerts"
            setSound(null, null)
            enableVibration(true)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        nm.createNotificationChannel(ch)
    }

    private fun stopAudio() {
        runCatching {
            mediaPlayer?.stop()
            mediaPlayer?.release()
        }
        mediaPlayer = null
    }

    override fun onDestroy() {
        handler.removeCallbacks(volumeTick)
        stopAudio()
        vibrator?.cancel()
        runCatching { if (wakeLock?.isHeld == true) wakeLock?.release() }
        super.onDestroy()
    }

    companion object {
        const val CHANNEL_ID = "quizwake_alarm_channel"
        const val NOTIF_ID = 4401
        const val ACTION_STOP = "com.quizwake.alarm.STOP"

        fun stop(context: Context) {
            context.stopService(Intent(context, AlarmService::class.java))
        }
    }
}
