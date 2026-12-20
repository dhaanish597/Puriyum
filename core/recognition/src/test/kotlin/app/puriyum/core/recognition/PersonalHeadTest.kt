package app.puriyum.core.recognition

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import java.util.concurrent.CancellationException
import kotlin.test.Test
import kotlin.test.assertFailsWith

class PersonalHeadTest {
    private val trainer = HeadTrainer()

    @Test
    fun `reaches at least 98 percent train accuracy on gaussian clusters`() =
        runBlocking {
            val takes = SyntheticEmbeddings.takes(classes = 8, takesPerClass = 4, frameDim = 24, seed = 1)
            val result = trainer.train(SyntheticEmbeddings.ids(8), takes, seed = 7)
            assertThat(result.trainAccuracy).isAtLeast(0.98f)
            assertThat(result.epochs).isIn(1..80)
            assertThat(result.wallMillis).isAtLeast(0L)
        }

    @Test
    fun `classifies fresh takes of the same clusters`() =
        runBlocking {
            val ids = SyntheticEmbeddings.ids(6)
            val all = SyntheticEmbeddings.takes(6, 6, 24, seed = 11, frameNoise = 0.3f)
            val byPhrase = all.groupBy { it.phraseId }
            val train = ids.flatMap { byPhrase.getValue(it).take(3) }
            val fresh = ids.flatMap { byPhrase.getValue(it).drop(3) }
            val head = trainer.train(ids, train, seed = 1).head
            val correct = fresh.count { ids[head.predict(it.pooled)] == it.phraseId }
            assertThat(correct.toFloat() / fresh.size).isAtLeast(0.98f)
            assertThat(head.probabilities(fresh[0].pooled).sum()).isWithin(1e-4f).of(1f)
            assertThat(head.logProbabilities(fresh[0].pooled).max()).isAtMost(0f)
        }

    @Test
    fun `same seed gives identical weights and a different seed does not`() =
        runBlocking {
            val ids = SyntheticEmbeddings.ids(5)
            val takes = SyntheticEmbeddings.takes(5, 3, 16, seed = 3)
            val a = trainer.train(ids, takes, seed = 42)
            val b = trainer.train(ids, takes, seed = 42)
            val c = trainer.train(ids, takes, seed = 43)
            assertThat(a.head.weights()).isEqualTo(b.head.weights())
            assertThat(a.head.bias()).isEqualTo(b.head.bias())
            assertThat(a.epochs).isEqualTo(b.epochs)
            assertThat(a.head.weights()).isNotEqualTo(c.head.weights())
        }

    @Test
    fun `cancellation is respected between epochs`() =
        runBlocking {
            val config = RecognitionConfig(headEarlyStopDelta = -1f)
            val takes = SyntheticEmbeddings.takes(5, 3, 16, seed = 3)
            val seen = ArrayList<Int>()
            val gate = CompletableDeferred<Unit>()
            val job =
                async(Dispatchers.Default, start = CoroutineStart.LAZY) {
                    HeadTrainer(config).train(SyntheticEmbeddings.ids(5), takes, seed = 1) { progress ->
                        seen += progress.epoch
                        if (progress.epoch == 3) gate.complete(Unit)
                    }
                }
            job.start()
            gate.await()
            job.cancel()
            assertFailsWith<CancellationException> { job.await() }
            assertThat(seen.size).isLessThan(config.headMaxEpochs)
        }

    @Test
    fun `stops early when the loss no longer improves`() =
        runBlocking {
            val takes = SyntheticEmbeddings.takes(4, 3, 16, seed = 5, frameNoise = 0.1f)
            val result = trainer.train(SyntheticEmbeddings.ids(4), takes, seed = 2)
            assertThat(result.stoppedEarly).isTrue()
            assertThat(result.epochs).isLessThan(80)
        }

