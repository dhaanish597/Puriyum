package app.puriyum.core.speech

import app.cash.turbine.test
import app.puriyum.core.audio.AudioPlayer
import app.puriyum.core.model.Phrase
import app.puriyum.core.model.PhraseId
import app.puriyum.core.model.PhraseSource
import app.puriyum.core.model.SelectionOrigin
import app.puriyum.core.model.Source
import app.puriyum.core.model.UiLanguage
import app.puriyum.core.model.VoiceOutput
import app.puriyum.core.recognition.AuthorizationResult
import app.puriyum.core.recognition.SelectionAuthorizer
import app.puriyum.core.recognition.SpeakAuthorization
import app.puriyum.core.recognition.UserSelection
import app.puriyum.core.recognition.UserTap
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.io.IOException
import java.security.GeneralSecurityException

private class FakeTtsEngine(
    initialStatus: TtsStatus = TtsStatus.READY,
    private val outcome: TtsOutcome = TtsOutcome.Done,
    private val awaitStatusBlock: suspend () -> TtsStatus = { initialStatus },
    private val onSpeak: (suspend (text: String, localeTag: String, speechRate: Float) -> TtsOutcome)? = null,
    private val onStop: () -> Unit = {},
) : TtsEngine {
    data class Call(
        val text: String,
        val localeTag: String,
        val speechRate: Float,
    )

    val statusFlow = MutableStateFlow(initialStatus)
    val calls = mutableListOf<Call>()
    var awaitStatusCount = 0
    var stopCount = 0
    var warmUpCount = 0

    override val status: StateFlow<TtsStatus> = statusFlow

    override fun warmUp() {
        warmUpCount++
    }

    override suspend fun awaitStatus(): TtsStatus {
        awaitStatusCount++
        val resolved = awaitStatusBlock()
        statusFlow.value = resolved
        return resolved
    }

    override suspend fun speak(
        text: String,
        localeTag: String,
        speechRate: Float,
    ): TtsOutcome {
        calls.add(Call(text, localeTag, speechRate))
        return onSpeak?.invoke(text, localeTag, speechRate) ?: outcome
    }

    override fun stop() {
        stopCount++
        onStop()
    }
}

private class FakeAudioPlayer(
    private val failWith: Throwable? = null,
    private val onPlay: (suspend (ShortArray) -> Unit)? = null,
) : AudioPlayer {
    private val playingFlow = MutableStateFlow(false)
    val playedClips = mutableListOf<ShortArray>()
    var stopCount = 0

    override val isPlaying: StateFlow<Boolean> = playingFlow

    override suspend fun play(pcm: ShortArray) {
        playedClips.add(pcm)
        onPlay?.invoke(pcm)
        failWith?.let { throw it }
    }

    override fun stop() {
        stopCount++
    }
}

private class FakeAudioFocusController(
    private val grantFocus: Boolean = true,
) : AudioFocusController {
    var activeToken: FocusToken? = null
        private set
    var acquireCount = 0
    var releaseCount = 0
    var releaseActiveCount = 0

    override fun acquire(): FocusToken? {
        acquireCount++
        if (!grantFocus) return null
        val token = FocusToken()
        activeToken = token
        return token
    }

    override fun release(token: FocusToken) {
        if (activeToken === token) {
            activeToken = null
            releaseCount++
        }
    }

    override fun releaseActive() {
        releaseActiveCount++
        if (activeToken != null) {
            activeToken = null
            releaseCount++
        }
    }
}

private class FakeHistoryRecorder : SpeechHistoryRecorder {
    data class Entry(
        val phraseId: PhraseId,
        val usedFamilyVoice: Boolean,
    )

    val entries = mutableListOf<Entry>()

    override suspend fun recordSpoken(
        authorization: SpeakAuthorization,
        usedFamilyVoice: Boolean,
    ) {
        entries.add(Entry(authorization.phrase.id, usedFamilyVoice))
    }
}

private object TestOrigin : SelectionOrigin

