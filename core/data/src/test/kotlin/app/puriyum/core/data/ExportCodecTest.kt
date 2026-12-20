package app.puriyum.core.data

import app.puriyum.core.data.codec.FloatCodec
import app.puriyum.core.data.export.ExportBundle
import app.puriyum.core.data.export.ExportCodec
import app.puriyum.core.data.export.ExportCounts
import app.puriyum.core.data.export.ExportError
import app.puriyum.core.data.export.ExportManifest
import app.puriyum.core.data.export.ExportModel
import app.puriyum.core.data.export.ExportPhrase
import app.puriyum.core.data.export.ExportResult
import app.puriyum.core.data.export.ImportError
import app.puriyum.core.data.export.ImportResult
import com.google.common.truth.Truth.assertThat
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.security.SecureRandom
import java.util.Base64
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

class ExportCodecTest {
    private val codec = ExportCodec(SecureRandom(byteArrayOf(1, 2, 3, 4)))
    private val json = Json { ignoreUnknownKeys = false }

    @Test
    fun pairingCodeIsAlwaysSixDigits() {
        repeat(20) {
            val code = codec.generatePairingCode()
            assertThat(code.length).isEqualTo(6)
            assertThat(codec.isValidPairingCode(code)).isTrue()
        }
        assertThat(codec.isValidPairingCode("12345")).isFalse()
        assertThat(codec.isValidPairingCode("12345a")).isFalse()
        assertThat(codec.isValidPairingCode("1234567")).isFalse()
    }

    @Test
    fun roundTripWithModelPreservesAllEntries() {
        val bundle = sampleBundle(includeModel = true)
        val code = "482913"
        val encoded = codec.encode(bundle, code) as ExportResult.Ok
        assertThat(encoded.bytes.copyOfRange(0, 4)).isEqualTo("PURM".toByteArray(Charsets.US_ASCII))
        assertThat(encoded.bytes[4]).isEqualTo(ExportCodec.FORMAT_VERSION.toByte())

        val decoded = codec.decode(encoded.bytes, code) as ImportResult.Ok
        assertThat(decoded.bundle.manifest).isEqualTo(bundle.manifest)
        assertThat(decoded.bundle.phrases).isEqualTo(bundle.phrases)
        assertThat(decoded.bundle.model).isEqualTo(bundle.model)
        assertThat(decoded.bundle.takes.keys).isEqualTo(bundle.takes.keys)
        assertThat(decoded.bundle.takes["take-1.wav"]).isEqualTo(bundle.takes["take-1.wav"])
        assertThat(decoded.bundle.familyVoices["water.wav"]).isEqualTo(bundle.familyVoices["water.wav"])
    }

    @Test
    fun roundTripWithoutModelSucceeds() {
        val bundle = sampleBundle(includeModel = false)
        val code = "007123"
        val encoded = codec.encode(bundle, code) as ExportResult.Ok
        val decoded = codec.decode(encoded.bytes, code) as ImportResult.Ok
        assertThat(decoded.bundle.model).isNull()
        assertThat(decoded.bundle.manifest.counts.hasModel).isFalse()
    }

    @Test
    fun wrongCodeFailsAuthentication() {
        val encoded = codec.encode(sampleBundle(includeModel = true), "111222") as ExportResult.Ok
        val decoded = codec.decode(encoded.bytes, "999888") as ImportResult.Failed
        assertThat(decoded.error).isEqualTo(ImportError.DECRYPT_FAILED)
    }

