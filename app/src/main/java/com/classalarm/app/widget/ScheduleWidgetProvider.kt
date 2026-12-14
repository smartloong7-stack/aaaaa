package com.classalarm.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.view.View
import android.widget.RemoteViews
import androidx.core.content.ContextCompat
import com.classalarm.app.MainActivity
import com.classalarm.app.R
import com.classalarm.app.ai.AiAssistantEngine
import com.classalarm.app.data.ScheduleRepository
import com.classalarm.app.data.dayOfWeekLabel
import com.classalarm.app.domain.ScheduleEngine
import com.classalarm.app.notification.DailyRefreshReceiver
import com.classalarm.app.quick.QuickVoiceActivity
import java.time.LocalDate

class ScheduleWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        for (widgetId in appWidgetIds) {
            updateWidget(context, appWidgetManager, widgetId)
        }
        DailyRefreshReceiver.scheduleNextMidnightRefresh(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_REFRESH) {
            refreshAll(context)
        }
    }

    companion object {
        const val ACTION_REFRESH = "com.classalarm.app.ACTION_REFRESH"

        fun refreshAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val component = ComponentName(context, ScheduleWidgetProvider::class.java)
            val ids = manager.getAppWidgetIds(component)
            if (ids.isEmpty()) return
            for (id in ids) {
                updateWidget(context, manager, id)
            }
        }

        private fun updateWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int
        ) {
            val data = ScheduleRepository.loadSnapshot(context)
            val today = LocalDate.now()
            val tomorrow = today.plusDays(1)
            val todaySummary = ScheduleEngine.getDaySummary(data, today)
            val tomorrowSummary = ScheduleEngine.getDaySummary(data, tomorrow)

            val allAlerts = ScheduleEngine.getAllEventAlerts(data, today)
            val activeAlerts = allAlerts.filter { it.isInReminderWindow }
            val upcomingFuture = allAlerts.filter { !it.event.isCompleted && it.daysRemaining >= 0L }

            val views = RemoteViews(context.packageName, R.layout.widget_schedule)

            val weekText = if (todaySummary.inSemester) {
                "第${todaySummary.weekNumber}周 · ${if (todaySummary.weekNumber % 2 == 1) "单周" else "双周"}"
            } else if (todaySummary.weekNumber <= 0) {
                "尚未开学"
            } else {
                "学期已结束"
            }
            views.setTextViewText(R.id.widget_week_badge, weekText)

            val todayDow = dayOfWeekLabel(today.dayOfWeek.value)
            val tomorrowDow = dayOfWeekLabel(tomorrow.dayOfWeek.value)
            views.setTextViewText(R.id.widget_today_label, "今天 · $todayDow")
            views.setTextViewText(R.id.widget_tomorrow_label, "明天 · $tomorrowDow")

            views.setTextViewText(R.id.widget_today_count, "${todaySummary.courses.size} 节课")
            views.setTextViewText(R.id.widget_tomorrow_count, "${tomorrowSummary.courses.size} 节课")

            val todayFirstText = if (todaySummary.firstCourse != null && todaySummary.firstClassStartTime != null) {
                "早课 ${ScheduleEngine.formatTime(todaySummary.firstClassStartTime)} ${todaySummary.firstCourse.name}"
            } else {
                "今天没课，好好休息"
            }

            val tomorrowFirstText = if (tomorrowSummary.firstCourse != null && tomorrowSummary.firstClassStartTime != null) {
                "早课 ${ScheduleEngine.formatTime(tomorrowSummary.firstClassStartTime)} ${tomorrowSummary.firstCourse.name}"
            } else {
                "明天没课，不用早起"
            }

            views.setTextViewText(R.id.widget_today_first, todayFirstText)
            views.setTextViewText(R.id.widget_tomorrow_first, tomorrowFirstText)

            // Event countdown banner: always show nearest upcoming event's remaining days!
            val targetList = if (activeAlerts.isNotEmpty()) activeAlerts else upcomingFuture
            val isUrgentWindow = activeAlerts.isNotEmpty()

            if (targetList.isNotEmpty()) {
                val first = targetList.first()
                val timePart = if (first.event.dueTime.isNotBlank()) " ${first.event.dueTime}" else ""
                val prefix = if (isUrgentWindow) "⏰" else "📅"
                val line1 = "$prefix [${first.event.type.label}] ${first.event.title} (${ScheduleEngine.formatShortDate(first.dueDate)}$timePart)"
                val daysBadge = when (first.daysRemaining) {
                    0L -> "就在今天"
                    1L -> "就是明天"
                    else -> "还有 ${first.daysRemaining} 天"
                }

                views.setViewVisibility(R.id.widget_event_banner, View.VISIBLE)
                views.setInt(
                    R.id.widget_event_banner,
                    "setBackgroundResource",
                    if (isUrgentWindow) R.drawable.widget_card_alert else R.drawable.widget_card_upcoming
                )
                views.setTextViewText(R.id.widget_event_primary, line1)
                views.setTextViewText(R.id.widget_event_days, daysBadge)
                views.setTextColor(
                    R.id.widget_event_days,
                    ContextCompat.getColor(
                        context,
                        if (isUrgentWindow) R.color.widget_accent_alert else R.color.widget_accent_today
                    )
                )

                if (targetList.size >= 2) {
                    val second = targetList[1]
                    val extra = if (targetList.size > 2) " 等共${targetList.size}项" else ""
                    val line2 = "下一项：${second.countdownTag()} · [${second.event.type.label}] ${second.event.title}$extra"
                    views.setViewVisibility(R.id.widget_event_secondary, View.VISIBLE)
                    views.setTextViewText(R.id.widget_event_secondary, line2)
                } else {
                    views.setViewVisibility(R.id.widget_event_secondary, View.GONE)
                }
            } else {
                views.setViewVisibility(R.id.widget_event_banner, View.GONE)
            }

            // Daily AI Inspirational Quote
            if (data.settings.dailyQuoteEnabled) {
                val todayStr = today.toString()
                val quote = if (data.settings.dailyQuoteDate == todayStr && data.settings.dailyQuoteText.isNotBlank()) {
                    data.settings.dailyQuoteText
                } else if (data.settings.dailyQuoteText.isNotBlank() && data.settings.aiConfig.apiKey.isNotBlank()) {
                    // Show last AI quote briefly while today's new quote refreshes in background, or fallback
                    AiAssistantEngine.fallbackQuoteForDate(today)
                } else {
                    AiAssistantEngine.fallbackQuoteForDate(today)
                }
                views.setViewVisibility(R.id.widget_daily_quote, View.VISIBLE)
                views.setTextViewText(R.id.widget_daily_quote, "✨ $quote")
            } else {
                views.setViewVisibility(R.id.widget_daily_quote, View.GONE)
            }

            val launchIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val pendingIntent = PendingIntent.getActivity(
                context,
                0,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_root, pendingIntent)

            // Quick Voice Floating Bubble button
            val voiceIntent = Intent(Intent.ACTION_VIEW, Uri.parse("classalarm://voice"), context, QuickVoiceActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            val voicePi = PendingIntent.getActivity(
                context,
                101,
                voiceIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_btn_voice, voicePi)

            // Quick Tomorrow Alarm button
            val alarmIntent = Intent(Intent.ACTION_VIEW, Uri.parse("classalarm://alarm/tomorrow"), context, QuickVoiceActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            val alarmPi = PendingIntent.getActivity(
                context,
                102,
                alarmIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_btn_alarm, alarmPi)

            appWidgetManager.updateAppWidget(appWidgetId, views)
        }
    }
}
