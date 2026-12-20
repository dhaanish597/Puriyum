package app.puriyum.core.data.usecase

import app.puriyum.core.data.files.FileStoreError
import app.puriyum.core.data.files.FileStoreResult
import app.puriyum.core.data.repo.AddInboxResult
import app.puriyum.core.data.repo.AddTakeResult
import app.puriyum.core.data.repo.NewTake
import app.puriyum.core.data.repo.NewVoiceModel
import app.puriyum.core.data.repo.PhraseQualityRepository
import app.puriyum.core.data.repo.PhraseRepository
import app.puriyum.core.data.repo.TakeFeatures
import app.puriyum.core.data.repo.TakeRepository
import app.puriyum.core.data.repo.TeachInboxItem
import app.puriyum.core.data.repo.TeachInboxRepository
import app.puriyum.core.data.repo.VoiceModelRecord
import app.puriyum.core.data.repo.VoiceModelRepository
import app.puriyum.core.data.seed.SeedPack
import app.puriyum.core.dsp.Wav
import app.puriyum.core.model.AcceleratorInfo
import app.puriyum.core.model.Category
import app.puriyum.core.model.ExecutionProvider
import app.puriyum.core.model.Phrase
import app.puriyum.core.model.PhraseId
import app.puriyum.core.model.PhraseQuality
import app.puriyum.core.model.PhraseSource
import app.puriyum.core.model.Take
import app.puriyum.core.model.TakeId
import app.puriyum.core.model.TakeOrigin
import app.puriyum.core.recognition.EncodedUtterance
import app.puriyum.core.recognition.EncoderInfo
import app.puriyum.core.recognition.NeuralEncoder
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlin.math.PI
import kotlin.math.sin
import kotlin.math.sqrt

internal fun samplePhrase(
    id: String,
    critical: Boolean = false,
    active: Boolean = true,
): Phrase =
    Phrase(
        id = PhraseId(id),
        textTa = "test-$id",
        textEn = "test-$id",
        spokenTa = "test-$id",
        spokenEn = "test-$id",
        categoryId = "needs",
        critical = critical,
        source = PhraseSource.SEED,
        familyWordLabel = null,
        active = active,
        hasFamilyVoice = false,
        createdAt = 0L,
        usageCount = 0,
    )

internal fun toneSignal(
    freqHz: Float,
    durationMs: Int = 500,
    sampleRate: Int = 16_000,
    amplitude: Float = 0.4f,
): FloatArray {
    val count = durationMs * sampleRate / 1_000
    return FloatArray(count) { i ->
        (amplitude * sin(2.0 * PI * freqHz * i / sampleRate)).toFloat()
    }
}

internal fun toneWav(freqHz: Float, durationMs: Int = 500): ByteArray =
    Wav.write(toneSignal(freqHz, durationMs))

internal fun paddedToneSignal(
    freqHz: Float,
    speechMs: Int = 500,
    silenceMs: Int = 200,
    sampleRate: Int = 16_000,
    amplitude: Float = 0.4f,
): FloatArray {
    val silence = silenceMs * sampleRate / 1_000
    val speech = toneSignal(freqHz, speechMs, sampleRate, amplitude)
    return FloatArray(silence + speech.size + silence).also { out ->
        speech.copyInto(out, destinationOffset = silence)
    }
}

internal class FakePhraseRepository(
    initial: List<Phrase> = emptyList(),
) : PhraseRepository {
    private val state = MutableStateFlow(initial)

    override fun observeCategories(): Flow<List<Category>> = MutableStateFlow(emptyList())

    override fun observePhrases(): Flow<List<Phrase>> = state

    override fun observeActivePhrases(): Flow<List<Phrase>> = state.map { list -> list.filter { it.active } }

    override suspend fun get(id: PhraseId): Phrase? = state.value.firstOrNull { it.id == id }

    override suspend fun installSeedPack(pack: SeedPack) = Unit

    override suspend fun selectActive(ids: Set<PhraseId>) {
        state.value = state.value.map { it.copy(active = it.id in ids) }
    }

    override suspend fun addCustomPhrase(
        textTa: String,
        textEn: String,
        categoryId: String,
        critical: Boolean,
    ): Phrase = samplePhrase(textEn, critical).also { state.value = state.value + it }

    override suspend fun addFamilyWord(
        label: String,
        meaningTa: String,
        meaningEn: String,
        categoryId: String,
    ): Phrase = samplePhrase(label).also { state.value = state.value + it }

    override suspend fun incrementUsage(id: PhraseId) = Unit

    override suspend fun setFamilyVoiceFile(
        id: PhraseId,
        file: String?,
    ) = Unit
}