    @Test
    fun tamperedCiphertextAndHeaderFail() {
        val code = "314159"
        val encoded = (codec.encode(sampleBundle(includeModel = false), code) as ExportResult.Ok).bytes

        val tamperedBody = encoded.copyOf()
        tamperedBody[tamperedBody.lastIndex] = (tamperedBody[tamperedBody.lastIndex].toInt() xor 0xFF).toByte()
        assertThat((codec.decode(tamperedBody, code) as ImportResult.Failed).error)
            .isEqualTo(ImportError.DECRYPT_FAILED)

        val tamperedSalt = encoded.copyOf()
        tamperedSalt[5] = (tamperedSalt[5].toInt() xor 0x01).toByte()
        assertThat((codec.decode(tamperedSalt, code) as ImportResult.Failed).error)
            .isEqualTo(ImportError.DECRYPT_FAILED)

        val tamperedIv = encoded.copyOf()
        tamperedIv[22] = (tamperedIv[22].toInt() xor 0x01).toByte()
        assertThat((codec.decode(tamperedIv, code) as ImportResult.Failed).error)
            .isEqualTo(ImportError.DECRYPT_FAILED)
    }

    @Test
    fun invalidMagicVersionAndTruncationRejected() {
        val code = "654321"
        val encoded = (codec.encode(sampleBundle(includeModel = false), code) as ExportResult.Ok).bytes

        val badMagic = encoded.copyOf().also { it[0] = 'X'.code.toByte() }
        assertThat((codec.decode(badMagic, code) as ImportResult.Failed).error).isEqualTo(ImportError.BAD_MAGIC)

        val badVersion = encoded.copyOf().also { it[4] = 99 }
        assertThat((codec.decode(badVersion, code) as ImportResult.Failed).error)
            .isEqualTo(ImportError.UNSUPPORTED_VERSION)

        val truncated = encoded.copyOfRange(0, ExportCodec.HEADER_BYTES + 4)
        assertThat((codec.decode(truncated, code) as ImportResult.Failed).error)
            .isEqualTo(ImportError.INVALID_ARCHIVE)

        val fourByteMagic = "PURM".toByteArray(Charsets.US_ASCII)
        assertThat((codec.decode(fourByteMagic, code) as ImportResult.Failed).error)
            .isEqualTo(ImportError.INVALID_ARCHIVE)
    }

    @Test
    fun zipSlipAndUnexpectedEntriesAreRejected() {
        val code = "271828"
        val maliciousPaths =
            listOf(
                "../evil.wav",
                "takes/../../evil.wav",
                "/etc/passwd",
                "takes\\evil.wav",
                "other/file.txt",
            )
        maliciousPaths.forEach { badPath ->
            val archive = encryptRawZip(zipWithEntries(mapOf(badPath to byteArrayOf(1, 2, 3))), code)
            val result = codec.decode(archive, code) as ImportResult.Failed
            assertThat(result.error).isEqualTo(ImportError.UNSAFE_ENTRY)
        }
    }

    @Test
    fun countMismatchRejected() {
        val code = "123456"
        val manifest =
            ExportManifest(
                appVersion = "1.0.0",
                encoderId = "whisper-tiny",
                featureVersion = 1,
                createdAt = 1000L,
                counts = ExportCounts(phrases = 1, takes = 2, familyVoices = 0, hasModel = false),
            )
        val phrases = listOf(samplePhrase().copy(familyVoiceFile = null))
        val manifestBytes = json.encodeToString(ExportManifest.serializer(), manifest).toByteArray()
        val phrasesBytes = json.encodeToString(ListSerializer(ExportPhrase.serializer()), phrases).toByteArray()
        val zip =
            zipWithEntries(
                mapOf(
                    "manifest.json" to manifestBytes,
                    "phrases.json" to phrasesBytes,
                    "takes/only-one.wav" to byteArrayOf(9, 8, 7),
                ),
            )
        val result = codec.decode(encryptRawZip(zip, code), code) as ImportResult.Failed
        assertThat(result.error).isEqualTo(ImportError.COUNT_MISMATCH)
    }

    @Test
    fun encodeRejectsInvalidCodeAndBadFilename() {
        val bundle = sampleBundle(includeModel = false)
        assertThat((codec.encode(bundle, "12") as ExportResult.Failed).error).isEqualTo(ExportError.INVALID_CODE)

        val badBundle = bundle.copy(takes = mapOf("../escape.wav" to byteArrayOf(1)))
        val failed = codec.encode(badBundle, "123456") as ExportResult.Failed
        assertThat(failed.error).isEqualTo(ExportError.INVALID_BUNDLE)
    }

