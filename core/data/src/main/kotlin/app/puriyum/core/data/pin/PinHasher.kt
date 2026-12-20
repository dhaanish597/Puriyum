package app.puriyum.core.data.pin

import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * Where PIN entry stands: how many wrong entries in a row and until when entry is locked.
 *
 * @property failCount Consecutive wrong entries since the last success.
 * @property lockedUntil Epoch milliseconds until which entry is refused, 0 when not locked.
 */
public data class PinState(
    val failCount: Int = 0,
    val lockedUntil: Long = 0L,
)

/** Outcome of checking a PIN entry. */
public sealed interface PinCheck {
    /** The PIN was right. [state] is the reset state. */
    public data class Accepted(
        val state: PinState,
    ) : PinCheck

    /** The PIN was wrong. [state] carries the new failure count and lock time. */
    public data class Rejected(
        val state: PinState,
    ) : PinCheck

    /** Entry is locked and the PIN was not even compared. */
    public data class Locked(
        val remainingMs: Long,
    ) : PinCheck
}

/**
 * Caregiver PIN hashing and lockout (source of truth section 20).
 *
 * The PIN is 4 digits, hashed with PBKDF2-HMAC-SHA256, 100,000 iterations and a 16-byte salt, compared in
 * constant time. After 5 wrong entries entry locks for 30 s; each further failure doubles the lock up to 10 min.
 * Pure JVM logic; time comes from [clock] so tests need no sleeping.
 *
 * @param clock Returns the current time in epoch milliseconds.
 * @param random Source of salts.
 */
public class PinHasher(
    private val clock: () -> Long,
    private val random: SecureRandom = SecureRandom(),
) {
    /** True when [pin] is exactly [PIN_LENGTH] digits. */
    public fun isValidPin(pin: String): Boolean = pin.length == PIN_LENGTH && pin.all { it in '0'..'9' }

    /** Returns a new random salt. */
    public fun newSalt(): ByteArray = ByteArray(SALT_BYTES).also { random.nextBytes(it) }

    /** Hashes [pin] with [salt]. */
    public fun hash(
        pin: String,
        salt: ByteArray,
    ): ByteArray {
        val chars = pin.toCharArray()
        val spec = PBEKeySpec(chars, salt, ITERATIONS, HASH_BITS)
        try {
            return SecretKeyFactory.getInstance(ALGORITHM).generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
            chars.fill('\u0000')
        }
    }

    /** Returns true when [pin] hashes to [expectedHash]; compares in constant time. */
    public fun matches(
        pin: String,
        salt: ByteArray,
        expectedHash: ByteArray,
    ): Boolean = MessageDigest.isEqual(hash(pin, salt), expectedHash)

    /** Lock duration in milliseconds after [failCount] consecutive failures: 0 below 5, then 30 s doubling to 600 s. */
    public fun lockoutMillis(failCount: Int): Long {
        if (failCount < LOCKOUT_AFTER_FAILURES) return 0L
        val doublings = (failCount - LOCKOUT_AFTER_FAILURES).coerceAtMost(MAX_DOUBLINGS)
        return (BASE_LOCKOUT_MS shl doublings).coerceAtMost(MAX_LOCKOUT_MS)
    }

    /** Checks an entry against the stored hash and returns the outcome and the state to persist. */
    public fun check(
        pin: String,
        salt: ByteArray,
        expectedHash: ByteArray,
        state: PinState,
    ): PinCheck {
        val now = clock()
        if (now < state.lockedUntil) return PinCheck.Locked(state.lockedUntil - now)
        if (matches(pin, salt, expectedHash)) return PinCheck.Accepted(PinState())
        val failures = state.failCount + 1
        val lock = lockoutMillis(failures)
        return PinCheck.Rejected(PinState(failures, if (lock > 0) now + lock else 0L))
    }

    public companion object {
        /** Digits in a PIN. */
        public const val PIN_LENGTH: Int = 4

        /** PBKDF2 iterations. */
        public const val ITERATIONS: Int = 100_000

        /** Salt length in bytes. */
        public const val SALT_BYTES: Int = 16

        /** Failures before the first lock. */
        public const val LOCKOUT_AFTER_FAILURES: Int = 5

        /** First lock in milliseconds. */
        public const val BASE_LOCKOUT_MS: Long = 30_000L

        /** Longest lock in milliseconds (10 minutes). */
        public const val MAX_LOCKOUT_MS: Long = 600_000L

        private const val HASH_BITS = 256
        private const val MAX_DOUBLINGS = 10
        private const val ALGORITHM = "PBKDF2WithHmacSHA256"
    }
}
