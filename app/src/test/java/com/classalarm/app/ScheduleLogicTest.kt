package com.classalarm.app

import com.classalarm.app.ai.AiAssistantEngine
import com.classalarm.app.data.AiConfig
import com.classalarm.app.data.AppData
import com.classalarm.app.data.AppSettings
import com.classalarm.app.data.Course
import com.classalarm.app.data.EventType
import com.classalarm.app.data.ReminderEvent
import com.classalarm.app.data.WeekType
import com.classalarm.app.domain.ScheduleEngine
import com.classalarm.app.domain.TextScheduleParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

class ScheduleLogicTest {

    @Test
    fun testWeekNumberAndOddEvenFiltering() {
        val semesterStart = LocalDate.of(2026, 9, 7) // Monday
        val courses = listOf(
            Course(
                name = "高等数学",
                dayOfWeek = 1,
                startSection = 1,
                endSection = 2,
                startWeek = 1,
                endWeek = 16,
                weekType = WeekType.ODD
            ),
            Course(
                name = "大学英语",
                dayOfWeek = 1,
                startSection = 3,
                endSection = 4,
                startWeek = 1,
                endWeek = 16,
                weekType = WeekType.ALL
            ),
            Course(
                name = "实验课",
                dayOfWeek = 1,
                startSection = 1,
                endSection = 2,
                startWeek = 2,
                endWeek = 16,
                weekType = WeekType.EVEN
            )
        )
        val data = AppData(
            courses = courses,
            settings = AppSettings(
                semesterStartDate = semesterStart.toString(),
                leadMinutes = 45
            )
        )

        val week1Mon = ScheduleEngine.getDaySummary(data, LocalDate.of(2026, 9, 7))
        assertEquals(1, week1Mon.weekNumber)
        assertEquals(2, week1Mon.courses.size)
        assertEquals("高等数学", week1Mon.firstCourse?.name)
        assertEquals(LocalTime.of(8, 30), week1Mon.firstClassStartTime)
        assertEquals(LocalTime.of(7, 45), week1Mon.suggestedAlarmTime)

        val week2Mon = ScheduleEngine.getDaySummary(data, LocalDate.of(2026, 9, 14))
        assertEquals(2, week2Mon.weekNumber)
        assertEquals(2, week2Mon.courses.size)
        assertEquals("实验课", week2Mon.firstCourse?.name)
        assertEquals(LocalTime.of(7, 45), week2Mon.suggestedAlarmTime)

        val week1Tue = ScheduleEngine.buildAlarmPlanForDate(data, LocalDate.of(2026, 9, 8))
        assertNull(week1Tue)
    }

    @Test
    fun testEventReminderNDayWindow() {
        val today = LocalDate.of(2026, 12, 13)
        val data = AppData(
            events = listOf(
                ReminderEvent(
                    title = "高数期末考试",
                    type = EventType.EXAM,
                    dueDate = "2026-12-18", // 5 days away, remind 7 days before -> IN WINDOW
                    dueTime = "09:00",
                    remindDaysBefore = 7
                ),
                ReminderEvent(
                    title = "软工实验报告",
                    type = EventType.HOMEWORK,
                    dueDate = "2026-12-15", // 2 days away, remind 3 days before -> IN WINDOW
                    dueTime = "23:59",
                    remindDaysBefore = 3
                ),
                ReminderEvent(
                    title = "下月英语竞赛",
                    type = EventType.EXAM,
                    dueDate = "2027-01-10", // 28 days away, remind 7 days before -> NOT IN WINDOW
                    remindDaysBefore = 7
                ),
                ReminderEvent(
                    title = "已提交的物理作业",
                    type = EventType.HOMEWORK,
                    dueDate = "2026-12-14", // 1 day away, but completed -> NOT IN WINDOW
                    remindDaysBefore = 3,
                    isCompleted = true
                )
            )
        )

        val active = ScheduleEngine.getActiveReminderWindowEvents(data, today)
        assertEquals(2, active.size)
        assertEquals("软工实验报告", active[0].event.title)
        assertEquals(2L, active[0].daysRemaining)
        assertEquals("还有2天", active[0].countdownTag())

        assertEquals("高数期末考试", active[1].event.title)
        assertEquals(5L, active[1].daysRemaining)
        assertTrue(active[1].isInReminderWindow)
    }

