package app.puriyum.core.model

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class EnumsTest {
    @Test
    fun `UiLanguage tags are ta and en`() {
        assertThat(UiLanguage.TA.tag).isEqualTo("ta")
        assertThat(UiLanguage.EN.tag).isEqualTo("en")
    }

    @Test
    fun `ids compare by value and work as map keys`() {
        val byId = mapOf(PhraseId("p1") to "water")
        assertThat(byId[PhraseId("p1")]).isEqualTo("water")
        assertThat(PhraseId("p1")).isNotEqualTo(PhraseId("p2"))
        assertThat(TakeId("t1").hashCode()).isEqualTo(TakeId("t1").hashCode())
    }
}
