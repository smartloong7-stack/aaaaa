package com.classalarm.app.domain

import com.classalarm.app.data.AppData
import com.classalarm.app.data.Course
import com.classalarm.app.data.ReminderEvent
import com.classalarm.app.data.SectionTime
import com.classalarm.app.data.WeekType
import com.classalarm.app.data.dayOfWeekLabel
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

data class DaySummary(
    val date: LocalDate,
    val weekNumber: Int,
    val inSemester: Boolean,
    val courses: List<Course>,
    val firstCourse: Course?,
    val firstClassStartTime: LocalTime?,
    val suggestedAlarmTime: LocalTime?
)

data class AlarmPlan(
    val key: String, // e.g. "2026-12-14_07:45"
    val date: LocalDate,
    val weekNumber: Int,
    val dayOfWeek: Int, // 1..7
    val title: String,
    val location: String,
    val sourceTag: String, // e.g. "早课" or "考试" / "比赛" / "作业" / "日常"
    val firstCourse: Course? = null,
    val event: ReminderEvent? = null,
    val classStartTime: LocalTime,
    val alarmTime: LocalTime,
    val label: String,
    val isWritten: Boolean
)

data class NextAutoAlarm(
    val triggerDateTime: LocalDateTime,
    val plan: AlarmPlan
)

data class ActiveEventAlert(
    val event: ReminderEvent,
    val dueDate: LocalDate,
    val daysRemaining: Long, // 0 = today, 1 = tomorrow, < 0 = overdue
    val isInReminderWindow: Boolean
) {
    fun countdownTag(): String = when {
        daysRemaining < 0 -> "已逾期${-daysRemaining}天"
        daysRemaining == 0L -> "就在今天"
        daysRemaining == 1L -> "就是明天"
        else -> "还有${daysRemaining}天"
    }
}

object ScheduleEngine {

    private val timeFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
    private val shortDateFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("M/d")

    fun parseLocalDate(isoDate: String, fallback: LocalDate = LocalDate.now()): LocalDate {
        return runCatching { LocalDate.parse(isoDate.trim()) }.getOrDefault(fallback)
    }

    fun parseLocalDateOrNull(isoDate: String): LocalDate? {
        return runCatching { LocalDate.parse(isoDate.trim()) }.getOrNull()
    }

    fun parseLocalTime(timeStr: String): LocalTime? {
        return runCatching {
            val parts = timeStr.trim().split(":")
            if (parts.size == 2) {
                LocalTime.of(parts[0].toInt(), parts[1].toInt())
            } else {
                LocalTime.parse(timeStr.trim(), timeFormatter)
            }
        }.getOrNull()
    }

    fun formatTime(time: LocalTime): String = time.format(timeFormatter)

    fun formatShortDate(date: LocalDate): String = date.format(shortDateFormatter)

    /**
     * Computes 1-based academic week number from semester Monday.
     * Returns <= 0 if date is before semesterStartDate.
     */
    fun getWeekNumber(date: LocalDate, semesterStartDate: LocalDate): Int {
        val semesterMonday = semesterStartDate.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val diffDays = ChronoUnit.DAYS.between(semesterMonday, date)
        return if (diffDays < 0) {
            ((diffDays - 6) / 7).toInt()
        } else {
            (diffDays / 7).toInt() + 1
        }
    }

    fun getDateForWeekAndDay(semesterStartDate: LocalDate, weekNumber: Int, dayOfWeek: Int): LocalDate {
        val semesterMonday = semesterStartDate.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        return semesterMonday.plusDays(((weekNumber - 1).toLong() * 7L) + (dayOfWeek - 1).toLong())
    }

    fun isCourseActiveInWeek(course: Course, weekNumber: Int): Boolean {
        if (weekNumber < course.startWeek || weekNumber > course.endWeek) return false
        return when (course.weekType) {
            WeekType.ALL -> true
            WeekType.ODD -> weekNumber % 2 == 1
            WeekType.EVEN -> weekNumber % 2 == 0
        }
    }

    fun getCoursesForDate(data: AppData, date: LocalDate): List<Course> {
        val start = parseLocalDate(data.settings.semesterStartDate, date)
        val week = getWeekNumber(date, start)
        if (week < 1 || week > data.settings.totalWeeks) return emptyList()
        val dow = date.dayOfWeek.value // 1..7
        return data.courses
            .filter { it.dayOfWeek == dow && isCourseActiveInWeek(it, week) }
            .sortedWith(compareBy<Course> { it.startSection }.thenBy { it.endSection })
    }

