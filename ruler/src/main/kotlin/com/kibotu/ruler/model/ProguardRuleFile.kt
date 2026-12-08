package com.kibotu.ruler.model

import kotlinx.serialization.Serializable

/**
 * One bundled ProGuard/R8 rules file of a dependency component. The rules never end up in the
 * APK — they only steer R8 — so they are read from the dependency's archive, not from the app.
 */
@Serializable
data class ProguardRuleFile(
    /** Why the file is applied: "Consumer rules", or "Targeted R8 rules (r8-from-8.0.0)". */
    val origin: String,
    /** Path of the file inside the dependency archive. */
    val name: String,
    /** The rules themselves. */
    val content: String,
    /** Number of rule directives, i.e. the non-comment lines starting with `-`. */
    val ruleCount: Int,
    /** The package the component's own classes live in, which its rules are measured against. */
    val namespace: String? = null,
    /** The rules that reach beyond the component. Null when none of them do. */
    val flags: List<RuleFlag>? = null,
)

/** A rule that does not stay within the component that ships it. */
@Serializable
data class RuleFlag(
    /** 1-based line in [ProguardRuleFile.content] where the directive starts. */
    val line: Int,
    /** The directive up to its member block, on one line. */
    val directive: String,
    val scope: RuleScope,
    /** The components whose classes the directive reached, the costly one first. Only set on a
     *  [RuleScope.CROSS_DEPENDENCY], where it is known because those classes are in the app. */
    val targets: List<String>? = null,
    /** Who else keeps everything the directive does. Only set on a [RuleScope.REDUNDANT]. */
    val coveredBy: List<String>? = null,
    /** The rules that do all of it, most of the work first. Only set on a [RuleScope.REDUNDANT]. */
    val coveredByRules: List<CoveringRule>? = null,
)

/** A rule that already does what another one does. */
@Serializable
data class CoveringRule(
    val directive: String,
    /** The component whose file holds it, `itself` for the same one, or the file R8 names. */
    val source: String?,
    /** 1-based line in that file. */
    val line: Int,
)

@Serializable
enum class RuleScope {
    /** Reaches classes of another component of the app, so it acts on a dependency it does not own. */
    CROSS_DEPENDENCY,

    /** Names a package other than the one the component lives in. */
    OUTSIDE_NAMESPACE,

    /** Matches every class of the app (`*` or `**`), with no hierarchy or annotation to narrow it. */
    ALL_CLASSES,

    /** Starts with a wildcard but is narrowed by `extends`, `implements` or an annotation. */
    CROSS_CUTTING,

    /** Matches nothing in the app: no class, field or method. It is dead weight. */
    NO_MATCH,

    /** Matches, but R8 reports other rules already cover all of it. Dropping it changes nothing. */
    REDUNDANT,
}

/** What other components' rules do to a component, measured on its classes in the app. */
@Serializable
data class ProguardReach(
    /** Number and install size of the component's classes in the app. */
    val classes: Int,
    val bytes: Long,
    /** Classes kept by a keep rule of the component itself. */
    val ownKept: Pinned,
    /** Classes kept by a keep rule of another component, and not by its own. */
    val othersKept: Pinned,
    /** Members its own rules pin without keeping their class: `-keepclassmembers` and the like. */
    val ownMembers: Members = Members(),
    /**
     * Classes kept by rules that no rule file of a component holds: AGP's defaults and generated
     * rules, or a project module's. Only known from R8's keep radius.
     */
    val generatedKept: Pinned = Pinned(0, 0),
    /** Where R8 says those rules came from, the most classes first: a file name, or "AGP". */
    val generatedBy: List<String> = emptyList(),
    /** The other components whose rules match its classes, the most bytes only they keep first. */
    val affectedBy: List<RuleImpact>,
)

@Serializable
data class Pinned(val classes: Int, val bytes: Long)

/**
 * Fields and methods that rules pin inside classes, which stay or go on their own. R8 sizes no
 * member, so [bytes] is that of the classes declaring them: the most the rules can hold.
 */
@Serializable
data class Members(val count: Int = 0, val classes: Int = 0, val bytes: Long = 0)

/** What the rules of one other component do to a component. */
@Serializable
data class RuleImpact(
    val source: String,
    /** Number of classes its rules match, kept or only rewritten. */
    val classes: Int,
    /** The classes its keep rules keep. */
    val kept: Pinned,
    /** The classes no other rule keeps: the most that dropping its rules can save. */
    val onlyTheirs: Pinned,
    /** Members its rules pin in classes they do not keep. */
    val members: Members = Members(),
    /** Its directives that matched, most bytes kept first. */
    val rules: List<RuleMatch>,
)

@Serializable
data class RuleMatch(
    val directive: String,
    val classes: Int,
    /** Install size of the classes it keeps. Zero for a directive that keeps none. */
    val bytes: Long,
    /** What R8 may not do to the classes: `DONT_SHRINK`, `DONT_OBFUSCATE`, `DONT_OPTIMIZE`. Only known from R8's keep radius. */
    val constraints: List<String>? = null,
    /** Fields and methods it pins in the classes it matched. Only known from R8's keep radius. */
    val members: Int = 0,
)
