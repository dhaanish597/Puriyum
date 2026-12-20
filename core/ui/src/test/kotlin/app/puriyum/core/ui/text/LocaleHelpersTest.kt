package app.puriyum.core.ui.text

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class LocaleHelpersTest {
    @Test
    fun `english sub key follows the section 7 convention`() {
        assertThat(enSubKeyFor("consent_title")).isEqualTo("consent_title_en_sub")
        assertThat(EN_SUB_SUFFIX).isEqualTo("_en_sub")
    }

    @Test
    fun `tamil language tags are recognised`() {
        assertThat(isTamilLanguage("ta")).isTrue()
        assertThat(isTamilLanguage("ta-IN")).isTrue()
        assertThat(isTamilLanguage("TA")).isTrue()
        assertThat(isTamilLanguage("en")).isFalse()
        assertThat(isTamilLanguage("")).isFalse()
        assertThat(isTamilLanguage(null)).isFalse()
    }
}
