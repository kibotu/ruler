package com.kibotu.ruler.report

import com.google.common.truth.Truth.assertThat
import com.kibotu.ruler.analysis.dependency.DependencyComponent
import com.kibotu.ruler.analysis.AppInfo
import com.kibotu.ruler.analysis.ownership.OwnershipEntry
import com.kibotu.ruler.analysis.ownership.OwnershipInfo
import com.kibotu.ruler.model.AppFile
import com.kibotu.ruler.model.ClassSurvival
import com.kibotu.ruler.model.ComponentType
import com.kibotu.ruler.model.FileType
import com.kibotu.ruler.model.ProguardRuleFile
import com.kibotu.ruler.model.ResourceType
import com.kibotu.ruler.model.RuleScope
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

class ReportBuilderTest {
    private val builder = ReportBuilder()

    private val appInfo = AppInfo("release", "com.kibotu.ruler.sample", "1.2.3")
    private val components = mapOf(
        DependencyComponent(":app", ComponentType.INTERNAL) to listOf(
            AppFile("com.kibotu.sample.MainActivity", FileType.CLASS, 100, 200),
            AppFile("/res/layout/activity_main.xml", FileType.RESOURCE, 150, 250, resourceType = ResourceType.LAYOUT),
        ),
        DependencyComponent(":lib", ComponentType.INTERNAL) to listOf(
            AppFile("/assets/license.html", FileType.ASSET, 500, 600),
        ),
    )
    private val features = mapOf(
        "dynamic" to listOf(
            AppFile("com.kibotu.sample.DynamicActivity", FileType.CLASS, 200, 300),
            AppFile("/res/layout/activity_dynamic.xml", FileType.RESOURCE, 100, 250, resourceType = ResourceType.LAYOUT),
        ),
    )
    private val ownershipEntries = listOf(OwnershipEntry(":app", "app-team"), OwnershipEntry("dynamic", "dynamic-team"))
    private val ownershipInfo = OwnershipInfo(ownershipEntries, "default-team")

    @Test
    fun `report is built correctly with ownership`() {
        val report = builder.build(appInfo, components, features, ownershipInfo, omitFileBreakdown = false)

        assertThat(report.name).isEqualTo("com.kibotu.ruler.sample")
        assertThat(report.version).isEqualTo("1.2.3")
        assertThat(report.variant).isEqualTo("release")
        assertThat(report.downloadSize).isEqualTo(750L)
        assertThat(report.installSize).isEqualTo(1050L)
        assertThat(report.components).hasSize(2)
        assertThat(report.dynamicFeatures).hasSize(1)

        // Components are sorted descending by download size
        assertThat(report.components[0].name).isEqualTo(":lib")
        assertThat(report.components[1].name).isEqualTo(":app")

        // Ownership is applied
        assertThat(report.components[0].owner).isEqualTo("default-team")
        assertThat(report.components[1].owner).isEqualTo("app-team")

        // Files within :app are sorted descending
        val appFiles = report.components[1].files!!
        assertThat(appFiles[0].name).isEqualTo("/res/layout/activity_main.xml")
        assertThat(appFiles[1].name).isEqualTo("com.kibotu.sample.MainActivity")

        // Dynamic feature ownership
        assertThat(report.dynamicFeatures[0].owner).isEqualTo("dynamic-team")
    }

    @Test
    fun `multiple owners are split into primary and additional`() {
        val entries = listOf(
            OwnershipEntry(":app", listOf("core", "platform")),
        )
        val info = OwnershipInfo(entries, "")
        val report = builder.build(appInfo, components, emptyMap(), info, omitFileBreakdown = false)

        val appComponent = report.components.find { it.name == ":app" }!!
        assertThat(appComponent.owner).isEqualTo("core")
        assertThat(appComponent.additionalOwners).containsExactly("platform")
        appComponent.files!!.forEach { file ->
            assertThat(file.owner).isEqualTo("core")
            assertThat(file.additionalOwners).containsExactly("platform")
        }
    }