    fun getCoursesForWeek(data: AppData, weekNumber: Int): Map<Int, List<Course>> {
        val result = linkedMapOf<Int, List<Course>>()
        for (dow in 1..7) {
            result[dow] = data.courses
                .filter { it.dayOfWeek == dow && isCourseActiveInWeek(it, weekNumber) }
                .sortedWith(compareBy<Course> { it.startSection }.thenBy { it.endSection })
        }
        return result
    }

    fun getSectionStartTime(sectionTimes: List<SectionTime>, section: Int): LocalTime {
        val match = sectionTimes.firstOrNull { it.section == section }
        return match?.let { parseLocalTime(it.startTime) }
            ?: LocalTime.of((7 + section).coerceIn(0, 23), 0)
    }

    fun getSectionEndTime(sectionTimes: List<SectionTime>, section: Int): LocalTime {
        val match = sectionTimes.firstOrNull { it.section == section }
        return match?.let { parseLocalTime(it.endTime) }
            ?: getSectionStartTime(sectionTimes, section).plusMinutes(45)
    }

    fun computeWakeUpTime(classStart: LocalTime, leadMinutes: Int): LocalTime {
        val safeLead = leadMinutes.coerceIn(0, 240).toLong()
        return classStart.minusMinutes(safeLead)
    }

    fun getDaySummary(data: AppData, date: LocalDate): DaySummary {
        val start = parseLocalDate(data.settings.semesterStartDate, date)
        val week = getWeekNumber(date, start)
        val inSemester = week in 1..data.settings.totalWeeks
        val courses = if (inSemester) getCoursesForDate(data, date) else emptyList()
        val first = courses.firstOrNull()
        val firstStart = first?.let { getSectionStartTime(data.settings.sectionTimes, it.startSection) }
        val qualifiesForAlarm = firstStart != null &&
            (!data.settings.morningOnlyAlarm || firstStart.isBefore(LocalTime.NOON))
        val wakeUp = if (qualifiesForAlarm) computeWakeUpTime(firstStart!!, data.settings.leadMinutes) else null
        return DaySummary(
            date = date,
            weekNumber = week,
            inSemester = inSemester,
            courses = courses,
            firstCourse = first,
            firstClassStartTime = firstStart,
            suggestedAlarmTime = wakeUp
        )
    }

    fun buildAlarmPlanForDate(data: AppData, date: LocalDate): AlarmPlan? {
        val summary = getDaySummary(data, date)
        val dayName = dayOfWeekLabel(date.dayOfWeek.value)

        // Candidate 1: Earliest course on this date (must be < 12:00 if morningOnlyAlarm is on)
        val courseCandidate: Pair<LocalTime, Course>? = summary.firstCourse?.let { course ->
            val start = summary.firstClassStartTime ?: return@let null
            if (data.settings.morningOnlyAlarm && !start.isBefore(LocalTime.NOON)) null
            else start to course
        }

        // Candidate 2: Earliest incomplete ReminderEvent on this date with an EXPLICIT morning time (< 12:00)
        val dateIso = date.toString()
        val eventCandidate: Pair<LocalTime, ReminderEvent>? = data.events
            .asSequence()
            .filter { !it.isCompleted && it.dueDate == dateIso && it.dueTime.isNotBlank() }
            .mapNotNull { ev ->
                val t = parseLocalTime(ev.dueTime) ?: return@mapNotNull null
                if (t.isBefore(LocalTime.NOON)) t to ev else null
            }
            .minByOrNull { it.first }

        // Choose whichever qualifying morning obligation is earlier!
        val pickEvent = when {
            courseCandidate == null && eventCandidate == null -> return null
            courseCandidate == null -> true
            eventCandidate == null -> false
            else -> eventCandidate.first.isBefore(courseCandidate.first)
        }

        return if (pickEvent) {
            val (evTime, ev) = eventCandidate!!
            val alarmTime = computeWakeUpTime(evTime, data.settings.leadMinutes)
            val key = "${date}_${formatTime(alarmTime)}_ev_${ev.id}"
            val tag = ev.type.label
            val label = "${dayName}${tag} · ${ev.title} (${formatTime(evTime)})"
            AlarmPlan(
                key = key,
                date = date,
                weekNumber = summary.weekNumber,
                dayOfWeek = date.dayOfWeek.value,
                title = ev.title,
                location = ev.location,
                sourceTag = tag,
                firstCourse = null,
                event = ev,
                classStartTime = evTime,
                alarmTime = alarmTime,
                label = label,
                isWritten = key in data.settings.writtenAlarmKeys
            )
        } else {
            val (classStart, course) = courseCandidate!!
            val alarmTime = computeWakeUpTime(classStart, data.settings.leadMinutes)
            val key = "${date}_${formatTime(alarmTime)}"
            val label = "${dayName}早课 · ${course.name} (${formatTime(classStart)})"
            AlarmPlan(
                key = key,
                date = date,
                weekNumber = summary.weekNumber,
                dayOfWeek = date.dayOfWeek.value,
                title = course.name,
                location = course.location,
                sourceTag = "早课",
                firstCourse = course,
                event = null,
                classStartTime = classStart,
                alarmTime = alarmTime,
                label = label,
                isWritten = key in data.settings.writtenAlarmKeys
            )
        }
    }

