package com.classalarm.app.ui.screens

import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.classalarm.app.data.AppData
import com.classalarm.app.data.Course
import com.classalarm.app.data.WeekType
import com.classalarm.app.data.dayOfWeekLabel
import com.classalarm.app.domain.ScheduleEngine
import com.classalarm.app.ui.components.CourseEditDialog
import java.time.LocalDate

@Composable
fun ScheduleTab(
    appData: AppData,
    onUpsertCourse: (Course) -> Unit,
    onDeleteCourse: (String) -> Unit
) {
    val today = remember { LocalDate.now() }
    val semesterStart = remember(appData.settings.semesterStartDate) {
        ScheduleEngine.parseLocalDate(appData.settings.semesterStartDate, today)
    }
    val currentWeek = remember(today, semesterStart) {
        ScheduleEngine.getWeekNumber(today, semesterStart).coerceIn(1, appData.settings.totalWeeks)
    }

    var viewingWeek by remember(currentWeek) { mutableIntStateOf(currentWeek) }
    var showAllCourses by remember { mutableStateOf(false) }
    var editingCourse by remember { mutableStateOf<Course?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }
    var addDefaultDay by remember { mutableIntStateOf(today.dayOfWeek.value) }

    val weekCoursesMap = remember(appData, viewingWeek, showAllCourses) {
        if (showAllCourses) {
            (1..7).associateWith { dow ->
                appData.courses
                    .filter { it.dayOfWeek == dow }
                    .sortedBy { it.startSection }
            }
        } else {
            ScheduleEngine.getCoursesForWeek(appData, viewingWeek)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top Week switcher bar
            Surface(
                tonalElevation = 2.dp,
                color = MaterialTheme.colorScheme.surface
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { if (viewingWeek > 1) viewingWeek-- },
                            enabled = !showAllCourses && viewingWeek > 1
                        ) {
                            Icon(Icons.Default.ChevronLeft, contentDescription = "上一周")
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = if (showAllCourses) "全部课程（共${appData.courses.size}门）"
                                else "第 $viewingWeek 周 · ${if (viewingWeek % 2 == 1) "单周" else "双周"}",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            if (!showAllCourses && viewingWeek == currentWeek) {
                                Text(
                                    text = "本周",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        IconButton(
                            onClick = { if (viewingWeek < appData.settings.totalWeeks) viewingWeek++ },
                            enabled = !showAllCourses && viewingWeek < appData.settings.totalWeeks
                        ) {
                            Icon(Icons.Default.ChevronRight, contentDescription = "下一周")
                        }
                    }

                    Row {
                        if (!showAllCourses && viewingWeek != currentWeek) {
                            TextButton(onClick = { viewingWeek = currentWeek }) {
                                Text("回本周")
                            }
                        }
                        TextButton(onClick = { showAllCourses = !showAllCourses }) {
                            Text(if (showAllCourses) "按周查看" else "看全部")
                        }
                    }
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp, 12.dp, 16.dp, 88.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                for (dow in 1..7) {
                    val dayCourses = weekCoursesMap[dow].orEmpty()
                    val isToday = !showAllCourses && viewingWeek == currentWeek && dow == today.dayOfWeek.value
                    item(key = "day_$dow") {
                        DayScheduleCard(
                            dayOfWeek = dow,
                            isToday = isToday,
                            courses = dayCourses,
                            appData = appData,
                            onAddForDay = {
                                addDefaultDay = dow
                                showAddDialog = true
                            },
                            onClickCourse = { editingCourse = it }
                        )
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = {
                addDefaultDay = today.dayOfWeek.value
                showAddDialog = true
            },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(18.dp)
        ) {
            Icon(Icons.Default.Add, contentDescription = "添加课程")
        }
    }

    if (showAddDialog) {
        CourseEditDialog(
            initialCourse = null,
            defaultDayOfWeek = addDefaultDay,
            onDismiss = { showAddDialog = false },
            onSave = { course ->
                onUpsertCourse(course)
                showAddDialog = false
            }
        )
    }

    editingCourse?.let { target ->
        CourseEditDialog(
            initialCourse = target,
            onDismiss = { editingCourse = null },
            onSave = { updated ->
                onUpsertCourse(updated)
                editingCourse = null
            },
            onDelete = { id ->
                onDeleteCourse(id)
                editingCourse = null
            }
        )
    }
}

@Composable
private fun DayScheduleCard(
    dayOfWeek: Int,
    isToday: Boolean,
    courses: List<Course>,
    appData: AppData,
    onAddForDay: () -> Unit,
    onClickCourse: (Course) -> Unit
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = dayOfWeekLabel(dayOfWeek),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (isToday) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                    )
                    if (isToday) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                text = "今天",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (courses.isEmpty()) "无课" else "${courses.size} 节",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                TextButton(onClick = onAddForDay) {
                    Text("+ 添加")
                }
            }

            if (courses.isNotEmpty()) {
                Spacer(modifier = Modifier.height(6.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    courses.forEachIndexed { index, course ->
                        val startT = ScheduleEngine.getSectionStartTime(appData.settings.sectionTimes, course.startSection)
                        val endT = ScheduleEngine.getSectionEndTime(appData.settings.sectionTimes, course.endSection)
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onClickCourse(course) },
                            shape = RoundedCornerShape(12.dp),
                            color = if (index == 0) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                            }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.width(66.dp)) {
                                    Text(
                                        text = ScheduleEngine.formatTime(startT),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = ScheduleEngine.formatTime(endT),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = course.name,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        if (index == 0) {
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = MaterialTheme.colorScheme.primary
                                            ) {
                                                Text(
                                                    text = "首节",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onPrimary,
                                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                                )
                                            }
                                        }
                                    }
                                    val weekTag = buildString {
                                        append("第${course.startSection}-${course.endSection}节")
                                        append(" · ${course.startWeek}-${course.endWeek}周")
                                        if (course.weekType != WeekType.ALL) append("(${course.weekType.label})")
                                        if (course.location.isNotBlank()) append(" · ${course.location}")
                                    }
                                    Text(
                                        text = weekTag,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
