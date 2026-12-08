package com.kibotu.ruler.analysis.proguard

import com.kibotu.ruler.model.AppFile
import com.kibotu.ruler.model.FileType
import com.kibotu.ruler.model.CoveringRule
import com.kibotu.ruler.model.Members
import com.kibotu.ruler.model.Pinned
import com.kibotu.ruler.model.ProguardReach
import com.kibotu.ruler.model.ProguardRuleFile
import com.kibotu.ruler.model.RuleFlag
import com.kibotu.ruler.model.RuleImpact
import com.kibotu.ruler.model.RuleMatch
import com.kibotu.ruler.model.RuleScope
import java.io.File

/**
 * Works out which classes of a component the rules of other components reach, and names the
 * directives that do. R8 applies every consumer rule to the whole app, so a library can keep or
 * rewrite code it does not own, including the third-party dependencies it brings along.
 *
 * Matching is by class name only. Directives narrowed by `extends`, `implements` or an annotation,
 * and the ones that match every class, are left out: they cannot be attributed to a component by
 * name, and the rule files already flag them. Only keep rules that keep whole classes count bytes.
 * The bytes are what a rule matched in the final app, so they are the most a rule can cost: some
 * of those classes would stay anyway because other code uses them.
 */
class ProguardAnalyzer {

    /** What the rule files of the app do to each other. */
    data class Analysis(
        /** The given rules, with every directive that reaches another component, or nothing, flagged. */
        val rules: Map<String, List<ProguardRuleFile>>,
        /** The reach per component, for those at least one rule of another component reaches. */
        val reach: Map<String, ProguardReach>,
        /** Whether R8's keep radius was used. */
        val verified: Boolean = false,
    )

    private class Pattern(val prefix: String, val regex: Regex)

    /** A line of a rule file that does nothing, or nothing others do not already do. */
    private class Spot(
        val source: String,
        val file: Int,
        val line: Int,
        val text: String,
        val coveredBy: List<String>? = null,
        val covering: List<CoveringRule>? = null,
    )

    private class Directive(
        val source: String,
        val file: Int,
        val line: Int,
        val text: String,
        val pins: Boolean,
        val rewrites: Boolean,
        val patterns: List<Pattern>,
        val excluded: List<Regex>,
        /** The classes R8 reports the rule matched. When set, they replace [patterns]. */
        val exact: Set<String>? = null,
        /** What R8 reports the rule forbids. */
        val constraints: Set<String> = emptySet(),
        /** Members it pins per declaring class, where it keeps no class itself. */
        val members: Map<String, Int> = emptyMap(),
        /** Whether matching no class proves the directive does nothing in this app. */
        val canBeDead: Boolean,
        /** Whether it names classes of the runtime, which are not in the app and prove nothing. */
        val platform: Boolean = false,
    ) {
        fun matches(name: String) = if (exact != null) name in exact else
            patterns.any { name.startsWith(it.prefix) && it.regex.matches(name) } && excluded.none { it.matches(name) }
    }

    /** The classes one directive matched in one component. */
    private class Match(val directive: Directive, val target: String, val classes: List<AppFile>) {
        val kept: List<AppFile> get() = if (directive.pins) classes else emptyList()

        fun from(other: String) = directive.source != other

        /** The classes of this match that hold pinned members, and how many. */
        val holders: List<AppFile> get() = classes.filter { it.name in directive.members }

        val members: Int get() = holders.sumOf { directive.members.getValue(it.name) }
    }

    /**
     * @param files The classes each component contributes to the app.
     * @param rules The rule files each component bundles.
     * @param app The application module. Its rules count like anyone else's, but its classes are
     *  never a target: its generated resource classes are noise, and its rules are its own call.
     * @param features The classes of dynamic features. No component owns them, but a rule that
     *  matches them is not dead.
     */
    fun analyze(
        files: Map<String, List<AppFile>>,
        rules: Map<String, List<ProguardRuleFile>>,
        app: String? = null,
        features: Collection<AppFile> = emptyList(),
        keepRadiusFile: File? = null,
    ): Analysis = analyze(files, rules, app, features, keepRadiusFile?.let(KeepRadiusParser::parse))

