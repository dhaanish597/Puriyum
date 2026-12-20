package app.puriyum.core.designsystem

import androidx.compose.ui.graphics.Color
import app.puriyum.core.designsystem.components.PIN_LENGTH
import app.puriyum.core.designsystem.components.PinEntry
import app.puriyum.core.designsystem.components.TagKind
import app.puriyum.core.designsystem.components.clampFraction
import app.puriyum.core.designsystem.components.colors
import app.puriyum.core.designsystem.components.micRingScales
import app.puriyum.core.designsystem.components.ringSweepDegrees
import app.puriyum.core.designsystem.components.waveformBarHeights
import app.puriyum.core.designsystem.components.weekBarFractions
import app.puriyum.core.designsystem.theme.PuriyumColors
import app.puriyum.core.designsystem.theme.containsTamil
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class ComponentLogicTest {
    @Test
    fun `clampFraction keeps values between 0 and 1 and treats NaN as 0`() {
        assertThat(clampFraction(-0.5f)).isEqualTo(0f)
        assertThat(clampFraction(0.4f)).isEqualTo(0.4f)
        assertThat(clampFraction(3f)).isEqualTo(1f)
        assertThat(clampFraction(Float.NaN)).isEqualTo(0f)
    }

    @Test
    fun `mic rings grow with the input level and the outer ring stays outside the inner ring`() {
        val quiet = micRingScales(0f)
        val loud = micRingScales(1f)
        assertThat(quiet.inner).isGreaterThan(1f)
        assertThat(loud.inner).isGreaterThan(quiet.inner)
        assertThat(loud.outer).isGreaterThan(loud.inner)
        assertThat(micRingScales(7f)).isEqualTo(loud)
    }

    @Test
    fun `ring sweep is proportional and clamped`() {
        assertThat(ringSweepDegrees(0)).isEqualTo(0f)
        assertThat(ringSweepDegrees(50)).isEqualTo(180f)
        assertThat(ringSweepDegrees(100)).isEqualTo(360f)
        assertThat(ringSweepDegrees(250)).isEqualTo(360f)
        assertThat(ringSweepDegrees(-5)).isEqualTo(0f)
    }

    @Test
    fun `waveform heights map levels between the minimum and maximum`() {
        val heights = waveformBarHeights(listOf(0f, 0.5f, 1f, 2f), minHeight = 4f, maxHeight = 40f)
        assertThat(heights).containsExactly(4f, 22f, 40f, 40f).inOrder()
    }

    @Test
    fun `week bars scale to the busiest day and are flat when nothing was spoken`() {
        assertThat(weekBarFractions(listOf(2, 4, 0, 1))).containsExactly(0.5f, 1f, 0f, 0.25f).inOrder()
        assertThat(weekBarFractions(listOf(0, 0, 0))).containsExactly(0f, 0f, 0f)
        assertThat(weekBarFractions(emptyList())).isEmpty()
        assertThat(weekBarFractions(listOf(-3, 3))).containsExactly(0f, 1f).inOrder()
    }

    @Test
    fun `pin entry appends up to four digits and drops the last one`() {
        var pin = PinEntry()
        listOf(1, 2, 3, 4, 5).forEach { pin = pin.append(it) }
        assertThat(pin.digits).isEqualTo("1234")
        assertThat(pin.isComplete).isTrue()
        assertThat(pin.append(9)).isEqualTo(pin)
        assertThat(pin.dropLast().digits).isEqualTo("123")
        assertThat(pin.dropLast().isComplete).isFalse()
        assertThat(PinEntry().dropLast().digits).isEmpty()
        assertThat(PinEntry().append(12).digits).isEmpty()
        assertThat(PIN_LENGTH).isEqualTo(4)
    }

    @Test
    fun `tag kinds use the colours from section 6 1`() {
        val palette = PuriyumColors()
        assertThat(TagKind.MEDICINE.colors(palette).container).isEqualTo(Color(0xFFFDE3E1))
        assertThat(TagKind.MEDICINE.colors(palette).content).isEqualTo(Color(0xFF9B1C14))
        assertThat(TagKind.CONFIRMED.colors(palette)).isEqualTo(TagKind.MEDICINE.colors(palette))
        assertThat(TagKind.SPOKEN.colors(palette).container).isEqualTo(Color(0xFFE3F4EA))
        assertThat(TagKind.SPOKEN.colors(palette).content).isEqualTo(Color(0xFF145C3B))
        assertThat(TagKind.BOARD.colors(palette).container).isEqualTo(Color(0xFFFFF3C4))
        assertThat(TagKind.BOARD.colors(palette).content).isEqualTo(Color(0xFF3A3200))
        listOf(TagKind.PHRASE, TagKind.STAYED_QUIET, TagKind.QUICK_REPLY).forEach {
            assertThat(it.colors(palette).container).isEqualTo(Color(0xFFF1EFE8))
        }
    }

    @Test
    fun `tamil text is detected so the Tamil font family is chosen`() {
        assertThat(containsTamil("தண்ணீர் வேணும்")).isTrue()
        assertThat(containsTamil("BP மாத்திரை")).isTrue()
        assertThat(containsTamil("I need water")).isFalse()
        assertThat(containsTamil("")).isFalse()
    }
}
