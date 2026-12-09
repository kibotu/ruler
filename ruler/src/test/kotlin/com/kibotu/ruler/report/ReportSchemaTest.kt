package com.kibotu.ruler.report

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import org.junit.jupiter.api.Test
import java.io.File

class ReportSchemaTest {

    @Test
    fun `report json is only ever extended`() {
        val committed = File(ReportSchema.FILE).readText()
        val current = ReportSchema.dump()

        assertWithMessage("report.json lost or changed these, which breaks anyone reading it")
            .that(ReportSchema.removed(committed, current)).isEmpty()
        assertWithMessage("report.json gained these. Run ./gradlew :ruler:dumpReportSchema and commit ${ReportSchema.FILE}")
            .that(ReportSchema.added(committed, current)).isEmpty()
    }

    @Test
    fun `a removed or retyped field is told apart from an added one`() {
        val committed = "# header\nA.size: Long\nA.owner: String? = optional\n"

        val retyped = "A.size: Int\nA.owner: String? = optional\n"
        assertThat(ReportSchema.removed(committed, retyped)).containsExactly("A.size: Long")
        assertThat(ReportSchema.added(committed, retyped)).containsExactly("A.size: Int")

        val extended = committed + "A.team: String? = optional\n"
        assertThat(ReportSchema.removed(committed, extended)).isEmpty()
        assertThat(ReportSchema.added(committed, extended)).containsExactly("A.team: String? = optional")
    }
}