@OptIn(ExperimentalCoroutinesApi::class)
class DefaultSpeechOutputTest {
    private val authorizer = SelectionAuthorizer()

    @Test
    fun familyVoicePlaysClipAndRecordsHistory() =
        runTest {
            val phrase = samplePhrase(hasFamilyVoice = true)
            val clip = shortArrayOf(100, -100, 250)
            val tts = FakeTtsEngine()
            val player = FakeAudioPlayer()
            val history = FakeHistoryRecorder()
            val focus = FakeAudioFocusController()
            val output =
                createOutput(
                    tts = tts,
                    player = player,
                    familyVoice = { clip },
                    settings = SpeechSettings(voiceOutput = VoiceOutput.FAMILY_VOICE),
                    history = history,
                    focus = focus,
                )

            output.speak(authorize(phrase)).test {
                assertThat(awaitItem()).isEqualTo(SpeechEvent.Started)
                assertThat(awaitItem()).isEqualTo(SpeechEvent.Done)
                awaitComplete()
            }

            assertThat(player.playedClips).hasSize(1)
            assertThat(player.playedClips.first()).isEqualTo(clip)
            assertThat(tts.calls).isEmpty()
            assertThat(history.entries).containsExactly(FakeHistoryRecorder.Entry(phrase.id, true))
            assertThat(focus.acquireCount).isEqualTo(1)
            assertThat(focus.releaseCount).isEqualTo(1)
            assertThat(focus.activeToken).isNull()
        }

    @Test
    fun hasFamilyVoiceFalseSkipsResolver() =
        runTest {
            val phrase = samplePhrase(hasFamilyVoice = false)
            var resolverCalls = 0
            val tts = FakeTtsEngine()
            val output =
                createOutput(
                    tts = tts,
                    familyVoice = {
                        resolverCalls++
                        shortArrayOf(1, 2, 3)
                    },
                    settings = SpeechSettings(voiceOutput = VoiceOutput.FAMILY_VOICE),
                )

            output.speak(authorize(phrase)).test {
                assertThat(awaitItem()).isEqualTo(SpeechEvent.Started)
                assertThat(awaitItem()).isEqualTo(SpeechEvent.Done)
                awaitComplete()
            }

            assertThat(resolverCalls).isEqualTo(0)
            assertThat(tts.calls).hasSize(1)
        }

    @Test
    fun familyVoiceResolverErrorsFallBackToTts() =
        runTest {
            val phrase = samplePhrase(hasFamilyVoice = true)
            val errors = listOf(IOException("disk error"), GeneralSecurityException("decrypt error"))
            errors.forEach { failure ->
                val tts = FakeTtsEngine()
                val history = FakeHistoryRecorder()
                val output =
                    createOutput(
                        tts = tts,
                        familyVoice = { throw failure },
                        settings = SpeechSettings(voiceOutput = VoiceOutput.FAMILY_VOICE),
                        history = history,
                    )

                output.speak(authorize(phrase)).test {
                    assertThat(awaitItem()).isEqualTo(SpeechEvent.Started)
                    assertThat(awaitItem()).isEqualTo(SpeechEvent.Done)
                    awaitComplete()
                }

                assertThat(tts.calls).hasSize(1)
                assertThat(history.entries).containsExactly(FakeHistoryRecorder.Entry(phrase.id, false))
            }
        }

    @Test
    fun familyVoiceFallsBackToTtsWhenClipMissing() =
        runTest {
            val phrase = samplePhrase(hasFamilyVoice = true)
            val tts = FakeTtsEngine()
            val player = FakeAudioPlayer()
            val history = FakeHistoryRecorder()
            val output =
                createOutput(
                    tts = tts,
                    player = player,
                    familyVoice = { null },
                    settings = SpeechSettings(voiceOutput = VoiceOutput.FAMILY_VOICE),
                    history = history,
                )

            output.speak(authorize(phrase)).test {
                assertThat(awaitItem()).isEqualTo(SpeechEvent.Started)
                assertThat(awaitItem()).isEqualTo(SpeechEvent.Done)
                awaitComplete()
            }

            assertThat(player.playedClips).isEmpty()
            assertThat(tts.calls).hasSize(1)
            assertThat(tts.calls.first().text).isEqualTo(phrase.spokenTa)
            assertThat(history.entries).containsExactly(FakeHistoryRecorder.Entry(phrase.id, false))
        }

