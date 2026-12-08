package com.kibotu.ruler.analysis.bloaty

import com.kibotu.ruler.analysis.apk.ApkEntry
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

private const val CSV_COLUMNS = 3

/** Bloaty is slow on huge libraries, but a hung process must not hang the build. */
private const val TIMEOUT_MINUTES = 5L

/** Reads native library size per compile unit with the Bloaty CLI. */
class Bloaty(
    path: String? = null,
    private val log: (String) -> Unit = {},
    private val searchPath: String = System.getenv("PATH").orEmpty(),
) {

    private val executable: String? by lazy { path ?: onPath() }

    private var warned = false

    /** Empty when Bloaty is not installed, or the unstripped library is missing. Bloaty needs the
     *  debug symbols that stripping removes. */
    fun parseCompileUnits(bytes: ByteArray, debugFile: File?): List<ApkEntry.Default> {
        if (debugFile == null) return emptyList()
        val bloaty = executable ?: return emptyList<ApkEntry.Default>().also { warnMissing() }

        val library = File.createTempFile("native-lib", ".so")
        try {
            library.writeBytes(bytes)
            return run(
                bloaty,
                "--debug-file=${debugFile.absolutePath}",
                library.absolutePath,
                "-d", "compileunits",
                "-n", "0",
                "--csv",
            ).mapNotNull { line ->
                val columns = line.split(",")
                if (columns.size != CSV_COLUMNS) return@mapNotNull null
                val size = columns.last().toLongOrNull() ?: return@mapNotNull null
                ApkEntry.Default(columns.first().substringAfter("../.."), size, size)
            }
        } finally {
            library.delete()
        }
    }

    /** Looks the way a shell does, so that it works wherever Gradle does, without `which`. */
    private fun onPath(): String? = searchPath
        .split(File.pathSeparator)
        .filter(String::isNotEmpty)
        .flatMap { dir -> listOf("bloaty", "bloaty.exe").map { File(dir, it) } }
        .firstOrNull { it.isFile && it.canExecute() }
        ?.path

    private fun warnMissing() {
        if (warned) return
        warned = true
        log("Skipping the native breakdown: Bloaty is not on the PATH. Install it or set ruler { bloatyPath }.")
    }

    /**
     * Merges stderr into stdout so that a chatty command cannot fill the error pipe and block.
     * Output is read on another thread, so the timeout also covers a command that never closes it.
     */
    private fun run(vararg command: String): List<String> = try {
        val process = ProcessBuilder(*command)
            .redirectErrorStream(true)
            .start()
        var output = emptyList<String>()
        val reader = Thread { output = process.inputStream.bufferedReader().use { it.readLines() } }
            .apply { isDaemon = true; start() }
        if (process.waitFor(TIMEOUT_MINUTES, TimeUnit.MINUTES)) {
            reader.join()
            output
        } else {
            process.destroyForcibly() // Bloaty analysis is optional, so a stuck run counts as none.
            emptyList()
        }
    } catch (_: IOException) {
        emptyList() // The command is not on this machine. Bloaty analysis is optional.
    }
}
