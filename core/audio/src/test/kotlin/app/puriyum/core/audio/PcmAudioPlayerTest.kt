package app.puriyum.core.audio

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Test

private const val NEVER_ENDS = -1_000_000

@OptIn(ExperimentalCoroutinesApi::class)
class PcmAudioPlayerTest {
    private class Track(
        var frames: Int = 0,
        private val step: Int = 160,
    ) : PcmTrack {
        var released = 0

        override fun playedFrames(): Int = frames.also { frames += step }

        override fun release() {
            released++
        }
    }

    @Test fun playsUntilDoneThenReleases() =
        runTest {
            val track = Track()
            val player = PcmAudioPlayer({ track }, StandardTestDispatcher(testScheduler))
            player.play(ShortArray(1600))
            assertThat(track.released).isEqualTo(1)
            assertThat(player.isPlaying.value).isFalse()
        }

    @Test fun stopEndsPlayback() =
        runTest {
            val track = Track(frames = NEVER_ENDS)
            val dispatcher = StandardTestDispatcher(testScheduler)
            val player = PcmAudioPlayer({ track }, dispatcher)
            val job = launch { player.play(ShortArray(16_000)) }
            advanceTimeBy(100)
            assertThat(player.isPlaying.value).isTrue()
            player.stop()
            job.join()
            assertThat(track.released).isEqualTo(1)
            assertThat(player.isPlaying.value).isFalse()
        }

    @Test fun cancellationReleasesTrack() =
        runTest {
            val track = Track(frames = NEVER_ENDS)
            val dispatcher = StandardTestDispatcher(testScheduler)
            val player = PcmAudioPlayer({ track }, dispatcher)
            val job = launch(start = CoroutineStart.UNDISPATCHED) { player.play(ShortArray(16_000)) }
            advanceTimeBy(100)
            job.cancelAndJoin()
            assertThat(track.released).isEqualTo(1)
            assertThat(player.isPlaying.value).isFalse()
        }

    @Test fun secondPlayPreemptsFirst() =
        runTest {
            val first = Track(frames = NEVER_ENDS)
            val second = Track(frames = 0, step = 400)
            val tracks = ArrayDeque(listOf(first, second))
            val dispatcher = StandardTestDispatcher(testScheduler)
            val player = PcmAudioPlayer({ tracks.removeFirst() }, dispatcher)
            val firstJob = launch { player.play(ShortArray(16_000)) }
            advanceTimeBy(100)
            assertThat(player.isPlaying.value).isTrue()

            val secondJob = launch { player.play(ShortArray(1600)) }
            runCurrent()
            assertThat(first.released).isEqualTo(1)
            assertThat(player.isPlaying.value).isTrue()

            firstJob.join()
            secondJob.join()
            assertThat(second.released).isEqualTo(1)
            assertThat(player.isPlaying.value).isFalse()
        }

    @Test fun emptyPcmDoesNotStartTrack() =
        runTest {
            var started = 0
            val player =
                PcmAudioPlayer(
                    {
                        started++
                        Track()
                    },
                    StandardTestDispatcher(testScheduler),
                )
            player.play(ShortArray(0))
            assertThat(started).isEqualTo(0)
            assertThat(player.isPlaying.value).isFalse()
        }

    @Test fun stopRacingFactoryStartReleasesTrack() =
        runTest {
            val track = Track(frames = 0, step = 0)
            val seenPlaying = mutableListOf<Boolean>()
            lateinit var player: PcmAudioPlayer
            player =
                PcmAudioPlayer(
                    {
                        player.stop()
                        track
                    },
                    StandardTestDispatcher(testScheduler),
                )
            val collector =
                launch(start = CoroutineStart.UNDISPATCHED) {
                    player.isPlaying.collect { seenPlaying += it }
                }
            player.play(ShortArray(1600))
            collector.cancel()
            assertThat(track.released).isEqualTo(1)
            assertThat(player.isPlaying.value).isFalse()
            assertThat(seenPlaying).doesNotContain(true)
        }

    @Test fun stalledTrackTimesOutAndReleases() =
        runTest {
            val track = Track(frames = 0, step = 0)
            val player = PcmAudioPlayer({ track }, StandardTestDispatcher(testScheduler))
            player.play(ShortArray(16_000))
            assertThat(track.released).isEqualTo(1)
            assertThat(player.isPlaying.value).isFalse()
        }

    @Test fun stopWhenIdleIsSafe() {
        PcmAudioPlayer({ Track() }, kotlinx.coroutines.Dispatchers.Unconfined).stop()
    }
}
