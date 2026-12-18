package app.puriyum.core.model

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class AcceleratorInfoTest {
    @Test
    fun `QNN_HTP and NNAPI are accelerated`() {
        assertThat(AcceleratorInfo.of(ExecutionProvider.QNN_HTP).isAccelerated).isTrue()
        assertThat(AcceleratorInfo(ExecutionProvider.NNAPI).isAccelerated).isTrue()
    }

    @Test
    fun `XNNPACK, CPU and NONE are not accelerated`() {
        assertThat(AcceleratorInfo.of(ExecutionProvider.XNNPACK).isAccelerated).isFalse()
        assertThat(AcceleratorInfo.of(ExecutionProvider.CPU).isAccelerated).isFalse()
        assertThat(AcceleratorInfo(ExecutionProvider.NONE).isAccelerated).isFalse()
    }

    @Test
    fun `exactly the NPU and GPU providers are accelerated`() {
        val accelerated = ExecutionProvider.entries.filter { AcceleratorInfo.of(it).isAccelerated }
        assertThat(accelerated).containsExactly(ExecutionProvider.QNN_HTP, ExecutionProvider.NNAPI)
    }

    @Test
    fun `providerId is the stable provider name`() {
        for (provider in ExecutionProvider.entries) {
            assertThat(AcceleratorInfo.of(provider).providerId).isEqualTo(provider.name)
        }
    }
}