    @Test
    fun encodeAndDecodeRejectInvalidPhraseMetadata() {
        val code = "123456"
        val invalidPhrases =
            listOf(
                samplePhrase().copy(familyVoiceFile = "../../keys/db.key.enc"),
                samplePhrase().copy(familyVoiceFile = "missing.wav"),
                samplePhrase().copy(source = "UNKNOWN"),
                samplePhrase().copy(id = " "),
                samplePhrase().copy(textTa = ""),
                samplePhrase().copy(categoryId = " "),
            )
        invalidPhrases.forEach { badPhrase ->
            val bundle = sampleBundle(includeModel = false).copy(phrases = listOf(badPhrase))
            assertThat((codec.encode(bundle, code) as ExportResult.Failed).error)
                .isEqualTo(ExportError.INVALID_BUNDLE)
            val archive = encryptRawZip(zipForBundle(bundle), code)
            assertThat((codec.decode(archive, code) as ImportResult.Failed).error)
                .isEqualTo(ImportError.INVALID_SCHEMA)
        }
    }

    @Test
    fun encodeAndDecodeRejectDuplicatePhraseIds() {
        val code = "123456"
        val dup = listOf(samplePhrase(), samplePhrase())
        val base = sampleBundle(includeModel = false)
        val bundle =
            base.copy(
                manifest = base.manifest.copy(counts = base.manifest.counts.copy(phrases = 2)),
                phrases = dup,
            )
        assertThat((codec.encode(bundle, code) as ExportResult.Failed).error).isEqualTo(ExportError.INVALID_BUNDLE)
        val archive = encryptRawZip(zipForBundle(bundle), code)
        assertThat((codec.decode(archive, code) as ImportResult.Failed).error).isEqualTo(ImportError.INVALID_SCHEMA)
    }

    @Test
    fun encodeAndDecodeRejectInvalidModelBase64AndDimensions() {
        val code = "123456"
        val base = sampleBundle(includeModel = true)
        val validModel = base.model ?: error("expected model")
        val twoFloatBias =
            Base64.getEncoder().encodeToString(FloatCodec.encodeFloat32(floatArrayOf(1f, 2f)))
        val badModels =
            listOf(
                validModel.copy(headWeightsBase64 = "not-base64!@#"),
                validModel.copy(headBiasBase64 = "%%%"),
                validModel.copy(headWeightsBase64 = "AAAA"),
                validModel.copy(headBiasBase64 = twoFloatBias),
            )
        badModels.forEach { badModel ->
            val bundle = base.copy(model = badModel)
            assertThat((codec.encode(bundle, code) as ExportResult.Failed).error)
                .isEqualTo(ExportError.INVALID_BUNDLE)
            val archive = encryptRawZip(zipForBundle(bundle), code)
            assertThat((codec.decode(archive, code) as ImportResult.Failed).error)
                .isEqualTo(ImportError.INVALID_SCHEMA)
        }
    }

    @Test
    fun duplicateZipEntriesAreRejected() {
        val code = "123456"
        val zipBytes =
            zipWithEntries(
                mapOf(
                    "manifest.json" to "{}".toByteArray(),
                    "xanifest.json" to "{}".toByteArray(),
                ),
            )
        val placeholder = "xanifest.json".toByteArray(Charsets.US_ASCII)
        val duplicate = "manifest.json".toByteArray(Charsets.US_ASCII)
        val patched = replaceAllBytes(zipBytes, placeholder, duplicate)
        val result = codec.decode(encryptRawZip(patched, code), code) as ImportResult.Failed
        assertThat(result.error).isEqualTo(ImportError.INVALID_ARCHIVE)
    }

    private fun replaceAllBytes(
        source: ByteArray,
        target: ByteArray,
        replacement: ByteArray,
    ): ByteArray {
        val out = source.copyOf()
        var replacements = 0
        var i = 0
        while (i <= out.size - target.size) {
            if (out.copyOfRange(i, i + target.size).contentEquals(target)) {
                replacement.copyInto(out, destinationOffset = i)
                replacements++
                i += target.size
            } else {
                i++
            }
        }
        assertThat(replacements).isGreaterThan(0)
        return out
    }

