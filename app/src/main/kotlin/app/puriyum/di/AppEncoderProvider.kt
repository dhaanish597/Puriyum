package app.puriyum.di

import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtException
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import app.puriyum.core.data.di.IoDispatcher
import app.puriyum.core.data.settings.AcceleratorChoice
import app.puriyum.core.data.settings.SettingsRepository
import app.puriyum.core.data.usecase.EncoderProvider
import app.puriyum.core.ml.AcceleratorCache
import app.puriyum.core.ml.AcceleratorSelection
import app.puriyum.core.ml.AcceleratorSelector
import app.puriyum.core.ml.CachedAccelerator
import app.puriyum.core.ml.DeviceCapabilities
import app.puriyum.core.ml.LatencyRingBuffer
import app.puriyum.core.ml.MlConfig
import app.puriyum.core.ml.ModelAssetLoader
import app.puriyum.core.ml.ModelLoadResult
import app.puriyum.core.ml.ModelManifest
import app.puriyum.core.ml.OrtProbedSession
import app.puriyum.core.ml.OrtProviderProbe
import app.puriyum.core.ml.WhisperEncoder
import app.puriyum.core.model.AcceleratorInfo
import app.puriyum.core.model.ExecutionProvider
import app.puriyum.core.recognition.EmbeddingPooling
import app.puriyum.core.recognition.NeuralEncoder
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Lazy, thread-safe [EncoderProvider] backed by `:core:ml` and ONNX Runtime.
 *
 * Uses a private [DataStoreAcceleratorCache] backed by [SettingsRepository] so it does not collide
 * with the default [app.puriyum.core.ml.InMemoryAcceleratorCache] binding in `MlModule`.
 * Never throws on missing models or native runtime failures; falls back honestly to MFCC-only mode
 * with [ExecutionProvider.NONE] (INV-09, D-011).
 */
