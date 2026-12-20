package app.puriyum.core.ml

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtException
import ai.onnxruntime.OrtProvider
import ai.onnxruntime.OrtSession
import ai.onnxruntime.providers.NNAPIFlags
import app.puriyum.core.model.ExecutionProvider
import java.io.File
import java.io.IOException
import java.nio.FloatBuffer
import java.util.EnumSet
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.min

/**
 * Real ONNX Runtime [ProviderProbe] backed by [OrtEnvironment] and verified model files.
 *
 * Configures session options per source of truth section 12.3 and section 17:
 * graph optimisation `ALL_OPT`, intra-op threads capped at [MlConfig.maxIntraOpThreads],
 * QNN HTP with context caching in `noBackupFilesDir`, NNAPI with `USE_FP16`, XNNPACK, or CPU.
 *
 * @property environment Shared ONNX Runtime environment.
 * @property modelFiles Mapping from manifest role (`encoder_int8`, `encoder_fp32`) to verified local files.
 * @property cacheDir Directory under `noBackupFilesDir` for QNN compiled context caches.
 * @property config Runtime constants.
 * @property cacheKey Optional version key (for example app version) scoping QNN context cache files.
 * @property modelDigests Optional mapping from manifest role to SHA-256 hex digest to avoid re-hashing
 *   large model files when naming QNN context cache files.
 */
