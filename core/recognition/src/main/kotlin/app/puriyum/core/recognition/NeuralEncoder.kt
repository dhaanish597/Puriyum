package app.puriyum.core.recognition

import app.puriyum.core.model.AcceleratorInfo

/**
 * Describes a neural encoder so stored features can be matched to the encoder that made them.
 *
 * @property id Stable identifier such as `whisper-tiny-int8`. A change forces features to be recomputed (12.4).
 * @property dim Size `D` of one embedding frame.
 * @property frameMs Duration in milliseconds of one frame after pair pooling, 40 for Whisper.
 * @property accelerator Where the encoder runs.
 */
public data class EncoderInfo(
    val id: String,
    val dim: Int,
    val frameMs: Int,
    val accelerator: AcceleratorInfo,
)

/**
 * Embeddings of one utterance (source of truth 12.3).
 *
 * Instances own their arrays and must not be modified after construction.
 *
 * @property frames `T x D` embedding frames, 40 ms each after pair pooling. Every frame is L2-normalised, so the
 * cosine distance between two frames is `1 - dot`.
 * @property pooled Utterance vector of size `2D`: `l2norm(concat(mean(frames), std(frames)))`.
 */
public class EncodedUtterance(
    public val frames: Array<FloatArray>,
    public val pooled: FloatArray,
)

/**
 * Turns Whisper log-mel features into embeddings. Implemented on Android by `:core:ml` with ONNX Runtime and by a
 * fake in JVM tests. Implementations should call [EmbeddingPooling.encode] on the raw encoder output.
 */
public interface NeuralEncoder {
    /** Identity, size and accelerator of this encoder. */
    public val info: EncoderInfo

    /**
     * Encodes one utterance.
     *
     * @param logMel Row-major `80 x 3000` log-mel features of the 30 s padded utterance.
     * @param speechSeconds Duration of the speech in seconds, used to choose how many encoder frames to keep.
     * @return Frames and pooled vector for the utterance.
     */
    public suspend fun encode(logMel: FloatArray, speechSeconds: Float): EncodedUtterance
}
