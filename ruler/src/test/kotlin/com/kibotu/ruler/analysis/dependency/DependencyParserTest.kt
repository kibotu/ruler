package com.kibotu.ruler.analysis.dependency

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class DependencyParserTest {
    private val parser = DependencyParser()

    @Test
    fun `a jar contributes its files, classes apart from the rest`(@TempDir tempDir: File) {
        val jar = tempDir.resolve("lib.jar")
        ZipOutputStream(jar.outputStream()).use { zip ->
            listOf("com/example/Foo.class", "com/example/Legacy.CLASS", "META-INF/MANIFEST.MF", "com/example/").forEach {
                zip.putNextEntry(ZipEntry(it))
                zip.closeEntry()
            }
        }

        val entries = parser.parse(listOf(ArtifactResult.JarArtifact(jar, "com.example:lib:1.0")))

        assertThat(entries).containsExactly(
            DependencyEntry.Class("com/example/Foo.class", "com.example:lib:1.0"),
            DependencyEntry.Class("com/example/Legacy.CLASS", "com.example:lib:1.0"),
            DependencyEntry.Default("META-INF/MANIFEST.MF", "com.example:lib:1.0"),
        )
    }

    @Test
    fun `loose files are named relative to their artifact root`(@TempDir tempDir: File) {
        val root = tempDir.resolve("classes").apply { resolve("com/example").mkdirs() }
        val clazz = root.resolve("com/example/Foo.class").apply { writeText("") }
        val asset = root.resolve("config.json").apply { writeText("{}") }

        val entries = parser.parse(
            listOf(
                ArtifactResult.ClassArtifact(clazz, root, ":lib"),
                ArtifactResult.DefaultArtifact(asset, root, ":lib"),
            ),
        )

        assertThat(entries).containsExactly(
            DependencyEntry.Class("/com/example/Foo.class", ":lib"),
            DependencyEntry.Default("/config.json", ":lib"),
        )
    }
}
