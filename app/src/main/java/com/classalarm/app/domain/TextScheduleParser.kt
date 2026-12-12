package com.classalarm.app.domain

import com.classalarm.app.data.Course
import com.classalarm.app.data.WeekType
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

data class ParseResult(
    val courses: List<Course>,
    val warnings: List<String> = emptyList()
)

object TextScheduleParser {

    private val json = Json { ignoreUnknownKeys = true }

    private val dayMap = mapOf(
        "周一" to 1, "星期一" to 1, "礼拜一" to 1, "mon" to 1, "monday" to 1,
        "周二" to 2, "星期二" to 2, "礼拜二" to 2, "tue" to 2, "tuesday" to 2,
        "周三" to 3, "星期三" to 3, "礼拜三" to 3, "wed" to 3, "wednesday" to 3,
        "周四" to 4, "星期四" to 4, "礼拜四" to 4, "thu" to 4, "thursday" to 4,
        "周五" to 5, "星期五" to 5, "礼拜五" to 5, "fri" to 5, "friday" to 5,
        "周六" to 6, "星期六" to 6, "礼拜六" to 6, "sat" to 6, "saturday" to 6,
        "周日" to 7, "周天" to 7, "星期日" to 7, "星期天" to 7, "sun" to 7, "sunday" to 7
    )

    private val dayRegex = Regex("""(星期[一二三四五六日天]|周[一二三四五六日天]|礼拜[一二三四五六日天]|Monday|Tuesday|Wednesday|Thursday|Friday|Saturday|Sunday|Mon|Tue|Wed|Thu|Fri|Sat|Sun)""", RegexOption.IGNORE_CASE)
    private val sectionRangeRegex = Regex("""第?\s*(\d{1,2})\s*[-~到至]\s*(\d{1,2})\s*节""")
    private val singleSectionRegex = Regex("""第\s*(\d{1,2})\s*节""")
    private val weekRangeRegex = Regex("""(\d{1,2})\s*[-~到至]\s*(\d{1,2})\s*周(\s*[（(]?\s*(单|双)\s*[)）]?)?""")
    private val singleWeekRegex = Regex("""第\s*(\d{1,2})\s*周""")

    fun parse(rawInput: String): ParseResult {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return ParseResult(emptyList(), listOf("输入为空"))

        // 1. Try JSON first if it looks like JSON
        if (trimmed.startsWith("[") || trimmed.startsWith("{") || trimmed.contains("```")) {
            val fromJson = tryParseJsonCourses(trimmed)
            if (fromJson.isNotEmpty()) {
                return ParseResult(fromJson)
            }
        }

        // 2. Line-by-line smart text parsing
        val courses = mutableListOf<Course>()
        val warnings = mutableListOf<String>()

        trimmed.lines().forEachIndexed { idx, rawLine ->
            val line = rawLine.trim()
            if (line.isEmpty() || line.startsWith("#") || line.startsWith("//")) return@forEachIndexed

            val dayMatch = dayRegex.find(line)
            if (dayMatch == null) {
                warnings.add("第 ${idx + 1} 行未识别到星期：$line")
                return@forEachIndexed
            }
            val dayOfWeek = dayMap[dayMatch.value.lowercase()] ?: dayMap[dayMatch.value] ?: 1

            var remaining = line.replaceFirst(dayMatch.value, " ")

            // Section
            var startSec = 1
            var endSec = 2
            val secRangeMatch = sectionRangeRegex.find(remaining)
            if (secRangeMatch != null) {
                startSec = secRangeMatch.groupValues[1].toIntOrNull()?.coerceIn(1, 16) ?: 1
                endSec = secRangeMatch.groupValues[2].toIntOrNull()?.coerceIn(startSec, 16) ?: startSec
                remaining = remaining.replaceFirst(secRangeMatch.value, " ")
            } else {
                val singleSecMatch = singleSectionRegex.find(remaining)
                if (singleSecMatch != null) {
                    startSec = singleSecMatch.groupValues[1].toIntOrNull()?.coerceIn(1, 16) ?: 1
                    endSec = startSec
                    remaining = remaining.replaceFirst(singleSecMatch.value, " ")
                } else {
                    warnings.add("第 ${idx + 1} 行未识别到节次（已默认 1-2 节）：$line")
                }
            }

            // Week range & odd/even
            var startWeek = 1
            var endWeek = 16
            var weekType = WeekType.ALL
            val weekRangeMatch = weekRangeRegex.find(remaining)
            if (weekRangeMatch != null) {
                startWeek = weekRangeMatch.groupValues[1].toIntOrNull()?.coerceIn(1, 30) ?: 1
                endWeek = weekRangeMatch.groupValues[2].toIntOrNull()?.coerceIn(startWeek, 30) ?: 16
                weekType = when (weekRangeMatch.groupValues[4]) {
                    "单" -> WeekType.ODD
                    "双" -> WeekType.EVEN
                    else -> WeekType.ALL
                }
                remaining = remaining.replaceFirst(weekRangeMatch.value, " ")
            } else {
                val singleWeekMatch = singleWeekRegex.find(remaining)
                if (singleWeekMatch != null) {
                    startWeek = singleWeekMatch.groupValues[1].toIntOrNull()?.coerceIn(1, 30) ?: 1
                    endWeek = startWeek
                    remaining = remaining.replaceFirst(singleWeekMatch.value, " ")
                }
            }

            // Standalone odd/even tags if left over
            if (remaining.contains("单周")) {
                weekType = WeekType.ODD
                remaining = remaining.replace("单周", " ")
            } else if (remaining.contains("双周")) {
                weekType = WeekType.EVEN
                remaining = remaining.replace("双周", " ")
            }

            val tokens = remaining
                .replace("，", " ")
                .replace(",", " ")
                .replace("|", " ")
                .replace("\t", " ")
                .split(Regex("\\s+"))
                .filter { it.isNotBlank() }

            val name = tokens.firstOrNull() ?: "未命名课程"
            val location = tokens.drop(1).joinToString(" ")

            courses.add(
                Course(
                    name = name,
                    dayOfWeek = dayOfWeek,
                    startSection = startSec,
                    endSection = endSec,
                    startWeek = startWeek,
                    endWeek = endWeek,
                    weekType = weekType,
                    location = location
                )
            )
        }

        return ParseResult(courses, warnings)
    }

