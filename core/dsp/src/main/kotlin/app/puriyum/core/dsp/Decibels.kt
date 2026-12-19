package app.puriyum.core.dsp

import kotlin.math.log10
import kotlin.math.pow

/** Decibel conversions shared by the trimmer, the normaliser and the augmentations. */
internal object Decibels {
    private const val BASE = 10.0
    private const val POWER_DB_PER_DECADE = 10.0
    private const val AMPLITUDE_DB_PER_DECADE = 20.0

    /** Level in dB of a mean square (power) value, with [floor] added so zero stays finite. */
    fun powerToDb(
        meanSquare: Double,
        floor: Double,
    ): Float = (POWER_DB_PER_DECADE * log10(meanSquare + floor)).toFloat()

    /** Mean square (power) that corresponds to [db], with [floor] removed again. */
    fun dbToPower(db: Float, floor: Double): Double = BASE.pow(db / POWER_DB_PER_DECADE) - floor

    /** Linear amplitude factor for a gain of [db]. */
    fun dbToAmplitude(db: Float): Float = BASE.pow(db / AMPLITUDE_DB_PER_DECADE).toFloat()

    /** Linear power ratio for [db]. */
    fun dbToPowerRatio(db: Float): Double = BASE.pow(db / POWER_DB_PER_DECADE)
}
