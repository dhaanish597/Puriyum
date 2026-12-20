package app.puriyum.core.data.db

import androidx.room.Database
import androidx.room.RoomDatabase

/** The Puriyum database `puriyum.db` (source of truth 18.1), encrypted with SQLCipher in production. */
@Database(
    entities = [
        ProfileEntity::class,
        CategoryEntity::class,
        PhraseEntity::class,
        TakeEntity::class,
        TakeFeaturesEntity::class,
        VoiceModelEntity::class,
        PhraseQualityEntity::class,
        HistoryEventEntity::class,
        TeachInboxEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
internal abstract class PuriyumDatabase : RoomDatabase() {
    abstract fun profileDao(): ProfileDao

    abstract fun categoryDao(): CategoryDao

    abstract fun phraseDao(): PhraseDao

    abstract fun takeDao(): TakeDao

    abstract fun takeFeaturesDao(): TakeFeaturesDao

    abstract fun voiceModelDao(): VoiceModelDao

    abstract fun phraseQualityDao(): PhraseQualityDao

    abstract fun historyDao(): HistoryDao

    abstract fun teachInboxDao(): TeachInboxDao

    companion object {
        const val NAME = "puriyum.db"
    }
}
