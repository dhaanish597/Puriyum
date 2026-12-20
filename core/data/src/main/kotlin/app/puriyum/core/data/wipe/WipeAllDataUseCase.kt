package app.puriyum.core.data.wipe

import app.puriyum.core.data.di.IoDispatcher
import app.puriyum.core.data.files.StoreDirectory
import app.puriyum.core.data.keys.KeyManager
import app.puriyum.core.data.settings.SettingsRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject

/**
 * Filesystem locations deleted by [WipeAllDataUseCase] (INV-06, source of truth 18.4).
 *
 * @property databaseFiles Database file and SQLite journal/WAL/SHM siblings.
 * @property dataDirectories Directories removed recursively (`takes`, `family`, `inbox`, `keys`, model caches).
 * @property extraFiles Additional files removed after preferences are cleared (for example a DataStore file).
 */
public data class WipePaths(
    val databaseFiles: List<File>,
    val dataDirectories: List<File>,
    val extraFiles: List<File> = emptyList(),
) {
    public companion object {
        /**
         * Builds the default production paths under [filesDir], [cacheDir], [databaseFile],
         * optional [noBackupFilesDir] (for extracted models and QNN caches), and optional [dataStoreFile].
         */
        public fun forApp(
            filesDir: File,
            cacheDir: File,
            databaseFile: File,
            modelCacheDir: File = File(cacheDir, MODEL_CACHE_FOLDER),
            noBackupFilesDir: File? = null,
            dataStoreFile: File? = null,
        ): WipePaths {
            val base = databaseFile.path
            val dbFiles = listOf(databaseFile, File("$base-wal"), File("$base-shm"), File("$base-journal"))
            val modelDirs =
                buildList {
                    add(modelCacheDir)
                    if (noBackupFilesDir != null) {
                        add(File(noBackupFilesDir, MODEL_CACHE_FOLDER))
                    }
                }
            val dirs =
                (
                    StoreDirectory.entries.map { File(filesDir, it.folderName) } +
                        listOf(File(filesDir, KEYS_FOLDER)) +
                        modelDirs
                ).distinct()
            return WipePaths(
                databaseFiles = dbFiles,
                dataDirectories = dirs,
                extraFiles = listOfNotNull(dataStoreFile),
            )
        }

        private const val KEYS_FOLDER = "keys"
        private const val MODEL_CACHE_FOLDER = "models"
    }
}

/** Result of running [WipeAllDataUseCase]. */
public sealed interface WipeResult {
    /** Every targeted file, directory, preference and key was removed. */
    public data object Completed : WipeResult

    /**
     * At least one file, directory, or wipe step failed.
     *
     * @property failedPaths Absolute paths that remained on disk after deletion attempts.
     * @property failedSteps Names of wipe steps that threw non-cancellation exceptions.
     */
    public data class Incomplete(
        val failedPaths: List<String>,
        val failedSteps: List<String> = emptyList(),
    ) : WipeResult
}

/**
 * Permanently wipes all user data, encrypted files, settings and keys (INV-06, source of truth 18.4).
 *
 * Order: stop audio and speech, cancel background work, close database, delete database files and data
 * directories, clear settings, delete any extra files, delete the master key. Each step is isolated so
 * a non-cancellation failure never prevents later deletions or key removal.
 */
public class WipeAllDataUseCase
    @Inject
    constructor(
        private val wipeHook: WipeHook,
        private val databaseCloser: DatabaseCloser,
        private val paths: WipePaths,
        private val settingsRepository: SettingsRepository,
        private val keyManager: KeyManager,
        @IoDispatcher private val io: CoroutineDispatcher,
    ) {
        /** Executes the full wipe on the IO dispatcher and reports whether all steps and paths succeeded. */
        public suspend operator fun invoke(): WipeResult =
            withContext(io) {
                val failedPaths = mutableListOf<String>()
                val failedSteps = mutableListOf<String>()
                runStep(STEP_STOP_AUDIO, failedSteps) { wipeHook.stopAudioAndSpeech() }
                runStep(STEP_CANCEL_WORK, failedSteps) { wipeHook.cancelBackgroundWork() }
                runStep(STEP_CLOSE_DB, failedSteps) { databaseCloser.close() }
                paths.databaseFiles.forEach { deleteFile(it, failedPaths) }
                paths.dataDirectories.forEach { deleteDirectory(it, failedPaths) }
                runStep(STEP_CLEAR_SETTINGS, failedSteps) { settingsRepository.clear() }
                paths.extraFiles.forEach { deleteFile(it, failedPaths) }
                runStep(STEP_DELETE_KEYS, failedSteps) { keyManager.deleteKeys() }
                if (failedPaths.isEmpty() && failedSteps.isEmpty()) {
                    WipeResult.Completed
                } else {
                    WipeResult.Incomplete(failedPaths, failedSteps)
                }
            }

        @Suppress("TooGenericExceptionCaught")
        private suspend fun runStep(
            name: String,
            failedSteps: MutableList<String>,
            action: suspend () -> Unit,
        ) {
            try {
                action()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                failedSteps += name
            }
        }

        private fun deleteFile(
            file: File,
            failed: MutableList<String>,
        ) {
            val deleted =
                try {
                    !file.exists() || file.delete() || !file.exists()
                } catch (_: SecurityException) {
                    false
                }
            if (!deleted) {
                failed += file.absolutePath
            }
        }

        private fun deleteDirectory(
            directory: File,
            failed: MutableList<String>,
        ) {
            val deleted =
                try {
                    !directory.exists() || directory.deleteRecursively() || !directory.exists()
                } catch (_: SecurityException) {
                    false
                }
            if (!deleted) {
                failed += directory.absolutePath
            }
        }

        private companion object {
            const val STEP_STOP_AUDIO = "stopAudioAndSpeech"
            const val STEP_CANCEL_WORK = "cancelBackgroundWork"
            const val STEP_CLOSE_DB = "closeDatabase"
            const val STEP_CLEAR_SETTINGS = "clearSettings"
            const val STEP_DELETE_KEYS = "deleteKeys"
        }
    }
