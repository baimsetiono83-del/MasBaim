package com.example.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ExamConfigRepository
import com.example.data.NetworkExamConfigRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.net.URI

sealed interface ExamScreenRoute {
    data object Home : ExamScreenRoute
    data class Exam(val url: String) : ExamScreenRoute
}

enum class UrlValidationError {
    EMPTY,
    INVALID_SCHEME,
    INVALID_FORMAT,
}

enum class ConfigSyncStatus {
    LOADING,
    SYNCED,
    FALLBACK,
}

sealed interface UrlValidationResult {
    data class Valid(val normalizedUrl: String) : UrlValidationResult
    data class Invalid(val error: UrlValidationError) : UrlValidationResult
}

data class ExamBrowserUiState(
    val screen: ExamScreenRoute = ExamScreenRoute.Home,
    val urlInput: String = "",
    val urlError: UrlValidationError? = null,
    val activeExitPassword: String = NetworkExamConfigRepository.FALLBACK_EXIT_PASSWORD,
    val configSyncStatus: ConfigSyncStatus = ConfigSyncStatus.LOADING,
    val showExitDialog: Boolean = false,
    val exitPasswordInput: String = "",
    val exitPasswordError: Boolean = false,
    val isCheatWarningActive: Boolean = false,
    val cheatViolationCount: Int = 0,
    val alarmPasswordInput: String = "",
    val alarmPasswordError: Boolean = false,
)

object ExamUrlValidator {
    private val schemeRegex = Regex("^[a-zA-Z][a-zA-Z0-9+.-]*:")
    private val hostCharRegex = Regex("^[a-zA-Z0-9.-]+$")

    fun validateAndNormalize(rawInput: String): UrlValidationResult {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) {
            return UrlValidationResult.Invalid(UrlValidationError.EMPTY)
        }
        if (trimmed.any { it.isWhitespace() }) {
            return UrlValidationResult.Invalid(UrlValidationError.INVALID_FORMAT)
        }

        val candidate = if (schemeRegex.containsMatchIn(trimmed)) {
            val lower = trimmed.lowercase()
            if (!lower.startsWith("http://") && !lower.startsWith("https://")) {
                return UrlValidationResult.Invalid(UrlValidationError.INVALID_SCHEME)
            }
            trimmed
        } else {
            "https://$trimmed"
        }

        return try {
            val uri = URI(candidate)
            val scheme = uri.scheme?.lowercase()
            val host = uri.host
            when {
                scheme != "http" && scheme != "https" -> {
                    UrlValidationResult.Invalid(UrlValidationError.INVALID_SCHEME)
                }
                host.isNullOrBlank() || !hostCharRegex.matches(host) -> {
                    UrlValidationResult.Invalid(UrlValidationError.INVALID_FORMAT)
                }
                !host.equals("localhost", ignoreCase = true) && !host.contains('.') -> {
                    UrlValidationResult.Invalid(UrlValidationError.INVALID_FORMAT)
                }
                else -> UrlValidationResult.Valid(candidate)
            }
        } catch (_: Exception) {
            UrlValidationResult.Invalid(UrlValidationError.INVALID_FORMAT)
        }
    }
}

