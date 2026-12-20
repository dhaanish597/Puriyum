package app.puriyum.feature.speak

import app.puriyum.core.audio.AudioCapture
import app.puriyum.core.audio.CaptureResult
import app.puriyum.core.data.repo.HistoryRepository
import app.puriyum.core.data.repo.PhraseRepository
import app.puriyum.core.data.repo.Profile
import app.puriyum.core.data.repo.ProfileRepository
import app.puriyum.core.data.repo.TimeSource
import app.puriyum.core.data.seed.SeedPack
import app.puriyum.core.data.settings.AcceleratorChoice
import app.puriyum.core.data.settings.OnboardingStep
import app.puriyum.core.data.settings.Settings
import app.puriyum.core.data.settings.SettingsRepository
import app.puriyum.core.data.usecase.LearnConfirmedResult
import app.puriyum.core.data.usecase.PendingUtterance
import app.puriyum.core.data.usecase.RecogniseOutcome
import app.puriyum.core.data.usecase.TeachInboxSaveResult
import app.puriyum.core.dsp.FeatureMatrix
import app.puriyum.core.model.Category
import app.puriyum.core.model.GateDecision
import app.puriyum.core.model.HistoryEvent
import app.puriyum.core.model.Phrase
import app.puriyum.core.model.PhraseId
import app.puriyum.core.model.PhraseSource
import app.puriyum.core.model.SelectionOrigin
import app.puriyum.core.model.UiLanguage
import app.puriyum.core.model.VoiceOutput
import app.puriyum.core.recognition.RecognitionLatency
import app.puriyum.core.recognition.RecognitionOutcome
import app.puriyum.core.recognition.SpeakAuthorization
import app.puriyum.core.speech.SpeechEvent
import app.puriyum.core.speech.SpeechOutput
import app.puriyum.core.speech.TtsStatus
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.rules.TestWatcher
import org.junit.runner.Description

/** JUnit rule replacing `Dispatchers.Main` with a test dispatcher for ViewModel tests. */
@OptIn(ExperimentalCoroutinesApi::class)
class MainDispatcherRule(
    val dispatcher: TestDispatcher = UnconfinedTestDispatcher(),
) : TestWatcher() {
    override fun starting(description: Description) {
        Dispatchers.setMain(dispatcher)
    }

    override fun finished(description: Description) {
        Dispatchers.resetMain()
    }
}

data object TestOrigin : SelectionOrigin

fun samplePhrase(
    id: String = "needs.water",
    textTa: String = "தண்ணீர் வேணும்",
    textEn: String = "I need water",
    categoryId: String = "needs",
    critical: Boolean = false,
    usageCount: Int = 0,
): Phrase =
    Phrase(
        id = PhraseId(id),
        textTa = textTa,
        textEn = textEn,
        spokenTa = textTa,
        spokenEn = textEn,
        categoryId = categoryId,
        critical = critical,
        source = PhraseSource.SEED,
        familyWordLabel = null,
        active = true,
        hasFamilyVoice = false,
        createdAt = 100L,
        usageCount = usageCount,
    )

fun samplePendingUtterance(
    id: String = "utt-1",
    decision: GateDecision,
): PendingUtterance =
    PendingUtterance(
        id = id,
        wav = byteArrayOf(1, 2, 3),
        durationMs = 800,
        speechRmsDb = -20f,
        result =
            RecognitionOutcome.Decided(
                decision = decision,
                latency = RecognitionLatency(10L, 20L, 15L, 5L),
                trimmedSamples = FloatArray(160),
                mfcc = FeatureMatrix(1, 39, FloatArray(39)),
                encoded = null,
            ),
        createdAtMs = 1_000L,
        modelVersion = 1,
        encoderId = "mfcc-only",
    )

class FakeProfileRepository(
    initial: Profile? = null,
) : ProfileRepository {
    private val flow = MutableStateFlow(initial)

    override fun observe(): Flow<Profile?> = flow

    override suspend fun get(): Profile? = flow.value

    override suspend fun save(profile: Profile) {
        flow.value = profile
    }
}

class FakePhraseRepository(
    initialPhrases: List<Phrase> = emptyList(),
    initialCategories: List<Category> = emptyList(),
) : PhraseRepository {
    private val phrases = MutableStateFlow(initialPhrases)
    private val categories = MutableStateFlow(initialCategories)
    val usageIncrements = mutableListOf<PhraseId>()

    override fun observeCategories(): Flow<List<Category>> = categories

    override fun observePhrases(): Flow<List<Phrase>> = phrases

    override fun observeActivePhrases(): Flow<List<Phrase>> = phrases.map { list -> list.filter { it.active } }

    override suspend fun get(id: PhraseId): Phrase? = phrases.value.firstOrNull { it.id == id }

    override suspend fun installSeedPack(pack: SeedPack) = Unit

    override suspend fun selectActive(ids: Set<PhraseId>) {
        phrases.value = phrases.value.map { it.copy(active = it.id in ids) }
    }

    override suspend fun addCustomPhrase(
        textTa: String,
        textEn: String,
        categoryId: String,
        critical: Boolean,
    ): Phrase {
        val added =
            samplePhrase(
                id = "custom.${phrases.value.size}",
                textTa = textTa,
                textEn = textEn,
                categoryId = categoryId,
                critical = critical,
            )
        phrases.value = phrases.value + added
        return added
    }

    override suspend fun addFamilyWord(
        label: String,
        meaningTa: String,
        meaningEn: String,
        categoryId: String,
    ): Phrase {
        val added =
            samplePhrase(
                id = "family.${phrases.value.size}",
                textTa = label,
                textEn = label,
                categoryId = categoryId,
            )
        phrases.value = phrases.value + added
        return added
    }

    override suspend fun incrementUsage(id: PhraseId) {
        usageIncrements += id
        phrases.value = phrases.value.map { if (it.id == id) it.copy(usageCount = it.usageCount + 1) else it }
    }

    override suspend fun setFamilyVoiceFile(
        id: PhraseId,
        file: String?,
    ) = Unit
}

