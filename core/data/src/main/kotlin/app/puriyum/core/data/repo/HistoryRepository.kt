package app.puriyum.core.data.repo

import app.puriyum.core.data.db.HistoryDao
import app.puriyum.core.data.db.HistoryEventEntity
import app.puriyum.core.model.Candidate
import app.puriyum.core.model.HistoryEvent
import app.puriyum.core.model.Outcome
import app.puriyum.core.model.PhraseId
import app.puriyum.core.model.Source
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import javax.inject.Inject

/** Stores speak and stayed-quiet events for history views and retention cleanup (source of truth 21). */
public interface HistoryRepository {
    /** Saves [event]. Raw audio is never stored in history. */
    public suspend fun record(event: HistoryEvent)

    /** Observes events in `[fromMillis, toMillis)`, newest first. */
    public fun observeBetween(
        fromMillis: Long,
        toMillis: Long,
    ): Flow<List<HistoryEvent>>

    /** Lists events in `[fromMillis, toMillis)`, newest first. */
    public suspend fun listBetween(
        fromMillis: Long,
        toMillis: Long,
    ): List<HistoryEvent>

    /** Timestamps of events in `[fromMillis, toMillis)` where outcome is not [Outcome.STAYED_QUIET]. */
    public suspend fun spokenTimesBetween(
        fromMillis: Long,
        toMillis: Long,
    ): List<Long>

    /** Deletes events strictly older than [cutoffMillis] and returns the number of rows removed. */
    public suspend fun deleteOlderThan(cutoffMillis: Long): Int

    /** Deletes all history events. */
    public suspend fun deleteAll()
}

internal class RoomHistoryRepository
    @Inject
    constructor(
        private val dao: HistoryDao,
    ) : HistoryRepository {
        override suspend fun record(event: HistoryEvent) {
            dao.insert(event.toEntity())
        }

        override fun observeBetween(
            fromMillis: Long,
            toMillis: Long,
        ): Flow<List<HistoryEvent>> =
            dao.observeBetween(fromMillis, toMillis).map { rows -> rows.map { it.toModel() } }

        override suspend fun listBetween(
            fromMillis: Long,
            toMillis: Long,
        ): List<HistoryEvent> = dao.listBetween(fromMillis, toMillis).map { it.toModel() }

        override suspend fun spokenTimesBetween(
            fromMillis: Long,
            toMillis: Long,
        ): List<Long> = dao.spokenTimesBetween(fromMillis, toMillis)

        override suspend fun deleteOlderThan(cutoffMillis: Long): Int = dao.deleteOlderThan(cutoffMillis)

        override suspend fun deleteAll() {
            dao.deleteAll()
        }
    }

@Serializable
private data class CandidateJson(
    val phraseId: String,
    val probability: Float,
    val embeddingDistance: Float? = null,
    val mfccDistance: Float,
)

private val historyJson = Json { ignoreUnknownKeys = true }
private val candidateListSerializer = ListSerializer(CandidateJson.serializer())

private fun HistoryEvent.toEntity(): HistoryEventEntity =
    HistoryEventEntity(
        id = id,
        at = at,
        phraseId = phraseId?.value,
        outcome = outcome.name,
        source = source.name,
        candidates = encodeCandidates(candidates),
        latencyMs = latencyMs,
    )

private fun HistoryEventEntity.toModel(): HistoryEvent =
    HistoryEvent(
        id = id,
        at = at,
        phraseId = phraseId?.let(::PhraseId),
        outcome = Outcome.entries.firstOrNull { it.name == outcome } ?: Outcome.STAYED_QUIET,
        source = Source.entries.firstOrNull { it.name == source } ?: Source.VOICE,
        candidates = decodeCandidates(candidates),
        latencyMs = latencyMs,
    )

private fun encodeCandidates(candidates: List<Candidate>): String? {
    if (candidates.isEmpty()) return null
    val encoded =
        candidates.map {
            CandidateJson(
                phraseId = it.phraseId.value,
                probability = it.probability,
                embeddingDistance = it.embeddingDistance,
                mfccDistance = it.mfccDistance,
            )
        }
    return historyJson.encodeToString(candidateListSerializer, encoded)
}

private fun decodeCandidates(raw: String?): List<Candidate> {
    if (raw.isNullOrBlank()) return emptyList()
    return runCatching {
        historyJson.decodeFromString(candidateListSerializer, raw).map {
            Candidate(
                phraseId = PhraseId(it.phraseId),
                probability = it.probability,
                embeddingDistance = it.embeddingDistance,
                mfccDistance = it.mfccDistance,
            )
        }
    }.getOrDefault(emptyList())
}
