package app.puriyum.core.dsp

import com.google.common.truth.Truth.assertThat
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.test.Test

class WavTest {
    private val samples = shortArrayOf(0, 1, -1, 1000, -1000, Short.MAX_VALUE, Short.MIN_VALUE)

    private fun read(bytes: ByteArray): WavReadResult = Wav.read(bytes)

    private fun error(bytes: ByteArray): WavError = (read(bytes) as WavReadResult.Failure).error

    private fun patched(offset: Int, block: (ByteBuffer) -> Unit): ByteArray {
        val bytes = Wav.write(samples)
        block(ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).position(offset))
        return bytes
    }

    @Test
    fun roundTripShortsIsExact() {
        val result = read(Wav.write(samples)) as WavReadResult.Success

        assertThat(result.samples).isEqualTo(samples)
        assertThat(result.sampleRate).isEqualTo(16_000)
    }

    @Test
    fun headerIs44BytesAndFieldsAreLittleEndian() {
        val bytes = Wav.write(samples)

        assertThat(bytes.size).isEqualTo(44 + samples.size * 2)
        assertThat(String(bytes, 0, 4)).isEqualTo("RIFF")
        assertThat(ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).getInt(4)).isEqualTo(36 + samples.size * 2)
        assertThat(ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).getInt(24)).isEqualTo(16_000)
    }

    @Test
    fun roundTripFloatsIsWithinOneLsb() {
        val floats = FloatArray(2000) { (it - 1000) / 1000f }

        val back = Wav.toFloat((read(Wav.write(floats)) as WavReadResult.Success).samples)

        assertThat(floats.indices.maxOf { kotlin.math.abs(floats[it] - back[it]) }).isAtMost(1f / 32768f)
    }

    @Test
    fun floatConversionClipsAndKeepsShortsExact() {
        assertThat(Wav.floatToPcm16(floatArrayOf(2f, -2f))).isEqualTo(shortArrayOf(Short.MAX_VALUE, Short.MIN_VALUE))
        assertThat(Wav.floatToPcm16(Wav.toFloat(samples))).isEqualTo(samples)
    }

    @Test
    fun emptyAudioRoundTrips() {
        val result = read(Wav.write(ShortArray(0))) as WavReadResult.Success
        assertThat(result.samples).isEmpty()
    }

    @Test
    fun goldenFixturesAreAccepted() {
        for (name in listOf("tone_sweep_1200ms.wav", "noise_3000ms.wav", "speech_like_mfcc.wav")) {
            assertThat(read(GoldenData.bytes(name))).isInstanceOf(WavReadResult.Success::class.java)
        }
    }

    @Test
    fun rejectsNonRiffAndNonWave() {
        assertThat(error(ByteArray(5))).isEqualTo(WavError.NotRiff)
        assertThat(error(patched(0) { it.put('X'.code.toByte()) })).isEqualTo(WavError.NotRiff)
        assertThat(error(patched(8) { it.put('X'.code.toByte()) })).isEqualTo(WavError.NotWave)
    }

    @Test
    fun rejectsUnsupportedFormats() {
        assertThat(error(patched(20) { it.putShort(3) })).isInstanceOf(WavError.UnsupportedFormat::class.java)
        assertThat(error(patched(22) { it.putShort(2) })).isInstanceOf(WavError.UnsupportedFormat::class.java)
        assertThat(error(patched(24) { it.putInt(44_100) })).isInstanceOf(WavError.UnsupportedFormat::class.java)
        assertThat(error(patched(34) { it.putShort(8) })).isInstanceOf(WavError.UnsupportedFormat::class.java)
        assertThat(read(patched(16) { it.putInt(8) })).isInstanceOf(WavReadResult.Failure::class.java)
    }

    @Test
    fun rejectsTruncatedAndMissingChunks() {
        val full = Wav.write(samples)
        assertThat(error(full.copyOf(full.size - 3))).isEqualTo(WavError.Truncated)
        assertThat(error(patched(40) { it.putInt(samples.size * 2 + 1) })).isEqualTo(WavError.Truncated)
        assertThat(error(full.copyOf(12))).isEqualTo(WavError.MissingFormat)
        assertThat(error(full.copyOf(36))).isEqualTo(WavError.MissingData)
        assertThat(error(patched(36) { it.put("junk".toByteArray()) })).isEqualTo(WavError.MissingData)
    }

    @Test
    fun skipsUnknownChunksBeforeData() {
        val base = Wav.write(samples)
        val list = ByteBuffer.allocate(8 + 3 + 1).order(ByteOrder.LITTLE_ENDIAN)
        list.put("LIST".toByteArray()).putInt(3).put(byteArrayOf(1, 2, 3, 0))
        val withList = base.copyOfRange(0, 36) + list.array() + base.copyOfRange(36, base.size)

        val result = read(withList) as WavReadResult.Success

        assertThat(result.samples).isEqualTo(samples)
    }

    @Test
    fun dataBeforeFormatIsRejected() {
        val base = Wav.write(samples)
        val swapped = base.copyOfRange(0, 12) + base.copyOfRange(36, base.size) + base.copyOfRange(12, 36)

        assertThat(error(swapped)).isEqualTo(WavError.MissingFormat)
    }
}
