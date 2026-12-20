package app.puriyum.core.data.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.room.Room
import app.puriyum.core.data.db.CategoryDao
import app.puriyum.core.data.db.HistoryDao
import app.puriyum.core.data.db.PhraseDao
import app.puriyum.core.data.db.PhraseQualityDao
import app.puriyum.core.data.db.ProfileDao
import app.puriyum.core.data.db.PuriyumDatabase
import app.puriyum.core.data.db.TakeDao
import app.puriyum.core.data.db.TakeFeaturesDao
import app.puriyum.core.data.db.TeachInboxDao
import app.puriyum.core.data.db.VoiceModelDao
import app.puriyum.core.data.export.ExportCodec
import app.puriyum.core.data.files.EncryptedFileStore
import app.puriyum.core.data.keys.AndroidKeystoreKeyManager
import app.puriyum.core.data.keys.DatabaseKey
import app.puriyum.core.data.keys.KeyManager
import app.puriyum.core.data.pin.PinHasher
import app.puriyum.core.data.repo.HistoryRepository
import app.puriyum.core.data.repo.PhraseQualityRepository
import app.puriyum.core.data.repo.PhraseRepository
import app.puriyum.core.data.repo.ProfileRepository
import app.puriyum.core.data.repo.RoomHistoryRepository
import app.puriyum.core.data.repo.RoomPhraseQualityRepository
import app.puriyum.core.data.repo.RoomPhraseRepository
import app.puriyum.core.data.repo.RoomProfileRepository
import app.puriyum.core.data.repo.RoomTakeRepository
import app.puriyum.core.data.repo.RoomTeachInboxRepository
import app.puriyum.core.data.repo.RoomVoiceModelRepository
import app.puriyum.core.data.repo.TakeRepository
import app.puriyum.core.data.repo.TeachInboxRepository
import app.puriyum.core.data.repo.TimeSource
import app.puriyum.core.data.repo.VoiceModelRepository
import app.puriyum.core.data.seed.SeedPackLoader
import app.puriyum.core.data.settings.DataStoreSettingsRepository
import app.puriyum.core.data.settings.SettingsRepository
import app.puriyum.core.data.storage.StorageCheck
import app.puriyum.core.data.wipe.DatabaseCloser
import app.puriyum.core.data.wipe.WipePaths
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory
import java.io.File
import javax.inject.Singleton

/** Hilt bindings for storage, encryption, repositories, settings, and wipe helpers. */
@Module
@InstallIn(SingletonComponent::class)
internal abstract class DataModule {
    @Binds
    @Singleton
    abstract fun bindKeyManager(impl: AndroidKeystoreKeyManager): KeyManager

    @Binds
    @Singleton
    abstract fun bindSettingsRepository(impl: DataStoreSettingsRepository): SettingsRepository

    @Binds
    @Singleton
    abstract fun bindProfileRepository(impl: RoomProfileRepository): ProfileRepository

    @Binds
    @Singleton
    abstract fun bindPhraseRepository(impl: RoomPhraseRepository): PhraseRepository

    @Binds
    @Singleton
    abstract fun bindTakeRepository(impl: RoomTakeRepository): TakeRepository

    @Binds
    @Singleton
    abstract fun bindVoiceModelRepository(impl: RoomVoiceModelRepository): VoiceModelRepository

    @Binds
    @Singleton
    abstract fun bindPhraseQualityRepository(impl: RoomPhraseQualityRepository): PhraseQualityRepository

    @Binds
    @Singleton
    abstract fun bindHistoryRepository(impl: RoomHistoryRepository): HistoryRepository

    @Binds
    @Singleton
    abstract fun bindTeachInboxRepository(impl: RoomTeachInboxRepository): TeachInboxRepository