    @Test
    fun testAiAssistantMixedActionPlanParsing() {
        val rawAiJson = """
            ```json
            {
              "reply": "已为你添加数据结构课程，以及软工实验报告和高数考试提醒。",
              "replaceAllCourses": false,
              "coursesToAdd": [
                {
                  "name": "数据结构",
                  "dayOfWeek": 3,
                  "startSection": 1,
                  "endSection": 2,
                  "startWeek": 1,
                  "endWeek": 16,
                  "weekType": "ODD",
                  "location": "信息楼402"
                }
              ],
              "courseNamesToRemove": ["旧数据结构"],
              "eventsToAdd": [
                {
                  "title": "软件工程实验报告",
                  "type": "HOMEWORK",
                  "dueDate": "2026-12-18",
                  "dueTime": "23:59",
                  "remindDaysBefore": 3,
                  "location": "学习通"
                },
                {
                  "title": "高等数学期末考试",
                  "type": "EXAM",
                  "dueDate": "2026-12-25",
                  "dueTime": "09:00",
                  "remindDaysBefore": 7,
                  "location": "教A101"
                },
                {
                  "title": "数学建模校赛",
                  "type": "COMPETITION",
                  "dueDate": "2026-12-30",
                  "dueTime": "18:00",
                  "remindDaysBefore": 14,
                  "location": "线上"
                },
                {
                  "title": "社团例会",
                  "type": "OTHER",
                  "dueDate": "2026-12-16",
                  "dueTime": "19:30",
                  "remindDaysBefore": 2,
                  "location": "学生活动中心"
                }
              ],
              "eventTitlesToRemove": []
            }
            ```
        """.trimIndent()

        val plan = AiAssistantEngine.parseAiActionPlan(rawAiJson, LocalDate.of(2026, 12, 13))
        assertTrue(plan.hasAnyActions())
        assertFalse(plan.replaceAllCourses)
        assertEquals(1, plan.coursesToAdd.size)
        assertEquals("数据结构", plan.coursesToAdd[0].name)
        assertEquals(WeekType.ODD, plan.coursesToAdd[0].weekType)
        assertEquals(listOf("旧数据结构"), plan.courseNamesToRemove)
        assertEquals(4, plan.eventsToAdd.size)
        assertEquals(EventType.HOMEWORK, plan.eventsToAdd[0].type)
        assertEquals("作业", plan.eventsToAdd[0].type.label)
        assertEquals(3, plan.eventsToAdd[0].remindDaysBefore)
        assertEquals(EventType.EXAM, plan.eventsToAdd[1].type)
        assertEquals("考试", plan.eventsToAdd[1].type.label)
        assertEquals(7, plan.eventsToAdd[1].remindDaysBefore)
        assertEquals(EventType.COMPETITION, plan.eventsToAdd[2].type)
        assertEquals("比赛", plan.eventsToAdd[2].type.label)
        assertEquals(14, plan.eventsToAdd[2].remindDaysBefore)
        assertEquals(EventType.OTHER, plan.eventsToAdd[3].type)
        assertEquals("日常", plan.eventsToAdd[3].type.label)
    }

    @Test
    fun testTextScheduleParserChineseLines() {
        val input = """
            周一 1-2节 高等数学 1-16周 教A201
            周三 3-4节 数据结构 1-16周(单) 信息楼402
            星期五 第5-6节 线性代数 2-16周双 教B108
        """.trimIndent()

        val result = TextScheduleParser.parse(input)
        assertEquals(3, result.courses.size)

        val c1 = result.courses[0]
        assertEquals(1, c1.dayOfWeek)
        assertEquals(1, c1.startSection)
        assertEquals(2, c1.endSection)
        assertEquals("高等数学", c1.name)
        assertEquals("教A201", c1.location)
        assertEquals(WeekType.ALL, c1.weekType)

        val c2 = result.courses[1]
        assertEquals(3, c2.dayOfWeek)
        assertEquals(WeekType.ODD, c2.weekType)

        val c3 = result.courses[2]
        assertEquals(5, c3.dayOfWeek)
        assertEquals(5, c3.startSection)
        assertEquals(6, c3.endSection)
        assertEquals(2, c3.startWeek)
        assertEquals(WeekType.EVEN, c3.weekType)
        assertNotNull(c3.id)
    }

