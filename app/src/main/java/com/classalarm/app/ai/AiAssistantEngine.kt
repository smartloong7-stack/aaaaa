package com.classalarm.app.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.net.Uri
import android.util.Base64
import com.classalarm.app.data.AiConfig
import com.classalarm.app.data.AppData
import com.classalarm.app.data.Course
import com.classalarm.app.data.EventType
import com.classalarm.app.data.ImageDecodeHelper
import com.classalarm.app.data.ReminderEvent
import com.classalarm.app.data.WeekType
import com.classalarm.app.data.dayOfWeekLabel
import com.classalarm.app.domain.ScheduleEngine
import com.classalarm.app.domain.TextScheduleParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.ByteArrayOutputStream
import java.time.LocalDate
import java.util.concurrent.TimeUnit

data class AiActionPlan(
    val reply: String,
    val replaceAllCourses: Boolean = false,
    val coursesToAdd: List<Course> = emptyList(),
    val courseNamesToRemove: List<String> = emptyList(),
    val eventsToAdd: List<ReminderEvent> = emptyList(),
    val eventTitlesToRemove: List<String> = emptyList(),
    val rawResponse: String = ""
) {
    fun hasAnyActions(): Boolean =
        coursesToAdd.isNotEmpty() ||
            courseNamesToRemove.isNotEmpty() ||
            eventsToAdd.isNotEmpty() ||
            eventTitlesToRemove.isNotEmpty()
}

data class EffectiveModelEndpoint(
    val baseUrl: String,
    val apiKey: String,
    val model: String,
    val useDeepSeekJsonMode: Boolean
)

object AiAssistantEngine {

    private val client = OkHttpClient.Builder()
        .connectTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(45, TimeUnit.SECONDS)
        .readTimeout(100, TimeUnit.SECONDS)
        .build()

    private val json = Json { ignoreUnknownKeys = true }

    fun resolveEndpoint(config: AiConfig, hasImage: Boolean): EffectiveModelEndpoint {
        if (hasImage && config.isPrimaryTextOnlyDeepSeek()) {
            error(
                "当前选中的模型（${config.model}）是纯文字模型，暂不支持直接看图。\n" +
                    "请点上方预设直接切换为「DeepSeek 多模态（deepseek-flash）」——使用同一个 DeepSeek API Key 即可直接识图！"
            )
        }

        require(config.apiKey.isNotBlank()) { "请先配置 AI API Key（在上方点「接入 DeepSeek / AI」或去「设置」页填入）" }
        require(config.baseUrl.isNotBlank()) { "请填写 AI 接口 Base URL" }
        require(config.model.isNotBlank()) { "请填写模型名称（如 deepseek-flash）" }

        val isDeepSeekChat = !hasImage && config.model.trim().equals("deepseek-chat", ignoreCase = true)
        return EffectiveModelEndpoint(
            baseUrl = config.baseUrl.trim(),
            apiKey = config.apiKey.trim(),
            model = config.model.trim(),
            useDeepSeekJsonMode = isDeepSeekChat
        )
    }

    suspend fun testConnection(config: AiConfig): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val target = resolveEndpoint(config, hasImage = false)
            val payload = buildJsonObject {
                put("model", JsonPrimitive(target.model))
                put("max_tokens", JsonPrimitive(256))
                put("messages", buildJsonArray {
                    add(buildJsonObject {
                        put("role", JsonPrimitive("user"))
                        put("content", JsonPrimitive("请只回复 OK"))
                    })
                })
            }.toString()

            val request = Request.Builder()
                .url(buildEndpoint(target.baseUrl))
                .addHeader("Authorization", "Bearer ${target.apiKey}")
                .addHeader("Content-Type", "application/json")
                .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()

