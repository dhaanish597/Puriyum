package app.puriyum.core.model

/** Where the neural encoder runs. */
public enum class ExecutionProvider {
    /** Qualcomm HTP through QNN. */
    QNN_HTP,

    /** Android NNAPI. */
    NNAPI,

    /** XNNPACK on the CPU. */
    XNNPACK,

    /** Plain CPU. */
    CPU,

    /** The neural encoder is unavailable and recognition uses MFCC only. */
    NONE,
}

/**
 * Describes the accelerator in use. UI copy may say "on the AI chip" only when [isAccelerated] is true (INV-09),
 * which holds only for [ExecutionProvider.QNN_HTP] and [ExecutionProvider.NNAPI]. The flag is derived from
 * [provider], so the two can never disagree.
 *
 * @property provider The execution provider.
 */
public data class AcceleratorInfo(
    val provider: ExecutionProvider,
) {
    /**
     * Stable technical id of the provider, for logs and diagnostics. Never shown to users: the UI maps [provider]
     * to string resources (INV-10).
     */
    val providerId: String get() = provider.name

    /** True only for an NPU or GPU backed provider ([ExecutionProvider.QNN_HTP], [ExecutionProvider.NNAPI]). */
    val isAccelerated: Boolean
        get() = provider == ExecutionProvider.QNN_HTP || provider == ExecutionProvider.NNAPI

    public companion object {
        /** Builds the info for [provider]. */
        public fun of(provider: ExecutionProvider): AcceleratorInfo = AcceleratorInfo(provider)
    }
}
