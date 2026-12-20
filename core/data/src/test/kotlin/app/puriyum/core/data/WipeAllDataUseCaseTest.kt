package app.puriyum.core.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import app.puriyum.core.data.keys.KeyManager
import app.puriyum.core.data.settings.DataStoreSettingsRepository
import app.puriyum.core.data.settings.OnboardingStep
import app.puriyum.core.data.settings.Settings
import app.puriyum.core.data.settings.SettingsRepository
import app.puriyum.core.data.testing.InMemoryKeyManager
import app.puriyum.core.data.wipe.DatabaseCloser
import app.puriyum.core.data.wipe.WipeAllDataUseCase
import app.puriyum.core.data.wipe.WipeHook
import app.puriyum.core.data.wipe.WipePaths
import app.puriyum.core.data.wipe.WipeResult
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import javax.crypto.SecretKey

class WipeAllDataUseCaseTest {
    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun wipeInvokesHooksClosesDbRemovesAllFilesNoBackupModelsDataStoreAndKeys() =
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val dataStoreScope = TestScope(dispatcher)
            val filesDir = temp.newFolder("files")
            val cacheDir = temp.newFolder("cache")
            val noBackupDir = temp.newFolder("no_backup")
            val dbFile = File(temp.newFolder("databases"), "puriyum.db")
            val storeFile = File(filesDir, "datastore/puriyum_settings.preferences_pb")
            val paths =
                WipePaths.forApp(
                    filesDir = filesDir,
                    cacheDir = cacheDir,
                    databaseFile = dbFile,
                    noBackupFilesDir = noBackupDir,
                    dataStoreFile = storeFile,
                )
            val noBackupModels = File(noBackupDir, "models")
            assertThat(paths.dataDirectories).contains(noBackupModels)
            assertThat(paths.extraFiles).containsExactly(storeFile)
            populatePaths(paths)

            val dataStore = PreferenceDataStoreFactory.create(scope = dataStoreScope) { storeFile }
            val settings = DataStoreSettingsRepository(dataStore)
            settings.setOnboardingStep(OnboardingStep.DONE)
            val events = mutableListOf<String>()
            val keyManager = InMemoryKeyManager().also { it.masterKey() }
            val closer = DatabaseCloser { events += "closeDb" }
            val useCase = WipeAllDataUseCase(recordingHook(events), closer, paths, settings, keyManager, dispatcher)
            val result = useCase()