    private fun sampleBundle(includeModel: Boolean): ExportBundle =
        ExportBundle(
            manifest =
                ExportManifest(
                    appVersion = "0.1.0",
                    encoderId = "whisper-tiny-int8",
                    featureVersion = 1,
                    createdAt = 1_700_000_000_000L,
                    counts = ExportCounts(phrases = 1, takes = 1, familyVoices = 1, hasModel = includeModel),
                ),
            phrases = listOf(samplePhrase()),
            takes = mapOf("take-1.wav" to byteArrayOf(1, 2, 3, 4, 5)),
            familyVoices = mapOf("water.wav" to byteArrayOf(6, 7, 8, 9)),
            model =
                if (includeModel) {
                    ExportModel(
                        version = 2,
                        createdAt = 1_700_000_000_000L,
                        encoderId = "whisper-tiny-int8",
                        phraseOrder = listOf("needs.water"),
                        headWeightsBase64 =
                            Base64.getEncoder().encodeToString(FloatCodec.encodeFloat32(floatArrayOf(0.1f, 0.2f))),
                        headBiasBase64 =
                            Base64.getEncoder().encodeToString(FloatCodec.encodeFloat32(floatArrayOf(0.5f))),
                        calibrationJson = """{"t":0.5}""",
                        metricsJson = """{"acc":0.9}""",
                    )
                } else {
                    null
                },
        )

    private fun samplePhrase(): ExportPhrase =
        ExportPhrase(
            id = "needs.water",
            textTa = "தண்ணீர் வேணும்",
            textEn = "I need water",
            spokenTa = "தண்ணீர் வேணும்",
            spokenEn = "I need water",
            categoryId = "needs",
            critical = false,
            source = "SEED",
            active = true,
            familyVoiceFile = "water.wav",
            createdAt = 1_700_000_000_000L,
            usageCount = 3,
        )

    private fun zipForBundle(bundle: ExportBundle): ByteArray {
        val entries = LinkedHashMap<String, ByteArray>()
        entries["manifest.json"] = json.encodeToString(ExportManifest.serializer(), bundle.manifest).toByteArray()
        entries["phrases.json"] =
            json.encodeToString(ListSerializer(ExportPhrase.serializer()), bundle.phrases).toByteArray()
        bundle.model?.let {
            entries["model.json"] = json.encodeToString(ExportModel.serializer(), it).toByteArray()
        }
        bundle.takes.forEach { (name, bytes) -> entries["takes/$name"] = bytes }
        bundle.familyVoices.forEach { (name, bytes) -> entries["family/$name"] = bytes }
        return zipWithEntries(entries)
    }

    private fun zipWithEntries(entries: Map<String, ByteArray>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            entries.forEach { (name, bytes) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(bytes)
                zip.closeEntry()
            }
        }
        return out.toByteArray()
    }

    private fun encryptRawZip(
        zipBytes: ByteArray,
        code: String,
    ): ByteArray {
        val salt = ByteArray(ExportCodec.SALT_BYTES) { it.toByte() }
        val iv = ByteArray(ExportCodec.IV_BYTES) { (it + 10).toByte() }
        val header = ByteArray(ExportCodec.HEADER_BYTES)
        ExportCodec.MAGIC.copyInto(header, 0)
        header[4] = ExportCodec.FORMAT_VERSION.toByte()
        salt.copyInto(header, 5)
        iv.copyInto(header, 21)

        val spec = PBEKeySpec(code.toCharArray(), salt, ExportCodec.PBKDF2_ITERATIONS, 256)
        val keyBytes = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        spec.clearPassword()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(keyBytes, "AES"), GCMParameterSpec(128, iv))
        cipher.updateAAD(header)
        return header + cipher.doFinal(zipBytes)
    }
}