internal class FakeTakeRepository : TakeRepository {
    private val takes = linkedMapOf<TakeId, Take>()
    private val audio = linkedMapOf<TakeId, ByteArray>()
    private val features = linkedMapOf<TakeId, TakeFeatures>()
    private val countFlow = MutableStateFlow(0)
    private var nextId = 1

    var readAudioCalls: Int = 0
    var putFeaturesCalls: Int = 0
    var getFeaturesCalls: Int = 0
    var nextAddResultOverride: AddTakeResult? = null
    var readFailureIds: Set<TakeId> = emptySet()

    val addedTakes: MutableList<NewTake> = mutableListOf()

    override suspend fun addTake(newTake: NewTake): AddTakeResult {
        addedTakes += newTake
        nextAddResultOverride?.let { return it }
        val id = TakeId("take-${nextId++}")
        val take =
            Take(
                id = id,
                phraseId = newTake.phraseId,
                durationMs = newTake.durationMs,
                speechRmsDb = newTake.speechRmsDb,
                origin = newTake.origin,
                createdAt = takes.size.toLong(),
            )
        takes[id] = take
        audio[id] = newTake.wav
        newTake.features?.let { features[id] = it }
        countFlow.value = takes.size
        return AddTakeResult.Added(take, emptyList())
    }

    override fun observeByPhrase(phraseId: PhraseId): Flow<List<Take>> =
        MutableStateFlow(takes.values.filter { it.phraseId == phraseId })

    override suspend fun listByPhrase(phraseId: PhraseId): List<Take> =
        takes.values.filter { it.phraseId == phraseId }

    override suspend fun count(phraseId: PhraseId): Int =
        takes.values.count { it.phraseId == phraseId }

    override fun observeTotalCount(): Flow<Int> = countFlow

    override suspend fun readAudio(id: TakeId): FileStoreResult<ByteArray> {
        readAudioCalls++
        if (id in readFailureIds) return FileStoreResult.Failed(FileStoreError.CORRUPT)
        val bytes = audio[id] ?: return FileStoreResult.Failed(FileStoreError.NOT_FOUND)
        return FileStoreResult.Ok(bytes)
    }

    override suspend fun delete(id: TakeId) {
        takes.remove(id)
        audio.remove(id)
        features.remove(id)
        countFlow.value = takes.size
    }

    override suspend fun putFeatures(
        id: TakeId,
        features: TakeFeatures,
    ) {
        putFeaturesCalls++
        this.features[id] = features
    }

    override suspend fun getFeatures(id: TakeId): TakeFeatures? {
        getFeaturesCalls++
        return features[id]
    }

    fun seedTake(
        id: String,
        phraseId: String,
        wav: ByteArray,
        origin: TakeOrigin = TakeOrigin.ENROL,
        initialFeatures: TakeFeatures? = null,
    ): Take {
        val takeId = TakeId(id)
        val take = Take(takeId, PhraseId(phraseId), 500, -18f, origin, takes.size.toLong())
        takes[takeId] = take
        audio[takeId] = wav
        initialFeatures?.let { features[takeId] = it }
        countFlow.value = takes.size
        return take
    }
}

internal class FakeVoiceModelRepository(
    private val qualityRepository: FakePhraseQualityRepository? = null,
) : VoiceModelRepository {
    private val models = linkedMapOf<Int, VoiceModelRecord>()
    private val active = MutableStateFlow<VoiceModelRecord?>(null)
    private var nextVersion = 1

    var failOnInsert: Boolean = false

    override suspend fun insertNewVersion(model: NewVoiceModel): Int {
        if (failOnInsert) error("db write failed")
        return storeModel(model)
    }

    override suspend fun insertNewVersionWithQuality(
        model: NewVoiceModel,
        quality: List<PhraseQuality>,
    ): Int {
        if (failOnInsert) error("db write failed")
        val version = storeModel(model)
        qualityRepository?.replaceAll(quality.map { it.copy(modelVersion = version) })
        return version
    }

    private fun storeModel(model: NewVoiceModel): Int {
        val version = nextVersion++
        val record =
            VoiceModelRecord(
                version = version,
                createdAt = version * 100L,
                encoderId = model.encoderId,
                phraseOrder = model.phraseOrder,
                headWeights = model.headWeights,
                headBias = model.headBias,
                calibration = model.calibration,
                metrics = model.metrics,
            )
        models[version] = record
        active.value = record
        return version
    }

    override fun observeActive(): Flow<VoiceModelRecord?> = active

    override suspend fun getActive(): VoiceModelRecord? = active.value

    override suspend fun versions(): List<Int> = models.keys.sorted()

    fun setActive(record: VoiceModelRecord) {
        models[record.version] = record
        if (record.version >= nextVersion) nextVersion = record.version + 1
        active.value = record
    }
}

