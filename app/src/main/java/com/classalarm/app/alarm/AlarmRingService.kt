package com.classalarm.app.alarm

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import com.classalarm.app.R
import com.classalarm.app.data.ScheduleRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class AlarmRingService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var mediaPlayer: MediaPlayer? = null
    private var vibrator: Vibrator? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var autoStopJob: Job? = null

    private var currentCourseName: String = "早课起床"
    private var currentClassTime: String = ""
    private var currentLocation: String = ""
    private var currentIsTest: Boolean = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_DISMISS -> {
                stopRingingAndScheduleNext()
                return START_NOT_STICKY
            }
            ACTION_SNOOZE -> {
                AutoAlarmScheduler.scheduleSnooze(
                    context = this,
                    courseName = currentCourseName,
                    classTime = currentClassTime,
                    location = currentLocation,
                    minutes = 10
                )
                stopRingingOnly()
                return START_NOT_STICKY
            }
            else -> {
                currentCourseName = intent?.getStringExtra(AutoAlarmScheduler.EXTRA_COURSE_NAME) ?: "早课起床"
                currentClassTime = intent?.getStringExtra(AutoAlarmScheduler.EXTRA_CLASS_TIME) ?: ""
                currentLocation = intent?.getStringExtra(AutoAlarmScheduler.EXTRA_LOCATION) ?: ""
                val alarmTime = intent?.getStringExtra(AutoAlarmScheduler.EXTRA_ALARM_TIME) ?: ""
                currentIsTest = intent?.getBooleanExtra(AutoAlarmScheduler.EXTRA_IS_TEST, false) ?: false

                startForegroundAlarm(currentCourseName, currentClassTime, currentLocation, alarmTime)
                acquireWakeLock()
                startAlarmSoundAndVibration()
                launchFullScreenRingActivity(currentCourseName, currentClassTime, currentLocation, alarmTime)

                autoStopJob?.cancel()
                autoStopJob = serviceScope.launch {
                    delay(10 * 60 * 1000L) // Safety auto-stop after 10 minutes
                    stopRingingAndScheduleNext()
                }
                return START_NOT_STICKY
            }
        }
    }

    private fun startForegroundAlarm(
        courseName: String,
        classTime: String,
        location: String,
        alarmTime: String
    ) {
        ensureAlarmChannel()

        val fullScreenIntent = Intent(this, AlarmRingActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            putExtra(AutoAlarmScheduler.EXTRA_COURSE_NAME, courseName)
            putExtra(AutoAlarmScheduler.EXTRA_CLASS_TIME, classTime)
            putExtra(AutoAlarmScheduler.EXTRA_LOCATION, location)
            putExtra(AutoAlarmScheduler.EXTRA_ALARM_TIME, alarmTime)
        }
        val fullScreenPi = PendingIntent.getActivity(
            this,
            5001,
            fullScreenIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val dismissPi = PendingIntent.getService(
            this,
            5002,
            Intent(this, AlarmRingService::class.java).apply { action = ACTION_DISMISS },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val snoozePi = PendingIntent.getService(
            this,
            5003,
            Intent(this, AlarmRingService::class.java).apply { action = ACTION_SNOOZE },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val subtitle = buildString {
            if (classTime.isNotBlank()) append("$classTime 上课")
            if (location.isNotBlank()) {
                if (isNotEmpty()) append(" · ")
                append(location)
            }
            if (isEmpty()) append("该起床准备上课啦！")
        }

        val notification = NotificationCompat.Builder(this, ALARM_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_alarm)
            .setContentTitle("⏰ 早课闹钟 · $courseName")
            .setContentText(subtitle)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            .setFullScreenIntent(fullScreenPi, true)
            .setContentIntent(fullScreenPi)
            .addAction(0, "关闭闹钟", dismissPi)
            .addAction(0, "再睡10分钟", snoozePi)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                ALARM_NOTIF_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            )
        } else {
            startForeground(ALARM_NOTIF_ID, notification)
        }
    }

    private fun launchFullScreenRingActivity(
        courseName: String,
        classTime: String,
        location: String,
        alarmTime: String
    ) {
        val intent = Intent(this, AlarmRingActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            putExtra(AutoAlarmScheduler.EXTRA_COURSE_NAME, courseName)
            putExtra(AutoAlarmScheduler.EXTRA_CLASS_TIME, classTime)
            putExtra(AutoAlarmScheduler.EXTRA_LOCATION, location)
            putExtra(AutoAlarmScheduler.EXTRA_ALARM_TIME, alarmTime)
        }
        runCatching { startActivity(intent) }
    }

    private fun ensureAlarmChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                ALARM_CHANNEL_ID,
                "课表自动早起闹钟",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "自动早起闹钟到点全屏提醒与铃声控制"
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                setBypassDnd(true)
                setSound(null, null) // Sound handled directly via USAGE_ALARM MediaPlayer
                enableVibration(false)
            }
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(channel)
        }
    }

    private fun acquireWakeLock() {
        runCatching {
            val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
            wakeLock = pm.newWakeLock(
                PowerManager.PARTIAL_WAKE_LOCK,
                "ClassAlarm::AutoAlarmWakeLock"
            ).apply {
                acquire(10 * 60 * 1000L)
            }
        }
    }

    private fun startAlarmSoundAndVibration() {
        stopAudioAndVibration()

        // 1. System default alarm ringtone on USAGE_ALARM stream (rings even when phone is on silent!)
        runCatching {
            val alarmUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)

            if (alarmUri != null) {
                mediaPlayer = MediaPlayer().apply {
                    setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ALARM)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    setDataSource(this@AlarmRingService, alarmUri)
                    isLooping = true
                    prepare()
                    start()
                }
            }
        }

        // 2. Wake-up vibration pattern
        runCatching {
            vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
                vm.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            }
            val pattern = longArrayOf(0, 600, 400, 600, 1000)
            vibrator?.vibrate(VibrationEffect.createWaveform(pattern, 0))
        }
    }

    private fun stopAudioAndVibration() {
        runCatching {
            mediaPlayer?.stop()
            mediaPlayer?.release()
        }
        mediaPlayer = null
        runCatching { vibrator?.cancel() }
        vibrator = null
    }

    private fun stopRingingAndScheduleNext() {
        stopRingingOnly()
        if (!currentIsTest) {
            val snapshot = ScheduleRepository.loadSnapshot(this)
            AutoAlarmScheduler.syncNextAlarm(this, snapshot)
        }
    }

    private fun stopRingingOnly() {
        autoStopJob?.cancel()
        stopAudioAndVibration()
        runCatching {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        }
        wakeLock = null
        sendBroadcast(Intent(ACTION_CLOSE_RING_UI).setPackage(packageName))
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        stopAudioAndVibration()
        runCatching {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        }
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ALARM_CHANNEL_ID = "class_alarm_auto_ring"
        private const val ALARM_NOTIF_ID = 5000

        const val ACTION_START_RING = "com.classalarm.app.ACTION_START_RING"
        const val ACTION_DISMISS = "com.classalarm.app.ACTION_DISMISS_RING"
        const val ACTION_SNOOZE = "com.classalarm.app.ACTION_SNOOZE_RING"
        const val ACTION_CLOSE_RING_UI = "com.classalarm.app.ACTION_CLOSE_RING_UI"
    }
}
