package com.classalarm.app

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.classalarm.app.ai.AiActionPlan
import com.classalarm.app.ai.AiAssistantEngine
import com.classalarm.app.ai.DailyQuoteManager
import com.classalarm.app.data.AiConfig
import com.classalarm.app.data.AppData
import com.classalarm.app.data.BackgroundImageStore
import com.classalarm.app.data.Course
import com.classalarm.app.data.ReminderEvent
import com.classalarm.app.data.ScheduleRepository
import com.classalarm.app.data.SectionTime
import com.classalarm.app.data.defaultSectionTimes
import com.classalarm.app.domain.ScheduleEngine
import com.classalarm.app.domain.TextScheduleParser
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class AiChatItem(
    val isUser: Boolean,
    val text: String,
    val hasImage: Boolean = false
)

data class AssistantUiState(
    val isBusy: Boolean = false,
    val isTestingConnection: Boolean = false,
    val isRefreshingQuote: Boolean = false,
    val history: List<AiChatItem> = emptyList(),
    val pendingPlan: AiActionPlan? = null,
    val errorMessage: String? = null,
    val statusMessage: String? = null
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val repository: ScheduleRepository =
        (application as ClassAlarmApp).repository

    val appData: StateFlow<AppData> = repository.data

    private val _assistantState = MutableStateFlow(AssistantUiState())
    val assistantState: StateFlow<AssistantUiState> = _assistantState.asStateFlow()

    // Course CRUD
    fun upsertCourse(course: Course) = repository.upsertCourse(course)
    fun deleteCourse(courseId: String) = repository.deleteCourse(courseId)

    // Reminder Event CRUD
    fun upsertEvent(event: ReminderEvent) = repository.upsertEvent(event)
    fun toggleEventCompleted(eventId: String) = repository.toggleEventCompleted(eventId)
    fun deleteEvent(eventId: String) = repository.deleteEvent(eventId)

    // Alarm & Settings
    fun markAlarmWritten(key: String) = repository.markAlarmWritten(key)
    fun clearWrittenMarks() = repository.clearWrittenMarks()

    fun updateLeadMinutes(minutes: Int) {
        repository.updateSettings { it.copy(leadMinutes = minutes.coerceIn(0, 180)) }
    }

    fun updateAutoAlarmEnabled(enabled: Boolean) {
        repository.updateSettings { it.copy(autoAlarmEnabled = enabled) }
    }

    fun updateMorningOnlyAlarm(enabled: Boolean) {
        repository.updateSettings { it.copy(morningOnlyAlarm = enabled) }
    }

    fun updateSemesterStart(isoDate: String) {
        repository.updateSettings { it.copy(semesterStartDate = isoDate) }
    }

    fun updateTotalWeeks(weeks: Int) {
        repository.updateSettings { it.copy(totalWeeks = weeks.coerceIn(1, 30)) }
    }

    fun updateLockScreenCardEnabled(enabled: Boolean) {
        repository.updateSettings { it.copy(lockScreenCardEnabled = enabled) }
    }

    fun updateSilentAlarmMode(enabled: Boolean) {
        repository.updateSettings { it.copy(silentAlarmMode = enabled) }
    }

    fun updateQuickVoiceAutoCommit(enabled: Boolean) {
        repository.updateSettings { it.copy(quickVoiceAutoCommit = enabled) }
    }

    fun updateDailyQuoteEnabled(enabled: Boolean) {
        repository.updateSettings { it.copy(dailyQuoteEnabled = enabled) }
        if (enabled) {
            val app = getApplication<ClassAlarmApp>()
            viewModelScope.launch {
                DailyQuoteManager.ensureTodayQuote(app, forceRegenerate = false)
            }
        }
    }

    fun regenerateDailyQuote() {
        val app = getApplication<ClassAlarmApp>()
        viewModelScope.launch {
            _assistantState.value = _assistantState.value.copy(
                isRefreshingQuote = true,
                errorMessage = null,
                statusMessage = "正在让 AI 生成今日励志名言..."
            )
            val result = DailyQuoteManager.ensureTodayQuote(app, forceRegenerate = true)
            result.fold(
                onSuccess = { quote ->
                    _assistantState.value = _assistantState.value.copy(
                        isRefreshingQuote = false,
                        statusMessage = "今日名言已更新：$quote"
                    )
                },
                onFailure = { err ->
                    _assistantState.value = _assistantState.value.copy(
                        isRefreshingQuote = false,
                        errorMessage = err.message ?: "生成名言失败"
                    )
                }
            )
        }
    }

    fun updateAiConfig(config: AiConfig) {
        repository.updateSettings { it.copy(aiConfig = config) }
    }

    fun setScheduleBackgroundImage(uri: Uri) {
        viewModelScope.launch {
            val saved = BackgroundImageStore.saveFromUri(getApplication(), uri)
            saved.onSuccess { path ->
                repository.updateSettings {
                    it.copy(
                        scheduleBgImagePath = path,
                        scheduleBgRevision = System.currentTimeMillis()
                    )
                }
            }
        }
    }

    fun clearScheduleBackgroundImage() {
        BackgroundImageStore.clear(getApplication())
        repository.updateSettings {
            it.copy(
                scheduleBgImagePath = "",
                scheduleBgRevision = System.currentTimeMillis()
            )
        }
    }

    fun updateScheduleBgPreset(presetId: String) {
        repository.updateSettings { it.copy(scheduleBgPresetId = presetId) }
    }

    fun updateScheduleBgOverlayAlpha(alpha: Float) {
        repository.updateSettings { it.copy(scheduleBgOverlayAlpha = alpha.coerceIn(0.05f, 0.85f)) }
    }

    fun updateSectionTime(section: Int, startTime: String, endTime: String) {
        repository.updateSettings { settings ->
            val updated = settings.sectionTimes.map {
                if (it.section == section) SectionTime(section, startTime, endTime) else it
            }
            settings.copy(sectionTimes = updated)
        }
    }

    fun resetSectionTimes() {
        repository.updateSettings { it.copy(sectionTimes = defaultSectionTimes()) }
    }

    fun refreshExternalSurfaces() = repository.refreshExternalSurfaces()

    fun exportAllJson(): String = repository.exportJson()

    fun testAiConnection() {
        val aiConfig = appData.value.settings.aiConfig
        viewModelScope.launch {
            _assistantState.value = _assistantState.value.copy(
                isTestingConnection = true,
                errorMessage = null,
                statusMessage = "正在测试 ${aiConfig.model} 接口连通性..."
            )
            val result = AiAssistantEngine.testConnection(aiConfig)
            result.fold(
                onSuccess = { msg ->
                    _assistantState.value = _assistantState.value.copy(
                        isTestingConnection = false,
                        statusMessage = msg
                    )
                },
                onFailure = { err ->
                    _assistantState.value = _assistantState.value.copy(
                        isTestingConnection = false,
                        errorMessage = err.message ?: "测试连接失败"
                    )
                }
            )
        }
    }

    // Unified AI Assistant: natural language instruction + optional screenshot
    fun sendAiInstruction(instruction: String, imageUri: Uri?) {
        val current = appData.value
        val userDisplay = instruction.trim().ifBlank { "识别上传的图片（课表/考试/作业通知）" }
        viewModelScope.launch {
            _assistantState.value = _assistantState.value.copy(
                isBusy = true,
                errorMessage = null,
                statusMessage = null,
                history = (_assistantState.value.history + AiChatItem(
                    isUser = true,
                    text = userDisplay,
                    hasImage = imageUri != null
                )).takeLast(12)
            )
            val result = AiAssistantEngine.execute(
                context = getApplication(),
                instruction = instruction,
                imageUri = imageUri,
                currentData = current,
                config = current.settings.aiConfig
            )
            result.fold(
                onSuccess = { plan ->
                    _assistantState.value = _assistantState.value.copy(
                        isBusy = false,
                        history = (_assistantState.value.history + AiChatItem(
                            isUser = false,
                            text = plan.reply
                        )).takeLast(12),
                        pendingPlan = if (plan.hasAnyActions()) plan else null,
                        statusMessage = if (plan.hasAnyActions()) "请核对下方 AI 解析出的待执行操作，确认后一键写入。" else null
                    )
                },
                onFailure = { err ->
                    _assistantState.value = _assistantState.value.copy(
                        isBusy = false,
                        errorMessage = err.message ?: "AI 调用失败，请检查网络和 API Key"
                    )
                }
            )
        }
    }

    // Text/JSON quick parser feeds into the same reviewable pendingPlan!
    fun parseTextToPendingPlan(rawText: String) {
        val parsed = TextScheduleParser.parse(rawText)
        if (parsed.courses.isEmpty()) {
            _assistantState.value = _assistantState.value.copy(
                errorMessage = parsed.warnings.firstOrNull() ?: "未解析到有效课程，请检查文本格式",
                statusMessage = null
            )
        } else {
            val plan = AiActionPlan(
                reply = "已从文本解析出 ${parsed.courses.size} 门课程，请核对后保存。",
                replaceAllCourses = true,
                coursesToAdd = parsed.courses
            )
            _assistantState.value = _assistantState.value.copy(
                pendingPlan = plan,
                errorMessage = null,
                statusMessage = if (parsed.warnings.isNotEmpty()) {
                    "解析完成（提示：${parsed.warnings.first()}）"
                } else {
                    "已解析 ${parsed.courses.size} 门课程，请核对后点击确认执行。"
                }
            )
        }
    }

    fun updatePendingCourse(course: Course) {
        val plan = _assistantState.value.pendingPlan ?: return
        _assistantState.value = _assistantState.value.copy(
            pendingPlan = plan.copy(
                coursesToAdd = plan.coursesToAdd.map { if (it.id == course.id) course else it }
            )
        )
    }

    fun removePendingCourse(courseId: String) {
        val plan = _assistantState.value.pendingPlan ?: return
        val next = plan.copy(coursesToAdd = plan.coursesToAdd.filterNot { it.id == courseId })
        _assistantState.value = _assistantState.value.copy(
            pendingPlan = if (next.hasAnyActions()) next else null
        )
    }

    fun updatePendingEvent(event: ReminderEvent) {
        val plan = _assistantState.value.pendingPlan ?: return
        _assistantState.value = _assistantState.value.copy(
            pendingPlan = plan.copy(
                eventsToAdd = plan.eventsToAdd.map { if (it.id == event.id) event else it }
            )
        )
    }

    fun removePendingEvent(eventId: String) {
        val plan = _assistantState.value.pendingPlan ?: return
        val next = plan.copy(eventsToAdd = plan.eventsToAdd.filterNot { it.id == eventId })
        _assistantState.value = _assistantState.value.copy(
            pendingPlan = if (next.hasAnyActions()) next else null
        )
    }

    fun togglePendingReplaceAll(replaceAll: Boolean) {
        val plan = _assistantState.value.pendingPlan ?: return
        _assistantState.value = _assistantState.value.copy(
            pendingPlan = plan.copy(replaceAllCourses = replaceAll)
        )
    }

    fun commitPendingPlan() {
        val plan = _assistantState.value.pendingPlan ?: return
        repository.applyAiBatch(
            coursesToAdd = plan.coursesToAdd,
            replaceAllCourses = plan.replaceAllCourses,
            courseNamesToRemove = plan.courseNamesToRemove,
            eventsToAdd = plan.eventsToAdd,
            eventTitlesToRemove = plan.eventTitlesToRemove
        )
        val summary = buildList {
            if (plan.coursesToAdd.isNotEmpty()) add("${if (plan.replaceAllCourses) "覆盖导入" else "新增"} ${plan.coursesToAdd.size} 门课程")
            if (plan.courseNamesToRemove.isNotEmpty()) add("移除 ${plan.courseNamesToRemove.size} 门旧课程")
            if (plan.eventsToAdd.isNotEmpty()) add("添加 ${plan.eventsToAdd.size} 条日程提醒")
            if (plan.eventTitlesToRemove.isNotEmpty()) add("删除 ${plan.eventTitlesToRemove.size} 条日程")
        }.joinToString("，")

        val nextAuto = ScheduleEngine.findNextAutoAlarm(repository.data.value)
        val alarmHint = if (nextAuto != null) {
            "；已自动设好下次早起闹钟：${ScheduleEngine.formatShortDate(nextAuto.plan.date)} ${ScheduleEngine.formatTime(nextAuto.plan.alarmTime)}（[${nextAuto.plan.sourceTag}] ${nextAuto.plan.title}）"
        } else {
            ""
        }

        _assistantState.value = _assistantState.value.copy(
            pendingPlan = null,
            errorMessage = null,
            statusMessage = "已执行成功：$summary$alarmHint"
        )
    }

    fun discardPendingPlan() {
        _assistantState.value = _assistantState.value.copy(
            pendingPlan = null,
            statusMessage = null
        )
    }
}
