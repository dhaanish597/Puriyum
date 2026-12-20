package app.puriyum.core.data

import app.puriyum.core.data.seed.SeedPackLoader
import app.puriyum.core.data.seed.SeedPackResult
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.io.File

class SeedPackLoaderTest {
    @Test
    fun realSeedAssetParsesWithExpectedCountsUniqueIdsAndCriticalFlags() {
        val assetFile = File("src/main/assets/${SeedPackLoader.ASSET_PATH}")
        assertThat(assetFile.isFile).isTrue()

        val result = SeedPackLoader.parse(assetFile.readText(Charsets.UTF_8)) as SeedPackResult.Loaded
        val pack = result.pack

        assertThat(pack.categories.size).isEqualTo(SeedPackLoader.EXPECTED_CATEGORIES)
        assertThat(pack.phrases.size).isEqualTo(SeedPackLoader.EXPECTED_PHRASES)
        assertThat(pack.phrases.count { it.isDefault }).isEqualTo(SeedPackLoader.EXPECTED_DEFAULTS)

        val categoryIds = pack.categories.map { it.id }.toSet()
        assertThat(categoryIds.size).isEqualTo(pack.categories.size)
        assertThat(
            pack.phrases
                .map { it.id }
                .toSet()
                .size,
        ).isEqualTo(pack.phrases.size)
        assertThat(pack.phrases.all { it.category in categoryIds }).isTrue()
        assertThat(pack.phrases.all { it.ta.isNotBlank() && it.en.isNotBlank() }).isTrue()

        // INV-02: health and emergency phrases are marked critical.
        val healthAndEmergency = pack.phrases.filter { it.category == "health" || it.category == "emergency" }
        assertThat(healthAndEmergency).isNotEmpty()
        assertThat(healthAndEmergency.all { it.critical }).isTrue()
    }

    @Test
    fun invalidJsonReturnsInvalidResult() {
        val result = SeedPackLoader.parse("{ not valid json")
        assertThat(result).isInstanceOf(SeedPackResult.Invalid::class.java)
    }

    @Test
    fun wrongCountsAndDuplicateIdsAreReported() {
        val text =
            """
            {
              "version": 1,
              "language": "ta",
              "categories": [{"id": "a", "ta": "அ", "en": "A", "order": 1}],
              "phrases": [
                {"id": "p1", "category": "a", "ta": "ஒ", "en": "One", "critical": false, "default": true},
                {"id": "p1", "category": "missing", "ta": "இ", "en": "Two", "critical": false, "default": false}
              ]
            }
            """.trimIndent()
        val result = SeedPackLoader.parse(text) as SeedPackResult.Invalid
        assertThat(result.problems).isNotEmpty()
        assertThat(result.problems.any { it.contains("Duplicate phrase ids") }).isTrue()
        assertThat(result.problems.any { it.contains("unknown category missing") }).isTrue()
    }

    @Test
    fun wrongVersionLanguageAndBlankTextAreReported() {
        val text =
            """
            {
              "version": 2,
              "language": "en",
              "categories": [{"id": "a", "ta": " ", "en": "A", "order": 1}],
              "phrases": [
                {"id": "p1", "category": "a", "ta": "ஒ", "en": "", "critical": false, "default": true}
              ]
            }
            """.trimIndent()
        val result = SeedPackLoader.parse(text) as SeedPackResult.Invalid
        assertThat(result.problems.any { it.contains("version") }).isTrue()
        assertThat(result.problems.any { it.contains("language") }).isTrue()
        assertThat(result.problems.any { it.contains("Category a has blank") }).isTrue()
        assertThat(result.problems.any { it.contains("Phrase p1 has blank") }).isTrue()
    }
}
