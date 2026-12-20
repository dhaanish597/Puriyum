package app.puriyum.core.ml

import app.puriyum.core.model.ExecutionProvider
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import org.junit.Test

class AcceleratorSelectorTest {
    @Test
    fun `api 34 with fp32 and qualcomm tries qnn then nnapi then xnnpack then cpu`() {
        val caps = capabilities(apiLevel = 34, soc = "QTI", hasFp32 = true)
        val probe =
            FakeProbe(
                available =
                    setOf(
                        ExecutionProvider.QNN_HTP,
                        ExecutionProvider.NNAPI,
                        ExecutionProvider.XNNPACK,
                        ExecutionProvider.CPU,
                    ),
            )

        val order = AcceleratorSelector().candidateOrder(caps, probe).map { it.provider }

        assertThat(order)
            .containsExactly(
                ExecutionProvider.QNN_HTP,
                ExecutionProvider.NNAPI,
                ExecutionProvider.XNNPACK,
                ExecutionProvider.CPU,
            ).inOrder()
    }

    @Test
    fun `api 35 skips nnapi when nnapiAllowed is false`() {
        val caps = capabilities(apiLevel = 35, soc = "MediaTek", hasFp32 = true, nnapiAllowed = false)
        val probe =
            FakeProbe(
                available = setOf(ExecutionProvider.NNAPI, ExecutionProvider.XNNPACK, ExecutionProvider.CPU),
            )

        val order = AcceleratorSelector().candidateOrder(caps, probe).map { it.provider }

        assertThat(order).containsExactly(ExecutionProvider.XNNPACK, ExecutionProvider.CPU).inOrder()
    }

    @Test
    fun `api 35 includes nnapi when nnapiAllowed is true`() {
        val caps = capabilities(apiLevel = 35, soc = "MediaTek", hasFp32 = true, nnapiAllowed = true)
        val probe =
            FakeProbe(
                available = setOf(ExecutionProvider.NNAPI, ExecutionProvider.XNNPACK, ExecutionProvider.CPU),
            )

        val order = AcceleratorSelector().candidateOrder(caps, probe).map { it.provider }

        assertThat(order)
            .containsExactly(
                ExecutionProvider.NNAPI,
                ExecutionProvider.XNNPACK,
                ExecutionProvider.CPU,
            ).inOrder()
    }

    @Test
    fun `missing fp32 skips both qnn and nnapi even on qualcomm api 34`() {
        val caps = capabilities(apiLevel = 34, soc = "Qualcomm", hasFp32 = false, nnapiAllowed = true)
        val probe =
            FakeProbe(
                available =
                    setOf(
                        ExecutionProvider.QNN_HTP,
                        ExecutionProvider.NNAPI,
                        ExecutionProvider.XNNPACK,
                        ExecutionProvider.CPU,
                    ),
            )

        val candidates = AcceleratorSelector().candidateOrder(caps, probe)

        assertThat(candidates)
            .containsExactly(
                AcceleratorCandidate(ExecutionProvider.XNNPACK, MlConfig.ROLE_ENCODER_INT8),
                AcceleratorCandidate(ExecutionProvider.CPU, MlConfig.ROLE_ENCODER_INT8),
            ).inOrder()
    }

    @Test
    fun `qnn requires api 31 or higher`() {
        val caps = capabilities(apiLevel = 30, soc = "QTI", hasFp32 = true)
        val probe =
            FakeProbe(
                available = setOf(ExecutionProvider.QNN_HTP, ExecutionProvider.NNAPI, ExecutionProvider.XNNPACK),
            )

        val order = AcceleratorSelector().candidateOrder(caps, probe).map { it.provider }

        assertThat(order).containsExactly(ExecutionProvider.NNAPI, ExecutionProvider.XNNPACK).inOrder()
    }

