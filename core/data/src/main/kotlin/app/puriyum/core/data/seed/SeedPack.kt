package app.puriyum.core.data.seed

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * The shipped phrase pack (source of truth section 8), read from `assets/phrases/seed_ta_v1.json`.
 *
 * @property version Pack format version.
 * @property language Language of the pack, "ta".
 * @property categories Board categories.
 * @property phrases All seed phrases.
 */
@Serializable
public data class SeedPack(
    val version: Int,
    val language: String,
    val categories: List<SeedCategory>,
    val phrases: List<SeedPhrase>,
)

/**
 * A seed category.
 *
 * @property id Stable id.
 * @property ta Tamil name.
 * @property en English name.
 * @property order Position on the board, ascending.
 */
@Serializable
public data class SeedCategory(
    val id: String,
    val ta: String,
    val en: String,
    val order: Int,
)

/**
 * A seed phrase.
 *
 * @property id Stable id such as `health.bp_tablet`.
 * @property category Id of the owning category.
 * @property ta Tamil text.
 * @property en English text.
 * @property critical True for medicine, pain and emergency phrases (INV-02).
 * @property isDefault True when the phrase is in the default active set.
 */
@Serializable
public data class SeedPhrase(
    val id: String,
    val category: String,
    val ta: String,
    val en: String,
    val critical: Boolean,
    @SerialName("default") val isDefault: Boolean,
)
