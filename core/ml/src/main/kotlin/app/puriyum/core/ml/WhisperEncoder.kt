package app.puriyum.core.ml

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import app.puriyum.core.model.AcceleratorInfo
import app.puriyum.core.model.ExecutionProvider
import app.puriyum.core.recognition.EmbeddingPooling
import app.puriyum.core.recognition.EncodedUtterance
import app.puriyum.core.recognition.EncoderInfo
import app.puriyum.core.recognition.NeuralEncoder
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.Closeable
import java.nio.FloatBuffer
import java.util.concurrent.atomic.AtomicBoolean

/**
 * ONNX Runtime implementation of [NeuralEncoder] for the Whisper tiny encoder (source of truth 12.3).
 *
 * Accepts a row-major `80 x 3000` log-mel array (`input_features`), reads `last_hidden_state`
 * (`[1, 1500, 384]`), extracts only the frames needed for `speechSeconds` directly from the native
 * [FloatBuffer] to keep heap pressure low, delegates pair pooling and L2 normalisation to
 * [EmbeddingPooling.encode], and records encode duration in [latencyBuffer].
 *
 * Calls are serialized with a shared JVM lock (`synchronized`) so [encode], [warmUp] and
 * non-suspending [close] never race on the native [OrtSession].
 *
 * @property session Initialized ONNX Runtime session owned by this encoder.
 * @property environment ONNX Runtime environment matching [session].
 * @property info Encoder identity, output dimension, pooled frame duration and [AcceleratorInfo].
 * @property latencyBuffer In-memory ring buffer receiving [LatencyStage.ENCODE] timings.
 * @property pooling Pooling and normalisation helper from `:core:recognition`.
 * @property config Shape and tensor-name constants.
 * @property dispatcher Background dispatcher used for blocking inference calls.
 * @property nanoClock Monotonic nanosecond clock (`SystemClock.elapsedRealtimeNanos` on Android).
 */
