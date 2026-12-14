package com.classalarm.app.quick

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.classalarm.app.ClassAlarmApp
import com.classalarm.app.ai.AiActionPlan
import com.classalarm.app.ai.AiAssistantEngine
import com.classalarm.app.alarm.SystemAlarmWriter
import com.classalarm.app.domain.ScheduleEngine
import com.classalarm.app.notification.LockScreenCardManager
import com.classalarm.app.ui.theme.ClassAlarmTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

class QuickVoiceActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val app = application as ClassAlarmApp
        val action = intent?.action
        val dataUri = intent?.data

        // 1. Silent Tomorrow Alarm DeepLink: classalarm://alarm/tomorrow
        if (action == Intent.ACTION_VIEW && dataUri?.scheme == "classalarm" && dataUri.host == "alarm") {
            handleQuickTomorrowAlarm(app)
            finish()
            return
        }

        // 2. Truly Silent Background AI DeepLink: classalarm://ai?text=...&auto=1
        if (action == Intent.ACTION_VIEW && dataUri?.scheme == "classalarm" && dataUri.host == "ai") {
            val textParam = dataUri.getQueryParameter("text").orEmpty().trim()
            val autoFlag = dataUri.getQueryParameter("auto") == "1" || dataUri.getQueryParameter("silent") == "1"
            if (textParam.isNotBlank() && autoFlag) {
                runSilentBackgroundAi(app, textParam, null)
                finish()
                return
            }
        }

        // Extract initial text / image from Share or DeepLink
        var initialText = ""
        var initialImage: Uri? = null
        var autoLaunchSpeech = false

        when (action) {
            Intent.ACTION_SEND -> {
                if (intent.type?.startsWith("text/") == true) {
                    initialText = intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty().trim()
                } else if (intent.type?.startsWith("image/") == true) {
                    initialImage = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                    } else {
                        @Suppress("DEPRECATION")
                        intent.getParcelableExtra(Intent.EXTRA_STREAM)
                    }
                    initialText = intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty().trim()
                }
            }
            Intent.ACTION_VIEW -> {
                if (dataUri?.host == "voice") {
                    autoLaunchSpeech = true
                } else if (dataUri?.host == "ai") {
                    initialText = dataUri.getQueryParameter("text").orEmpty().trim()
                }
            }
            else -> {
                autoLaunchSpeech = true
            }
        }

        setContent {
            ClassAlarmTheme {
                QuickVoiceOverlaySheet(
                    app = app,
                    initialText = initialText,
                    initialImageUri = initialImage,
                    autoLaunchSpeech = autoLaunchSpeech,
                    autoRunImmediately = action == Intent.ACTION_SEND && (initialText.isNotBlank() || initialImage != null),
                    onClose = { finish() }
                )
            }
        }
    }

    private fun handleQuickTomorrowAlarm(app: ClassAlarmApp) {
        val data = app.repository.data.value
        val tomorrow = LocalDate.now().plusDays(1)
        val plan = ScheduleEngine.buildAlarmPlanForDate(data, tomorrow)
        if (plan == null) {
            Toast.makeText(this, "明天没有课程，无需设置早课闹钟", Toast.LENGTH_LONG).show()
            return
        }
        SystemAlarmWriter.writeAlarm(
            context = this,
            plan = plan,
            repeatWeekly = false,
            skipUi = data.settings.silentAlarmMode
        ).onSuccess {
            app.repository.markAlarmWritten(plan.key)
            Toast.makeText(
                this,
                "已写入明天 ${ScheduleEngine.formatTime(plan.alarmTime)} 闹钟（${plan.firstCourse.name}）",
                Toast.LENGTH_LONG
            ).show()
        }.onFailure { err ->
            Toast.makeText(this, err.message ?: "写入系统闹钟失败", Toast.LENGTH_LONG).show()
        }
    }

    private fun runSilentBackgroundAi(app: ClassAlarmApp, instruction: String, imageUri: Uri?) {
        Toast.makeText(this, "课表闹钟：正在后台让 AI 设定...", Toast.LENGTH_SHORT).show()
        val appContext = applicationContext
        app.appScope.launch {
            val current = app.repository.data.value
            val result = AiAssistantEngine.execute(
                context = appContext,
                instruction = instruction,
                imageUri = imageUri,
                currentData = current,
                config = current.settings.aiConfig
            )
            result.fold(
                onSuccess = { plan ->
                    if (plan.hasAnyActions()) {
                        app.repository.applyAiBatch(
                            coursesToAdd = plan.coursesToAdd,
                            replaceAllCourses = plan.replaceAllCourses,
                            courseNamesToRemove = plan.courseNamesToRemove,
                            eventsToAdd = plan.eventsToAdd,
                            eventTitlesToRemove = plan.eventTitlesToRemove
                        )
                        val summary = summarizePlan(plan)
                        LockScreenCardManager.notifyQuickResult(
                            appContext,
                            "课表闹钟已自动设定",
                            "$summary（桌面与锁屏已同步刷新）"
                        )
                        withContext(Dispatchers.Main) {
                            Toast.makeText(appContext, "✅ $summary", Toast.LENGTH_LONG).show()
                        }
                    } else {
                        LockScreenCardManager.notifyQuickResult(appContext, "AI 助手回复", plan.reply)
                        withContext(Dispatchers.Main) {
                            Toast.makeText(appContext, plan.reply, Toast.LENGTH_LONG).show()
                        }
                    }
                },
                onFailure = { err ->
                    val msg = err.message ?: "AI 设定失败"
                    LockScreenCardManager.notifyQuickResult(appContext, "课表闹钟设定失败", msg)
                    withContext(Dispatchers.Main) {
                        Toast.makeText(appContext, msg, Toast.LENGTH_LONG).show()
                    }
                }
            )
        }
    }
}