    @Test
    fun testSingleDeepSeekInterfaceRouting() {
        val deepSeekTextOnly = AiConfig(
            providerName = "DeepSeek 纯文字",
            baseUrl = "https://api.deepseek.com/v1",
            apiKey = "sk-test-deepseek",
            model = "deepseek-chat"
        )
        assertTrue(deepSeekTextOnly.isPrimaryTextOnlyDeepSeek())

        val textEndpoint = AiAssistantEngine.resolveEndpoint(deepSeekTextOnly, hasImage = false)
        assertEquals("deepseek-chat", textEndpoint.model)
        assertTrue(textEndpoint.useDeepSeekJsonMode)

        var threwFriendlyError = false
        try {
            AiAssistantEngine.resolveEndpoint(deepSeekTextOnly, hasImage = true)
        } catch (e: IllegalStateException) {
            threwFriendlyError = e.message?.contains("deepseek-flash") == true
        }
        assertTrue(threwFriendlyError)

        val deepSeekFlash = AiConfig(
            providerName = "DeepSeek 多模态",
            baseUrl = "https://api.deepseek.com/v1",
            apiKey = "sk-test-deepseek",
            model = "deepseek-flash"
        )
        assertFalse(deepSeekFlash.isPrimaryTextOnlyDeepSeek())
        val flashImageEndpoint = AiAssistantEngine.resolveEndpoint(deepSeekFlash, hasImage = true)
        assertEquals("deepseek-flash", flashImageEndpoint.model)
        assertEquals("sk-test-deepseek", flashImageEndpoint.apiKey)
        assertFalse(flashImageEndpoint.useDeepSeekJsonMode)
    }

    @Test
    fun testTruncatedJsonCourseSalvage() {
        val truncatedRaw = """
            ```json
            {
              "reply": "识别中...",
              "coursesToAdd": [
                {"name": "大学物理II（下）", "dayOfWeek": 1, "startSection": 7, "endSection": 8, "startWeek": 3, "endWeek": 9, "weekType": "ALL", "location": "教西D-203"},
                {"name": "信号与系统I", "dayOfWeek": 1, "startSection": 9, "endSection": 10, "startWeek": 2, "endWeek": 9, "weekType": "ALL", "location": "教西C1-201"},
                {"name": "人工智能导论", "dayOfWeek": 1, "startSec
        """.trimIndent()

        val plan = AiAssistantEngine.parseAiActionPlan(truncatedRaw, LocalDate.of(2026, 12, 14))
        assertTrue(plan.hasAnyActions())
        assertEquals(2, plan.coursesToAdd.size)
        assertEquals("大学物理II（下）", plan.coursesToAdd[0].name)
        assertEquals("信号与系统I", plan.coursesToAdd[1].name)
    }

    @Test
    fun testDailyQuoteCleaningAndFallback() {
        assertEquals(
            "苏轼：博观而约取，厚积而薄发。",
            AiAssistantEngine.cleanQuoteText("1. 苏轼: “博观而约取，厚积而薄发。”\n——说明")
        )
        assertEquals(
            "荀子：不积跬步，无以至千里。",
            AiAssistantEngine.cleanQuoteText("「荀子：不积跬步，无以至千里。」")
        )
        val fb = AiAssistantEngine.fallbackQuoteForDate(LocalDate.of(2026, 12, 14))
        assertTrue(fb.contains("："))
    }

