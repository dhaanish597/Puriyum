package app.puriyum.core.data

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import app.puriyum.core.data.db.PuriyumDatabase
import app.puriyum.core.data.files.EncryptedFileStore
import app.puriyum.core.data.files.FileStoreError
import app.puriyum.core.data.files.FileStoreResult
import app.puriyum.core.data.files.StoreDirectory
import app.puriyum.core.data.repo.AddInboxResult
import app.puriyum.core.data.repo.AddTakeResult
import app.puriyum.core.data.repo.NewTake
import app.puriyum.core.data.repo.NewVoiceModel
import app.puriyum.core.data.repo.Profile
import app.puriyum.core.data.repo.RoomHistoryRepository
import app.puriyum.core.data.repo.RoomPhraseQualityRepository
import app.puriyum.core.data.repo.RoomPhraseRepository
import app.puriyum.core.data.repo.RoomProfileRepository
import app.puriyum.core.data.repo.RoomTakeRepository
import app.puriyum.core.data.repo.RoomTeachInboxRepository
import app.puriyum.core.data.repo.RoomVoiceModelRepository
import app.puriyum.core.data.repo.TakeFeatures
import app.puriyum.core.data.repo.TakeRepository
import app.puriyum.core.data.repo.TimeSource
import app.puriyum.core.data.seed.SeedPackLoader
import app.puriyum.core.data.seed.SeedPackResult
import app.puriyum.core.data.storage.StorageCheck
import app.puriyum.core.data.testing.InMemoryKeyManager
import app.puriyum.core.model.Candidate
import app.puriyum.core.model.HistoryEvent
import app.puriyum.core.model.Outcome
import app.puriyum.core.model.PhraseId
import app.puriyum.core.model.PhraseQuality
import app.puriyum.core.model.PhraseQualityStatus
import app.puriyum.core.model.SetupBy
import app.puriyum.core.model.Source
import app.puriyum.core.model.TakeOrigin
import app.puriyum.core.model.UiLanguage
import app.puriyum.core.model.WeakReason
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

@RunWith(RobolectricTestRunner::class)
class PuriyumDatabaseTest {
    @get:Rule
    val temp = TemporaryFolder()

    private lateinit var db: PuriyumDatabase
    private lateinit var filesRoot: File
    private lateinit var fileStore: EncryptedFileStore
    private var now = 1_000L
    private val clock = TimeSource { now++ }

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        // Per source of truth 25.1: Robolectric tests use the unencrypted framework SQLite factory.
        db =
            Room
                .inMemoryDatabaseBuilder(context, PuriyumDatabase::class.java)
                .openHelperFactory(FrameworkSQLiteOpenHelperFactory())
                .allowMainThreadQueries()
                .build()
        filesRoot = temp.newFolder("files")
        fileStore = EncryptedFileStore(filesRoot, InMemoryKeyManager())
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun profileSeedPackAndPhrasesRoundTrip() =
        runTest {
            val profileRepo = RoomProfileRepository(db.profileDao())
            val profile = Profile("Amma", UiLanguage.TA, SetupBy.FAMILY, 500L, 1, 500L)
            profileRepo.save(profile)
            assertThat(profileRepo.get()).isEqualTo(profile)

            val phraseRepo = RoomPhraseRepository(db, clock)
            val asset = File("src/main/assets/${SeedPackLoader.ASSET_PATH}").readText(Charsets.UTF_8)
            val pack = (SeedPackLoader.parse(asset) as SeedPackResult.Loaded).pack
            phraseRepo.installSeedPack(pack)
            assertThat(phraseRepo.observePhrases().first()).hasSize(SeedPackLoader.EXPECTED_PHRASES)
            assertThat(phraseRepo.observeActivePhrases().first()).hasSize(SeedPackLoader.EXPECTED_DEFAULTS)

            phraseRepo.selectActive(setOf(PhraseId("needs.water")))
            assertThat(phraseRepo.observeActivePhrases().first().map { it.id })
                .containsExactly(PhraseId("needs.water"))
        }

    @Test
    fun takeCapDropsOldestConfirmedUseTakesAndRemovesTheirAudioFiles() =
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val phraseRepo = RoomPhraseRepository(db, clock)
            installMinimalSeed(phraseRepo)
            val takeRepo =
                RoomTakeRepository(db, fileStore, StorageCheck { Long.MAX_VALUE }, clock, dispatcher)
            val phraseId = PhraseId("needs.water")

            val enrolIds =
                (1..3).map {
                    val take = newTake(phraseId, TakeOrigin.ENROL, byteArrayOf(it.toByte()))
                    (takeRepo.addTake(take) as AddTakeResult.Added).take.id
                }
            val confirmedIds =
                (1..5).map {
                    (
                        takeRepo.addTake(
                            newTake(phraseId, TakeOrigin.CONFIRMED_USE, byteArrayOf((it + 10).toByte())),
                        ) as AddTakeResult.Added
                    ).take.id
                }
            assertThat(takeRepo.count(phraseId)).isEqualTo(TakeRepository.MAX_TAKES_PER_PHRASE)

