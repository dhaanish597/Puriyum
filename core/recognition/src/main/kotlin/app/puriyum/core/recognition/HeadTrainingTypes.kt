package app.puriyum.core.recognition

import app.puriyum.core.model.PhraseId

/**
 * One stored take as the head trainer needs it.
 *
 * Embedding frames are kept next to the pooled vector because augmentation re-pools a random subset of the frames.
 * The arrays are read, never modified.
 *
 * @property phraseId The phrase the take belongs to.
 * @property frames `T x D` L2-normalised embedding frames of the take.
 * @property pooled Pooled vector of the take, size `2D`.
 */
public class TrainingTake(
    public val phraseId: PhraseId,
    public val frames: Array<FloatArray>,
    public val pooled: FloatArray,
)

/**
 * Progress after one training epoch.
 *
 * @property epoch Epoch just finished, counted from 1.
 * @property maxEpochs Upper bound on epochs.
 * @property loss Mean training loss of the epoch including the L2 penalty.
 */
public data class HeadProgress(
    val epoch: Int,
    val maxEpochs: Int,
    val loss: Float,
)

/**
 * Outcome of training the head.
 *
 * @property head The trained head.
 * @property epochs Epochs actually run, at most the configured maximum.
 * @property finalLoss Training loss of the last epoch.
 * @property trainAccuracy Fraction of the original, unaugmented takes the head classifies correctly, 0..1.
 * @property wallMillis Wall clock time of training in milliseconds.
 * @property stoppedEarly True when the loss stopped improving before the epoch limit.
 */
public data class HeadTrainingResult(
    val head: PersonalHead,
    val epochs: Int,
    val finalLoss: Float,
    val trainAccuracy: Float,
    val wallMillis: Long,
    val stoppedEarly: Boolean,
)
