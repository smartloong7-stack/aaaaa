package com.classalarm.app.notification

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.classalarm.app.ClassAlarmApp
import com.classalarm.app.ai.DailyQuoteManager
import com.classalarm.app.alarm.AutoAlarmScheduler
import com.classalarm.app.data.ScheduleRepository
import com.classalarm.app.widget.ScheduleWidgetProvider
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId

class DailyRefreshReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val data = ScheduleRepository.loadSnapshot(context)
        AutoAlarmScheduler.syncNextAlarm(context, data)
        ScheduleWidgetProvider.refreshAll(context)
        LockScreenCardManager.sync(context, data)
        scheduleNextMidnightRefresh(context)

        // Generate a fresh AI inspirational quote once a day in background if enabled
        val app = context.applicationContext as? ClassAlarmApp
        if (app != null && data.settings.dailyQuoteEnabled &&
            data.settings.dailyQuoteDate != LocalDate.now().toString() &&
            data.settings.aiConfig.apiKey.isNotBlank()
        ) {
            val pendingResult = goAsync()
            app.appScope.launch {
                try {
                    DailyQuoteManager.ensureTodayQuote(app, forceRegenerate = false)
                } finally {
                    pendingResult.finish()
                }
            }
        }
    }

    companion object {
        const val ACTION_DAILY_REFRESH = "com.classalarm.app.ACTION_DAILY_REFRESH"

        fun scheduleNextMidnightRefresh(context: Context) {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            val intent = Intent(context, DailyRefreshReceiver::class.java).apply {
                action = ACTION_DAILY_REFRESH
            }
            val pendingIntent = PendingIntent.getBroadcast(
                context,
                2026,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val nextMidnightMillis = LocalDate.now()
                .plusDays(1)
                .atTime(0, 1)
                .atZone(ZoneId.systemDefault())
                .toInstant()
                .toEpochMilli()

            alarmManager.setInexactRepeating(
                AlarmManager.RTC,
                nextMidnightMillis,
                AlarmManager.INTERVAL_DAY,
                pendingIntent
            )
        }
    }
}
