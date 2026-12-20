package app.puriyum.core.speech

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import java.util.concurrent.atomic.AtomicReference

/** Opaque handle identifying a single granted audio focus request. */
internal class FocusToken

/**
 * Manages transient audio focus while Puriyum speaks a phrase (source of truth section 15).
 */
internal interface AudioFocusController {
    /**
     * Requests transient audio focus for speech output.
     *
     * @return A [FocusToken] for the granted request, or null when focus is denied.
     */
    fun acquire(): FocusToken?

    /**
     * Releases the audio focus request owned by [token] if it is still active.
     * Safe to call with a stale token.
     */
    fun release(token: FocusToken)

    /** Releases whichever audio focus request is currently active, if any. */
    fun releaseActive()
}

/**
 * Production [AudioFocusController] using [AudioFocusRequest] (API 26+) with
 * `USAGE_ASSISTANCE_ACCESSIBILITY` and `CONTENT_TYPE_SPEECH`.
 */
internal class AndroidAudioFocusController(
    private val context: Context,
) : AudioFocusController {
    private data class HeldFocus(
        val token: FocusToken,
        val request: AudioFocusRequest,
    )

    private val audioManager: AudioManager?
        get() = context.getSystemService(AudioManager::class.java)

    private val active = AtomicReference<HeldFocus?>(null)

    override fun acquire(): FocusToken? {
        val manager = audioManager ?: return null
        val request = buildFocusRequest()
        val result = manager.requestAudioFocus(request)
        if (result != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
            return null
        }
        val token = FocusToken()
        val previous = active.getAndSet(HeldFocus(token, request))
        if (previous != null) {
            manager.abandonAudioFocusRequest(previous.request)
        }
        return token
    }

    override fun release(token: FocusToken) {
        val current = active.get() ?: return
        if (current.token !== token) return
        if (active.compareAndSet(current, null)) {
            audioManager?.abandonAudioFocusRequest(current.request)
        }
    }

    override fun releaseActive() {
        val previous = active.getAndSet(null) ?: return
        audioManager?.abandonAudioFocusRequest(previous.request)
    }

    private fun buildFocusRequest(): AudioFocusRequest {
        val attributes =
            AudioAttributes
                .Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()
        return AudioFocusRequest
            .Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
            .setAudioAttributes(attributes)
            .setOnAudioFocusChangeListener { }
            .build()
    }
}
