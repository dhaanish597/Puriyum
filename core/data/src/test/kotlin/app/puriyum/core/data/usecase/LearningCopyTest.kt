package app.puriyum.core.data.usecase

import app.puriyum.core.model.AcceleratorInfo
import app.puriyum.core.model.ExecutionProvider
import com.google.common.truth.Truth.assertThat
import org.junit.Test

/** Verifies INV-09: AI chip wording is returned only when an NPU or GPU provider is active. */
class LearningCopyTest {
    @Test
    fun locationForEveryExecutionProviderMatchesHonestyInvariant() {
        val expected =
            mapOf(
                ExecutionProvider.QNN_HTP to LearningLocation.AI_CHIP,
                ExecutionProvider.NNAPI to LearningLocation.AI_CHIP,
                ExecutionProvider.XNNPACK to LearningLocation.THIS_PHONE,
                ExecutionProvider.CPU to LearningLocation.THIS_PHONE,
                ExecutionProvider.NONE to LearningLocation.THIS_PHONE,
            )

        assertThat(expected.keys).containsExactlyElementsIn(ExecutionProvider.entries)

        ExecutionProvider.entries.forEach { provider ->
            val info = AcceleratorInfo.of(provider)
            val location = LearningCopy.locationFor(info)
            assertThat(location).isEqualTo(expected[provider])
            assertThat(location == LearningLocation.AI_CHIP).isEqualTo(info.isAccelerated)
        }
    }
}
