package app.puriyum.feature.care

import app.puriyum.core.data.files.FileStoreError
import app.puriyum.core.data.files.FileStoreResult
import app.puriyum.core.data.pin.PinAttempt
import app.puriyum.core.data.pin.PinHasher
import app.puriyum.core.data.repo.AddInboxResult
import app.puriyum.core.data.repo.AddTakeResult
import app.puriyum.core.data.repo.HistoryRepository
import app.puriyum.core.data.repo.NewTake
import app.puriyum.core.data.repo.NewVoiceModel
import app.puriyum.core.data.repo.PhraseQualityRepository
import app.puriyum.core.data.repo.PhraseRepository
import app.puriyum.core.data.repo.Profile
import app.puriyum.core.data.repo.ProfileRepository
import app.puriyum.core.data.repo.TakeFeatures
import app.puriyum.core.data.repo.TakeRepository
import app.puriyum.core.data.repo.TeachInboxItem
import app.puriyum.core.data.repo.TeachInboxRepository
import app.puriyum.core.data.repo.TimeSource
import app.puriyum.core.data.repo.VoiceModelRecord
import app.puriyum.core.data.repo.VoiceModelRepository
import app.puriyum.core.data.seed.SeedPack
import app.puriyum.core.data.settings.AcceleratorChoice
import app.puriyum.core.data.settings.OnboardingStep
import app.puriyum.core.data.settings.Settings
import app.puriyum.core.data.settings.SettingsRepository
import app.puriyum.core.data.usecase.EncoderProvider
import app.puriyum.core.model.AcceleratorInfo
import app.puriyum.core.model.Category
import app.puriyum.core.model.ExecutionProvider
import app.puriyum.core.model.HistoryEvent
import app.puriyum.core.model.Outcome
import app.puriyum.core.model.Phrase
import app.puriyum.core.model.PhraseId
import app.puriyum.core.model.PhraseQuality
import app.puriyum.core.model.PhraseSource
import app.puriyum.core.model.SelectionOrigin
import app.puriyum.core.model.Take
import app.puriyum.core.model.TakeId
import app.puriyum.core.model.UiLanguage
import app.puriyum.core.model.VoiceOutput
import app.puriyum.core.recognition.NeuralEncoder
import app.puriyum.core.recognition.SpeakAuthorization
import app.puriyum.core.speech.CaptionAvailability
import app.puriyum.core.speech.CaptionEngine
import app.puriyum.core.speech.CaptionUpdate
import app.puriyum.core.speech.SpeechEvent
import app.puriyum.core.speech.SpeechOutput
import app.puriyum.core.speech.TtsStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.rules.TestWatcher
import org.junit.runner.Description
import java.util.Locale

internal data object FakeClick : SelectionOrigin

@OptIn(ExperimentalCoroutinesApi::class)
class MainDispatcherRule(
    val dispatcher: TestDispatcher = StandardTestDispatcher(),
) : TestWatcher() {
    override fun starting(description: Description) {
        Dispatchers.setMain(dispatcher)
    }

    override fun finished(description: Description) {
        Dispatchers.resetMain()
    }
}

internal class FakeTimeSource(
    var now: Long = 1_700_000_000_000L,
) : TimeSource {
    override fun nowMillis(): Long = now
}

internal class FakeSettingsRepository(
    initial: Settings = Settings(),
) : SettingsRepository {
    val flow = MutableStateFlow(initial)
    override val settings: Flow<Settings> = flow

    override suspend fun setOnboardingStep(step: OnboardingStep) {
        flow.update { it.copy(onboardingStep = step) }
    }

    override suspend fun setUiLanguage(language: UiLanguage) {
        flow.update { it.copy(uiLanguage = language) }
    }

    override suspend fun setVoiceOutput(output: VoiceOutput) {
        flow.update { it.copy(voiceOutput = output) }
    }

    override suspend fun setSpeechRate(rate: Float) {
        flow.update { it.copy(speechRate = rate.coerceIn(Settings.MIN_SPEECH_RATE, Settings.MAX_SPEECH_RATE)) }
    }

    override suspend fun setDwellEnabled(enabled: Boolean) {
        flow.update { it.copy(dwellEnabled = enabled) }
    }

    override suspend fun setDwellMs(millis: Int) {
        flow.update { it.copy(dwellMs = millis.coerceIn(Settings.MIN_DWELL_MS, Settings.MAX_DWELL_MS)) }
    }

    override suspend fun setHistoryAutoDelete(enabled: Boolean) {
        flow.update { it.copy(historyAutoDelete = enabled) }
    }

    override suspend fun setNnapiAllowed(allowed: Boolean) {
        flow.update { it.copy(nnapiAllowed = allowed) }
    }

    override suspend fun setAcceleratorChoice(choice: AcceleratorChoice?) {
        flow.update { it.copy(acceleratorChoice = choice) }
    }

    override suspend fun setCaregiverPin(
        hash: String,
        salt: String,
    ) {
        flow.update { it.copy(caregiverPinHash = hash, caregiverPinSalt = salt, pinFailCount = 0, pinLockedUntil = 0L) }
    }

    override suspend fun setPinState(
        failCount: Int,
        lockedUntil: Long,
    ) {
        flow.update { it.copy(pinFailCount = failCount, pinLockedUntil = lockedUntil) }
    }

    override suspend fun clear() {
        flow.value = Settings()
    }
}