    @Test
    fun familyVoiceFallsBackToTtsWhenClipEmpty() =
        runTest {
            val phrase = samplePhrase(hasFamilyVoice = true)
            val tts = FakeTtsEngine()
            val player = FakeAudioPlayer()
            val history = FakeHistoryRecorder()
            val output =
                createOutput(
                    tts = tts,
                    player = player,
                    familyVoice = { ShortArray(0) },
                    settings = SpeechSettings(voiceOutput = VoiceOutput.FAMILY_VOICE),
                    history = history,
                )

            output.speak(authorize(phrase)).test {
                assertThat(awaitItem()).isEqualTo(SpeechEvent.Started)
                assertThat(awaitItem()).isEqualTo(SpeechEvent.Done)
                awaitComplete()
            }

            assertThat(player.playedClips).isEmpty()
            assertThat(tts.calls).hasSize(1)
            assertThat(history.entries).containsExactly(FakeHistoryRecorder.Entry(phrase.id, false))
        }

    @Test
    fun criticalPhraseAppliesSlowerSpeechRate() =
        runTest {
            val phrase = samplePhrase(critical = true)
            val tts = FakeTtsEngine()
            val history = FakeHistoryRecorder()
            val output =
                createOutput(
                    tts = tts,
                    settings = SpeechSettings(speechRate = 0.95f),
                    history = history,
                )

            output.speak(authorize(phrase)).test {
                assertThat(awaitItem()).isEqualTo(SpeechEvent.Started)
                assertThat(awaitItem()).isEqualTo(SpeechEvent.Done)
                awaitComplete()
            }

            assertThat(tts.calls.single().speechRate).isWithin(0.0001f).of(0.95f * 0.9f)
            assertThat(history.entries).containsExactly(FakeHistoryRecorder.Entry(phrase.id, false))
        }

    @Test
    fun effectiveSpeechRateClampsBaseRate() {
        assertThat(effectiveSpeechRate(baseRate = 2.0f, critical = false)).isWithin(0.0001f).of(1.2f)
        assertThat(effectiveSpeechRate(baseRate = 0.2f, critical = false)).isWithin(0.0001f).of(0.7f)
        assertThat(effectiveSpeechRate(baseRate = 1.0f, critical = true)).isWithin(0.0001f).of(0.9f)
    }

    @Test
    fun coldStartInitializingAwaitsStatusBeforeSelectingEnglishFallback() =
        runTest {
            val phrase = samplePhrase()
            val statusGate = CompletableDeferred<TtsStatus>()
            val tts =
                FakeTtsEngine(
                    initialStatus = TtsStatus.INITIALIZING,
                    awaitStatusBlock = { statusGate.await() },
                )
            val output = createOutput(tts = tts)

            val events = mutableListOf<SpeechEvent>()
            val job = launch { output.speak(authorize(phrase)).toList(events) }
            advanceUntilIdle()

            assertThat(tts.awaitStatusCount).isEqualTo(1)
            assertThat(tts.calls).isEmpty()

            statusGate.complete(TtsStatus.TAMIL_MISSING)
            advanceUntilIdle()
            job.join()

            assertThat(events).containsExactly(SpeechEvent.Started, SpeechEvent.Done).inOrder()
            assertThat(tts.calls.single().text).isEqualTo(phrase.spokenEn)
            assertThat(tts.calls.single().localeTag).isEqualTo(LOCALE_EN_IN)
            assertThat(output.ttsStatus.value).isEqualTo(TtsStatus.TAMIL_MISSING)
        }