    /**
     * @param keepRadius What R8 reports it kept. Where it covers a rule, it replaces the name
     *  matching, and it names every rule that keeps a class, so "only theirs" counts the ones the
     *  rule files cannot show: AGP's defaults and the rules it generates.
     */
    internal fun analyze(
        files: Map<String, List<AppFile>>,
        rules: Map<String, List<ProguardRuleFile>>,
        app: String?,
        features: Collection<AppFile>,
        keepRadius: KeepRadius?,
    ): Analysis {
        val heuristic = rules.flatMap { (source, files) -> directivesOf(source, files) }
        val applied = keepRadius?.let { appliedOf(it, rules) }
        // R8 reports a radius for every keep rule it applied, so one it does not list was ignored.
        // Rewrites have no radius, and stay.
        val directives = if (applied == null) heuristic else
            applied.directives + heuristic.filter { it.rewrites && (it.source to normalized(it.text)) !in applied.known }
        if (heuristic.isEmpty() && applied?.run { directives.isEmpty() && dead.isEmpty() && redundant.isEmpty() } != false) return Analysis(rules, emptyMap(), applied != null)

        val classesOf = files.mapValues { (_, files) -> files.filter { it.type == FileType.CLASS } }
        val matched = matchedOf(directives, classesOf)
        val hit = matched.mapTo(HashSet(), Match::directive)
        val featureClasses = features.filter { it.type == FileType.CLASS }
        // R8 knows which of its rules matched nothing at all; without it, the app has to show it.
        val onFeatures = heuristic.filter { directive -> featureClasses.any { directive.matches(it.name) } }
        val dead = if (applied == null) {
            heuristic.filter { it.canBeDead && it !in onFeatures && it !in hit }.map { Spot(it.source, it.file, it.line, it.text) }
        } else {
            // R8 names every rule that matched nothing, whatever it keeps. What the rule files say
            // only rules out the ones it cannot see: the runtime's classes and those of features.
            val unseen = (heuristic.filter { it.platform } + onFeatures).mapTo(HashSet()) { it.source to normalized(it.text) }
            applied.dead.filter { (it.source to normalized(it.text)) !in unseen }
        }
        val attributed = matched.filter { it.target != app }
        return Analysis(
            rules = flagged(rules, attributed.filter { it.directive.source != app }, dead, applied?.redundant.orEmpty()),
            reach = reached(attributed, classesOf.filterKeys { it != app }, applied),
            verified = applied != null,
        )
    }

    private fun directivesOf(source: String, files: List<ProguardRuleFile>): List<Directive> =
        files.flatMapIndexed { index, file ->
            RuleParser.parse(file.content).filter { !it.constrained }.mapNotNull { rule ->
                // A pattern without a literal start spans the whole app, so it says nothing.
                val patterns = rule.patterns.mapNotNull { pattern ->
                    RuleParser.literalPrefix(pattern).takeIf { it.isNotEmpty() }
                        ?.let { Pattern(it, RuleParser.regexOf(pattern)) }
                }
                patterns.takeIf { it.isNotEmpty() }?.let {
                    Directive(
                        source = source,
                        file = index,
                        line = rule.line,
                        text = rule.directive.take(MAX_DIRECTIVE),
                        pins = rule.pins,
                        rewrites = rule.rewrites,
                        patterns = it,
                        excluded = rule.excluded.map(RuleParser::regexOf),
                        // Classes of the platform are not in the app, so a rule naming them proves nothing.
                        canBeDead = rule.pins && !rule.conditional && it.size == rule.patterns.size &&
                            it.none { pattern -> isPlatform(pattern.prefix) },
                        platform = it.any { pattern -> isPlatform(pattern.prefix) },
                    )
                }
            }
        }

