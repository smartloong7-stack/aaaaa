package com.classalarm.app.ui.screens

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.classalarm.app.data.AppData
import com.classalarm.app.data.BackgroundImageStore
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

private data class BgGradientPreset(
    val id: String,
    val label: String,
    val colors: List<Color>
)

private val BG_GRADIENT_PRESETS = listOf(
    BgGradientPreset("default", "默认", listOf(Color(0xFFF6F8FC), Color(0xFFF6F8FC))),
    BgGradientPreset("sky", "晴空蓝", listOf(Color(0xFFDCEBFF), Color(0xFFF4F9FF))),
    BgGradientPreset("mint", "薄荷绿", listOf(Color(0xFFD6F5E7), Color(0xFFF3FCF8))),
    BgGradientPreset("sunset", "暖霞橘", listOf(Color(0xFFFFE5D4), Color(0xFFFFF8F0))),
    BgGradientPreset("sakura", "樱花粉", listOf(Color(0xFFFFE1EE), Color(0xFFFFF6FA))),
    BgGradientPreset("midnight", "暗夜星", listOf(Color(0xFF141E30), Color(0xFF243B55)))
)

@Composable
fun ScheduleTab(
    appData: AppData,
    onUpsertCourse: (Course) -> Unit,
    onDeleteCourse: (String) -> Unit,
    onUpsertEvent: (ReminderEvent) -> Unit,
    onToggleEventCompleted: (String) -> Unit,
    onDeleteEvent: (String) -> Unit,
    onPickBackgroundImage: (Uri) -> Unit,
    onClearBackgroundImage: () -> Unit,
    onSelectBackgroundPreset: (String) -> Unit,
    onUpdateBackgroundOverlayAlpha: (Float) -> Unit
) {
    val context = LocalContext.current
    val today = remember { LocalDate.now() }
    var selectedDate by remember { mutableStateOf(today) }

    var editingCourse by remember { mutableStateOf<Course?>(null) }
    var showAddCourseDialog by remember { mutableStateOf(false) }

    var editingEvent by remember { mutableStateOf<ReminderEvent?>(null) }
    var showAddEventDialog by remember { mutableStateOf(false) }

    var showBgDialog by remember { mutableStateOf(false) }

    // Async load saved custom photo background
    var bgImageBitmap by remember { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(appData.settings.scheduleBgImagePath, appData.settings.scheduleBgRevision) {
        val path = appData.settings.scheduleBgImagePath
        bgImageBitmap = if (path.isNotBlank()) {
            BackgroundImageStore.loadBitmap(path)?.asImageBitmap()
        } else {
            null
        }
    }

    val bgPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            onPickBackgroundImage(uri)
            Toast.makeText(context, "已更新课表背景图", Toast.LENGTH_SHORT).show()
        }
    }

    val activePreset = remember(appData.settings.scheduleBgPresetId) {
        BG_GRADIENT_PRESETS.firstOrNull { it.id == appData.settings.scheduleBgPresetId }
            ?: BG_GRADIENT_PRESETS.first()
    }
    val hasCustomPhoto = bgImageBitmap != null
    val hasStyledBg = hasCustomPhoto || activePreset.id != "default"
    val cardAlpha = if (hasStyledBg) 0.88f else 1f
    val headerTextColor = if (!hasCustomPhoto && activePreset.id == "midnight") {
        Color(0xFFF0F4FA)
    } else {
        MaterialTheme.colorScheme.onBackground
    }

    val daySummary = remember(appData, selectedDate) {
        ScheduleEngine.getDaySummary(appData, selectedDate)
    }

    val dayEvents = remember(appData, selectedDate) {
        val targetIso = selectedDate.toString()
        appData.events
            .filter { it.dueDate == targetIso }
            .sortedWith(compareBy<ReminderEvent> { it.isCompleted }.thenBy { it.dueTime.ifBlank { "23:59" } })
    }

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

    Box(modifier = Modifier.fillMaxSize()) {
        // Background Layer
        if (bgImageBitmap != null) {
            Image(
                bitmap = bgImageBitmap!!,
                contentDescription = "课表自定义背景",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        MaterialTheme.colorScheme.background.copy(
                            alpha = appData.settings.scheduleBgOverlayAlpha.coerceIn(0.05f, 0.85f)
                        )
                    )
            )
        } else if (activePreset.id != "default") {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Brush.verticalGradient(activePreset.colors))
            )
        }

        Column(modifier = Modifier.fillMaxSize()) {
            // Compact date switcher bar (defaults to Today) + Background button
            Surface(
                tonalElevation = 2.dp,
                color = MaterialTheme.colorScheme.surface.copy(alpha = if (hasStyledBg) 0.90f else 1f)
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

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            if (selectedDate != today) {
                                TextButton(onClick = { selectedDate = today }) {
                                    Text("回今天")
                                }
                            }
                            FilledTonalButton(
                                onClick = { showBgDialog = true },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Icon(
                                    Icons.Default.Palette,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("换背景", style = MaterialTheme.typography.labelMedium)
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
                            fontWeight = FontWeight.Bold,
                            color = headerTextColor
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
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surface.copy(alpha = cardAlpha)
                            )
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
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = if (hasStyledBg) 0.86f else 0.55f)
                                } else {
                                    MaterialTheme.colorScheme.surface.copy(alpha = cardAlpha)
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
                            fontWeight = FontWeight.Bold,
                            color = headerTextColor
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
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surface.copy(alpha = cardAlpha)
                            )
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
                            cardAlpha = cardAlpha,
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
                            color = if (!hasCustomPhoto && activePreset.id == "midnight") {
                                Color(0xFFFFCA7A)
                            } else {
                                MaterialTheme.colorScheme.tertiary
                            }
                        )
                    }
                    items(upcomingWindowAlerts, key = { "upcoming_${it.event.id}" }) { alert: ActiveEventAlert ->
                        DayEventRowCard(
                            event = alert.event,
                            badgeText = alert.countdownTag(),
                            isHighlight = true,
                            cardAlpha = cardAlpha,
                            onToggleCompleted = { onToggleEventCompleted(alert.event.id) },
                            onClick = { editingEvent = alert.event }
                        )
                    }
                }
            }
        }
    }

    if (showBgDialog) {
        ScheduleBackgroundDialog(
            hasPhoto = hasCustomPhoto,
            selectedPresetId = appData.settings.scheduleBgPresetId,
            overlayAlpha = appData.settings.scheduleBgOverlayAlpha,
            onPickPhoto = {
                bgPicker.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            },
            onClearPhoto = {
                onClearBackgroundImage()
                Toast.makeText(context, "已清除自定义背景图", Toast.LENGTH_SHORT).show()
            },
            onSelectPreset = { presetId ->
                if (hasCustomPhoto) onClearBackgroundImage()
                onSelectBackgroundPreset(presetId)
            },
            onOverlayAlphaChange = onUpdateBackgroundOverlayAlpha,
            onDismiss = { showBgDialog = false }
        )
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
private fun ScheduleBackgroundDialog(
    hasPhoto: Boolean,
    selectedPresetId: String,
    overlayAlpha: Float,
    onPickPhoto: () -> Unit,
    onClearPhoto: () -> Unit,
    onSelectPreset: (String) -> Unit,
    onOverlayAlphaChange: (Float) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("自定义课表背景") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "可从相册选择任意照片作为背景，或切换渐变色主题。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        modifier = Modifier.weight(1f),
                        onClick = onPickPhoto
                    ) {
                        Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (hasPhoto) "更换相册背景" else "从相册选图")
                    }
                    if (hasPhoto) {
                        OutlinedButton(onClick = onClearPhoto) {
                            Text("清除图片")
                        }
                    }
                }

                if (hasPhoto) {
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("背景柔和遮罩（保证文字清晰）", style = MaterialTheme.typography.labelMedium)
                            Text("${(overlayAlpha * 100).toInt()}%", style = MaterialTheme.typography.labelMedium)
                        }
                        Slider(
                            value = overlayAlpha.coerceIn(0.05f, 0.85f),
                            onValueChange = onOverlayAlphaChange,
                            valueRange = 0.05f..0.85f
                        )
                    }
                }

                Text("渐变主题预设", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    BG_GRADIENT_PRESETS.forEach { preset ->
                        val selected = !hasPhoto && selectedPresetId == preset.id
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.clickable { onSelectPreset(preset.id) }
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(Brush.verticalGradient(preset.colors))
                                    .border(
                                        width = if (selected) 2.5.dp else 1.dp,
                                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                        shape = CircleShape
                                    )
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = preset.label,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) {
                Text("完成")
            }
        },
        dismissButton = {
            if (hasPhoto || selectedPresetId != "default") {
                TextButton(
                    onClick = {
                        onClearPhoto()
                        onSelectPreset("default")
                    }
                ) {
                    Text("恢复默认")
                }
            }
        }
    )
}

@Composable
private fun DayEventRowCard(
    event: ReminderEvent,
    badgeText: String,
    isHighlight: Boolean,
    cardAlpha: Float,
    onToggleCompleted: () -> Unit,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = cardAlpha)
        )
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
