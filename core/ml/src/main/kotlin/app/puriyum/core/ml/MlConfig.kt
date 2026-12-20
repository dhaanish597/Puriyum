package app.puriyum.core.ml

/**
 * Constants for model loading, ONNX Runtime sessions, accelerator probing and latency tracking.
 *
 * Keeping these values in one immutable class avoids magic numbers across `:core:ml` (source of truth 26.8).
 *
 * @property modelsDirName Subdirectory under `noBackupFilesDir` where verified models are copied.
 * @property assetModelsDir Subdirectory under Android `assets/` containing `manifest.json` and model files.
 * @property manifestFileName Manifest filename inside [assetModelsDir].
 * @property int8Role Role identifier in `manifest.json` for the quantized int8 encoder.
 * @property fp32Role Role identifier in `manifest.json` for the fp32 encoder used by QNN/NNAPI.
 * @property int8EncoderId Stable encoder identifier stored with int8 embeddings (source of truth 12.4).
 * @property fp32EncoderId Stable encoder identifier stored with fp32 embeddings (source of truth 12.4).
 * @property inputName ONNX input tensor name for Whisper log-mel features.
 * @property outputName ONNX output tensor name for Whisper encoder hidden states.
 * @property inputMels Number of mel bins in the Whisper encoder input tensor.
 * @property inputFrames Number of time frames in the padded 30 s Whisper encoder input tensor.
 * @property outputFrames Number of 20 ms encoder frames produced before pair pooling.
 * @property outputDim Embedding dimension `D` of each Whisper tiny encoder frame.
 * @property pooledFrameMs Duration in milliseconds of one frame after pair pooling.
 * @property maxIntraOpThreads Upper bound on ONNX Runtime intra-op CPU threads (source of truth 12.3).
 * @property qnnMinApi Lowest Android API level where QNN HTP is considered (source of truth 17).
 * @property nnapiAutoMaxApi Highest Android API level where NNAPI is tried automatically without user opt-in.
 * @property benchmarkWarmupRuns Timed warm-up runs per provider when more than one initializes.
 * @property latencyBufferCapacity Fixed number of recent latency samples retained per stage.
 */
public data class MlConfig(
    val modelsDirName: String = DEFAULT_MODELS_DIR,
    val assetModelsDir: String = DEFAULT_ASSET_MODELS_DIR,
    val manifestFileName: String = DEFAULT_MANIFEST_FILE,
    val int8Role: String = ROLE_ENCODER_INT8,
    val fp32Role: String = ROLE_ENCODER_FP32,
    val int8EncoderId: String = ENCODER_ID_INT8,
    val fp32EncoderId: String = ENCODER_ID_FP32,
    val inputName: String = DEFAULT_INPUT_NAME,
    val outputName: String = DEFAULT_OUTPUT_NAME,
    val inputMels: Int = DEFAULT_INPUT_MELS,
    val inputFrames: Int = DEFAULT_INPUT_FRAMES,
    val outputFrames: Int = DEFAULT_OUTPUT_FRAMES,
    val outputDim: Int = DEFAULT_OUTPUT_DIM,
    val pooledFrameMs: Int = DEFAULT_POOLED_FRAME_MS,
    val maxIntraOpThreads: Int = DEFAULT_MAX_INTRA_OP_THREADS,
    val qnnMinApi: Int = DEFAULT_QNN_MIN_API,
    val nnapiAutoMaxApi: Int = DEFAULT_NNAPI_AUTO_MAX_API,
    val benchmarkWarmupRuns: Int = DEFAULT_BENCHMARK_WARMUP_RUNS,
    val latencyBufferCapacity: Int = DEFAULT_LATENCY_BUFFER_CAPACITY,
) {
    /** Total float count of one padded `[1, inputMels, inputFrames]` Whisper input tensor. */
    public val inputElementCount: Int get() = inputMels * inputFrames

    /** Tensor shape of one Whisper encoder input. */
    public val inputShape: LongArray get() = longArrayOf(1L, inputMels.toLong(), inputFrames.toLong())

    /** Companion holding shared defaults referenced by `:core:ml`. */
    public companion object {
        /** Default subdirectory inside `noBackupFilesDir`. */
        public const val DEFAULT_MODELS_DIR: String = "models"

        /** Default subdirectory inside Android `assets/`. */
        public const val DEFAULT_ASSET_MODELS_DIR: String = "models"

        /** Default manifest filename. */
        public const val DEFAULT_MANIFEST_FILE: String = "manifest.json"

        /** Manifest role string for the int8 encoder. */
        public const val ROLE_ENCODER_INT8: String = "encoder_int8"

        /** Manifest role string for the fp32 encoder. */
        public const val ROLE_ENCODER_FP32: String = "encoder_fp32"

        /** Encoder identifier recorded with int8 embeddings. */
        public const val ENCODER_ID_INT8: String = "whisper-tiny-int8"

        /** Encoder identifier recorded with fp32 embeddings. */
        public const val ENCODER_ID_FP32: String = "whisper-tiny-fp32"

        /** Default Whisper encoder input tensor name. */
        public const val DEFAULT_INPUT_NAME: String = "input_features"

        /** Default Whisper encoder output tensor name. */
        public const val DEFAULT_OUTPUT_NAME: String = "last_hidden_state"

        /** Whisper tiny log-mel bin count. */
        public const val DEFAULT_INPUT_MELS: Int = 80

        /** Whisper tiny log-mel frame count (30 s at 10 ms hop). */
        public const val DEFAULT_INPUT_FRAMES: Int = 3_000

        /** Whisper tiny encoder output frame count (30 s at 20 ms hop). */
        public const val DEFAULT_OUTPUT_FRAMES: Int = 1_500

        /** Whisper tiny encoder hidden dimension. */
        public const val DEFAULT_OUTPUT_DIM: Int = 384

        /** Frame duration in milliseconds after pair pooling (2 x 20 ms). */
        public const val DEFAULT_POOLED_FRAME_MS: Int = 40

        /** Maximum ORT intra-op threads (source of truth 12.3). */
        public const val DEFAULT_MAX_INTRA_OP_THREADS: Int = 4

        /** Android 12 (API 31) is the minimum for QNN HTP selection. */
        public const val DEFAULT_QNN_MIN_API: Int = 31

        /** Android 14 (API 34) is the highest API where NNAPI runs without user opt-in. */
        public const val DEFAULT_NNAPI_AUTO_MAX_API: Int = 34

        /** Number of timed warm-up inferences per candidate provider during benchmarking. */
        public const val DEFAULT_BENCHMARK_WARMUP_RUNS: Int = 3

        /** Fixed number of recent latency entries kept per stage. */
        public const val DEFAULT_LATENCY_BUFFER_CAPACITY: Int = 20
    }
}
