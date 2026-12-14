package com.classalarm.app.ui.screens

import android.Manifest
import android.app.DatePickerDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.classalarm.app.ai.AiAssistantEngine
import com.classalarm.app.alarm.SystemAlarmWriter
import com.classalarm.app.data.AiConfig
import com.classalarm.app.data.AppData
import com.classalarm.app.data.SectionTime
import com.classalarm.app.domain.ScheduleEngine
import com.classalarm.app.notification.LockScreenCardManager
import com.classalarm.app.quick.QuickVoiceActivity
import java.time.LocalDate

@Composable
fun SettingsTab(
    appData: AppData,
    isTestingAi: Boolean,
    isRefreshingQuote: Boolean,
    aiStatusMessage: String?,
    aiErrorMessage: String?,
    onUpdateSemesterStart: (String) -> Unit,
    onUpdateTotalWeeks: (Int) -> Unit,
    onUpdateLockScreenCard: (Boolean) -> Unit,
    onUpdateSilentAlarmMode: (Boolean) -> Unit,
    onUpdateQuickVoiceAutoCommit: (Boolean) -> Unit,
    onUpdateDailyQuoteEnabled: (Boolean) -> Unit,
    onRegenerateDailyQuote: () -> Unit,
    onUpdateAiConfig: (AiConfig) -> Unit,
    onTestAiConnection: () -> Unit,
    onPickBackgroundImage: (Uri) -> Unit,
    onClearBackgroundImage: () -> Unit,
    onUpdateBackgroundOverlayAlpha: (Float) -> Unit,
    onUpdateSectionTime: (Int, String, String) -> Unit,
    onResetSectionTimes: () -> Unit,
    onRefreshSurfaces: () -> Unit,
    onClearWrittenMarks: () -> Unit
) {
    val context = LocalContext.current
    var showApiKey by remember { mutableStateOf(false) }
    var editingSection by remember { mutableStateOf<SectionTime?>(null) }
    var totalWeeksInput by remember(appData.settings.totalWeeks) {
        mutableStateOf(appData.settings.totalWeeks.toString())
    }

    val bgPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            onPickBackgroundImage(uri)
            Toast.makeText(context, "已设置自定义课表背景图", Toast.LENGTH_SHORT).show()
        }
    }

    val notificationPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            onUpdateLockScreenCard(true)
            Toast.makeText(context, "已开启锁屏今明课表卡片！", Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(context, "未授予通知权限，无法在锁屏显示常驻课表卡片", Toast.LENGTH_LONG).show()
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Version banner so user can verify installed build immediately
        item {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.primaryContainer
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "课表闹钟 · vivo OriginOS 7 专版",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Text(
                        text = "v1.8.0",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        // 0.0 XiaoV & Zero-Screen-Switch Voice Quick Actions Card
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "蓝心小V联动 & 不切屏语音速记",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("说完自动静默写入（免二次确认）", style = MaterialTheme.typography.bodyLarge)
                            Text(
                                text = "开启后：语音说完或通过分享/小V传指令，DeepSeek 解析完自动写入并关闭浮层",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Switch(
                            checked = appData.settings.quickVoiceAutoCommit,
                            onCheckedChange = onUpdateQuickVoiceAutoCommit
                        )
                    }

                    Button(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            val i = Intent(Intent.ACTION_VIEW, Uri.parse("classalarm://voice"), context, QuickVoiceActivity::class.java)
                            context.startActivity(i)
                        }
                    ) {
                        Text("立即试一下「不切屏语音速记」")
                    }

                    Text(
                        text = "OriginOS 7 三种零切屏玩法：\n" +
                            "1. 桌面小组件右上角直接点「🎤 语音」或「⏰ 明闹钟」；\n" +
                            "2. 下拉控制中心 → 编辑快捷开关 → 拖出「语音记课/日程」磁贴，任意软件内下拉即说；\n" +
                            "3. 蓝心小V → 快捷指令/自定义口令 → 绑定打开链接（点下方一键复制）或在微信/QQ群长按考试作业通知「分享 → 课表闹钟·AI速记」。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedButton(
                            modifier = Modifier.weight(1f),
                            onClick = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("Voice DeepLink", "classalarm://voice"))
                                Toast.makeText(context, "已复制语音口令链接：classalarm://voice", Toast.LENGTH_SHORT).show()
                            }
                        ) {
                            Text("复制语音链接", style = MaterialTheme.typography.labelMedium)
                        }
                        OutlinedButton(
                            modifier = Modifier.weight(1f),
                            onClick = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("Alarm DeepLink", "classalarm://alarm/tomorrow"))
                                Toast.makeText(context, "已复制明日闹钟链接：classalarm://alarm/tomorrow", Toast.LENGTH_SHORT).show()
                            }
                        ) {
                            Text("复制闹钟链接", style = MaterialTheme.typography.labelMedium)
                        }
                    }

                    OutlinedButton(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            val sample = "classalarm://ai?text=明天交作业提前3天提醒&auto=1"
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("Silent AI DeepLink", sample))
                            Toast.makeText(context, "已复制静默无界面执行模板链接", Toast.LENGTH_SHORT).show()
                        }
                    ) {
                        Text("复制静默执行链接模板（classalarm://ai?text=...&auto=1）", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }

        // 0. Schedule Background Customization Card
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "自定义课表背景",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    val hasPhoto = appData.settings.scheduleBgImagePath.isNotBlank()
                    Text(
                        text = if (hasPhoto) "当前已启用相册自定义背景图（也可在「课表」页右上角「换背景」切换渐变主题）"
                        else "从相册选择照片作为课表页背景，或在「课表」页右上角点「换背景」切换渐变色",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            modifier = Modifier.weight(1f),
                            onClick = {
                                bgPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            }
                        ) {
                            Text(if (hasPhoto) "更换相册背景图" else "从相册选择背景图")
                        }
                        if (hasPhoto) {
                            OutlinedButton(
                                onClick = {
                                    onClearBackgroundImage()
                                    Toast.makeText(context, "已恢复默认课表背景", Toast.LENGTH_SHORT).show()
                                }
                            ) {
                                Text("清除背景")
                            }
                        }
                    }
                    if (hasPhoto) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("背景柔和遮罩", style = MaterialTheme.typography.labelMedium)
                            Text("${(appData.settings.scheduleBgOverlayAlpha * 100).toInt()}%", style = MaterialTheme.typography.labelMedium)
                        }
                        Slider(
                            value = appData.settings.scheduleBgOverlayAlpha.coerceIn(0.05f, 0.85f),
                            onValueChange = onUpdateBackgroundOverlayAlpha,
                            valueRange = 0.05f..0.85f
                        )
                    }
                }
            }
        }

        // 1. DeepSeek / AI API Configuration Card (moved near top for easy access!)
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "DeepSeek / AI 接口自主接入",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    AiConfigQuickEditor(
                        config = appData.settings.aiConfig,
                        showApiKey = showApiKey,
                        onToggleShowApiKey = { showApiKey = !showApiKey },
                        onUpdate = onUpdateAiConfig,
                        isTesting = isTestingAi,
                        onTestConnection = onTestAiConnection
                    )
                    if (aiErrorMessage != null) {
                        Text(
                            text = aiErrorMessage,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall
                        )
                    } else if (aiStatusMessage != null) {
                        Text(
                            text = aiStatusMessage,
                            color = MaterialTheme.colorScheme.secondary,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        }

        // 2. Desktop Widget & Lock Screen Card (vivo / OriginOS Guide)
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "桌面小组件与锁屏显示（OriginOS 7 适配）",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "未解锁锁屏显示今明课数与临近日程",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "以静默公开卡片常驻锁屏和通知栏（不响铃不震动），亮屏免解锁即看今明课数、早课时间及提前 N 天考试/作业倒计时",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Switch(
                            checked = appData.settings.lockScreenCardEnabled,
                            onCheckedChange = { wantEnable ->
                                if (wantEnable && !LockScreenCardManager.hasNotificationPermission(context) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    onUpdateLockScreenCard(wantEnable)
                                }
                            }
                        )
                    }

                    HorizontalDivider()

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "桌面卡片显示每日 AI 励志名言",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "由内置 AI 结合当天课表与日程每天零点自动换一句（无网时自动用精选句兜底）",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Switch(
                            checked = appData.settings.dailyQuoteEnabled,
                            onCheckedChange = onUpdateDailyQuoteEnabled
                        )
                    }

                    if (appData.settings.dailyQuoteEnabled) {
                        val todayStr = LocalDate.now().toString()
                        val displayQuote = if (appData.settings.dailyQuoteDate == todayStr && appData.settings.dailyQuoteText.isNotBlank()) {
                            appData.settings.dailyQuoteText
                        } else {
                            AiAssistantEngine.fallbackQuoteForDate(LocalDate.now())
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "✨ 今日名言：$displayQuote",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                FilledTonalButton(
                                    enabled = !isRefreshingQuote,
                                    onClick = onRegenerateDailyQuote
                                ) {
                                    Text(if (isRefreshingQuote) "AI 正在撰写新名言..." else "立即让 AI 换一句")
                                }
                            }
                        }
                    }

                    HorizontalDivider()

                    Text(
                        text = "vivo OriginOS 7 使用小贴士：\n" +
                            "1. 桌面组件：长按或双指捏合桌面 → 原子组件/挂件 → 添加「课表闹钟 · 今明课表」，当有考试/作业进入提前 N 天窗口时会自动亮起倒计时条。\n" +
                            "2. 未解锁锁屏查看：点下方「通知与锁屏设置」→ 确认开启「锁屏显示」且显示完整内容。\n" +
                            "3. 每日零点自动刷新：点下方「自启动/后台权限」→ 开启「自启动」与「允许后台高耗电」，保证零点自动更新今明课数和倒计时天数。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilledTonalButton(
                            modifier = Modifier.weight(1f),
                            onClick = { SystemAlarmWriter.openNotificationSettings(context) }
                        ) {
                            Text("通知与锁屏设置")
                        }
                        OutlinedButton(
                            modifier = Modifier.weight(1f),
                            onClick = { SystemAlarmWriter.openAppDetailsSettings(context) }
                        ) {
                            Text("自启动/后台权限")
                        }
                    }

                    OutlinedButton(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            onRefreshSurfaces()
                            Toast.makeText(context, "已刷新桌面小组件与锁屏卡片", Toast.LENGTH_SHORT).show()
                        }
                    ) {
                        Text("立即刷新小组件和锁屏卡片")
                    }
                }
            }
        }

        // 2. Semester Settings
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "学期与周次设置",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )

                    val startDate = ScheduleEngine.parseLocalDate(appData.settings.semesterStartDate)
                    val curWeek = ScheduleEngine.getWeekNumber(LocalDate.now(), startDate)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("第 1 周周一日期", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                text = "${appData.settings.semesterStartDate}（当前算作第 $curWeek 周）",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        FilledTonalButton(
                            onClick = {
                                DatePickerDialog(
                                    context,
                                    { _, year, month, dayOfMonth ->
                                        val picked = LocalDate.of(year, month + 1, dayOfMonth)
                                        onUpdateSemesterStart(picked.toString())
                                    },
                                    startDate.year,
                                    startDate.monthValue - 1,
                                    startDate.dayOfMonth
                                ).show()
                            }
                        ) {
                            Text("选择日期")
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = totalWeeksInput,
                            onValueChange = {
                                totalWeeksInput = it.filter(Char::isDigit)
                                totalWeeksInput.toIntOrNull()?.let { w ->
                                    if (w in 1..30) onUpdateTotalWeeks(w)
                                }
                            },
                            label = { Text("本学期总周数") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // 3. System Alarm Behavior
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "系统闹钟写入行为",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("尝试静默写入（跳过时钟界面）", style = MaterialTheme.typography.bodyLarge)
                            Text(
                                text = "关闭时每次会跳转到系统时钟确认（OriginOS 最稳）；开启后可尝试一键静默批量写入",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Switch(
                            checked = appData.settings.silentAlarmMode,
                            onCheckedChange = onUpdateSilentAlarmMode
                        )
                    }

                    OutlinedButton(
                        onClick = {
                            onClearWrittenMarks()
                            Toast.makeText(context, "已清空「已写入」状态标记", Toast.LENGTH_SHORT).show()
                        }
                    ) {
                        Text("重置闹钟「已写入」标记")
                    }
                }
            }
        }

        // 4. Section Times Editor
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "作息时间表（点击可修改）",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        TextButton(onClick = {
                            onResetSectionTimes()
                            Toast.makeText(context, "已恢复长安校区默认作息时间", Toast.LENGTH_SHORT).show()
                        }) {
                            Text("长安校区默认")
                        }
                    }

                    appData.settings.sectionTimes.forEach { st ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 2.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "第 ${st.section} 节",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                            TextButton(onClick = { editingSection = st }) {
                                Text("${st.startTime} - ${st.endTime}")
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }

    editingSection?.let { st ->
        SectionTimeEditDialog(
            sectionTime = st,
            onDismiss = { editingSection = null },
            onSave = { start, end ->
                onUpdateSectionTime(st.section, start, end)
                editingSection = null
            }
        )
    }
}

@Composable
private fun SectionTimeEditDialog(
    sectionTime: SectionTime,
    onDismiss: () -> Unit,
    onSave: (String, String) -> Unit
) {
    var start by remember { mutableStateOf(sectionTime.startTime) }
    var end by remember { mutableStateOf(sectionTime.endTime) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("修改第 ${sectionTime.section} 节时间") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = start,
                    onValueChange = { start = it; error = null },
                    label = { Text("上课时间 (如 08:00)") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = end,
                    onValueChange = { end = it; error = null },
                    label = { Text("下课时间 (如 08:45)") },
                    singleLine = true
                )
                if (error != null) {
                    Text(error!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val parsedStart = ScheduleEngine.parseLocalTime(start)
                    val parsedEnd = ScheduleEngine.parseLocalTime(end)
                    if (parsedStart == null || parsedEnd == null) {
                        error = "时间格式不正确，请使用 HH:mm（例如 08:00）"
                    } else {
                        onSave(
                            ScheduleEngine.formatTime(parsedStart),
                            ScheduleEngine.formatTime(parsedEnd)
                        )
                    }
                }
            ) {
                Text("保存")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )
}
