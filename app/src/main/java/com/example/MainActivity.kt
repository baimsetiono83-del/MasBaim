package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.ExamBrowserViewModel
import com.example.ui.ExamScreenRoute
import com.example.ui.exam.ExamAlarmManager
import com.example.ui.exam.ExamScreen
import com.example.ui.home.HomeScreen
import com.example.ui.theme.ExamBrowserTheme

class MainActivity : ComponentActivity() {

    private val examViewModel: ExamBrowserViewModel by viewModels()
    private val examAlarmManager = ExamAlarmManager()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            ExamBrowserTheme {
                ExamBrowserApp(
                    viewModel = examViewModel,
                    onStopAlarm = { examAlarmManager.stopAlarm() },
                )
            }
        }
    }

    override fun onPause() {
        super.onPause()
        if (examViewModel.onUnauthorizedFocusLoss(fromPause = true)) {
            examAlarmManager.startAlarm(this)
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        val inExam = examViewModel.uiState.value.screen is ExamScreenRoute.Exam
        if (!inExam) return

        if (hasFocus) {
            WindowInsetsControllerCompat(window, window.decorView).apply {
                systemBarsBehavior =
                    WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                hide(WindowInsetsCompat.Type.systemBars())
            }
        } else {
            if (examViewModel.onUnauthorizedFocusLoss(fromPause = false)) {
                examAlarmManager.startAlarm(this)
            }
        }
    }

    override fun onDestroy() {
        examAlarmManager.stopAlarm()
        super.onDestroy()
    }
}

@Composable
fun ExamBrowserApp(
    viewModel: ExamBrowserViewModel,
    onStopAlarm: () -> Unit = {},
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    when (val route = uiState.screen) {
        is ExamScreenRoute.Home -> {
            HomeScreen(
                urlInput = uiState.urlInput,
                urlError = uiState.urlError,
                configSyncStatus = uiState.configSyncStatus,
                onUrlInputChange = viewModel::onUrlInputChange,
                onClearUrl = viewModel::onClearUrl,
                onStartExam = viewModel::onStartExam,
            )
        }
        is ExamScreenRoute.Exam -> {
            ExamScreen(
                examUrl = route.url,
                showExitDialog = uiState.showExitDialog,
                exitPasswordInput = uiState.exitPasswordInput,
                exitPasswordError = uiState.exitPasswordError,
                isCheatWarningActive = uiState.isCheatWarningActive,
                cheatViolationCount = uiState.cheatViolationCount,
                alarmPasswordInput = uiState.alarmPasswordInput,
                alarmPasswordError = uiState.alarmPasswordError,
                onRequestExit = viewModel::onRequestExit,
                onDismissExitDialog = viewModel::onDismissExitDialog,
                onExitPasswordChange = viewModel::onExitPasswordChange,
                onConfirmExit = {
                    if (viewModel.onConfirmExit()) {
                        onStopAlarm()
                    }
                },
                onAlarmPasswordChange = viewModel::onAlarmPasswordChange,
                onConfirmSilenceAlarm = {
                    if (viewModel.onConfirmSilenceAlarm()) {
                        onStopAlarm()
                    }
                },
                onConfirmExitFromAlarm = {
                    if (viewModel.onConfirmExitFromAlarm()) {
                        onStopAlarm()
                    }
                },
            )
        }
    }
}
