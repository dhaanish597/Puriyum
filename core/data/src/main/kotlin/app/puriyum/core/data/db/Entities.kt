package app.puriyum.core.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/** Row of `profile`: the single person profile (id is always 1). */
@Entity(tableName = "profile")
internal data class ProfileEntity(
    @PrimaryKey val id: Int = PROFILE_ID,
    val displayName: String?,
    val uiLanguage: String,
    val setupBy: String,
    val consentAt: Long,
    val consentTextVersion: Int,
    val createdAt: Long,
) {
    companion object {
        const val PROFILE_ID = 1
    }
}

/** Row of `category`. */
@Entity(tableName = "category")
internal data class CategoryEntity(
    @PrimaryKey val id: String,
    val nameTa: String,
    val nameEn: String,
    val sortOrder: Int,
)

/** Row of `phrase`. */
@Entity(
    tableName = "phrase",
    foreignKeys = [
        ForeignKey(
            entity = CategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["categoryId"],
        ),
    ],
    indices = [Index("categoryId")],
)
internal data class PhraseEntity(
    @PrimaryKey val id: String,
    val textTa: String,
    val textEn: String,
    val spokenTa: String,
    val spokenEn: String,
    val categoryId: String,
    val critical: Boolean,
    val source: String,
    val familyWordLabel: String?,
    val active: Boolean,
    val familyVoiceFile: String?,
    val createdAt: Long,
    val usageCount: Int,
)

/** Row of `take`. The audio itself is the encrypted file [audioFile]. */
@Entity(
    tableName = "take",
    foreignKeys = [
        ForeignKey(
            entity = PhraseEntity::class,
            parentColumns = ["id"],
            childColumns = ["phraseId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("phraseId")],
)
internal data class TakeEntity(
    @PrimaryKey val id: String,
    val phraseId: String,
    val audioFile: String,
    val durationMs: Int,
    val speechRmsDb: Float,
    val origin: String,
    val createdAt: Long,
)

/** Row of `take_features`: float16 frame sequences and a float32 pooled vector, all little-endian. */
@Entity(
    tableName = "take_features",
    foreignKeys = [
        ForeignKey(
            entity = TakeEntity::class,
            parentColumns = ["id"],
            childColumns = ["takeId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
@Suppress("ArrayInDataClass")
internal data class TakeFeaturesEntity(
    @PrimaryKey val takeId: String,
    val featureVersion: Int,
    val encoderId: String,
    val mfcc: ByteArray,
    val mfccFrames: Int,
    val emb: ByteArray,
    val embFrames: Int,
    val embDim: Int,
    val pooled: ByteArray,
)

/** Row of `voice_model`. Calibration and metrics are JSON owned by `:core:recognition`. */
@Entity(tableName = "voice_model")
@Suppress("ArrayInDataClass")
internal data class VoiceModelEntity(
    @PrimaryKey val version: Int,
    val createdAt: Long,
    val encoderId: String,
    val phraseOrder: String,
    val headWeights: ByteArray,
    val headBias: ByteArray,
    val calibration: String,
    val metrics: String,
    val active: Boolean,
)

/** Row of `phrase_quality`. */
@Entity(tableName = "phrase_quality")
internal data class PhraseQualityEntity(
    @PrimaryKey val phraseId: String,
    val modelVersion: Int,
    val status: String,
    val reason: String?,
    val detail: String?,
)

/** Row of `history_event`. */
@Entity(tableName = "history_event", indices = [Index("at")])
internal data class HistoryEventEntity(
    @PrimaryKey val id: String,
    val at: Long,
    val phraseId: String?,
    val outcome: String,
    val source: String,
    val candidates: String?,
    val latencyMs: Int?,
)

/** Row of `teach_inbox`. */
@Entity(tableName = "teach_inbox")
internal data class TeachInboxEntity(
    @PrimaryKey val id: String,
    val audioFile: String,
    val createdAt: Long,
)
