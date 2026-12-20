package app.puriyum.core.data.settings

import app.puriyum.core.model.UiLanguage
import app.puriyum.core.model.VoiceOutput
import kotlinx.coroutines.flow.Flow

/** Reads and writes the app settings. Setters clamp numeric values to their allowed ranges. */
@Suppress("TooManyFunctions")
public interface SettingsRepository {
    /** The current settings, emitting again on every change. */
    public val settings: Flow<Settings>

    /** Sets the first-run step. */
    public suspend fun setOnboardingStep(step: OnboardingStep)

    /** Sets the interface language. */
    public suspend fun setUiLanguage(language: UiLanguage)

    /** Sets the voice that speaks. */
    public suspend fun setVoiceOutput(output: VoiceOutput)

    /** Sets the speech rate, clamped to 0.7..1.2. */
    public suspend fun setSpeechRate(rate: Float)

    /** Turns dwell-to-select on or off. */
    public suspend fun setDwellEnabled(enabled: Boolean)

    /** Sets the dwell time, clamped to 600..1500 ms. */
    public suspend fun setDwellMs(millis: Int)

    /** Turns automatic history deletion on or off. */
    public suspend fun setHistoryAutoDelete(enabled: Boolean)

    /** Allows or forbids NNAPI. */
    public suspend fun setNnapiAllowed(allowed: Boolean)

    /** Caches the accelerator decision, or clears it with null. */
    public suspend fun setAcceleratorChoice(choice: AcceleratorChoice?)

    /** Stores the caregiver PIN hash and salt (Base64) and resets the failure counter. */
    public suspend fun setCaregiverPin(
        hash: String,
        salt: String,
    )

    /** Stores the PIN failure counter and lock time. */
    public suspend fun setPinState(
        failCount: Int,
        lockedUntil: Long,
    )

    /** Removes every stored setting. Used by the wipe. */
    public suspend fun clear()
}
