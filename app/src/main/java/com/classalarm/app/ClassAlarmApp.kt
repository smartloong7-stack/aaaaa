package com.classalarm.app

import android.app.Application
import com.classalarm.app.data.ScheduleRepository
import com.classalarm.app.notification.DailyRefreshReceiver
import com.classalarm.app.notification.LockScreenCardManager

class ClassAlarmApp : Application() {

    lateinit var repository: ScheduleRepository
        private set

    override fun onCreate() {
        super.onCreate()
        repository = ScheduleRepository(this)
        LockScreenCardManager.ensureChannel(this)
        LockScreenCardManager.sync(this, repository.data.value)
        DailyRefreshReceiver.scheduleNextMidnightRefresh(this)
    }
}