    @Test
    fun `reports progress once per epoch`() =
        runBlocking {
            val takes = SyntheticEmbeddings.takes(3, 2, 8, seed = 5)
            val epochs = ArrayList<Int>()
            val result = trainer.train(SyntheticEmbeddings.ids(3), takes, seed = 2) { epochs += it.epoch }
            assertThat(epochs).isEqualTo((1..result.epochs).toList())
        }

    @Test
    fun `trains with a single take per phrase`() =
        runBlocking {
            val takes = SyntheticEmbeddings.takes(4, 1, 8, seed = 9)
            val result = trainer.train(SyntheticEmbeddings.ids(4), takes, seed = 2)
            assertThat(result.trainAccuracy).isEqualTo(1f)
        }

    @Test
    fun `rejects takes that do not fit the class list`() {
        val takes = SyntheticEmbeddings.takes(3, 2, 8, seed = 5)
        val ids = SyntheticEmbeddings.ids(3)
        assertFailsWith<IllegalArgumentException> { runBlocking { trainer.train(ids.take(2), takes, 1) } }
        assertFailsWith<IllegalArgumentException> { runBlocking { trainer.train(ids + ids[0], takes, 1) } }
        assertFailsWith<IllegalArgumentException> { runBlocking { trainer.train(emptyList(), takes, 1) } }
        assertFailsWith<IllegalArgumentException> { runBlocking { trainer.train(ids, emptyList(), 1) } }
        assertFailsWith<IllegalArgumentException> {
            runBlocking { trainer.train(SyntheticEmbeddings.ids(4), takes, 1) }
        }
        val bad = takes + TrainingTake(takes[0].phraseId, takes[0].frames, FloatArray(3))
        assertFailsWith<IllegalArgumentException> { runBlocking { trainer.train(ids, bad, 1) } }
        val emptyFrames = takes + TrainingTake(takes[0].phraseId, emptyArray(), takes[0].pooled)
        assertFailsWith<IllegalArgumentException> { runBlocking { trainer.train(ids, emptyFrames, 1) } }
        val wrongFrameDim = takes + TrainingTake(takes[0].phraseId, arrayOf(FloatArray(3)), takes[0].pooled)
        assertFailsWith<IllegalArgumentException> { runBlocking { trainer.train(ids, wrongFrameDim, 1) } }
        val raggedFrames =
            takes + TrainingTake(takes[0].phraseId, arrayOf(takes[0].frames[0], FloatArray(3)), takes[0].pooled)
        assertFailsWith<IllegalArgumentException> { runBlocking { trainer.train(ids, raggedFrames, 1) } }
    }

    @Test
    fun `head validates sizes and does not alias its arrays`() {
        val weights = FloatArray(4)
        val head = PersonalHead(SyntheticEmbeddings.ids(2), 2, weights, FloatArray(2))
        weights[0] = 5f
        assertThat(head.weights()[0]).isEqualTo(0f)
        head.weights()[1] = 3f
        assertThat(head.weights()[1]).isEqualTo(0f)
        assertThat(head.classCount).isEqualTo(2)
        assertFailsWith<IllegalArgumentException> { head.logits(FloatArray(3)) }
        assertFailsWith<IllegalArgumentException> { PersonalHead(emptyList(), 2, FloatArray(0), FloatArray(0)) }
        assertFailsWith<IllegalArgumentException> {
            PersonalHead(SyntheticEmbeddings.ids(2), 2, FloatArray(3), FloatArray(2))
        }
        assertFailsWith<IllegalArgumentException> {
            PersonalHead(SyntheticEmbeddings.ids(2), 2, FloatArray(4), FloatArray(1))
        }
    }

    @Test
    fun `realistic size trains within the budget`() =
        runBlocking {
            val takes = SyntheticEmbeddings.takes(classes = 24, takesPerClass = 4, frameDim = 384, seed = 21)
            val result = trainer.train(SyntheticEmbeddings.ids(24), takes, seed = 1)
            assertThat(result.wallMillis).isAtMost(10_000L)
            assertThat(result.trainAccuracy).isAtLeast(0.98f)
        }
}
