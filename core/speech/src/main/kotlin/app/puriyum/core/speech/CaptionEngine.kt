package app.puriyum.core.speech

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import java.util.Locale

/**
 * On-device speech-to-text caption engine for two-way conversations (source of truth section 16).
 *
 * The caller owns mic arbitration: stop captions before recording the user or speaking a phrase,
 * and cancel collection when the Conversation screen leaves the foreground.
 */
public interface CaptionEngine {
    /** Current availability of on-device caption recognition. */
    public val availability: StateFlow<CaptionAvailability>

    /**
     * Starts continuous on-device listening for [language], falling back to `en-IN` when Tamil
     * is unavailable. Restarts with backoff after utterances or transient errors until [stop] is
     * called or the returned flow is cancelled.
     */
    public fun start(language: Locale): Flow<CaptionUpdate>

    /** Stops listening and releases the recognizer immediately. Safe to call when idle. */
    public fun stop()

    /**
     * Requests that the Android system speech service download the on-device Tamil model (API 33+).
     * Puriyum holds no network permission; the OS service manages the download.
     *
     * @return True if the download request was dispatched to the system service.
     */
    public suspend fun triggerModelDownload(): Boolean
}