    @Test
    fun testFindNextAutoAlarmSkipsEmptyAndAfternoonOnlyDays() {
        val semesterStart = LocalDate.of(2026, 9, 7) // Monday, Week 1
        val data = AppData(
            courses = listOf(
                Course(name = "高等数学", dayOfWeek = 1, startSection = 1, endSection = 2, startWeek = 1, endWeek = 16), // 08:30 (morning)
                Course(name = "模电实验", dayOfWeek = 2, startSection = 7, endSection = 8, startWeek = 1, endWeek = 16), // 14:00 (afternoon only!)
                Course(name = "大学英语", dayOfWeek = 3, startSection = 3, endSection = 4, startWeek = 1, endWeek = 16)  // 10:30 (morning)
            ),
            settings = AppSettings(
                semesterStartDate = semesterStart.toString(),
                leadMinutes = 45,
                autoAlarmEnabled = true,
                morningOnlyAlarm = true
            )
        )

        // Monday 07:00 (before 07:45 alarm) -> picks Monday 07:45
        val beforeMon = ScheduleEngine.findNextAutoAlarm(data, LocalDateTime.of(2026, 9, 7, 7, 0))
        assertNotNull(beforeMon)
        assertEquals(LocalDateTime.of(2026, 9, 7, 7, 45), beforeMon?.triggerDateTime)
        assertEquals("高等数学", beforeMon?.plan?.title)

        // Tuesday only has afternoon 14:00 class -> morningOnlyAlarm=true skips Tuesday and picks Wednesday 09:45!
        assertNull(ScheduleEngine.buildAlarmPlanForDate(data, LocalDate.of(2026, 9, 8)))
        val afterMon = ScheduleEngine.findNextAutoAlarm(data, LocalDateTime.of(2026, 9, 7, 8, 0))
        assertNotNull(afterMon)
        assertEquals(LocalDateTime.of(2026, 9, 9, 9, 45), afterMon?.triggerDateTime)
        assertEquals("大学英语", afterMon?.plan?.title)

        // Add an explicit morning exam on Tuesday 09:00 AND an evening homework 23:59 on Thursday ->
        // Tuesday now qualifies for 08:15 wake-up alarm! Thursday evening homework does NOT trigger wake-up alarm!
        val withMorningEvent = data.copy(
            events = listOf(
                ReminderEvent(
                    title = "高数期中考试",
                    type = EventType.EXAM,
                    dueDate = "2026-09-08",
                    dueTime = "09:00"
                ),
                ReminderEvent(
                    title = "晚间交作业",
                    type = EventType.HOMEWORK,
                    dueDate = "2026-09-10",
                    dueTime = "23:59"
                )
            )
        )
        val nextWithEvent = ScheduleEngine.findNextAutoAlarm(withMorningEvent, LocalDateTime.of(2026, 9, 7, 8, 0))
        assertNotNull(nextWithEvent)
        assertEquals(LocalDateTime.of(2026, 9, 8, 8, 15), nextWithEvent?.triggerDateTime)
        assertEquals("高数期中考试", nextWithEvent?.plan?.title)
        assertEquals("考试", nextWithEvent?.plan?.sourceTag)
        assertNull(ScheduleEngine.buildAlarmPlanForDate(withMorningEvent, LocalDate.of(2026, 9, 10)))

        // When morningOnlyAlarm is turned OFF -> Tuesday 14:00 class gets 13:15 alarm
        val allowAfternoon = data.copy(settings = data.settings.copy(morningOnlyAlarm = false))
        val tuePlan = ScheduleEngine.buildAlarmPlanForDate(allowAfternoon, LocalDate.of(2026, 9, 8))
        assertNotNull(tuePlan)
        assertEquals(LocalTime.of(13, 15), tuePlan?.alarmTime)

        // When autoAlarmEnabled is false -> returns null
        val disabled = data.copy(settings = data.settings.copy(autoAlarmEnabled = false))
        assertNull(ScheduleEngine.findNextAutoAlarm(disabled, LocalDateTime.of(2026, 9, 7, 7, 0)))
    }
}
