package com.classalarm.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.classalarm.app.data.AppData
import com.classalarm.app.data.EventType
import com.classalarm.app.data.ReminderEvent
import com.classalarm.app.domain.ActiveEventAlert
import com.classalarm.app.domain.ScheduleEngine
import com.classalarm.app.ui.components.EventEditDialog
import java.time.LocalDate

@Composable
fun EventsTab(
    appData: AppData,
    onUpsertEvent: (ReminderEvent) -> Unit,
    onToggleCompleted: (String) -> Unit,
    onDeleteEvent: (String) -> Unit,
    onGoToAi: () -> Unit
) {
    val today = remember { LocalDate.now() }
    val allAlerts = remember(appData, today) { ScheduleEngine.getAllEventAlerts(appData, today) }
    val activeWindowAlerts = remember(allAlerts) { allAlerts.filter { it.isInReminderWindow } }

    // 0=待办, 1=作业, 2=考试, 3=比赛, 4=日常, 5=已完成
    var filterMode by remember { mutableIntStateOf(0) }
    var showAddDialog by remember { mutableStateOf(false) }
    var editingEvent by remember { mutableStateOf<ReminderEvent?>(null) }

    val visibleAlerts = remember(allAlerts, filterMode) {
        when (filterMode) {
            0 -> allAlerts.filterNot { it.event.isCompleted }
            1 -> allAlerts.filter { !it.event.isCompleted && it.event.type == EventType.HOMEWORK }
            2 -> allAlerts.filter { !it.event.isCompleted && it.event.type == EventType.EXAM }
            3 -> allAlerts.filter { !it.event.isCompleted && it.event.type == EventType.COMPETITION }
            4 -> allAlerts.filter { !it.event.isCompleted && it.event.type == EventType.OTHER }
            else -> allAlerts.filter { it.event.isCompleted }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp, 14.dp, 16.dp, 88.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Summary banner for Desktop & Lock-Screen active reminders
            item {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (activeWindowAlerts.isNotEmpty()) {
                            MaterialTheme.colorScheme.tertiaryContainer
                        } else {
                            MaterialTheme.colorScheme.surface
                        }
                    )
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
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Default.NotificationsActive,
                                    contentDescription = null,
                                    tint = if (activeWindowAlerts.isNotEmpty()) {
                                        MaterialTheme.colorScheme.onTertiaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.primary
                                    }
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (activeWindowAlerts.isNotEmpty()) {
                                        "正在桌面与锁屏提醒 ${activeWindowAlerts.size} 项日程"
                                    } else {
                                        "考试与作业倒计时提醒"
                                    },
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        Text(
                            text = if (activeWindowAlerts.isNotEmpty()) {
                                "进入「提前 N 天」倒计时窗口的日程会自动展示在桌面小组件和未解锁锁屏卡片上，完成后勾选即可消除提醒。"
                            } else {
                                "添加考试或作业提交日程并设置「提前 N 天」，到期前 N 天起会自动在桌面小组件与锁屏卡片上倒计时提醒你。"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        FilledTonalButton(onClick = onGoToAi) {
                            Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("对 AI 说一句话 / 发通知截图添加日程")
                        }
                    }
                }
            }

            // Filter chips
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val labels = listOf(
                        "待办 (${allAlerts.count { !it.event.isCompleted }})",
                        "作业",
                        "考试",
                        "比赛",
                        "日常",
                        "已完成 (${allAlerts.count { it.event.isCompleted }})"
                    )
                    labels.forEachIndexed { idx, label ->
                        FilterChip(
                            selected = filterMode == idx,
                            onClick = { filterMode = idx },
                            label = { Text(label) }
                        )
                    }
                }
            }

            if (visibleAlerts.isEmpty()) {
                item {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Text(
                            text = if (filterMode == 5) "暂无已完成的日程"
                            else "暂无此类日程，点击右下角 + 手动添加，或让「AI助手」帮你快速录入。",
                            modifier = Modifier.padding(18.dp),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                items(visibleAlerts, key = { it.event.id }) { alert ->
                    EventItemCard(
                        alert = alert,
                        onToggleCompleted = { onToggleCompleted(alert.event.id) },
                        onClick = { editingEvent = alert.event }
                    )
                }
            }
        }

        FloatingActionButton(
            onClick = { showAddDialog = true },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(18.dp)
        ) {
            Icon(Icons.Default.Add, contentDescription = "添加日程")
        }
    }

    if (showAddDialog) {
        EventEditDialog(
            initialEvent = null,
            onDismiss = { showAddDialog = false },
            onSave = { event ->
                onUpsertEvent(event)
                showAddDialog = false
            }
        )
    }

    editingEvent?.let { target ->
        EventEditDialog(
            initialEvent = target,
            onDismiss = { editingEvent = null },
            onSave = { updated ->
                onUpsertEvent(updated)
                editingEvent = null
            },
            onDelete = { id ->
                onDeleteEvent(id)
                editingEvent = null
            }
        )
    }
}

@Composable
private fun EventItemCard(
    alert: ActiveEventAlert,
    onToggleCompleted: () -> Unit,
    onClick: () -> Unit
) {
    val event = alert.event
    val badgeBg = when {
        event.isCompleted -> MaterialTheme.colorScheme.surfaceVariant
        alert.daysRemaining <= 1 -> MaterialTheme.colorScheme.errorContainer
        alert.isInReminderWindow -> MaterialTheme.colorScheme.tertiaryContainer
        else -> MaterialTheme.colorScheme.primaryContainer
    }
    val badgeText = when {
        event.isCompleted -> MaterialTheme.colorScheme.onSurfaceVariant
        alert.daysRemaining <= 1 -> MaterialTheme.colorScheme.onErrorContainer
        alert.isInReminderWindow -> MaterialTheme.colorScheme.onTertiaryContainer
        else -> MaterialTheme.colorScheme.onPrimaryContainer
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(
                checked = event.isCompleted,
                onCheckedChange = { onToggleCompleted() }
            )

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val (tagBg, tagFg) = when (event.type) {
                        EventType.EXAM -> MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer
                        EventType.HOMEWORK -> MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
                        EventType.COMPETITION -> MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer
                        EventType.OTHER -> MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
                    }
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = tagBg
                    ) {
                        Text(
                            text = event.type.label,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = tagFg,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }

                    Text(
                        text = event.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        textDecoration = if (event.isCompleted) TextDecoration.LineThrough else TextDecoration.None
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))

                val meta = buildString {
                    append(event.dueDate)
                    if (event.dueTime.isNotBlank()) append(" ${event.dueTime}")
                    if (event.location.isNotBlank()) append(" · ${event.location}")
                    append(" · 提前${event.remindDaysBefore}天提醒")
                }
                Text(
                    text = meta,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (alert.isInReminderWindow) {
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = "● 已在桌面小组件与锁屏提醒中",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.tertiary,
                        fontWeight = FontWeight.Medium
                    )
                }

                if (event.note.isNotBlank()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = event.note,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2
                    )
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = badgeBg
            ) {
                Text(
                    text = if (event.isCompleted) "已完成" else alert.countdownTag(),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = badgeText,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }
    }
}
