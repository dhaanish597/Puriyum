package app.puriyum.core.data

import app.puriyum.core.data.pin.PinCheck
import app.puriyum.core.data.pin.PinHasher
import app.puriyum.core.data.pin.PinState
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.security.SecureRandom

class PinHasherTest {
    private var now = 1_000_000L
    private val hasher = PinHasher(clock = { now }, random = SecureRandom(byteArrayOf(7, 8, 9)))

    @Test
    fun validatesFourDigitPinsOnly() {
        assertThat(hasher.isValidPin("0000")).isTrue()
        assertThat(hasher.isValidPin("1234")).isTrue()
        assertThat(hasher.isValidPin("123")).isFalse()
        assertThat(hasher.isValidPin("12345")).isFalse()
        assertThat(hasher.isValidPin("12a4")).isFalse()
        assertThat(hasher.isValidPin("")).isFalse()
    }

    @Test
    fun hashAndMatchesAcceptRightPinAndRejectWrongPin() {
        val salt = hasher.newSalt()
        assertThat(salt.size).isEqualTo(PinHasher.SALT_BYTES)
        val expected = hasher.hash("4321", salt)

        assertThat(hasher.matches("4321", salt, expected)).isTrue()
        assertThat(hasher.matches("1234", salt, expected)).isFalse()
        assertThat(hasher.matches("4321", hasher.newSalt(), expected)).isFalse()
    }

    @Test
    fun lockoutScheduleFollowsExponentialBackoffCappedAtTenMinutes() {
        assertThat(hasher.lockoutMillis(0)).isEqualTo(0L)
        assertThat(hasher.lockoutMillis(4)).isEqualTo(0L)
        assertThat(hasher.lockoutMillis(5)).isEqualTo(30_000L)
        assertThat(hasher.lockoutMillis(6)).isEqualTo(60_000L)
        assertThat(hasher.lockoutMillis(7)).isEqualTo(120_000L)
        assertThat(hasher.lockoutMillis(8)).isEqualTo(240_000L)
        assertThat(hasher.lockoutMillis(9)).isEqualTo(480_000L)
        assertThat(hasher.lockoutMillis(10)).isEqualTo(600_000L)
        assertThat(hasher.lockoutMillis(25)).isEqualTo(600_000L)
    }

    @Test
    fun checkEnforcesLockoutAfterFiveFailuresAndResetsOnSuccess() {
        val salt = hasher.newSalt()
        val expected = hasher.hash("2580", salt)
        var state = PinState()

        repeat(4) { index ->
            val result = hasher.check("0000", salt, expected, state) as PinCheck.Rejected
            state = result.state
            assertThat(state.failCount).isEqualTo(index + 1)
            assertThat(state.lockedUntil).isEqualTo(0L)
        }

        val fifth = hasher.check("0000", salt, expected, state) as PinCheck.Rejected
        state = fifth.state
        assertThat(state.failCount).isEqualTo(5)
        assertThat(state.lockedUntil).isEqualTo(now + 30_000L)

        // Even the right PIN is rejected while locked.
        val whileLocked = hasher.check("2580", salt, expected, state) as PinCheck.Locked
        assertThat(whileLocked.remainingMs).isEqualTo(30_000L)

        // After lock expires, the right PIN succeeds and resets failure count.
        now += 30_000L
        val accepted = hasher.check("2580", salt, expected, state) as PinCheck.Accepted
        assertThat(accepted.state).isEqualTo(PinState(failCount = 0, lockedUntil = 0L))
    }
}
