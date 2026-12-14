package com.classalarm.app.ai

import com.classalarm.app.ClassAlarmApp
import kotlinx.coroutines.withTimeoutOrNull
import java.time.LocalDate

object DailyQuoteManager {

    /**
     * Ensures today's AI inspirational quote has been generated (at most once per day unless forceRegenerate=true).
     * Automatically updates ScheduleRepository -> refreshes Desktop Widget immediately.
     */
    suspend fun ensureTodayQuote(
        app: ClassAlarmApp,
        forceRegenerate: Boolean = false
    ): Result<String> {
        val data = app.repository.data.value
        val settings = data.settings
        val today = LocalDate.now()
        val todayStr = today.toString()

        if (!settings.dailyQuoteEnabled && !forceRegenerate) {
            return Result.success("")
        }
        if (!forceRegenerate && settings.dailyQuoteDate == todayStr && settings.dailyQuoteText.isNotBlank()) {
            return Result.success(settings.dailyQuoteText)
        }
        if (settings.aiConfig.apiKey.isBlank()) {
            val fallback = AiAssistantEngine.fallbackQuoteForDate(today)
            return if (forceRegenerate) {
                Result.failure(IllegalStateException("尚未配置 AI API Key，当前使用内置励志短句：$fallback"))
            } else {
                Result.success(fallback)
            }
        }

        val generated = withTimeoutOrNull(35_000L) {
            AiAssistantEngine.generateDailyQuote(data, today)
        } ?: Result.failure(IllegalStateException("AI 生成每日名言超时，稍后会自动重试"))

        generated.onSuccess { quote ->
            app.repository.updateSettings {
                it.copy(
                    dailyQuoteText = quote,
                    dailyQuoteDate = todayStr
                )
            }
        }
        return generated
    }
}
