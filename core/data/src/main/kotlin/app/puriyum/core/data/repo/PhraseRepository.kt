package app.puriyum.core.data.repo

import androidx.room.withTransaction
import app.puriyum.core.data.db.CategoryEntity
import app.puriyum.core.data.db.PhraseEntity
import app.puriyum.core.data.db.PuriyumDatabase
import app.puriyum.core.data.seed.SeedPack
import app.puriyum.core.model.Category
import app.puriyum.core.model.Phrase
import app.puriyum.core.model.PhraseId
import app.puriyum.core.model.PhraseSource
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID
import javax.inject.Inject

/** Categories and phrases: the board content. */
@Suppress("TooManyFunctions")
public interface PhraseRepository {
    /** All categories in board order. */
    public fun observeCategories(): Flow<List<Category>>

    /** Every phrase, active or not. */
    public fun observePhrases(): Flow<List<Phrase>>

    /** Only the phrases the person has chosen to use. */
    public fun observeActivePhrases(): Flow<List<Phrase>>

    /** Returns one phrase, or null. */
    public suspend fun get(id: PhraseId): Phrase?

    /**
     * Installs the seed pack. Existing rows are kept untouched, so calling this again never overwrites the
     * person's choices. Seed phrases start active when the pack marks them as default.
     */
    public suspend fun installSeedPack(pack: SeedPack)

    /** Makes exactly the phrases in [ids] active and all others inactive, in one transaction. */
    public suspend fun selectActive(ids: Set<PhraseId>)

    /** Adds a custom phrase whose spoken text equals its shown text. Returns it. */
    public suspend fun addCustomPhrase(
        textTa: String,
        textEn: String,
        categoryId: String,
        critical: Boolean,
    ): Phrase

    /**
     * Adds a family-only word. [label] is what is shown; [meaningTa] and [meaningEn] are what text to speech
     * says, never the person's own word (source of truth section 15).
     */
    public suspend fun addFamilyWord(
        label: String,
        meaningTa: String,
        meaningEn: String,
        categoryId: String,
    ): Phrase

    /** Counts one more use of the phrase. */
    public suspend fun incrementUsage(id: PhraseId)

    /** Records the family voice file name of a phrase, or clears it with null. */
    public suspend fun setFamilyVoiceFile(
        id: PhraseId,
        file: String?,
    )

    /** Returns the stored family voice file name for [id], or null if none is set. */
    public suspend fun familyVoiceFile(id: PhraseId): String? = null
}

internal class RoomPhraseRepository
    @Inject
    constructor(
        private val db: PuriyumDatabase,
        private val time: TimeSource,
    ) : PhraseRepository {
        private val categories get() = db.categoryDao()
        private val phrases get() = db.phraseDao()

        override fun observeCategories(): Flow<List<Category>> =
            categories.observeAll().map { rows -> rows.map { Category(it.id, it.nameTa, it.nameEn, it.sortOrder) } }

        override fun observePhrases(): Flow<List<Phrase>> =
            phrases.observeAll().map { rows -> rows.map { it.toModel() } }

        override fun observeActivePhrases(): Flow<List<Phrase>> =
            phrases.observeActive().map { rows -> rows.map { it.toModel() } }

        override suspend fun get(id: PhraseId): Phrase? = phrases.get(id.value)?.toModel()

        override suspend fun installSeedPack(pack: SeedPack) {
            val now = time.nowMillis()
            db.withTransaction {
                categories.insertAllIgnoring(pack.categories.map { CategoryEntity(it.id, it.ta, it.en, it.order) })
                phrases.insertAllIgnoring(
                    pack.phrases.map {
                        PhraseEntity(
                            id = it.id,
                            textTa = it.ta,
                            textEn = it.en,
                            spokenTa = it.ta,
                            spokenEn = it.en,
                            categoryId = it.category,
                            critical = it.critical,
                            source = PhraseSource.SEED.name,
                            familyWordLabel = null,
                            active = it.isDefault,
                            familyVoiceFile = null,
                            createdAt = now,
                            usageCount = 0,
                        )
                    },
                )
            }
        }

        override suspend fun selectActive(ids: Set<PhraseId>) {
            db.withTransaction {
                phrases.deactivateAll()
                if (ids.isNotEmpty()) phrases.activate(ids.map { it.value })
            }
        }

        override suspend fun addCustomPhrase(
            textTa: String,
            textEn: String,
            categoryId: String,
            critical: Boolean,
        ): Phrase =
            insertNew(textTa, textEn, textTa, textEn, categoryId, critical, PhraseSource.CUSTOM, null)

        override suspend fun addFamilyWord(
            label: String,
            meaningTa: String,
            meaningEn: String,
            categoryId: String,
        ): Phrase = insertNew(label, label, meaningTa, meaningEn, categoryId, false, PhraseSource.FAMILY_WORD, label)

        override suspend fun incrementUsage(id: PhraseId) = phrases.incrementUsage(id.value)

        override suspend fun setFamilyVoiceFile(
            id: PhraseId,
            file: String?,
        ) = phrases.setFamilyVoiceFile(id.value, file)

        override suspend fun familyVoiceFile(id: PhraseId): String? = phrases.get(id.value)?.familyVoiceFile

        @Suppress("LongParameterList")
        private suspend fun insertNew(
            textTa: String,
            textEn: String,
            spokenTa: String,
            spokenEn: String,
            categoryId: String,
            critical: Boolean,
            source: PhraseSource,
            familyWordLabel: String?,
        ): Phrase {
            val entity =
                PhraseEntity(
                    id = UUID.randomUUID().toString(),
                    textTa = textTa,
                    textEn = textEn,
                    spokenTa = spokenTa,
                    spokenEn = spokenEn,
                    categoryId = categoryId,
                    critical = critical,
                    source = source.name,
                    familyWordLabel = familyWordLabel,
                    active = true,
                    familyVoiceFile = null,
                    createdAt = time.nowMillis(),
                    usageCount = 0,
                )
            phrases.insert(entity)
            return entity.toModel()
        }
    }

internal fun PhraseEntity.toModel(): Phrase =
    Phrase(
        id = PhraseId(id),
        textTa = textTa,
        textEn = textEn,
        spokenTa = spokenTa,
        spokenEn = spokenEn,
        categoryId = categoryId,
        critical = critical,
        source = PhraseSource.entries.firstOrNull { it.name == source } ?: PhraseSource.CUSTOM,
        familyWordLabel = familyWordLabel,
        active = active,
        hasFamilyVoice = familyVoiceFile != null,
        createdAt = createdAt,
        usageCount = usageCount,
    )