    fun buildWeekAlarmPlans(data: AppData, weekNumber: Int): List<AlarmPlan> {
        if (weekNumber < 1 || weekNumber > data.settings.totalWeeks) return emptyList()
        val start = parseLocalDate(data.settings.semesterStartDate)
        val plans = mutableListOf<AlarmPlan>()
        for (dow in 1..7) {
            val date = getDateForWeekAndDay(start, weekNumber, dow)
            buildAlarmPlanForDate(data, date)?.let { plans.add(it) }
        }
        return plans
    }

    /**
     * Scans forward from [now] (up to [lookAheadDays]) to find the next earliest-class
     * wake-up alarm that hasn't fired yet. Automatically respects odd/even weeks,
     * start/end weeks, and skips class-free days.
     */
    fun findNextAutoAlarm(
        data: AppData,
        now: LocalDateTime = LocalDateTime.now(),
        lookAheadDays: Int = 30
    ): NextAutoAlarm? {
        if (!data.settings.autoAlarmEnabled) return null
        if (data.courses.isEmpty() && data.events.none { !it.isCompleted && it.dueTime.isNotBlank() }) return null
        val today = now.toLocalDate()
        for (offset in 0..lookAheadDays) {
            val candidateDate = today.plusDays(offset.toLong())
            val plan = buildAlarmPlanForDate(data, candidateDate) ?: continue
            // If leadMinutes pushed wake-up time before midnight (rare, e.g. 00:10 class),
            // handle normally on candidateDate since university classes are daytime.
            val triggerAt = LocalDateTime.of(candidateDate, plan.alarmTime)
            if (triggerAt.isAfter(now.plusSeconds(15))) {
                return NextAutoAlarm(triggerDateTime = triggerAt, plan = plan)
            }
        }
        return null
    }

    /**
     * Evaluates all reminder events relative to [today].
     * Sorted by: incomplete first, then closest dueDate, then dueTime.
     */
    fun getAllEventAlerts(data: AppData, today: LocalDate): List<ActiveEventAlert> {
        return data.events.mapNotNull { event ->
            val due = parseLocalDateOrNull(event.dueDate) ?: return@mapNotNull null
            val days = ChronoUnit.DAYS.between(today, due)
            val safeN = event.remindDaysBefore.coerceIn(0, 365).toLong()
            val inWindow = !event.isCompleted && days in 0L..safeN
            ActiveEventAlert(
                event = event,
                dueDate = due,
                daysRemaining = days,
                isInReminderWindow = inWindow
            )
        }.sortedWith(
            compareBy<ActiveEventAlert> { it.event.isCompleted }
                .thenBy { it.daysRemaining }
                .thenBy { it.event.dueTime.ifBlank { "23:59" } }
        )
    }

    /**
     * Returns only incomplete events whose dueDate is within [0, remindDaysBefore] days from [today].
     * These are displayed prominently on the Home Screen Widget and Lock-Screen Card!
     */
    fun getActiveReminderWindowEvents(data: AppData, today: LocalDate): List<ActiveEventAlert> {
        return getAllEventAlerts(data, today).filter { it.isInReminderWindow }
    }
}
