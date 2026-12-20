package app.puriyum.core.recognition

import app.puriyum.core.model.HistoryEvent
import app.puriyum.core.model.Outcome
import app.puriyum.core.model.PhraseId
import app.puriyum.core.model.PhraseQuality
import app.puriyum.core.model.PhraseQualityStatus
import app.puriyum.core.model.Source
import app.puriyum.core.model.WeakReason

/**
 * A phrase as the quality analysis needs it.
 *
 * @property phraseId The phrase.
 * @property critical True for medicine, pain and emergency phrases, which need more takes.
 * @property takeCount Stored takes of the phrase.
 */
public data class PhraseTakeInfo(
    val phraseId: PhraseId,
    val critical: Boolean,
    val takeCount: Int,
)

/**
 * Judges how well each phrase is learned (source of truth 14.3).
 *
 * @property config Margin and take count limits and the usage rule constants.
 */
public class PhraseQualityAnalyzer(
    private val config: RecognitionConfig = RecognitionConfig(),
) {
    /**
     * Quality of every phrase in [phrases].
     *
     * GOOD when all held-out takes were top-1 and their mean margin is at least 0.15. Otherwise WEAK with the first
     * matching reason: too few takes (below 2, below 3 for critical phrases), confused with the phrase chosen
     * instead, or low margin.
     *
     * @param modelVersion Version of the model the results belong to.
     * @param phrases Active phrases with their take counts.
     * @param takes Leave-one-take-out results from the [Calibrator].
     */
    public fun analyze(
        modelVersion: Int,
        phrases: List<PhraseTakeInfo>,
        takes: List<LooTakeResult>,
    ): List<PhraseQuality> =
        phrases.map { info ->
            val own = takes.filter { it.phraseId == info.phraseId }
            val reason = weakReason(info, own)
            PhraseQuality(
                phraseId = info.phraseId,
                modelVersion = modelVersion,
                status = if (reason == null) PhraseQualityStatus.GOOD else PhraseQualityStatus.WEAK,
                reason = reason,
            )
        }

    private fun weakReason(info: PhraseTakeInfo, own: List<LooTakeResult>): WeakReason? {
        val needed = if (info.critical) config.minTakesCriticalPhrase else config.minTakesPerPhrase
        if (info.takeCount < needed) return WeakReason.TooFewTakes
        val confused = own.filter { !it.isTop1 }.groupingBy { it.predicted }.eachCount()
        val mostConfused =
            confused.entries
                .sortedWith(compareBy({ -it.value }, { it.key.value }))
                .firstOrNull()
                ?.key
        if (mostConfused != null) return WeakReason.ConfusedWith(mostConfused)
        val mean = if (own.isEmpty()) 0f else own.map { it.margin }.average().toFloat()
        return if (mean >= config.goodMinMargin) null else WeakReason.LowMargin
    }

    /**
     * Phrases flagged OFTEN_REPEATED (14.3), a usage based rule recomputed nightly.
     *
     * A repeat is a spoken or confirmed voice event for a phrase whose previous voice event, at most 60 seconds
     * earlier, was left unresolved (outcome [Outcome.STAYED_QUIET], which is what a Not sure or dismissed
     * Did you mean attempt writes). A phrase is flagged when it has at least 3 repeats in the last 7 days and the
     * repeats are at least 30 percent of its uses in that window. Uses are all events of the phrase in the window
     * except stayed-quiet ones.
     *
     * @param events History events in any order.
     * @param nowMillis Current time in epoch milliseconds.
     * @return The flagged phrases.
     */
    public fun oftenRepeated(events: List<HistoryEvent>, nowMillis: Long): Set<PhraseId> {
        val start = nowMillis - config.oftenRepeatedWindowMillis
        val voice = events.filter { it.source == Source.VOICE && it.at <= nowMillis }.sortedBy { it.at }
        val chosen = events.filter { it.phraseId != null && it.outcome != Outcome.STAYED_QUIET }
        val uses = chosen.filter { it.at > start && it.at <= nowMillis }.groupingBy { it.phraseId }.eachCount()
        val repeats =
            voice
                .withIndex()
                .filter { (index, event) ->
                    event.at > start && isRepeat(event, voice.getOrNull(index - 1))
                }.mapNotNull { it.value.phraseId }
                .groupingBy { it }
                .eachCount()
        return repeats
            .filter { (phrase, count) ->
                count >= config.oftenRepeatedMinEvents &&
                    count.toFloat() / (uses[phrase] ?: count) >= config.oftenRepeatedMinShare
            }.keys
    }

    private fun isRepeat(event: HistoryEvent, previous: HistoryEvent?): Boolean =
        event.phraseId != null &&
            event.outcome != Outcome.STAYED_QUIET &&
            previous != null &&
            previous.outcome == Outcome.STAYED_QUIET &&
            event.at - previous.at <= config.oftenRepeatedFollowMillis
}
