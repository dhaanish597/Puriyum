package app.puriyum.core.ml

import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InputStream

class ModelAssetLoaderTest {
    @get:Rule
    val tempFolder: TemporaryFolder = TemporaryFolder()

    @Test
    fun `copies and verifies good asset and reuses valid file on second call`() {
        val bytes = "puriyum-model-bytes".encodeToByteArray()
        val digest = ModelFileVerifier.sha256Hex(ByteArrayInputStream(bytes))
        val entry =
            ModelEntry(
                file = "test_encoder.onnx",
                sha256 = digest,
                sizeBytes = bytes.size.toLong(),
                role = MlConfig.ROLE_ENCODER_INT8,
            )
        val target = File(tempFolder.root, "models/${entry.file}")
        var openCount = 0

        val first =
            ModelFileVerifier.copyAndVerify(entry, target) {
                openCount++
                ByteArrayInputStream(bytes)
            }
        val second =
            ModelFileVerifier.copyAndVerify(entry, target) {
                openCount++
                ByteArrayInputStream(bytes)
            }

        assertThat(first).isInstanceOf(ModelLoadResult.Loaded::class.java)
        assertThat(second).isInstanceOf(ModelLoadResult.Loaded::class.java)
        assertThat(target.readBytes()).isEqualTo(bytes)
        assertThat(openCount).isEqualTo(1)
    }

    @Test
    fun `tampered asset returns checksum mismatch and leaves no temp or target file`() {
        val goodBytes = "good-model".encodeToByteArray()
        val tamperedBytes = "evil-model".encodeToByteArray()
        val expectedDigest = ModelFileVerifier.sha256Hex(ByteArrayInputStream(goodBytes))
        val entry =
            ModelEntry(
                file = "test_encoder.onnx",
                sha256 = expectedDigest,
                sizeBytes = goodBytes.size.toLong(),
                role = MlConfig.ROLE_ENCODER_INT8,
            )
        val target = File(tempFolder.root, "models/${entry.file}")

        val result = ModelFileVerifier.copyAndVerify(entry, target) { ByteArrayInputStream(tamperedBytes) }

        assertThat(result).isInstanceOf(ModelLoadResult.ChecksumMismatch::class.java)
        val mismatch = result as ModelLoadResult.ChecksumMismatch
        assertThat(mismatch.expected).isEqualTo(expectedDigest)
        assertThat(mismatch.actual).isNotEqualTo(expectedDigest)
        assertThat(target.exists()).isFalse()
        assertThat(target.parentFile?.listFiles().orEmpty()).isEmpty()
    }

    @Test
    fun `io error mid stream deletes temp file and returns IoError`() {
        val entry =
            ModelEntry(
                file = "test_encoder.onnx",
                sha256 = "0".repeat(64),
                sizeBytes = 100L,
                role = MlConfig.ROLE_ENCODER_INT8,
            )
        val target = File(tempFolder.root, "models/${entry.file}")
        val failingStream =
            object : InputStream() {
                private var reads = 0

                override fun read(): Int {
                    reads++
                    if (reads > 4) throw IOException("simulated read error")
                    return 0x42
                }
            }

        val result = ModelFileVerifier.copyAndVerify(entry, target) { failingStream }

        assertThat(result).isInstanceOf(ModelLoadResult.IoError::class.java)
        assertThat(target.exists()).isFalse()
        assertThat(target.parentFile?.listFiles().orEmpty()).isEmpty()
    }

    @Test
    fun `unsafe file names with null byte are rejected`() {
        val entry =
            ModelEntry(
                file = "safe\u0000.onnx",
                sha256 = "0".repeat(64),
                sizeBytes = 1L,
                role = MlConfig.ROLE_ENCODER_INT8,
            )
        val target = File(tempFolder.root, "models/safe.onnx")

        val result = ModelFileVerifier.copyAndVerify(entry, target) { ByteArrayInputStream(byteArrayOf(1)) }

        assertThat(result).isInstanceOf(ModelLoadResult.IoError::class.java)
    }

    @Test
    fun `corrupted local file is replaced when valid asset is available`() {
        val goodBytes = "fresh-good-model".encodeToByteArray()
        val digest = ModelFileVerifier.sha256Hex(ByteArrayInputStream(goodBytes))
        val entry =
            ModelEntry(
                file = "test_encoder.onnx",
                sha256 = digest,
                sizeBytes = goodBytes.size.toLong(),
                role = MlConfig.ROLE_ENCODER_INT8,
            )
        val modelsDir = tempFolder.newFolder("models")
        val target = File(modelsDir, entry.file)
        target.writeBytes("corrupted".encodeToByteArray())

        val verifyBefore = ModelFileVerifier.verifyExistingFile(target, entry)
        assertThat(verifyBefore).isInstanceOf(ModelLoadResult.ChecksumMismatch::class.java)

        val result = ModelFileVerifier.copyAndVerify(entry, target) { ByteArrayInputStream(goodBytes) }
        assertThat(result).isInstanceOf(ModelLoadResult.Loaded::class.java)
        assertThat(target.readBytes()).isEqualTo(goodBytes)
    }

    @Test
    fun `missing asset returns missing result`() {
        val entry =
            ModelEntry(
                file = "whisper_tiny_encoder_fp32.onnx",
                sha256 = "0".repeat(64),
                sizeBytes = 100L,
                role = MlConfig.ROLE_ENCODER_FP32,
            )
        val target = File(tempFolder.root, "models/${entry.file}")

        val nullResult = ModelFileVerifier.copyAndVerify(entry, target) { null }
        val fnfResult = ModelFileVerifier.copyAndVerify(entry, target) { throw FileNotFoundException("absent") }

        assertThat(nullResult).isEqualTo(ModelLoadResult.Missing(entry.file))
        assertThat(fnfResult).isEqualTo(ModelLoadResult.Missing(entry.file))
    }

    @Test
    fun `unsafe file names with path traversal are rejected`() {
        val entry =
            ModelEntry(
                file = "../escape.onnx",
                sha256 = "0".repeat(64),
                sizeBytes = 1L,
                role = MlConfig.ROLE_ENCODER_INT8,
            )
        val target = File(tempFolder.root, "models/safe.onnx")

        val result = ModelFileVerifier.copyAndVerify(entry, target) { ByteArrayInputStream(byteArrayOf(1)) }

        assertThat(result).isInstanceOf(ModelLoadResult.IoError::class.java)
    }

    @Test
    fun `real manifest and committed int8 model match checksum and size`() {
        val manifestFile = resolveAssetFile("app/src/main/assets/models/manifest.json")
        val modelFile = resolveAssetFile("app/src/main/assets/models/whisper_tiny_encoder_int8.onnx")

        val manifest = ModelManifest.parse(manifestFile.readText())
        val int8Entry = manifest.findByRole(MlConfig.ROLE_ENCODER_INT8)
        assertThat(int8Entry).isNotNull()
        val verified = ModelFileVerifier.verifyExistingFile(modelFile, requireNotNull(int8Entry))
        assertThat(verified).isInstanceOf(ModelLoadResult.Loaded::class.java)
    }

    private fun resolveAssetFile(repoRelativePath: String): File {
        val fromModule = File("../../$repoRelativePath")
        if (fromModule.isFile) return fromModule
        return File(repoRelativePath)
    }
}
