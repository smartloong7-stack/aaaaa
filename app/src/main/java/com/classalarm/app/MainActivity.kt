package com.classalarm.app

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessAlarm
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.EventNote
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.classalarm.app.notification.LockScreenCardManager
import com.classalarm.app.ui.screens.AiAssistantTab
import com.classalarm.app.ui.screens.AlarmTab
import com.classalarm.app.ui.screens.EventsTab
import com.classalarm.app.ui.screens.ScheduleTab
import com.classalarm.app.ui.screens.SettingsTab
import com.classalarm.app.ui.theme.ClassAlarmTheme

private data class NavTab(
    val title: String,
    val icon: ImageVector
)

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    private val notificationPermLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.refreshExternalSurfaces()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            viewModel.appData.value.settings.lockScreenCardEnabled &&
            !LockScreenCardManager.hasNotificationPermission(this)
        ) {
            notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            viewModel.refreshExternalSurfaces()
        }

        setContent {
            ClassAlarmTheme {
                ClassAlarmRootScreen(viewModel = viewModel)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ClassAlarmRootScreen(viewModel: MainViewModel) {
    val appData by viewModel.appData.collectAsStateWithLifecycle()
    val assistantState by viewModel.assistantState.collectAsStateWithLifecycle()
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }

    val tabs = listOf(
        NavTab("闹钟", Icons.Default.AccessAlarm),
        NavTab("课表", Icons.Default.CalendarMonth),
        NavTab("日程", Icons.Default.EventNote),
        NavTab("AI助手", Icons.Default.AutoAwesome),
        NavTab("设置", Icons.Default.Settings)
    )

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = when (selectedTab) {
                            0 -> "课表闹钟"
                            1 -> "当日课表与日程"
                            2 -> "日程管理"
                            3 -> "AI 智能助手"
                            else -> "偏好设置"
                        },
                        fontWeight = FontWeight.Bold
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        },
        bottomBar = {
            NavigationBar {
                tabs.forEachIndexed { index, tab ->
                    NavigationBarItem(
                        selected = selectedTab == index,
                        onClick = { selectedTab = index },
                        icon = { Icon(tab.icon, contentDescription = tab.title) },
                        label = { Text(tab.title) }
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (selectedTab) {
                0 -> AlarmTab(
                    appData = appData,
                    onAutoAlarmToggle = viewModel::updateAutoAlarmEnabled,
                    onMorningOnlyToggle = viewModel::updateMorningOnlyAlarm,
                    onLeadMinutesChange = viewModel::updateLeadMinutes,
                    onAlarmWritten = viewModel::markAlarmWritten,
                    onGoToAi = { selectedTab = 3 },
                    onGoToEvents = { selectedTab = 2 }
                )
                1 -> ScheduleTab(
                    appData = appData,
                    onUpsertCourse = viewModel::upsertCourse,
                    onDeleteCourse = viewModel::deleteCourse,
                    onUpsertEvent = viewModel::upsertEvent,
                    onToggleEventCompleted = viewModel::toggleEventCompleted,
                    onDeleteEvent = viewModel::deleteEvent,
                    onPickBackgroundImage = viewModel::setScheduleBackgroundImage,
                    onClearBackgroundImage = viewModel::clearScheduleBackgroundImage,
                    onSelectBackgroundPreset = viewModel::updateScheduleBgPreset,
                    onUpdateBackgroundOverlayAlpha = viewModel::updateScheduleBgOverlayAlpha
                )
                2 -> EventsTab(
                    appData = appData,
                    onUpsertEvent = viewModel::upsertEvent,
                    onToggleCompleted = viewModel::toggleEventCompleted,
                    onDeleteEvent = viewModel::deleteEvent,
                    onGoToAi = { selectedTab = 3 }
                )
                3 -> AiAssistantTab(
                    appData = appData,
                    state = assistantState,
                    onUpdateAiConfig = viewModel::updateAiConfig,
                    onTestConnection = viewModel::testAiConnection,
                    onSendInstruction = viewModel::sendAiInstruction,
                    onParseText = viewModel::parseTextToPendingPlan,
                    onUpdatePendingCourse = viewModel::updatePendingCourse,
                    onRemovePendingCourse = viewModel::removePendingCourse,
                    onUpdatePendingEvent = viewModel::updatePendingEvent,
                    onRemovePendingEvent = viewModel::removePendingEvent,
                    onToggleReplaceAll = viewModel::togglePendingReplaceAll,
                    onCommitPlan = viewModel::commitPendingPlan,
                    onDiscardPlan = viewModel::discardPendingPlan,
                    onExportJson = viewModel::exportAllJson
                )
                4 -> SettingsTab(
                    appData = appData,
                    isTestingAi = assistantState.isTestingConnection,
                    isRefreshingQuote = assistantState.isRefreshingQuote,
                    aiStatusMessage = assistantState.statusMessage,
                    aiErrorMessage = assistantState.errorMessage,
                    onUpdateSemesterStart = viewModel::updateSemesterStart,
                    onUpdateTotalWeeks = viewModel::updateTotalWeeks,
                    onUpdateLockScreenCard = viewModel::updateLockScreenCardEnabled,
                    onUpdateSilentAlarmMode = viewModel::updateSilentAlarmMode,
                    onUpdateQuickVoiceAutoCommit = viewModel::updateQuickVoiceAutoCommit,
                    onUpdateDailyQuoteEnabled = viewModel::updateDailyQuoteEnabled,
                    onRegenerateDailyQuote = viewModel::regenerateDailyQuote,
                    onUpdateAiConfig = viewModel::updateAiConfig,
                    onTestAiConnection = viewModel::testAiConnection,
                    onPickBackgroundImage = viewModel::setScheduleBackgroundImage,
                    onClearBackgroundImage = viewModel::clearScheduleBackgroundImage,
                    onUpdateBackgroundOverlayAlpha = viewModel::updateScheduleBgOverlayAlpha,
                    onUpdateSectionTime = viewModel::updateSectionTime,
                    onResetSectionTimes = viewModel::resetSectionTimes,
                    onRefreshSurfaces = viewModel::refreshExternalSurfaces,
                    onClearWrittenMarks = viewModel::clearWrittenMarks
                )
            }
        }
    }
}
