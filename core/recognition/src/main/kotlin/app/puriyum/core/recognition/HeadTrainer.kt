package app.puriyum.core.recognition

import app.puriyum.core.model.PhraseId
import kotlinx.coroutines.ensureActive
import kotlin.coroutines.coroutineContext
import kotlin.random.Random

/**
 * Trains the [PersonalHead] on the device with plain float arrays (source of truth 13.2).
 *
 * Training is CPU bound: call it from a background dispatcher. It checks for cancellation once per epoch and throws
 * `CancellationException` when the caller cancels. With the same takes, class order and seed the result is identical,
 * because both augmentation and minibatch order come from seeded generators.
 *
 * @property config Optimiser, loss and augmentation constants.
 */
public class HeadTrainer(
    private val config: RecognitionConfig = RecognitionConfig(),
) {
    /**
     * Trains a head for [phraseIds] from [takes].
     *
     * @param phraseIds Active phrases in class order. Every one needs at least one take.
     * @param takes Stored takes. Each take's phrase must be in [phraseIds] and all pooled vectors must have the same
     * size.
     * @param seed Seed for augmentation and minibatch order, the model version in the app (13.2).
     * @param onProgress Called after every epoch on the training thread.
     * @return Trained head with epochs, loss and timing.
     * @throws IllegalArgumentException when the takes do not fit [phraseIds].
     */
    public suspend fun train(
        phraseIds: List<PhraseId>,
        takes: List<TrainingTake>,
        seed: Long,
        onProgress: (HeadProgress) -> Unit = {},
    ): HeadTrainingResult {
        val started = System.nanoTime()
        val classOf = validate(phraseIds, takes)
        val random = Random(seed)
        val originals = datasetOf(takes, classOf, emptyList())
        val data = datasetOf(takes, classOf, augmented(takes, classOf, random))
        val optimizer = initialise(phraseIds.size, takes, classOf)
        val outcome = runEpochs(optimizer, data, random, onProgress)
        var correct = 0
        for (row in 0 until originals.size) if (optimizer.predict(originals, row) == originals.labels[row]) correct++
        val head = PersonalHead(phraseIds, originals.dim, optimizer.weights, optimizer.bias)
        return HeadTrainingResult(
            head = head,
            epochs = outcome.epochs,
            finalLoss = outcome.loss.toFloat(),
            trainAccuracy = correct.toFloat() / originals.size,
            wallMillis = (System.nanoTime() - started) / NANOS_PER_MILLI,
            stoppedEarly = outcome.stoppedEarly,
        )
    }

    private class EpochOutcome(
        val epochs: Int,
        val loss: Double,
        val stoppedEarly: Boolean,
    )

    private suspend fun runEpochs(
        optimizer: HeadOptimizer,
        data: HeadDataset,
        random: Random,
        onProgress: (HeadProgress) -> Unit,
    ): EpochOutcome {
        val order = IntArray(data.size) { it }
        var best = Double.POSITIVE_INFINITY
        var stale = 0
        var loss = Double.NaN
        for (epoch in 1..config.headMaxEpochs) {
            coroutineContext.ensureActive()
            shuffle(order, random)
            loss = runEpoch(optimizer, data, order)
            onProgress(HeadProgress(epoch, config.headMaxEpochs, loss.toFloat()))
            stale = if (best - loss < config.headEarlyStopDelta) stale + 1 else 0
            if (loss < best) best = loss
            if (stale >= config.headEarlyStopPatience) return EpochOutcome(epoch, loss, stoppedEarly = true)
        }
        return EpochOutcome(config.headMaxEpochs, loss, stoppedEarly = false)
    }

    private fun runEpoch(optimizer: HeadOptimizer, data: HeadDataset, order: IntArray): Double {
        var total = 0.0
        var start = 0
        while (start < order.size) {
            val end = minOf(start + config.headBatchSize, order.size)
            optimizer.zeroGradients()
            for (i in start until end) total += optimizer.accumulate(data, order[i], end - start)
            optimizer.step()
            start = end
        }
        return total / order.size + optimizer.penalty()
    }

    private fun shuffle(order: IntArray, random: Random) {
        for (i in order.size - 1 downTo 1) {
            val j = random.nextInt(i + 1)
            val tmp = order[i]
            order[i] = order[j]
            order[j] = tmp
        }
    }

    private fun validate(phraseIds: List<PhraseId>, takes: List<TrainingTake>): Map<PhraseId, Int> {
        require(phraseIds.isNotEmpty()) { "At least one phrase is needed" }
        require(phraseIds.toSet().size == phraseIds.size) { "Phrase ids must be unique" }
        require(takes.isNotEmpty()) { "At least one take is needed" }
        val classOf = phraseIds.withIndex().associate { it.value to it.index }
        val dim = takes[0].pooled.size
        for (take in takes) {
            require(take.phraseId in classOf) { "A take belongs to a phrase that is not in the class list" }
            require(take.pooled.size == dim) { "All pooled vectors must have the same size" }
            require(take.frames.isNotEmpty()) { "Take frames must not be empty" }
            val frameDim = take.frames[0].size
            require(2 * frameDim == dim) { "Pooled vector size must be twice the embedding frame dimension" }
            require(take.frames.all { it.size == frameDim }) { "All frames in a take must have the same dimension" }
        }
        require(takes.map { it.phraseId }.toSet().size == phraseIds.size) { "Every phrase needs at least one take" }
        return classOf
    }

    private fun initialise(classes: Int, takes: List<TrainingTake>, classOf: Map<PhraseId, Int>): HeadOptimizer {
        val dim = takes[0].pooled.size
        val weights = FloatArray(classes * dim)
        val pooling = EmbeddingPooling(config)
        for ((phrase, c) in classOf) {
            val own = takes.filter { it.phraseId == phrase }
            val mean = FloatArray(dim)
            for (take in own) for (k in 0 until dim) mean[k] += take.pooled[k] / own.size
            pooling.normalise(mean)
            for (k in 0 until dim) weights[c * dim + k] = config.headScale * mean[k]
        }
        return HeadOptimizer(config, classes, dim, weights, FloatArray(classes))
    }

    private fun augmented(
        takes: List<TrainingTake>,
        classOf: Map<PhraseId, Int>,
        random: Random,
    ): List<Pair<Int, FloatArray>> {
        val augmenter = HeadAugmenter(config, random)
        val byPhrase = takes.groupBy { it.phraseId }
        val out = ArrayList<Pair<Int, FloatArray>>(takes.size * config.augmentPerTake)
        for (take in takes) {
            val partners = byPhrase.getValue(take.phraseId).filter { it !== take }
            repeat(config.augmentPerTake) { out += classOf.getValue(take.phraseId) to augmenter.copyOf(take, partners) }
        }
        return out
    }

    private fun datasetOf(
        takes: List<TrainingTake>,
        classOf: Map<PhraseId, Int>,
        extra: List<Pair<Int, FloatArray>>,
    ): HeadDataset {
        val dim = takes[0].pooled.size
        val rows = FloatArray((takes.size + extra.size) * dim)
        val labels = IntArray(rows.size / dim)
        takes.forEachIndexed { i, take ->
            take.pooled.copyInto(rows, i * dim)
            labels[i] = classOf.getValue(take.phraseId)
        }
        extra.forEachIndexed { i, (label, vector) ->
            vector.copyInto(rows, (takes.size + i) * dim)
            labels[takes.size + i] = label
        }
        return HeadDataset(dim, rows, labels)
    }

    private companion object {
        const val NANOS_PER_MILLI = 1_000_000L
    }
}
