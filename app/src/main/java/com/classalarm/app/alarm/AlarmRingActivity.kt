package com.classalarm.app.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessAlarm
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.classalarm.app.domain.ScheduleEngine
import com.classalarm.app.ui.theme.ClassAlarmTheme
import kotlinx.coroutines.delay
import java.time.LocalTime

class AlarmRingActivity : ComponentActivity() {

    private val closeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            finish()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        ContextCompat.registerReceiver(
            this,
            closeReceiver,
            IntentFilter(AlarmRingService.ACTION_CLOSE_RING_UI),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )

        val courseName = intent.getStringExtra(AutoAlarmScheduler.EXTRA_COURSE_NAME) ?: "早课起床"
        val classTime = intent.getStringExtra(AutoAlarmScheduler.EXTRA_CLASS_TIME) ?: ""
        val location = intent.getStringExtra(AutoAlarmScheduler.EXTRA_LOCATION) ?: ""

        setContent {
            ClassAlarmTheme(darkTheme = true) {
                AlarmRingScreen(
                    courseName = courseName,
                    classTime = classTime,
                    location = location,
                    onDismiss = {
                        startService(Intent(this, AlarmRingService::class.java).apply {
                            action = AlarmRingService.ACTION_DISMISS
                        })
                        finish()
                    },
                    onSnooze = {
                        startService(Intent(this, AlarmRingService::class.java).apply {
                            action = AlarmRingService.ACTION_SNOOZE
                        })
                        finish()
                    }
                )
            }
        }
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(closeReceiver) }
        super.onDestroy()
    }
}

@Composable
private fun AlarmRingScreen(
    courseName: String,
    classTime: String,
    location: String,
    onDismiss: () -> Unit,
    onSnooze: () -> Unit
) {
    var currentTimeText by remember { mutableStateOf(ScheduleEngine.formatTime(LocalTime.now())) }

    LaunchedEffect(Unit) {
        while (true) {
            currentTimeText = ScheduleEngine.formatTime(LocalTime.now())
            delay(5000)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF0E172A), Color(0xFF1B2B4B), Color(0xFF10192B))
                )
            )
            .padding(28.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Icon(
                Icons.Default.AccessAlarm,
                contentDescription = null,
                tint = Color(0xFF74A8FF),
                modifier = Modifier.size(56.dp)
            )

            Text(
                text = currentTimeText,
                fontSize = 68.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )

            Surface(
                shape = RoundedCornerShape(20.dp),
                color = Color.White.copy(alpha = 0.12f)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "早课起床提醒",
                        style = MaterialTheme.typography.labelLarge,
                        color = Color(0xFF9EC2FF)
                    )
                    Text(
                        text = courseName,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        textAlign = TextAlign.Center
                    )
                    val info = buildString {
                        if (classTime.isNotBlank()) append("$classTime 上课")
                        if (location.isNotBlank()) {
                            if (isNotEmpty()) append(" · ")
                            append(location)
                        }
                    }
                    if (info.isNotBlank()) {
                        Text(
                            text = info,
                            style = MaterialTheme.typography.bodyLarge,
                            color = Color(0xFFD6E2F5)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(28.dp))

            Button(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(60.dp),
                shape = RoundedCornerShape(18.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1E63E9)),
                onClick = onDismiss
            ) {
                Text(
                    text = "关闭闹钟，准备起床",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            }

            OutlinedButton(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp),
                shape = RoundedCornerShape(18.dp),
                onClick = onSnooze
            ) {
                Text(
                    text = "再睡 10 分钟",
                    fontSize = 16.sp,
                    color = Color(0xFFDCE8FF)
                )
            }
        }
    }
}
