package com.kibotu.ruler.diff

import java.io.File
import java.io.PrintStream
import kotlin.system.exitProcess

private const val USAGE = """Usage: ruler-diff [--min-delta BYTES] <old report.json> <new report.json>

Prints what changed in app size between two Ruler reports: the totals, the components and owners
that moved, and the ProGuard rules that came or went.

  --min-delta BYTES  Hide components and owners that moved less than this. Default: 1000. 0 shows all.
"""

private const val DEFAULT_MIN_DELTA = 1_000L

fun main(args: Array<String>) {
    exitProcess(run(args.toList(), System.out, System.err))
}

/** @return The exit code: 0 when it printed a diff, 2 when it could not. */
internal fun run(args: List<String>, out: PrintStream, err: PrintStream): Int {
    if (args.any { it == "--help" || it == "-h" }) {
        out.print(USAGE)
        return 0
    }
    var minDelta = DEFAULT_MIN_DELTA
    val files = mutableListOf<String>()
    val remaining = args.iterator()
    while (remaining.hasNext()) {
        when (val arg = remaining.next()) {
            "--min-delta" -> minDelta = remaining.takeIf { it.hasNext() }?.next()?.toLongOrNull()?.takeIf { it >= 0 }
                ?: return usageError(err, "--min-delta needs a number of bytes, 0 or more.")
            else -> files += arg
        }
    }
    if (files.size != 2) return usageError(err, "Give me two reports, the old one first.")

    val (old, new) = files.map { path ->
        val file = File(path)
        if (!file.isFile) return usageError(err, "There is no report at $path.")
        runCatching { Report.parse(file.readText()) }.getOrElse {
            return usageError(err, "$path is not a Ruler report.json: ${it.message?.lineSequence()?.first()}")
        }
    }
    out.print(DiffText.render(ReportDiff(old, new), minDelta))
    return 0
}

private fun usageError(err: PrintStream, message: String): Int {
    err.println(message)
    err.println()
    err.print(USAGE)
    return 2
}
