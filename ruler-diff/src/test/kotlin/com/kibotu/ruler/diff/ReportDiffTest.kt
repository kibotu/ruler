package com.kibotu.ruler.diff

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

class ReportDiffTest {

    @Test
    fun `reads only what it needs, and shrugs off what a newer Ruler adds`() {
        val report = Report.parse(
            """{"name":"com.example","downloadSize":10,"installSize":20,"somethingNew":{"a":1},
               "components":[{"name":":app","downloadSize":10,"installSize":20,"files":null,"extra":true}]}""",
        )

        assertThat(report.components.single().name).isEqualTo(":app")
        assertThat(report.version).isEmpty()
        assertThat(report.hasRules).isFalse()
    }

    @Test
    fun `a dependency is the same one in every version`() {
        val old = Component("androidx.core:core:1.3.2", 1, 1)
        val new = Component("androidx.core:core:1.5.0", 1, 1)

        assertThat(old.id).isEqualTo("androidx.core:core")
        assertThat(old.id).isEqualTo(new.id)
        assertThat(new.version).isEqualTo("1.5.0")
        // A project module has no version, and its path stays whole.
        assertThat(Component(":feature:cart", 1, 1).id).isEqualTo(":feature:cart")
        assertThat(Component(":feature:cart", 1, 1).version).isNull()
    }

    @Test
    fun `components that grew, shrank, came and went are told apart, the biggest move first`() {
        val diff = diff(
            old = report(component("androidx.core:core:1.3.2", 100), component("com.gone:lib:1.0", 50), component(":app", 500), component("same:same:1", 7)),
            new = report(component("androidx.core:core:1.5.0", 400), component("com.new:lib:2.0", 80), component(":app", 450), component("same:same:1", 7)),
        )

        assertThat(diff.components.map { it.id }).containsExactly("androidx.core:core", "com.new:lib", "com.gone:lib", ":app").inOrder()
        val core = diff.components.first()
        assertThat(core.downloadDelta).isEqualTo(300)
        assertThat(core.versions).isEqualTo("1.3.2 → 1.5.0")
        assertThat(diff.components.single { it.id == "com.new:lib" }.isAdded).isTrue()
        assertThat(diff.components.single { it.id == "com.gone:lib" }.isRemoved).isTrue()
        // A version that did not move says nothing about versions.
        assertThat(diff.components.single { it.id == ":app" }.versions).isNull()
    }

    @Test
    fun `owners are summed, and a component nobody owns counts as one`() {
        val diff = diff(
            old = report(component(":a", 100, owner = "team-a"), component(":b", 100, owner = "team-a"), component(":c", 10)),
            new = report(component(":a", 150, owner = "team-a"), component(":b", 100, owner = "team-a"), component(":c", 10)),
        )

        val change = diff.owners.single()
        assertThat(change.owner).isEqualTo("team-a")
        assertThat(change.delta).isEqualTo(50)
    }

    @Test
    fun `rules that appeared and went are listed by component, scope and directive`() {
        val keepAll = flag("-keep class com.example.** { *; }", "CROSS_DEPENDENCY", "com.example:core:1.0")
        val dead = flag("-keep class nope.**", "NO_MATCH")
        val diff = diff(
            old = report(component(":lib", 10, flags = listOf(dead))),
            new = report(component(":lib", 10, flags = listOf(keepAll))),
        )

        val rules = diff.rules!!
        assertThat(rules.appeared.single().scope).isEqualTo("CROSS_DEPENDENCY")
        assertThat(rules.appeared.single().targets).containsExactly("com.example:core:1.0")
        assertThat(rules.gone.single().scope).isEqualTo("NO_MATCH")
    }

    @Test
    fun `a rule stays put when its library moves to a new version`() {
        val rule = flag("-keep class a.**", "OUTSIDE_NAMESPACE")
        val diff = diff(
            old = report(component("com.example:lib:1.0", 10, flags = listOf(rule))),
            new = report(component("com.example:lib:1.1", 10, flags = listOf(rule))),
        )

        val rules = diff.rules!!
        assertThat(rules.appeared).isEmpty()
        assertThat(rules.gone).isEmpty()
    }

    @Test
    fun `rules are compared only when both reports have them`() {
        val withRules = report(component(":lib", 10, flags = emptyList()))
        val without = report(component(":lib", 10))

        assertThat(diff(withRules, without).rules).isNull()
        assertThat(diff(withRules, without).rulesInOneReportOnly).isTrue()
        assertThat(diff(without, without).rulesInOneReportOnly).isFalse()
        assertThat(diff(withRules, withRules).rules).isNotNull()
    }

    private fun diff(old: Report, new: Report) = ReportDiff(old, new)
}
