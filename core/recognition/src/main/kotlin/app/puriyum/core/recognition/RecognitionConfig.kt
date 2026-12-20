package app.puriyum.core.recognition

import app.puriyum.core.dsp.DspConfig

/**
 * Every tunable constant of recognition (source of truth Appendix B and sections 12 to 14).
 *
 * Signal processing constants live in [dsp] and are not repeated here. Distances are dimensionless (normalised DTW),
 * probabilities are in 0..1, and time is in milliseconds unless a name says otherwise. Instances are immutable.
 *
 * @property dsp Constants of the audio pipeline, shared with `:core:dsp`.
 * @property encoderFramesPerSecond Whisper encoder output rate, 20 ms per frame.
 * @property encoderMaxFrames Most encoder frames ever used for one utterance (30 s of Whisper input).
 * @property encoderExtraFrames Frames kept beyond the speech duration so the tail of the last word is included.
 * @property encoderPoolSize Number of encoder frames averaged into one stored frame (20 ms to 40 ms).
 * @property unitNormEpsilon Norm below which a vector is left unscaled when L2-normalising.
 * @property headScale Length `s` of the initial class weight vectors of the personal head.
 * @property headLearningRate Adam learning rate.
 * @property headBeta1 Adam first moment decay.
 * @property headBeta2 Adam second moment decay.
 * @property headAdamEpsilon Adam denominator epsilon.
 * @property headMaxEpochs Upper bound on training epochs.
 * @property headBatchSize Minibatch size.
 * @property headL2 L2 penalty strength on the head weights (the penalty is `headL2 / 2 * sum(W^2)`).
 * @property labelSmoothing Mass moved from the true class to all classes uniformly.
 * @property headEarlyStopDelta Smallest loss improvement that counts as progress.
 * @property headEarlyStopPatience Epochs without progress before training stops.
 * @property augmentPerTake Augmented copies made per stored take, `K` in section 13.2.
 * @property augmentSubsetMin Smallest fraction of embedding frames kept when re-pooling.
 * @property augmentSubsetMax Largest fraction of embedding frames kept when re-pooling.
 * @property augmentNoiseSigma Standard deviation of Gaussian noise added to a pooled vector.
 * @property augmentMixupMin Smallest mixup coefficient for the take's own share.
 * @property augmentMixupMax Largest mixup coefficient for the take's own share.
 * @property fusionWeights Default weights of MFCC, embedding and head scores.
 * @property temperature Default softmax temperature before calibration fits one.
 * @property standardiseStdFloor Smallest standard deviation used when z-scoring scores across phrases.
 * @property weightGridSteps Number of grid steps per unit of weight, 20 means steps of 0.05.
 * @property minFusionWeight Smallest weight any score may get during the grid search.
 * @property temperatureMin Lowest temperature tried.
 * @property temperatureMax Highest temperature tried.
 * @property temperatureStep Step of the temperature grid.
 * @property probabilityFloor Probability floor used inside the negative log-likelihood.
 * @property tauConfidentMin Lowest `tauConfident` tried.
 * @property tauConfidentMax Highest `tauConfident` tried and the fallback when no value reaches the precision.
 * @property tauConfidentStep Step of the `tauConfident` search.
 * @property targetPrecision Precision that confident answers must reach on the held-out takes.
 * @property delta Required margin between the best and second best probability.
 * @property deltaStrict Margin used instead of [delta] when leave-one-out top-1 accuracy is low.
 * @property strictDeltaBelowTop1 Leave-one-out top-1 accuracy below which [deltaStrict] applies.
 * @property tauMin Lowest best probability that still yields "Did you mean".
 * @property oovFactor Multiplier on the genuine distance percentile that gives the out-of-vocabulary distance.
 * @property oovPercentile Percentile (0..1) of genuine held-out distances used for the out-of-vocabulary bound.
 * @property ambiguousMinProbability Smallest probability of an option shown in "Did you mean".
 * @property ambiguousMaxOptions Most options shown in "Did you mean".
 * @property goodMinMargin Mean held-out margin a phrase needs to count as good.
 * @property minTakesPerPhrase Takes a phrase needs before its quality can be judged.
 * @property minTakesCriticalPhrase Takes a critical phrase needs before its quality can be judged.
 * @property oftenRepeatedMinEvents Repeats within the window needed to flag a phrase.
 * @property oftenRepeatedWindowMillis Length of the usage window, 7 days.
 * @property oftenRepeatedFollowMillis Longest gap between an unresolved attempt and the choice that repeats it.
 * @property oftenRepeatedMinShare Share of a phrase's uses that must be repeats.
 */
