package app.puriyum.core.recognition

import app.puriyum.core.model.Phrase
import app.puriyum.core.model.PhraseId
import app.puriyum.core.model.PhraseSource
import app.puriyum.core.model.SelectionOrigin
import app.puriyum.core.model.Source
import com.google.common.truth.Truth.assertThat
import kotlin.test.Test
import kotlin.test.assertFailsWith

/**
 * Enforces INV-01 and INV-02 (source of truth 25.2 item 10): critical phrases require explicit safety confirmation
 * from every entry point, while non-critical phrases authorise directly on user selection.
 */
class SafetyConfirmationTest {
    private object TestClick : SelectionOrigin

    private val authorizer = SelectionAuthorizer()

    private fun phrase(id: String, critical: Boolean) =
        Phrase(
            id = PhraseId(id),
            textTa = "test",
            textEn = "test",
            spokenTa = "test",
            spokenEn = "test",
            categoryId = if (critical) "health" else "needs",
            critical = critical,
            source = PhraseSource.SEED,
            familyWordLabel = null,
            active = true,
            hasFamilyVoice = false,
            createdAt = 0L,
            usageCount = 0,
        )

    @Test
    fun `critical phrase requires safety confirmation from every entry point`() {
        val medicine = phrase("health.bp_tablet", critical = true)
        for (source in Source.entries) {
            val selection = UserSelection.from(TestClick, medicine.id)
            val result = authorizer.authorize(selection, medicine, source)
            assertThat(result).isInstanceOf(AuthorizationResult.NeedsSafetyConfirmation::class.java)
            val pending = (result as AuthorizationResult.NeedsSafetyConfirmation).pending
            assertThat(pending.phrase).isEqualTo(medicine)
            assertThat(pending.source).isEqualTo(source)

            val confirmed = pending.confirm(UserTap.from(TestClick))
            assertThat(confirmed.phrase).isEqualTo(medicine)
            assertThat(confirmed.source).isEqualTo(source)
            assertThat(confirmed.confirmedSafety).isTrue()
        }
    }

    @Test
    fun `non-critical phrase is authorised immediately without safety confirmation`() {
        val water = phrase("needs.water", critical = false)
        for (source in Source.entries) {
            val selection = UserSelection.from(TestClick, water.id)
            val result = authorizer.authorize(selection, water, source)
            assertThat(result).isInstanceOf(AuthorizationResult.Authorized::class.java)
            val auth = (result as AuthorizationResult.Authorized).authorization
            assertThat(auth.phrase).isEqualTo(water)
            assertThat(auth.source).isEqualTo(source)
            assertThat(auth.confirmedSafety).isFalse()
        }
    }

    @Test
    fun `mismatched selection and phrase id is rejected`() {
        val water = phrase("needs.water", critical = false)
        val wrongSelection = UserSelection.from(TestClick, PhraseId("health.bp_tablet"))
        assertFailsWith<IllegalArgumentException> {
            authorizer.authorize(wrongSelection, water, Source.BOARD)
        }
    }
}