    @Test
    fun `report is built without file breakdown`() {
        val report = builder.build(appInfo, components, features, ownershipInfo, omitFileBreakdown = true)

        assertThat(report.components.all { it.files == null }).isTrue()
        assertThat(report.dynamicFeatures.all { it.files == null }).isTrue()
    }

    @Test
    fun `ownership is omitted when null`() {
        val report = builder.build(appInfo, components, features, ownershipInfo = null, omitFileBreakdown = false)

        assertThat(report.components.all { it.owner == null }).isTrue()
        assertThat(report.dynamicFeatures.all { it.owner == null }).isTrue()
        // Files still exist but without owners
        assertThat(report.components[1].files!![0].owner).isNull()
    }

    @Test
    fun `empty components and features`() {
        val info = AppInfo("debug", "com.test.app", "0.0.1")
        val report = builder.build(info, emptyMap(), emptyMap(), null, omitFileBreakdown = false)

        assertThat(report.downloadSize).isEqualTo(0L)
        assertThat(report.installSize).isEqualTo(0L)
        assertThat(report.components).isEmpty()
        assertThat(report.dynamicFeatures).isEmpty()
    }

    @Test
    fun `sorting is descending by size`() {
        val comps = mapOf(
            DependencyComponent(":small", ComponentType.INTERNAL) to listOf(
                AppFile("small.class", FileType.CLASS, 10, 20),
            ),
            DependencyComponent(":large", ComponentType.INTERNAL) to listOf(
                AppFile("large.class", FileType.CLASS, 1000, 2000),
            ),
            DependencyComponent(":medium", ComponentType.INTERNAL) to listOf(
                AppFile("medium.class", FileType.CLASS, 100, 200),
            ),
        )
        val report = builder.build(appInfo, comps, emptyMap(), null, omitFileBreakdown = false)

        assertThat(report.components[0].name).isEqualTo(":large")
        assertThat(report.components[1].name).isEqualTo(":medium")
        assertThat(report.components[2].name).isEqualTo(":small")
    }

    @Test
    fun `internal flag is set from ownership entry`() {
        val entries = listOf(
            OwnershipEntry(":app", "app-team", internal = true),
            OwnershipEntry(":lib", "lib-team", internal = false),
        )
        val info = OwnershipInfo(entries, "")
        val report = builder.build(appInfo, components, features, info, omitFileBreakdown = false)

        val appComponent = report.components.find { it.name == ":app" }!!
        val libComponent = report.components.find { it.name == ":lib" }!!

        assertThat(appComponent.internal).isTrue()
        assertThat(libComponent.internal).isFalse()
    }

    @Test
    fun `internal flag is null when not specified in ownership`() {
        val entries = listOf(
            OwnershipEntry(":app", "app-team"),
        )
        val info = OwnershipInfo(entries, "")
        val report = builder.build(appInfo, components, features, info, omitFileBreakdown = false)

        val appComponent = report.components.find { it.name == ":app" }!!
        assertThat(appComponent.internal).isNull()
    }

    @Test
    fun `app component auto-tagged when no ownership match`() {
        val comps = mapOf(
            DependencyComponent(":sample:app", ComponentType.INTERNAL) to listOf(
                AppFile("MainActivity.class", FileType.CLASS, 100, 200),
            ),
        )
        val report = builder.build(appInfo, comps, emptyMap(), null, omitFileBreakdown = false, appProjectPath = ":sample:app")

        val appComponent = report.components[0]
        assertThat(appComponent.owner).isEqualTo("App")
        assertThat(appComponent.internal).isTrue()
    }

    @Test
    fun `app component uses ownership over auto-tag`() {
        val entries = listOf(
            OwnershipEntry(":sample:app", "my-team", internal = false),
        )
        val info = OwnershipInfo(entries, "")
        val comps = mapOf(
            DependencyComponent(":sample:app", ComponentType.INTERNAL) to listOf(
                AppFile("MainActivity.class", FileType.CLASS, 100, 200),
            ),
        )
        val report = builder.build(appInfo, comps, emptyMap(), info, omitFileBreakdown = false, appProjectPath = ":sample:app")

        val appComponent = report.components[0]
        assertThat(appComponent.owner).isEqualTo("my-team")
        assertThat(appComponent.internal).isFalse()
    }