internal class FakePhraseQualityRepository : PhraseQualityRepository {
    private val state = MutableStateFlow<List<PhraseQuality>>(emptyList())

    override suspend fun replaceAll(results: List<PhraseQuality>) {
        state.value = results
    }

    override fun observeAll(): Flow<List<PhraseQuality>> = state

    fun current(): List<PhraseQuality> = state.value
}

internal class FakeTeachInboxRepository : TeachInboxRepository {
    private val items = MutableStateFlow<List<TeachInboxItem>>(emptyList())
    private val audio = linkedMapOf<String, ByteArray>()
    var nextResultOverride: AddInboxResult? = null

    override suspend fun add(wav: ByteArray): AddInboxResult {
        nextResultOverride?.let { return it }
        val item = TeachInboxItem(id = "inbox-${items.value.size + 1}", createdAt = 1000L)
        items.value = items.value + item
        audio[item.id] = wav
        return AddInboxResult.Added(item)
    }

    override fun observeAll(): Flow<List<TeachInboxItem>> = items

    override suspend fun readAudio(id: String): FileStoreResult<ByteArray> =
        audio[id]?.let { FileStoreResult.Ok(it) } ?: FileStoreResult.Failed(FileStoreError.NOT_FOUND)

    override suspend fun delete(id: String) {
        items.value = items.value.filterNot { it.id == id }
        audio.remove(id)
    }

    fun storedBytes(id: String): ByteArray? = audio[id]
}

internal class FakeEncoderProvider(
    private val encoder: NeuralEncoder?,
    private val accelerator: AcceleratorInfo =
        encoder?.info?.accelerator ?: AcceleratorInfo.of(ExecutionProvider.NONE),
) : EncoderProvider {
    override suspend fun getEncoder(): NeuralEncoder? = encoder

    override fun currentAccelerator(): AcceleratorInfo = accelerator
}

/** Deterministic lightweight fake encoder deriving unit-norm embeddings from the input log-mel summary. */
internal class FakeNeuralEncoder(
    id: String = "fake-whisper",
    private val dim: Int = 8,
    provider: ExecutionProvider = ExecutionProvider.XNNPACK,
) : NeuralEncoder {
    override val info: EncoderInfo =
        EncoderInfo(
            id = id,
            dim = dim,
            frameMs = 40,
            accelerator = AcceleratorInfo.of(provider),
        )

    var encodeCalls: Int = 0
    var shouldThrow: Boolean = false
    var returnEmptyFrames: Boolean = false

    override suspend fun encode(logMel: FloatArray, speechSeconds: Float): EncodedUtterance {
        encodeCalls++
        if (shouldThrow) error("encoder failed")
        if (returnEmptyFrames) {
            return EncodedUtterance(emptyArray(), FloatArray(dim * 2))
        }
        val frameCount = 4
        val frames =
            Array(frameCount) { f ->
                val vec = FloatArray(dim)
                val stride = (logMel.size / (dim * frameCount)).coerceAtLeast(1)
                for (d in 0 until dim) {
                    val idx = ((f * dim + d) * stride) % logMel.size
                    vec[d] = logMel[idx]
                }
                normalise(vec)
            }
        val pooled = FloatArray(dim * 2)
        for (d in 0 until dim) {
            val mean = frames.map { it[d] }.average().toFloat()
            val variance = frames.map { (it[d] - mean) * (it[d] - mean) }.average().toFloat()
            pooled[d] = mean
            pooled[dim + d] = sqrt(variance)
        }
        return EncodedUtterance(frames, normalise(pooled))
    }

    private fun normalise(vec: FloatArray): FloatArray {
        val norm = sqrt(vec.sumOf { (it * it).toDouble() }).toFloat()
        if (norm < 1e-6f) {
            vec[0] = 1f
            return vec
        }
        return FloatArray(vec.size) { vec[it] / norm }
    }
}