    @Test
    fun unavailableEngineEmitsErrorWithoutSpeakingOrRecordingHistory() =
        runTest {
            val phrase = samplePhrase()
            val tts =
                FakeTtsEngine(
                    initialStatus = TtsStatus.INITIALIZING,
                    awaitStatusBlock = { TtsStatus.UNAVAILABLE },
                )
            val history = FakeHistoryRecorder()
            val output = createOutput(tts = tts, history = history)

            output.speak(authorize(phrase)).test {
                assertThat(awaitItem()).isEqualTo(SpeechEvent.Started)
                assertThat(awaitItem()).isEqualTo(SpeechEvent.Error(SpeechError.EngineUnavailable))
                awaitComplete()
            }

            assertThat(tts.calls).isEmpty()
            assertThat(history.entries).isEmpty()
        }

    @Test
    fun tamilMissingUsesEnglishTextAndExposesStatus() =
        runTest {
            val phrase = samplePhrase()
            val tts = FakeTtsEngine(initialStatus = TtsStatus.TAMIL_MISSING)
            val output = createOutput(tts = tts)

            assertThat(output.ttsStatus.value).isEqualTo(TtsStatus.TAMIL_MISSING)

            output.speak(authorize(phrase)).test {
                assertThat(awaitItem()).isEqualTo(SpeechEvent.Started)
                assertThat(awaitItem()).isEqualTo(SpeechEvent.Done)
                awaitComplete()
            }

            assertThat(tts.calls.single().text).isEqualTo(phrase.spokenEn)
            assertThat(tts.calls.single().localeTag).isEqualTo(LOCALE_EN_IN)
        }

    @Test
    fun familyWordSpeaksMeaningTextNotFamilyLabel() =
        runTest {
            val familyWord =
                samplePhrase(
                    textTa = "பாப்பா",
                    textEn = "paappa",
                    spokenTa = "எனக்கு தண்ணீர் வேண்டும்",
                    spokenEn = "I need water",
                    source = PhraseSource.FAMILY_WORD,
                    familyWordLabel = "பாப்பா",
                )
            val ttsTa = FakeTtsEngine(initialStatus = TtsStatus.READY)
            createOutput(tts = ttsTa).speak(authorize(familyWord)).test {
                assertThat(awaitItem()).isEqualTo(SpeechEvent.Started)
                assertThat(awaitItem()).isEqualTo(SpeechEvent.Done)
                awaitComplete()
            }
            assertThat(ttsTa.calls.single().text).isEqualTo("எனக்கு தண்ணீர் வேண்டும்")
            assertThat(ttsTa.calls.single().text).isNotEqualTo(familyWord.familyWordLabel)

            val ttsEn = FakeTtsEngine(initialStatus = TtsStatus.TAMIL_MISSING)
            createOutput(tts = ttsEn).speak(authorize(familyWord)).test {
                assertThat(awaitItem()).isEqualTo(SpeechEvent.Started)
                assertThat(awaitItem()).isEqualTo(SpeechEvent.Done)
                awaitComplete()
            }
            assertThat(ttsEn.calls.single().text).isEqualTo("I need water")
            assertThat(ttsEn.calls.single().text).isNotEqualTo(familyWord.familyWordLabel)
        }

    @Test
    fun focusDeniedEmitsErrorWithoutSpeakingOrRecordingHistory() =
        runTest {
            val phrase = samplePhrase()
            val tts = FakeTtsEngine()
            val player = FakeAudioPlayer()
            val history = FakeHistoryRecorder()
            val output =
                createOutput(
                    tts = tts,
                    player = player,
                    history = history,
                    focus = FakeAudioFocusController(grantFocus = false),
                )

            output.speak(authorize(phrase)).test {
                assertThat(awaitItem()).isEqualTo(SpeechEvent.Error(SpeechError.FocusDenied))
                awaitComplete()
            }

            assertThat(tts.calls).isEmpty()
            assertThat(player.playedClips).isEmpty()
            assertThat(history.entries).isEmpty()
        }

