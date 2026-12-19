package app.puriyum.core.dsp

import java.nio.ByteBuffer
import java.nio.ByteOrder

private const val HALF_BYTES = 2
private const val SIGN_SHIFT = 16
private const val FLOAT_EXPONENT_BIAS = 127
private const val HALF_EXPONENT_BIAS = 15
private const val FLOAT_MANTISSA_BITS = 23
private const val HALF_MANTISSA_BITS = 10
private const val MANTISSA_SHIFT = FLOAT_MANTISSA_BITS - HALF_MANTISSA_BITS
private const val FLOAT_MANTISSA_MASK = 0x7FFFFF
private const val HALF_MANTISSA_MASK = 0x3FF
private const val HALF_EXPONENT_MASK = 0x1F
private const val HALF_INFINITY_EXPONENT = 0x1F
private const val HALF_QUIET_NAN_BIT = 0x200
private const val HALF_MAX_EXPONENT = 30
private const val FLOAT_INFINITY_EXPONENT = 0xFF
private const val IMPLICIT_ONE = 0x800000
private const val HALF_SUBNORMAL_SCALE = 5.9604645e-8f
private const val HALF_SIGN_MASK = 0x8000
private const val HALF_MASK = 0xFFFF

/**
 * Converts this float to IEEE 754 binary16 bits with round-to-nearest-even.
 *
 * Values too large for half precision (above 65,504 after rounding) become infinity, values too small become
 * signed zero or a subnormal, and NaN stays NaN. Used to store MFCC and embedding frames compactly (section 12.4).
 */
public fun Float.toHalfBits(): Short {
    val bits = toRawBits()
    val sign = (bits ushr SIGN_SHIFT) and HALF_SIGN_MASK
    val exponent = (bits ushr FLOAT_MANTISSA_BITS) and FLOAT_INFINITY_EXPONENT
    val mantissa = bits and FLOAT_MANTISSA_MASK
    if (exponent == FLOAT_INFINITY_EXPONENT) {
        val payload = if (mantissa != 0) HALF_QUIET_NAN_BIT else 0
        return (sign or (HALF_INFINITY_EXPONENT shl HALF_MANTISSA_BITS) or payload).toShort()
    }
    val unbiased = exponent - FLOAT_EXPONENT_BIAS + HALF_EXPONENT_BIAS
    return (sign or finiteHalf(unbiased, mantissa)).toShort()
}

/** Magnitude bits (without sign) of a finite float with half exponent [exponent] and float [mantissa]. */
private fun finiteHalf(exponent: Int, mantissa: Int): Int {
    if (exponent > HALF_MAX_EXPONENT) return HALF_INFINITY_EXPONENT shl HALF_MANTISSA_BITS
    if (exponent <= 0) return subnormalHalf(exponent, mantissa)
    val shifted = (exponent shl HALF_MANTISSA_BITS) or (mantissa ushr MANTISSA_SHIFT)
    return shifted + roundIncrement(mantissa, MANTISSA_SHIFT, shifted)
}

private fun subnormalHalf(exponent: Int, mantissa: Int): Int {
    val shift = MANTISSA_SHIFT + 1 - exponent
    if (shift > FLOAT_MANTISSA_BITS + 1) return 0
    val full = mantissa or IMPLICIT_ONE
    val base = full ushr shift
    return base + roundIncrement(full, shift, base)
}

/** 1 when the discarded [shift] low bits of [value] round [kept] up under ties-to-even, else 0. */
private fun roundIncrement(value: Int, shift: Int, kept: Int): Int {
    val remainder = value and ((1 shl shift) - 1)
    val half = 1 shl (shift - 1)
    return if (remainder > half || (remainder == half && kept and 1 == 1)) 1 else 0
}

/** Converts these IEEE 754 binary16 bits (as a [Short]) to a float. Exact for every input, NaN stays NaN. */
public fun Short.halfBitsToFloat(): Float {
    val bits = toInt() and HALF_MASK
    val sign = if (bits and HALF_SIGN_MASK != 0) -1f else 1f
    val exponent = (bits ushr HALF_MANTISSA_BITS) and HALF_EXPONENT_MASK
    val mantissa = bits and HALF_MANTISSA_MASK
    return when (exponent) {
        0 -> {
            sign * mantissa * HALF_SUBNORMAL_SCALE
        }

        HALF_INFINITY_EXPONENT -> {
            if (mantissa == 0) sign * Float.POSITIVE_INFINITY else Float.NaN
        }

        else -> {
            val floatBits =
                ((exponent - HALF_EXPONENT_BIAS + FLOAT_EXPONENT_BIAS) shl FLOAT_MANTISSA_BITS) or
                    (mantissa shl MANTISSA_SHIFT)
            sign * Float.fromBits(floatBits)
        }
    }
}

/** Packs this array as little-endian binary16, two bytes per value. */
public fun FloatArray.toHalfBytes(): ByteArray {
    val buffer = ByteBuffer.allocate(size * HALF_BYTES).order(ByteOrder.LITTLE_ENDIAN)
    for (value in this) buffer.putShort(value.toHalfBits())
    return buffer.array()
}

/**
 * Unpacks little-endian binary16 values.
 *
 * @throws IllegalArgumentException when the length is odd, which is a caller bug.
 */
public fun ByteArray.halfBytesToFloats(): FloatArray {
    require(size % HALF_BYTES == 0) { "Half float data must have an even length, got $size" }
    val buffer = ByteBuffer.wrap(this).order(ByteOrder.LITTLE_ENDIAN)
    return FloatArray(size / HALF_BYTES) { buffer.getShort(it * HALF_BYTES).halfBitsToFloat() }
}

/** Packs this array as little-endian binary32, four bytes per value. */
public fun FloatArray.toFloat32Bytes(): ByteArray {
    val buffer = ByteBuffer.allocate(size * Float.SIZE_BYTES).order(ByteOrder.LITTLE_ENDIAN)
    for (value in this) buffer.putFloat(value)
    return buffer.array()
}

/**
 * Unpacks little-endian binary32 values.
 *
 * @throws IllegalArgumentException when the length is not a multiple of four, which is a caller bug.
 */
public fun ByteArray.float32BytesToFloats(): FloatArray {
    require(size % Float.SIZE_BYTES == 0) { "Float32 data must be a multiple of 4 bytes, got $size" }
    val buffer = ByteBuffer.wrap(this).order(ByteOrder.LITTLE_ENDIAN)
    return FloatArray(size / Float.SIZE_BYTES) { buffer.getFloat(it * Float.SIZE_BYTES) }
}
