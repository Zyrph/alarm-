package com.quizwake.alarm

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat

class WakeCheckReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val alarmId = intent.getStringExtra("alarm_id") ?: return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

        when (intent.action) {
            ACTION_PROMPT_CHECK -> {
                val ch = NotificationChannel(CHANNEL_ID, "Wake-Up Check", NotificationManager.IMPORTANCE_HIGH)
                nm.createNotificationChannel(ch)

                val confirmIntent = Intent(context, WakeCheckReceiver::class.java).apply {
                    action = ACTION_CONFIRM_AWAKE
                    putExtra("alarm_id", alarmId)
                }
                val confirmPi = PendingIntent.getBroadcast(
                    context,
                    ("confirm_$alarmId").hashCode(),
                    confirmIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )

                val notif = NotificationCompat.Builder(context, CHANNEL_ID)
                    .setSmallIcon(R.drawable.ic_alarm)
                    .setContentTitle("Are you still awake?")
                    .setContentText("Tap within 60 seconds or the alarm will ring again.")
                    .setPriority(NotificationCompat.PRIORITY_HIGH)
                    .setAutoCancel(true)
                    .setContentIntent(confirmPi)
                    .addAction(0, "I'm Awake", confirmPi)
                    .build()
                nm.notify(NOTIF_ID, notif)

                // If user doesn't tap within 60s, re-ring
                val failIntent = Intent(context, WakeCheckReceiver::class.java).apply {
                    action = ACTION_FAIL_CHECK
                    putExtra("alarm_id", alarmId)
                }
                val failPi = PendingIntent.getBroadcast(
                    context,
                    ("fail_$alarmId").hashCode(),
                    failIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, System.currentTimeMillis() + 60_000L, failPi)
            }

            ACTION_CONFIRM_AWAKE -> {
                nm.cancel(NOTIF_ID)
                val failIntent = Intent(context, WakeCheckReceiver::class.java).apply {
                    action = ACTION_FAIL_CHECK
                    putExtra("alarm_id", alarmId)
                }
                val failPi = PendingIntent.getBroadcast(
                    context,
                    ("fail_$alarmId").hashCode(),
                    failIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                am.cancel(failPi)
            }

            ACTION_FAIL_CHECK -> {
                nm.cancel(NOTIF_ID)
                val serviceIntent = Intent(context, AlarmService::class.java).apply {
                    putExtra("alarm_id", alarmId)
                }
                ContextCompat.startForegroundService(context, serviceIntent)
            }
        }
    }

    companion object {
        const val ACTION_PROMPT_CHECK = "com.quizwake.alarm.PROMPT_CHECK"
        const val ACTION_CONFIRM_AWAKE = "com.quizwake.alarm.CONFIRM_AWAKE"
        const val ACTION_FAIL_CHECK = "com.quizwake.alarm.FAIL_CHECK"
        const val CHANNEL_ID = "quizwake_wakecheck"
        const val NOTIF_ID = 4409
    }
}