    companion object {
        private const val KEYS_DIR = "keys"
        private const val DB_KEY_FILE = "db.key.enc"
        private const val SETTINGS_FILE = "puriyum_settings"
        private const val SQLCIPHER_LIB = "sqlcipher"

        @Provides
        @IoDispatcher
        fun provideIoDispatcher(): CoroutineDispatcher = Dispatchers.IO

        @Provides
        @Singleton
        fun provideTimeSource(): TimeSource = TimeSource.System

        @Provides
        @Singleton
        fun provideDatabaseKey(
            @ApplicationContext context: Context,
            keyManager: KeyManager,
        ): DatabaseKey = DatabaseKey(keyManager, File(File(context.filesDir, KEYS_DIR), DB_KEY_FILE))

        /**
         * Opens the SQLCipher-encrypted Room database.
         *
         * `sqlcipher-android` 4.22.0 retains the `byte[]` reference inside `SupportOpenHelperFactory` and
         * `SQLiteOpenHelper.mPassword` without copying it, so the array must not be zeroed immediately after
         * constructing the factory or SQLCipher would open the database with zeros.
         */
        @Provides
        @Singleton
        fun provideDatabase(
            @ApplicationContext context: Context,
            databaseKey: DatabaseKey,
        ): PuriyumDatabase {
            System.loadLibrary(SQLCIPHER_LIB)
            val factory = SupportOpenHelperFactory(databaseKey.load())
            return Room
                .databaseBuilder(context, PuriyumDatabase::class.java, PuriyumDatabase.NAME)
                .openHelperFactory(factory)
                .build()
        }

        @Provides
        @Singleton
        fun provideDatabaseCloser(db: PuriyumDatabase): DatabaseCloser = DatabaseCloser { db.close() }

        @Provides
        @Singleton
        fun provideWipePaths(
            @ApplicationContext context: Context,
        ): WipePaths =
            WipePaths.forApp(
                filesDir = context.filesDir,
                cacheDir = context.cacheDir,
                databaseFile = context.getDatabasePath(PuriyumDatabase.NAME),
                noBackupFilesDir = context.noBackupFilesDir,
                dataStoreFile = context.preferencesDataStoreFile(SETTINGS_FILE),
            )

        @Provides
        @Singleton
        fun provideEncryptedFileStore(
            @ApplicationContext context: Context,
            keyManager: KeyManager,
        ): EncryptedFileStore = EncryptedFileStore(context.filesDir, keyManager)

        @Provides
        @Singleton
        fun provideDataStore(
            @ApplicationContext context: Context,
        ): DataStore<Preferences> =
            PreferenceDataStoreFactory.create { context.preferencesDataStoreFile(SETTINGS_FILE) }

        @Provides
        @Singleton
        fun provideSeedPackLoader(): SeedPackLoader = SeedPackLoader

        @Provides
        @Singleton
        fun provideStorageCheck(
            @ApplicationContext context: Context,
        ): StorageCheck = StorageCheck(context.filesDir)

        @Provides
        @Singleton
        fun providePinHasher(timeSource: TimeSource): PinHasher = PinHasher(clock = { timeSource.nowMillis() })

        @Provides
        @Singleton
        fun provideExportCodec(): ExportCodec = ExportCodec()
    }
}

/** Hilt bindings for Room DAOs, split from [DataModule] to keep each module focused and concise. */
@Module
@InstallIn(SingletonComponent::class)
internal object DataDaoModule {
    @Provides
    fun provideProfileDao(db: PuriyumDatabase): ProfileDao = db.profileDao()

    @Provides
    fun provideCategoryDao(db: PuriyumDatabase): CategoryDao = db.categoryDao()

    @Provides
    fun providePhraseDao(db: PuriyumDatabase): PhraseDao = db.phraseDao()

    @Provides
    fun provideTakeDao(db: PuriyumDatabase): TakeDao = db.takeDao()

    @Provides
    fun provideTakeFeaturesDao(db: PuriyumDatabase): TakeFeaturesDao = db.takeFeaturesDao()

    @Provides
    fun provideVoiceModelDao(db: PuriyumDatabase): VoiceModelDao = db.voiceModelDao()

    @Provides
    fun providePhraseQualityDao(db: PuriyumDatabase): PhraseQualityDao = db.phraseQualityDao()

    @Provides
    fun provideHistoryDao(db: PuriyumDatabase): HistoryDao = db.historyDao()

    @Provides
    fun provideTeachInboxDao(db: PuriyumDatabase): TeachInboxDao = db.teachInboxDao()
}
