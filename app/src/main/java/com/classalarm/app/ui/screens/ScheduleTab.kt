package com.classalarm.app.ui.screens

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.classalarm.app.data.AppData
import com.classalarm.app.data.Course
import com.classalarm.app.data.EventType
import com.classalarm.app.data.ReminderEvent
import com.classalarm.app.data.WeekType
import com.classalarm.app.data.dayOfWeekLabel
import com.classalarm.app.domain.ActiveEventAlert
import com.classalarm.app.domain.ScheduleEngine
import com.classalarm.app.ui.components.CourseEditDialog
import com.classalarm.app.ui.components.EventEditDialog
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters

@Composable
fun ScheduleTab(
    appData: AppData,
    onUpsertCourse: (Course) -> Unit,
    onDeleteCourse: (String) -> Unit,
    onUpsertEvent: (ReminderEvent) -> Unit,
    onToggleEventCompleted: (String) -> Unit,
    onDeleteEvent: (String) -> Unit
) {
    val today = remember { LocalDate.now() }
    var selectedDate by remember { mutableStateOf(today) }

    var editingCourse by remember { mutableStateOf<Course?>(null) }
    var showAddCourseDialog by remember { mutableStateOf(false) }

    var editingEvent by remember { mutableStateOf<ReminderEvent?>(null) }
    var showAddEventDialog by remember { mutableStateOf(false) }

    val daySummary = remember(appData, selectedDate) {
        ScheduleEngine.getDaySummary(appData, selectedDate)
    }

    // Events due on the selected date
    val dayEvents = remember(appData, selectedDate) {
        val targetIso = selectedDate.toString()
        appData.events
            .filter { it.dueDate == targetIso }
            .sortedWith(compareBy<ReminderEvent> { it.isCompleted }.thenBy { it.dueTime.ifBlank { "23:59" } })
    }

    // When viewing today, also show upcoming events that are already inside their N-day reminder window (excluding today's already listed above)
    val upcomingWindowAlerts = remember(appData, selectedDate, today) {
        if (selectedDate != today) {
            emptyList()
        } else {
            ScheduleEngine.getActiveReminderWindowEvents(appData, today)
                .filter { it.daysRemaining > 0L }
        }
    }

    val dateTitleFormatter = remember { DateTimeFormatter.ofPattern("M月d日") }
    val weekMonday = remember(selectedDate) {
        selectedDate.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Compact date switcher bar (defaults to Today)
        Surface(
            tonalElevation = 2.dp,
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { selectedDate = selectedDate.minusDays(1) }) {
                            Icon(Icons.Default.ChevronLeft, contentDescription = "前一天")
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            val relativeTag = when (selectedDate) {
                                today -> "今天"
                                today.plusDays(1) -> "明天"
                                today.minusDays(1) -> "昨天"
                                else -> ""
                            }
                            Text(
                                text = buildString {
                                    append(selectedDate.format(dateTitleFormatter))
                                    append(" ")
                                    append(dayOfWeekLabel(selectedDate.dayOfWeek.value))
                                    if (relativeTag.isNotEmpty()) append(" · $relativeTag")
                                },
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (daySummary.inSemester) {
                                    "第${daySummary.weekNumber}周 · ${if (daySummary.weekNumber % 2 == 1) "单周" else "双周"}"
                                } else if (daySummary.weekNumber <= 0) {
                                    "尚未开学"
                                } else {
                                    "学期外日期"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        IconButton(onClick = { selectedDate = selectedDate.plusDays(1) }) {
                            Icon(Icons.Default.ChevronRight, contentDescription = "后一天")
                        }
                    }

                    if (selectedDate != today) {
                        TextButton(onClick = { selectedDate = today }) {
                            Text("回今天")
                        }
                    }
                }

                // Quick Mon-Sun day selector strip for the selected week
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    for (offset in 0..6) {
                        val date = weekMonday.plusDays(offset.toLong())
                        val isSelected = date == selectedDate
                        val isTodayCell = date == today
                        val shortName = listOf("一", "二", "三", "四", "五", "六", "日")[offset]
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .clickable { selectedDate = date },
                            shape = RoundedCornerShape(10.dp),
                            color = when {
                                isSelected -> MaterialTheme.colorScheme.primary
                                isTodayCell -> MaterialTheme.colorScheme.primaryContainer
                                else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                            }
                        ) {
                            Column(
                                modifier = Modifier.padding(vertical = 6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = shortName,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = when {
                                        isSelected -> MaterialTheme.colorScheme.onPrimary
                                        isTodayCell -> MaterialTheme.colorScheme.onPrimaryContainer
                                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                                Text(
                                    text = "${date.dayOfMonth}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = when {
                                        isSelected -> MaterialTheme.colorScheme.onPrimary
                                        isTodayCell -> MaterialTheme.colorScheme.onPrimaryContainer
                                        else -> MaterialTheme.colorScheme.onSurface
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }

        // Single-day content: ONLY the selected day's courses and events
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp, 14.dp, 16.dp, 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Section 1: Today's / Selected Day's Courses
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (selectedDate == today) "今日课表（${daySummary.courses.size} 节）"
                        else "当天课表（${daySummary.courses.size} 节）",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    TextButton(onClick = { showAddCourseDialog = true }) {
                        Text("+ 添加课程")
                    }
                }
            }

            if (daySummary.courses.isEmpty()) {
                item {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Text(
                            text = if (selectedDate == today) "今天没有课程安排，好好放松或复习吧！"
                            else "当天没有课程安排",
                            modifier = Modifier.padding(16.dp),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                items(
                    items = daySummary.courses.withIndex().toList(),
                    key = { "course_${it.value.id}" }
                ) { (index, course) ->
                    val startT = ScheduleEngine.getSectionStartTime(appData.settings.sectionTimes, course.startSection)
                    val endT = ScheduleEngine.getSectionEndTime(appData.settings.sectionTimes, course.endSection)

                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { editingCourse = course },
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = if (index == 0) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                            } else {
                                MaterialTheme.colorScheme.surface
                            }
                        )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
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
                                        fontWeight = FontWeight.Bold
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
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                            )
                                        }
                                    }
                                }
                                Spacer(modifier = Modifier.height(3.dp))
                                val detail = buildString {
                                    append("第${course.startSection}-${course.endSection}节")
                                    append(" · ${course.startWeek}-${course.endWeek}周")
                                    if (course.weekType != WeekType.ALL) append("(${course.weekType.label})")
                                    if (course.location.isNotBlank()) append(" · ${course.location}")
                                    if (course.teacher.isNotBlank()) append(" · ${course.teacher}")
                                }
                                Text(
                                    text = detail,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            // Section 2: Selected Day's Events
            item {
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (selectedDate == today) "今日日程（${dayEvents.size} 项）"
                        else "当天日程（${dayEvents.size} 项）",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    TextButton(onClick = { showAddEventDialog = true }) {
                        Text("+ 添加日程")
                    }
                }
            }

            if (dayEvents.isEmpty()) {
                item {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Text(
                            text = if (selectedDate == today) "今天没有截止的考试或作业日程"
                            else "当天没有考试或作业日程",
                            modifier = Modifier.padding(16.dp),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                items(dayEvents, key = { "event_${it.id}" }) { event ->
                    DayEventRowCard(
                        event = event,
                        badgeText = if (event.isCompleted) "已完成" else if (selectedDate == today) "就在今天" else "当天截止",
                        isHighlight = !event.isCompleted && selectedDate == today,
                        onToggleCompleted = { onToggleEventCompleted(event.id) },
                        onClick = { editingEvent = event }
                    )
                }
            }

            // Section 3: When viewing Today, also surface active N-day countdown reminders
            if (upcomingWindowAlerts.isNotEmpty()) {
                item {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "临近考试 / 作业倒计时（${upcomingWindowAlerts.size} 项）",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                }
                items(upcomingWindowAlerts, key = { "upcoming_${it.event.id}" }) { alert: ActiveEventAlert ->
                    DayEventRowCard(
                        event = alert.event,
                        badgeText = alert.countdownTag(),
                        isHighlight = true,
                        onToggleCompleted = { onToggleEventCompleted(alert.event.id) },
                        onClick = { editingEvent = alert.event }
                    )
                }
            }
        }
    }

    if (showAddCourseDialog) {
        CourseEditDialog(
            initialCourse = null,
            defaultDayOfWeek = selectedDate.dayOfWeek.value,
            onDismiss = { showAddCourseDialog = false },
            onSave = { course ->
                onUpsertCourse(course)
                showAddCourseDialog = false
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

    if (showAddEventDialog) {
        EventEditDialog(
            initialEvent = null,
            defaultDueDate = selectedDate.toString(),
            onDismiss = { showAddEventDialog = false },
            onSave = { created ->
                onUpsertEvent(created)
                showAddEventDialog = false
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
private fun DayEventRowCard(
    event: ReminderEvent,
    badgeText: String,
    isHighlight: Boolean,
    onToggleCompleted: () -> Unit,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 10.dp),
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
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = if (event.type == EventType.EXAM) {
                            MaterialTheme.colorScheme.errorContainer
                        } else {
                            MaterialTheme.colorScheme.secondaryContainer
                        }
                    ) {
                        Text(
                            text = event.type.label,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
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

                Spacer(modifier = Modifier.height(2.dp))
                val meta = buildString {
                    append(event.dueDate)
                    if (event.dueTime.isNotBlank()) append(" ${event.dueTime}")
                    if (event.location.isNotBlank()) append(" · ${event.location}")
                }
                Text(
                    text = meta,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.width(6.dp))

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = when {
                    event.isCompleted -> MaterialTheme.colorScheme.surfaceVariant
                    isHighlight -> MaterialTheme.colorScheme.tertiaryContainer
                    else -> MaterialTheme.colorScheme.primaryContainer
                }
            ) {
                Text(
                    text = badgeText,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = when {
                        event.isCompleted -> MaterialTheme.colorScheme.onSurfaceVariant
                        isHighlight -> MaterialTheme.colorScheme.onTertiaryContainer
                        else -> MaterialTheme.colorScheme.onPrimaryContainer
                    },
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                )
            }
        }
    }
}
