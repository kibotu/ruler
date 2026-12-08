package com.kibotu.ruler.report

import com.google.common.truth.Truth.assertThat
import com.kibotu.ruler.model.AppComponent
import com.kibotu.ruler.model.AppFile
import com.kibotu.ruler.model.AppReport
import com.kibotu.ruler.model.ComponentType
import com.kibotu.ruler.model.FileType
import com.kibotu.ruler.model.ResourceType
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

/** Drives the Insights tab in headless Chrome. See [HeadlessChrome]. */
class InsightsTabTest {

    @TempDir
    lateinit var tempDir: File

    @Test
    fun `largest source files are classes, not native libraries or resources`() {
        val charts = Json.parseToJsonElement(HeadlessChrome.run(report, DRIVER, tempDir)).jsonObject
        fun names(chart: String) = charts.getValue(chart).jsonArray.map { it.jsonPrimitive.content }

        // The classes, biggest first, even though the native library and the font are bigger.
        assertThat(names("source")).containsExactly("com.example.Big", "com.example.Small").inOrder()
        // Assets keep what they had: the asset and the drawable.
        assertThat(names("assets")).containsExactly("/assets/data.bin", "/res/drawable/icon.png")
    }

    private companion object {
        val report = AppReport(
            name = "com.example.app", version = "1", variant = "release", downloadSize = 100, installSize = 200,
            components = listOf(
                AppComponent(
                    name = ":lib", type = ComponentType.INTERNAL, downloadSize = 10, installSize = 100,
                    files = listOf(
                        AppFile("com.example.Small", FileType.CLASS, 5, 10),
                        AppFile("com.example.Big", FileType.CLASS, 50, 100),
                        AppFile("/lib/arm64-v8a/libbig.so", FileType.NATIVE_LIB, 500, 5_000),
                        AppFile("/res/font/inter.ttf", FileType.RESOURCE, 300, 400, resourceType = ResourceType.FONT),
                        AppFile("/assets/data.bin", FileType.ASSET, 20, 30),
                        AppFile("/res/drawable/icon.png", FileType.RESOURCE, 5, 6, resourceType = ResourceType.DRAWABLE),
                    ),
                ),
            ),
            dynamicFeatures = emptyList(),
        )

        val DRIVER = """
            function names(id){return [].map.call(document.querySelectorAll('#'+id+' .hbar-label span:first-child'),function(e){return e.textContent.trim();});}
            document.querySelector('.tab[data-tab="insights"]').click();
            var pre=document.createElement('pre'); pre.id='out';
            pre.textContent=JSON.stringify({source:names('topFilesChart'),assets:names('topAssetsChart')});
            document.body.appendChild(pre);
        """.trimIndent()
    }
}
