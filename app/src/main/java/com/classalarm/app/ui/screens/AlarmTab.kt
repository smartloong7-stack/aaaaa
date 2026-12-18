package com.classalarm.app.ui.screens

import android.widget.Toast
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessAlarm
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AlarmOn
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.classalarm.app.alarm.AutoAlarmScheduler
import com.classalarm.app.alarm.SystemAlarmWriter
import com.classalarm.app.data.AppData
import com.classalarm.app.data.dayOfWeekLabel
import com.classalarm.app.domain.AlarmPlan
import com.classalarm.app.domain.ScheduleEngine
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@Composable
fun AlarmTab(
    appData: AppData,
    onAutoAlarmToggle: (Boolean) -> Unit,
    onMorningOnlyToggle: (Boolean) -> Unit,
    onLeadMinutesChange: (Int) -> Unit,
    onAlarmWritten: (String) -> Unit,
    onGoToAi: () -> Unit,
    onGoToEvents: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val today = remember { LocalDate.now() }
    val tomorrow = remember { today.plusDays(1) }

    val semesterStart = remember(appData.settings.semesterStartDate) {
        ScheduleEngine.parseLocalDate(appData.settings.semesterStartDate, today)
    }
    val currentWeek = remember(today, semesterStart) {
        ScheduleEngine.getWeekNumber(today, semesterStart).coerceIn(1, appData.settings.totalWeeks)
    }

    var selectedWeek by remember(currentWeek) { mutableIntStateOf(currentWeek) }
    var repeatWeekly by remember { mutableStateOf(false) }

    val todaySummary = remember(appData, today) { ScheduleEngine.getDaySummary(appData, today) }
    val tomorrowSummary = remember(appData, tomorrow) { ScheduleEngine.getDaySummary(appData, tomorrow) }
    val nextAutoAlarm = remember(appData) { ScheduleEngine.findNextAutoAlarm(appData) }
    val weekPlans = remember(appData, selectedWeek) { ScheduleEngine.buildWeekAlarmPlans(appData, selectedWeek) }
    val activeAlerts = remember(appData, today) { ScheduleEngine.getActiveReminderWindowEvents(appData, today) }

    val dateFormatter = remember { DateTimeFormatter.ofPattern("M月d日") }
    val canExactAlarm = remember { AutoAlarmScheduler.canScheduleExactAlarms(context) }
    val canFullScreen = remember { AutoAlarmScheduler.canUseFullScreenIntent(context) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Today & Tomorrow summary card
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "今明课表概览",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                text = if (todaySummary.inSemester) {
                                    "第${todaySummary.weekNumber}周 · ${if (todaySummary.weekNumber % 2 == 1) "单周" else "双周"}"
                                } else "假期/未开学",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        DayCountBox(
                            modifier = Modifier.weight(1f),
                            title = "今天 · ${dayOfWeekLabel(today.dayOfWeek.value)}",
                            count = todaySummary.courses.size,
                            subtitle = todaySummary.firstCourse?.let {
                                "早课 ${ScheduleEngine.formatTime(todaySummary.firstClassStartTime!!)} ${it.name}"
                            } ?: "今天没课",
                            isPrimary = true
                        )
                        DayCountBox(
                            modifier = Modifier.weight(1f),
                            title = "明天 · ${dayOfWeekLabel(tomorrow.dayOfWeek.value)}",
                            count = tomorrowSummary.courses.size,
                            subtitle = tomorrowSummary.firstCourse?.let {
                                "早课 ${ScheduleEngine.formatTime(tomorrowSummary.firstClassStartTime!!)} ${it.name}"
                            } ?: "明天没课",
                            isPrimary = false
                        )
                    }
                }
            }
        }

        // Active N-day exam / homework / competition countdown banner
        if (activeAlerts.isNotEmpty()) {
            item {
                Card(
                    modifier = Modifier.clickable(onClick = onGoToEvents),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Default.NotificationsActive,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "临近日程提醒（${activeAlerts.size}项）",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer
                                )
                            }
                            Text(
                                text = "查看全部 >",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                        }
                        activeAlerts.take(3).forEach { alert ->
                            val timePart = if (alert.event.dueTime.isNotBlank()) " ${alert.event.dueTime}" else ""
                            Text(
                                text = "📌 ${alert.countdownTag()} · [${alert.event.type.label}] ${alert.event.title} (${ScheduleEngine.formatShortDate(alert.dueDate)}$timePart)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                        }
                    }
                }
            }
        }

        // Empty state shortcut if no courses yet
        if (appData.courses.isEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "还没有导入课表",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = "去「AI助手」发课表截图或文字指令导入，保存瞬间就会自动为你设好早起闹钟，无需再点任何按钮！",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Button(onClick = onGoToAi) {
                            Text("去 AI 助手导入课表")
                        }
                    }
                }
            }
        }

        // 2. ZERO-CLICK Automatic Morning Wake-up Alarm Card (Core Feature!)
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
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
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                Icons.Default.AlarmOn,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Column {
                                Text(
                                    text = "全自动早起闹钟（免点击）",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "导入或修改课表即自动设好，单双周自动跳过无课日",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Switch(
                            checked = appData.settings.autoAlarmEnabled,
                            onCheckedChange = { enabled ->
                                onAutoAlarmToggle(enabled)
                                Toast.makeText(
                                    context,
                                    if (enabled) "已开启全自动早起闹钟" else "已暂停自动早起闹钟",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        )
                    }

                    // Morning-only wake-up alarm condition switch
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "仅上午有课或上午日程时设闹钟",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "12:00 前有早课，或有明确设为上午时间的考试/比赛/日程时自动响铃；仅下午有课自动跳过",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Switch(
                            checked = appData.settings.morningOnlyAlarm,
                            onCheckedChange = onMorningOnlyToggle
                        )
                    }

                    // Lead time quick adjuster (changes immediately re-schedule system alarm!)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "第一节课前提前叫醒",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = { onLeadMinutesChange(appData.settings.leadMinutes - 5) },
                                enabled = appData.settings.leadMinutes > 0
                            ) {
                                Icon(Icons.Default.Remove, contentDescription = "减少5分钟")
                            }
                            Text(
                                text = "${appData.settings.leadMinutes} 分钟",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            IconButton(
                                onClick = { onLeadMinutesChange(appData.settings.leadMinutes + 5) },
                                enabled = appData.settings.leadMinutes < 180
                            ) {
                                Icon(Icons.Default.Add, contentDescription = "增加5分钟")
                            }
                        }
                    }

                    if (!appData.settings.autoAlarmEnabled) {
                        Text(
                            text = "自动早起闹钟已关闭，打开上方开关即可按课表自动定时响铃。",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else if (nextAutoAlarm != null) {
                        val plan = nextAutoAlarm.plan
                        val dayRel = when (plan.date) {
                            today -> "今天"
                            tomorrow -> "明天"
                            today.plusDays(2) -> "后天"
                            else -> plan.date.format(dateFormatter)
                        }
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surface
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            Icons.Default.CheckCircle,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.secondary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = "已自动设好下次响铃（无需再点任何按钮）",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.secondary,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = ScheduleEngine.formatTime(plan.alarmTime),
                                        style = MaterialTheme.typography.headlineLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = "$dayRel（${plan.date.format(dateFormatter)} ${dayOfWeekLabel(plan.dayOfWeek)}）· [${plan.sourceTag}] ${plan.title}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Text(
                                        text = "${ScheduleEngine.formatTime(plan.classStartTime)} 开始" +
                                            if (plan.location.isNotBlank()) " · ${plan.location}" else "",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilledTonalButton(
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    AutoAlarmScheduler.scheduleTestRingInSeconds(context, 5)
                                        .onSuccess {
                                            Toast.makeText(
                                                context,
                                                "已预约 5 秒后响铃测试（现在可锁屏测试亮屏响铃！）",
                                                Toast.LENGTH_LONG
                                            ).show()
                                        }
                                        .onFailure { err ->
                                            Toast.makeText(context, err.message, Toast.LENGTH_LONG).show()
                                        }
                                }
                            ) {
                                Icon(Icons.Default.AccessAlarm, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("5秒试响测试")
                            }

                            OutlinedButton(
                                onClick = {
                                    SystemAlarmWriter.openAppDetailsSettings(context)
                                }
                            ) {
                                Text("自启动权限")
                            }
                        }

                        if (!canExactAlarm || !canFullScreen) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (!canExactAlarm) {
                                    OutlinedButton(
                                        modifier = Modifier.weight(1f),
                                        onClick = { AutoAlarmScheduler.openExactAlarmSettings(context) }
                                    ) {
                                        Text("授予精准闹钟权限")
                                    }
                                }
                                if (!canFullScreen) {
                                    OutlinedButton(
                                        modifier = Modifier.weight(1f),
                                        onClick = { AutoAlarmScheduler.openFullScreenIntentSettings(context) }
                                    ) {
                                        Text("开启锁屏全屏响铃")
                                    }
                                }
                            }
                        }
                    } else {
                        Text(
                            text = if (appData.settings.morningOnlyAlarm) {
                                "未来 30 天内暂无上午（12:00 前）课程，已自动跳过闹钟。"
                            } else {
                                "未来 30 天内暂无需要早起的课程安排。"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // 3. Weekly schedule wake-up preview & optional manual sync to vivo System Clock
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "本周早起闹钟预览",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = { if (selectedWeek > 1) selectedWeek-- },
                                enabled = selectedWeek > 1
                            ) {
                                Icon(Icons.Default.ChevronLeft, contentDescription = "上一周")
                            }
                            Text(
                                text = "第${selectedWeek}周${if (selectedWeek % 2 == 1) "(单)" else "(双)"}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            IconButton(
                                onClick = { if (selectedWeek < appData.settings.totalWeeks) selectedWeek++ },
                                enabled = selectedWeek < appData.settings.totalWeeks
                            ) {
                                Icon(Icons.Default.ChevronRight, contentDescription = "下一周")
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilterChip(
                            selected = !repeatWeekly,
                            onClick = { repeatWeekly = false },
                            label = { Text("单次（单双周）") }
                        )
                        FilterChip(
                            selected = repeatWeekly,
                            onClick = { repeatWeekly = true },
                            label = { Text("按星期循环") }
                        )
                        Spacer(modifier = Modifier.weight(1f))
                        OutlinedButton(
                            onClick = {
                                SystemAlarmWriter.openSystemClock(context).onFailure {
                                    Toast.makeText(context, "无法打开系统时钟", Toast.LENGTH_SHORT).show()
                                }
                            },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Icon(Icons.Default.OpenInNew, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("系统时钟", style = MaterialTheme.typography.labelMedium)
                        }
                    }

                    if (weekPlans.isNotEmpty() && appData.settings.silentAlarmMode) {
                        Spacer(modifier = Modifier.height(6.dp))
                        FilledTonalButton(
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                scope.launch {
                                    var count = 0
                                    for (plan in weekPlans) {
                                        val res = SystemAlarmWriter.writeAlarm(
                                            context = context,
                                            plan = plan,
                                            repeatWeekly = repeatWeekly,
                                            skipUi = true
                                        )
                                        if (res.isSuccess) {
                                            onAlarmWritten(plan.key)
                                            count++
                                        }
                                        delay(450)
                                    }
                                    Toast.makeText(
                                        context,
                                        "已尝试静默写入 $count 个闹钟到系统时钟",
                                        Toast.LENGTH_LONG
                                    ).show()
                                }
                            }
                        ) {
                            Text("备用：静默批量写入 vivo 系统时钟")
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "上方「全自动早起闹钟」已按此表自动接管响铃；如需额外在 vivo 自带时钟里留备份，可点击右侧按钮手动写入。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        if (weekPlans.isEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Text(
                        text = "第 $selectedWeek 周暂无课程安排",
                        modifier = Modifier.padding(16.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            items(weekPlans, key = { it.key }) { plan ->
                WeekAlarmPlanRow(
                    plan = plan,
                    dateText = plan.date.format(dateFormatter),
                    isAutoActive = appData.settings.autoAlarmEnabled && nextAutoAlarm?.plan?.key == plan.key,
                    onWrite = {
                        SystemAlarmWriter.writeAlarm(
                            context = context,
                            plan = plan,
                            repeatWeekly = repeatWeekly,
                            skipUi = appData.settings.silentAlarmMode
                        ).onSuccess {
                            onAlarmWritten(plan.key)
                            Toast.makeText(
                                context,
                                "已写入 vivo 系统时钟：${dayOfWeekLabel(plan.dayOfWeek)} ${ScheduleEngine.formatTime(plan.alarmTime)}",
                                Toast.LENGTH_SHORT
                            ).show()
                        }.onFailure { err ->
                            Toast.makeText(context, err.message, Toast.LENGTH_LONG).show()
                        }
                    }
                )
            }
        }

        item { Spacer(modifier = Modifier.height(12.dp)) }
    }
}

@Composable
private fun DayCountBox(
    modifier: Modifier = Modifier,
    title: String,
    count: Int,
    subtitle: String,
    isPrimary: Boolean
) {
    val bg = if (isPrimary) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
    } else {
        MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f)
    }
    val accent = if (isPrimary) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.secondary
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = bg
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "$count 节课",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = accent
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun WeekAlarmPlanRow(
    plan: AlarmPlan,
    dateText: String,
    isAutoActive: Boolean,
    onWrite: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = ScheduleEngine.formatTime(plan.alarmTime),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "${dayOfWeekLabel(plan.dayOfWeek)} ($dateText)",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (isAutoActive) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer
                        ) {
                            Text(
                                text = "下次自动响",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "[${plan.sourceTag}] ${ScheduleEngine.formatTime(plan.classStartTime)} · ${plan.title}" +
                        if (plan.location.isNotBlank()) " · ${plan.location}" else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            if (plan.isWritten) {
                OutlinedButton(onClick = onWrite) {
                    Icon(
                        Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("已同步")
                }
            } else {
                OutlinedButton(onClick = onWrite) {
                    Text("同步时钟")
                }
            }
        }
    }
}
