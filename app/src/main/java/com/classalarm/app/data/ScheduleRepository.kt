package com.classalarm.app.data

import android.content.Context
import com.classalarm.app.alarm.AutoAlarmScheduler
import com.classalarm.app.notification.LockScreenCardManager
import com.classalarm.app.widget.ScheduleWidgetProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

class ScheduleRepository(private val appContext: Context) {

    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val dataFile: File
        get() = File(appContext.filesDir, FILE_NAME)

    private val _data = MutableStateFlow(loadFromDisk())
    val data: StateFlow<AppData> = _data.asStateFlow()

    private fun loadFromDisk(): AppData {
        val file = dataFile
        if (!file.exists()) return AppData()
        return runCatching {
            json.decodeFromString<AppData>(file.readText(Charsets.UTF_8))
        }.getOrElse { AppData() }
    }

    @Synchronized
    private fun saveToDisk(newData: AppData) {
        val tempFile = File(appContext.filesDir, "$FILE_NAME.tmp")
        tempFile.writeText(json.encodeToString(newData), Charsets.UTF_8)
        if (!tempFile.renameTo(dataFile)) {
            dataFile.writeText(json.encodeToString(newData), Charsets.UTF_8)
            tempFile.delete()
        }
        _data.value = newData
        refreshExternalSurfaces()
    }

    fun updateData(transform: (AppData) -> AppData) {
        val updated = transform(_data.value)
        saveToDisk(updated)
    }

    fun upsertCourse(course: Course) {
        updateData { current ->
            val exists = current.courses.any { it.id == course.id }
            val nextCourses = if (exists) {
                current.courses.map { if (it.id == course.id) course else it }
            } else {
                current.courses + course
            }
            current.copy(courses = nextCourses)
        }
    }

    fun deleteCourse(courseId: String) {
        updateData { current ->
            current.copy(courses = current.courses.filterNot { it.id == courseId })
        }
    }

    fun deleteCoursesByName(names: List<String>) {
        if (names.isEmpty()) return
        val lowered = names.map { it.trim().lowercase() }.filter { it.isNotEmpty() }.toSet()
        updateData { current ->
            current.copy(
                courses = current.courses.filterNot { c ->
                    lowered.any { target -> c.name.lowercase().contains(target) }
                }
            )
        }
    }

    fun importCourses(newCourses: List<Course>, replaceExisting: Boolean) {
        updateData { current ->
            val nextCourses = if (replaceExisting) newCourses else current.courses + newCourses
            current.copy(courses = nextCourses)
        }
    }

    fun upsertEvent(event: ReminderEvent) {
        updateData { current ->
            val exists = current.events.any { it.id == event.id }
            val nextEvents = if (exists) {
                current.events.map { if (it.id == event.id) event else it }
            } else {
                current.events + event
            }
            current.copy(events = nextEvents)
        }
    }

    fun toggleEventCompleted(eventId: String) {
        updateData { current ->
            current.copy(
                events = current.events.map {
                    if (it.id == eventId) it.copy(isCompleted = !it.isCompleted) else it
                }
            )
        }
    }

    fun deleteEvent(eventId: String) {
        updateData { current ->
            current.copy(events = current.events.filterNot { it.id == eventId })
        }
    }

    fun applyAiBatch(
        coursesToAdd: List<Course>,
        replaceAllCourses: Boolean,
        courseNamesToRemove: List<String>,
        eventsToAdd: List<ReminderEvent>,
        eventTitlesToRemove: List<String>
    ) {
        updateData { current ->
            val removeCourseLower = courseNamesToRemove.map { it.trim().lowercase() }.filter { it.isNotEmpty() }
            val baseCourses = if (replaceAllCourses) {
                emptyList()
            } else {
                current.courses.filterNot { c ->
                    removeCourseLower.any { target -> c.name.lowercase().contains(target) }
                }
            }
            val nextCourses = baseCourses + coursesToAdd

            val removeEventLower = eventTitlesToRemove.map { it.trim().lowercase() }.filter { it.isNotEmpty() }
            val baseEvents = current.events.filterNot { e ->
                removeEventLower.any { target -> e.title.lowercase().contains(target) }
            }
            val nextEvents = baseEvents + eventsToAdd

            current.copy(courses = nextCourses, events = nextEvents)
        }
    }

    fun updateSettings(transform: (AppSettings) -> AppSettings) {
        updateData { current ->
            current.copy(settings = transform(current.settings))
        }
    }

    fun markAlarmWritten(key: String) {
        updateSettings { s ->
            val nextKeys = (s.writtenAlarmKeys + key).toList().takeLast(100).toSet()
            s.copy(writtenAlarmKeys = nextKeys)
        }
    }

    fun clearWrittenMarks() {
        updateSettings { it.copy(writtenAlarmKeys = emptySet()) }
    }

    fun exportJson(): String = json.encodeToString(_data.value)

    fun refreshExternalSurfaces() {
        AutoAlarmScheduler.syncNextAlarm(appContext, _data.value)
        ScheduleWidgetProvider.refreshAll(appContext)
        LockScreenCardManager.sync(appContext, _data.value)
    }

    companion object {
        private const val FILE_NAME = "class_alarm_data.json"

        fun loadSnapshot(context: Context): AppData {
            val file = File(context.applicationContext.filesDir, FILE_NAME)
            if (!file.exists()) return AppData()
            val json = Json { ignoreUnknownKeys = true }
            return runCatching {
                json.decodeFromString<AppData>(file.readText(Charsets.UTF_8))
            }.getOrElse { AppData() }
        }
    }
}
