package com.classalarm.app.alarm

import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import com.classalarm.app.MainActivity
import com.classalarm.app.data.AppData
import com.classalarm.app.domain.NextAutoAlarm
import com.classalarm.app.domain.ScheduleEngine
import java.time.LocalDateTime
import java.time.ZoneId

object AutoAlarmScheduler {

    private const val REQ_AUTO_ALARM = 4001
    private const val REQ_SNOOZE_ALARM = 4002
    private const val REQ_TEST_ALARM = 4003
    private const val REQ_SHOW_INFO = 4000

    const val EXTRA_COURSE_NAME = "extra_course_name"
    const val EXTRA_CLASS_TIME = "extra_class_time"
    const val EXTRA_LOCATION = "extra_location"
    const val EXTRA_ALARM_TIME = "extra_alarm_time"
    const val EXTRA_IS_TEST = "extra_is_test"

    /**
     * Automatically cancels any outdated scheduled alarm and registers the exact next
     * morning class wake-up alarm with Android's AlarmManager.setAlarmClock().
     * Called automatically whenever courses/settings are saved, at midnight, after boot,
     * and after dismissing today's alarm — ZERO user clicks required!
     */
    fun syncNextAlarm(context: Context, data: AppData): NextAutoAlarm? {
        val appContext = context.applicationContext
        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
            ?: return null

        cancelAutoAlarm(appContext, alarmManager)

        val next = ScheduleEngine.findNextAutoAlarm(data) ?: return null
        val triggerMillis = next.triggerDateTime
            .atZone(ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()

        val triggerIntent = Intent(appContext, AlarmTriggerReceiver::class.java).apply {
            action = AlarmTriggerReceiver.ACTION_FIRE_ALARM
            putExtra(EXTRA_COURSE_NAME, "[${next.plan.sourceTag}] ${next.plan.title}")
            putExtra(EXTRA_CLASS_TIME, ScheduleEngine.formatTime(next.plan.classStartTime))
            putExtra(EXTRA_LOCATION, next.plan.location)
            putExtra(EXTRA_ALARM_TIME, ScheduleEngine.formatTime(next.plan.alarmTime))
            putExtra(EXTRA_IS_TEST, false)
        }
        val triggerPi = PendingIntent.getBroadcast(
            appContext,
            REQ_AUTO_ALARM,
            triggerIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        scheduleExactAlarmClock(appContext, alarmManager, triggerMillis, triggerPi)
        return next
    }

    fun cancelAutoAlarm(context: Context, alarmManager: AlarmManager? = null) {
        val appContext = context.applicationContext
        val am = alarmManager ?: (appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager) ?: return
        val intent = Intent(appContext, AlarmTriggerReceiver::class.java).apply {
            action = AlarmTriggerReceiver.ACTION_FIRE_ALARM
        }
        val pi = PendingIntent.getBroadcast(
            appContext,
            REQ_AUTO_ALARM,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pi != null) {
            am.cancel(pi)
            pi.cancel()
        }
    }

    fun scheduleSnooze(
        context: Context,
        courseName: String,
        classTime: String,
        location: String,
        minutes: Int = 10
    ) {
        val appContext = context.applicationContext
        val am = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val snoozeTime = LocalDateTime.now().plusMinutes(minutes.toLong())
        val triggerMillis = snoozeTime.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

        val intent = Intent(appContext, AlarmTriggerReceiver::class.java).apply {
            action = AlarmTriggerReceiver.ACTION_FIRE_ALARM
            putExtra(EXTRA_COURSE_NAME, "$courseName（再睡${minutes}分钟）")
            putExtra(EXTRA_CLASS_TIME, classTime)
            putExtra(EXTRA_LOCATION, location)
            putExtra(EXTRA_ALARM_TIME, ScheduleEngine.formatTime(snoozeTime.toLocalTime()))
            putExtra(EXTRA_IS_TEST, false)
        }
        val pi = PendingIntent.getBroadcast(
            appContext,
            REQ_SNOOZE_ALARM,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        scheduleExactAlarmClock(appContext, am, triggerMillis, pi)
    }

    fun scheduleTestRingInSeconds(context: Context, seconds: Int = 5): Result<Unit> = runCatching {
        val appContext = context.applicationContext
        val am = appContext.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val triggerAt = LocalDateTime.now().plusSeconds(seconds.toLong())
        val triggerMillis = triggerAt.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

        val intent = Intent(appContext, AlarmTriggerReceiver::class.java).apply {
            action = AlarmTriggerReceiver.ACTION_FIRE_ALARM
            putExtra(EXTRA_COURSE_NAME, "早课闹钟测试响铃")
            putExtra(EXTRA_CLASS_TIME, "08:30")
            putExtra(EXTRA_LOCATION, "长安校区 · 测试正常")
            putExtra(EXTRA_ALARM_TIME, ScheduleEngine.formatTime(triggerAt.toLocalTime()))
            putExtra(EXTRA_IS_TEST, true)
        }
        val pi = PendingIntent.getBroadcast(
            appContext,
            REQ_TEST_ALARM,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        scheduleExactAlarmClock(appContext, am, triggerMillis, pi)
    }

    private fun scheduleExactAlarmClock(
        appContext: Context,
        alarmManager: AlarmManager,
        triggerMillis: Long,
        triggerPi: PendingIntent
    ) {
        val showIntent = Intent(appContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val showPi = PendingIntent.getActivity(
            appContext,
            REQ_SHOW_INFO,
            showIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val info = AlarmManager.AlarmClockInfo(triggerMillis, showPi)
        runCatching {
            alarmManager.setAlarmClock(info, triggerPi)
        }.onFailure {
            // Fallback in case exact alarm permission was revoked by user
            runCatching {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMillis, triggerPi)
            }
        }
    }

    fun canScheduleExactAlarms(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return false
        return am.canScheduleExactAlarms()
    }

    fun canUseFullScreenIntent(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return true
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return true
        return nm.canUseFullScreenIntent()
    }

    fun openExactAlarmSettings(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                data = Uri.parse("package:${context.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { context.startActivity(intent) }
        }
    }

    fun openFullScreenIntentSettings(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val intent = Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT).apply {
                data = Uri.parse("package:${context.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { context.startActivity(intent) }
        } else {
            SystemAlarmWriter.openNotificationSettings(context)
        }
    }
}