    fun tryParseJsonCourses(raw: String): List<Course> {
        val cleaned = extractJsonBlock(raw) ?: return emptyList()
        return runCatching {
            val element = json.parseToJsonElement(cleaned)
            val array: JsonArray = when (element) {
                is JsonArray -> element
                is JsonObject -> element["courses"]?.jsonArray ?: return emptyList()
                else -> return emptyList()
            }
            array.mapNotNull { item ->
                val obj = runCatching { item.jsonObject }.getOrNull() ?: return@mapNotNull null
                val name = obj["name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                if (name.isEmpty()) return@mapNotNull null
                val day = obj["dayOfWeek"]?.jsonPrimitive?.intOrNull
                    ?: obj["day"]?.jsonPrimitive?.intOrNull
                    ?: return@mapNotNull null
                val startSec = (obj["startSection"]?.jsonPrimitive?.intOrNull ?: 1).coerceIn(1, 16)
                val endSec = (obj["endSection"]?.jsonPrimitive?.intOrNull ?: startSec).coerceIn(startSec, 16)
                val startWeek = (obj["startWeek"]?.jsonPrimitive?.intOrNull ?: 1).coerceIn(1, 30)
                val endWeek = (obj["endWeek"]?.jsonPrimitive?.intOrNull ?: 16).coerceIn(startWeek, 30)
                val rawWeekType = obj["weekType"]?.jsonPrimitive?.contentOrNull?.uppercase()?.trim() ?: "ALL"
                val weekType = when {
                    rawWeekType.contains("ODD") || rawWeekType.contains("单") -> WeekType.ODD
                    rawWeekType.contains("EVEN") || rawWeekType.contains("双") -> WeekType.EVEN
                    else -> WeekType.ALL
                }
                val location = obj["location"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                val teacher = obj["teacher"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                Course(
                    name = name,
                    dayOfWeek = day.coerceIn(1, 7),
                    startSection = startSec,
                    endSection = endSec,
                    startWeek = startWeek,
                    endWeek = endWeek,
                    weekType = weekType,
                    location = location,
                    teacher = teacher
                )
            }
        }.getOrDefault(emptyList())
    }

    fun extractJsonBlock(raw: String): String? {
        val fenceRegex = Regex("```(?:json)?\\s*([\\s\\S]*?)```", RegexOption.IGNORE_CASE)
        val fenced = fenceRegex.find(raw)?.groupValues?.getOrNull(1)?.trim()
        val candidate = fenced ?: raw.trim()

        val firstObj = candidate.indexOf('{')
        val firstArr = candidate.indexOf('[')
        val start = listOf(firstObj, firstArr).filter { it >= 0 }.minOrNull() ?: return null
        val isObj = candidate[start] == '{'
        val end = if (isObj) candidate.lastIndexOf('}') else candidate.lastIndexOf(']')
        if (end <= start) return null
        return candidate.substring(start, end + 1)
    }

    fun sampleScheduleText(): String = """
        周一 1-2节 高等数学 1-16周 教A201
        周一 5-6节 大学物理 1-16周 实验楼302
        周二 3-4节 大学英语 1-16周 外语楼105
        周三 1-2节 数据结构 1-16周(单) 信息楼402
        周三 5-6节 体育 1-16周 东操场
        周四 3-4节 线性代数 2-16周(双) 教B108
        周五 1-2节 计算机组成原理 1-16周 信息楼201
    """.trimIndent()
}
