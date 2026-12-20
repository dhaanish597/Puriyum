package app.puriyum.core.data

import app.puriyum.core.data.files.EncryptedFileStore
import app.puriyum.core.data.files.FileStoreError
import app.puriyum.core.data.files.FileStoreResult
import app.puriyum.core.data.files.StoreDirectory
import app.puriyum.core.data.testing.InMemoryKeyManager
import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class EncryptedAudioStoreTest {
    @get:Rule
    val temp = TemporaryFolder()

    private fun newStore(): Pair<File, EncryptedFileStore> {
        val root = temp.newFolder()
        return root to EncryptedFileStore(root, InMemoryKeyManager())
    }

    @Test
    fun roundTripWritesEncryptedFileWithExpectedHeaderAndUniqueIvs() {
        val (root, store) = newStore()
        val payload = ByteArray(1024) { (it * 31).toByte() }

        assertThat(store.write(StoreDirectory.TAKES, "a.wav.enc", payload)).isEqualTo(FileStoreResult.Ok(Unit))
        assertThat(store.write(StoreDirectory.TAKES, "b.wav.enc", payload)).isEqualTo(FileStoreResult.Ok(Unit))

        val fileA = File(File(root, "takes"), "a.wav.enc").readBytes()
        val fileB = File(File(root, "takes"), "b.wav.enc").readBytes()
        assertThat(fileA.copyOfRange(0, 4)).isEqualTo(EncryptedFileStore.MAGIC)
        assertThat(fileA[4]).isEqualTo(EncryptedFileStore.VERSION.toByte())
        val ivA = fileA.copyOfRange(5, EncryptedFileStore.HEADER_BYTES)
        val ivB = fileB.copyOfRange(5, EncryptedFileStore.HEADER_BYTES)
        assertThat(ivA).isNotEqualTo(ivB)
        assertThat(fileA).isNotEqualTo(payload)

        val readA = store.read(StoreDirectory.TAKES, "a.wav.enc") as FileStoreResult.Ok
        assertThat(readA.value).isEqualTo(payload)
    }

    @Test
    fun tamperedCiphertextAndWrongKeyFailWithCorrupt() {
        val root = temp.newFolder()
        val keyA = InMemoryKeyManager()
        val storeA = EncryptedFileStore(root, keyA)
        storeA.write(StoreDirectory.FAMILY, "voice.wav.enc", "secret audio".toByteArray())

        val rawFile = File(File(root, "family"), "voice.wav.enc")
        val bytes = rawFile.readBytes()
        bytes[bytes.lastIndex] = (bytes[bytes.lastIndex].toInt() xor 0x01).toByte()
        rawFile.writeBytes(bytes)
        assertThat(storeA.read(StoreDirectory.FAMILY, "voice.wav.enc"))
            .isEqualTo(FileStoreResult.Failed(FileStoreError.CORRUPT))

        storeA.write(StoreDirectory.FAMILY, "voice2.wav.enc", "secret audio".toByteArray())
        val storeB = EncryptedFileStore(root, InMemoryKeyManager())
        assertThat(storeB.read(StoreDirectory.FAMILY, "voice2.wav.enc"))
            .isEqualTo(FileStoreResult.Failed(FileStoreError.CORRUPT))
    }

    @Test
    fun badMagicUnsupportedVersionAndMissingFileReported() {
        val (root, store) = newStore()
        val inbox = File(root, "inbox").apply { mkdirs() }
        File(inbox, "bad_magic.wav.enc").writeBytes("XXXX\u0001012345678901abcd".toByteArray())
        File(inbox, "bad_ver.wav.enc").writeBytes("PURI\u0009012345678901abcd".toByteArray())

        assertThat(store.read(StoreDirectory.INBOX, "missing.wav.enc"))
            .isEqualTo(FileStoreResult.Failed(FileStoreError.NOT_FOUND))
        assertThat(store.read(StoreDirectory.INBOX, "bad_magic.wav.enc"))
            .isEqualTo(FileStoreResult.Failed(FileStoreError.BAD_MAGIC))
        assertThat(store.read(StoreDirectory.INBOX, "bad_ver.wav.enc"))
            .isEqualTo(FileStoreResult.Failed(FileStoreError.UNSUPPORTED_VERSION))
    }

    @Test
    fun deleteExistsListAndInvalidNameBehaveProperly() {
        val (root, store) = newStore()
        store.write(StoreDirectory.INBOX, "item2.wav.enc", byteArrayOf(2))
        store.write(StoreDirectory.INBOX, "item1.wav.enc", byteArrayOf(1))
        File(File(root, "inbox"), "item1.wav.enc.tmp").writeBytes(byteArrayOf(0))

        assertThat(store.exists(StoreDirectory.INBOX, "item1.wav.enc")).isTrue()
        assertThat(store.list(StoreDirectory.INBOX)).containsExactly("item1.wav.enc", "item2.wav.enc").inOrder()
        assertThat(store.delete(StoreDirectory.INBOX, "item1.wav.enc")).isTrue()
        assertThat(store.exists(StoreDirectory.INBOX, "item1.wav.enc")).isFalse()

        assertThat(store.write(StoreDirectory.INBOX, "../bad.wav.enc", byteArrayOf(1)))
            .isEqualTo(FileStoreResult.Failed(FileStoreError.INVALID_NAME))
        assertThat(store.read(StoreDirectory.INBOX, "sub/bad.wav.enc"))
            .isEqualTo(FileStoreResult.Failed(FileStoreError.INVALID_NAME))
    }
}