    @Test
    fun `picks fastest provider across three warmup runs and closes slower sessions`() =
        runTest {
            var clockNanos = 0L
            val durationsMs =
                mapOf(
                    ExecutionProvider.NNAPI to 80L,
                    ExecutionProvider.XNNPACK to 18L,
                    ExecutionProvider.CPU to 42L,
                )
            val probe =
                FakeProbe(
                    available = durationsMs.keys,
                    onWarmup = { provider -> clockNanos += (durationsMs[provider] ?: 100L) * 1_000_000L },
                )
            val cache = InMemoryAcceleratorCache()
            val selector = AcceleratorSelector(cache = cache, nanoClock = { clockNanos })
            val caps = capabilities(apiLevel = 34, soc = "Exynos", hasFp32 = true)

            val result = selector.select(caps, probe) as AcceleratorSelection.Selected

            assertThat(result.info.provider).isEqualTo(ExecutionProvider.XNNPACK)
            assertThat(result.info.isAccelerated).isFalse()
            assertThat(result.modelRole).isEqualTo(MlConfig.ROLE_ENCODER_INT8)
            assertThat(result.fromCache).isFalse()
            assertThat(result.benchmarks).hasSize(3)
            result.benchmarks.forEach { assertThat(it.runNanos).hasSize(3) }

            val nnapiSession = probe.created.first { it.provider == ExecutionProvider.NNAPI }
            val xnnpackSession = probe.created.first { it.provider == ExecutionProvider.XNNPACK }
            val cpuSession = probe.created.first { it.provider == ExecutionProvider.CPU }
            assertThat(nnapiSession.closed).isTrue()
            assertThat(cpuSession.closed).isTrue()
            assertThat(xnnpackSession.closed).isFalse()
            assertThat(probe.maxConcurrentOpen).isAtMost(2)
            assertThat(cache.read()?.provider).isEqualTo(ExecutionProvider.XNNPACK)
        }

    @Test
    fun `reuses valid cached choice and recheck clears cache to rebenchmark`() =
        runTest {
            val cache = InMemoryAcceleratorCache()
            cache.write(CachedAccelerator(ExecutionProvider.CPU, appVersion = "1.0.0", deviceFingerprint = "fp-1"))
            var clockNanos = 0L
            val probe =
                FakeProbe(
                    available = setOf(ExecutionProvider.XNNPACK, ExecutionProvider.CPU),
                    onWarmup = { provider ->
                        clockNanos += (if (provider == ExecutionProvider.XNNPACK) 5L else 25L) * 1_000_000L
                    },
                )
            val selector = AcceleratorSelector(cache = cache, nanoClock = { clockNanos })
            val caps = capabilities(apiLevel = 34, soc = "MediaTek", hasFp32 = false)

            val cached = selector.select(caps, probe) as AcceleratorSelection.Selected
            assertThat(cached.fromCache).isTrue()
            assertThat(cached.info.provider).isEqualTo(ExecutionProvider.CPU)
            assertThat(cached.benchmarks).isEmpty()

            val rechecked = selector.recheck(caps, probe) as AcceleratorSelection.Selected
            assertThat(rechecked.fromCache).isFalse()
            assertThat(rechecked.info.provider).isEqualTo(ExecutionProvider.XNNPACK)
            assertThat(cache.read()?.provider).isEqualTo(ExecutionProvider.XNNPACK)
        }

    @Test
    fun `stale app version invalidates cached provider`() =
        runTest {
            val cache = InMemoryAcceleratorCache()
            cache.write(CachedAccelerator(ExecutionProvider.CPU, appVersion = "0.9.0", deviceFingerprint = "fp-1"))
            var clockNanos = 0L
            val probe =
                FakeProbe(
                    available = setOf(ExecutionProvider.XNNPACK, ExecutionProvider.CPU),
                    onWarmup = { provider ->
                        clockNanos += (if (provider == ExecutionProvider.XNNPACK) 5L else 25L) * 1_000_000L
                    },
                )
            val selector = AcceleratorSelector(cache = cache, nanoClock = { clockNanos })
            val caps = capabilities(apiLevel = 34, soc = "MediaTek", hasFp32 = false)

            val result = selector.select(caps, probe) as AcceleratorSelection.Selected
            assertThat(result.fromCache).isFalse()
            assertThat(result.info.provider).isEqualTo(ExecutionProvider.XNNPACK)
        }

    @Test
    fun `returns unavailable when no provider initializes`() =
        runTest {
            val probe =
                FakeProbe(
                    available = setOf(ExecutionProvider.XNNPACK, ExecutionProvider.CPU),
                    failInit = setOf(ExecutionProvider.XNNPACK, ExecutionProvider.CPU),
                )
            val caps = capabilities(apiLevel = 34, soc = "MediaTek", hasFp32 = false)

            val result = AcceleratorSelector().select(caps, probe)

            assertThat(result).isInstanceOf(AcceleratorSelection.Unavailable::class.java)
            val unavailable = result as AcceleratorSelection.Unavailable
            assertThat(unavailable.attempted).hasSize(2)
        }

    @Test
    fun `non qualcomm api 34 skips qnn`() {
        val caps = capabilities(apiLevel = 34, soc = "MediaTek", hasFp32 = true)
        val probe =
            FakeProbe(
                available =
                    setOf(
                        ExecutionProvider.QNN_HTP,
                        ExecutionProvider.NNAPI,
                        ExecutionProvider.XNNPACK,
                        ExecutionProvider.CPU,
                    ),
            )

        val order = AcceleratorSelector().candidateOrder(caps, probe).map { it.provider }

        assertThat(order)
            .containsExactly(
                ExecutionProvider.NNAPI,
                ExecutionProvider.XNNPACK,
                ExecutionProvider.CPU,
            ).inOrder()
    }

