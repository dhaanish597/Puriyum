package app.puriyum.core.speech

import android.content.Context
import app.puriyum.core.audio.AudioPlayer
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Production [SpeechOutput] backed by Android `TextToSpeech`, transient audio focus, and
 * [AudioPlayer] for family voice clips (INV-01, source of truth section 15).
 *
 * Raw TTS and audio-focus collaborators remain internal to `:core:speech` so callers outside
 * this module can only speak through [SpeechOutput.speak] with a [app.puriyum.core.recognition.SpeakAuthorization].
 */
@Singleton
public class AndroidSpeechOutput private constructor(
    private val delegate: DefaultSpeechOutput,
) : SpeechOutput by delegate {
    @Inject
    public constructor(
        @ApplicationContext context: Context,
        audioPlayer: AudioPlayer,
        familyVoiceResolver: FamilyVoiceResolver,
        settingsProvider: SpeechSettingsProvider,
        historyRecorder: SpeechHistoryRecorder,
    ) : this(
        DefaultSpeechOutput(
            ttsEngine = AndroidTtsEngine(context),
            audioPlayer = audioPlayer,
            familyVoiceResolver = familyVoiceResolver,
            settingsProvider = settingsProvider,
            historyRecorder = historyRecorder,
            audioFocusController = AndroidAudioFocusController(context),
        ),
    )
}
