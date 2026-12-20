package app.puriyum.feature.onboarding

import app.puriyum.core.audio.AudioCapture
import app.puriyum.core.audio.CaptureResult
import app.puriyum.core.audio.StopReason
import app.puriyum.core.data.files.FileStoreError
import app.puriyum.core.data.files.FileStoreResult
import app.puriyum.core.data.repo.AddTakeResult
import app.puriyum.core.data.repo.NewTake
import app.puriyum.core.data.repo.PhraseRepository
import app.puriyum.core.data.repo.TakeFeatures
import app.puriyum.core.data.repo.TakeRepository
import app.puriyum.core.data.seed.SeedPack
import app.puriyum.core.data.settings.AcceleratorChoice
import app.puriyum.core.data.settings.OnboardingStep
import app.puriyum.core.data.settings.Settings
import app.puriyum.core.data.settings.SettingsRepository
import app.puriyum.core.data.usecase.EncoderProvider
import app.puriyum.core.model.AcceleratorInfo
import app.puriyum.core.model.Category
import app.puriyum.core.model.ExecutionProvider
import app.puriyum.core.model.Phrase
import app.puriyum.core.model.PhraseId
import app.puriyum.core.model.PhraseSource
import app.puriyum.core.model.Take
import app.puriyum.core.model.TakeId
import app.puriyum.core.model.UiLanguage
import app.puriyum.core.model.VoiceOutput
import app.puriyum.core.recognition.NeuralEncoder
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlin.math.PI
import kotlin.math.sin

internal fun testPhrase(
    id: String,
    ta: String = "தண்ணீர் வேணும்",
    en: String = "I need water",
    categoryId: String = "needs",
    critical: Boolean = false,
    active: Boolean = true,
    source: PhraseSource = PhraseSource.SEED,
): Phrase =
    Phrase(
        id = PhraseId(id),
        textTa = ta,
        textEn = en,
        spokenTa = ta,
        spokenEn = en,
        categoryId = categoryId,
        critical = critical,
        source = source,
        familyWordLabel = if (source == PhraseSource.FAMILY_WORD) ta else null,
        active = active,
        hasFamilyVoice = false,
        createdAt = 0L,
        usageCount = 0,
    )

internal fun syntheticSpeechPcm(
    durationMs: Int = 800,
    amplitude: Double = 0.25,
    frequencyHz: Double = 220.0,
    sampleRate: Int = 16_000,
): ShortArray {
    val leadSilence = sampleRate / 10
    val speechSamples = sampleRate * durationMs / 1_000
    val total = leadSilence + speechSamples + leadSilence
    return ShortArray(total) { index ->
        if (index < leadSilence || index >= leadSilence + speechSamples) {
            0
        } else {
            val t = (index - leadSilence).toDouble() / sampleRate
            (sin(2.0 * PI * frequencyHz * t) * amplitude * Short.MAX_VALUE).toInt().toShort()
        }
    }
}

internal class FakeSettingsRepository(
    initial: Settings = Settings(),
) : SettingsRepository {
    private val state = MutableStateFlow(initial)
    override val settings: Flow<Settings> = state.asStateFlow()

    val current: Settings get() = state.value

    override suspend fun setOnboardingStep(step: OnboardingStep) {
        state.update { it.copy(onboardingStep = step) }
    }

    override suspend fun setUiLanguage(language: UiLanguage) {
        state.update { it.copy(uiLanguage = language) }
    }

    override suspend fun setVoiceOutput(output: VoiceOutput) {
        state.update { it.copy(voiceOutput = output) }
    }

    override suspend fun setSpeechRate(rate: Float) {
        state.update { it.copy(speechRate = rate) }
    }

    override suspend fun setDwellEnabled(enabled: Boolean) {
        state.update { it.copy(dwellEnabled = enabled) }
    }

    override suspend fun setDwellMs(millis: Int) {
        state.update { it.copy(dwellMs = millis) }
    }

    override suspend fun setHistoryAutoDelete(enabled: Boolean) {
        state.update { it.copy(historyAutoDelete = enabled) }
    }

    override suspend fun setNnapiAllowed(allowed: Boolean) {
        state.update { it.copy(nnapiAllowed = allowed) }
    }

    override suspend fun setAcceleratorChoice(choice: AcceleratorChoice?) {
        state.update { it.copy(acceleratorChoice = choice) }
    }

    override suspend fun setCaregiverPin(
        hash: String,
        salt: String,
    ) {
        state.update { it.copy(caregiverPinHash = hash, caregiverPinSalt = salt, pinFailCount = 0) }
    }

    override suspend fun setPinState(
        failCount: Int,
        lockedUntil: Long,
    ) {
        state.update { it.copy(pinFailCount = failCount, pinLockedUntil = lockedUntil) }
    }

    override suspend fun clear() {
        state.value = Settings()
    }
}

