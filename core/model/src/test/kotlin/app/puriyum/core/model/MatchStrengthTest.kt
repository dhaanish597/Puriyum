package app.puriyum.core.model

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class MatchStrengthTest {
    @Test
    fun `probability at the strong threshold is STRONG`() {
        assertThat(MatchStrength.of(0.60f)).isEqualTo(MatchStrength.STRONG)
    }

    @Test
    fun `probability just below the strong threshold is POSSIBLE`() {
        assertThat(MatchStrength.of(0.5999f)).isEqualTo(MatchStrength.POSSIBLE)
    }

    @Test
    fun `probability at the possible threshold is POSSIBLE`() {
        assertThat(MatchStrength.of(0.30f)).isEqualTo(MatchStrength.POSSIBLE)
    }

    @Test
    fun `probability just below the possible threshold is UNLIKELY`() {
        assertThat(MatchStrength.of(0.2999f)).isEqualTo(MatchStrength.UNLIKELY)
    }

    @Test
    fun `extremes map to STRONG and UNLIKELY`() {
        assertThat(MatchStrength.of(1.0f)).isEqualTo(MatchStrength.STRONG)
        assertThat(MatchStrength.of(0.0f)).isEqualTo(MatchStrength.UNLIKELY)
    }
}
