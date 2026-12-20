package app.puriyum.core.audio

import kotlin.math.PI
import kotlin.math.sin

/** Scripted PCM: a list of (milliseconds, amplitude) segments; afterwards it returns silence forever. */
internal class FakePcmSource(
    segments: List<Pair<Int, Int>>,
    private val failAfterSamples: Int = Int.MAX_VALUE,
) : PcmSource {
    private val data: ShortArray = tone(segments)
    private var pos = 0
    var released = 0
        private set

    override fun read(buffer: ShortArray, count: Int): Int {
        if (pos >= failAfterSamples) return -1
        for (i in 0 until count) buffer[i] = if (pos + i < data.size) data[pos + i] else 0
        pos += count
        return count
    }

    override fun release() {
        released++
    }

    companion object {
        fun tone(segments: List<Pair<Int, Int>>): ShortArray {
            val out = ArrayList<Short>()
            for ((ms, amp) in segments) {
                repeat(ms * 16) { out.add((amp * sin(2 * PI * 220 * it / 16_000)).toInt().toShort()) }
            }
            return out.toShortArray()
        }
    }
}

internal class FakeFactory(
    val source: FakePcmSource,
) : PcmSourceFactory {
    override fun open(): PcmSource = source
}
