package com.kibotu.ruler.report

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import com.kibotu.ruler.model.AppReport
import org.junit.jupiter.api.Assumptions.assumeTrue
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Opens the real report page in headless Chrome with a driver script appended, and returns what
 * the driver wrote into `<pre id="out">`. Tests that use it are skipped where no Chrome is found;
 * set `CHROME_BIN` to point at one. GitHub's Ubuntu runners have it.
 */
internal object HeadlessChrome {

    fun run(report: AppReport, driver: String, dir: File): String {
        val chrome = findChrome()
        assumeTrue(chrome != null, "No Chrome found; set CHROME_BIN to run the report page tests")

        val page = HtmlReporter().write(report, dir)
        val driven = dir.resolve("driven.html")
        driven.writeText(page.readText().replace("</body>", "<script>$driver</script></body>"))

        val process = ProcessBuilder(
            chrome!!, "--headless=new", "--disable-gpu", "--no-sandbox", "--virtual-time-budget=8000",
            "--user-data-dir=${dir.resolve("profile").absolutePath}", "--dump-dom", driven.toURI().toString(),
        ).redirectErrorStream(false).start()
        val dom = process.inputStream.bufferedReader().readText()
        assertThat(process.waitFor(60, TimeUnit.SECONDS)).isTrue()

        val out = Regex("""<pre id="out">(.*?)</pre>""", RegexOption.DOT_MATCHES_ALL).find(dom)?.groupValues?.get(1)
        assertWithMessage("The driver did not report. Chrome said:\n${dom.take(500)}").that(out).isNotNull()
        return out!!.replace("&quot;", "\"").replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&")
    }

    private fun findChrome(): String? = listOfNotNull(
        System.getenv("CHROME_BIN"),
        "/Applications/Google Chrome.app/Contents/MacOS/Google Chrome",
        "/usr/bin/google-chrome", "/usr/bin/google-chrome-stable", "/usr/bin/chromium", "/usr/bin/chromium-browser",
    ).firstOrNull { File(it).canExecute() }
}
