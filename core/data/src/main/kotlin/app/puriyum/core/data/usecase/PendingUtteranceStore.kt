package app.puriyum.core.data.usecase

import app.puriyum.core.recognition.RecognitionOutcome
import javax.inject.Inject
import javax.inject.Singleton

/**
 * In-memory snapshot of a recently recognised utterance awaiting user confirmation or "Teach later" (INV-01).
 *
 * Held only in RAM until the user explicitly confirms a phrase or saves it to the teach inbox.
 * Never carries a `SpeakAuthorization`.
 *
 * @property id Unique identifier for this pending utterance.
 * @property wav Trimmed PCM16 mono 16 kHz WAV bytes.
 * @property durationMs Speech duration in milliseconds.
 * @property speechRmsDb Speech RMS level in dBFS before normalisation.
 * @property result Recognition gate outcome and extracted features.
 * @property createdAtMs Capture time in epoch milliseconds.
 * @property modelVersion Version of the active voice model that produced [result].
 * @property encoderId Encoder id of the active voice model that produced [result].
 */
public data class PendingUtterance(
    val id: String,
    val wav: ByteArray,
    val durationMs: Int,
    val speechRmsDb: Float,
    val result: RecognitionOutcome.Decided,
    val createdAtMs: Long,
    val modelVersion: Int,
    val encoderId: String,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is PendingUtterance) return false
        return id == other.id &&
            wav.contentEquals(other.wav) &&
            durationMs == other.durationMs &&
            speechRmsDb == other.speechRmsDb &&
            result == other.result &&
            createdAtMs == other.createdAtMs &&
            modelVersion == other.modelVersion &&
            encoderId == other.encoderId
    }

    override fun hashCode(): Int {
        var hash = id.hashCode()
        hash = HASH_MULTIPLIER * hash + wav.contentHashCode()
        hash = HASH_MULTIPLIER * hash + durationMs
        hash = HASH_MULTIPLIER * hash + speechRmsDb.hashCode()
        hash = HASH_MULTIPLIER * hash + result.hashCode()
        hash = HASH_MULTIPLIER * hash + createdAtMs.hashCode()
        hash = HASH_MULTIPLIER * hash + modelVersion
        hash = HASH_MULTIPLIER * hash + encoderId.hashCode()
        return hash
    }

    private companion object {
        const val HASH_MULTIPLIER = 31
    }
}

/**
 * Bounded, thread-safe in-memory store for recent [PendingUtterance] items.
 *
 * Performs zero disk writes so rejected or abandoned utterances are never persisted unless the user opts in.
 * Call [clear] during wipe (INV-06) or session teardown.
 */
@Singleton
public class PendingUtteranceStore internal constructor(
    private val maxSize: Int,
) {
    /** Creates a store retaining up to [DEFAULT_MAX_SIZE] recent utterances. */
    @Inject
    public constructor() : this(DEFAULT_MAX_SIZE)

    private val lock = Any()
    private val entries = LinkedHashMap<String, PendingUtterance>()

    init {
        require(maxSize > 0) { "maxSize must be positive" }
    }

    /** Inserts or refreshes [utterance], evicting the oldest entries when capacity is exceeded. */
    public fun put(utterance: PendingUtterance) {
        synchronized(lock) {
            entries.remove(utterance.id)
            entries[utterance.id] = utterance
            while (entries.size > maxSize) {
                val oldestKey = entries.entries.first().key
                entries.remove(oldestKey)
            }
        }
    }

    /** Returns the pending utterance for [id], or `null` if missing or evicted. */
    public fun get(id: String): PendingUtterance? = synchronized(lock) { entries[id] }

    /** Removes and returns the pending utterance for [id], or `null` if absent. */
    public fun remove(id: String): PendingUtterance? = synchronized(lock) { entries.remove(id) }

    /** Removes all pending utterances from memory. */
    public fun clear() {
        synchronized(lock) { entries.clear() }
    }

    /** Returns the number of utterances currently retained in memory. */
    public fun size(): Int = synchronized(lock) { entries.size }

    public companion object {
        /** Default maximum number of pending utterances kept in RAM. */
        public const val DEFAULT_MAX_SIZE: Int = 5
    }
}
