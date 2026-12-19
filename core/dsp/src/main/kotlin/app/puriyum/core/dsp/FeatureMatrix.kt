package app.puriyum.core.dsp

/**
 * A dense row-major matrix of per-frame features, such as the 39-dimensional MFCC sequence of one take.
 *
 * Row `t` occupies `data[t * dim until (t + 1) * dim]`. The class does not copy [data], so callers must not
 * change the array after constructing the matrix.
 *
 * @property frames Number of rows (time steps), zero or more.
 * @property dim Number of columns per frame, at least 1.
 * @property data Row-major values, exactly `frames * dim` long.
 */
public class FeatureMatrix(
    public val frames: Int,
    public val dim: Int,
    public val data: FloatArray,
) {
    init {
        require(frames >= 0 && dim >= 1) { "Invalid shape [$frames, $dim]" }
        require(data.size == frames * dim) { "Expected ${frames * dim} values, got ${data.size}" }
    }

    /** Value at [frame] and column [column]. */
    public operator fun get(frame: Int, column: Int): Float = data[frame * dim + column]

    /** Index into [data] where [frame] starts. */
    public fun offset(frame: Int): Int = frame * dim
}
