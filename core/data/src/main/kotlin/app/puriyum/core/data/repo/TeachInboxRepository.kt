package app.puriyum.core.data.repo

import app.puriyum.core.data.db.TeachInboxDao
import app.puriyum.core.data.db.TeachInboxEntity
import app.puriyum.core.data.di.IoDispatcher
import app.puriyum.core.data.files.EncryptedFileStore
import app.puriyum.core.data.files.FileStoreError
import app.puriyum.core.data.files.FileStoreResult
import app.puriyum.core.data.files.StoreDirectory
import app.puriyum.core.data.storage.StorageCheck
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.util.UUID
import javax.inject.Inject

/**
 * One unlabelled recording waiting in the teach inbox for caregiver review (source of truth 20).
 *
 * @property id Stable identifier of the inbox item.
 * @property createdAt Time the recording was saved, in epoch milliseconds.
 */
public data class TeachInboxItem(
    val id: String,
    val createdAt: Long,
)

/** Result of saving a recording into the teach inbox. */
public sealed interface AddInboxResult {
    /** The encrypted audio file and database row were stored. */
    public data class Added(
        val item: TeachInboxItem,
    ) : AddInboxResult

    /** Less than 50 MB is free, so nothing was stored (source of truth 5.3). */
    public data object LowStorage : AddInboxResult

    /** The encrypted audio file could not be written. */
    public data class Failed(
        val error: FileStoreError,
    ) : AddInboxResult
}

/** Manages recordings saved to be taught as new phrases later, encrypted under [StoreDirectory.INBOX]. */
public interface TeachInboxRepository {
    /** Encrypts and stores [wav] as a new inbox item. */
    public suspend fun add(wav: ByteArray): AddInboxResult

    /** Observes all inbox items, newest first. */
    public fun observeAll(): Flow<List<TeachInboxItem>>

    /** Decrypts the WAV audio for the item with [id]. */
    public suspend fun readAudio(id: String): FileStoreResult<ByteArray>

    /** Deletes the inbox row and its encrypted audio file. */
    public suspend fun delete(id: String)
}

internal class RoomTeachInboxRepository
    @Inject
    constructor(
        private val dao: TeachInboxDao,
        private val files: EncryptedFileStore,
        private val storage: StorageCheck,
        private val time: TimeSource,
        @IoDispatcher private val io: CoroutineDispatcher,
    ) : TeachInboxRepository {
        @Suppress("TooGenericExceptionCaught")
        override suspend fun add(wav: ByteArray): AddInboxResult =
            withContext(io) {
                if (storage.isLow()) return@withContext AddInboxResult.LowStorage
                val id = UUID.randomUUID().toString()
                val fileName = "$id$AUDIO_SUFFIX"
                val written = files.write(StoreDirectory.INBOX, fileName, wav)
                if (written is FileStoreResult.Failed) return@withContext AddInboxResult.Failed(written.error)
                val entity = TeachInboxEntity(id = id, audioFile = fileName, createdAt = time.nowMillis())
                try {
                    dao.insert(entity)
                } catch (e: Exception) {
                    files.delete(StoreDirectory.INBOX, fileName)
                    throw e
                }
                AddInboxResult.Added(entity.toModel())
            }

        override fun observeAll(): Flow<List<TeachInboxItem>> =
            dao.observeAll().map { rows -> rows.map { it.toModel() } }

        override suspend fun readAudio(id: String): FileStoreResult<ByteArray> =
            withContext(io) {
                val row = dao.get(id) ?: return@withContext FileStoreResult.Failed(FileStoreError.NOT_FOUND)
                files.read(StoreDirectory.INBOX, row.audioFile)
            }

        override suspend fun delete(id: String) {
            val row = dao.get(id) ?: return
            dao.delete(id)
            withContext(io) { files.delete(StoreDirectory.INBOX, row.audioFile) }
        }

        private companion object {
            const val AUDIO_SUFFIX = ".wav.enc"
        }
    }

private fun TeachInboxEntity.toModel(): TeachInboxItem = TeachInboxItem(id = id, createdAt = createdAt)
