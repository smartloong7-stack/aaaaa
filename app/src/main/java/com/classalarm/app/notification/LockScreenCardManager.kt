package com.classalarm.app.notification

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.classalarm.app.MainActivity
import com.classalarm.app.R
import com.classalarm.app.data.AppData
import com.classalarm.app.data.dayOfWeekLabel
import com.classalarm.app.domain.ScheduleEngine
import java.time.LocalDate

object LockScreenCardManager {

    const val CHANNEL_ID = "class_alarm_lockscreen_summary"
    const val RESULT_CHANNEL_ID = "class_alarm_quick_result"
    private const val NOTIFICATION_ID = 1001
    private const val RESULT_NOTIFICATION_ID = 1002

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channel = NotificationChannel(
                CHANNEL_ID,
                "锁屏课表与日程倒计时卡片",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "在锁屏和通知栏静默显示今明课数、早课时间及临近考试/作业倒计时（不响铃不震动）"
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                setShowBadge(false)
                enableLights(false)
                enableVibration(false)
                setSound(null, null)
            }
            nm.createNotificationChannel(channel)

            val resultChannel = NotificationChannel(
                RESULT_CHANNEL_ID,
                "语音/快捷设定结果反馈",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "通过蓝心小V快捷指令或语音速记静默添加课程/日程后的结果提示"
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }
            nm.createNotificationChannel(resultChannel)
        }
    }

    fun notifyQuickResult(context: Context, title: String, content: String) {
        ensureChannel(context)
        if (!hasNotificationPermission(context)) return
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            RESULT_NOTIFICATION_ID,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, RESULT_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_alarm)
            .setContentTitle(title)
            .setContentText(content)
            .setStyle(NotificationCompat.BigTextStyle().bigText(content))
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(RESULT_NOTIFICATION_ID, notification) }
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun sync(context: Context, data: AppData) {
        ensureChannel(context)
        val nm = NotificationManagerCompat.from(context)
        if (!data.settings.lockScreenCardEnabled) {
            nm.cancel(NOTIFICATION_ID)
            return
        }
        if (!hasNotificationPermission(context)) {
            return
        }

        val today = LocalDate.now()
        val tomorrow = today.plusDays(1)
        val todaySummary = ScheduleEngine.getDaySummary(data, today)
        val tomorrowSummary = ScheduleEngine.getDaySummary(data, tomorrow)
        val allAlerts = ScheduleEngine.getAllEventAlerts(data, today)
        val activeAlerts = allAlerts.filter { it.isInReminderWindow }
        val nextUpcoming = allAlerts.firstOrNull { !it.event.isCompleted && it.daysRemaining >= 0L }

        val weekPrefix = if (todaySummary.inSemester) "第${todaySummary.weekNumber}周 · " else ""
        val title = if (activeAlerts.isNotEmpty()) {
            val top = activeAlerts.first()
            val more = if (activeAlerts.size > 1) " 等${activeAlerts.size}项" else ""
            "📌 ${top.countdownTag()} ${top.event.type.label}·${top.event.title}$more ｜ 今${todaySummary.courses.size}节 明${tomorrowSummary.courses.size}节"
        } else if (nextUpcoming != null) {
            "${weekPrefix}今${todaySummary.courses.size}节 明${tomorrowSummary.courses.size}节 ｜ 距${nextUpcoming.event.title}${nextUpcoming.countdownTag()}"
        } else {
            "${weekPrefix}今天 ${todaySummary.courses.size} 节课 ｜ 明天 ${tomorrowSummary.courses.size} 节课"
        }

        val todayDetail = if (todaySummary.firstCourse != null && todaySummary.firstClassStartTime != null) {
            "今日(${dayOfWeekLabel(today.dayOfWeek.value)})早课：${ScheduleEngine.formatTime(todaySummary.firstClassStartTime)} ${todaySummary.firstCourse.name}"
        } else {
            "今日(${dayOfWeekLabel(today.dayOfWeek.value)})：无课"
        }

        val tomorrowDetail = if (tomorrowSummary.firstCourse != null && tomorrowSummary.firstClassStartTime != null) {
            val wake = tomorrowSummary.suggestedAlarmTime?.let { " · 闹钟 ${ScheduleEngine.formatTime(it)}" }.orEmpty()
            "明日(${dayOfWeekLabel(tomorrow.dayOfWeek.value)})早课：${ScheduleEngine.formatTime(tomorrowSummary.firstClassStartTime)} ${tomorrowSummary.firstCourse.name}$wake"
        } else {
            "明日(${dayOfWeekLabel(tomorrow.dayOfWeek.value)})：无课"
        }

        val expandedLines = mutableListOf<String>()
        if (activeAlerts.isNotEmpty()) {
            activeAlerts.take(4).forEach { alert ->
                val timePart = if (alert.event.dueTime.isNotBlank()) " ${alert.event.dueTime}" else ""
                val locPart = if (alert.event.location.isNotBlank()) " · ${alert.event.location}" else ""
                expandedLines.add(
                    "⏰ ${alert.countdownTag()} [${alert.event.type.label}] ${alert.event.title} (${ScheduleEngine.formatShortDate(alert.dueDate)}$timePart$locPart)"
                )
            }
        } else if (nextUpcoming != null) {
            val timePart = if (nextUpcoming.event.dueTime.isNotBlank()) " ${nextUpcoming.event.dueTime}" else ""
            expandedLines.add(
                "📅 距离 [${nextUpcoming.event.type.label}] ${nextUpcoming.event.title} ${nextUpcoming.countdownTag()} (${ScheduleEngine.formatShortDate(nextUpcoming.dueDate)}$timePart)"
            )
        }
        expandedLines.add(todayDetail)
        expandedLines.add(tomorrowDetail)

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            1001,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_alarm)
            .setContentTitle(title)
            .setContentText("$todayDetail  |  $tomorrowDetail")
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .bigText(expandedLines.joinToString("\n"))
            )
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(pendingIntent)
            .build()

        runCatching { nm.notify(NOTIFICATION_ID, notification) }
    }
}