    @Test
    fun playbackFailureEmitsErrorWithoutRecordingHistory() =
        runTest {
            val phrase = samplePhrase(hasFamilyVoice = true)
            val player = FakeAudioPlayer(failWith = IllegalStateException("track failure"))
            val history = FakeHistoryRecorder()
            val output =
                createOutput(
                    player = player,
                    familyVoice = { shortArrayOf(1, 2, 3) },
                    settings = SpeechSettings(voiceOutput = VoiceOutput.FAMILY_VOICE),
                    history = history,
                )

            output.speak(authorize(phrase)).test {
                assertThat(awaitItem()).isEqualTo(SpeechEvent.Started)
                assertThat(awaitItem()).isEqualTo(SpeechEvent.Error(SpeechError.PlaybackFailed))
                awaitComplete()
            }

            assertThat(history.entries).isEmpty()
        }

    @Test
    fun ttsErrorPropagatesWithoutRecordingHistory() =
        runTest {
            val phrase = samplePhrase()
            val tts = FakeTtsEngine(outcome = TtsOutcome.Error(SpeechError.SynthesisFailed))
            val history = FakeHistoryRecorder()
            val output = createOutput(tts = tts, history = history)

            output.speak(authorize(phrase)).test {
                assertThat(awaitItem()).isEqualTo(SpeechEvent.Started)
                assertThat(awaitItem()).isEqualTo(SpeechEvent.Error(SpeechError.SynthesisFailed))
                awaitComplete()
            }

            assertThat(history.entries).isEmpty()
        }

    @Test
    fun overlappingSpeakDoesNotReleaseNewFocusOrReportOldDone() =
        runTest {
            val firstPhrase = samplePhrase(id = "p-1", textTa = "முதல்", textEn = "first")
            val secondPhrase = samplePhrase(id = "p-2", textTa = "இரண்டாவது", textEn = "second")
            val firstGate = CompletableDeferred<TtsOutcome>()
            val secondGate = CompletableDeferred<TtsOutcome>()
            val tts = overlappingTtsEngine(firstPhrase.spokenTa, firstGate, secondGate)
            val focus = FakeAudioFocusController()
            val history = FakeHistoryRecorder()
            val output = createOutput(tts = tts, focus = focus, history = history)

            val firstEvents = mutableListOf<SpeechEvent>()
            val secondEvents = mutableListOf<SpeechEvent>()
            val firstJob = launch { output.speak(authorize(firstPhrase)).toList(firstEvents) }
            advanceUntilIdle()
            val firstToken = focus.activeToken
            assertThat(firstToken).isNotNull()

            val secondJob = launch { output.speak(authorize(secondPhrase)).toList(secondEvents) }
            advanceUntilIdle()
            val secondToken = focus.activeToken
            assertThat(secondToken).isNotNull()
            assertThat(secondToken).isNotSameInstanceAs(firstToken)

            firstJob.join()
            // Interrupted utterance finished without emitting Done, recording history, or releasing secondToken.
            assertThat(firstEvents).containsExactly(SpeechEvent.Started)
            assertThat(focus.activeToken).isSameInstanceAs(secondToken)
            assertThat(history.entries).isEmpty()

            secondGate.complete(TtsOutcome.Done)
            advanceUntilIdle()
            secondJob.join()

            assertThat(secondEvents).containsExactly(SpeechEvent.Started, SpeechEvent.Done).inOrder()
            assertThat(history.entries).containsExactly(FakeHistoryRecorder.Entry(secondPhrase.id, false))
            assertThat(focus.activeToken).isNull()
        }

    private fun overlappingTtsEngine(
        firstText: String,
        firstGate: CompletableDeferred<TtsOutcome>,
        secondGate: CompletableDeferred<TtsOutcome>,
    ): FakeTtsEngine {
        var firstQueued = false
        return FakeTtsEngine(
            onSpeak = { text, _, _ ->
                if (text == firstText) {
                    firstQueued = true
                    firstGate.await()
                } else {
                    secondGate.await()
                }
            },
            onStop = {
                if (firstQueued) firstGate.complete(TtsOutcome.Cancelled)
            },
        )
    }

