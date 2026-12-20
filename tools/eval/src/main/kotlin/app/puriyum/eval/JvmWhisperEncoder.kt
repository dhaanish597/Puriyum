package app.puriyum.eval

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import app.puriyum.core.model.AcceleratorInfo
import app.puriyum.core.model.ExecutionProvider
import app.puriyum.core.recognition.EmbeddingPooling
import app.puriyum.core.recognition.EncodedUtterance
import app.puriyum.core.recognition.EncoderInfo
import app.puriyum.core.recognition.NeuralEncoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.Closeable
import java.nio.FloatBuffer
import java.nio.file.Path

/**
 * Pure JVM ONNX Runtime implementation of [NeuralEncoder] for offline evaluation of the Whisper tiny int8 encoder.
 *
 * Mirrors `:core:ml`'s `WhisperEncoder`: expects `[1, 80, 3000]` `input_features`, reads `[1, 1500, 384]`
 * `last_hidden_state`, and delegates frame selection, pair pooling and L2 normalisation to [EmbeddingPooling].
 */
class JvmWhisperEncoder(
    modelPath: Path,
    private val pooling: EmbeddingPooling = EmbeddingPooling(),
    private val intraOpThreads: Int = DEFAULT_INTRA_OP_THREADS,
) : NeuralEncoder,
    Closeable {
    private val environment: OrtEnvironment = OrtEnvironment.getEnvironment()
    private val session: OrtSession

    override val info: EncoderInfo =
        EncoderInfo(
            id = EncoderKind.WHISPER_TINY.modelEncoderId,
            dim = OUTPUT_DIM,
            frameMs = POOLED_FRAME_MS,
            accelerator = AcceleratorInfo.of(ExecutionProvider.CPU),
        )

    init {
        val options = OrtSession.SessionOptions()
        options.setIntraOpNumThreads(intraOpThreads)
        session = environment.createSession(modelPath.toString(), options)
        options.close()
    }

    override suspend fun encode(logMel: FloatArray, speechSeconds: Float): EncodedUtterance {
        require(logMel.size == INPUT_ELEMENT_COUNT) {
            "Expected $INPUT_ELEMENT_COUNT log-mel floats, got ${logMel.size}"
        }
        require(speechSeconds.isFinite() && speechSeconds >= 0f) {
            "speechSeconds must be finite and not negative"
        }
        return withContext(Dispatchers.Default) {
            val raw = runInference(logMel, speechSeconds)
            pooling.encode(raw, speechSeconds)
        }
    }

    /** Runs one zero-filled forward pass to warm ONNX Runtime kernels before timing. */
    suspend fun warmUp() {
        val zeros = FloatArray(INPUT_ELEMENT_COUNT)
        withContext(Dispatchers.Default) {
            val shape = longArrayOf(BATCH_SIZE, INPUT_MELS.toLong(), INPUT_FRAMES.toLong())
            OnnxTensor.createTensor(environment, FloatBuffer.wrap(zeros), shape).use { input ->
                session.run(mapOf(INPUT_NAME to input)).use {
                    // Warm-up output is discarded.
                }
            }
        }
    }

    override fun close() {
        session.close()
    }

    private fun runInference(logMel: FloatArray, speechSeconds: Float): Array<FloatArray> {
        val shape = longArrayOf(BATCH_SIZE, INPUT_MELS.toLong(), INPUT_FRAMES.toLong())
        OnnxTensor.createTensor(environment, FloatBuffer.wrap(logMel), shape).use { input ->
            session.run(mapOf(INPUT_NAME to input)).use { result ->
                val optional = result.get(OUTPUT_NAME)
                check(optional.isPresent) { "Missing encoder output tensor '$OUTPUT_NAME'" }
                val tensor = checkNotNull(optional.get() as? OnnxTensor) { "Output '$OUTPUT_NAME' is not OnnxTensor" }
                return readFrames(tensor, speechSeconds)
            }
        }
    }

    private fun readFrames(tensor: OnnxTensor, speechSeconds: Float): Array<FloatArray> {
        val shape = tensor.info.shape
        check(shape.size == OUTPUT_RANK && shape[0] == BATCH_SIZE) {
            "Unexpected output tensor shape: ${shape.contentToString()}"
        }
        val available = shape[1].toInt()
        val dim = shape[2].toInt()
        check(dim == OUTPUT_DIM) { "Expected output dim $OUTPUT_DIM, got $dim" }
        val keep = pooling.framesToKeep(speechSeconds, available)
        val buffer = tensor.floatBuffer.duplicate()
        buffer.rewind()
        return Array(keep) {
            FloatArray(dim).also { buffer.get(it) }
        }
    }

    companion object {
        private const val INPUT_NAME = "input_features"
        private const val OUTPUT_NAME = "last_hidden_state"
        private const val BATCH_SIZE = 1L
        private const val OUTPUT_RANK = 3
        private const val INPUT_MELS = 80
        private const val INPUT_FRAMES = 3_000
        private const val INPUT_ELEMENT_COUNT = INPUT_MELS * INPUT_FRAMES
        private const val OUTPUT_DIM = 384
        private const val POOLED_FRAME_MS = 40
        private const val DEFAULT_INTRA_OP_THREADS = 4
    }
}
