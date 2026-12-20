package app.puriyum.eval

import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardOpenOption
import kotlin.system.exitProcess

/** Entry point for the `:tools:eval` offline evaluation command line. */
suspend fun main(args: Array<String>) {
    val config =
        when (val parsed = EvalCli.parseArgs(args)) {
            is ParseResult.Failure -> fail(parsed.message)
            is ParseResult.Success -> parsed.config
        }
    val dataset =
        when (val loaded = DatasetLoader.load(config.dataDir)) {
            is DatasetLoadResult.Failure -> fail(loaded.reason)
            is DatasetLoadResult.Success -> loaded.dataset
        }
    val report = runWithEncoder(dataset, config)
    println(EvalMetricsCalculator.formatConsoleTable(report))
    config.outFile?.let { writeMarkdownReport(it, report) }
}

private suspend fun runWithEncoder(dataset: Dataset, config: EvalConfig): EvalReport {
    val runner = EvalRunner()
    return when (config.encoder) {
        EncoderKind.MFCC -> {
            runner.run(dataset, config, encoder = null)
        }

        EncoderKind.WHISPER_TINY -> {
            if (!Files.isRegularFile(config.modelPath)) {
                fail("Whisper encoder model not found: ${config.modelPath}")
            }
            JvmWhisperEncoder(config.modelPath).use { encoder ->
                encoder.warmUp()
                runner.run(dataset, config, encoder = encoder)
            }
        }
    }
}

private fun writeMarkdownReport(outFile: Path, report: EvalReport) {
    outFile.parent?.let { Files.createDirectories(it) }
    val section = EvalMetricsCalculator.formatMarkdownSection(report)
    if (!Files.exists(outFile)) {
        val header =
            buildString {
                appendLine("# Puriyum Evaluation Report")
                appendLine()
                appendLine(
                    "Measured offline by `:tools:eval`. Every number below comes from a real run; " +
                        "unmeasured targets are not filled in.",
                )
                appendLine()
            }
        Files.writeString(outFile, header + section, Charsets.UTF_8)
    } else {
        Files.writeString(outFile, "\n$section", Charsets.UTF_8, StandardOpenOption.APPEND)
    }
    println("Wrote Markdown report section to $outFile")
}

private fun fail(message: String): Nothing {
    System.err.println(message)
    exitProcess(1)
}