class FakeHistoryRepository : HistoryRepository {
    val recorded = mutableListOf<HistoryEvent>()
    private val flow = MutableStateFlow<List<HistoryEvent>>(emptyList())

    override suspend fun record(event: HistoryEvent) {
        recorded += event
        flow.value = recorded.toList()
    }

    override fun observeBetween(
        fromMillis: Long,
        toMillis: Long,
    ): Flow<List<HistoryEvent>> = flow

    override suspend fun listBetween(
        fromMillis: Long,
        toMillis: Long,
    ): List<HistoryEvent> = recorded.filter { it.at in fromMillis until toMillis }

    override suspend fun spokenTimesBetween(
        fromMillis: Long,
        toMillis: Long,
    ): List<Long> = recorded.filter { it.at in fromMillis until toMillis }.map { it.at }

    override suspend fun deleteOlderThan(cutoffMillis: Long): Int = 0

    override suspend fun deleteAll() {
        recorded.clear()
        flow.value = emptyList()
    }
}

class FakeSettingsRepository(
    initial: Settings = Settings(),
) : SettingsRepository {
    private val state = MutableStateFlow(initial)
    override val settings: Flow<Settings> = state

    override suspend fun setOnboardingStep(step: OnboardingStep) {
        state.value = state.value.copy(onboardingStep = step)
    }

    override suspend fun setUiLanguage(language: UiLanguage) {
        state.value = state.value.copy(uiLanguage = language)
    }

    override suspend fun setVoiceOutput(output: VoiceOutput) {
        state.value = state.value.copy(voiceOutput = output)
    }

    override suspend fun setSpeechRate(rate: Float) {
        state.value = state.value.copy(speechRate = rate)
    }

    override suspend fun setDwellEnabled(enabled: Boolean) {
        state.value = state.value.copy(dwellEnabled = enabled)
    }

    override suspend fun setDwellMs(millis: Int) {
        state.value = state.value.copy(dwellMs = millis)
    }

    override suspend fun setHistoryAutoDelete(enabled: Boolean) {
        state.value = state.value.copy(historyAutoDelete = enabled)
    }

    override suspend fun setNnapiAllowed(allowed: Boolean) {
        state.value = state.value.copy(nnapiAllowed = allowed)
    }

    override suspend fun setAcceleratorChoice(choice: AcceleratorChoice?) {
        state.value = state.value.copy(acceleratorChoice = choice)
    }

    override suspend fun setCaregiverPin(
        hash: String,
        salt: String,
    ) {
        state.value = state.value.copy(caregiverPinHash = hash, caregiverPinSalt = salt)
    }

    override suspend fun setPinState(
        failCount: Int,
        lockedUntil: Long,
    ) {
        state.value = state.value.copy(pinFailCount = failCount, pinLockedUntil = lockedUntil)
    }

    override suspend fun clear() {
        state.value = Settings()
    }
}

class FakeAudioCapture : AudioCapture {
    override val levels: MutableStateFlow<Float> = MutableStateFlow(0f)
    override val isRecording: MutableStateFlow<Boolean> = MutableStateFlow(false)
    var stopCount: Int = 0
    var recordDeferred: CompletableDeferred<CaptureResult>? = null
    var nextResult: CaptureResult? = null

    override suspend fun record(): CaptureResult {
        isRecording.value = true
        val result =
            recordDeferred?.await()
                ?: nextResult
                ?: CaptureResult.Captured(ShortArray(400) { 1000 }, 25, app.puriyum.core.audio.StopReason.USER)
        isRecording.value = false
        return result
    }

    override fun stop() {
        stopCount++
        isRecording.value = false
        recordDeferred?.takeIf { !it.isCompleted }?.complete(
            CaptureResult.Captured(ShortArray(400) { 1000 }, 25, app.puriyum.core.audio.StopReason.USER),
        )
    }
}

class FakeSpeechOutput(
    initialStatus: TtsStatus = TtsStatus.READY,
) : SpeechOutput {
    override val ttsStatus: StateFlow<TtsStatus> = MutableStateFlow(initialStatus)
    val spoken: MutableList<SpeakAuthorization> = mutableListOf()
    var stopCount: Int = 0

    override fun speak(authorization: SpeakAuthorization): Flow<SpeechEvent> =
        flow {
            spoken += authorization
            emit(SpeechEvent.Started)
            emit(SpeechEvent.Done)
        }

    override fun stop() {
        stopCount++
    }

    override fun warmUp() = Unit
}

class FakeUtteranceLookup(
    initial: List<PendingUtterance> = emptyList(),
) : UtteranceLookup {
    private val map = initial.associateBy { it.id }.toMutableMap()
    val discarded = mutableListOf<String>()

    fun put(utterance: PendingUtterance) {
        map[utterance.id] = utterance
    }

    override fun get(utteranceId: String): PendingUtterance? = map[utteranceId]

    override fun discard(utteranceId: String) {
        discarded += utteranceId
        map.remove(utteranceId)
    }
}

class FakeConfirmedLearner : ConfirmedUtteranceLearner {
    val confirmed = mutableListOf<Pair<String, PhraseId>>()

    override suspend fun confirm(
        utteranceId: String,
        phraseId: PhraseId,
    ): LearnConfirmedResult {
        confirmed += utteranceId to phraseId
        return LearnConfirmedResult.UtteranceNotFound
    }
}

class FakeTimeSource(
    private val now: Long = 10_000L,
) : TimeSource {
    override fun nowMillis(): Long = now
}
