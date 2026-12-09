package com.kibotu.ruler.diff

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.PrintStream

class DiffTextTest {

    @Test
    fun `the diff reads top to bottom, with what moved most first`() {
        val old = report(
            component("androidx.core:core:1.3.2", 100_000, owner = "google"),
            component(":lib", 400_000, owner = "team-a", flags = listOf(flag("-keep class a.**", "NO_MATCH"))),
            version = "1.0",
        )
        val new = report(
            component("androidx.core:core:1.5.0", 130_000, owner = "google"),
            component(":lib", 640_000, owner = "team-a", flags = listOf(flag("-keep class com.example.** { *; }", "CROSS_DEPENDENCY", "androidx.core:core"))),
            version = "1.1",
        )

        assertThat(DiffText.render(ReportDiff(old, new), minDelta = 1_000)).isEqualTo(
            """
            com.example release  1.0 → 1.1

            Download  500.0 KB → 770.0 KB  +270.0 KB (+54.0%)
            Install   1.00 MB → 1.54 MB  +540.0 KB (+54.0%)

            Components (download size)
              +240.0 KB  :lib
               +30.0 KB  androidx.core:core  1.3.2 → 1.5.0

            Owners (download size)
              +240.0 KB  team-a
               +30.0 KB  google

            ProGuard rules
              new   :lib  cross dependency  -keep class com.example.** { *; } (reaches androidx.core:core)
              gone  :lib  no match  -keep class a.**

            """.trimIndent(),
        )
    }

    @Test
    fun `small moves are hidden and counted, but a dependency coming or going never is`() {
        val old = report(component(":a", 10_000), component(":b", 10_000), component("com.gone:lib:1", 200))
        val new = report(component(":a", 10_300), component(":b", 10_400), component("com.new:lib:1", 100))

        val text = DiffText.render(ReportDiff(old, new), minDelta = 1_000)

        assertThat(text).contains("com.new:lib 1  (new)")
        assertThat(text).contains("com.gone:lib 1  (gone)")
        assertThat(text).contains("(2 more under 1.0 KB hidden)")
        assertThat(text).doesNotContain("  :a")
        assertThat(DiffText.render(ReportDiff(old, new), minDelta = 0)).contains("  :a")
    }

    @Test
    fun `an unchanged app says so, and has nothing else to say`() {
        val same = report(component(":app", 1_000, owner = "app"))

        assertThat(DiffText.render(ReportDiff(same, same), minDelta = 1_000)).isEqualTo(
            "com.example release\n\nDownload  1.0 KB → 1.0 KB  no change\nInstall   2.0 KB → 2.0 KB  no change\n",
        )
    }

    @Test
    fun `it says when the rules cannot be compared`() {
        val text = DiffText.render(
            ReportDiff(report(component(":a", 1, flags = emptyList())), report(component(":a", 1))),
            minDelta = 1_000,
        )

        assertThat(text).contains("Not compared: only one of the reports has rule data.")
    }

    @Test
    fun `sizes use decimal units, like the thresholds`() {
        assertThat(DiffText.size(999)).isEqualTo("999 B")
        assertThat(DiffText.size(1_000)).isEqualTo("1.0 KB")
        assertThat(DiffText.size(15_000_000)).isEqualTo("15.00 MB")
    }

    @Test
    fun `it prints a diff of two report files`(@TempDir dir: File) {
        val old = dir.resolve("old.json").apply { writeText(json(100)) }
        val new = dir.resolve("new.json").apply { writeText(json(5_000)) }

        val result = invoke("--min-delta", "0", old.path, new.path)

        assertThat(result.code).isEqualTo(0)
        assertThat(result.out).contains("+4.9 KB")
        assertThat(result.err).isEmpty()
    }

    @Test
    fun `a mistake gets a message and the usage, and exit code 2`(@TempDir dir: File) {
        val report = dir.resolve("report.json").apply { writeText(json(1)) }
        val notJson = dir.resolve("nope.json").apply { writeText("hello") }

        assertThat(invoke(report.path).err).contains("Give me two reports")
        assertThat(invoke(report.path, dir.resolve("missing.json").path).err).contains("There is no report at")
        assertThat(invoke(report.path, notJson.path).err).contains("is not a Ruler report.json")
        assertThat(invoke("--min-delta", "lots", report.path, report.path).err).contains("--min-delta needs a number")
        assertThat(invoke(report.path).code).isEqualTo(2)
        assertThat(invoke(report.path).err).contains("Usage: ruler-diff")
    }

    @Test
    fun `help prints the usage and succeeds`() {
        val result = invoke("--help")

        assertThat(result.code).isEqualTo(0)
        assertThat(result.out).contains("Usage: ruler-diff")
    }

    private fun json(download: Long) =
        """{"name":"com.example","version":"1.0","variant":"release","downloadSize":$download,"installSize":$download,
            "components":[{"name":":app","type":"INTERNAL","downloadSize":$download,"installSize":$download,"files":null}]}"""

    private class Result(val code: Int, val out: String, val err: String)

    private fun invoke(vararg args: String): Result {
        val out = ByteArrayOutputStream()
        val err = ByteArrayOutputStream()
        val code = run(args.toList(), PrintStream(out), PrintStream(err))
        return Result(code, out.toString(), err.toString())
    }
}