public data class RecognitionConfig(
    val dsp: DspConfig = DspConfig(),
    val encoderFramesPerSecond: Int = 50,
    val encoderMaxFrames: Int = 1_500,
    val encoderExtraFrames: Int = 2,
    val encoderPoolSize: Int = 2,
    val unitNormEpsilon: Float = 1e-12f,
    val headScale: Float = 10f,
    val headLearningRate: Float = 0.01f,
    val headBeta1: Float = 0.9f,
    val headBeta2: Float = 0.999f,
    val headAdamEpsilon: Float = 1e-8f,
    val headMaxEpochs: Int = 80,
    val headBatchSize: Int = 32,
    val headL2: Float = 1e-4f,
    val labelSmoothing: Float = 0.05f,
    val headEarlyStopDelta: Float = 1e-4f,
    val headEarlyStopPatience: Int = 5,
    val augmentPerTake: Int = 12,
    val augmentSubsetMin: Float = 0.70f,
    val augmentSubsetMax: Float = 0.90f,
    val augmentNoiseSigma: Float = 0.03f,
    val augmentMixupMin: Float = 0.60f,
    val augmentMixupMax: Float = 1.0f,
    val fusionWeights: FusionWeights = FusionWeights(mfcc = 0.30f, embedding = 0.45f, head = 0.25f),
    val temperature: Float = 1.0f,
    val standardiseStdFloor: Float = 1e-6f,
    val weightGridSteps: Int = 20,
    val minFusionWeight: Float = 0.10f,
    val temperatureMin: Float = 0.2f,
    val temperatureMax: Float = 3.0f,
    val temperatureStep: Float = 0.05f,
    val probabilityFloor: Float = 1e-12f,
    val tauConfidentMin: Float = 0.55f,
    val tauConfidentMax: Float = 0.95f,
    val tauConfidentStep: Float = 0.01f,
    val targetPrecision: Float = 0.97f,
    val delta: Float = 0.20f,
    val deltaStrict: Float = 0.30f,
    val strictDeltaBelowTop1: Float = 0.85f,
    val tauMin: Float = 0.25f,
    val oovFactor: Float = 1.3f,
    val oovPercentile: Float = 0.95f,
    val ambiguousMinProbability: Float = 0.05f,
    val ambiguousMaxOptions: Int = 3,
    val goodMinMargin: Float = 0.15f,
    val minTakesPerPhrase: Int = 2,
    val minTakesCriticalPhrase: Int = 3,
    val oftenRepeatedMinEvents: Int = 3,
    val oftenRepeatedWindowMillis: Long = DEFAULT_OFTEN_REPEATED_WINDOW_MILLIS,
    val oftenRepeatedFollowMillis: Long = 60_000L,
    val oftenRepeatedMinShare: Float = 0.30f,
)

private const val MILLIS_PER_SECOND = 1_000L
private const val SECONDS_PER_MINUTE = 60L
private const val MINUTES_PER_HOUR = 60L
private const val HOURS_PER_DAY = 24L
private const val OFTEN_REPEATED_WINDOW_DAYS = 7L
private const val DEFAULT_OFTEN_REPEATED_WINDOW_MILLIS =
    OFTEN_REPEATED_WINDOW_DAYS * HOURS_PER_DAY * MINUTES_PER_HOUR * SECONDS_PER_MINUTE * MILLIS_PER_SECOND