public class WhisperEncoder(
    private val session: OrtSession,
    private val environment: OrtEnvironment,
    public override val info: EncoderInfo,
    private val latencyBuffer: LatencyRingBuffer = LatencyRingBuffer(),
    private val pooling: EmbeddingPooling = EmbeddingPooling(),
    private val config: MlConfig = MlConfig(),
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val nanoClock: () -> Long = System::nanoTime,
) : NeuralEncoder,
    Closeable {
    private val sessionLock = Any()
    private val closed = AtomicBoolean(false)

    /**
     * Runs one forward pass on [logMel] and returns pair-pooled, L2-normalised frames plus pooled vector.
     *
     * @param logMel Row-major `80 x 3000` Whisper log-mel features (240,000 floats).
     * @param speechSeconds Speech duration in seconds; must be finite and non-negative.
     * @throws IllegalArgumentException if [logMel] size or [speechSeconds] is invalid.
     * @throws IllegalStateException if this encoder has been closed.
     */
    override suspend fun encode(logMel: FloatArray, speechSeconds: Float): EncodedUtterance {
        require(logMel.size == config.inputElementCount) {
            "Expected ${config.inputElementCount} log-mel floats, got ${logMel.size}"
        }
        require(speechSeconds.isFinite() && speechSeconds >= 0f) {
            "speechSeconds must be finite and not negative"
        }
        return withContext(dispatcher) {
            synchronized(sessionLock) {
                check(!closed.get()) { "WhisperEncoder is closed" }
                val startNanos = nanoClock()
                val raw = runInference(logMel, speechSeconds)
                val encoded = pooling.encode(raw, speechSeconds)
                latencyBuffer.record(LatencyStage.ENCODE, (nanoClock() - startNanos).coerceAtLeast(0L))
                encoded
            }
        }
    }

    /**
     * Runs one zero-filled forward pass to warm ONNX Runtime kernels and delegate caches.
     */
    public suspend fun warmUp() {
        val zeros = FloatArray(config.inputElementCount)
        withContext(dispatcher) {
            synchronized(sessionLock) {
                check(!closed.get()) { "WhisperEncoder is closed" }
                runRawTensor(zeros)
            }
        }
    }

    /**
     * Releases the underlying native [OrtSession].
     *
     * Acquires the same lock as [encode] and [warmUp] so it never closes an in-flight session.
     * Safe to call more than once.
     */
    override fun close() {
        synchronized(sessionLock) {
            if (closed.compareAndSet(false, true)) {
                session.close()
            }
        }
    }

    private fun runInference(logMel: FloatArray, speechSeconds: Float): Array<FloatArray> {
        val inputShape = config.inputShape
        val buffer = FloatBuffer.wrap(logMel)
        OnnxTensor.createTensor(environment, buffer, inputShape).use { inputTensor ->
            session.run(mapOf(config.inputName to inputTensor)).use { result ->
                val outputTensor = extractOutputTensor(result)
                return readFrames(outputTensor, speechSeconds)
            }
        }
    }

    private fun runRawTensor(logMel: FloatArray) {
        val inputShape = config.inputShape
        val buffer = FloatBuffer.wrap(logMel)
        OnnxTensor.createTensor(environment, buffer, inputShape).use { inputTensor ->
            session.run(mapOf(config.inputName to inputTensor)).use {
                // Warm-up output is discarded immediately after the forward pass completes.
            }
        }
    }

    private fun extractOutputTensor(result: OrtSession.Result): OnnxTensor {
        val optional = result.get(config.outputName)
        check(optional.isPresent) { "Missing encoder output tensor '${config.outputName}'" }
        val tensor = optional.get() as? OnnxTensor
        return checkNotNull(tensor) { "Output '${config.outputName}' is not an OnnxTensor" }
    }

    private fun readFrames(outputTensor: OnnxTensor, speechSeconds: Float): Array<FloatArray> {
        val shape = outputTensor.info.shape
        check(shape.size == OUTPUT_RANK) { "Expected rank-3 output tensor, got ${shape.contentToString()}" }
        check(shape[0] == EXPECTED_BATCH_SIZE) { "Expected batch size $EXPECTED_BATCH_SIZE, got ${shape[0]}" }
        val availableFrames = shape[1].toInt()
        check(availableFrames >= 1) { "Expected at least 1 output frame, got $availableFrames" }
        val dim = shape[2].toInt()
        check(dim == config.outputDim) { "Expected output dim ${config.outputDim}, got $dim" }
        val keep = pooling.framesToKeep(speechSeconds, availableFrames)
        val floatBuffer = outputTensor.floatBuffer.duplicate()
        floatBuffer.rewind()
        return Array(keep) {
            val row = FloatArray(dim)
            floatBuffer.get(row)
            row
        }
    }

    /** Factory helpers for constructing [WhisperEncoder] with consistent [EncoderInfo] metadata. */
    public companion object {
        private const val OUTPUT_RANK: Int = 3
        private const val EXPECTED_BATCH_SIZE: Long = 1L

        /**
         * Builds [EncoderInfo] with `isAccelerated` derived strictly from [provider] (INV-09).
         *
         * @throws IllegalArgumentException if [modelRole] does not match a known role in [config].
         */
        public fun buildEncoderInfo(
            modelRole: String,
            provider: ExecutionProvider,
            config: MlConfig = MlConfig(),
        ): EncoderInfo {
            val id =
                when (modelRole) {
                    config.fp32Role -> config.fp32EncoderId
                    config.int8Role -> config.int8EncoderId
                    else -> throw IllegalArgumentException("Unknown encoder model role: '$modelRole'")
                }
            return EncoderInfo(
                id = id,
                dim = config.outputDim,
                frameMs = config.pooledFrameMs,
                accelerator = AcceleratorInfo.of(provider),
            )
        }
    }
}
