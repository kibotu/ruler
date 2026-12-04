package com.kibotu.ruler.analysis.proguard

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

class KeepRadiusParserTest {

    @Test
    fun `reads what each rule keeps and who keeps each class`() {
        val radius = KeepRadiusParser.parse(page(DATA))!!

        val rule = radius.rules.first()
        assertThat(rule.text).isEqualTo("-keep class * extends androidx.startup.Initializer")
        assertThat(rule.coordinate).isEqualTo("androidx.startup:startup-runtime:1.1.1")
        assertThat(rule.line).isEqualTo(7)
        assertThat(rule.constraints).containsExactly("DONT_OPTIMIZE", "DONT_SHRINK")
        assertThat(rule.classes).containsExactly("androidx.startup.Initializer\$Impl")
        assertThat(rule.methods).isEqualTo(1)
        assertThat(radius.keepers).containsExactly("androidx.startup.Initializer\$Impl", setOf(1, 2))
    }

    @Test
    fun `a file without R8's data, or with a shape it does not know, reads as nothing`() {
        assertThat(KeepRadiusParser.parse("<html></html>")).isNull()
        assertThat(KeepRadiusParser.parse(page("""{"keepRuleKeepRadiusTable": [{"id": "one"}]}"""))).isNull()
        assertThat(KeepRadiusParser.parse(page("not json"))).isNull()
    }

    @Test
    fun `fields R8 adds later do not matter`() {
        assertThat(KeepRadiusParser.parse(page("""{"somethingNew": 1}"""))!!.rules).isEmpty()
    }

    private fun page(json: String) = """<html><script id="keepradius-data" type="application/json">$json</script></html>"""

    private companion object {
        const val DATA = """
        {
          "fileOriginTable": [{"id": 1, "filename": "/cache/proguard.txt",
            "mavenCoordinate": {"id": 0, "groupId": "androidx.startup", "artifactId": "startup-runtime", "version": "1.1.1"}}],
          "typeReferenceTable": [{"id": 1, "javaDescriptor": "Landroidx/startup/Initializer${'$'}Impl;"}],
          "keptClassInfoTable": [{"id": 1, "classReferenceId": 1, "fileOriginId": 1, "keptBy": [1, 2]}],
          "keepConstraintsTable": [{"id": 1, "constraints": ["DONT_OPTIMIZE", "DONT_SHRINK"]}],
          "keepRuleKeepRadiusTable": [{"id": 1, "source": "-keep class * extends androidx.startup.Initializer {\n}",
            "constraintsId": 1, "origin": {"fileOriginId": 1, "lineNumber": 7, "columnNumber": 1},
            "keepRadius": {"subsumedBy": [], "classKeepRadius": [1], "fieldKeepRadius": [], "methodKeepRadius": [5]}, "tags": []}]
        }
        """
    }
}
