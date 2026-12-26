package com.quizwake.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val alarmId = intent.getStringExtra("alarm_id") ?: return
        val isSnooze = intent.getBooleanExtra("is_snooze", false)

        // Reschedule next recurring occurrence automatically
        val store = QuizWakeStore(context)
        val alarm = store.getAlarmById(alarmId)
        if (alarm != null && !isSnooze) {
            if (alarm.daysOfWeek.isNotEmpty()) {
                AlarmScheduler.scheduleAlarm(context, alarm)
            } else {
                store.upsertAlarm(alarm.copy(enabled = false))
            }
        }

        val serviceIntent = Intent(context, AlarmService::class.java).apply {
            putExtra("alarm_id", alarmId)
        }
        ContextCompat.startForegroundService(context, serviceIntent)
    }
}