    @Test
    fun `single provider initializes and runs full benchmark warmup`() =
        runTest {
            var clockNanos = 0L
            val probe =
                FakeProbe(
                    available = setOf(ExecutionProvider.CPU),
                    onWarmup = { clockNanos += 15L * 1_000_000L },
                )
            val cache = InMemoryAcceleratorCache()
            val selector = AcceleratorSelector(cache = cache, nanoClock = { clockNanos })
            val caps = capabilities(apiLevel = 34, soc = "MediaTek", hasFp32 = false)

            val result = selector.select(caps, probe) as AcceleratorSelection.Selected

            assertThat(result.info.provider).isEqualTo(ExecutionProvider.CPU)
            assertThat(result.fromCache).isFalse()
            assertThat(result.benchmarks).hasSize(1)
            assertThat(result.benchmarks.first().runNanos).hasSize(MlConfig.DEFAULT_BENCHMARK_WARMUP_RUNS)
            assertThat(probe.created.single().closed).isFalse()
            assertThat(cache.read()?.provider).isEqualTo(ExecutionProvider.CPU)
        }

    @Test
    fun `cached session warmup failure closes session and falls back to benchmark`() =
        runTest {
            val cache = InMemoryAcceleratorCache()
            cache.write(CachedAccelerator(ExecutionProvider.CPU, appVersion = "1.0.0", deviceFingerprint = "fp-1"))
            var clockNanos = 0L
            var cpuWarmupCalls = 0
            val probe =
                FakeProbe(
                    available = setOf(ExecutionProvider.XNNPACK, ExecutionProvider.CPU),
                    onWarmup = { provider ->
                        if (provider == ExecutionProvider.CPU) {
                            cpuWarmupCalls++
                            if (cpuWarmupCalls == 1) error("cached warmup boom")
                        }
                        clockNanos += (if (provider == ExecutionProvider.XNNPACK) 5L else 25L) * 1_000_000L
                    },
                )
            val selector = AcceleratorSelector(cache = cache, nanoClock = { clockNanos })
            val caps = capabilities(apiLevel = 34, soc = "MediaTek", hasFp32 = false)

            val result = selector.select(caps, probe) as AcceleratorSelection.Selected

            assertThat(result.fromCache).isFalse()
            assertThat(result.info.provider).isEqualTo(ExecutionProvider.XNNPACK)
            assertThat(cache.read()?.provider).isEqualTo(ExecutionProvider.XNNPACK)
            val failedCachedSession = probe.created.first()
            assertThat(failedCachedSession.provider).isEqualTo(ExecutionProvider.CPU)
            assertThat(failedCachedSession.closed).isTrue()
            val cpuBenchmarkSession = probe.created.last { it.provider == ExecutionProvider.CPU }
            assertThat(cpuBenchmarkSession.closed).isTrue()
            val winnerSession = probe.created.single { it.provider == ExecutionProvider.XNNPACK }
            assertThat(winnerSession.closed).isFalse()
        }

    @Test
    fun `benchmark warmup failure skips failing provider and selects survivor`() =
        runTest {
            var clockNanos = 0L
            val probe =
                FakeProbe(
                    available = setOf(ExecutionProvider.NNAPI, ExecutionProvider.XNNPACK, ExecutionProvider.CPU),
                    onWarmup = { provider ->
                        if (provider == ExecutionProvider.NNAPI) error("nnapi kernel failure")
                        clockNanos += (if (provider == ExecutionProvider.XNNPACK) 12L else 30L) * 1_000_000L
                    },
                )
            val cache = InMemoryAcceleratorCache()
            val selector = AcceleratorSelector(cache = cache, nanoClock = { clockNanos })
            val caps = capabilities(apiLevel = 34, soc = "Exynos", hasFp32 = true)

            val result = selector.select(caps, probe) as AcceleratorSelection.Selected

            assertThat(result.info.provider).isEqualTo(ExecutionProvider.XNNPACK)
            assertThat(result.benchmarks.map { it.provider })
                .containsExactly(ExecutionProvider.XNNPACK, ExecutionProvider.CPU)
                .inOrder()
            assertThat(probe.created.first { it.provider == ExecutionProvider.NNAPI }.closed).isTrue()
            assertThat(probe.created.first { it.provider == ExecutionProvider.CPU }.closed).isTrue()
            assertThat(probe.created.first { it.provider == ExecutionProvider.XNNPACK }.closed).isFalse()
            assertThat(cache.read()?.provider).isEqualTo(ExecutionProvider.XNNPACK)
        }

