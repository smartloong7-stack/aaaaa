package com.classalarm.app.ui.components

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.classalarm.app.data.Course
import com.classalarm.app.data.WeekType
import com.classalarm.app.data.dayOfWeekLabel

@Composable
fun CourseEditDialog(
    initialCourse: Course?,
    defaultDayOfWeek: Int = 1,
    onDismiss: () -> Unit,
    onSave: (Course) -> Unit,
    onDelete: ((String) -> Unit)? = null
) {
    var name by remember { mutableStateOf(initialCourse?.name.orEmpty()) }
    var dayOfWeek by remember { mutableIntStateOf(initialCourse?.dayOfWeek ?: defaultDayOfWeek) }
    var startSection by remember { mutableStateOf((initialCourse?.startSection ?: 1).toString()) }
    var endSection by remember { mutableStateOf((initialCourse?.endSection ?: 2).toString()) }
    var startWeek by remember { mutableStateOf((initialCourse?.startWeek ?: 1).toString()) }
    var endWeek by remember { mutableStateOf((initialCourse?.endWeek ?: 16).toString()) }
    var weekType by remember { mutableStateOf(initialCourse?.weekType ?: WeekType.ALL) }
    var location by remember { mutableStateOf(initialCourse?.location.orEmpty()) }
    var teacher by remember { mutableStateOf(initialCourse?.teacher.orEmpty()) }
    var errorText by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initialCourse == null) "添加课程" else "编辑课程") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; errorText = null },
                    label = { Text("课程名称 *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text("上课星期", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    for (d in 1..7) {
                        FilterChip(
                            selected = dayOfWeek == d,
                            onClick = { dayOfWeek = d },
                            label = { Text(dayOfWeekLabel(d)) }
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = startSection,
                        onValueChange = { startSection = it.filter(Char::isDigit) },
                        label = { Text("开始节次") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = endSection,
                        onValueChange = { endSection = it.filter(Char::isDigit) },
                        label = { Text("结束节次") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = startWeek,
                        onValueChange = { startWeek = it.filter(Char::isDigit) },
                        label = { Text("起始周") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = endWeek,
                        onValueChange = { endWeek = it.filter(Char::isDigit) },
                        label = { Text("结束周") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                Text("单双周", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    WeekType.entries.forEach { wt ->
                        FilterChip(
                            selected = weekType == wt,
                            onClick = { weekType = wt },
                            label = { Text(wt.label) }
                        )
                    }
                }

                OutlinedTextField(
                    value = location,
                    onValueChange = { location = it },
                    label = { Text("教室地点（选填）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = teacher,
                    onValueChange = { teacher = it },
                    label = { Text("任课教师（选填）") },
                    singleLine = true,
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
                    val trimmedName = name.trim()
                    if (trimmedName.isEmpty()) {
                        errorText = "请填写课程名称"
                        return@Button
                    }
                    val sSec = startSection.toIntOrNull()?.coerceIn(1, 16) ?: 1
                    val eSec = (endSection.toIntOrNull() ?: sSec).coerceIn(sSec, 16)
                    val sWeek = startWeek.toIntOrNull()?.coerceIn(1, 30) ?: 1
                    val eWeek = (endWeek.toIntOrNull() ?: 16).coerceIn(sWeek, 30)

                    val saved = (initialCourse ?: Course(
                        name = trimmedName,
                        dayOfWeek = dayOfWeek,
                        startSection = sSec,
                        endSection = eSec
                    )).copy(
                        name = trimmedName,
                        dayOfWeek = dayOfWeek,
                        startSection = sSec,
                        endSection = eSec,
                        startWeek = sWeek,
                        endWeek = eWeek,
                        weekType = weekType,
                        location = location.trim(),
                        teacher = teacher.trim()
                    )
                    onSave(saved)
                }
            ) {
                Text("保存")
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (initialCourse != null && onDelete != null) {
                    TextButton(onClick = { onDelete(initialCourse.id) }) {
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
