package com.example

import com.example.data.ExamConfigRepository
import com.example.data.NetworkExamConfigRepository
import com.example.data.RemoteExamConfig
import com.example.ui.ConfigSyncStatus
import com.example.ui.ExamBrowserViewModel
import com.example.ui.ExamScreenRoute
import com.example.ui.ExamUrlValidator
import com.example.ui.UrlValidationError
import com.example.ui.UrlValidationResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ExampleUnitTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun urlValidatorAlwaysPrependsHttpsWhenMissingScheme() {
        assertEquals(
            UrlValidationResult.Valid("https://ujian.sekolah.sch.id"),
            ExamUrlValidator.validateAndNormalize("ujian.sekolah.sch.id"),
        )
        assertEquals(
            UrlValidationResult.Valid("https://192.168.1.10:8080/cbt"),
            ExamUrlValidator.validateAndNormalize("192.168.1.10:8080/cbt"),
        )
        assertEquals(
            UrlValidationResult.Valid("http://ujian.local/tes"),
            ExamUrlValidator.validateAndNormalize("http://ujian.local/tes"),
        )
        assertEquals(
            UrlValidationResult.Invalid(UrlValidationError.EMPTY),
            ExamUrlValidator.validateAndNormalize("   "),
        )
        assertEquals(
            UrlValidationResult.Invalid(UrlValidationError.INVALID_SCHEME),
            ExamUrlValidator.validateAndNormalize("javascript:alert(1)"),
        )
    }

    @Test
    fun remoteConfigSyncPopulatesDefaultUrlAndDynamicExitPassword() = runTest {
        val fakeRepo = object : ExamConfigRepository {
            override suspend fun fetchConfig(): RemoteExamConfig = RemoteExamConfig(
                exitPassword = "SMK2026EXIT",
                defaultUrl = "https://cbt.smkut.sch.id",
                isFromServer = true,
            )
        }

        val viewModel = ExamBrowserViewModel(configRepository = fakeRepo)
        advanceUntilIdle()

        assertEquals(ConfigSyncStatus.SYNCED, viewModel.uiState.value.configSyncStatus)
        assertEquals("SMK2026EXIT", viewModel.uiState.value.activeExitPassword)
        assertEquals("https://cbt.smkut.sch.id", viewModel.uiState.value.urlInput)

        viewModel.onStartExam()
        advanceUntilIdle()
        assertEquals(ExamScreenRoute.Exam("https://cbt.smkut.sch.id"), viewModel.uiState.value.screen)

        // Wrong password cannot exit
        viewModel.onRequestExit()
        viewModel.onExitPasswordChange("998877")
        assertFalse(viewModel.onConfirmExit())
        assertTrue(viewModel.uiState.value.exitPasswordError)

        // Dynamic server password exits cleanly
        viewModel.onExitPasswordChange("SMK2026EXIT")
        assertTrue(viewModel.onConfirmExit())
        assertEquals(ExamScreenRoute.Home, viewModel.uiState.value.screen)
    }

    @Test
    fun fallbackPassword998877WorksWhenServerFailsAndProtectsAlarmSilence() = runTest {
        val failingRepo = object : ExamConfigRepository {
            override suspend fun fetchConfig(): RemoteExamConfig = RemoteExamConfig(
                exitPassword = NetworkExamConfigRepository.FALLBACK_EXIT_PASSWORD,
                defaultUrl = null,
                isFromServer = false,
            )
        }

        val viewModel = ExamBrowserViewModel(configRepository = failingRepo)
        advanceUntilIdle()

        assertEquals(ConfigSyncStatus.FALLBACK, viewModel.uiState.value.configSyncStatus)
        assertEquals("998877", viewModel.uiState.value.activeExitPassword)

        viewModel.onUrlInputChange("ujian.smkut.sch.id")
        viewModel.onStartExam()
        advanceUntilIdle()

        // Opening Exit dialog does not false-trigger alarm
        viewModel.onRequestExit()
        assertFalse(viewModel.onUnauthorizedFocusLoss(fromPause = false))
        assertFalse(viewModel.uiState.value.isCheatWarningActive)

        // Unauthorized pause triggers alarm warning
        assertTrue(viewModel.onUnauthorizedFocusLoss(fromPause = true))
        assertTrue(viewModel.uiState.value.isCheatWarningActive)
        assertEquals(1, viewModel.uiState.value.cheatViolationCount)

        // Wrong password cannot silence alarm
        viewModel.onAlarmPasswordChange("12345")
        assertFalse(viewModel.onConfirmSilenceAlarm())
        assertTrue(viewModel.uiState.value.alarmPasswordError)
        assertTrue(viewModel.uiState.value.isCheatWarningActive)

        // Fallback password 998877 silences alarm and resumes exam
        viewModel.onAlarmPasswordChange("998877")
        assertTrue(viewModel.onConfirmSilenceAlarm())
        assertFalse(viewModel.uiState.value.isCheatWarningActive)
        assertTrue(viewModel.uiState.value.screen is ExamScreenRoute.Exam)
    }
}
