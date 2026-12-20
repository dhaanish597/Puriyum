package app.puriyum.core.data

import app.puriyum.core.data.keys.DatabaseKey
import app.puriyum.core.data.keys.DatabaseKeyException
import app.puriyum.core.data.testing.InMemoryKeyManager
import com.google.common.truth.Truth.assertThat
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class DatabaseKeyTest {
    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun createAndReloadReturnsSame32ByteKey() {
        val keyFile = File(temp.newFolder(), "keys/db.key.enc")
        val keyManager = InMemoryKeyManager()
        val dbKey = DatabaseKey(keyManager, keyFile)

        val first = dbKey.load()
        assertThat(first.size).isEqualTo(32)
        assertThat(keyFile.isFile).isTrue()

        val second = DatabaseKey(keyManager, keyFile).load()
        assertThat(second).isEqualTo(first)
        assertThat(second).isNotSameInstanceAs(first)
    }

    @Test
    fun tamperedAndTruncatedKeyFilesThrowDatabaseKeyException() {
        val keyFile = File(temp.newFolder(), "keys/db.key.enc")
        val keyManager = InMemoryKeyManager()
        val dbKey = DatabaseKey(keyManager, keyFile)
        dbKey.load()

        val bytes = keyFile.readBytes()
        bytes[bytes.lastIndex] = (bytes[bytes.lastIndex].toInt() xor 0xFF).toByte()
        keyFile.writeBytes(bytes)
        assertThrows(DatabaseKeyException::class.java) { dbKey.load() }

        keyFile.writeBytes(byteArrayOf(1, 2, 3))
        assertThrows(DatabaseKeyException::class.java) { dbKey.load() }
    }

    @Test
    fun deletedMasterKeyMakesStoredDbKeyUnreadable() {
        val keyFile = File(temp.newFolder(), "keys/db.key.enc")
        val keyManager = InMemoryKeyManager()
        val dbKey = DatabaseKey(keyManager, keyFile)
        dbKey.load()

        keyManager.deleteKeys()
        assertThrows(DatabaseKeyException::class.java) { dbKey.load() }
    }

    @Test
    fun useZeroesPassphraseEvenWhenBlockThrows() {
        val keyFile = File(temp.newFolder(), "keys/db.key.enc")
        val dbKey = DatabaseKey(InMemoryKeyManager(), keyFile)
        lateinit var captured: ByteArray

        assertThrows(IllegalStateException::class.java) {
            dbKey.use<Unit> {
                captured = it
                assertThat(it.any { byte -> byte != 0.toByte() }).isTrue()
                error("boom")
            }
        }
        assertThat(captured.all { it == 0.toByte() }).isTrue()
    }
}
