package app.puriyum.core.recognition

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Makes augmented pooled vectors from stored takes (source of truth 13.2).
 *
 * One copy is made in three steps: (a) re-pool a random 70 to 90 percent subset of the take's frames,
 * (b) mix it with the pooled vector of another take of the same phrase using `lambda ~ U(0.6, 1.0)`, which is skipped
 * when the phrase has one take, and (c) add Gaussian noise (sigma 0.03) and re-normalise. All randomness comes from
 * [random], so a fixed seed reproduces the same copies.
 *
 * @property config Constants for subset size, noise and mixup.
 * @property random Seeded source of randomness. Not thread safe.
 */
internal class HeadAugmenter(
    private val config: RecognitionConfig,
    private val random: Random,
) {
    private val pooling = EmbeddingPooling(config)

    /** Makes one augmented vector of [take]; [partners] are the other takes of the same phrase. */
    fun copyOf(take: TrainingTake, partners: List<TrainingTake>): FloatArray {
        val subset = pooling.pool(take.frames, randomSubset(take.frames.size))
        val mixed = mix(subset, partners)
        for (k in mixed.indices) mixed[k] += (gaussian() * config.augmentNoiseSigma).toFloat()
        pooling.normalise(mixed)
        return mixed
    }

    private fun mix(own: FloatArray, partners: List<TrainingTake>): FloatArray {
        if (partners.isEmpty()) return own
        val partner = partners[random.nextInt(partners.size)].pooled
        val lambda = config.augmentMixupMin + random.nextFloat() * (config.augmentMixupMax - config.augmentMixupMin)
        return FloatArray(own.size) { lambda * own[it] + (1f - lambda) * partner[it] }
    }

    private fun randomSubset(total: Int): IntArray {
        val fraction =
            config.augmentSubsetMin + random.nextFloat() * (config.augmentSubsetMax - config.augmentSubsetMin)
        val keep = max(1, (fraction * total).roundToInt()).coerceAtMost(total)
        val order = IntArray(total) { it }
        for (i in 0 until keep) {
            val j = i + random.nextInt(total - i)
            val tmp = order[i]
            order[i] = order[j]
            order[j] = tmp
        }
        return order.copyOf(keep)
    }

    private fun gaussian(): Double {
        val u1 = 1.0 - random.nextDouble()
        val u2 = random.nextDouble()
        return sqrt(BOX_MULLER_RADIUS_FACTOR * ln(u1)) * cos(FULL_TURN_RADIANS * u2)
    }

    private companion object {
        const val BOX_MULLER_RADIUS_FACTOR = -2.0
        const val FULL_TURN_RADIANS = 2.0 * PI
    }
}
