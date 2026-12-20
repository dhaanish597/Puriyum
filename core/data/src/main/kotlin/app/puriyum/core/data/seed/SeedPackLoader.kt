package app.puriyum.core.data.seed

import android.content.Context
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.io.IOException

/** Result of reading the seed pack. */
public sealed interface SeedPackResult {
    /** The pack parsed and passed validation. */
    public data class Loaded(
        val pack: SeedPack,
    ) : SeedPackResult

    /** The pack could not be used; [problems] lists what is wrong, in plain English. */
    public data class Invalid(
        val problems: List<String>,
    ) : SeedPackResult
}

/** Parses and validates the seed pack. */
public object SeedPackLoader {
    /** Asset path of the pack. */
    public const val ASSET_PATH: String = "phrases/seed_ta_v1.json"

    /** Expected pack format version. */
    public const val EXPECTED_VERSION: Int = 1

    /** Expected pack language tag. */
    public const val EXPECTED_LANGUAGE: String = "ta"

    /** Number of seed categories (section 8). */
    public const val EXPECTED_CATEGORIES: Int = 6

    /** Number of seed phrases (section 8). */
    public const val EXPECTED_PHRASES: Int = 37

    /**
     * Number of default phrases. Section 8 says 20, but its table marks 21 phrases as default; the table is the
     * more detailed statement and is followed (decision D-014).
     */
    public const val EXPECTED_DEFAULTS: Int = 21

    private val json = Json { ignoreUnknownKeys = false }

    /** Reads the pack from the app assets. */
    public fun load(context: Context): SeedPackResult =
        try {
            parse(
                context.assets
                    .open(ASSET_PATH)
                    .bufferedReader(Charsets.UTF_8)
                    .use { it.readText() },
            )
        } catch (e: IOException) {
            SeedPackResult.Invalid(listOf("Seed pack asset could not be read: ${e.message}"))
        }

    /** Parses [text] and validates it: unique ids, existing categories, expected counts. */
    public fun parse(text: String): SeedPackResult {
        val pack =
            try {
                json.decodeFromString<SeedPack>(text)
            } catch (e: SerializationException) {
                return SeedPackResult.Invalid(listOf("Seed pack is not valid JSON for the schema: ${e.message}"))
            }
        val problems = validate(pack)
        return if (problems.isEmpty()) SeedPackResult.Loaded(pack) else SeedPackResult.Invalid(problems)
    }

    private fun validate(pack: SeedPack): List<String> {
        val problems = mutableListOf<String>()
        if (pack.version != EXPECTED_VERSION) problems += "Expected seed pack version $EXPECTED_VERSION"
        if (pack.language != EXPECTED_LANGUAGE) problems += "Expected seed pack language $EXPECTED_LANGUAGE"
        val categoryIds = pack.categories.map { it.id }
        if (categoryIds.size != categoryIds.toSet().size) problems += "Duplicate category ids"
        val phraseIds = pack.phrases.map { it.id }
        if (phraseIds.size != phraseIds.toSet().size) problems += "Duplicate phrase ids"
        validateLocalizedText(pack, problems)
        pack.phrases
            .filter { it.category !in categoryIds }
            .forEach { problems += "Phrase ${it.id} uses unknown category ${it.category}" }
        if (pack.categories.size != EXPECTED_CATEGORIES) problems += "Expected $EXPECTED_CATEGORIES categories"
        if (pack.phrases.size != EXPECTED_PHRASES) problems += "Expected $EXPECTED_PHRASES phrases"
        if (pack.phrases.count { it.isDefault } != EXPECTED_DEFAULTS) problems += "Expected $EXPECTED_DEFAULTS defaults"
        return problems
    }

    private fun validateLocalizedText(
        pack: SeedPack,
        problems: MutableList<String>,
    ) {
        pack.categories
            .filter { it.id.isBlank() || it.ta.isBlank() || it.en.isBlank() }
            .forEach { problems += "Category ${it.id} has blank id, ta, or en text" }
        pack.phrases
            .filter { it.id.isBlank() || it.ta.isBlank() || it.en.isBlank() }
            .forEach { problems += "Phrase ${it.id} has blank id, ta, or en text" }
    }
}
