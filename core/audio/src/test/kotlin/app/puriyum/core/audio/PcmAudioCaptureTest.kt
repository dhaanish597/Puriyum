package app.puriyum.core.audio

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PcmAudioCaptureTest {
    private fun capture(source: PcmSourceFactory, d: kotlinx.coroutines.CoroutineDispatcher) =
        PcmAudioCapture(source, d)

    @Test fun autoStopsAfterSilence() =
        runTest {
            val src = FakePcmSource(listOf(600 to 8000))
            val r = capture(FakeFactory(src), UnconfinedTestDispatcher(testScheduler)).record()
            r as CaptureResult.Captured
            assertThat(r.reason).isEqualTo(StopReason.SILENCE)
            assertThat(r.durationMs).isEqualTo(2100)
            assertThat(src.released).isEqualTo(1)
        }

    @Test fun stopsAtHardMaximum() =
        runTest {
            val src = FakePcmSource(listOf(20_000 to 8000))
            val cap = capture(FakeFactory(src), UnconfinedTestDispatcher(testScheduler))
            val r = cap.record() as CaptureResult.Captured
            assertThat(r.reason).isEqualTo(StopReason.MAX_DURATION)
            assertThat(r.durationMs).isEqualTo(8000)
            assertThat(src.released).isEqualTo(1)
        }

    @Test fun userStopBeforeMinimumIsTooShort() =
        runTest {
            val src = FakePcmSource(listOf(200 to 8000))
            lateinit var c: PcmAudioCapture
            val stopAfterFirstRead =
                object : PcmSource by src {
                    override fun read(buffer: ShortArray, count: Int): Int = src.read(buffer, count).also { c.stop() }
                }
            c = PcmAudioCapture({ stopAfterFirstRead }, UnconfinedTestDispatcher(testScheduler))
            val r = c.record()
            assertThat(r).isEqualTo(CaptureResult.Failed(RecordingError.TooShort))
            assertThat(src.released).isEqualTo(1)
        }

    @Test fun stopEndsRecordingPromptlyWithAudio() =
        runTest {
            val src = FakePcmSource(listOf(5000 to 8000))
            lateinit var cap: PcmAudioCapture
            var reads = 0
            var wasRecording = false
            var maxLevel = 0f
            var stopSignalled = 0
            val source =
                object : PcmSource by src {
                    override fun read(buffer: ShortArray, count: Int): Int {
                        if (reads == 10) {
                            wasRecording = cap.isRecording.value
                            maxLevel = maxOf(maxLevel, cap.levels.value)
                        }
                        if (++reads == 50) cap.stop()
                        return src.read(buffer, count)
                    }

                    override fun requestStop() {
                        stopSignalled++
                    }
                }
            cap = PcmAudioCapture({ source }, UnconfinedTestDispatcher(testScheduler))
            val r = cap.record() as CaptureResult.Captured
            assertThat(r.reason).isEqualTo(StopReason.USER)
            assertThat(reads).isEqualTo(50)
            assertThat(r.durationMs).isEqualTo(1000)
            assertThat(wasRecording).isTrue()
            assertThat(maxLevel).isGreaterThan(0f)
            assertThat(stopSignalled).isEqualTo(1)
            assertThat(src.released).isEqualTo(1)
            assertThat(cap.isRecording.value).isFalse()
            assertThat(cap.levels.value).isEqualTo(0f)
        }

    @Test fun stopWhenIdleIsSafe() {
        val cap = capture(FakeFactory(FakePcmSource(emptyList())), kotlinx.coroutines.Dispatchers.Unconfined)
        cap.stop()
        assertThat(cap.isRecording.value).isFalse()
    }

    @Test fun permissionDenied() =
        runTest {
            val cap = PcmAudioCapture({ throw SecurityException("no") }, UnconfinedTestDispatcher(testScheduler))
            assertThat(cap.record()).isEqualTo(CaptureResult.Failed(RecordingError.PermissionDenied))
            assertThat(cap.isRecording.value).isFalse()
        }

    @Test fun deviceUnavailable() =
        runTest {
            val dispatcher = UnconfinedTestDispatcher(testScheduler)
            val cap = PcmAudioCapture({ throw PcmSourceUnavailableException("x") }, dispatcher)
            assertThat(cap.record()).isEqualTo(CaptureResult.Failed(RecordingError.DeviceUnavailable))
        }

    @Test fun readErrorIsInterruptedAndReleases() =
        runTest {
            val src = FakePcmSource(listOf(5000 to 8000), failAfterSamples = 3200)
            val cap = capture(FakeFactory(src), UnconfinedTestDispatcher(testScheduler))
            assertThat(cap.record()).isEqualTo(CaptureResult.Failed(RecordingError.Interrupted))
            assertThat(src.released).isEqualTo(1)
        }

    @Test fun cancellationReleasesResources() =
        runTest {
            val src = FakePcmSource(listOf(20_000 to 8000))
            val cap = capture(FakeFactory(src), StandardTestDispatcher(testScheduler))
            val job = launch(start = CoroutineStart.UNDISPATCHED) { cap.record() }
            job.cancelAndJoin()
            testScheduler.advanceUntilIdle()
            assertThat(cap.isRecording.value).isFalse()
            // StandardTestDispatcher never executes openAndRun() before cancelAndJoin().
            assertThat(src.released).isEqualTo(0)
        }

    @Test fun cancellationDuringReadLoopReleases() =
        runTest {
            val src = FakePcmSource(listOf(20_000 to 8000))
            val parent = kotlinx.coroutines.CompletableDeferred<kotlinx.coroutines.Job>()
            var reads = 0
            val source =
                object : PcmSource by src {
                    override fun read(buffer: ShortArray, count: Int): Int {
                        if (++reads == 10) parent.getCompleted().cancel()
                        return src.read(buffer, count)
                    }
                }
            val cap = PcmAudioCapture({ source }, UnconfinedTestDispatcher(testScheduler))
            val job =
                async(UnconfinedTestDispatcher(testScheduler)) {
                    parent.complete(requireNotNull(coroutineContext[kotlinx.coroutines.Job]))
                    cap.record()
                }
            runCatching { job.await() }
            assertThat(src.released).isEqualTo(1)
            assertThat(cap.isRecording.value).isFalse()
            assertThat(reads).isAtMost(11)
        }

    @Test fun secondConcurrentRecordIsRejected() =
        runTest {
            val src = FakePcmSource(listOf(20_000 to 8000))
            lateinit var cap: PcmAudioCapture
            var second: CaptureResult? = null
            val source =
                object : PcmSource by src {
                    override fun read(buffer: ShortArray, count: Int): Int {
                        if (second == null) {
                            second = kotlinx.coroutines.runBlocking { cap.record() }
                            cap.stop()
                        }
                        return src.read(buffer, count)
                    }
                }
            cap = PcmAudioCapture({ source }, UnconfinedTestDispatcher(testScheduler))
            cap.record()
            assertThat(second).isEqualTo(CaptureResult.Failed(RecordingError.DeviceUnavailable))
        }

    @Test fun stopDuringOpenReleasesWithoutRecordingState() =
        runTest {
            val src = FakePcmSource(listOf(2000 to 8000))
            lateinit var cap: PcmAudioCapture
            val seenRecording = mutableListOf<Boolean>()
            cap =
                PcmAudioCapture(
                    {
                        cap.stop()
                        src
                    },
                    UnconfinedTestDispatcher(testScheduler),
                )
            val collector =
                launch(UnconfinedTestDispatcher(testScheduler)) {
                    cap.isRecording.collect { seenRecording += it }
                }
            val result = cap.record()
            collector.cancel()
            assertThat(result).isEqualTo(CaptureResult.Failed(RecordingError.TooShort))
            assertThat(src.released).isEqualTo(1)
            assertThat(seenRecording).doesNotContain(true)
        }

    @Test fun repeatedZeroReadsFailAsInterrupted() =
        runTest {
            var released = 0
            var reads = 0
            val zeroSource =
                object : PcmSource {
                    override fun read(buffer: ShortArray, count: Int): Int {
                        reads++
                        return 0
                    }

                    override fun release() {
                        released++
                    }
                }
            val cap = PcmAudioCapture({ zeroSource }, StandardTestDispatcher(testScheduler))
            val result = cap.record()
            assertThat(result).isEqualTo(CaptureResult.Failed(RecordingError.Interrupted))
            assertThat(reads).isEqualTo(50)
            assertThat(released).isEqualTo(1)
            assertThat(cap.isRecording.value).isFalse()
        }
}
