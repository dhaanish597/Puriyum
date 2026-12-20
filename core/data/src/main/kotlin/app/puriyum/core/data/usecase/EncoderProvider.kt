package app.puriyum.core.data.usecase

import app.puriyum.core.model.AcceleratorInfo
import app.puriyum.core.recognition.NeuralEncoder

/**
 * Supplies the active [NeuralEncoder] and its [AcceleratorInfo] without coupling `:core:data` to `:core:ml` (D-004).
 *
 * The `:app` module provides the Hilt binding backed by `:core:ml`, mirroring the `WipeHook` pattern.
 */
public interface EncoderProvider {
    /** Returns the loaded neural encoder, or `null` when unavailable so the app runs in MFCC-only mode. */
    public suspend fun getEncoder(): NeuralEncoder?

    /** Reports the currently selected execution provider and whether it is accelerated (INV-09). */
    public fun currentAccelerator(): AcceleratorInfo
}