    @Test
    fun `non-app component not auto-tagged`() {
        val comps = mapOf(
            DependencyComponent(":lib", ComponentType.INTERNAL) to listOf(
                AppFile("Util.class", FileType.CLASS, 100, 200),
            ),
        )
        val report = builder.build(appInfo, comps, emptyMap(), null, omitFileBreakdown = false, appProjectPath = ":sample:app")

        val libComponent = report.components[0]
        assertThat(libComponent.owner).isNull()
        assertThat(libComponent.internal).isNull()
    }

    @Test
    fun `unmatched owner is null with empty defaultOwner`() {
        val entries = listOf(
            OwnershipEntry(":app", "app-team"),
        )
        val info = OwnershipInfo(entries, "")
        val report = builder.build(appInfo, components, features, info, omitFileBreakdown = false)

        val libComponent = report.components.find { it.name == ":lib" }!!
        assertThat(libComponent.owner).isNull()
    }

    @Test
    fun `dynamic feature internal flag is set from ownership`() {
        val entries = listOf(
            OwnershipEntry("dynamic", "dynamic-team", internal = true),
        )
        val info = OwnershipInfo(entries, "")
        val report = builder.build(appInfo, components, features, info, omitFileBreakdown = false)

        assertThat(report.dynamicFeatures[0].internal).isTrue()
    }

    @Test
    fun `proguard rules are attached to their component`() {
        val rules = mapOf(
            ":lib" to listOf(ProguardRuleFile("Consumer rules", "proguard.txt", KEEP, ruleCount = 1)),
        )
        val report = builder.build(appInfo, components, emptyMap(), null, omitFileBreakdown = false, proguardRules = rules)

        val libComponent = report.components.find { it.name == ":lib" }!!
        assertThat(libComponent.proguardRules!!.single().content).isEqualTo(KEEP)
        // Components without rules stay null, so the card renders no section.
        assertThat(report.components.find { it.name == ":app" }!!.proguardRules).isNull()
    }

    @Test
    fun `without the proguard analysis the report carries nothing about rules`() {
        val components = mapOf(
            DependencyComponent(":lib", ComponentType.INTERNAL) to listOf(AppFile("com.example.lib.Api", FileType.CLASS, 10, 20)),
            DependencyComponent("com.example:core:1.0", ComponentType.EXTERNAL) to listOf(AppFile("com.example.core.Internal", FileType.CLASS, 30, 60)),
        )
        val rules = mapOf(
            ":lib" to listOf(ProguardRuleFile("Consumer rules", "proguard.txt", "-keep class com.example.** { *; }", ruleCount = 1)),
        )
        val shipped = mapOf(":lib" to setOf("com.example.lib.Api", "com.example.lib.Gone"))

        val report = builder.build(
            appInfo, components, emptyMap(), null, omitFileBreakdown = false,
            proguardRules = rules, archiveClasses = shipped, proguardAnalysis = false,
        )

        // The sizes are the same as ever. Only what the rules would add is missing.
        assertThat(report.downloadSize).isEqualTo(40L)
        assertThat(report.components.mapNotNull { it.proguardRules }).isEmpty()
        assertThat(report.components.mapNotNull { it.proguardReach }).isEmpty()
        assertThat(report.components.mapNotNull { it.classSurvival }).isEmpty()
        assertThat(report.proguardVerifiedByR8).isFalse()
    }

    @Test
    fun `says how many of a component's classes made it into the app`() {
        val components = mapOf(
            DependencyComponent(":lib", ComponentType.INTERNAL) to listOf(AppFile("com.example.lib.Api", FileType.CLASS, 10, 20)),
        )
        val shipped = mapOf(":lib" to setOf("com.example.lib.Api", "com.example.lib.Gone", "com.example.lib.AlsoGone"))

        val survival = builder.build(appInfo, components, emptyMap(), null, false, archiveClasses = shipped)
            .components.single().classSurvival
        val unknown = builder.build(appInfo, components, emptyMap(), null, false).components.single().classSurvival

        assertThat(survival).isEqualTo(ClassSurvival(shipped = 3, inApp = 1))
        // Without the archive's classes there is nothing to compare, so nothing is claimed.
        assertThat(unknown).isNull()
    }

