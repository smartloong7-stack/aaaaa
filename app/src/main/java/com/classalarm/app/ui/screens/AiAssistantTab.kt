package com.classalarm.app.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.TextSnippet
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.classalarm.app.AssistantUiState
import com.classalarm.app.data.AI_PROVIDER_PRESETS
import com.classalarm.app.data.AiConfig
import com.classalarm.app.data.AppData
import com.classalarm.app.data.Course
import com.classalarm.app.data.ReminderEvent
import com.classalarm.app.data.WeekType
import com.classalarm.app.data.dayOfWeekLabel
import com.classalarm.app.domain.TextScheduleParser
import com.classalarm.app.ui.components.CourseEditDialog
import com.classalarm.app.ui.components.EventEditDialog

@Composable
fun AiAssistantTab(
    appData: AppData,
    state: AssistantUiState,
    onUpdateAiConfig: (AiConfig) -> Unit,
    onTestConnection: () -> Unit,
    onSendInstruction: (String, Uri?) -> Unit,
    onParseText: (String) -> Unit,
    onUpdatePendingCourse: (Course) -> Unit,
    onRemovePendingCourse: (String) -> Unit,
    onUpdatePendingEvent: (ReminderEvent) -> Unit,
    onRemovePendingEvent: (String) -> Unit,
    onToggleReplaceAll: (Boolean) -> Unit,
    onCommitPlan: () -> Unit,
    onDiscardPlan: () -> Unit,
    onExportJson: () -> String
) {
    val context = LocalContext.current
    var promptText by remember { mutableStateOf("") }
    var attachedImageUri by remember { mutableStateOf<Uri?>(null) }
    var showApiKey by remember { mutableStateOf(false) }
    var showAiSettings by remember(appData.settings.aiConfig.apiKey) {
        mutableStateOf(appData.settings.aiConfig.apiKey.isBlank())
    }
    var showTextImport by remember { mutableStateOf(false) }
    var bulkTextInput by remember { mutableStateOf("") }

    var editingCourse by remember { mutableStateOf<Course?>(null) }
    var editingEvent by remember { mutableStateOf<ReminderEvent?>(null) }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            attachedImageUri = uri
        }
    }

    val quickPrompts = listOf(
        "帮我识别这张课表截图并导入",
        "下周五23:59前提交实验报告作业，提前3天提醒我",
        "下个月15号上午9点高数期末考试在教A101，提前7天提醒",
        "帮我把周三1-2节改成数据结构，1-16周单周，信息楼402",
        "识别这张截图里的考试安排和作业截止时间"
    )

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. AI Command + Vision Assistant Card
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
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
                                text = "AI 智能课表与日程助手",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        TextButton(onClick = { showAiSettings = !showAiSettings }) {
                            Text(if (showAiSettings) "收起配置" else "接入 DeepSeek / AI")
                        }
                    }

                    Text(
                        text = "直接发自然语言指令，或附带课表/考试/作业通知截图，AI 自动解析并让你一键确认写入。当前模型：${appData.settings.aiConfig.model}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    if (showAiSettings) {
                        AiConfigQuickEditor(
                            config = appData.settings.aiConfig,
                            showApiKey = showApiKey,
                            onToggleShowApiKey = { showApiKey = !showApiKey },
                            onUpdate = onUpdateAiConfig,
                            isTesting = state.isTestingConnection,
                            onTestConnection = onTestConnection
                        )
                        HorizontalDivider()
                    }

                    // Quick instruction templates
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        quickPrompts.forEach { sample ->
                            AssistChip(
                                onClick = { promptText = sample },
                                label = { Text(sample, maxLines = 1) }
                            )
                        }
                    }

                    OutlinedTextField(
                        value = promptText,
                        onValueChange = { promptText = it },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 2,
                        maxLines = 4,
                        placeholder = {
                            Text("例如：这周日晚上11点交计网作业，提前3天提醒；或附带课表/通知截图直接发给我")
                        }
                    )

                    // Attached image indicator
                    if (attachedImageUri != null) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        Icons.Default.Image,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                        tint = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "已附带 1 张图片（发送时将一并传给 AI 视觉识别）",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                }
                                IconButton(
                                    onClick = { attachedImageUri = null },
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(Icons.Default.Close, contentDescription = "移除图片", modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            enabled = !state.isBusy,
                            onClick = { imagePicker.launch("image/*") }
                        ) {
                            Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(if (attachedImageUri == null) "选截图" else "换图片")
                        }

                        Button(
                            modifier = Modifier.weight(1f),
                            enabled = !state.isBusy,
                            onClick = {
                                if (appData.settings.aiConfig.apiKey.isBlank()) {
                                    showAiSettings = true
                                    Toast.makeText(context, "请先填入 AI API Key", Toast.LENGTH_SHORT).show()
                                } else if (promptText.isBlank() && attachedImageUri == null) {
                                    Toast.makeText(context, "请输入指令或选择一张图片", Toast.LENGTH_SHORT).show()
                                } else {
                                    val sendText = promptText
                                    val sendImg = attachedImageUri
                                    promptText = ""
                                    attachedImageUri = null
                                    onSendInstruction(sendText, sendImg)
                                }
                            }
                        ) {
                            if (state.isBusy) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("AI 思考解析中...")
                            } else {
                                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("发送给 AI")
                            }
                        }
                    }
                }
            }
        }

        // Error & Status banners
        if (state.errorMessage != null) {
            item {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.errorContainer
                ) {
                    Text(
                        text = state.errorMessage,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }
        }

        if (state.statusMessage != null) {
            item {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer
                ) {
                    Text(
                        text = state.statusMessage,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }
        }

        // 2. Pending AI Action Plan Review & Confirmation Card
        val pendingPlan = state.pendingPlan
        if (pendingPlan != null && pendingPlan.hasAnyActions()) {
            item {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "待确认执行操作（点条目可微调）",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            TextButton(onClick = onDiscardPlan) {
                                Text("放弃")
                            }
                        }

                        if (pendingPlan.coursesToAdd.isNotEmpty()) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(
                                    checked = pendingPlan.replaceAllCourses,
                                    onCheckedChange = onToggleReplaceAll
                                )
                                Text(
                                    text = if (pendingPlan.replaceAllCourses) "覆盖现有全部课表（导入整张课表）"
                                    else "追加到现有课表（不删原课）",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }

                        if (pendingPlan.courseNamesToRemove.isNotEmpty()) {
                            Text(
                                text = "将移除旧课程：${pendingPlan.courseNamesToRemove.joinToString("、")}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }

                        if (pendingPlan.eventTitlesToRemove.isNotEmpty()) {
                            Text(
                                text = "将删除旧日程：${pendingPlan.eventTitlesToRemove.joinToString("、")}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }

                        Button(
                            modifier = Modifier.fillMaxWidth(),
                            onClick = onCommitPlan
                        ) {
                            Text("确认执行并同步更新桌面/锁屏")
                        }
                    }
                }
            }

            // Pending courses preview
            items(pendingPlan.coursesToAdd, key = { "c_${it.id}" }) { course ->
                Card(
                    modifier = Modifier.clickable { editingCourse = course },
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "[课程] ${course.name}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            val detail = buildString {
                                append("${dayOfWeekLabel(course.dayOfWeek)} 第${course.startSection}-${course.endSection}节")
                                append(" · ${course.startWeek}-${course.endWeek}周")
                                if (course.weekType != WeekType.ALL) append("(${course.weekType.label})")
                                if (course.location.isNotBlank()) append(" · ${course.location}")
                            }
                            Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton(onClick = { onRemovePendingCourse(course.id) }) {
                            Icon(Icons.Default.Delete, contentDescription = "移除", tint = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }

            // Pending events preview
            items(pendingPlan.eventsToAdd, key = { "e_${it.id}" }) { event ->
                Card(
                    modifier = Modifier.clickable { editingEvent = event },
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "[${event.type.label}] ${event.title}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.tertiary
                            )
                            val detail = buildString {
                                append(event.dueDate)
                                if (event.dueTime.isNotBlank()) append(" ${event.dueTime}")
                                append(" · 提前${event.remindDaysBefore}天桌面/锁屏提醒")
                                if (event.location.isNotBlank()) append(" · ${event.location}")
                            }
                            Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton(onClick = { onRemovePendingEvent(event.id) }) {
                            Icon(Icons.Default.Delete, contentDescription = "移除", tint = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        }

        // 3. Recent AI conversation history
        if (state.history.isNotEmpty()) {
            item {
                Text(
                    text = "最近对话记录",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            items(state.history.reversed()) { msg ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (msg.isUser) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                    } else {
                        MaterialTheme.colorScheme.surface
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = if (msg.isUser) (if (msg.hasImage) "你（附带图片）" else "你") else "AI 助手",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(text = msg.text, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }

        // 4. Collapsible Text / JSON Quick Bulk Import & Backup
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showTextImport = !showTextImport },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.TextSnippet, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "本地文本 / JSON 快捷导入与备份",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            text = if (showTextImport) "收起" else "展开",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    if (showTextImport) {
                        Text(
                            text = "无需联网与 API Key：每行一门课（如「周一 1-2节 高等数学 1-16周(单) 教A201」），或粘贴 JSON。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        OutlinedTextField(
                            value = bulkTextInput,
                            onValueChange = { bulkTextInput = it },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(140.dp),
                            placeholder = { Text("周一 1-2节 高等数学 1-16周 教A201") }
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilledTonalButton(
                                modifier = Modifier.weight(1f),
                                onClick = { onParseText(bulkTextInput) }
                            ) {
                                Text("解析预览")
                            }
                            OutlinedButton(
                                onClick = { bulkTextInput = TextScheduleParser.sampleScheduleText() }
                            ) {
                                Text("填入示例")
                            }
                        }

                        OutlinedButton(
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                val exported = onExportJson()
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("ClassAlarm Backup JSON", exported))
                                Toast.makeText(context, "已复制全部课表与日程 JSON 备份到剪贴板", Toast.LENGTH_SHORT).show()
                            }
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("复制全部数据 JSON 备份")
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }

    editingCourse?.let { target ->
        CourseEditDialog(
            initialCourse = target,
            onDismiss = { editingCourse = null },
            onSave = { updated ->
                onUpdatePendingCourse(updated)
                editingCourse = null
            },
            onDelete = { id ->
                onRemovePendingCourse(id)
                editingCourse = null
            }
        )
    }

    editingEvent?.let { target ->
        EventEditDialog(
            initialEvent = target,
            onDismiss = { editingEvent = null },
            onSave = { updated ->
                onUpdatePendingEvent(updated)
                editingEvent = null
            },
            onDelete = { id ->
                onRemovePendingEvent(id)
                editingEvent = null
            }
        )
    }
}

@Composable
fun AiConfigQuickEditor(
    config: AiConfig,
    showApiKey: Boolean,
    onToggleShowApiKey: () -> Unit,
    onUpdate: (AiConfig) -> Unit,
    isTesting: Boolean = false,
    onTestConnection: (() -> Unit)? = null
) {
    val activePreset = AI_PROVIDER_PRESETS.firstOrNull {
        it.baseUrl == config.baseUrl && it.model == config.model
    }
    var showVisionKey by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("快捷预设服务商：", style = MaterialTheme.typography.labelMedium)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            AI_PROVIDER_PRESETS.forEach { preset ->
                FilterChip(
                    selected = config.baseUrl == preset.baseUrl && config.model == preset.model,
                    onClick = {
                        onUpdate(
                            config.copy(
                                providerName = preset.name,
                                baseUrl = preset.baseUrl,
                                model = preset.model
                            )
                        )
                    },
                    label = { Text(preset.name) }
                )
            }
        }

        if (activePreset != null) {
            Text(
                text = activePreset.hint,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary
            )
        }

        OutlinedTextField(
            value = config.baseUrl,
            onValueChange = { onUpdate(config.copy(baseUrl = it)) },
            label = { Text("Base URL（OpenAI 兼容接口）") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = config.model,
            onValueChange = { onUpdate(config.copy(model = it)) },
            label = { Text("模型名称（如 deepseek-chat / glm-4v-flash）") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = config.apiKey,
            onValueChange = { onUpdate(config.copy(apiKey = it)) },
            label = { Text("API Key（仅保存在手机本地）") },
            singleLine = true,
            visualTransformation = if (showApiKey) VisualTransformation.None else PasswordVisualTransformation(),
            trailingIcon = {
                TextButton(onClick = onToggleShowApiKey) {
                    Text(if (showApiKey) "隐藏" else "显示")
                }
            },
            modifier = Modifier.fillMaxWidth()
        )

        if (onTestConnection != null) {
            FilledTonalButton(
                modifier = Modifier.fillMaxWidth(),
                enabled = !isTesting && config.apiKey.isNotBlank(),
                onClick = onTestConnection
            ) {
                if (isTesting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("正在测试连接...")
                } else {
                    Text("测试当前 AI 接口连通性")
                }
            }
        }

        // Dedicated optional vision model (great when primary model is DeepSeek)
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "独立识图接口（配合 DeepSeek 看图）",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "开启后：打字指令走主模型（DeepSeek），发课表/通知截图时自动走下方视觉模型",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Switch(
                        checked = config.visionEnabled,
                        onCheckedChange = { onUpdate(config.copy(visionEnabled = it)) }
                    )
                }

                if (config.visionEnabled) {
                    OutlinedTextField(
                        value = config.visionBaseUrl,
                        onValueChange = { onUpdate(config.copy(visionBaseUrl = it)) },
                        label = { Text("识图 Base URL（如 https://api.deepseek.com/v1）") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = config.visionModel,
                        onValueChange = { onUpdate(config.copy(visionModel = it)) },
                        label = { Text("识图模型（如 deepseek-flash / qwen-vl-max）") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = config.visionApiKey,
                        onValueChange = { onUpdate(config.copy(visionApiKey = it)) },
                        label = { Text("识图 API Key") },
                        singleLine = true,
                        visualTransformation = if (showVisionKey) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            TextButton(onClick = { showVisionKey = !showVisionKey }) {
                                Text(if (showVisionKey) "隐藏" else "显示")
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}
