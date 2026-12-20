package app.puriyum.core.data.usecase

/** Identifier stored on models and features when no neural encoder is active (MFCC-only fallback). */
public const val MFCC_ONLY_ENCODER_ID: String = "mfcc-only"

/** Current stored feature extraction schema version (source of truth 12.4). */
public const val CURRENT_FEATURE_VERSION: Int = 1

/** Stages of [TrainVoiceModelUseCase] in execution order (source of truth 14.1). */
public enum class TrainingStage {
    /** Reading active phrases, takes, and cached features or encrypted WAV audio (0% to 10%). */
    LOAD,

    /** Extracting MFCC and optional Whisper embeddings for uncached takes (10% to 60%). */
    ENCODE,

    /** Training the personal multinomial logistic regression head (60% to 85%). */
    TRAIN,

    /** Running leave-one-take-out calibration, phrase quality analysis, and model persistence (85% to 100%). */
    VALIDATE,
}

/**
 * Progress snapshot emitted during on-device training.
 *
 * @property stage Current pipeline stage.
 * @property fraction Overall progress in `[0f, 1f]`.
 * @property completedItems Items finished in the current stage.
 * @property totalItems Total items expected in the current stage.
 */
public data class TrainingProgress(
    val stage: TrainingStage,
    val fraction: Float,
    val completedItems: Int,
    val totalItems: Int,
)

/** Expected failure reasons from [TrainVoiceModelUseCase]. Never contains audio or phrase text. */
public sealed interface TrainingError {
    /** No usable takes could be loaded for training. */
    public data object NoUsableTakes : TrainingError

    /** Reading or decoding a take's encrypted WAV file failed. */
    public data class AudioReadFailed(
        val takeId: String,
        val reason: String,
    ) : TrainingError

    /** Calibration failed because scores or distances were invalid. */
    public data class CalibrationFailed(
        val reason: String,
    ) : TrainingError

    /** An unexpected error occurred during training; the previous active model remains unchanged. */
    public data class Unexpected(
        val reason: String,
    ) : TrainingError
}

/** Final outcome of a training run. */
public sealed interface TrainingOutcome {
    /**
     * Training finished and persisted a new active model version.
     *
     * @property modelVersion Assigned version number of the newly active model.
     * @property metrics Aggregated timing and count metrics saved with the model.
     * @property goodCount Number of phrases rated `GOOD`.
     * @property weakCount Number of phrases rated `WEAK`.
     */
    public data class Success(
        val modelVersion: Int,
        val metrics: TrainingMetrics,
        val goodCount: Int,
        val weakCount: Int,
    ) : TrainingOutcome

    /** Fewer than two phrases have usable takes, or no phrase has at least two takes for leave-one-out calibration. */
    public data object NotEnoughPhrases : TrainingOutcome

    /** Training failed for [reason]; any previous active model stays active. */
    public data class Failed(
        val reason: TrainingError,
    ) : TrainingOutcome
}

/** Event stream item emitted by [TrainVoiceModelUseCase]. */
public sealed interface TrainingEvent {
    /** Intermediate progress update. */
    public data class Progress(
        val progress: TrainingProgress,
    ) : TrainingEvent

    /** Terminal event carrying the training result. */
    public data class Completed(
        val outcome: TrainingOutcome,
    ) : TrainingEvent
}