    @Test
    fun `a cross dependency is reported on both sides of it`() {
        val components = mapOf(
            DependencyComponent(":lib", ComponentType.INTERNAL) to listOf(AppFile("com.example.lib.Api", FileType.CLASS, 10, 20)),
            DependencyComponent("com.example:core:1.0", ComponentType.EXTERNAL) to listOf(AppFile("com.example.core.Internal", FileType.CLASS, 30, 60)),
        )
        val rules = mapOf(
            ":lib" to listOf(ProguardRuleFile("Consumer rules", "proguard.txt", "-keep class com.example.** { *; }", ruleCount = 1)),
        )

        val report = builder.build(appInfo, components, emptyMap(), null, omitFileBreakdown = false, proguardRules = rules)

        // The culprit names what it keeps, and the component it keeps names who did it.
        val flag = report.components.find { it.name == ":lib" }!!.proguardRules!!.single().flags!!.single()
        assertThat(flag.scope).isEqualTo(RuleScope.CROSS_DEPENDENCY)
        assertThat(flag.targets).containsExactly("com.example:core:1.0")

        val reach = report.components.find { it.name == "com.example:core:1.0" }!!.proguardReach!!
        assertThat(reach.affectedBy.single().source).isEqualTo(":lib")
        assertThat(reach.othersKept.bytes).isEqualTo(60L)
    }

    @Test
    fun `R8's keep radius shows what names cannot, and the report says so`(@TempDir dir: File) {
        val components = mapOf(
            DependencyComponent(":lib", ComponentType.INTERNAL) to listOf(AppFile("com.example.lib.Api", FileType.CLASS, 10, 20)),
            DependencyComponent("com.example:core:1.0", ComponentType.EXTERNAL) to listOf(AppFile("com.example.core.Internal", FileType.CLASS, 30, 60)),
        )
        // Narrowed by `extends`, so only R8 knows which classes it kept.
        val rules = mapOf(
            ":lib" to listOf(ProguardRuleFile("Consumer rules", "proguard.txt", "-keep class * extends com.example.core.Base", ruleCount = 1)),
        )
        val page = dir.resolve("configanalyzer.html").apply { writeText(R8_PAGE) }

        val byName = builder.build(appInfo, components, emptyMap(), null, omitFileBreakdown = false, proguardRules = rules)
        val byR8 = builder.build(appInfo, components, emptyMap(), null, omitFileBreakdown = false, proguardRules = rules, keepRadiusFile = page)

        assertThat(byName.proguardVerifiedByR8).isFalse()
        assertThat(byName.components.find { it.name == "com.example:core:1.0" }!!.proguardReach).isNull()
        assertThat(byR8.proguardVerifiedByR8).isTrue()
        assertThat(byR8.components.find { it.name == "com.example:core:1.0" }!!.proguardReach!!.othersKept.bytes).isEqualTo(60L)
    }
}

private const val KEEP = "-keep class com.example.** { *; }\n"

private val R8_PAGE = """
    <script id="keepradius-data" type="application/json">
    {"typeReferenceTable": [{"id": 1, "javaDescriptor": "Lcom/example/core/Internal;"}],
     "keptClassInfoTable": [{"id": 1, "classReferenceId": 1, "keptBy": [1]}],
     "keepConstraintsTable": [{"id": 1, "constraints": ["DONT_SHRINK"]}],
     "keepRuleKeepRadiusTable": [{"id": 1, "source": "-keep class * extends com.example.core.Base {\n}", "constraintsId": 1,
       "origin": {"fileOriginId": 0, "lineNumber": 1}, "keepRadius": {"classKeepRadius": [1]}}]}
    </script>
""".trimIndent()
