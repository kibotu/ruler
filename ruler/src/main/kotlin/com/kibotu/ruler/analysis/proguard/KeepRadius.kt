package com.kibotu.ruler.analysis.proguard

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

/**
 * What R8 says its keep rules did, read from the `configanalyzer.html` it writes next to
 * `mapping.txt`. Unlike [RuleParser], this needs no guessing: R8 already resolved hierarchy and
 * annotation constraints, and knows every rule that keeps a class, including the ones AGP
 * generates.
 */
internal class KeepRadius(
    val rules: List<KeepRule>,
    /** Class names mapped to the ids of every rule that keeps them. */
    val keepers: Map<String, Set<Int>>,
)

internal data class KeepRule(
    val id: Int,
    /** The directive up to its member block, as [ClassRule.directive] has it. */
    val text: String,
    /** The rule file, as a path or an AGP description. */
    val file: String?,
    /** `group:artifact:version`, when R8 knows the file belongs to a Maven artifact. */
    val coordinate: String?,
    val line: Int,
    /** `DONT_SHRINK`, `DONT_OBFUSCATE`, `DONT_OPTIMIZE`: what the rule forbids R8 to do. */
    val constraints: Set<String>,
    /** The classes the rule keeps. */
    val classes: Set<String>,
    val fields: Int,
    val methods: Int,
    /**
     * Fields and methods the rule keeps, per class that declares them. A `-keepclassmembers` rule
     * keeps no class, so this is the only trace it leaves.
     */
    val members: Map<String, Int> = emptyMap(),
    /** The ids of the rules that already cover everything this one keeps. */
    val subsumedBy: Set<Int> = emptySet(),
)

/** Reads [KeepRadius] from the analyzer page. The format is R8's own and undocumented, so any surprise is a null. */
internal object KeepRadiusParser {

    /** R8 writes it next to the mapping it produced. */
    const val FILE_NAME = "configanalyzer.html"

    fun nextTo(mapping: File): KeepRadius? = parse(mapping.resolveSibling(FILE_NAME))

    private const val OPEN = """<script id="keepradius-data" type="application/json">"""
    private const val CLOSE = "</script>"
    private val json = Json { ignoreUnknownKeys = true }

    fun parse(file: File): KeepRadius? = runCatching { file.takeIf(File::isFile)?.readText()?.let(::parse) }.getOrNull()

    fun parse(html: String): KeepRadius? {
        val start = html.indexOf(OPEN).takeIf { it >= 0 }?.plus(OPEN.length) ?: return null
        val end = html.indexOf(CLOSE, start).takeIf { it >= 0 } ?: return null
        return runCatching { json.decodeFromString<Data>(html.substring(start, end)).toKeepRadius() }.getOrNull()
    }

    private fun Data.toKeepRadius(): KeepRadius {
        val files = fileOriginTable.associateBy { it.id }
        val types = typeReferenceTable.associate { it.id to it.javaDescriptor.toClassName() }
        val constraints = keepConstraintsTable.associate { it.id to it.constraints.toSet() }
        val kept = keptClassInfoTable.associateBy { it.id }
        val methodOwner = memberOwners(methodReferenceTable.associate { it.id to it.classReferenceId }, keptMethodInfoTable, types) { it.methodReferenceId }
        val fieldOwner = memberOwners(fieldReferenceTable.associate { it.id to it.classReferenceId }, keptFieldInfoTable, types) { it.fieldReferenceId }

        val rules = keepRuleKeepRadiusTable.map { rule ->
            val file = files[rule.origin.fileOriginId]
            val coordinate = file?.mavenCoordinate?.let { "${it.groupId}:${it.artifactId}:${it.version}" }
            KeepRule(
                id = rule.id,
                text = rule.source.substringBefore('{').trim(),
                file = file?.filename,
                coordinate = coordinate,
                line = rule.origin.lineNumber,
                constraints = constraints[rule.constraintsId].orEmpty(),
                classes = rule.keepRadius.classKeepRadius.mapNotNullTo(HashSet()) { kept[it]?.let { c -> types[c.classReferenceId] } },
                fields = rule.keepRadius.fieldKeepRadius.size,
                methods = rule.keepRadius.methodKeepRadius.size,
                members = (rule.keepRadius.methodKeepRadius.mapNotNull(methodOwner::get) +
                    rule.keepRadius.fieldKeepRadius.mapNotNull(fieldOwner::get)).groupingBy { it }.eachCount(),
                subsumedBy = rule.keepRadius.subsumedBy.toSet(),
            )
        }
        val keepers = keptClassInfoTable.mapNotNull { info -> types[info.classReferenceId]?.let { it to info.keptBy.toSet() } }.toMap()
        return KeepRadius(rules, keepers)
    }

    /** Kept member id to the class declaring it. Members of classes R8 does not name are left out. */
    private fun memberOwners(
        classOf: Map<Int, Int>,
        kept: List<KeptMember>,
        types: Map<Int, String>,
        reference: (KeptMember) -> Int,
    ): Map<Int, String> = buildMap {
        kept.forEach { member -> classOf[reference(member)]?.let(types::get)?.let { put(member.id, it) } }
    }

    /** `Lcom/a/B$C;` to `com.a.B$C`. */
    private fun String.toClassName() = removePrefix("L").removeSuffix(";").replace('/', '.')

    @Serializable
    private class Data(
        val fileOriginTable: List<FileOrigin> = emptyList(),
        val typeReferenceTable: List<TypeReference> = emptyList(),
        val keptClassInfoTable: List<KeptClass> = emptyList(),
        val methodReferenceTable: List<MemberReference> = emptyList(),
        val fieldReferenceTable: List<MemberReference> = emptyList(),
        val keptMethodInfoTable: List<KeptMember> = emptyList(),
        val keptFieldInfoTable: List<KeptMember> = emptyList(),
        val keepConstraintsTable: List<Constraints> = emptyList(),
        val keepRuleKeepRadiusTable: List<Rule> = emptyList(),
    )

    @Serializable
    private class FileOrigin(val id: Int, val filename: String, val mavenCoordinate: Coordinate? = null)

    @Serializable
    private class Coordinate(val groupId: String, val artifactId: String, val version: String)

    @Serializable
    private class TypeReference(val id: Int, val javaDescriptor: String)

    @Serializable
    private class MemberReference(val id: Int, val classReferenceId: Int)

    @Serializable
    private class KeptMember(val id: Int, val methodReferenceId: Int = 0, val fieldReferenceId: Int = 0)

    @Serializable
    private class KeptClass(val id: Int, val classReferenceId: Int, val keptBy: List<Int> = emptyList())

    @Serializable
    private class Constraints(val id: Int, val constraints: List<String> = emptyList())

    @Serializable
    private class Rule(val id: Int, val source: String, val constraintsId: Int = 0, val origin: Origin, val keepRadius: Radius)

    @Serializable
    private class Origin(val fileOriginId: Int = 0, val lineNumber: Int = 0)

    @Serializable
    private class Radius(
        val subsumedBy: List<Int> = emptyList(),
        val classKeepRadius: List<Int> = emptyList(),
        val fieldKeepRadius: List<Int> = emptyList(),
        val methodKeepRadius: List<Int> = emptyList(),
    )
}
