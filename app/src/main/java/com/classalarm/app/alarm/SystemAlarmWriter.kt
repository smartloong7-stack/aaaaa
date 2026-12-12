package com.classalarm.app.alarm

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.AlarmClock
import android.provider.Settings
import com.classalarm.app.domain.AlarmPlan
import java.util.Calendar

object SystemAlarmWriter {

    /**
     * Writes an alarm into the phone's built-in System Clock app (OriginOS Clock / Android Clock).
     *
     * @param repeatWeekly When true, sets EXTRA_DAYS for the course's dayOfWeek so the system alarm repeats weekly.
     *                     When false, creates a one-shot alarm for the next occurrence (best for tomorrow / odd-even weeks).
     * @param skipUi       When true, requests the Clock app to save silently without opening UI.
     *                     Note: OriginOS may restrict silent multi-alarm creation unless background popup permission is granted.
     */
    fun writeAlarm(
        context: Context,
        plan: AlarmPlan,
        repeatWeekly: Boolean = false,
        skipUi: Boolean = false
    ): Result<Unit> = runCatching {
        val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
            putExtra(AlarmClock.EXTRA_HOUR, plan.alarmTime.hour)
            putExtra(AlarmClock.EXTRA_MINUTES, plan.alarmTime.minute)
            putExtra(AlarmClock.EXTRA_MESSAGE, plan.label)
            putExtra(AlarmClock.EXTRA_VIBRATE, true)
            putExtra(AlarmClock.EXTRA_SKIP_UI, skipUi)
            if (repeatWeekly) {
                putIntegerArrayListExtra(
                    AlarmClock.EXTRA_DAYS,
                    arrayListOf(toCalendarDay(plan.dayOfWeek))
                )
            }
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val resolved = intent.resolveActivity(context.packageManager)
        if (resolved == null) {
            error("未找到手机自带的「时钟/闹钟」应用，请检查系统闹钟是否已启用")
        }
        context.startActivity(intent)
    }

    fun openSystemClock(context: Context): Result<Unit> = runCatching {
        val intent = Intent(AlarmClock.ACTION_SHOW_ALARMS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    fun openNotificationSettings(context: Context) {
        val intent = Intent().apply {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                action = Settings.ACTION_APP_NOTIFICATION_SETTINGS
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            } else {
                action = Settings.ACTION_APPLICATION_DETAILS_SETTINGS
                data = Uri.fromParts("package", context.packageName, null)
            }
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    fun openAppDetailsSettings(context: Context) {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", context.packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    fun toCalendarDay(isoDayOfWeek: Int): Int = when (isoDayOfWeek) {
        1 -> Calendar.MONDAY
        2 -> Calendar.TUESDAY
        3 -> Calendar.WEDNESDAY
        4 -> Calendar.THURSDAY
        5 -> Calendar.FRIDAY
        6 -> Calendar.SATURDAY
        7 -> Calendar.SUNDAY
        else -> Calendar.MONDAY
    }
}
