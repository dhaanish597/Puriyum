package app.puriyum.core.recognition

import app.puriyum.core.model.PhraseId
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.sqrt
import kotlin.random.Random

/** Synthetic Gaussian clusters standing in for embeddings of phrases. */
object SyntheticEmbeddings {
    fun ids(count: Int): List<PhraseId> = List(count) { PhraseId("p$it") }

    private fun gaussian(random: Random): Double =
        sqrt(-2.0 * ln(1.0 - random.nextDouble())) * cos(2.0 * Math.PI * random.nextDouble())

    fun takes(
        classes: Int,
        takesPerClass: Int,
        frameDim: Int,
        seed: Int,
        frameNoise: Float = 0.5f,
        frameCount: Int = 12,
    ): List<TrainingTake> {
        val random = Random(seed)
        val pooling = EmbeddingPooling()
        val centres = List(classes) { FloatArray(frameDim) { gaussian(random).toFloat() } }
        return buildList {
            for (c in 0 until classes) {
                repeat(takesPerClass) {
                    val frames =
                        Array(frameCount) {
                            FloatArray(frameDim) { k -> centres[c][k] + frameNoise * gaussian(random).toFloat() }
                                .also(pooling::normalise)
                        }
                    add(TrainingTake(PhraseId("p$c"), frames, pooling.pool(frames)))
                }
            }
        }
    }
}