    /** Every class a directive matched, as the component that owns those classes. */
    private fun matchedOf(directives: List<Directive>, classesOf: Map<String, List<AppFile>>): List<Match> =
        directives.flatMap { directive ->
            classesOf.mapNotNull { (target, classes) ->
                val matched = classes.filter { directive.matches(it.name) }
                matched.takeIf { it.isNotEmpty() }?.let { Match(directive, target, it) }
            }
        }

    private fun reached(
        matched: List<Match>,
        classesOf: Map<String, List<AppFile>>,
        applied: Applied?,
    ): Map<String, ProguardReach> =
        (matched.map { it.target } + generatedTargets(classesOf, applied)).distinct().mapNotNull { target ->
            val ofTarget = matched.filter { it.target == target }
            val (foreign, ofOwn) = ofTarget.partition { it.from(target) }
            val own = ofOwn.kept()
            val ownMembers = ofOwn.membersPinned()
            val classes = classesOf.getValue(target)
            val byGenerated = keptByGenerated(classes, applied)
            if (own.isEmpty() && foreign.isEmpty() && ownMembers.count == 0 && byGenerated.first.classes == 0) return@mapNotNull null
            target to ProguardReach(
                classes = classes.size,
                bytes = classes.sumOf(AppFile::installSize),
                ownKept = own.pinned(),
                othersKept = (foreign.kept() - own).pinned(),
                ownMembers = ownMembers,
                generatedKept = byGenerated.first,
                generatedBy = byGenerated.second,
                affectedBy = affectedBy(foreign, own, applied),
            )
        }.toMap()

    /** Targets whose classes rules outside the bundled files keep, even where no bundled rule matched. */
    private fun generatedTargets(classesOf: Map<String, List<AppFile>>, applied: Applied?): List<String> =
        if (applied == null || applied.generated.isEmpty()) emptyList() else
            classesOf.filter { (_, classes) -> keptByGenerated(classes, applied).first.classes > 0 }.keys.toList()

    /**
     * The classes a rule no component's file holds keeps (AGP's defaults, the rules it generates
     * from the manifest and layouts, a project module's), and where R8 says they came from.
     */
    private fun keptByGenerated(classes: List<AppFile>, applied: Applied?): Pair<Pinned, List<String>> {
        if (applied == null || applied.generated.isEmpty()) return Pinned(0, 0) to emptyList()
        val kept = classes.filter { file -> applied.keepers[file.name].orEmpty().any { it in applied.generated } }
        val origins = kept.flatMap { file -> applied.keepers.getValue(file.name).mapNotNull(applied.generated::get) }
            .groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.map { it.key }
        return kept.toSet().pinned() to origins
    }

    private fun affectedBy(foreign: List<Match>, own: Set<AppFile>, applied: Applied?): List<RuleImpact> {
        val bySource = foreign.groupBy { it.directive.source }
        val keptBy = bySource.mapValues { (_, matches) -> matches.kept() }
        val keepers = keptBy.values.flatten().groupingBy { it }.eachCount()
        return bySource.map { (source, matches) ->
            val kept = keptBy.getValue(source)
            RuleImpact(
                source = source,
                classes = matches.flatMap(Match::classes).toSet().size,
                kept = kept.pinned(),
                onlyTheirs = kept.filter { it !in own && soleKeeper(it, source, keepers, applied) }.toSet().pinned(),
                members = matches.membersPinned(),
                rules = matches.groupBy { it.directive.text }
                    .map { (text, ofText) ->
                        RuleMatch(
                            text,
                            ofText.flatMap(Match::classes).toSet().size,
                            ofText.kept().sumOf(AppFile::installSize),
                            ofText.first().directive.constraints.sorted().ifEmpty { null },
                            ofText.sumOf(Match::members),
                        )
                    }
                    .sortedWith(compareByDescending(RuleMatch::bytes).thenByDescending(RuleMatch::classes)),
            )
        }.sortedWith(compareByDescending<RuleImpact> { it.onlyTheirs.bytes }.thenByDescending { it.kept.bytes })
    }

