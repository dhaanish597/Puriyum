package app.puriyum.core.ml

import app.puriyum.core.model.AcceleratorInfo
import app.puriyum.core.model.ExecutionProvider
import java.io.Closeable
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.cancellation.CancellationException

/**
 * Inputs describing the device and packaged models for [AcceleratorSelector.candidateOrder].
 *
 * Kept free of Android `Build` globals so every selection branch is unit-testable on the JVM.
 *
 * @property apiLevel Android SDK level (`Build.VERSION.SDK_INT`).
 * @property socManufacturer SoC manufacturer string (`Build.SOC_MANUFACTURER` on API 31+).
 * @property nnapiAllowed User setting allowing NNAPI on API 35+ (Android 15 deprecated NNAPI).
 * @property hasFp32Model Whether the fp32 Whisper encoder asset is packaged in this build.
 * @property hasInt8Model Whether the int8 Whisper encoder asset is packaged in this build.
 * @property appVersion App version string used to invalidate cached benchmark choices on updates.
 * @property deviceFingerprint Device identifier (for example `Build.FINGERPRINT`) scoping cache entries.
 */
public data class DeviceCapabilities(
    val apiLevel: Int,
    val socManufacturer: String,
    val nnapiAllowed: Boolean,
    val hasFp32Model: Boolean,
    val hasInt8Model: Boolean,
    val appVersion: String,
    val deviceFingerprint: String,
) {
    /** True when [socManufacturer] identifies a Qualcomm SoC (`QTI` or `Qualcomm`). */
    public val isQualcommSoc: Boolean
        get() =
            socManufacturer.contains("QTI", ignoreCase = true) ||
                socManufacturer.contains("Qualcomm", ignoreCase = true)
}

/**
 * One execution provider paired with the manifest model role it requires.
 *
 * @property provider Execution provider to configure.
 * @property modelRole Manifest role (`encoder_fp32` or `encoder_int8`).
 */
public data class AcceleratorCandidate(
    val provider: ExecutionProvider,
    val modelRole: String,
)

/**
 * Initialized runtime session returned by [ProviderProbe.tryInitialize] for warm-up and use.
 */
public interface ProbedSession : Closeable {
    /** Provider backing this session. */
    public val provider: ExecutionProvider

    /** Manifest role of the model loaded in this session. */
    public val modelRole: String

    /** Runs one zero-filled forward pass to warm caches and measure latency. */
    public fun runWarmup()
}

/**
 * Abstraction over ONNX Runtime provider availability and session creation for [AcceleratorSelector].
 */
public interface ProviderProbe {
    /** Returns true if [provider] is compiled into the runtime and usable on this device. */
    public fun isAvailable(provider: ExecutionProvider): Boolean

    /**
     * Attempts to create a session for [candidate], returning null if initialization fails.
     *
     * Callers own the returned [ProbedSession] and must close unused sessions.
     */
    public fun tryInitialize(candidate: AcceleratorCandidate): ProbedSession?
}

/**
 * Persisted accelerator choice scoped to an app version and device fingerprint.
 *
 * @property provider Chosen execution provider.
 * @property appVersion App version when the choice was benchmarked.
 * @property deviceFingerprint Device fingerprint when the choice was benchmarked.
 */
public data class CachedAccelerator(
    val provider: ExecutionProvider,
    val appVersion: String,
    val deviceFingerprint: String,
)

/**
 * Cache interface for [AcceleratorSelector] so `:core:ml` stays independent of DataStore in `:core:data`.
 */
public interface AcceleratorCache {
    /** Returns the cached choice, or null if none is stored. */
    public suspend fun read(): CachedAccelerator?

    /** Stores [choice] for future launches. */
    public suspend fun write(choice: CachedAccelerator)

    /** Clears the stored choice so the next selection re-benchmarks all candidates. */
    public suspend fun clear()
}

/** Default in-memory [AcceleratorCache] used when no persistent backing store is wired. */
@Singleton
public class InMemoryAcceleratorCache
    @Inject
    constructor() : AcceleratorCache {
        @Volatile
        private var cached: CachedAccelerator? = null

        override suspend fun read(): CachedAccelerator? = cached

        override suspend fun write(choice: CachedAccelerator) {
            cached = choice
        }

        override suspend fun clear() {
            cached = null
        }
    }

/**
 * Timing record for one candidate provider during warm-up benchmarking.
 *
 * @property provider Provider benchmarked.
 * @property modelRole Model role used for this run.
 * @property runNanos Wall time in nanoseconds of each warm-up inference.
 */
