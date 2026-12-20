package app.puriyum.core.data.pin

import app.puriyum.core.data.settings.SettingsRepository
import kotlinx.coroutines.flow.first
import java.util.Base64
import javax.inject.Inject

/** Result of trying a PIN entry against the stored PIN. */
public sealed interface PinAttempt {
    /** The PIN was right. */
    public data object Success : PinAttempt

    /** The PIN was wrong. [lockedForMs] is above 0 when this failure started a lock. */
    public data class Wrong(
        val failCount: Int,
        val lockedForMs: Long,
    ) : PinAttempt

    /** Entry is locked for [remainingMs] more milliseconds. */
    public data class Locked(
        val remainingMs: Long,
    ) : PinAttempt

    /** No PIN has been set. */
    public data object NotSet : PinAttempt

    /** The entry is not 4 digits. */
    public data object Malformed : PinAttempt
}

/** Sets and verifies the caregiver PIN, persisting hash, salt and lockout state in the settings. */
public class CaregiverPin
    @Inject
    constructor(
        private val settings: SettingsRepository,
        private val hasher: PinHasher,
    ) {
        /** Stores a new PIN. Returns false when [pin] is not exactly 4 digits. */
        public suspend fun setPin(pin: String): Boolean {
            if (!hasher.isValidPin(pin)) return false
            val salt = hasher.newSalt()
            settings.setCaregiverPin(encode(hasher.hash(pin, salt)), encode(salt))
            return true
        }

        /** Checks [pin], updating the failure count and lock in the settings. */
        public suspend fun attempt(pin: String): PinAttempt {
            val current = settings.settings.first()
            val hash = current.caregiverPinHash
            val salt = current.caregiverPinSalt
            if (hash == null || salt == null) return PinAttempt.NotSet
            if (!hasher.isValidPin(pin)) return PinAttempt.Malformed
            val state = PinState(current.pinFailCount, current.pinLockedUntil)
            return when (val check = hasher.check(pin, decode(salt), decode(hash), state)) {
                is PinCheck.Locked -> {
                    PinAttempt.Locked(check.remainingMs)
                }

                is PinCheck.Accepted -> {
                    settings.setPinState(check.state.failCount, check.state.lockedUntil)
                    PinAttempt.Success
                }

                is PinCheck.Rejected -> {
                    settings.setPinState(check.state.failCount, check.state.lockedUntil)
                    PinAttempt.Wrong(check.state.failCount, hasher.lockoutMillis(check.state.failCount))
                }
            }
        }

        private fun encode(bytes: ByteArray): String = Base64.getEncoder().encodeToString(bytes)

        private fun decode(text: String): ByteArray = Base64.getDecoder().decode(text)
    }
