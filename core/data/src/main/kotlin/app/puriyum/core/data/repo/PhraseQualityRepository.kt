package app.puriyum.core.data.repo

import androidx.room.withTransaction
import app.puriyum.core.data.db.PhraseQualityEntity
import app.puriyum.core.data.db.PuriyumDatabase
import app.puriyum.core.model.PhraseId
import app.puriyum.core.model.PhraseQuality
import app.puriyum.core.model.PhraseQualityStatus
import app.puriyum.core.model.WeakReason
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject

/** Per-phrase quality results of the latest training (source of truth 14.3). */
public interface PhraseQualityRepository {
    /** Replaces all stored results with [results], in one transaction. */
    public suspend fun replaceAll(results: List<PhraseQuality>)

    /** All stored results. */
    public fun observeAll(): Flow<List<PhraseQuality>>
}

internal class RoomPhraseQualityRepository
    @Inject
    constructor(
        private val db: PuriyumDatabase,
    ) : PhraseQualityRepository {
        override suspend fun replaceAll(results: List<PhraseQuality>) {
            db.withTransaction {
                db.phraseQualityDao().deleteAll()
                db.phraseQualityDao().insertAll(results.map { it.toEntity() })
            }
        }

        override fun observeAll(): Flow<List<PhraseQuality>> =
            db.phraseQualityDao().observeAll().map { rows -> rows.map { it.toModel() } }
    }

private const val CONFUSED_WITH = "CONFUSED_WITH"
private const val TOO_FEW_TAKES = "TOO_FEW_TAKES"
private const val LOW_MARGIN = "LOW_MARGIN"
private const val OFTEN_REPEATED = "OFTEN_REPEATED"

internal fun PhraseQuality.toEntity(): PhraseQualityEntity {
    val (code, detail) =
        when (val r = reason) {
            is WeakReason.ConfusedWith -> CONFUSED_WITH to r.other.value
            WeakReason.TooFewTakes -> TOO_FEW_TAKES to null
            WeakReason.LowMargin -> LOW_MARGIN to null
            WeakReason.OftenRepeated -> OFTEN_REPEATED to null
            null -> null to null
        }
    return PhraseQualityEntity(phraseId.value, modelVersion, status.name, code, detail)
}

private fun PhraseQualityEntity.toModel(): PhraseQuality =
    PhraseQuality(
        phraseId = PhraseId(phraseId),
        modelVersion = modelVersion,
        status = PhraseQualityStatus.entries.firstOrNull { it.name == status } ?: PhraseQualityStatus.WEAK,
        reason =
            when (reason) {
                CONFUSED_WITH -> detail?.let { WeakReason.ConfusedWith(PhraseId(it)) } ?: WeakReason.LowMargin
                TOO_FEW_TAKES -> WeakReason.TooFewTakes
                LOW_MARGIN -> WeakReason.LowMargin
                OFTEN_REPEATED -> WeakReason.OftenRepeated
                else -> null
            },
    )
