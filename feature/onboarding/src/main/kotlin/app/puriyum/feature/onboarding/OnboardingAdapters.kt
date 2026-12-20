package app.puriyum.feature.onboarding

import app.puriyum.core.data.seed.SeedPackResult
import app.puriyum.core.data.usecase.LearnConfirmedResult
import app.puriyum.core.data.usecase.RecogniseOutcome
import app.puriyum.core.data.usecase.TrainingEvent
import app.puriyum.core.model.PhraseId
import kotlinx.coroutines.flow.Flow

/** Supplies the bundled seed phrase pack so ViewModels stay unit-testable without an Android Context. */
public fun interface SeedPackSource {
    /** Reads and validates the seed pack. */
    public fun load(): SeedPackResult
}

/** Reports whether airplane mode is currently enabled on the device. */
public fun interface AirplaneModeStatus {
    /** True when airplane mode is turned on. */
    public fun isAirplaneModeOn(): Boolean
}

/** Thin seam over `TrainVoiceModelUseCase` for deterministic ViewModel testing. */
public fun interface VoiceModelTrainer {
    /** Runs the training pipeline and emits progress and completion events. */
    public fun execute(): Flow<TrainingEvent>
}

/** Thin seam over `RecogniseUtteranceUseCase` for deterministic ViewModel testing. */
public fun interface UtteranceRecognizer {
    /** Recognises one mono 16 kHz utterance in `[-1, 1]`. */
    public suspend fun recognise(samples: FloatArray): RecogniseOutcome
}

/** Thin seam over `LearnFromConfirmedUseCase` for deterministic ViewModel testing. */
public fun interface ConfirmedSampleLearner {
    /** Stores a confirmed utterance for [phraseId]. */
    public suspend fun confirm(
        utteranceId: String,
        phraseId: PhraseId,
    ): LearnConfirmedResult
}