    @Test
    fun cancellingCollectionStopsOutputReleasesFocusAndSkipsHistory() =
        runTest {
            val phrase = samplePhrase()
            val speakGate = CompletableDeferred<TtsOutcome>()
            val tts = FakeTtsEngine(onSpeak = { _, _, _ -> speakGate.await() })
            val player = FakeAudioPlayer()
            val focus = FakeAudioFocusController()
            val history = FakeHistoryRecorder()
            val output = createOutput(tts = tts, player = player, focus = focus, history = history)

            val events = mutableListOf<SpeechEvent>()
            val job = launch { output.speak(authorize(phrase)).toList(events) }
            advanceUntilIdle()

            assertThat(events).containsExactly(SpeechEvent.Started)
            assertThat(focus.activeToken).isNotNull()
            val stopsBeforeCancel = tts.stopCount

            job.cancel()
            advanceUntilIdle()

            assertThat(tts.stopCount).isGreaterThan(stopsBeforeCancel)
            assertThat(focus.activeToken).isNull()
            assertThat(history.entries).isEmpty()
        }

    @Test
    fun stopStopsPlayerTtsAndReleasesFocus() {
        val tts = FakeTtsEngine()
        val player = FakeAudioPlayer()
        val focus = FakeAudioFocusController()
        val output = createOutput(tts = tts, player = player, focus = focus)

        output.warmUp()
        output.stop()

        assertThat(tts.warmUpCount).isEqualTo(1)
        assertThat(player.stopCount).isEqualTo(1)
        assertThat(tts.stopCount).isEqualTo(1)
        assertThat(focus.releaseActiveCount).isEqualTo(1)
    }

    private fun createOutput(
        tts: FakeTtsEngine = FakeTtsEngine(),
        player: FakeAudioPlayer = FakeAudioPlayer(),
        familyVoice: FamilyVoiceResolver = FamilyVoiceResolver { null },
        settings: SpeechSettings = SpeechSettings(uiLanguage = UiLanguage.TA),
        history: SpeechHistoryRecorder = FakeHistoryRecorder(),
        focus: AudioFocusController = FakeAudioFocusController(),
    ): DefaultSpeechOutput =
        DefaultSpeechOutput(
            ttsEngine = tts,
            audioPlayer = player,
            familyVoiceResolver = familyVoice,
            settingsProvider = { settings },
            historyRecorder = history,
            audioFocusController = focus,
        )

    private fun authorize(phrase: Phrase): SpeakAuthorization {
        val selection = UserSelection.from(TestOrigin, phrase.id)
        return when (val result = authorizer.authorize(selection, phrase, Source.BOARD)) {
            is AuthorizationResult.Authorized -> result.authorization
            is AuthorizationResult.NeedsSafetyConfirmation -> result.pending.confirm(UserTap.from(TestOrigin))
        }
    }

    private fun samplePhrase(
        id: String = "phrase-1",
        textTa: String = "எனக்கு தண்ணீர் வேணும்",
        textEn: String = "I need water",
        spokenTa: String = textTa,
        spokenEn: String = textEn,
        critical: Boolean = false,
        source: PhraseSource = PhraseSource.SEED,
        familyWordLabel: String? = null,
        hasFamilyVoice: Boolean = false,
    ): Phrase =
        Phrase(
            id = PhraseId(id),
            textTa = textTa,
            textEn = textEn,
            spokenTa = spokenTa,
            spokenEn = spokenEn,
            categoryId = "cat-basic",
            critical = critical,
            source = source,
            familyWordLabel = familyWordLabel,
            active = true,
            hasFamilyVoice = hasFamilyVoice,
            createdAt = 1L,
            usageCount = 0,
        )
}
