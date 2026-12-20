package app.puriyum.core.data.storage

import java.io.File

/**
 * Low-storage check (source of truth 5.3): recording is refused when free space falls below [MIN_FREE_BYTES].
 *
 * @param freeBytes Returns the free bytes on the volume that holds the app data.
 */
public class StorageCheck(
    private val freeBytes: () -> Long,
) {
    /** Builds a check for the volume of [directory]. */
    public constructor(directory: File) : this({ directory.usableSpace })

    /** True when less than 50 MB is free. */
    public fun isLow(): Boolean = freeBytes() < MIN_FREE_BYTES

    public companion object {
        /** Minimum free space to record: 50 MB. */
        public const val MIN_FREE_BYTES: Long = 50L * 1024 * 1024
    }
}
