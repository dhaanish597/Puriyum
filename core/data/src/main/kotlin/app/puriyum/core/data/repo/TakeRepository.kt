package app.puriyum.core.data.repo

import androidx.room.withTransaction
import app.puriyum.core.data.codec.FloatCodec
import app.puriyum.core.data.db.PuriyumDatabase
import app.puriyum.core.data.db.TakeEntity
import app.puriyum.core.data.db.TakeFeaturesEntity
import app.puriyum.core.data.di.IoDispatcher
import app.puriyum.core.data.files.EncryptedFileStore
import app.puriyum.core.data.files.FileStoreError
import app.puriyum.core.data.files.FileStoreResult
import app.puriyum.core.data.files.StoreDirectory
import app.puriyum.core.data.storage.StorageCheck
import app.puriyum.core.model.PhraseId
import app.puriyum.core.model.Take
import app.puriyum.core.model.TakeId
import app.puriyum.core.model.TakeOrigin
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.util.UUID
import javax.inject.Inject

/**
 * Features of one take (source of truth 12.4 and 18.1). Frame sequences are flattened row by row.
 *
 * @property featureVersion Version of the feature definition.
 * @property encoderId Id of the encoder that produced [emb].
 * @property mfcc MFCC frames, [mfccFrames] rows.
 * @property mfccFrames Number of MFCC frames.
 * @property emb Encoder embedding frames, [embFrames] rows of [embDim] values.
 * @property embFrames Number of embedding frames.
 * @property embDim Values per embedding frame.
 * @property pooled Pooled embedding vector.
 */
@Suppress("ArrayInDataClass")
public data class TakeFeatures(
    val featureVersion: Int,
    val encoderId: String,
    val mfcc: FloatArray,
    val mfccFrames: Int,
    val emb: FloatArray,
    val embFrames: Int,
    val embDim: Int,
    val pooled: FloatArray,
)

/**
 * A take to store.
 *
 * @property phraseId The phrase that was said.
 * @property origin Why the take exists.
 * @property wav The trimmed PCM16 mono 16 kHz WAV bytes (encrypted before they reach the disk).
 * @property durationMs Length of the speech in milliseconds.
 * @property speechRmsDb Speech level in dBFS.
 * @property features Features to store with the take, or null when not computed yet.
 */
@Suppress("ArrayInDataClass")
public data class NewTake(
    val phraseId: PhraseId,
    val origin: TakeOrigin,
    val wav: ByteArray,
    val durationMs: Int,
    val speechRmsDb: Float,
    val features: TakeFeatures? = null,
)

/** Result of [TakeRepository.addTake]. */
public sealed interface AddTakeResult {
    /** The take was stored; [droppedTakeIds] are older confirmed-use takes removed to stay within the cap. */
    public data class Added(
        val take: Take,
        val droppedTakeIds: List<TakeId>,
    ) : AddTakeResult

    /** The phrase already holds [TakeRepository.MAX_TAKES_PER_PHRASE] non-confirmed-use takes. */
    public data object CapReached : AddTakeResult

    /** Less than 50 MB is free, so nothing was stored (source of truth 5.3). */
    public data object LowStorage : AddTakeResult

    /** The audio file could not be written. */
    public data class Failed(
        val error: FileStoreError,
    ) : AddTakeResult
}

/** Takes (recordings), their encrypted audio and their features. */
public interface TakeRepository {
    /** Stores a take atomically: encrypted audio file, database rows, and the 8-take cap (section 14.4). */
    public suspend fun addTake(newTake: NewTake): AddTakeResult

    /** The takes of a phrase, oldest first. */
    public fun observeByPhrase(phraseId: PhraseId): Flow<List<Take>>

    /** The takes of a phrase now, oldest first. */
    public suspend fun listByPhrase(phraseId: PhraseId): List<Take>

    /** How many takes a phrase has. */
    public suspend fun count(phraseId: PhraseId): Int

    /** How many takes exist in total. */
    public fun observeTotalCount(): Flow<Int>

    /** Decrypts the WAV audio of a take. */
    public suspend fun readAudio(id: TakeId): FileStoreResult<ByteArray>

    /** Deletes a take, its features and its audio file. */
    public suspend fun delete(id: TakeId)

    /** Stores or replaces the features of a take. */
    public suspend fun putFeatures(
        id: TakeId,
        features: TakeFeatures,
    )

    /** Returns the features of a take, or null. */
    public suspend fun getFeatures(id: TakeId): TakeFeatures?

    public companion object {
        /** Cap of takes per phrase (section 14.4). */
        public const val MAX_TAKES_PER_PHRASE: Int = 8
    }
}