    @Test
    fun `benchmark returns unavailable and closes all sessions when every warmup fails`() =
        runTest {
            val probe =
                FakeProbe(
                    available = setOf(ExecutionProvider.XNNPACK, ExecutionProvider.CPU),
                    onWarmup = { provider -> error("$provider failed during warmup") },
                )
            val caps = capabilities(apiLevel = 34, soc = "MediaTek", hasFp32 = false)

            val result = AcceleratorSelector().select(caps, probe)

            assertThat(result).isInstanceOf(AcceleratorSelection.Unavailable::class.java)
            val unavailable = result as AcceleratorSelection.Unavailable
            assertThat(unavailable.attempted).hasSize(2)
            assertThat(probe.created).hasSize(2)
            assertThat(probe.created.all { it.closed }).isTrue()
        }

    @Test
    fun `stale device fingerprint invalidates cached provider`() =
        runTest {
            val cache = InMemoryAcceleratorCache()
            cache.write(CachedAccelerator(ExecutionProvider.CPU, appVersion = "1.0.0", deviceFingerprint = "fp-old"))
            var clockNanos = 0L
            val probe =
                FakeProbe(
                    available = setOf(ExecutionProvider.XNNPACK, ExecutionProvider.CPU),
                    onWarmup = { provider ->
                        clockNanos += (if (provider == ExecutionProvider.XNNPACK) 5L else 25L) * 1_000_000L
                    },
                )
            val selector = AcceleratorSelector(cache = cache, nanoClock = { clockNanos })
            val caps = capabilities(apiLevel = 34, soc = "MediaTek", hasFp32 = false)

            val result = selector.select(caps, probe) as AcceleratorSelection.Selected

            assertThat(result.fromCache).isFalse()
            assertThat(result.info.provider).isEqualTo(ExecutionProvider.XNNPACK)
            assertThat(cache.read()?.deviceFingerprint).isEqualTo("fp-1")
            assertThat(probe.created.first { it.provider == ExecutionProvider.CPU }.closed).isTrue()
        }

    @Test
    fun `inv09 isAccelerated is true only for qnn and nnapi`() {
        val cases =
            listOf(
                ExecutionProvider.QNN_HTP to true,
                ExecutionProvider.NNAPI to true,
                ExecutionProvider.XNNPACK to false,
                ExecutionProvider.CPU to false,
                ExecutionProvider.NONE to false,
            )
        for ((provider, expectedAccelerated) in cases) {
            val role =
                if (expectedAccelerated) MlConfig.ROLE_ENCODER_FP32 else MlConfig.ROLE_ENCODER_INT8
            val info = WhisperEncoder.buildEncoderInfo(role, provider)
            assertThat(info.accelerator.isAccelerated).isEqualTo(expectedAccelerated)
            assertThat(info.accelerator.provider).isEqualTo(provider)
        }
    }

    private fun capabilities(
        apiLevel: Int,
        soc: String,
        hasFp32: Boolean,
        hasInt8: Boolean = true,
        nnapiAllowed: Boolean = false,
    ): DeviceCapabilities =
        DeviceCapabilities(
            apiLevel = apiLevel,
            socManufacturer = soc,
            nnapiAllowed = nnapiAllowed,
            hasFp32Model = hasFp32,
            hasInt8Model = hasInt8,
            appVersion = "1.0.0",
            deviceFingerprint = "fp-1",
        )

    private class FakeProbe(
        private val available: Set<ExecutionProvider>,
        private val failInit: Set<ExecutionProvider> = emptySet(),
        private val onWarmup: (ExecutionProvider) -> Unit = {},
    ) : ProviderProbe {
        val created = mutableListOf<FakeSession>()
        var openCount: Int = 0
        var maxConcurrentOpen: Int = 0

        override fun isAvailable(provider: ExecutionProvider): Boolean = provider in available

        override fun tryInitialize(candidate: AcceleratorCandidate): ProbedSession? {
            if (candidate.provider in failInit) return null
            openCount++
            if (openCount > maxConcurrentOpen) maxConcurrentOpen = openCount
            val session =
                FakeSession(
                    provider = candidate.provider,
                    modelRole = candidate.modelRole,
                    onWarmup = onWarmup,
                    onClose = { openCount-- },
                )
            created += session
            return session
        }
    }

    private class FakeSession(
        override val provider: ExecutionProvider,
        override val modelRole: String,
        private val onWarmup: (ExecutionProvider) -> Unit,
        private val onClose: () -> Unit,
    ) : ProbedSession {
        var warmupCount: Int = 0
        var closed: Boolean = false

        override fun runWarmup() {
            warmupCount++
            onWarmup(provider)
        }

        override fun close() {
            if (!closed) {
                closed = true
                onClose()
            }
        }
    }
}