class ExamBrowserViewModel(
    private val configRepository: ExamConfigRepository = NetworkExamConfigRepository(),
) : ViewModel() {

    private val _uiState = MutableStateFlow(ExamBrowserUiState())
    val uiState: StateFlow<ExamBrowserUiState> = _uiState.asStateFlow()

    init {
        syncRemoteConfig(autoFillEmptyUrl = true)
    }

    fun syncRemoteConfig(autoFillEmptyUrl: Boolean = true) {
        viewModelScope.launch {
            _uiState.update { state ->
                if (state.configSyncStatus == ConfigSyncStatus.SYNCED) {
                    state
                } else {
                    state.copy(configSyncStatus = ConfigSyncStatus.LOADING)
                }
            }

            val config = configRepository.fetchConfig()
            _uiState.update { state ->
                if (config.isFromServer) {
                    val shouldFillUrl =
                        autoFillEmptyUrl && state.urlInput.isBlank() && !config.defaultUrl.isNullOrBlank()
                    state.copy(
                        activeExitPassword = config.exitPassword,
                        configSyncStatus = ConfigSyncStatus.SYNCED,
                        urlInput = if (shouldFillUrl) config.defaultUrl!! else state.urlInput,
                        urlError = if (shouldFillUrl) null else state.urlError,
                    )
                } else {
                    // Keep previously synced server password if available; otherwise use fallback 998877
                    val nextStatus = if (state.configSyncStatus == ConfigSyncStatus.SYNCED) {
                        ConfigSyncStatus.SYNCED
                    } else {
                        ConfigSyncStatus.FALLBACK
                    }
                    val nextPassword = if (state.configSyncStatus == ConfigSyncStatus.SYNCED) {
                        state.activeExitPassword
                    } else {
                        NetworkExamConfigRepository.FALLBACK_EXIT_PASSWORD
                    }
                    state.copy(
                        activeExitPassword = nextPassword,
                        configSyncStatus = nextStatus,
                    )
                }
            }
        }
    }

    fun onUrlInputChange(newValue: String) {
        _uiState.update { state ->
            state.copy(
                urlInput = newValue,
                urlError = null,
            )
        }
    }

    fun onClearUrl() {
        _uiState.update { state ->
            state.copy(
                urlInput = "",
                urlError = null,
            )
        }
    }

    fun onStartExam() {
        val currentUrl = _uiState.value.urlInput
        // Always refresh remote password configuration in the background when starting exam
        syncRemoteConfig(autoFillEmptyUrl = currentUrl.isBlank())

        val result = ExamUrlValidator.validateAndNormalize(currentUrl)
        when (result) {
            is UrlValidationResult.Valid -> {
                _uiState.update { state ->
                    state.copy(
                        screen = ExamScreenRoute.Exam(url = result.normalizedUrl),
                        urlInput = result.normalizedUrl,
                        urlError = null,
                        showExitDialog = false,
                        exitPasswordInput = "",
                        exitPasswordError = false,
                        isCheatWarningActive = false,
                        cheatViolationCount = 0,
                        alarmPasswordInput = "",
                        alarmPasswordError = false,
                    )
                }
            }
            is UrlValidationResult.Invalid -> {
                _uiState.update { state ->
                    state.copy(urlError = result.error)
                }
            }
        }
    }

    fun onRequestExit() {
        _uiState.update { state ->
            state.copy(
                showExitDialog = true,
                exitPasswordInput = "",
                exitPasswordError = false,
            )
        }
    }

    fun onDismissExitDialog() {
        _uiState.update { state ->
            state.copy(
                showExitDialog = false,
                exitPasswordInput = "",
                exitPasswordError = false,
            )
        }
    }

    fun onExitPasswordChange(newValue: String) {
        _uiState.update { state ->
            state.copy(
                exitPasswordInput = newValue,
                exitPasswordError = false,
            )
        }
    }

    /**
     * Verifies proctor exit password against the active server password (or fallback 998877).
     * Returns true if exam session was exited cleanly.
     */
    fun onConfirmExit(): Boolean {
        val state = _uiState.value
        return if (state.exitPasswordInput == state.activeExitPassword) {
            _uiState.update { current ->
                current.copy(
                    screen = ExamScreenRoute.Home,
                    showExitDialog = false,
                    exitPasswordInput = "",
                    exitPasswordError = false,
                    isCheatWarningActive = false,
                    cheatViolationCount = 0,
                    alarmPasswordInput = "",
                    alarmPasswordError = false,
                )
            }
            true
        } else {
            _uiState.update { current ->
                current.copy(exitPasswordError = true)
            }
            false
        }
    }

    /**
     * Called when Activity loses focus or pauses during an active exam session.
     * Returns true if an unauthorized exit/focus-loss attempt was detected and alarm should sound.
     */
    fun onUnauthorizedFocusLoss(fromPause: Boolean): Boolean {
        val state = _uiState.value
        if (state.screen !is ExamScreenRoute.Exam) return false
        // Do not trigger a false alarm when the user legitimately opens the Exit password dialog
        if (!fromPause && state.showExitDialog) return false

        if (!state.isCheatWarningActive) {
            _uiState.update { current ->
                current.copy(
                    isCheatWarningActive = true,
                    showExitDialog = false,
                    cheatViolationCount = current.cheatViolationCount + 1,
                    alarmPasswordInput = "",
                    alarmPasswordError = false,
                )
            }
        }
        return true
    }

    fun onAlarmPasswordChange(newValue: String) {
        _uiState.update { state ->
            state.copy(
                alarmPasswordInput = newValue,
                alarmPasswordError = false,
            )
        }
    }

    /**
     * Requires active exit password before silencing the anti-cheat alarm and resuming exam.
     */
    fun onConfirmSilenceAlarm(): Boolean {
        val state = _uiState.value
        return if (state.alarmPasswordInput == state.activeExitPassword) {
            _uiState.update { current ->
                current.copy(
                    isCheatWarningActive = false,
                    alarmPasswordInput = "",
                    alarmPasswordError = false,
                )
            }
            true
        } else {
            _uiState.update { current ->
                current.copy(alarmPasswordError = true)
            }
            false
        }
    }

    /**
     * Requires active exit password before silencing the anti-cheat alarm and exiting to Home.
     */
    fun onConfirmExitFromAlarm(): Boolean {
        val state = _uiState.value
        return if (state.alarmPasswordInput == state.activeExitPassword) {
            _uiState.update { current ->
                current.copy(
                    screen = ExamScreenRoute.Home,
                    showExitDialog = false,
                    exitPasswordInput = "",
                    exitPasswordError = false,
                    isCheatWarningActive = false,
                    cheatViolationCount = 0,
                    alarmPasswordInput = "",
                    alarmPasswordError = false,
                )
            }
            true
        } else {
            _uiState.update { current ->
                current.copy(alarmPasswordError = true)
            }
            false
        }
    }
}
