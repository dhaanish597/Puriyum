package app.puriyum.feature.care

import app.puriyum.core.data.export.ImportError
import app.puriyum.core.data.pin.PinAttempt
import app.puriyum.core.data.usecase.TrainingEvent
import app.puriyum.core.data.wipe.WipeResult
import kotlinx.coroutines.flow.Flow

/** Thin seam over `TrainVoiceModelUseCase` so Care ViewModels stay unit-testable. */
public fun interface VoiceModelTrainer {
    /** Starts training and emits progress updates followed by a completion event. */
    public fun train(): Flow<TrainingEvent>
}

/** Thin seam over `WipeAllDataUseCase` so PrivacyViewModel stays unit-testable (INV-06). */
public fun interface DataWiper {
    /** Permanently deletes all recordings, features, models, history, settings and keys. */
    public suspend fun wipe(): WipeResult
}

/** Thin seam over `CaregiverPin` so CaregiverPinViewModel stays unit-testable. */
public interface CaregiverPinVerifier {
    /** Stores a new 4-digit PIN. Returns false if malformed. */
    public suspend fun setPin(pin: String): Boolean

    /** Verifies [pin] and persists failure count / lockout state. */
    public suspend fun attempt(pin: String): PinAttempt
}

/** Result of exporting the voice model bundle to the local cache directory. */
public sealed interface BundleExportOutcome {
    /** Encrypted `.puriyum` bundle created successfully. */
    public data class Exported(
        val filePath: String,
        val fileName: String,
        val pairingCode: String,
    ) : BundleExportOutcome

    /** No phrases exist to export. */
    public data object Empty : BundleExportOutcome

    /** Encryption or file write failed. */
    public data object Failed : BundleExportOutcome
}

/** Thin seam for exporting the user's voice model bundle (P1, section 19.1). */
public fun interface ModelBundleExporter {
    /** Builds and encrypts a `.puriyum` bundle into `cacheDir/exports/`. */
    public suspend fun export(): BundleExportOutcome
}

/** Result of decrypting and importing a `.puriyum` bundle. */
public sealed interface BundleImportOutcome {
    /** Bundle imported; [needsRetrain] is true when the encoder id differs from this phone. */
    public data class Imported(
        val needsRetrain: Boolean,
        val phraseCount: Int,
    ) : BundleImportOutcome

    /** Bundle validation or decryption failed. */
    public data class Failed(
        val error: ImportError,
    ) : BundleImportOutcome

    /** Reading the selected file bytes failed. */
    public data object ReadFailed : BundleImportOutcome
}

/** Thin seam for decrypting and persisting an imported `.puriyum` bundle (P1, section 19.1). */
public fun interface ModelBundleImporter {
    /** Decrypts [encryptedBytes] using [pairingCode] and persists phrases, takes, family voices and model. */
    public suspend fun import(
        encryptedBytes: ByteArray,
        pairingCode: String,
    ): BundleImportOutcome
}

/** Reads the app's actual runtime requested permissions from `PackageManager` (screen 14). */
public fun interface PermissionInspector {
    /** Returns the list of permission names declared in the installed package manifest. */
    public fun requestedPermissions(): List<String>
}

/** Read-only device hardware summary for the `OnDeviceAi` panel and API-gated settings. */
public data class DeviceInfo(
    val sdkInt: Int,
    val manufacturer: String,
    val model: String,
    val socInfo: String,
) {
    /** True when the NNAPI opt-in toggle may be displayed (Android 15+, API 35). */
    val supportsNnapiOptIn: Boolean get() = sdkInt >= CareConstants.NNAPI_OPT_IN_API
}

/** Supplies immutable [DeviceInfo] without direct static `Build.*` reads inside ViewModels. */
public fun interface DeviceInfoProvider {
    /** Returns the current device info snapshot. */
    public fun get(): DeviceInfo
}