    /** Whether [source] is the only one keeping [file]: by R8's word where it has one, else by the rules matched. */
    private fun soleKeeper(file: AppFile, source: String, keepers: Map<AppFile, Int>, applied: Applied?): Boolean {
        val keptBy = applied?.keepers?.get(file.name) ?: return keepers[file] == 1
        return keptBy.isNotEmpty() && keptBy.all { applied.sourceOf[it] == source }
    }

    /** The rules R8 reports, as directives of the sources whose rule files hold them. */
    private class Applied(
        val directives: List<Directive>,
        /** Source and normalized text of every rule R8 reports, to drop what the name matching guessed. */
        val known: Set<Pair<String, String>>,
        /** The rules that matched no class, field or method. */
        val dead: List<Spot>,
        /** The rules that match, but that other rules cover entirely. */
        val redundant: List<Spot>,
        val keepers: Map<String, Set<Int>>,
        /** The source of each rule R8 reports, where one of the given rule files holds it. */
        val sourceOf: Map<Int, String>,
        /** Rules R8 applied that no bundled rule file holds, by id, with where R8 says they came from. */
        val generated: Map<Int, String>,
    )

    private fun appliedOf(radius: KeepRadius, rules: Map<String, List<ProguardRuleFile>>): Applied {
        // A rule R8 names without a Maven coordinate is found by its text and line instead.
        val located = HashMap<Pair<String, Int>, MutableSet<Pair<String, Int>>>()
        // Where each source's rule files hold a directive: file and line, to put a flag on the line.
        val placed = HashMap<Pair<String, String>, MutableList<Pair<Int, Int>>>()
        rules.forEach { (source, files) ->
            files.forEachIndexed { index, file ->
                RuleParser.parse(file.content).forEach {
                    located.getOrPut(normalized(it.directive) to it.line, ::HashSet).add(source to index)
                    placed.getOrPut(source to normalized(it.directive), ::ArrayList).add(index to it.line)
                }
            }
        }
        val directives = mutableListOf<Directive>()
        val known = HashSet<Pair<String, String>>()
        val dead = mutableListOf<Spot>()
        val subsumed = mutableListOf<Pair<Spot, Set<Int>>>()
        val sourceOf = HashMap<Int, String>()
        val generated = HashMap<Int, String>()
        radius.rules.forEach { rule ->
            val text = normalized(rule.text)
            val place = located[text to rule.line]?.singleOrNull()
            val source = rule.coordinate?.takeIf { it in rules } ?: place?.first ?: run {
                generated[rule.id] = rule.file?.substringAfterLast('/')?.trimEnd(')')?.takeIf(String::isNotBlank) ?: "AGP"
                return@forEach
            }
            sourceOf[rule.id] = source
            known += source to text
            val spots = placed[source to text].orEmpty()
            val (file, line) = spots.firstOrNull { it.second == rule.line } ?: spots.singleOrNull() ?: (-1 to rule.line)
            val spot = Spot(source, file, line, rule.text.take(MAX_DIRECTIVE))
            if (rule.classes.isEmpty() && rule.fields == 0 && rule.methods == 0) dead += spot
            else if (rule.subsumedBy.isNotEmpty()) subsumed += spot to rule.subsumedBy
            if (rule.classes.isEmpty() && rule.members.isEmpty()) return@forEach
            val pins = "DONT_SHRINK" in rule.constraints && rule.classes.isNotEmpty()
            directives += Directive(
                source = source,
                file = file,
                line = line,
                text = rule.text.take(MAX_DIRECTIVE),
                pins = pins,
                rewrites = false,
                patterns = emptyList(),
                excluded = emptyList(),
                exact = rule.classes + rule.members.keys,
                constraints = rule.constraints,
                // A rule that keeps the class has pinned its members already, at the class's size.
                members = if (pins) emptyMap() else rule.members,
                canBeDead = false,
            )
        }
        val labels = radius.rules.associate { it.id to (sourceOf[it.id] ?: it.file?.substringAfterLast('/')?.trimEnd(')')) }
        val byId = radius.rules.associateBy { it.id }
        val redundant = subsumed.map { (spot, by) ->
            val names = by.mapNotNull { labels[it] }.map { if (it == spot.source) "itself" else it }.distinct()
            // The rules themselves, so the flag can say which line does the covering, not just who owns it.
            val covering = by.mapNotNull { byId[it] }.map { rule ->
                val source = labels[rule.id]?.let { label -> if (label == spot.source) "itself" else label }
                CoveringRule(rule.text.take(MAX_DIRECTIVE), source, rule.line)
            }.distinct()
            Spot(spot.source, spot.file, spot.line, spot.text, names.ifEmpty { null }, covering.ifEmpty { null })
        }
        return Applied(directives, known, dead, redundant, radius.keepers, sourceOf, generated)
    }

