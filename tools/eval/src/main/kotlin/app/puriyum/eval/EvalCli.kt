package app.puriyum.eval

import java.nio.file.Path

/** Supported encoder modes for offline evaluation. */
enum class EncoderKind(
    val cliName: String,
    val modelEncoderId: String,
) {
    MFCC(cliName = "mfcc", modelEncoderId = "mfcc-only"),
    WHISPER_TINY(cliName = "whisper-tiny", modelEncoderId = "whisper-tiny-int8"),
    ;

    companion object {
        fun fromCliName(value: String): EncoderKind? = entries.firstOrNull { it.cliName == value }
    }
}

/** Parsed command-line configuration for an evaluation run. */
data class EvalConfig(
    val dataDir: Path,
    val encoder: EncoderKind,
    val takesPerPhrase: Int,
    val outFile: Path? = null,
    val modelPath: Path = Path.of(DEFAULT_MODEL_PATH),
    val seed: Long = DEFAULT_SEED,
) {
    companion object {
        const val DEFAULT_MODEL_PATH: String = "app/src/main/assets/models/whisper_tiny_encoder_int8.onnx"
        const val DEFAULT_SEED: Long = 1L
        const val DEFAULT_TAKES: Int = 2
    }
}

/** Outcome of parsing command-line arguments. */
sealed interface ParseResult {
    data class Success(
        val config: EvalConfig,
    ) : ParseResult

    data class Failure(
        val message: String,
    ) : ParseResult
}

/** Parses CLI flags for `:tools:eval` without external argument-parsing dependencies. */
object EvalCli {
    const val USAGE: String =
        "Usage: --data datasets/<name> --encoder mfcc|whisper-tiny --takes <K> " +
            "[--out docs/EVALUATION.md] [--model <onnx-path>] [--seed <long>]"

    fun parseArgs(args: Array<String>): ParseResult {
        val values =
            when (val collected = collectFlags(args)) {
                is FlagResult.Failure -> return ParseResult.Failure(collected.message)
                is FlagResult.Success -> collected.values
            }
        return buildConfig(values)
    }

    private sealed interface FlagResult {
        data class Success(
            val values: Map<String, String>,
        ) : FlagResult

        data class Failure(
            val message: String,
        ) : FlagResult
    }

    private fun collectFlags(args: Array<String>): FlagResult {
        val map = LinkedHashMap<String, String>()
        var i = 0
        while (i < args.size) {
            val flag = args[i]
            if (!SUPPORTED_FLAGS.contains(flag)) {
                return FlagResult.Failure("Unknown flag: $flag\n$USAGE")
            }
            if (i + 1 >= args.size) {
                return FlagResult.Failure("Missing value for flag: $flag\n$USAGE")
            }
            map[flag] = args[i + 1]
            i += 2
        }
        return FlagResult.Success(map)
    }

    private fun buildConfig(values: Map<String, String>): ParseResult {
        val error = validateRequired(values)
        if (error != null) return ParseResult.Failure(error)
        val encoder = EncoderKind.fromCliName(values.getValue("--encoder"))
        val takes = parseTakes(values["--takes"])
        val seed = parseSeed(values["--seed"])
        return when {
            encoder == null -> {
                ParseResult.Failure("Unsupported --encoder '${values["--encoder"]}'. Expected mfcc or whisper-tiny.")
            }

            takes == null -> {
                ParseResult.Failure("--takes must be an integer >= 2.")
            }

            seed == null -> {
                ParseResult.Failure("--seed must be a valid integer.")
            }

            else -> {
                ParseResult.Success(
                    EvalConfig(
                        dataDir = Path.of(values.getValue("--data")),
                        encoder = encoder,
                        takesPerPhrase = takes,
                        outFile = values["--out"]?.let { Path.of(it) },
                        modelPath = Path.of(values["--model"] ?: EvalConfig.DEFAULT_MODEL_PATH),
                        seed = seed,
                    ),
                )
            }
        }
    }

    private fun validateRequired(values: Map<String, String>): String? =
        when {
            !values.containsKey("--data") -> "Missing required --data flag\n$USAGE"
            !values.containsKey("--encoder") -> "Missing required --encoder flag\n$USAGE"
            else -> null
        }

    private fun parseTakes(raw: String?): Int? {
        if (raw == null) return EvalConfig.DEFAULT_TAKES
        val parsed = raw.toIntOrNull()
        return parsed?.takeIf { it >= MIN_TAKES_FOR_CALIBRATION }
    }

    private fun parseSeed(raw: String?): Long? = if (raw == null) EvalConfig.DEFAULT_SEED else raw.toLongOrNull()

    private const val MIN_TAKES_FOR_CALIBRATION = 2
    private val SUPPORTED_FLAGS = setOf("--data", "--encoder", "--takes", "--out", "--model", "--seed")
}
