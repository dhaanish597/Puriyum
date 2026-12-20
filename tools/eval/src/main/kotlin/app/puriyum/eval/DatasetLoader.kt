package app.puriyum.eval

import app.puriyum.core.model.PhraseId
import java.nio.file.Files
import java.nio.file.Path
import kotlin.streams.asSequence

/** Deterministically sorted takes for one phrase of one speaker. */
data class PhraseTakes(
    val phraseId: PhraseId,
    val wavFiles: List<Path>,
)

/** Deterministically sorted phrase recordings for one speaker. */
data class SpeakerDataset(
    val speakerId: String,
    val phrases: List<PhraseTakes>,
)

/** Complete dataset layout `datasets/<name>/<speaker>/<phraseId>/<n>.wav`. */
data class Dataset(
    val name: String,
    val speakers: List<SpeakerDataset>,
)

/** Outcome of scanning a dataset directory. */
sealed interface DatasetLoadResult {
    data class Success(
        val dataset: Dataset,
    ) : DatasetLoadResult

    data class Failure(
        val reason: String,
    ) : DatasetLoadResult
}

/** Scans and deterministically orders WAV files matching `<root>/<speaker>/<phraseId>/<n>.wav`. */
object DatasetLoader {
    fun load(root: Path): DatasetLoadResult {
        if (!Files.isDirectory(root)) {
            return DatasetLoadResult.Failure("Dataset directory does not exist: $root")
        }
        val speakerDirs = listDirectoriesSorted(root)
        val speakers = speakerDirs.mapNotNull { loadSpeaker(it) }
        if (speakers.isEmpty()) {
            return DatasetLoadResult.Failure("No speaker folders with WAV files found under: $root")
        }
        val name = root.fileName?.toString() ?: root.toString()
        return DatasetLoadResult.Success(Dataset(name = name, speakers = speakers))
    }

    private fun loadSpeaker(speakerDir: Path): SpeakerDataset? {
        val phraseDirs = listDirectoriesSorted(speakerDir)
        val phrases =
            phraseDirs.mapNotNull { phraseDir ->
                val wavs = listWavsSorted(phraseDir)
                if (wavs.isEmpty()) {
                    null
                } else {
                    PhraseTakes(PhraseId(phraseDir.fileName.toString()), wavs)
                }
            }
        return if (phrases.isEmpty()) {
            null
        } else {
            SpeakerDataset(speakerDir.fileName.toString(), phrases)
        }
    }

    private fun listDirectoriesSorted(dir: Path): List<Path> =
        Files.list(dir).use { stream ->
            stream
                .asSequence()
                .filter { Files.isDirectory(it) }
                .sortedBy { it.fileName.toString() }
                .toList()
        }

    private fun listWavsSorted(dir: Path): List<Path> =
        Files.list(dir).use { stream ->
            stream
                .asSequence()
                .filter { Files.isRegularFile(it) && it.fileName.toString().endsWith(".wav", ignoreCase = true) }
                .sortedWith(takeComparator)
                .toList()
        }

    private val takeComparator: Comparator<Path> =
        Comparator { a, b ->
            val stemA =
                a.fileName
                    .toString()
                    .removeSuffix(".wav")
                    .removeSuffix(".WAV")
            val stemB =
                b.fileName
                    .toString()
                    .removeSuffix(".wav")
                    .removeSuffix(".WAV")
            val numA = stemA.toIntOrNull()
            val numB = stemB.toIntOrNull()
            when {
                numA != null && numB != null -> numA.compareTo(numB)
                else -> stemA.compareTo(stemB)
            }
        }
}
