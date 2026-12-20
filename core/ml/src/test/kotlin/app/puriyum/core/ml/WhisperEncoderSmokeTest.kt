package app.puriyum.core.ml

import ai.onnxruntime.OrtEnvironment
import app.puriyum.core.model.ExecutionProvider
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.io.File
import kotlin.math.ceil
import kotlin.math.sqrt

class WhisperEncoderSmokeTest {
    @Test
    fun `runs real whisper tiny int8 encoder on jvm and verifies outputs`() =
        runTest {
            val modelFile = resolveModelFile()
            assertThat(modelFile.isFile).isTrue()
            val env = OrtEnvironment.getEnvironment()
            val config = MlConfig()
            val latencyBuffer = LatencyRingBuffer()
            val session = OrtProviderProbe.createDefaultOptions().use { env.createSession(modelFile.absolutePath, it) }
            val info = WhisperEncoder.buildEncoderInfo(config.int8Role, ExecutionProvider.CPU, config)

            WhisperEncoder(session, env, info, latencyBuffer, config = config).use { encoder ->
                val warmupMs = measureMs { encoder.warmUp() }
                val speechSeconds = 1.5f
                val logMel = FloatArray(config.inputElementCount) { idx -> ((idx % 17) - 8) * 0.01f }
                val encodeStart = System.nanoTime()
                val output = encoder.encode(logMel, speechSeconds)
                val wallEncodeMs = (System.nanoTime() - encodeStart) / LatencySample.NANOS_PER_MS

                verifyEncodedOutput(output, speechSeconds, config)
                assertThat(encoder.info.id).isEqualTo(MlConfig.ENCODER_ID_INT8)
                assertThat(encoder.info.frameMs).isEqualTo(40)
                assertThat(encoder.info.accelerator.isAccelerated).isFalse()

                val recorded = requireNotNull(latencyBuffer.stats(LatencyStage.ENCODE))
                assertThat(recorded.count).isEqualTo(1)
                assertThat(recorded.minMs).isGreaterThan(0.0)
                logSmokeMetrics(warmupMs, wallEncodeMs, recorded.minMs, output)
            }
        }

    private suspend fun measureMs(block: suspend () -> Unit): Double {
        val start = System.nanoTime()
        block()
        return (System.nanoTime() - start) / LatencySample.NANOS_PER_MS
    }

    private fun verifyEncodedOutput(
        output: app.puriyum.core.recognition.EncodedUtterance,
        speechSeconds: Float,
        config: MlConfig,
    ) {
        val expectedRawFrames = ceil(speechSeconds * 50.0).toInt() + 2
        val expectedPooledFrames = (expectedRawFrames + 1) / 2
        assertThat(output.frames.size).isEqualTo(expectedPooledFrames)
        assertThat(output.frames[0].size).isEqualTo(config.outputDim)
        assertThat(output.pooled.size).isEqualTo(config.outputDim * 2)
        for (frame in output.frames) {
            assertThat(l2Norm(frame)).isWithin(1e-4).of(1.0)
        }
        assertThat(l2Norm(output.pooled)).isWithin(1e-4).of(1.0)
    }

    private fun logSmokeMetrics(
        warmupMs: Double,
        wallEncodeMs: Double,
        bufferedEncodeMs: Double,
        output: app.puriyum.core.recognition.EncodedUtterance,
    ) {
        println(
            "WhisperEncoderSmokeTest: providers=${OrtEnvironment.getAvailableProviders()}, " +
                "warmupMs=${"%.2f".format(warmupMs)}, " +
                "wallEncodeMs=${"%.2f".format(wallEncodeMs)}, " +
                "bufferedEncodeMs=${"%.2f".format(bufferedEncodeMs)}, " +
                "frames=${output.frames.size}x${output.frames[0].size}, " +
                "pooled=${output.pooled.size}",
        )
    }

    @Test
    fun `encode rejects non finite speechSeconds`() =
        runTest {
            val modelFile = resolveModelFile()
            val env = OrtEnvironment.getEnvironment()
            val config = MlConfig()
            val session = OrtProviderProbe.createDefaultOptions().use { env.createSession(modelFile.absolutePath, it) }

            WhisperEncoder(
                session = session,
                environment = env,
                info = WhisperEncoder.buildEncoderInfo(config.int8Role, ExecutionProvider.CPU, config),
                config = config,
            ).use { encoder ->
                val input = FloatArray(config.inputElementCount)
                val infThrown = runCatching { encoder.encode(input, Float.POSITIVE_INFINITY) }.exceptionOrNull()
                val nanThrown = runCatching { encoder.encode(input, Float.NaN) }.exceptionOrNull()

                assertThat(infThrown).isInstanceOf(IllegalArgumentException::class.java)
                assertThat(nanThrown).isInstanceOf(IllegalArgumentException::class.java)
            }
        }

    @Test
    fun `buildEncoderInfo rejects unknown model role`() {
        val thrown =
            runCatching {
                WhisperEncoder.buildEncoderInfo("unknown_role", ExecutionProvider.CPU)
            }.exceptionOrNull()
        assertThat(thrown).isInstanceOf(IllegalArgumentException::class.java)
    }

    @Test
    fun `encode after close throws IllegalStateException`() =
        runTest {
            val modelFile = resolveModelFile()
            val env = OrtEnvironment.getEnvironment()
            val config = MlConfig()
            val session = OrtProviderProbe.createDefaultOptions().use { env.createSession(modelFile.absolutePath, it) }
            val encoder =
                WhisperEncoder(
                    session = session,
                    environment = env,
                    info = WhisperEncoder.buildEncoderInfo(config.int8Role, ExecutionProvider.CPU, config),
                    config = config,
                )
            encoder.close()

            val thrown =
                runCatching {
                    encoder.encode(FloatArray(config.inputElementCount), 1.0f)
                }.exceptionOrNull()
            assertThat(thrown).isInstanceOf(IllegalStateException::class.java)
        }

    private fun resolveModelFile(): File {
        val relative = "app/src/main/assets/models/whisper_tiny_encoder_int8.onnx"
        val fromModule = File("../../$relative")
        if (fromModule.isFile) return fromModule
        return File(relative)
    }

    private fun l2Norm(vector: FloatArray): Double {
        var sum = 0.0
        for (value in vector) sum += value.toDouble() * value
        return sqrt(sum)
    }
}
