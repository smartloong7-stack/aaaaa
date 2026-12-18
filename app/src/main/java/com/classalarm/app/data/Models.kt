package com.classalarm.app.data

import kotlinx.serialization.Serializable
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import java.util.UUID

@Serializable
enum class WeekType(val label: String) {
    ALL("每周"),
    ODD("单周"),
    EVEN("双周")
}

@Serializable
enum class EventType(val label: String) {
    HOMEWORK("作业"),
    EXAM("考试"),
    COMPETITION("比赛"),
    OTHER("日常")
}

@Serializable
data class Course(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val dayOfWeek: Int, // 1 = Monday .. 7 = Sunday
    val startSection: Int,
    val endSection: Int,
    val startWeek: Int = 1,
    val endWeek: Int = 16,
    val weekType: WeekType = WeekType.ALL,
    val location: String = "",
    val teacher: String = ""
)

@Serializable
data class ReminderEvent(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val type: EventType = EventType.HOMEWORK,
    val dueDate: String, // "YYYY-MM-DD"
    val dueTime: String = "", // optional "HH:mm"
    val remindDaysBefore: Int = 3, // show on desktop widget & lock screen when 0 <= daysLeft <= N
    val location: String = "", // exam room or submission platform
    val note: String = "",
    val isCompleted: Boolean = false
)

@Serializable
data class SectionTime(
    val section: Int,
    val startTime: String, // "HH:mm"
    val endTime: String    // "HH:mm"
)

@Serializable
data class AiConfig(
    val providerName: String = "DeepSeek 多模态（文字+识图）",
    val baseUrl: String = "https://api.deepseek.com/v1",
    val apiKey: String = "",
    val model: String = "deepseek-flash"
) {
    fun isPrimaryTextOnlyDeepSeek(): Boolean {
        val m = model.trim().lowercase()
        return m == "deepseek-chat" || m == "deepseek-reasoner" || m == "deepseek-v4-pro"
    }
}

@Serializable
data class AppSettings(
    val semesterStartDate: String = defaultSemesterMonday(),
    val totalWeeks: Int = 20,
    val leadMinutes: Int = 45,
    val autoAlarmEnabled: Boolean = true,
    val morningOnlyAlarm: Boolean = true,
    val lockScreenCardEnabled: Boolean = true,
    val silentAlarmMode: Boolean = false, // OriginOS 7 default false for reliable confirmation
    val sectionTimes: List<SectionTime> = defaultSectionTimes(),
    val aiConfig: AiConfig = AiConfig(),
    val writtenAlarmKeys: Set<String> = emptySet(),
    val scheduleBgImagePath: String = "",
    val scheduleBgPresetId: String = "default",
    val scheduleBgOverlayAlpha: Float = 0.35f,
    val scheduleBgRevision: Long = 0L,
    val quickVoiceAutoCommit: Boolean = true,
    val dailyQuoteEnabled: Boolean = true,
    val dailyQuoteText: String = "",
    val dailyQuoteDate: String = ""
)

@Serializable
data class AppData(
    val courses: List<Course> = emptyList(),
    val events: List<ReminderEvent> = emptyList(),
    val settings: AppSettings = AppSettings()
)

data class AiProviderPreset(
    val name: String,
    val baseUrl: String,
    val model: String,
    val supportsVision: Boolean,
    val hint: String
)

val AI_PROVIDER_PRESETS = listOf(
    AiProviderPreset(
        name = "DeepSeek 多模态（文字+识图）",
        baseUrl = "https://api.deepseek.com/v1",
        model = "deepseek-flash",
        supportsVision = true,
        hint = "推荐！同一个 DeepSeek API Key 同时支持课表/通知截图识别和自然语言指令"
    ),
    AiProviderPreset(
        name = "DeepSeek 纯文字（deepseek-chat）",
        baseUrl = "https://api.deepseek.com/v1",
        model = "deepseek-chat",
        supportsVision = false,
        hint = "DeepSeek 纯文字对话模型（仅文字指令；如需识图请切换为上面的 deepseek-flash）"
    ),
    AiProviderPreset(
        name = "智谱 GLM-4V-Flash（免费识图）",
        baseUrl = "https://open.bigmodel.cn/api/paas/v4",
        model = "glm-4v-flash",
        supportsVision = true,
        hint = "智谱开放平台免费视觉模型，支持文字指令和课表/通知截图"
    ),
    AiProviderPreset(
        name = "通义千问 Qwen-VL（文字+识图）",
        baseUrl = "https://dashscope.aliyuncs.com/compatible-mode/v1",
        model = "qwen-vl-max",
        supportsVision = true,
        hint = "阿里云百炼 OpenAI 兼容接口，中文表格与日程指令极准"
    ),
    AiProviderPreset(
        name = "硅基流动 Qwen2.5-VL（文字+识图）",
        baseUrl = "https://api.siliconflow.cn/v1",
        model = "Qwen/Qwen2.5-VL-72B-Instruct",
        supportsVision = true,
        hint = "SiliconFlow OpenAI 兼容接口"
    ),
    AiProviderPreset(
        name = "Gemini (OpenAI 兼容)",
        baseUrl = "https://generativelanguage.googleapis.com/v1beta/openai",
        model = "gemini-2.5-flash",
        supportsVision = true,
        hint = "Google AI Studio API Key，视觉和指令都很强"
    ),
    AiProviderPreset(
        name = "自定义 OpenAI 兼容接口",
        baseUrl = "https://api.openai.com/v1",
        model = "gpt-4o-mini",
        supportsVision = true,
        hint = "支持任意 OpenAI Chat Completions 视觉/对话模型"
    )
)

fun defaultSemesterMonday(): String {
    val today = LocalDate.now()
    val monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    return monday.toString()
}

fun defaultSectionTimes(): List<SectionTime> = listOf(
    SectionTime(1, "08:30", "09:15"),
    SectionTime(2, "09:25", "10:10"),
    SectionTime(3, "10:30", "11:15"),
    SectionTime(4, "11:25", "12:10"),
    SectionTime(5, "12:20", "13:05"),
    SectionTime(6, "13:05", "13:50"),
    SectionTime(7, "14:00", "14:45"),
    SectionTime(8, "14:55", "15:40"),
    SectionTime(9, "16:00", "16:45"),
    SectionTime(10, "16:55", "17:40"),
    SectionTime(11, "19:00", "19:45"),
    SectionTime(12, "19:55", "20:40"),
    SectionTime(13, "20:40", "21:25")
)

fun dayOfWeekLabel(dayOfWeek: Int): String = when (dayOfWeek) {
    1 -> "周一"
    2 -> "周二"
    3 -> "周三"
    4 -> "周四"
    5 -> "周五"
    6 -> "周六"
    7 -> "周日"
    else -> "周$dayOfWeek"
}