internal class FakeProfileRepository(
    initial: Profile? = null,
) : ProfileRepository {
    val flow = MutableStateFlow(initial)

    override fun observe(): Flow<Profile?> = flow

    override suspend fun get(): Profile? = flow.value

    override suspend fun save(profile: Profile) {
        flow.value = profile
    }
}

internal class FakePhraseRepository(
    initial: List<Phrase> = emptyList(),
) : PhraseRepository {
    val flow = MutableStateFlow(initial)

    override fun observeCategories(): Flow<List<Category>> = flowOf(emptyList())

    override fun observePhrases(): Flow<List<Phrase>> = flow

    override fun observeActivePhrases(): Flow<List<Phrase>> = flow.map { list -> list.filter { it.active } }

    override suspend fun get(id: PhraseId): Phrase? = flow.value.firstOrNull { it.id == id }

    override suspend fun installSeedPack(pack: SeedPack) = Unit

    override suspend fun selectActive(ids: Set<PhraseId>) {
        flow.update { list -> list.map { it.copy(active = it.id in ids) } }
    }

    override suspend fun addCustomPhrase(
        textTa: String,
        textEn: String,
        categoryId: String,
        critical: Boolean,
    ): Phrase {
        val created =
            Phrase(
                id = PhraseId("c_${flow.value.size}"),
                textTa = textTa,
                textEn = textEn,
                spokenTa = textTa,
                spokenEn = textEn,
                categoryId = categoryId,
                critical = critical,
                source = PhraseSource.CUSTOM,
                familyWordLabel = null,
                active = true,
                hasFamilyVoice = false,
                createdAt = 0L,
                usageCount = 0,
            )
        flow.update { it + created }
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
                id = PhraseId("f_${flow.value.size}"),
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
        flow.update { it + created }
        return created
    }

    override suspend fun incrementUsage(id: PhraseId) = Unit

    override suspend fun setFamilyVoiceFile(
        id: PhraseId,
        file: String?,
    ) = Unit
}

internal class FakePhraseQualityRepository(
    initial: List<PhraseQuality> = emptyList(),
) : PhraseQualityRepository {
    val flow = MutableStateFlow(initial)

    override suspend fun replaceAll(results: List<PhraseQuality>) {
        flow.value = results
    }

    override fun observeAll(): Flow<List<PhraseQuality>> = flow
}

internal class FakeHistoryRepository(
    initial: List<HistoryEvent> = emptyList(),
) : HistoryRepository {
    val events = MutableStateFlow(initial)
    var lastDeletedCutoff: Long? = null

    override suspend fun record(event: HistoryEvent) {
        events.update { it + event }
    }

    override fun observeBetween(
        fromMillis: Long,
        toMillis: Long,
    ): Flow<List<HistoryEvent>> =
        events.map { list -> list.filter { it.at in fromMillis until toMillis }.sortedByDescending { it.at } }

    override suspend fun listBetween(
        fromMillis: Long,
        toMillis: Long,
    ): List<HistoryEvent> = events.value.filter { it.at in fromMillis until toMillis }.sortedByDescending { it.at }

    override suspend fun spokenTimesBetween(
        fromMillis: Long,
        toMillis: Long,
    ): List<Long> =
        events.value
            .filter { it.at in fromMillis until toMillis && it.outcome != Outcome.STAYED_QUIET }
            .map { it.at }

    override suspend fun deleteOlderThan(cutoffMillis: Long): Int {
        lastDeletedCutoff = cutoffMillis
        val before = events.value.size
        events.update { list -> list.filter { it.at >= cutoffMillis } }
        return before - events.value.size
    }

    override suspend fun deleteAll() {
        events.value = emptyList()
    }
}

internal class FakeTeachInboxRepository(
    initial: List<TeachInboxItem> = emptyList(),
) : TeachInboxRepository {
    val items = MutableStateFlow(initial)

    override suspend fun add(wav: ByteArray): AddInboxResult = AddInboxResult.LowStorage

    override fun observeAll(): Flow<List<TeachInboxItem>> = items

    override suspend fun readAudio(id: String): FileStoreResult<ByteArray> =
        FileStoreResult.Failed(FileStoreError.NOT_FOUND)

    override suspend fun delete(id: String) {
        items.update { list -> list.filterNot { it.id == id } }
    }
}