@Singleton
internal class AppEncoderProvider
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val modelAssetLoader: ModelAssetLoader,
        private val mlConfig: MlConfig,
        private val embeddingPooling: EmbeddingPooling,
        private val latencyRingBuffer: LatencyRingBuffer,
        private val settingsRepository: SettingsRepository,
        @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    ) : EncoderProvider {
        private val initMutex = Mutex()
        private val acceleratorCache = DataStoreAcceleratorCache(settingsRepository)
        private val selector =
            AcceleratorSelector(
                config = mlConfig,
                cache = acceleratorCache,
                nanoClock = SystemClock::elapsedRealtimeNanos,
            )

        @Volatile
        private var initialized: Boolean = false

        @Volatile
        private var activeEncoder: WhisperEncoder? = null

        @Volatile
        private var activeAccelerator: AcceleratorInfo = AcceleratorInfo.of(ExecutionProvider.NONE)

        override suspend fun getEncoder(): NeuralEncoder? {
            if (initialized) return activeEncoder
            return initMutex.withLock {
                if (initialized) {
                    activeEncoder
                } else {
                    val encoder = withContext(ioDispatcher) { loadEncoderSafely() }
                    activeEncoder = encoder
                    activeAccelerator = encoder?.info?.accelerator ?: AcceleratorInfo.of(ExecutionProvider.NONE)
                    initialized = true
                    encoder
                }
            }
        }

        override fun currentAccelerator(): AcceleratorInfo = activeAccelerator

        /** Releases any active ONNX session and resets cached state (called during wipe, INV-06). */
        suspend fun reset() {
            initMutex.withLock {
                val previous = activeEncoder
                activeEncoder = null
                activeAccelerator = AcceleratorInfo.of(ExecutionProvider.NONE)
                initialized = false
                previous?.close()
            }
        }

        private suspend fun loadEncoderSafely(): WhisperEncoder? =
            try {
                loadAndSelectEncoder()
            } catch (_: OrtException) {
                null
            } catch (_: UnsatisfiedLinkError) {
                null
            } catch (_: IOException) {
                null
            } catch (_: IllegalStateException) {
                null
            }

        private suspend fun loadAndSelectEncoder(): WhisperEncoder? {
            val manifest = modelAssetLoader.loadManifest() ?: return null
            val loadedModels = loadAvailableModels(manifest)
            if (loadedModels.isEmpty()) return null
            val appVersion = readAppVersion()
            val capabilities = buildCapabilities(loadedModels, appVersion)
            val probe = buildProbe(loadedModels, appVersion)
            return when (val selection = selector.select(capabilities, probe)) {
                is AcceleratorSelection.Selected -> wrapSelectedSession(selection, probeEnvironment())
                is AcceleratorSelection.Unavailable -> null
            }
        }

        private fun loadAvailableModels(manifest: ModelManifest): Map<String, ModelLoadResult.Loaded> {
            val loaded = mutableMapOf<String, ModelLoadResult.Loaded>()
            for (role in listOf(mlConfig.fp32Role, mlConfig.int8Role)) {
                if (!modelAssetLoader.isAssetPresent(role, manifest)) continue
                val result = modelAssetLoader.loadModel(role, manifest)
                if (result is ModelLoadResult.Loaded) {
                    loaded[role] = result
                }
            }
            return loaded
        }

        private suspend fun buildCapabilities(
            loadedModels: Map<String, ModelLoadResult.Loaded>,
            appVersion: String,
        ): DeviceCapabilities {
            val nnapiAllowed = settingsRepository.settings.first().nnapiAllowed
            val soc = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) Build.SOC_MANUFACTURER else ""
            return DeviceCapabilities(
                apiLevel = Build.VERSION.SDK_INT,
                socManufacturer = soc,
                nnapiAllowed = nnapiAllowed,
                hasFp32Model = mlConfig.fp32Role in loadedModels,
                hasInt8Model = mlConfig.int8Role in loadedModels,
                appVersion = appVersion,
                deviceFingerprint = Build.FINGERPRINT,
            )
        }

        private fun buildProbe(
            loadedModels: Map<String, ModelLoadResult.Loaded>,
            appVersion: String,
        ): OrtProviderProbe {
            val files: Map<String, File> = loadedModels.mapValues { it.value.file }
            val digests: Map<String, String> = loadedModels.mapValues { it.value.entry.sha256 }
            return OrtProviderProbe(
                environment = probeEnvironment(),
                modelFiles = files,
                cacheDir = modelAssetLoader.modelsDirectory(),
                config = mlConfig,
                cacheKey = appVersion,
                modelDigests = digests,
            )
        }

        private fun wrapSelectedSession(
            selection: AcceleratorSelection.Selected,
            environment: OrtEnvironment,
        ): WhisperEncoder? {
            val ortSession = selection.session as? OrtProbedSession
            if (ortSession == null) {
                selection.session.close()
                return null
            }
            val info = WhisperEncoder.buildEncoderInfo(selection.modelRole, selection.info.provider, mlConfig)
            return WhisperEncoder(
                session = ortSession.session,
                environment = environment,
                info = info,
                latencyBuffer = latencyRingBuffer,
                pooling = embeddingPooling,
                config = mlConfig,
                dispatcher = ioDispatcher,
                nanoClock = SystemClock::elapsedRealtimeNanos,
            )
        }

        private fun probeEnvironment(): OrtEnvironment = OrtEnvironment.getEnvironment()

        private fun readAppVersion(): String =
            try {
                val info =
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        context.packageManager.getPackageInfo(
                            context.packageName,
                            PackageManager.PackageInfoFlags.of(0L),
                        )
                    } else {
                        @Suppress("DEPRECATION")
                        context.packageManager.getPackageInfo(context.packageName, 0)
                    }
                info.versionName ?: UNKNOWN_VERSION
            } catch (_: PackageManager.NameNotFoundException) {
                UNKNOWN_VERSION
            }

        private companion object {
            const val UNKNOWN_VERSION = "unknown"
        }
    }

private class DataStoreAcceleratorCache(
    private val settingsRepository: SettingsRepository,
) : AcceleratorCache {
    override suspend fun read(): CachedAccelerator? {
        val stored = settingsRepository.settings.first().acceleratorChoice ?: return null
        return CachedAccelerator(
            provider = stored.provider,
            appVersion = stored.appVersion,
            deviceFingerprint = stored.device,
        )
    }

    override suspend fun write(choice: CachedAccelerator) {
        settingsRepository.setAcceleratorChoice(
            AcceleratorChoice(
                provider = choice.provider,
                appVersion = choice.appVersion,
                device = choice.deviceFingerprint,
            ),
        )
    }

    override suspend fun clear() {
        settingsRepository.setAcceleratorChoice(null)
    }
}
