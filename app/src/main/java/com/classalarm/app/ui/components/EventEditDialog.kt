package com.classalarm.app.ui.components

import android.app.DatePickerDialog
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.classalarm.app.data.EventType
import com.classalarm.app.data.ReminderEvent
import com.classalarm.app.domain.ScheduleEngine
import java.time.LocalDate

@Composable
fun EventEditDialog(
    initialEvent: ReminderEvent?,
    defaultDueDate: String = LocalDate.now().plusDays(3).toString(),
    onDismiss: () -> Unit,
    onSave: (ReminderEvent) -> Unit,
    onDelete: ((String) -> Unit)? = null
) {
    val context = LocalContext.current

    var title by remember { mutableStateOf(initialEvent?.title.orEmpty()) }
    var type by remember { mutableStateOf(initialEvent?.type ?: EventType.HOMEWORK) }
    var dueDate by remember { mutableStateOf(initialEvent?.dueDate ?: defaultDueDate) }
    var dueTime by remember { mutableStateOf(initialEvent?.dueTime.orEmpty()) }
    var remindDays by remember { mutableStateOf((initialEvent?.remindDaysBefore ?: 3).toString()) }
    var location by remember { mutableStateOf(initialEvent?.location.orEmpty()) }
    var note by remember { mutableStateOf(initialEvent?.note.orEmpty()) }
    var errorText by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initialEvent == null) "添加考试 / 作业日程" else "编辑日程") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("日程类型", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    EventType.entries.forEach { et ->
                        FilterChip(
                            selected = type == et,
                            onClick = {
                                type = et
                                if (initialEvent == null) {
                                    remindDays = when (et) {
                                        EventType.EXAM -> "7"
                                        EventType.HOMEWORK -> "3"
                                        EventType.COMPETITION -> "14"
                                        EventType.OTHER -> "2"
                                    }
                                }
                            },
                            label = { Text(et.label) }
                        )
                    }
                }

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it; errorText = null },
                    label = {
                        Text(
                            when (type) {
                                EventType.EXAM -> "考试名称 *"
                                EventType.HOMEWORK -> "作业标题 *"
                                EventType.COMPETITION -> "比赛名称 *"
                                EventType.OTHER -> "日常事项标题 *"
                            }
                        )
                    },
                    placeholder = {
                        Text(
                            when (type) {
                                EventType.EXAM -> "如：高等数学期末考试"
                                EventType.HOMEWORK -> "如：软件工程实验三提交"
                                EventType.COMPETITION -> "如：全国大学生数学建模竞赛"
                                EventType.OTHER -> "如：社团例会 / 体检 / 团建"
                            }
                        )
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("截止 / 考试日期", style = MaterialTheme.typography.labelMedium)
                        Text(
                            text = dueDate,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    FilledTonalButton(
                        onClick = {
                            val current = ScheduleEngine.parseLocalDate(dueDate, LocalDate.now())
                            DatePickerDialog(
                                context,
                                { _, y, m, d ->
                                    dueDate = LocalDate.of(y, m + 1, d).toString()
                                },
                                current.year,
                                current.monthValue - 1,
                                current.dayOfMonth
                            ).show()
                        }
                    ) {
                        Text("选择日期")
                    }
                }

                OutlinedTextField(
                    value = dueTime,
                    onValueChange = { dueTime = it; errorText = null },
                    label = { Text("具体时间（选填，如 09:00 或 23:59）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text("提前几天在桌面与锁屏组件提醒", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(1, 3, 5, 7, 14).forEach { days ->
                        FilterChip(
                            selected = remindDays == days.toString(),
                            onClick = { remindDays = days.toString() },
                            label = { Text("提前${days}天") }
                        )
                    }
                }

                OutlinedTextField(
                    value = remindDays,
                    onValueChange = { remindDays = it.filter(Char::isDigit) },
                    label = { Text("自定义提前提醒天数 N") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = location,
                    onValueChange = { location = it },
                    label = {
                        Text(
                            when (type) {
                                EventType.EXAM -> "考场地点（选填）"
                                EventType.HOMEWORK -> "提交平台/地点（选填，如学习通）"
                                EventType.COMPETITION -> "赛场/线上平台（选填）"
                                EventType.OTHER -> "地点（选填）"
                            }
                        )
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("备注（选填）") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )

                if (errorText != null) {
                    Text(
                        text = errorText!!,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmedTitle = title.trim()
                    if (trimmedTitle.isEmpty()) {
                        errorText = "请填写标题"
                        return@Button
                    }
                    if (ScheduleEngine.parseLocalDateOrNull(dueDate) == null) {
                        errorText = "日期格式无效"
                        return@Button
                    }
                    val formattedTime = if (dueTime.isBlank()) {
                        ""
                    } else {
                        val parsed = ScheduleEngine.parseLocalTime(dueTime)
                        if (parsed == null) {
                            errorText = "时间格式请用 HH:mm（例如 09:00 或 23:59）"
                            return@Button
                        }
                        ScheduleEngine.formatTime(parsed)
                    }
                    val safeDays = (remindDays.toIntOrNull() ?: 3).coerceIn(0, 60)

                    val saved = (initialEvent ?: ReminderEvent(
                        title = trimmedTitle,
                        dueDate = dueDate
                    )).copy(
                        title = trimmedTitle,
                        type = type,
                        dueDate = dueDate,
                        dueTime = formattedTime,
                        remindDaysBefore = safeDays,
                        location = location.trim(),
                        note = note.trim()
                    )
                    onSave(saved)
                }
            ) {
                Text("保存")
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (initialEvent != null && onDelete != null) {
                    TextButton(onClick = { onDelete(initialEvent.id) }) {
                        Text("删除", color = MaterialTheme.colorScheme.error)
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text("取消")
                }
            }
        }
    )
}
