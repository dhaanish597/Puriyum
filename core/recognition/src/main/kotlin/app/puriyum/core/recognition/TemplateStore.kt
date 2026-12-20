package app.puriyum.core.recognition

import app.puriyum.core.dsp.Dtw
import app.puriyum.core.dsp.FeatureMatrix
import app.puriyum.core.dsp.LocalCost
import app.puriyum.core.model.PhraseId

/**
 * Stored acoustic features of one enrolled take used as a DTW template (section 13.1).
 *
 * @property phraseId Phrase this take belongs to.
 * @property mfcc 39-dimensional CMVN-normalised MFCC sequence.
 * @property embedding L2-normalised neural embedding frames, or null when trained without a neural encoder.
 */
public class TakeTemplate(
    public val phraseId: PhraseId,
    public val mfcc: FeatureMatrix,
    public val embedding: FeatureMatrix? = null,
)

/**
 * In-memory template collection for one active voice model, computing per-phrase minimum DTW distances (13.1).
 *
 * Early abandon is applied within each phrase's own templates: once template 1 of phrase `p` sets a finite best
 * distance for `p`, later templates of `p` abandon early if their lower bound exceeds `best * 1.5`. Every phrase
 * therefore keeps an exact, finite minimum distance for downstream z-scoring in [ScoreFusion].
 *
 * @property phraseIds Active phrases in class order, matching the personal head and calibration.
 * @param templates All take templates for the active phrases. Every phrase in [phraseIds] must have at least one
 *   template.
 * @property config Constants for the DTW band and early abandon factor.
 */
public class TemplateStore(
    public val phraseIds: List<PhraseId>,
    templates: List<TakeTemplate>,
    private val config: RecognitionConfig = RecognitionConfig(),
) {
    private val byPhrase: List<List<TakeTemplate>>

    /** True when every phrase has at least one template carrying neural embedding frames. */
    public val hasEmbeddings: Boolean

    init {
        require(phraseIds.isNotEmpty()) { "TemplateStore requires at least one phrase" }
        require(phraseIds.toSet().size == phraseIds.size) { "Phrase ids must be unique" }
        val grouped = templates.groupBy { it.phraseId }
        byPhrase =
            phraseIds.map { id ->
                val list = grouped[id].orEmpty()
                require(list.isNotEmpty()) { "Phrase ${id.value} has no templates" }
                list
            }
        hasEmbeddings = byPhrase.all { list -> list.any { it.embedding != null } }
    }

    /**
     * Minimum MFCC Euclidean DTW distance from [query] to each phrase in [phraseIds].
     *
     * @param query 39-dimensional MFCC sequence of the utterance.
     * @param dtw Reusable DTW instance (caller-owned, not shared across threads).
     * @param useEarlyAbandon When true, abandons templates within a phrase that cannot beat that phrase's best.
     */
    public fun mfccDistances(
        query: FeatureMatrix,
        dtw: Dtw = Dtw(config.dsp),
        useEarlyAbandon: Boolean = true,
    ): FloatArray =
        FloatArray(byPhrase.size) { index ->
            minDistance(query, byPhrase[index].map { it.mfcc }, LocalCost.EUCLIDEAN, dtw, useEarlyAbandon)
        }

    /**
     * Minimum embedding cosine DTW distance from [query] to each phrase in [phraseIds], or null when [hasEmbeddings]
     * is false.
     *
     * @param query L2-normalised embedding frames of the utterance.
     * @param dtw Reusable DTW instance (caller-owned, not shared across threads).
     * @param useEarlyAbandon When true, abandons templates within a phrase that cannot beat that phrase's best.
     */
    public fun embeddingDistances(
        query: FeatureMatrix,
        dtw: Dtw = Dtw(config.dsp),
        useEarlyAbandon: Boolean = true,
    ): FloatArray? {
        if (!hasEmbeddings) return null
        return FloatArray(byPhrase.size) { index ->
            val matrices = byPhrase[index].mapNotNull { it.embedding }
            minDistance(query, matrices, LocalCost.COSINE, dtw, useEarlyAbandon)
        }
    }

    private fun minDistance(
        query: FeatureMatrix,
        templates: List<FeatureMatrix>,
        cost: LocalCost,
        dtw: Dtw,
        useEarlyAbandon: Boolean,
    ): Float {
        var best = Float.POSITIVE_INFINITY
        for (template in templates) {
            val bound = if (useEarlyAbandon) best else Float.POSITIVE_INFINITY
            val d = dtw.distance(query, template, cost = cost, best = bound)
            if (d < best) best = d
        }
        return best
    }
}