            client.newCall(request).execute().use { response ->
                val bodyStr = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    error(formatHttpError(response.code, bodyStr))
                }
                val reply = extractAssistantContent(bodyStr).trim()
                "连接成功！模型 ${target.model} 响应正常（返回：${reply.take(30)}）"
            }
        }
    }

    private val FALLBACK_QUOTES = listOf(
        "苏轼：博观而约取，厚积而薄发。",
        "荀子：不积跬步，无以至千里。",
        "华罗庚：勤能补拙是良训，一分辛苦一分才。",
        "钱学森：不要失去信心，只要坚持不懈，就终会有成果的。",
        "鲁迅：哪里有天才，我是把别人喝咖啡的工夫都用在工作上的。",
        "诸葛亮：非淡泊无以明志，非宁静无以致远。",
        "居里夫人：生活中没有什么可怕的东西，只有需要理解的东西。",
        "爱因斯坦：想象力比知识更重要。",
        "朱熹：少年易老学难成，一寸光阴不可轻。",
        "曾国藩：既往不恋，当下不杂，未来不迎。",
        "亚里士多德：优秀不是一种行为，而是一种习惯。",
        "塞内加：并非因为事情困难我们才不敢做，而是因为我们不敢做，事情才困难。",
        "达芬奇：勤劳一日，可得一夜安眠；勤劳一生，可得幸福长眠。",
        "尼采：每一个不曾起舞的日子，都是对生命的辜负。",
        "陶渊明：盛年不重来，一日难再晨。及时当勉励，岁月不待人。"
    )

    fun fallbackQuoteForDate(date: LocalDate): String {
        val idx = (date.dayOfYear % FALLBACK_QUOTES.size).coerceIn(0, FALLBACK_QUOTES.lastIndex)
        return FALLBACK_QUOTES[idx]
    }

    fun cleanQuoteText(raw: String): String {
        val singleLine = raw
            .replace("\r", "\n")
            .lines()
            .map { it.trim() }
            .firstOrNull { it.isNotBlank() }
            .orEmpty()
        val stripped = singleLine
            .replace(Regex("^[-*•\\d.、\\s]+"), "")
            .removePrefix("“").removeSuffix("”")
            .removePrefix("「").removeSuffix("」")
            .removePrefix("\"").removeSuffix("\"")
            .removePrefix("『").removeSuffix("』")
            .trim()
        // Normalize first ASCII colon between author and quote to Chinese colon "："
        val normalized = stripped.replaceFirst(Regex("^([^：:]{1,16}):\\s*"), "$1：")
            .replace("：“", "：").replace("：「", "：").replace("：\"", "：")
            .removeSuffix("”").removeSuffix("」").removeSuffix("\"")
            .trim()
        return normalized.take(64)
    }

    suspend fun generateDailyQuote(
        data: AppData,
        today: LocalDate = LocalDate.now()
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val target = resolveEndpoint(data.settings.aiConfig, hasImage = false)
            val todaySummary = ScheduleEngine.getDaySummary(data, today)
            val nextEvent = ScheduleEngine.getAllEventAlerts(data, today)
                .firstOrNull { !it.event.isCompleted && it.daysRemaining >= 0L }

            val contextDesc = buildString {
                append("今天是 $today（${dayOfWeekLabel(today.dayOfWeek.value)}），共有 ${todaySummary.courses.size} 节课")
                todaySummary.firstCourse?.let { append("，第一节是「${it.name}」") }
                if (nextEvent != null) {
                    append("；最近的${nextEvent.event.type.label}是「${nextEvent.event.title}」（${nextEvent.countdownTag()}）")
                }
                if (data.settings.dailyQuoteText.isNotBlank()) {
                    append("。上一句已展示过「${data.settings.dailyQuoteText}」，本次请换一位不同的名人，不要重复。")
                }
            }

            val payload = buildJsonObject {
                put("model", JsonPrimitive(target.model))
                put("temperature", JsonPrimitive(0.9))
                put("max_tokens", JsonPrimitive(512))
                put("messages", buildJsonArray {
                    add(buildJsonObject {
                        put(
                            "role",
                            JsonPrimitive("system")
                        )
                        put(
                            "content",
                            JsonPrimitive(
                                "你是一位博学的文献检索助手。请从真实存在的古今中外科学家、文学家、思想家、哲学家的经典名人名言中检索并挑选一句励志、求学或自律名言。" +
                                    "严格要求：\n" +
                                    "1. 必须是真实经典名人名言，严禁自行编造或张冠李戴！\n" +
                                    "2. 必须严格按照「作者：名言内容」的格式输出（例如：苏轼：博观而约取，厚积而薄发。）。\n" +
                                    "3. 总字数控制在 15~38 字以内，适合手机桌面小组件展示。\n" +
                                    "4. 只输出这一行结果，不要加引号、序号、出处说明或任何多余文字。"
                            )
                        )
                    })
                    add(buildJsonObject {
                        put("role", JsonPrimitive("user"))
                        put("content", JsonPrimitive("${contextDesc}\n请挑选一句贴合今天学习节奏的真实名人名言，按「作者：名言」格式输出。"))
                    })
                })
            }.toString()

            val request = Request.Builder()
                .url(buildEndpoint(target.baseUrl))
                .addHeader("Authorization", "Bearer ${target.apiKey}")
                .addHeader("Content-Type", "application/json")
                .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()

            client.newCall(request).execute().use { response ->
                val bodyStr = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    error(formatHttpError(response.code, bodyStr))
                }
                val content = extractAssistantContent(bodyStr)
                val cleaned = cleanQuoteText(content)
                if (cleaned.isBlank()) error("AI 返回了空内容")
                cleaned
            }
        }
    }

    private fun buildSystemPrompt(currentData: AppData, today: LocalDate): String {
        val semesterStart = ScheduleEngine.parseLocalDate(currentData.settings.semesterStartDate, today)
        val currentWeek = ScheduleEngine.getWeekNumber(today, semesterStart)
        val todayDow = dayOfWeekLabel(today.dayOfWeek.value)

        val existingCoursesSummary = if (currentData.courses.isEmpty()) {
            "（当前暂无课程）"
        } else {
            currentData.courses.take(30).joinToString("\n") { c ->
                "- ${c.name} | ${dayOfWeekLabel(c.dayOfWeek)} 第${c.startSection}-${c.endSection}节 | ${c.startWeek}-${c.endWeek}周(${c.weekType.label}) | ${c.location}"
            }
        }

        val existingEventsSummary = if (currentData.events.isEmpty()) {
            "（当前暂无日程）"
        } else {
            currentData.events.filterNot { it.isCompleted }.take(20).joinToString("\n") { e ->
                "- [${e.type.label}] ${e.title} | 截止 ${e.dueDate} ${e.dueTime} | 提前${e.remindDaysBefore}天提醒 | ${e.location}"
            }
        }

        return """
            你是运行在 Android 手机「课表闹钟」App 里的智能校园助手，负责根据用户的自然语言指令或图片（课表截图、考试安排图、作业群聊截图）精准管理课程和考试/作业日程。
            
            【当前真实时间上下文】
            - 今天日期：$today（$todayDow）
            - 学期开学第1周周一：${currentData.settings.semesterStartDate}（当前为第 $currentWeek 周）
            
            【用户现有课程】
            $existingCoursesSummary
            
            【用户现有未完成日程】
            $existingEventsSummary
            
            【输出格式要求：必须只输出一个严格合法的 JSON 对象，不要输出任何额外说明或思考过程】
            {
              "reply": "用简短友好的中文总结你为用户准备好的操作或回答用户问题",
              "replaceAllCourses": false,
              "coursesToAdd": [
                {
                  "name": "课程名称",
                  "dayOfWeek": 1,
                  "startSection": 1,
                  "endSection": 2,
                  "startWeek": 1,
                  "endWeek": 16,
                  "weekType": "ALL",
                  "location": "教室",
                  "teacher": "教师"
                }
              ],
              "courseNamesToRemove": [],
              "eventsToAdd": [
                {
                  "title": "考试或作业名称",
                  "type": "EXAM",
                  "dueDate": "2026-12-20",
                  "dueTime": "09:00",
                  "remindDaysBefore": 7,
                  "location": "考场或提交平台",
                  "note": "备注"
                }
              ],
              "eventTitlesToRemove": []
            }
            
            【字段规则】
            1. 如果用户上传的是完整课表截图或粘贴整份课表文本并要求导入课表，请把 "replaceAllCourses" 设为 true（若用户说“追加/新增”则设为 false），提取全部课程放入 coursesToAdd。
            2. 课程字段：dayOfWeek 为 1..7（1=周一..7=周日）；startSection/endSection 为节次整数（支持 1..16 节）；startWeek/endWeek 默认 1..16；weekType 仅允许 "ALL"、"ODD"（单周）、"EVEN"（双周）。
            3. 复杂高校教务课表与精准星期列对齐（极其重要！）：
               - 发给你的图片最顶部已自动附加了一条 0~100 的水平 X 坐标刻度尺，图中叠加了极浅的竖向参考线。
               - 判定每门课属于星期几（dayOfWeek）时，**必须按 X 坐标对齐**：先读出表头「周一、周二、周三、周四、周五、周六、周日」各自对应的 X 坐标中心值，再读出每个课程色块中心对应的 X 坐标，取与色块中心 X 最接近的表头列作为 dayOfWeek！
               - **严禁把最靠右的彩色课程块直接猜成周日(7)**：务必检查它紧挨在周五右侧还是隔着空白列、以及它的右侧是否还有一整列空白的「周日」！例如紧贴周五(5)右侧且正上方对准「周六」表头的一定是周六(6)，而不是周日(7)。
               - 若截屏被裁掉了顶部“周一~周日”表头，再按表格从左到右的列依次推断为周一(1)~周日(7)，并在 reply 中提醒用户核对星期列；
               - 若单门课包含不连续多段周次（如 "(2~4,6~9周)" 或 "(3~9周)" 与 "(10~15周)"），请拆分为多条独立的课程记录；
               - 若单格内有大量冗余教师名单（如实验/实训课列了十几个老师），teacher 字段留空 "" 或只保留第1位即可，避免占用输出长度导致 JSON 截断！
            4. 日程字段：type 仅允许 "HOMEWORK"（作业/报告/实验提交）、"EXAM"（考试/测验）、"COMPETITION"（比赛/竞赛/答辩/挑战赛）、"OTHER"（日常事项）；dueDate 必须根据今天日期 $today 精确换算为 "YYYY-MM-DD" 格式；dueTime 为 "HH:mm"（未指定时间可为空字符串 ""）；remindDaysBefore 为提前提醒天数整数（未指定时考试默认 7，作业默认 3，比赛默认 14，日常默认 2）。
            5. 如果用户要求修改某门已有课程，请把旧课程名放入 courseNamesToRemove，并把修改后的完整课程放入 coursesToAdd。
            6. 如果用户只是闲聊或查询（例如问“我明天有什么课”），把所有操作数组留空，在 "reply" 里直接回答即可。
        """.trimIndent()
    }

    suspend fun execute(
        context: Context,
        instruction: String,
        imageUri: Uri?,
        currentData: AppData,
        config: AiConfig
    ): Result<AiActionPlan> = withContext(Dispatchers.IO) {
        runCatching {
            require(instruction.isNotBlank() || imageUri != null) { "请输入指令或选择一张图片" }
            val target = resolveEndpoint(config, hasImage = imageUri != null)

            val today = LocalDate.now()
            val systemPrompt = buildSystemPrompt(currentData, today)
            val userText = instruction.trim().ifBlank {
                "请识别这张图片：如果是课程表请提取所有课程（replaceAllCourses 设为 true）；如果是考试安排或作业通知请提取所有考试/作业日程。"
            }

            val userMessageContent = if (imageUri != null) {
                val base64Image = encodeUriToJpegBase64(context, imageUri)
                buildJsonArray {
                    add(buildJsonObject {
                        put("type", JsonPrimitive("text"))
                        put("text", JsonPrimitive(userText))
                    })
                    add(buildJsonObject {
                        put("type", JsonPrimitive("image_url"))
                        put("image_url", buildJsonObject {
                            put("url", JsonPrimitive("data:image/jpeg;base64,$base64Image"))
                            put("detail", JsonPrimitive("high"))
                        })
                    })
                }
            } else {
                JsonPrimitive(userText)
            }

            val payload = buildJsonObject {
                put("model", JsonPrimitive(target.model))
                put("temperature", JsonPrimitive(0.1))
                put("max_tokens", JsonPrimitive(8192))
                if (target.useDeepSeekJsonMode) {
                    put("response_format", buildJsonObject {
                        put("type", JsonPrimitive("json_object"))
                    })
                }
                put("messages", buildJsonArray {
                    add(buildJsonObject {
                        put("role", JsonPrimitive("system"))
                        put("content", JsonPrimitive(systemPrompt))
                    })
                    add(buildJsonObject {
                        put("role", JsonPrimitive("user"))
                        put("content", userMessageContent)
                    })
                })
            }.toString()

            val endpoint = buildEndpoint(target.baseUrl)
            val request = Request.Builder()
                .url(endpoint)
                .addHeader("Authorization", "Bearer ${target.apiKey}")
                .addHeader("Content-Type", "application/json")
                .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()

            client.newCall(request).execute().use { response ->
                val bodyStr = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    error(formatHttpError(response.code, bodyStr))
                }
                val assistantText = extractAssistantContent(bodyStr)
                parseAiActionPlan(assistantText, today)
            }
        }
    }

    private fun formatHttpError(code: Int, bodyStr: String): String {
        val hint = when (code) {
            401 -> "API Key 无效或未填对，请检查是否有多余空格"
            402 -> "账号余额不足，请前往平台控制台检查余额"
            404 -> "接口地址（Base URL）或模型名称不正确"
            429 -> "请求过于频繁或额度触发限流，请稍后再试"
            else -> "请求失败"
        }
        return "$hint (HTTP $code): ${bodyStr.take(240)}"
    }

    fun parseAiActionPlan(rawContent: String, fallbackDate: LocalDate = LocalDate.now()): AiActionPlan {
        val cleaned = TextScheduleParser.extractJsonBlock(rawContent)
        val element = cleaned?.let { runCatching { json.parseToJsonElement(it) }.getOrNull() }

        // If full JSON failed (e.g. truncated by model token limit on dense timetables), salvage complete course/event objects!
        if (element == null) {
            val salvagedCourses = salvageTruncatedCourses(rawContent)
            if (salvagedCourses.isNotEmpty()) {
                return AiActionPlan(
                    reply = "模型输出较长被部分截断，已自动抢救解析出 ${salvagedCourses.size} 门课程，请核对后保存（建议分半张课表截图识别更完整）。",
                    replaceAllCourses = false,
                    coursesToAdd = salvagedCourses,
                    rawResponse = rawContent
                )
            }
            return AiActionPlan(reply = rawContent.trim(), rawResponse = rawContent)
        }

        if (element is JsonArray) {
            val courses = parseCourseList(element)
            return AiActionPlan(
                reply = "已识别出 ${courses.size} 门课程，请核对后确认执行。",
                replaceAllCourses = true,
                coursesToAdd = courses,
                rawResponse = rawContent
            )
        }

        val obj = element as? JsonObject
            ?: return AiActionPlan(reply = rawContent.trim(), rawResponse = rawContent)

        val reply = obj["reply"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        val replaceAll = obj["replaceAllCourses"]?.jsonPrimitive?.booleanOrNull ?: false

        val coursesArray = obj["coursesToAdd"] as? JsonArray ?: obj["courses"] as? JsonArray
        val coursesToAdd = coursesArray?.let { parseCourseList(it) } ?: emptyList()

        val removeCourses = (obj["courseNamesToRemove"] as? JsonArray)
            ?.mapNotNull { runCatching { it.jsonPrimitive.contentOrNull?.trim() }.getOrNull() }
            ?.filter { it.isNotEmpty() }
            ?: emptyList()

        val eventsArray = obj["eventsToAdd"] as? JsonArray ?: obj["events"] as? JsonArray
        val eventsToAdd = eventsArray?.let { parseEventList(it, fallbackDate) } ?: emptyList()

        val removeEvents = (obj["eventTitlesToRemove"] as? JsonArray)
            ?.mapNotNull { runCatching { it.jsonPrimitive.contentOrNull?.trim() }.getOrNull() }
            ?.filter { it.isNotEmpty() }
            ?: emptyList()

        val finalReply = reply.ifBlank {
            buildString {
                val parts = mutableListOf<String>()
                if (coursesToAdd.isNotEmpty()) parts.add("新增 ${coursesToAdd.size} 门课程")
                if (removeCourses.isNotEmpty()) parts.add("移除 ${removeCourses.size} 门旧课程")
                if (eventsToAdd.isNotEmpty()) parts.add("新增 ${eventsToAdd.size} 条日程提醒")
                if (removeEvents.isNotEmpty()) parts.add("删除 ${removeEvents.size} 条日程")
                if (parts.isEmpty()) append("已收到你的指令。")
                else append("已为你准备好：${parts.joinToString("、")}，请核对后点击确认。")
            }
        }

        return AiActionPlan(
            reply = finalReply,
            replaceAllCourses = replaceAll,
            coursesToAdd = coursesToAdd,
            courseNamesToRemove = removeCourses,
            eventsToAdd = eventsToAdd,
            eventTitlesToRemove = removeEvents,
            rawResponse = rawContent
        )
    }

    private fun salvageTruncatedCourses(raw: String): List<Course> {
        val objRegex = Regex("""\{[^{}]*"name"\s*:\s*"[^"]+"[^{}]*\}""")
        val matchedObjects = objRegex.findAll(raw).mapNotNull { m ->
            runCatching { json.parseToJsonElement(m.value).jsonObject }.getOrNull()
        }.toList()
        if (matchedObjects.isEmpty()) return emptyList()
        return parseCourseList(JsonArray(matchedObjects))
    }

    private fun parseCourseList(array: JsonArray): List<Course> {
        return array.mapNotNull { item ->
            val obj = runCatching { item.jsonObject }.getOrNull() ?: return@mapNotNull null
            val name = obj["name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            if (name.isEmpty()) return@mapNotNull null
            val day = (obj["dayOfWeek"]?.jsonPrimitive?.intOrNull
                ?: obj["day"]?.jsonPrimitive?.intOrNull
                ?: return@mapNotNull null).coerceIn(1, 7)
            val startSec = (obj["startSection"]?.jsonPrimitive?.intOrNull ?: 1).coerceIn(1, 16)
            val endSec = (obj["endSection"]?.jsonPrimitive?.intOrNull ?: startSec).coerceIn(startSec, 16)
            val startWeek = (obj["startWeek"]?.jsonPrimitive?.intOrNull ?: 1).coerceIn(1, 30)
            val endWeek = (obj["endWeek"]?.jsonPrimitive?.intOrNull ?: 16).coerceIn(startWeek, 30)
            val rawWt = obj["weekType"]?.jsonPrimitive?.contentOrNull?.uppercase()?.trim() ?: "ALL"
            val wt = when {
                rawWt.contains("ODD") || rawWt.contains("单") -> WeekType.ODD
                rawWt.contains("EVEN") || rawWt.contains("双") -> WeekType.EVEN
                else -> WeekType.ALL
            }
            Course(
                name = name,
                dayOfWeek = day,
                startSection = startSec,
                endSection = endSec,
                startWeek = startWeek,
                endWeek = endWeek,
                weekType = wt,
                location = obj["location"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty(),
                teacher = obj["teacher"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            )
        }
    }

    private fun parseEventList(array: JsonArray, fallbackDate: LocalDate): List<ReminderEvent> {
        return array.mapNotNull { item ->
            val obj = runCatching { item.jsonObject }.getOrNull() ?: return@mapNotNull null
            val title = obj["title"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            if (title.isEmpty()) return@mapNotNull null
            val rawType = obj["type"]?.jsonPrimitive?.contentOrNull?.uppercase()?.trim() ?: "HOMEWORK"
            val type = when {
                rawType.contains("EXAM") || rawType.contains("考") -> EventType.EXAM
                rawType.contains("COMPETITION") || rawType.contains("比") || rawType.contains("赛") || rawType.contains("竞") -> EventType.COMPETITION
                rawType.contains("HOMEWORK") || rawType.contains("作") || rawType.contains("交") || rawType.contains("实验") -> EventType.HOMEWORK
                else -> EventType.OTHER
            }
            val rawDate = obj["dueDate"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            val validDate = ScheduleEngine.parseLocalDateOrNull(rawDate) ?: fallbackDate.plusDays(1)
            val rawTime = obj["dueTime"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            val validTime = ScheduleEngine.parseLocalTime(rawTime)?.let { ScheduleEngine.formatTime(it) }.orEmpty()
            val defaultDays = when (type) {
                EventType.EXAM -> 7
                EventType.HOMEWORK -> 3
                EventType.COMPETITION -> 14
                EventType.OTHER -> 2
            }
            val remindDays = (obj["remindDaysBefore"]?.jsonPrimitive?.intOrNull ?: defaultDays).coerceIn(0, 60)

            ReminderEvent(
                title = title,
                type = type,
                dueDate = validDate.toString(),
                dueTime = validTime,
                remindDaysBefore = remindDays,
                location = obj["location"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty(),
                note = obj["note"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            )
        }
    }

    private fun buildEndpoint(baseUrl: String): String {
        val clean = baseUrl.trim().trimEnd('/')
        return if (clean.endsWith("/chat/completions")) clean else "$clean/chat/completions"
    }

    private fun extractAssistantContent(responseBody: String): String {
        val root = json.parseToJsonElement(responseBody).jsonObject
        val choices = root["choices"]?.jsonArray ?: error("返回数据缺少 choices 字段")
        val first = choices.firstOrNull()?.jsonObject ?: error("choices 为空")
        val message = first["message"]?.jsonObject ?: error("缺少 message 字段")
        val contentElement = message["content"] ?: error("缺少 content 字段")
        return when (contentElement) {
            is JsonPrimitive -> contentElement.contentOrNull.orEmpty()
            is JsonArray -> contentElement.mapNotNull { part ->
                runCatching { part.jsonObject["text"]?.jsonPrimitive?.contentOrNull }.getOrNull()
            }.joinToString("\n")
            else -> contentElement.toString()
        }
    }

    private suspend fun encodeUriToJpegBase64(context: Context, uri: Uri): String {
        val scaledBitmap = ImageDecodeHelper.decodeScaledBitmap(context, uri, maxDim = 2200).getOrThrow()
        val annotated = addAlignmentRulerOverlay(scaledBitmap)
        val out = ByteArrayOutputStream()
        annotated.compress(Bitmap.CompressFormat.JPEG, 92, out)
        if (annotated !== scaledBitmap) scaledBitmap.recycle()
        annotated.recycle()
        return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }

    /**
     * Adds a clean 0..100 horizontal X-coordinate ruler strip above the image
     * and ultra-faint vertical guide lines every 10% so vision models accurately
     * align borderless timetable columns (preventing Saturday vs Sunday mix-ups).
     */
    private fun addAlignmentRulerOverlay(src: Bitmap): Bitmap {
        val w = src.width
        val h = src.height
        val rulerH = (minOf(w, h) * 0.048f).toInt().coerceIn(30, 56)
        val result = Bitmap.createBitmap(w, h + rulerH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(result)

        // White strip at top for X ruler
        val bgPaint = Paint().apply { color = Color.WHITE }
        canvas.drawRect(0f, 0f, w.toFloat(), rulerH.toFloat(), bgPaint)
        canvas.drawBitmap(src, 0f, rulerH.toFloat(), null)

        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(42, 30, 99, 233)
            strokeWidth = (w / 550f).coerceIn(1.2f, 2.6f)
        }
        val tickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(20, 65, 175)
            strokeWidth = (w / 450f).coerceIn(1.5f, 3f)
        }
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(20, 65, 175)
            textSize = (rulerH * 0.54f).coerceIn(14f, 30f)
            textAlign = Paint.Align.CENTER
            isFakeBoldText = true
        }

        // Baseline separating ruler from original image
        canvas.drawLine(0f, rulerH.toFloat(), w.toFloat(), rulerH.toFloat(), tickPaint)

        for (pct in 10..90 step 10) {
            val x = w * pct / 100f
            canvas.drawLine(x, rulerH.toFloat(), x, (h + rulerH).toFloat(), linePaint)
            canvas.drawLine(x, rulerH * 0.72f, x, rulerH.toFloat(), tickPaint)
            canvas.drawText(pct.toString(), x, rulerH * 0.64f, textPaint)
        }

        return result
    }
}