            val ninth =
                takeRepo.addTake(
                    newTake(phraseId, TakeOrigin.CONFIRMED_USE, byteArrayOf(99)),
                ) as AddTakeResult.Added

            assertThat(takeRepo.count(phraseId)).isEqualTo(TakeRepository.MAX_TAKES_PER_PHRASE)
            assertThat(ninth.droppedTakeIds).containsExactly(confirmedIds.first())
            val remainingIds = takeRepo.listByPhrase(phraseId).map { it.id }
            assertThat(remainingIds).containsAtLeastElementsIn(enrolIds)
            assertThat(remainingIds).doesNotContain(confirmedIds.first())
            assertThat(takeRepo.readAudio(confirmedIds.first()))
                .isEqualTo(FileStoreResult.Failed(FileStoreError.NOT_FOUND))
            assertThat(fileStore.list(StoreDirectory.TAKES)).hasSize(TakeRepository.MAX_TAKES_PER_PHRASE)
        }

    @Test
    fun confirmedUseTakeReturnsCapReachedWhenAllEightTakesAreNonConfirmedUse() =
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val phraseRepo = RoomPhraseRepository(db, clock)
            installMinimalSeed(phraseRepo)
            val takeRepo =
                RoomTakeRepository(db, fileStore, StorageCheck { Long.MAX_VALUE }, clock, dispatcher)
            val phraseId = PhraseId("needs.water")

            val enrolIds =
                (1..TakeRepository.MAX_TAKES_PER_PHRASE).map {
                    val take = newTake(phraseId, TakeOrigin.ENROL, byteArrayOf(it.toByte()))
                    (takeRepo.addTake(take) as AddTakeResult.Added).take.id
                }
            val result = takeRepo.addTake(newTake(phraseId, TakeOrigin.CONFIRMED_USE, byteArrayOf(99)))

            assertThat(result).isEqualTo(AddTakeResult.CapReached)
            assertThat(takeRepo.listByPhrase(phraseId).map { it.id }).containsExactlyElementsIn(enrolIds)
            assertThat(fileStore.list(StoreDirectory.TAKES)).hasSize(TakeRepository.MAX_TAKES_PER_PHRASE)
        }

    @Test
    fun deletingPhraseCascadesTakesAndTakeFeatures() =
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val phraseRepo = RoomPhraseRepository(db, clock)
            installMinimalSeed(phraseRepo)
            val takeRepo =
                RoomTakeRepository(db, fileStore, StorageCheck { Long.MAX_VALUE }, clock, dispatcher)
            val features =
                TakeFeatures(
                    featureVersion = 1,
                    encoderId = "whisper-tiny",
                    mfcc = floatArrayOf(1f, 2f, 3f),
                    mfccFrames = 1,
                    emb = floatArrayOf(0.5f, -0.5f),
                    embFrames = 1,
                    embDim = 2,
                    pooled = floatArrayOf(0.25f, 0.75f),
                )
            val added =
                takeRepo.addTake(
                    newTake(PhraseId("needs.water"), TakeOrigin.ENROL, byteArrayOf(1, 2, 3), features),
                ) as AddTakeResult.Added
            assertThat(takeRepo.getFeatures(added.take.id)).isNotNull()

            db.openHelper.writableDatabase.execSQL("DELETE FROM phrase WHERE id = 'needs.water'")

            assertThat(takeRepo.count(PhraseId("needs.water"))).isEqualTo(0)
            assertThat(takeRepo.getFeatures(added.take.id)).isNull()
        }

    @Test
    fun voiceModelKeepsLatestTwoVersionsAndTracksActive() =
        runTest {
            val repo = RoomVoiceModelRepository(db, clock)
            val v1 = repo.insertNewVersion(sampleModel("enc-1"))
            val v2 = repo.insertNewVersion(sampleModel("enc-2"))
            val v3 = repo.insertNewVersion(sampleModel("enc-3"))

            assertThat(listOf(v1, v2, v3)).containsExactly(1, 2, 3).inOrder()
            assertThat(repo.versions()).containsExactly(2, 3).inOrder()
            assertThat(repo.getActive()?.version).isEqualTo(3)
            assertThat(repo.getActive()?.encoderId).isEqualTo("enc-3")
            assertThat(repo.getActive()?.phraseOrder).containsExactly("needs.water", "health.bp_tablet").inOrder()
        }

    @Test
    fun voiceModelInsertNewVersionWithQualityStampsAssignedVersionAtomically() =
        runTest {
            val repo = RoomVoiceModelRepository(db, clock)
            val qualityRepo = RoomPhraseQualityRepository(db)
            val input =
                listOf(
                    PhraseQuality(PhraseId("needs.water"), 0, PhraseQualityStatus.GOOD, null),
                    PhraseQuality(
                        PhraseId("health.bp_tablet"),
                        0,
                        PhraseQualityStatus.WEAK,
                        WeakReason.TooFewTakes,
                    ),
                )

            val version = repo.insertNewVersionWithQuality(sampleModel("enc-q"), input)

            assertThat(version).isEqualTo(1)
            assertThat(repo.getActive()?.version).isEqualTo(version)
            assertThat(qualityRepo.observeAll().first()).containsExactly(
                PhraseQuality(PhraseId("needs.water"), version, PhraseQualityStatus.GOOD, null),
                PhraseQuality(
                    PhraseId("health.bp_tablet"),
                    version,
                    PhraseQualityStatus.WEAK,
                    WeakReason.TooFewTakes,
                ),
            )
        }

    @Test
    fun phraseQualityRepositoryReplacesAllAndRoundTripsConfusedWith() =
        runTest {
            val qualityRepo = RoomPhraseQualityRepository(db)
            val initial =
                listOf(
                    PhraseQuality(PhraseId("needs.water"), 3, PhraseQualityStatus.GOOD, null),
                    PhraseQuality(
                        PhraseId("health.bp_tablet"),
                        3,
                        PhraseQualityStatus.WEAK,
                        WeakReason.ConfusedWith(PhraseId("health.sugar_tablet")),
                    ),
                )
            qualityRepo.replaceAll(initial)
            assertThat(qualityRepo.observeAll().first()).containsExactlyElementsIn(initial)

            val replacement =
                listOf(
                    PhraseQuality(
                        PhraseId("health.bp_tablet"),
                        4,
                        PhraseQualityStatus.WEAK,
                        WeakReason.ConfusedWith(PhraseId("needs.water")),
                    ),
                )
            qualityRepo.replaceAll(replacement)
            assertThat(qualityRepo.observeAll().first()).containsExactlyElementsIn(replacement)
        }

    @Test
    fun historyRepositoryRecordsQueriesAndPrunes() =
        runTest {
            val historyRepo = RoomHistoryRepository(db.historyDao())
            val event1 =
                HistoryEvent(
                    id = "e1",
                    at = 100L,
                    phraseId = PhraseId("needs.water"),
                    outcome = Outcome.SPOKEN,
                    source = Source.VOICE,
                    candidates = listOf(Candidate(PhraseId("needs.water"), 0.91f, 0.2f, 0.4f)),
                    latencyMs = 420,
                )
            val event2 =
                HistoryEvent(
                    id = "e2",
                    at = 200L,
                    phraseId = null,
                    outcome = Outcome.STAYED_QUIET,
                    source = Source.VOICE,
                    candidates = emptyList(),
                    latencyMs = 380,
                )
            historyRepo.record(event1)
            historyRepo.record(event2)
            assertThat(historyRepo.listBetween(0L, 300L)).containsExactly(event2, event1).inOrder()
            assertThat(historyRepo.spokenTimesBetween(0L, 300L)).containsExactly(100L)
            assertThat(historyRepo.deleteOlderThan(150L)).isEqualTo(1)
            assertThat(historyRepo.listBetween(0L, 300L)).containsExactly(event2)
        }

    @Test
    fun teachInboxRepositoryStoresReadsAndDeletesEncryptedAudio() =
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val inboxRepo =
                RoomTeachInboxRepository(
                    db.teachInboxDao(),
                    fileStore,
                    StorageCheck { Long.MAX_VALUE },
                    clock,
                    dispatcher,
                )
            val wav = byteArrayOf(10, 20, 30, 40)
            val added = inboxRepo.add(wav) as AddInboxResult.Added
            assertThat(inboxRepo.observeAll().first()).containsExactly(added.item)
            assertThat((inboxRepo.readAudio(added.item.id) as FileStoreResult.Ok).value).isEqualTo(wav)
            inboxRepo.delete(added.item.id)
            assertThat(inboxRepo.observeAll().first()).isEmpty()
            assertThat(inboxRepo.readAudio(added.item.id))
                .isEqualTo(FileStoreResult.Failed(FileStoreError.NOT_FOUND))
        }

    private suspend fun installMinimalSeed(phraseRepo: RoomPhraseRepository) {
        val asset = File("src/main/assets/${SeedPackLoader.ASSET_PATH}").readText(Charsets.UTF_8)
        val pack = (SeedPackLoader.parse(asset) as SeedPackResult.Loaded).pack
        phraseRepo.installSeedPack(pack)
    }

    private fun newTake(
        phraseId: PhraseId,
        origin: TakeOrigin,
        wav: ByteArray,
        features: TakeFeatures? = null,
    ): NewTake = NewTake(phraseId, origin, wav, durationMs = 1200, speechRmsDb = -18f, features = features)

    private fun sampleModel(encoderId: String): NewVoiceModel =
        NewVoiceModel(
            encoderId = encoderId,
            phraseOrder = listOf("needs.water", "health.bp_tablet"),
            headWeights = floatArrayOf(0.1f, 0.2f, 0.3f, 0.4f),
            headBias = floatArrayOf(0.01f, -0.02f),
            calibration = """{"temp":1.0}""",
            metrics = """{"top1":0.95}""",
        )
}