    private fun normalized(text: String) = text.replace(WHITESPACE, " ").trim()

    /**
     * Flags the directives that reach classes of a component other than the one that ships them,
     * and the keep rules that match nothing at all. Either replaces the flag the rule file
     * guessed at on that line: only the app shows who owns the classes a directive matched, so a
     * directive naming its own package is a cross dependency when another component owns them.
     */
    private fun flagged(
        rules: Map<String, List<ProguardRuleFile>>,
        matched: List<Match>,
        dead: List<Spot>,
        redundant: List<Spot>,
    ): Map<String, List<ProguardRuleFile>> {
        val cross = matched.filter { it.from(it.target) }
            .sortedWith(compareByDescending<Match> { it.kept.sumOf(AppFile::installSize) }.thenByDescending { it.classes.size })
            .groupBy { it.directive.source }
        val deadBySource = dead.groupBy { it.source }
        val redundantBySource = redundant.groupBy { it.source }
        return rules.mapValues { (source, files) ->
            files.mapIndexed { index, file ->
                val proven = cross[source].orEmpty().filter { it.directive.file == index }
                    .groupBy { it.directive }
                    .map { (directive, ofDirective) ->
                        RuleFlag(directive.line, directive.text, RuleScope.CROSS_DEPENDENCY, ofDirective.map(Match::target))
                    } +
                    deadBySource[source].orEmpty().filter { it.file == index }
                        .map { RuleFlag(it.line, it.text, RuleScope.NO_MATCH) }
                // A rule that costs something outranks one that merely repeats others.
                val taken = proven.map(RuleFlag::line).toSet()
                val repeated = redundantBySource[source].orEmpty().filter { it.file == index && it.line !in taken }
                    .map { RuleFlag(it.line, it.text, RuleScope.REDUNDANT, coveredBy = it.coveredBy, coveredByRules = it.covering) }
                val all = proven + repeated
                if (all.isEmpty()) return@mapIndexed file
                val lines = all.map(RuleFlag::line).toSet()
                file.copy(flags = (file.flags.orEmpty().filterNot { it.line in lines } + all).sortedBy(RuleFlag::line))
            }
        }
    }

    private fun isPlatform(prefix: String) = PLATFORM.any(prefix::startsWith) && LIBRARIES.none(prefix::startsWith)

    private fun List<Match>.membersPinned(): Members {
        val holders = flatMap(Match::holders).toSet()
        return Members(sumOf(Match::members), holders.size, holders.sumOf(AppFile::installSize))
    }

    private fun List<Match>.kept(): Set<AppFile> = flatMap(Match::kept).toSet()

    private fun Set<AppFile>.pinned() = Pinned(size, sumOf(AppFile::installSize))

    private companion object {
        val WHITESPACE = Regex("\\s+")

        /** Packages of the runtime, which ships on the device and never in the app. */
        val PLATFORM = listOf(
            "android.", "java.", "javax.", "dalvik.", "libcore.", "sun.", "com.android.internal.",
            "org.apache.http.", "org.json.", "org.w3c.", "org.xml.", "org.xmlpull.", "org.ietf.",
        )

        /** Libraries that live under a platform-looking package. */
        val LIBRARIES = listOf("android.support.", "android.arch.", "android.databinding.", "android.car.")
    }
}