            assertThat(result).isEqualTo(WipeResult.Completed)
            assertThat(events).containsExactly("stopAudio", "cancelWork", "closeDb").inOrder()
            assertAllRemoved(paths, storeFile, noBackupModels)
            assertThat(keyManager.hasKey).isFalse()
            assertThat(keyManager.deleteCount).isEqualTo(1)
            assertThat(settings.settings.first()).isEqualTo(Settings())
        }

    @Test
    fun wipeSucceedsWhenFilesAndDirsAreAlreadyMissing() =
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val filesDir = temp.newFolder("files-empty")
            val cacheDir = temp.newFolder("cache-empty")
            val dbFile = File(temp.newFolder("db-empty"), "puriyum.db")
            val storeFile = File(filesDir, "prefs.preferences_pb")
            val dataStore = PreferenceDataStoreFactory.create(scope = TestScope(dispatcher)) { storeFile }
            val settings = DataStoreSettingsRepository(dataStore)
            val keyManager = InMemoryKeyManager()

            val useCase =
                WipeAllDataUseCase(
                    wipeHook = object : WipeHook {},
                    databaseCloser = DatabaseCloser {},
                    paths = WipePaths.forApp(filesDir, cacheDir, dbFile),
                    settingsRepository = settings,
                    keyManager = keyManager,
                    io = dispatcher,
                )

            assertThat(useCase()).isEqualTo(WipeResult.Completed)
            assertThat(keyManager.deleteCount).isEqualTo(1)
        }

    @Test
    fun wipeDeletesFilesAndKeysEvenWhenHooksCloserAndSettingsThrow() =
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val (paths, storeFile, noBackupDir) = faultFixture()
            val events = mutableListOf<String>()
            val settings = failingSettings(events, storeFile)
            val keyManager = trackingKeyManager(events, paths, storeFile)
            val useCase =
                WipeAllDataUseCase(
                    failingHook(events),
                    failingCloser(events),
                    paths,
                    settings,
                    keyManager,
                    dispatcher,
                )
            val result = useCase()
            val incomplete = result as WipeResult.Incomplete
            assertThat(incomplete.failedPaths).isEmpty()
            assertThat(incomplete.failedSteps).containsExactly(
                "stopAudioAndSpeech",
                "cancelBackgroundWork",
                "closeDatabase",
                "clearSettings",
            )
            assertThat(events)
                .containsExactly("stopAudio", "cancelWork", "closeDb", "clearSettings", "deleteKeys")
                .inOrder()
            assertAllRemoved(paths, storeFile, File(noBackupDir, "models"))
        }

    @Test
    fun wipeRethrowsCancellationException() =
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val filesDir = temp.newFolder("files-cancel")
            val cacheDir = temp.newFolder("cache-cancel")
            val dbFile = File(temp.newFolder("db-cancel"), "puriyum.db")
            val storeFile = File(filesDir, "prefs.preferences_pb")
            val dataStore =
                PreferenceDataStoreFactory.create(scope = TestScope(dispatcher)) { storeFile }
            val settings = DataStoreSettingsRepository(dataStore)
            val hook =
                object : WipeHook {
                    override suspend fun stopAudioAndSpeech(): Unit = throw CancellationException("cancelled")
                }
            val keyManager = InMemoryKeyManager().also { it.masterKey() }
            val paths = WipePaths.forApp(filesDir, cacheDir, dbFile)
            val useCase =
                WipeAllDataUseCase(hook, DatabaseCloser {}, paths, settings, keyManager, dispatcher)

            val thrown =
                try {
                    useCase()
                    null
                } catch (e: CancellationException) {
                    e
                }
            assertThat(thrown).isNotNull()
            assertThat(keyManager.deleteCount).isEqualTo(0)
        }

    private fun faultFixture(): Triple<WipePaths, File, File> {
        val noBackupDir = temp.newFolder("no_backup-fault")
        val filesDir = temp.newFolder("files-fault")
        val storeFile = File(filesDir, "datastore/puriyum_settings.preferences_pb")
        val paths =
            WipePaths.forApp(
                filesDir = filesDir,
                cacheDir = temp.newFolder("cache-fault"),
                databaseFile = File(temp.newFolder("db-fault"), "puriyum.db"),
                noBackupFilesDir = noBackupDir,
                dataStoreFile = storeFile,
            )
        populatePaths(paths)
        storeFile.parentFile?.mkdirs()
        storeFile.writeText("prefs")
        return Triple(paths, storeFile, noBackupDir)
    }

    private fun populatePaths(paths: WipePaths) {
        paths.databaseFiles.forEach { file ->
            file.parentFile?.mkdirs()
            file.writeText("db")
        }
        paths.dataDirectories.forEach { dir ->
            dir.mkdirs()
            File(dir, "sample.bin").writeBytes(byteArrayOf(1, 2, 3))
        }
    }

    private fun assertAllRemoved(
        paths: WipePaths,
        storeFile: File,
        noBackupModels: File,
    ) {
        paths.databaseFiles.forEach { assertThat(it.exists()).isFalse() }
        paths.dataDirectories.forEach { assertThat(it.exists()).isFalse() }
        assertThat(noBackupModels.exists()).isFalse()
        assertThat(storeFile.exists()).isFalse()
    }

    private fun recordingHook(events: MutableList<String>): WipeHook =
        object : WipeHook {
            override suspend fun stopAudioAndSpeech() {
                events += "stopAudio"
            }

            override suspend fun cancelBackgroundWork() {
                events += "cancelWork"
            }
        }

    private fun failingCloser(events: MutableList<String>): DatabaseCloser =
        DatabaseCloser {
            events += "closeDb"
            error("close failed")
        }

    private fun failingHook(events: MutableList<String>): WipeHook =
        object : WipeHook {
            override suspend fun stopAudioAndSpeech() {
                events += "stopAudio"
                error("audio stop failed")
            }

            override suspend fun cancelBackgroundWork() {
                events += "cancelWork"
                error("work cancel failed")
            }
        }

    private fun failingSettings(
        events: MutableList<String>,
        storeFile: File,
    ): SettingsRepository =
        object : SettingsRepository {
            override val settings: Flow<Settings> = flowOf(Settings())

            override suspend fun setOnboardingStep(step: OnboardingStep) = Unit

            override suspend fun setUiLanguage(language: app.puriyum.core.model.UiLanguage) = Unit

            override suspend fun setVoiceOutput(output: app.puriyum.core.model.VoiceOutput) = Unit

            override suspend fun setSpeechRate(rate: Float) = Unit

            override suspend fun setDwellEnabled(enabled: Boolean) = Unit

            override suspend fun setDwellMs(millis: Int) = Unit

            override suspend fun setHistoryAutoDelete(enabled: Boolean) = Unit

            override suspend fun setNnapiAllowed(allowed: Boolean) = Unit

            override suspend fun setAcceleratorChoice(choice: app.puriyum.core.data.settings.AcceleratorChoice?) = Unit

            override suspend fun setCaregiverPin(
                hash: String,
                salt: String,
            ) = Unit

            override suspend fun setPinState(
                failCount: Int,
                lockedUntil: Long,
            ) = Unit

            override suspend fun clear() {
                events += "clearSettings"
                assertThat(storeFile.exists()).isTrue()
                error("clear failed")
            }
        }

    private fun trackingKeyManager(
        events: MutableList<String>,
        paths: WipePaths,
        storeFile: File,
    ): KeyManager {
        val delegate = InMemoryKeyManager().also { it.masterKey() }
        return object : KeyManager {
            override fun masterKey(): SecretKey = delegate.masterKey()

            override fun deleteKeys() {
                events += "deleteKeys"
                paths.databaseFiles.forEach { assertThat(it.exists()).isFalse() }
                paths.dataDirectories.forEach { assertThat(it.exists()).isFalse() }
                assertThat(storeFile.exists()).isFalse()
                delegate.deleteKeys()
            }
        }
    }
}