public class OrtProviderProbe(
    private val environment: OrtEnvironment,
    private val modelFiles: Map<String, File>,
    private val cacheDir: File,
    private val config: MlConfig = MlConfig(),
    private val cacheKey: String = "",
    private val modelDigests: Map<String, String> = emptyMap(),
) : ProviderProbe {
    private val availableProviders: Set<OrtProvider> by lazy {
        OrtEnvironment.getAvailableProviders()
    }

    override fun isAvailable(provider: ExecutionProvider): Boolean =
        when (provider) {
            ExecutionProvider.QNN_HTP -> OrtProvider.QNN in availableProviders
            ExecutionProvider.NNAPI -> OrtProvider.NNAPI in availableProviders
            ExecutionProvider.XNNPACK -> OrtProvider.XNNPACK in availableProviders
            ExecutionProvider.CPU -> OrtProvider.CPU in availableProviders
            ExecutionProvider.NONE -> false
        }

    override fun tryInitialize(candidate: AcceleratorCandidate): ProbedSession? {
        val modelFile = modelFiles[candidate.modelRole] ?: return null
        if (!modelFile.isFile) return null
        return try {
            val session =
                OrtSession.SessionOptions().use { options ->
                    configureSessionOptions(options, candidate.provider, candidate.modelRole, modelFile)
                    environment.createSession(modelFile.absolutePath, options)
                }
            OrtProbedSession(
                provider = candidate.provider,
                modelRole = candidate.modelRole,
                session = session,
                environment = environment,
                config = config,
            )
        } catch (_: OrtException) {
            null
        } catch (_: UnsatisfiedLinkError) {
            null
        }
    }

    private fun configureSessionOptions(
        options: OrtSession.SessionOptions,
        provider: ExecutionProvider,
        modelRole: String,
        modelFile: File,
    ) {
        options.setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
        val threads = computeThreadCount(config.maxIntraOpThreads)
        options.setIntraOpNumThreads(threads)
        configureProvider(options, provider, modelRole, modelFile, threads)
    }

    private fun configureProvider(
        options: OrtSession.SessionOptions,
        provider: ExecutionProvider,
        modelRole: String,
        modelFile: File,
        threads: Int,
    ) {
        when (provider) {
            ExecutionProvider.QNN_HTP -> configureQnn(options, modelRole, modelFile)
            ExecutionProvider.NNAPI -> options.addNnapi(EnumSet.of(NNAPIFlags.USE_FP16))
            ExecutionProvider.XNNPACK -> options.addXnnpack(mapOf(XNNPACK_THREADS_KEY to threads.toString()))
            ExecutionProvider.CPU, ExecutionProvider.NONE -> Unit
        }
    }

    private fun configureQnn(
        options: OrtSession.SessionOptions,
        modelRole: String,
        modelFile: File,
    ) {
        val qnnOptions =
            mapOf(
                QNN_BACKEND_PATH_KEY to QNN_HTP_BACKEND_LIB,
                QNN_ENABLE_HTP_FP16_KEY to QNN_FP16_ENABLED,
            )
        options.addQnn(qnnOptions)
        if (cacheDir.exists() || cacheDir.mkdirs()) {
            val digestPrefix = resolveDigestPrefix(modelRole, modelFile)
            val contextFile = File(cacheDir, qnnContextFileName(modelFile, cacheKey, digestPrefix))
            options.addConfigEntry(EP_CONTEXT_ENABLE_KEY, EP_CONTEXT_ENABLE_VALUE)
            options.addConfigEntry(EP_CONTEXT_FILE_PATH_KEY, contextFile.absolutePath)
        }
    }

    private fun resolveDigestPrefix(modelRole: String, modelFile: File): String {
        val supplied = modelDigests[modelRole]?.lowercase().orEmpty()
        if (supplied.isNotEmpty()) {
            return supplied.take(DIGEST_PREFIX_LENGTH)
        }
        return try {
            ModelFileVerifier.sha256Hex(modelFile).take(DIGEST_PREFIX_LENGTH)
        } catch (_: IOException) {
            ""
        }
    }

    /** Companion holding ONNX Runtime option keys and thread helper. */
    public companion object {
        private const val QNN_BACKEND_PATH_KEY: String = "backend_path"
        private const val QNN_HTP_BACKEND_LIB: String = "libQnnHtp.so"
        private const val QNN_ENABLE_HTP_FP16_KEY: String = "enable_htp_fp16_precision"
        private const val QNN_FP16_ENABLED: String = "1"
        private const val EP_CONTEXT_ENABLE_KEY: String = "ep.context_enable"
        private const val EP_CONTEXT_ENABLE_VALUE: String = "1"
        private const val EP_CONTEXT_FILE_PATH_KEY: String = "ep.context_file_path"
        private const val QNN_CONTEXT_SUFFIX: String = ".qnn.ctx.onnx"
        private const val XNNPACK_THREADS_KEY: String = "intra_op_num_threads"
        private const val DIGEST_PREFIX_LENGTH: Int = 12
        private val UNSAFE_SEGMENT_CHARS: Regex = Regex("[^A-Za-z0-9._-]+")

        /**
         * Builds a QNN context cache filename scoped by [modelFile] size, optional [cacheKey], and
         * optional SHA-256 [digestPrefix] so updated models never reuse stale compiled graphs.
         */
        public fun qnnContextFileName(
            modelFile: File,
            cacheKey: String = "",
            digestPrefix: String = "",
        ): String {
            val safeKey = sanitizeSegment(cacheKey)
            val safeDigest = sanitizeSegment(digestPrefix).take(DIGEST_PREFIX_LENGTH)
            val parts =
                buildList {
                    add(modelFile.nameWithoutExtension)
                    if (safeKey.isNotEmpty()) add(safeKey)
                    add(modelFile.length().toString())
                    if (safeDigest.isNotEmpty()) add(safeDigest)
                }
            return parts.joinToString(separator = "-") + QNN_CONTEXT_SUFFIX
        }

        private fun sanitizeSegment(raw: String): String =
            raw
                .replace("..", "_")
                .replace(UNSAFE_SEGMENT_CHARS, "_")
                .trim('_', '.')

        /** Returns `min(maxThreads, availableProcessors)` clamped to at least 1. */
        public fun computeThreadCount(maxThreads: Int = MlConfig.DEFAULT_MAX_INTRA_OP_THREADS): Int =
            min(maxThreads.coerceAtLeast(1), Runtime.getRuntime().availableProcessors()).coerceAtLeast(1)

        /** Creates default CPU/XNNPACK session options suitable for JVM smoke tests and local runs. */
        public fun createDefaultOptions(
            useXnnpack: Boolean = false,
            maxThreads: Int = MlConfig.DEFAULT_MAX_INTRA_OP_THREADS,
        ): OrtSession.SessionOptions {
            val threads = computeThreadCount(maxThreads)
            return OrtSession.SessionOptions().apply {
                setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
                setIntraOpNumThreads(threads)
                if (useXnnpack && OrtProvider.XNNPACK in OrtEnvironment.getAvailableProviders()) {
                    addXnnpack(mapOf(XNNPACK_THREADS_KEY to threads.toString()))
                }
            }
        }
    }
}

/**
 * [ProbedSession] wrapping a real [OrtSession] so the winning session can be handed directly to
 * [WhisperEncoder] without recreating it.
 *
 * @property session Underlying native [OrtSession]. When handed to [WhisperEncoder] after
 *   selection, ownership transfers to the encoder; do not call [close] on this wrapper afterwards.
 */
public class OrtProbedSession internal constructor(
    override val provider: ExecutionProvider,
    override val modelRole: String,
    public val session: OrtSession,
    private val environment: OrtEnvironment,
    private val config: MlConfig,
) : ProbedSession {
    private val closed = AtomicBoolean(false)
    private val warmupBuffer: FloatBuffer by lazy {
        FloatBuffer.allocate(config.inputElementCount)
    }

    override fun runWarmup() {
        check(!closed.get()) { "OrtProbedSession is closed" }
        warmupBuffer.rewind()
        OnnxTensor.createTensor(environment, warmupBuffer, config.inputShape).use { tensor ->
            session.run(mapOf(config.inputName to tensor)).use {
                // Warm-up output is intentionally ignored.
            }
        }
    }

    /** Releases the underlying [OrtSession]. Safe to call more than once. */
    override fun close() {
        if (closed.compareAndSet(false, true)) {
            session.close()
        }
    }
}