internal class RoomTakeRepository
    @Inject
    constructor(
        private val db: PuriyumDatabase,
        private val files: EncryptedFileStore,
        private val storage: StorageCheck,
        private val time: TimeSource,
        @IoDispatcher private val io: CoroutineDispatcher,
    ) : TakeRepository {
        private val takes get() = db.takeDao()

        @Suppress("TooGenericExceptionCaught")
        override suspend fun addTake(newTake: NewTake): AddTakeResult =
            withContext(io) {
                if (storage.isLow()) return@withContext AddTakeResult.LowStorage
                val id = UUID.randomUUID().toString()
                val fileName = "$id$AUDIO_SUFFIX"
                val written = files.write(StoreDirectory.TAKES, fileName, newTake.wav)
                if (written is FileStoreResult.Failed) return@withContext AddTakeResult.Failed(written.error)
                val outcome =
                    try {
                        insertRows(id, fileName, newTake)
                    } catch (e: Exception) {
                        files.delete(StoreDirectory.TAKES, fileName)
                        throw e
                    }
                when (outcome) {
                    InsertOutcome.CapReached -> {
                        files.delete(StoreDirectory.TAKES, fileName)
                        AddTakeResult.CapReached
                    }

                    is InsertOutcome.Inserted -> {
                        outcome.dropped.forEach { files.delete(StoreDirectory.TAKES, it.audioFile) }
                        AddTakeResult.Added(outcome.take.toModel(), outcome.dropped.map { TakeId(it.id) })
                    }
                }
            }

        private suspend fun insertRows(
            id: String,
            fileName: String,
            newTake: NewTake,
        ): InsertOutcome =
            db.withTransaction {
                val dropped =
                    dropOverCapBeforeInsert(newTake.phraseId.value)
                        ?: return@withTransaction InsertOutcome.CapReached
                val entity =
                    TakeEntity(
                        id = id,
                        phraseId = newTake.phraseId.value,
                        audioFile = fileName,
                        durationMs = newTake.durationMs,
                        speechRmsDb = newTake.speechRmsDb,
                        origin = newTake.origin.name,
                        createdAt = time.nowMillis(),
                    )
                takes.insert(entity)
                newTake.features?.let { db.takeFeaturesDao().upsert(it.toEntity(id)) }
                InsertOutcome.Inserted(entity, dropped)
            }

        private suspend fun dropOverCapBeforeInsert(phraseId: String): List<TakeEntity>? {
            val excess = takes.count(phraseId) + 1 - TakeRepository.MAX_TAKES_PER_PHRASE
            if (excess <= 0) return emptyList()
            val candidates = takes.confirmedUseOldestFirst(phraseId)
            if (candidates.size < excess) return null
            val victims = candidates.take(excess)
            victims.forEach { takes.delete(it.id) }
            return victims
        }

        private sealed interface InsertOutcome {
            data object CapReached : InsertOutcome

            data class Inserted(
                val take: TakeEntity,
                val dropped: List<TakeEntity>,
            ) : InsertOutcome
        }

        override fun observeByPhrase(phraseId: PhraseId): Flow<List<Take>> =
            takes.observeByPhrase(phraseId.value).map { rows -> rows.map { it.toModel() } }

        override suspend fun listByPhrase(phraseId: PhraseId): List<Take> =
            takes.listByPhrase(phraseId.value).map { it.toModel() }

        override suspend fun count(phraseId: PhraseId): Int = takes.count(phraseId.value)

        override fun observeTotalCount(): Flow<Int> = takes.observeCount()

        override suspend fun readAudio(id: TakeId): FileStoreResult<ByteArray> =
            withContext(io) {
                val row = takes.get(id.value) ?: return@withContext FileStoreResult.Failed(FileStoreError.NOT_FOUND)
                files.read(StoreDirectory.TAKES, row.audioFile)
            }

        override suspend fun delete(id: TakeId) {
            val row = takes.get(id.value) ?: return
            takes.delete(id.value)
            withContext(io) { files.delete(StoreDirectory.TAKES, row.audioFile) }
        }

        override suspend fun putFeatures(
            id: TakeId,
            features: TakeFeatures,
        ) = db.takeFeaturesDao().upsert(features.toEntity(id.value))

        override suspend fun getFeatures(id: TakeId): TakeFeatures? = db.takeFeaturesDao().get(id.value)?.toModel()

        private companion object {
            const val AUDIO_SUFFIX = ".wav.enc"
        }
    }

private fun TakeEntity.toModel(): Take =
    Take(
        id = TakeId(id),
        phraseId = PhraseId(phraseId),
        durationMs = durationMs,
        speechRmsDb = speechRmsDb,
        origin = TakeOrigin.entries.firstOrNull { it.name == origin } ?: TakeOrigin.ENROL,
        createdAt = createdAt,
    )

private fun TakeFeatures.toEntity(takeId: String): TakeFeaturesEntity =
    TakeFeaturesEntity(
        takeId = takeId,
        featureVersion = featureVersion,
        encoderId = encoderId,
        mfcc = FloatCodec.encodeHalf(mfcc),
        mfccFrames = mfccFrames,
        emb = FloatCodec.encodeHalf(emb),
        embFrames = embFrames,
        embDim = embDim,
        pooled = FloatCodec.encodeFloat32(pooled),
    )

private fun TakeFeaturesEntity.toModel(): TakeFeatures =
    TakeFeatures(
        featureVersion = featureVersion,
        encoderId = encoderId,
        mfcc = FloatCodec.decodeHalf(mfcc),
        mfccFrames = mfccFrames,
        emb = FloatCodec.decodeHalf(emb),
        embFrames = embFrames,
        embDim = embDim,
        pooled = FloatCodec.decodeFloat32(pooled),
    )
