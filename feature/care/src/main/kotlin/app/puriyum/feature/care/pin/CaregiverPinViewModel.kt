package app.puriyum.feature.care.pin

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.puriyum.core.data.pin.PinAttempt
import app.puriyum.core.data.repo.TimeSource
import app.puriyum.core.data.settings.SettingsRepository
import app.puriyum.core.designsystem.components.PinEntry
import app.puriyum.feature.care.CareConstants
import app.puriyum.feature.care.CaregiverPinVerifier
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Step shown on the caregiver PIN screen. */
public enum class PinMode {
    /** Loading whether a PIN is already configured. */
    LOADING,

    /** First-time setup: enter a new 4-digit PIN. */
    CREATE,

    /** First-time setup: re-enter the same PIN to confirm. */
    CONFIRM,

    /** Normal gate: enter the existing 4-digit PIN. */
    UNLOCK,
}

/** Feedback message shown below the PIN dots. */
public sealed interface PinMessage {
    /** Wrong PIN attempt with updated failure count. */
    public data class Wrong(
        val failCount: Int,
        val maxAttempts: Int = CareConstants.PIN_MAX_ATTEMPTS,
    ) : PinMessage

    /** Create and confirm entries did not match. */
    public data object Mismatch : PinMessage

    /** Entry is locked out for [remainingSeconds] more seconds. */
    public data class Locked(
        val remainingSeconds: Long,
    ) : PinMessage
}

/** Immutable UI state for [CaregiverPinScreen]. */
@Immutable
public data class CaregiverPinUiState(
    val mode: PinMode = PinMode.LOADING,
    val entry: PinEntry = PinEntry(),
    val lockedRemainingSeconds: Long = 0L,
    val message: PinMessage? = null,
    val isChecking: Boolean = false,
) {
    /** True when the keypad should ignore taps. */
    val isInputDisabled: Boolean get() = mode == PinMode.LOADING || isChecking || lockedRemainingSeconds > 0L
}

/** One-shot events emitted by [CaregiverPinViewModel]. */
public sealed interface CaregiverPinEffect {
    /** PIN was created or verified; navigate to Caregiver. */
    public data object Unlocked : CaregiverPinEffect
}

/**
 * Handles caregiver PIN creation, confirmation, verification and progressive lockout countdown
 * (source of truth section 20).
 */
@HiltViewModel
public class CaregiverPinViewModel
    @Inject
    constructor(
        private val settingsRepository: SettingsRepository,
        private val pinVerifier: CaregiverPinVerifier,
        private val timeSource: TimeSource,
    ) : ViewModel() {
        private val _uiState = MutableStateFlow(CaregiverPinUiState())
        public val uiState: StateFlow<CaregiverPinUiState> = _uiState.asStateFlow()

        private val _effects = MutableSharedFlow<CaregiverPinEffect>(extraBufferCapacity = 1)
        public val effects: SharedFlow<CaregiverPinEffect> = _effects.asSharedFlow()

        private var pendingCreatePin: String? = null
        private var countdownJob: Job? = null

        init {
            viewModelScope.launch {
                val current = settingsRepository.settings.first()
                val mode = if (current.hasPin) PinMode.UNLOCK else PinMode.CREATE
                _uiState.update { it.copy(mode = mode) }
                val remainingMs = current.pinLockedUntil - timeSource.nowMillis()
                if (current.hasPin && remainingMs > 0L) {
                    startLockoutCountdown(remainingMs)
                }
            }
        }

        /** Appends a digit (0..9) and submits automatically when 4 digits are entered. */
        public fun onDigit(digit: Int) {
            val state = _uiState.value
            if (state.isInputDisabled) return
            val updated = state.entry.append(digit)
            _uiState.update { it.copy(entry = updated, message = null) }
            if (updated.isComplete) {
                viewModelScope.launch { handleCompletedEntry(state.mode, updated.digits) }
            }
        }

        /** Deletes the last entered digit. */
        public fun onBackspace() {
            val state = _uiState.value
            if (state.isInputDisabled) return
            _uiState.update { it.copy(entry = it.entry.dropLast(), message = null) }
        }

        private suspend fun handleCompletedEntry(
            mode: PinMode,
            digits: String,
        ) {
            when (mode) {
                PinMode.CREATE -> {
                    pendingCreatePin = digits
                    _uiState.update { it.copy(mode = PinMode.CONFIRM, entry = PinEntry(), message = null) }
                }

                PinMode.CONFIRM -> {
                    handleConfirm(digits)
                }

                PinMode.UNLOCK -> {
                    handleUnlock(digits)
                }

                PinMode.LOADING -> {
                    // Ignore input until initial PIN state is loaded.
                }
            }
        }

        private suspend fun handleConfirm(digits: String) {
            if (digits != pendingCreatePin) {
                pendingCreatePin = null
                _uiState.update {
                    it.copy(mode = PinMode.CREATE, entry = PinEntry(), message = PinMessage.Mismatch)
                }
                return
            }
            _uiState.update { it.copy(isChecking = true) }
            val saved = pinVerifier.setPin(digits)
            pendingCreatePin = null
            if (saved) {
                _uiState.update { it.copy(isChecking = false, entry = PinEntry()) }
                _effects.emit(CaregiverPinEffect.Unlocked)
            } else {
                _uiState.update {
                    it.copy(
                        mode = PinMode.CREATE,
                        entry = PinEntry(),
                        isChecking = false,
                        message = PinMessage.Mismatch,
                    )
                }
            }
        }

        private suspend fun handleUnlock(digits: String) {
            _uiState.update { it.copy(isChecking = true) }
            when (val result = pinVerifier.attempt(digits)) {
                PinAttempt.Success -> {
                    _uiState.update { it.copy(isChecking = false, entry = PinEntry(), message = null) }
                    _effects.emit(CaregiverPinEffect.Unlocked)
                }

                is PinAttempt.Wrong -> {
                    _uiState.update {
                        it.copy(
                            isChecking = false,
                            entry = PinEntry(),
                            message = PinMessage.Wrong(result.failCount),
                        )
                    }
                    if (result.lockedForMs > 0L) startLockoutCountdown(result.lockedForMs)
                }

                is PinAttempt.Locked -> {
                    _uiState.update { it.copy(isChecking = false, entry = PinEntry()) }
                    startLockoutCountdown(result.remainingMs)
                }

                PinAttempt.NotSet -> {
                    _uiState.update { it.copy(mode = PinMode.CREATE, isChecking = false, entry = PinEntry()) }
                }

                PinAttempt.Malformed -> {
                    _uiState.update { it.copy(isChecking = false, entry = PinEntry()) }
                }
            }
        }

        private fun startLockoutCountdown(durationMs: Long) {
            countdownJob?.cancel()
            countdownJob =
                viewModelScope.launch {
                    var remainingMs = durationMs
                    while (remainingMs > 0L) {
                        val seconds = ceilSeconds(remainingMs)
                        _uiState.update {
                            it.copy(lockedRemainingSeconds = seconds, message = PinMessage.Locked(seconds))
                        }
                        val step = minOf(remainingMs, CareConstants.MILLIS_PER_SECOND)
                        delay(step)
                        remainingMs -= step
                    }
                    _uiState.update { it.copy(lockedRemainingSeconds = 0L, message = null) }
                }
        }

        private fun ceilSeconds(ms: Long): Long =
            (ms + CareConstants.MILLIS_PER_SECOND - 1L) / CareConstants.MILLIS_PER_SECOND
    }
