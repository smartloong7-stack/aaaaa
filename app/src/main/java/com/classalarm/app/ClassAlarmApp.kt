package com.classalarm.app

import android.app.Application
import com.classalarm.app.ai.DailyQuoteManager
import com.classalarm.app.alarm.AutoAlarmScheduler
import com.classalarm.app.data.ScheduleRepository
import com.classalarm.app.notification.DailyRefreshReceiver
import com.classalarm.app.notification.LockScreenCardManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class ClassAlarmApp : Application() {

    lateinit var repository: ScheduleRepository
        private set

    val appScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        repository = ScheduleRepository(this)
        AutoAlarmScheduler.syncNextAlarm(this, repository.data.value)
        LockScreenCardManager.ensureChannel(this)
        LockScreenCardManager.sync(this, repository.data.value)
        DailyRefreshReceiver.scheduleNextMidnightRefresh(this)

        // Ensure today's AI daily quote is generated once per day when app starts
        appScope.launch {
            DailyQuoteManager.ensureTodayQuote(this@ClassAlarmApp, forceRegenerate = false)
        }
    }
}
