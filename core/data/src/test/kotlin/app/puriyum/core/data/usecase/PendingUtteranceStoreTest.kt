package app.puriyum.core.data.usecase

import app.puriyum.core.dsp.FeatureMatrix
import app.puriyum.core.model.GateDecision
import app.puriyum.core.model.RejectReason
import app.puriyum.core.recognition.RecognitionLatency
import app.puriyum.core.recognition.RecognitionOutcome
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class PendingUtteranceStoreTest {
    @Test
    fun putGetRemoveAndClearWorkAndEnforceBoundedCapacity() {
        val store = PendingUtteranceStore(maxSize = 3)
        store.put(utterance("u1"))
        store.put(utterance("u2"))
        store.put(utterance("u3"))
        assertThat(store.size()).isEqualTo(3)
        assertThat(store.get("u1")).isNotNull()

        store.put(utterance("u4"))
        assertThat(store.size()).isEqualTo(3)
        assertThat(store.get("u1")).isNull()
        assertThat(store.get("u2")).isNotNull()
        assertThat(store.get("u4")).isNotNull()

        val removed = store.remove("u2")
        assertThat(removed?.id).isEqualTo("u2")
        assertThat(store.get("u2")).isNull()
        assertThat(store.size()).isEqualTo(2)

        store.clear()
        assertThat(store.size()).isEqualTo(0)
        assertThat(store.get("u4")).isNull()
    }

    @Test
    fun defaultCapacityIsFive() {
        val store = PendingUtteranceStore()
        repeat(7) { index -> store.put(utterance("u$index")) }
        assertThat(store.size()).isEqualTo(5)
        assertThat(store.get("u0")).isNull()
        assertThat(store.get("u1")).isNull()
        assertThat(store.get("u2")).isNotNull()
        assertThat(store.get("u6")).isNotNull()
    }

    @Test
    fun pendingUtteranceEqualsAndHashCodeUseWavContent() {
        val sharedResult = sampleDecided()
        val a = utterance("u1", byteArrayOf(1, 2, 3), sharedResult)
        val b = utterance("u1", byteArrayOf(1, 2, 3), sharedResult)
        val c = utterance("u1", byteArrayOf(1, 2, 4), sharedResult)

        assertThat(a).isEqualTo(b)
        assertThat(a.hashCode()).isEqualTo(b.hashCode())
        assertThat(a).isNotEqualTo(c)
    }

    private fun sampleDecided(): RecognitionOutcome.Decided =
        RecognitionOutcome.Decided(
            decision = GateDecision.Reject(RejectReason.LOW_CONFIDENCE, emptyList()),
            latency = RecognitionLatency(1L, 0L, 1L, 1L),
            trimmedSamples = FloatArray(10),
            mfcc = FeatureMatrix(1, 2, floatArrayOf(0f, 0f)),
            encoded = null,
        )

    private fun utterance(
        id: String,
        wav: ByteArray = byteArrayOf(1, 2, 3),
        result: RecognitionOutcome.Decided = sampleDecided(),
    ): PendingUtterance =
        PendingUtterance(
            id = id,
            wav = wav,
            durationMs = 500,
            speechRmsDb = -20f,
            result = result,
            createdAtMs = 1_000L,
            modelVersion = 1,
            encoderId = MFCC_ONLY_ENCODER_ID,
        )
}