public data class ProviderBenchmark(
    val provider: ExecutionProvider,
    val modelRole: String,
    val runNanos: List<Long>,
) {
    /** Arithmetic mean warm-up time in nanoseconds, or [Long.MAX_VALUE] when [runNanos] is empty. */
    public val meanNanos: Long
        get() = if (runNanos.isEmpty()) Long.MAX_VALUE else (runNanos.sum() / runNanos.size)
}

/** Outcome of [AcceleratorSelector.select] or [AcceleratorSelector.recheck]. */
public sealed interface AcceleratorSelection {
    /**
     * A provider succeeded and its warmed [session] is ready for use.
     *
     * @property info Honest accelerator metadata driving INV-09 copy.
     * @property modelRole Model role loaded by [session].
     * @property session Initialized session owned by the caller.
     * @property fromCache True if the choice came from [AcceleratorCache] without full benchmarking.
     * @property benchmarks Benchmark timings collected during selection (empty on cache hit).
     */
    public data class Selected(
        val info: AcceleratorInfo,
        val modelRole: String,
        val session: ProbedSession,
        val fromCache: Boolean,
        val benchmarks: List<ProviderBenchmark>,
    ) : AcceleratorSelection

    /** No candidate provider could be initialized; caller should fall back to MFCC-only matching. */
    public data class Unavailable(
        val attempted: List<AcceleratorCandidate>,
    ) : AcceleratorSelection
}

/**
 * Chooses the fastest working ONNX Runtime execution provider following source of truth section 17.
 *
 * Candidate order:
 * 1. QNN HTP (fp32) when on a Qualcomm SoC, API 31+, fp32 model present and provider available.
 * 2. NNAPI with FP16 (fp32) when fp32 model present, (API <= 34 or `nnapiAllowed`) and provider available.
 * 3. XNNPACK (int8) when int8 model present and provider available.
 * 4. CPU (int8) when int8 model present and provider available.
 *
 * Candidates are initialized and benchmarked one at a time with [MlConfig.benchmarkWarmupRuns] timed
 * warm-up passes, retaining only the current fastest session and closing losers immediately to keep
 * native heap usage low on budget devices. Providers that fail during warm-up are closed and skipped.
 *
 * @property config Thresholds and role names.
 * @property cache Persisted choice cache.
 * @property nanoClock Monotonic clock in nanoseconds (`SystemClock.elapsedRealtimeNanos` on Android).
 */