internal class FakeTakeRepository(
    initialCount: Int = 0,
) : TakeRepository {
    val countFlow = MutableStateFlow(initialCount)

    override suspend fun addTake(newTake: NewTake): AddTakeResult = AddTakeResult.LowStorage

    override fun observeByPhrase(phraseId: PhraseId): Flow<List<Take>> = flowOf(emptyList())

    override suspend fun listByPhrase(phraseId: PhraseId): List<Take> = emptyList()

    override suspend fun count(phraseId: PhraseId): Int = 0

    override fun observeTotalCount(): Flow<Int> = countFlow

    override suspend fun readAudio(id: TakeId): FileStoreResult<ByteArray> =
        FileStoreResult.Failed(FileStoreError.NOT_FOUND)

    override suspend fun delete(id: TakeId) = Unit

    override suspend fun putFeatures(
        id: TakeId,
        features: TakeFeatures,
    ) = Unit

    override suspend fun getFeatures(id: TakeId): TakeFeatures? = null
}

internal class FakeVoiceModelRepository(
    initial: VoiceModelRecord? = null,
) : VoiceModelRepository {
    val active = MutableStateFlow(initial)

    override suspend fun insertNewVersion(model: NewVoiceModel): Int = 1

    override suspend fun insertNewVersionWithQuality(
        model: NewVoiceModel,
        quality: List<PhraseQuality>,
    ): Int = 1

    override fun observeActive(): Flow<VoiceModelRecord?> = active

    override suspend fun getActive(): VoiceModelRecord? = active.value

    override suspend fun versions(): List<Int> = listOfNotNull(active.value?.version)
}

internal class FakeEncoderProvider(
    private val info: AcceleratorInfo = AcceleratorInfo.of(ExecutionProvider.XNNPACK),
) : EncoderProvider {
    override suspend fun getEncoder(): NeuralEncoder? = null

    override fun currentAccelerator(): AcceleratorInfo = info
}

internal class FakeCaptionEngine(
    initial: CaptionAvailability = CaptionAvailability.READY,
) : CaptionEngine {
    override val availability: StateFlow<CaptionAvailability> = MutableStateFlow(initial)

    override fun start(language: Locale): Flow<CaptionUpdate> = emptyFlow()

    override fun stop() = Unit

    override suspend fun triggerModelDownload(): Boolean = false
}

internal class FakeSpeechOutput(
    initial: TtsStatus = TtsStatus.READY,
) : SpeechOutput {
    val spoken: MutableList<SpeakAuthorization> = mutableListOf()
    override val ttsStatus: StateFlow<TtsStatus> = MutableStateFlow(initial)

    override fun speak(authorization: SpeakAuthorization): Flow<SpeechEvent> {
        spoken += authorization
        return flowOf(SpeechEvent.Started, SpeechEvent.Done)
    }

    override fun stop() = Unit

    override fun warmUp() = Unit
}

internal class FakePinVerifier(
    private val settings: FakeSettingsRepository,
    private val time: FakeTimeSource,
) : CaregiverPinVerifier {
    var storedPin: String? = null
    private var failCount = 0
    private var lockedUntil = 0L

    override suspend fun setPin(pin: String): Boolean {
        if (pin.length != PinHasher.PIN_LENGTH || !pin.all { it in '0'..'9' }) return false
        storedPin = pin
        settings.setCaregiverPin("hash", "salt")
        return true
    }

    override suspend fun attempt(pin: String): PinAttempt {
        val now = time.nowMillis()
        if (storedPin == null) return PinAttempt.NotSet
        if (now < lockedUntil) return PinAttempt.Locked(lockedUntil - now)
        return if (pin == storedPin) {
            failCount = 0
            lockedUntil = 0L
            settings.setPinState(0, 0L)
            PinAttempt.Success
        } else {
            failCount += 1
            val lock =
                if (failCount >= PinHasher.LOCKOUT_AFTER_FAILURES) PinHasher.BASE_LOCKOUT_MS else 0L
            if (lock > 0L) lockedUntil = now + lock
            settings.setPinState(failCount, lockedUntil)
            PinAttempt.Wrong(failCount, lock)
        }
    }
}

internal fun samplePhrase(
    id: String,
    textTa: String,
    textEn: String,
    critical: Boolean = false,
): Phrase =
    Phrase(
        id = PhraseId(id),
        textTa = textTa,
        textEn = textEn,
        spokenTa = textTa,
        spokenEn = textEn,
        categoryId = "health",
        critical = critical,
        source = PhraseSource.SEED,
        familyWordLabel = null,
        active = true,
        hasFamilyVoice = false,
        createdAt = 1L,
        usageCount = 0,
    )
