package app.puriyum.core.designsystem

import app.puriyum.core.designsystem.components.phraseGlyph
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PhraseGlyphTest {
    @Test
    fun `glyph is the first Tamil letter with its vowel sign`() {
        assertThat(phraseGlyph("மாத்திரை")).isEqualTo("மா")
        assertThat(phraseGlyph("போ")).isEqualTo("போ")
        assertThat(phraseGlyph("நன்றி")).isEqualTo("ந")
    }

    @Test
    fun `two clusters keep a consonant with pulli together`() {
        assertThat(phraseGlyph("தண்ணீர் வேணும்", maxClusters = 2)).isEqualTo("தண்")
        assertThat(phraseGlyph("நன்றி", maxClusters = 2)).isEqualTo("நன்")
    }

    @Test
    fun `leading Latin letters are skipped when the phrase has Tamil`() {
        assertThat(phraseGlyph("BP மாத்திரை வேணும்")).isEqualTo("மா")
    }

    @Test
    fun `English phrases fall back to an upper case initial`() {
        assertThat(phraseGlyph("thank you")).isEqualTo("T")
        assertThat(phraseGlyph("thank you", maxClusters = 2)).isEqualTo("TH")
    }

    @Test
    fun `blank text gives an empty glyph`() {
        assertThat(phraseGlyph("")).isEmpty()
        assertThat(phraseGlyph("   ")).isEmpty()
        assertThat(phraseGlyph("123")).isEmpty()
    }
}