public class AcceleratorSelector(
    private val config: MlConfig = MlConfig(),
    private val cache: AcceleratorCache = InMemoryAcceleratorCache(),
    private val nanoClock: () -> Long = System::nanoTime,
) {
    /**
     * Returns the ordered candidate list allowed by [capabilities] and [probe] availability.
     */
    public fun candidateOrder(
        capabilities: DeviceCapabilities,
        probe: ProviderProbe,
    ): List<AcceleratorCandidate> {
        val candidates = mutableListOf<AcceleratorCandidate>()
        if (canTryQnn(capabilities, probe)) {
            candidates += AcceleratorCandidate(ExecutionProvider.QNN_HTP, config.fp32Role)
        }
        if (canTryNnapi(capabilities, probe)) {
            candidates += AcceleratorCandidate(ExecutionProvider.NNAPI, config.fp32Role)
        }
        if (capabilities.hasInt8Model && probe.isAvailable(ExecutionProvider.XNNPACK)) {
            candidates += AcceleratorCandidate(ExecutionProvider.XNNPACK, config.int8Role)
        }
        if (capabilities.hasInt8Model && probe.isAvailable(ExecutionProvider.CPU)) {
            candidates += AcceleratorCandidate(ExecutionProvider.CPU, config.int8Role)
        }
        return candidates
    }

    /**
     * Selects and warms the best available provider, reusing [cache] when valid.
     */
    public suspend fun select(
        capabilities: DeviceCapabilities,
        probe: ProviderProbe,
    ): AcceleratorSelection {
        val candidates = candidateOrder(capabilities, probe)
        if (candidates.isEmpty()) {
            return AcceleratorSelection.Unavailable(attempted = emptyList())
        }
        tryCachedCandidate(capabilities, candidates, probe)?.let { return it }
        return benchmarkAndSelect(capabilities, candidates, probe)
    }

    /**
     * Clears [cache] and re-benchmarks every eligible provider (OnDeviceAi "Re-check accelerators").
     */
    public suspend fun recheck(
        capabilities: DeviceCapabilities,
        probe: ProviderProbe,
    ): AcceleratorSelection {
        cache.clear()
        val candidates = candidateOrder(capabilities, probe)
        if (candidates.isEmpty()) {
            return AcceleratorSelection.Unavailable(attempted = emptyList())
        }
        return benchmarkAndSelect(capabilities, candidates, probe)
    }

    private fun canTryQnn(capabilities: DeviceCapabilities, probe: ProviderProbe): Boolean =
        capabilities.isQualcommSoc &&
            capabilities.apiLevel >= config.qnnMinApi &&
            capabilities.hasFp32Model &&
            probe.isAvailable(ExecutionProvider.QNN_HTP)

    private fun canTryNnapi(capabilities: DeviceCapabilities, probe: ProviderProbe): Boolean {
        val allowedByApi = capabilities.apiLevel <= config.nnapiAutoMaxApi || capabilities.nnapiAllowed
        return allowedByApi &&
            capabilities.hasFp32Model &&
            probe.isAvailable(ExecutionProvider.NNAPI)
    }

    private suspend fun tryCachedCandidate(
        capabilities: DeviceCapabilities,
        candidates: List<AcceleratorCandidate>,
        probe: ProviderProbe,
    ): AcceleratorSelection.Selected? {
        val candidate = findCachedCandidate(capabilities, candidates) ?: return null
        val session = probe.tryInitialize(candidate) ?: return null
        return withWarmupCleanup(session) { ready ->
            ready.runWarmup()
            AcceleratorSelection.Selected(
                info = AcceleratorInfo.of(candidate.provider),
                modelRole = candidate.modelRole,
                session = ready,
                fromCache = true,
                benchmarks = emptyList(),
            )
        }
    }

    private suspend fun findCachedCandidate(
        capabilities: DeviceCapabilities,
        candidates: List<AcceleratorCandidate>,
    ): AcceleratorCandidate? {
        val cached = cache.read() ?: return null
        val matchesDevice =
            cached.appVersion == capabilities.appVersion &&
                cached.deviceFingerprint == capabilities.deviceFingerprint
        return if (matchesDevice) candidates.firstOrNull { it.provider == cached.provider } else null
    }

    private suspend fun benchmarkAndSelect(
        capabilities: DeviceCapabilities,
        candidates: List<AcceleratorCandidate>,
        probe: ProviderProbe,
    ): AcceleratorSelection {
        val runs = config.benchmarkWarmupRuns.coerceAtLeast(1)
        val benchmarks = ArrayList<ProviderBenchmark>(candidates.size)
        var best: BenchmarkedCandidate? = null
        try {
            for (candidate in candidates) {
                val measured = tryBenchmarkCandidate(candidate, probe, runs) ?: continue
                benchmarks += measured.benchmark
                best = keepFasterSession(best, measured)
            }
            val winner = best ?: return AcceleratorSelection.Unavailable(attempted = candidates)
            cache.write(
                CachedAccelerator(
                    winner.candidate.provider,
                    capabilities.appVersion,
                    capabilities.deviceFingerprint,
                ),
            )
            val result =
                AcceleratorSelection.Selected(
                    info = AcceleratorInfo.of(winner.candidate.provider),
                    modelRole = winner.candidate.modelRole,
                    session = winner.session,
                    fromCache = false,
                    benchmarks = benchmarks,
                )
            best = null
            return result
        } finally {
            best?.session?.close()
        }
    }

    private fun tryBenchmarkCandidate(
        candidate: AcceleratorCandidate,
        probe: ProviderProbe,
        runs: Int,
    ): BenchmarkedCandidate? {
        val session = probe.tryInitialize(candidate) ?: return null
        return withWarmupCleanup(session) { ready ->
            val timings = List(runs) { timeSingleRun(ready) }
            val benchmark = ProviderBenchmark(candidate.provider, candidate.modelRole, timings)
            BenchmarkedCandidate(candidate, ready, benchmark)
        }
    }

    private fun keepFasterSession(
        currentBest: BenchmarkedCandidate?,
        challenger: BenchmarkedCandidate,
    ): BenchmarkedCandidate =
        if (currentBest == null || challenger.benchmark.meanNanos < currentBest.benchmark.meanNanos) {
            currentBest?.session?.close()
            challenger
        } else {
            challenger.session.close()
            currentBest
        }

    private inline fun <T> withWarmupCleanup(
        session: ProbedSession,
        block: (ProbedSession) -> T,
    ): T? =
        try {
            block(session)
        } catch (e: CancellationException) {
            session.close()
            throw e
        } catch (_: UnsatisfiedLinkError) {
            session.close()
            null
        } catch (
            @Suppress("TooGenericExceptionCaught")
            _: Exception,
        ) {
            session.close()
            null
        }

    private fun timeSingleRun(session: ProbedSession): Long {
        val start = nanoClock()
        session.runWarmup()
        return (nanoClock() - start).coerceAtLeast(0L)
    }

    private data class BenchmarkedCandidate(
        val candidate: AcceleratorCandidate,
        val session: ProbedSession,
        val benchmark: ProviderBenchmark,
    )
}
