package com.classalarm.app.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat

class AlarmTriggerReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_FIRE_ALARM) return

        val serviceIntent = Intent(context, AlarmRingService::class.java).apply {
            action = AlarmRingService.ACTION_START_RING
            putExtra(
                AutoAlarmScheduler.EXTRA_COURSE_NAME,
                intent.getStringExtra(AutoAlarmScheduler.EXTRA_COURSE_NAME) ?: "早课起床"
            )
            putExtra(
                AutoAlarmScheduler.EXTRA_CLASS_TIME,
                intent.getStringExtra(AutoAlarmScheduler.EXTRA_CLASS_TIME) ?: ""
            )
            putExtra(
                AutoAlarmScheduler.EXTRA_LOCATION,
                intent.getStringExtra(AutoAlarmScheduler.EXTRA_LOCATION) ?: ""
            )
            putExtra(
                AutoAlarmScheduler.EXTRA_ALARM_TIME,
                intent.getStringExtra(AutoAlarmScheduler.EXTRA_ALARM_TIME) ?: ""
            )
            putExtra(
                AutoAlarmScheduler.EXTRA_IS_TEST,
                intent.getBooleanExtra(AutoAlarmScheduler.EXTRA_IS_TEST, false)
            )
        }

        ContextCompat.startForegroundService(context, serviceIntent)
    }

    companion object {
        const val ACTION_FIRE_ALARM = "com.classalarm.app.ACTION_FIRE_AUTO_ALARM"
    }
}
