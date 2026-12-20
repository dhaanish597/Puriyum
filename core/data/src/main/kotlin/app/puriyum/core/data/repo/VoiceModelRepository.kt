package app.puriyum.core.data.repo

import androidx.room.withTransaction
import app.puriyum.core.data.codec.FloatCodec
import app.puriyum.core.data.db.PuriyumDatabase
import app.puriyum.core.data.db.VoiceModelEntity
import app.puriyum.core.model.PhraseQuality
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject

/**
 * A trained voice model as stored. Calibration and metrics stay JSON text here; `:core:recognition` owns
 * their shape.
 *
 * @property version Model version, assigned on insert.
 * @property createdAt Creation time in epoch milliseconds.
 * @property encoderId Id of the encoder the head was trained on.
 * @property phraseOrder Phrase ids in the order of the head's output rows.
 * @property headWeights Head weights, row by row.
 * @property headBias Head bias values.
 * @property calibration Calibration as JSON.
 * @property metrics Training metrics as JSON.
 */
@Suppress("ArrayInDataClass")
public data class VoiceModelRecord(
    val version: Int,
    val createdAt: Long,
    val encoderId: String,
    val phraseOrder: List<String>,
    val headWeights: FloatArray,
    val headBias: FloatArray,
    val calibration: String,
    val metrics: String,
)

/** A voice model about to be stored; the repository assigns the version. */
@Suppress("ArrayInDataClass")
public data class NewVoiceModel(
    val encoderId: String,
    val phraseOrder: List<String>,
    val headWeights: FloatArray,
    val headBias: FloatArray,
    val calibration: String,
    val metrics: String,
)

/** Stores voice model versions. */
public interface VoiceModelRepository {
    /**
     * Inserts [model] as the next version, marks it active and deactivates the others, then keeps only the
     * newest [KEEP_VERSIONS] versions, all in one transaction. Returns the new version.
     */
    public suspend fun insertNewVersion(model: NewVoiceModel): Int

    /**
     * Inserts [model] as the next version, marks it active, keeps only the newest [KEEP_VERSIONS] versions,
     * and replaces all stored phrase quality rows with [quality] stamped with the assigned version, all in
     * one transaction. Returns the new version.
     */
    public suspend fun insertNewVersionWithQuality(
        model: NewVoiceModel,
        quality: List<PhraseQuality>,
    ): Int

    /** The active model, or null before the first training. */
    public fun observeActive(): Flow<VoiceModelRecord?>

    /** The active model now, or null. */
    public suspend fun getActive(): VoiceModelRecord?

    /** Versions that are stored, ascending. */
    public suspend fun versions(): List<Int>

    public companion object {
        /** How many versions are kept so a bad training can be rolled back. */
        public const val KEEP_VERSIONS: Int = 2
    }
}

internal class RoomVoiceModelRepository
    @Inject
    constructor(
        private val db: PuriyumDatabase,
        private val time: TimeSource,
    ) : VoiceModelRepository {
        private val dao get() = db.voiceModelDao()

        override suspend fun insertNewVersion(model: NewVoiceModel): Int =
            db.withTransaction {
                insertModelInTransaction(model)
            }

        override suspend fun insertNewVersionWithQuality(
            model: NewVoiceModel,
            quality: List<PhraseQuality>,
        ): Int =
            db.withTransaction {
                val version = insertModelInTransaction(model)
                val qualityDao = db.phraseQualityDao()
                qualityDao.deleteAll()
                qualityDao.insertAll(quality.map { it.copy(modelVersion = version).toEntity() })
                version
            }

        private suspend fun insertModelInTransaction(model: NewVoiceModel): Int {
            val version = dao.maxVersion() + 1
            dao.deactivateAll()
            dao.insert(
                VoiceModelEntity(
                    version = version,
                    createdAt = time.nowMillis(),
                    encoderId = model.encoderId,
                    phraseOrder = FloatCodec.encodePhraseOrder(model.phraseOrder),
                    headWeights = FloatCodec.encodeFloat32(model.headWeights),
                    headBias = FloatCodec.encodeFloat32(model.headBias),
                    calibration = model.calibration,
                    metrics = model.metrics,
                    active = true,
                ),
            )
            dao.keepLatest(VoiceModelRepository.KEEP_VERSIONS)
            return version
        }

        override fun observeActive(): Flow<VoiceModelRecord?> = dao.observeActive().map { it?.toRecord() }

        override suspend fun getActive(): VoiceModelRecord? = dao.getActive()?.toRecord()

        override suspend fun versions(): List<Int> = dao.versions()

        private fun VoiceModelEntity.toRecord(): VoiceModelRecord =
            VoiceModelRecord(
                version = version,
                createdAt = createdAt,
                encoderId = encoderId,
                phraseOrder = FloatCodec.decodePhraseOrder(phraseOrder),
                headWeights = FloatCodec.decodeFloat32(headWeights),
                headBias = FloatCodec.decodeFloat32(headBias),
                calibration = calibration,
                metrics = metrics,
            )
    }
