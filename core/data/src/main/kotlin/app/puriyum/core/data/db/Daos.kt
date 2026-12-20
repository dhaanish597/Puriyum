package app.puriyum.core.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
internal interface ProfileDao {
    @Query("SELECT * FROM profile WHERE id = 1")
    fun observe(): Flow<ProfileEntity?>

    @Query("SELECT * FROM profile WHERE id = 1")
    suspend fun get(): ProfileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(profile: ProfileEntity)
}

@Dao
internal interface CategoryDao {
    @Query("SELECT * FROM category ORDER BY sortOrder")
    fun observeAll(): Flow<List<CategoryEntity>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAllIgnoring(categories: List<CategoryEntity>)

    @Query("SELECT COUNT(*) FROM category")
    suspend fun count(): Int
}

@Dao
internal interface PhraseDao {
    @Query("SELECT * FROM phrase ORDER BY categoryId, createdAt, id")
    fun observeAll(): Flow<List<PhraseEntity>>

    @Query("SELECT * FROM phrase WHERE active = 1 ORDER BY categoryId, createdAt, id")
    fun observeActive(): Flow<List<PhraseEntity>>

    @Query("SELECT * FROM phrase WHERE id = :id")
    suspend fun get(id: String): PhraseEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAllIgnoring(phrases: List<PhraseEntity>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(phrase: PhraseEntity)

    @Query("UPDATE phrase SET active = 0")
    suspend fun deactivateAll()

    @Query("UPDATE phrase SET active = 1 WHERE id IN (:ids)")
    suspend fun activate(ids: List<String>)

    @Query("UPDATE phrase SET usageCount = usageCount + 1 WHERE id = :id")
    suspend fun incrementUsage(id: String)

    @Query("UPDATE phrase SET familyVoiceFile = :file WHERE id = :id")
    suspend fun setFamilyVoiceFile(
        id: String,
        file: String?,
    )

    @Query("SELECT COUNT(*) FROM phrase")
    suspend fun count(): Int
}

@Dao
internal interface TakeDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(take: TakeEntity)

    @Query("SELECT * FROM take WHERE phraseId = :phraseId ORDER BY createdAt, id")
    fun observeByPhrase(phraseId: String): Flow<List<TakeEntity>>

    @Query("SELECT * FROM take WHERE phraseId = :phraseId ORDER BY createdAt, id")
    suspend fun listByPhrase(phraseId: String): List<TakeEntity>

    @Query("SELECT * FROM take WHERE id = :id")
    suspend fun get(id: String): TakeEntity?

    @Query("SELECT COUNT(*) FROM take WHERE phraseId = :phraseId")
    suspend fun count(phraseId: String): Int

    @Query("SELECT COUNT(*) FROM take")
    fun observeCount(): Flow<Int>

    @Query("SELECT * FROM take WHERE phraseId = :phraseId AND origin = 'CONFIRMED_USE' ORDER BY createdAt, id")
    suspend fun confirmedUseOldestFirst(phraseId: String): List<TakeEntity>

    @Query("DELETE FROM take WHERE id = :id")
    suspend fun delete(id: String)

    @Query("SELECT audioFile FROM take")
    suspend fun allAudioFiles(): List<String>
}

@Dao
internal interface TakeFeaturesDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(features: TakeFeaturesEntity)

    @Query("SELECT * FROM take_features WHERE takeId = :takeId")
    suspend fun get(takeId: String): TakeFeaturesEntity?
}

@Dao
internal interface VoiceModelDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(model: VoiceModelEntity)

    @Query("UPDATE voice_model SET active = 0")
    suspend fun deactivateAll()

    @Query("SELECT COALESCE(MAX(version), 0) FROM voice_model")
    suspend fun maxVersion(): Int

    @Query("SELECT * FROM voice_model WHERE active = 1 ORDER BY version DESC LIMIT 1")
    fun observeActive(): Flow<VoiceModelEntity?>

    @Query("SELECT * FROM voice_model WHERE active = 1 ORDER BY version DESC LIMIT 1")
    suspend fun getActive(): VoiceModelEntity?

    @Query("SELECT version FROM voice_model ORDER BY version")
    suspend fun versions(): List<Int>

    @Query(
        "DELETE FROM voice_model WHERE version NOT IN " +
            "(SELECT version FROM voice_model ORDER BY version DESC LIMIT :keep)",
    )
    suspend fun keepLatest(keep: Int)
}

@Dao
internal interface PhraseQualityDao {
    @Query("SELECT * FROM phrase_quality")
    fun observeAll(): Flow<List<PhraseQualityEntity>>

    @Query("DELETE FROM phrase_quality")
    suspend fun deleteAll()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(rows: List<PhraseQualityEntity>)
}

@Dao
internal interface HistoryDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(event: HistoryEventEntity)

    @Query("SELECT * FROM history_event WHERE at >= :from AND at < :to ORDER BY at DESC")
    fun observeBetween(
        from: Long,
        to: Long,
    ): Flow<List<HistoryEventEntity>>

    @Query("SELECT * FROM history_event WHERE at >= :from AND at < :to ORDER BY at DESC")
    suspend fun listBetween(
        from: Long,
        to: Long,
    ): List<HistoryEventEntity>

    @Query("SELECT at FROM history_event WHERE at >= :from AND at < :to AND outcome != 'STAYED_QUIET'")
    suspend fun spokenTimesBetween(
        from: Long,
        to: Long,
    ): List<Long>

    @Query("DELETE FROM history_event WHERE at < :cutoff")
    suspend fun deleteOlderThan(cutoff: Long): Int

    @Query("DELETE FROM history_event")
    suspend fun deleteAll()
}

@Dao
internal interface TeachInboxDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(item: TeachInboxEntity)

    @Query("SELECT * FROM teach_inbox ORDER BY createdAt DESC, id")
    fun observeAll(): Flow<List<TeachInboxEntity>>

    @Query("SELECT * FROM teach_inbox WHERE id = :id")
    suspend fun get(id: String): TeachInboxEntity?

    @Query("DELETE FROM teach_inbox WHERE id = :id")
    suspend fun delete(id: String)
}