internal class FakePhraseRepository(
    initialPhrases: List<Phrase> = emptyList(),
    initialCategories: List<Category> = emptyList(),
) : PhraseRepository {
    private val categoriesFlow = MutableStateFlow(initialCategories)
    private val phrasesFlow = MutableStateFlow(initialPhrases)
    private var nextId = 1

    var lastSelectedActive: Set<PhraseId>? = null

    override fun observeCategories(): Flow<List<Category>> = categoriesFlow.asStateFlow()

    override fun observePhrases(): Flow<List<Phrase>> = phrasesFlow.asStateFlow()

    override fun observeActivePhrases(): Flow<List<Phrase>> = phrasesFlow.map { list -> list.filter { it.active } }

    override suspend fun get(id: PhraseId): Phrase? = phrasesFlow.value.firstOrNull { it.id == id }

    override suspend fun installSeedPack(pack: SeedPack) {
        categoriesFlow.value = pack.categories.map { Category(it.id, it.ta, it.en, it.order) }
        phrasesFlow.value =
            pack.phrases.map {
                Phrase(
                    id = PhraseId(it.id),
                    textTa = it.ta,
                    textEn = it.en,
                    spokenTa = it.ta,
                    spokenEn = it.en,
                    categoryId = it.category,
                    critical = it.critical,
                    source = PhraseSource.SEED,
                    familyWordLabel = null,
                    active = it.isDefault,
                    hasFamilyVoice = false,
                    createdAt = 0L,
                    usageCount = 0,
                )
            }
    }

    override suspend fun selectActive(ids: Set<PhraseId>) {
        lastSelectedActive = ids
        phrasesFlow.update { list -> list.map { it.copy(active = it.id in ids) } }
    }

    override suspend fun addCustomPhrase(
        textTa: String,
        textEn: String,
        categoryId: String,
        critical: Boolean,
    ): Phrase {
        val created =
            testPhrase(
                id = "custom.${nextId++}",
                ta = textTa,
                en = textEn,
                categoryId = categoryId,
                critical = critical,
                source = PhraseSource.CUSTOM,
            )
        phrasesFlow.update { it + created }
        return created
    }

    override suspend fun addFamilyWord(
        label: String,
        meaningTa: String,
        meaningEn: String,
        categoryId: String,
    ): Phrase {
        val created =
            Phrase(
                id = PhraseId("family.${nextId++}"),
                textTa = label,
                textEn = label,
                spokenTa = meaningTa,
                spokenEn = meaningEn,
                categoryId = categoryId,
                critical = false,
                source = PhraseSource.FAMILY_WORD,
                familyWordLabel = label,
                active = true,
                hasFamilyVoice = false,
                createdAt = 0L,
                usageCount = 0,
            )
        phrasesFlow.update { it + created }
        return created
    }

    override suspend fun incrementUsage(id: PhraseId) = Unit

    override suspend fun setFamilyVoiceFile(
        id: PhraseId,
        file: String?,
    ) = Unit
}

internal class FakeTakeRepository : TakeRepository {
    private val takes = mutableListOf<Take>()
    private val countFlow = MutableStateFlow(0)
    private var nextTakeId = 1
    var nextAddResult: AddTakeResult? = null

    override suspend fun addTake(newTake: NewTake): AddTakeResult {
        nextAddResult?.let { return it }
        val take =
            Take(
                id = TakeId("take-${nextTakeId++}"),
                phraseId = newTake.phraseId,
                durationMs = newTake.durationMs,
                speechRmsDb = newTake.speechRmsDb,
                origin = newTake.origin,
                createdAt = 0L,
            )
        takes += take
        countFlow.value = takes.size
        return AddTakeResult.Added(take, emptyList())
    }

    override fun observeByPhrase(phraseId: PhraseId): Flow<List<Take>> =
        countFlow.map { takes.filter { it.phraseId == phraseId } }

    override suspend fun listByPhrase(phraseId: PhraseId): List<Take> = takes.filter { it.phraseId == phraseId }

    override suspend fun count(phraseId: PhraseId): Int = takes.count { it.phraseId == phraseId }

    override fun observeTotalCount(): Flow<Int> = countFlow.asStateFlow()

    override suspend fun readAudio(id: TakeId): FileStoreResult<ByteArray> =
        FileStoreResult.Failed(FileStoreError.NOT_FOUND)

    override suspend fun delete(id: TakeId) {
        takes.removeAll { it.id == id }
        countFlow.value = takes.size
    }

    override suspend fun putFeatures(
        id: TakeId,
        features: TakeFeatures,
    ) = Unit

    override suspend fun getFeatures(id: TakeId): TakeFeatures? = null
}

internal class FakeAudioCapture : AudioCapture {
    private val _levels = MutableStateFlow(0f)
    override val levels = _levels.asStateFlow()

    private val _isRecording = MutableStateFlow(false)
    override val isRecording = _isRecording.asStateFlow()

    var stopCount: Int = 0
    var nextResult: CaptureResult = CaptureResult.Captured(syntheticSpeechPcm(), 800, StopReason.USER)

    override suspend fun record(): CaptureResult {
        _isRecording.value = true
        val result = nextResult
        _isRecording.value = false
        return result
    }

    override fun stop() {
        stopCount++
        _isRecording.value = false
    }
}

internal class FakeEncoderProvider(
    private val provider: ExecutionProvider = ExecutionProvider.CPU,
) : EncoderProvider {
    override suspend fun getEncoder(): NeuralEncoder? = null

    override fun currentAccelerator(): AcceleratorInfo = AcceleratorInfo.of(provider)
}