private fun summarizePlan(plan: AiActionPlan): String {
    val parts = buildList {
        if (plan.coursesToAdd.isNotEmpty()) {
            add("添加课程：${plan.coursesToAdd.joinToString("、") { it.name }}")
        }
        if (plan.courseNamesToRemove.isNotEmpty()) {
            add("移除课程：${plan.courseNamesToRemove.joinToString("、")}")
        }
        if (plan.eventsToAdd.isNotEmpty()) {
            add("添加日程：${plan.eventsToAdd.joinToString("、") { "${it.title}(${it.dueDate})" }}")
        }
        if (plan.eventTitlesToRemove.isNotEmpty()) {
            add("删除日程：${plan.eventTitlesToRemove.joinToString("、")}")
        }
    }
    return if (parts.isEmpty()) plan.reply else parts.joinToString("；")
}

@Composable
private fun QuickVoiceOverlaySheet(
    app: ClassAlarmApp,
    initialText: String,
    initialImageUri: Uri?,
    autoLaunchSpeech: Boolean,
    autoRunImmediately: Boolean,
    onClose: () -> Unit
) {
    val activityContext = LocalContext.current
    val scope = rememberCoroutineScope()
    val appData = app.repository.data.value

    var inputText by remember { mutableStateOf(initialText) }
    var autoCommit by remember { mutableStateOf(appData.settings.quickVoiceAutoCommit) }
    var isProcessing by remember { mutableStateOf(false) }
    var pendingPlan by remember { mutableStateOf<AiActionPlan?>(null) }
    var doneSummary by remember { mutableStateOf<String?>(null) }
    var errorText by remember { mutableStateOf<String?>(null) }

    fun submitToAi(text: String, image: Uri? = initialImageUri) {
        if (text.isBlank() && image == null) return
        scope.launch {
            isProcessing = true
            errorText = null
            pendingPlan = null
            val current = app.repository.data.value
            val result = AiAssistantEngine.execute(
                context = activityContext,
                instruction = text,
                imageUri = image,
                currentData = current,
                config = current.settings.aiConfig
            )
            result.fold(
                onSuccess = { plan ->
                    isProcessing = false
                    if (plan.hasAnyActions() && autoCommit) {
                        app.repository.applyAiBatch(
                            coursesToAdd = plan.coursesToAdd,
                            replaceAllCourses = plan.replaceAllCourses,
                            courseNamesToRemove = plan.courseNamesToRemove,
                            eventsToAdd = plan.eventsToAdd,
                            eventTitlesToRemove = plan.eventTitlesToRemove
                        )
                        val summary = summarizePlan(plan)
                        doneSummary = summary
                        LockScreenCardManager.notifyQuickResult(
                            app.applicationContext,
                            "课表闹钟已自动设定",
                            summary
                        )
                        Toast.makeText(app.applicationContext, "✅ $summary", Toast.LENGTH_LONG).show()
                        delay(1100)
                        onClose()
                    } else if (plan.hasAnyActions()) {
                        pendingPlan = plan
                    } else {
                        doneSummary = plan.reply
                    }
                },
                onFailure = { err ->
                    isProcessing = false
                    errorText = err.message ?: "AI 解析失败，请检查 DeepSeek / AI API Key 配置"
                }
            )
        }
    }

    val speechLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
                ?.trim()
                .orEmpty()
            if (spoken.isNotBlank()) {
                inputText = spoken
                submitToAi(spoken, null)
            }
        }
    }

    fun startSpeechRecognition() {
        val speechIntent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "zh-CN")
            putExtra(RecognizerIntent.EXTRA_PROMPT, "直接说要添加的课程或考试/作业日程，如：下周五交软工报告提前3天提醒")
        }
        runCatching {
            speechLauncher.launch(speechIntent)
        }.onFailure {
            errorText = "未检测到系统语音输入服务，请直接用下方键盘/vivo语音输入法输入"
        }
    }

    LaunchedEffect(Unit) {
        if (autoRunImmediately) {
            submitToAi(initialText, initialImageUri)
        } else if (autoLaunchSpeech) {
            startSpeechRecognition()
        }
    }

    // Dimmed background area — tap outside sheet to dismiss back to previous app
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent)
            .clickable(
                indication = null,
                interactionSource = remember { MutableInteractionSource() }
            ) { if (!isProcessing) onClose() },
        contentAlignment = Alignment.BottomCenter
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .navigationBarsPadding()
                .clickable(
                    indication = null,
                    interactionSource = remember { MutableInteractionSource() }
                ) {},
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
            tonalElevation = 8.dp,
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.AutoAwesome,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "一句话语音速记（免切屏）",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    IconButton(onClick = onClose, enabled = !isProcessing) {
                        Icon(Icons.Default.Close, contentDescription = "关闭")
                    }
                }

                if (initialImageUri != null) {
                    Text(
                        text = "已接收分享图片，正在调用 AI 识别解析...",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                OutlinedTextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 2,
                    maxLines = 4,
                    enabled = !isProcessing,
                    placeholder = { Text("例如：下周五23:59前交计网实验，提前3天提醒；或周三1-2节加高数") }
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "说完自动写入并关闭（不需再点确认）",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Switch(
                        checked = autoCommit,
                        onCheckedChange = { checked ->
                            autoCommit = checked
                            app.repository.updateSettings { it.copy(quickVoiceAutoCommit = checked) }
                        }
                    )
                }

                if (isProcessing) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        Spacer(modifier = Modifier.width(10.dp))
                        Text("正在调用 ${appData.settings.aiConfig.model} 设定中...")
                    }
                }

                if (doneSummary != null) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = doneSummary!!,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }
                }

                if (errorText != null) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.errorContainer
                    ) {
                        Text(
                            text = errorText!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                pendingPlan?.let { plan ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = summarizePlan(plan),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Button(
                                modifier = Modifier.fillMaxWidth(),
                                onClick = {
                                    app.repository.applyAiBatch(
                                        coursesToAdd = plan.coursesToAdd,
                                        replaceAllCourses = plan.replaceAllCourses,
                                        courseNamesToRemove = plan.courseNamesToRemove,
                                        eventsToAdd = plan.eventsToAdd,
                                        eventTitlesToRemove = plan.eventTitlesToRemove
                                    )
                                    Toast.makeText(app.applicationContext, "✅ 已写入并刷新桌面与锁屏", Toast.LENGTH_SHORT).show()
                                    onClose()
                                }
                            ) {
                                Text("确认写入")
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilledTonalButton(
                        enabled = !isProcessing,
                        onClick = { startSpeechRecognition() }
                    ) {
                        Icon(Icons.Default.Mic, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("按说话")
                    }

                    Button(
                        modifier = Modifier.weight(1f),
                        enabled = !isProcessing && (inputText.isNotBlank() || initialImageUri != null),
                        onClick = { submitToAi(inputText) }
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("立即执行设定")
                    }
                }
            }
        }
    }
}
