package com.kibotu.ruler.diff

/** What changed between two reports of the same app. */
internal class ReportDiff(val old: Report, val new: Report) {

    /** Changed, added and removed components, the biggest change in download size first. */
    val components: List<ComponentChange> = run {
        val before = old.components.groupBy(Component::id)
        val after = new.components.groupBy(Component::id)
        (before.keys + after.keys).map { id ->
            ComponentChange(id, before[id]?.merged(), after[id]?.merged())
        }.filter { it.downloadDelta != 0L || it.installDelta != 0L || it.isAddedOrRemoved }
            .sortedByDescending { kotlin.math.abs(it.downloadDelta) }
    }

    /** Download size per owner, for those whose total moved. Components nobody owns count as one. */
    val owners: List<OwnerChange> = run {
        val before = old.components.totalsByOwner()
        val after = new.components.totalsByOwner()
        (before.keys + after.keys).map { OwnerChange(it, before[it] ?: 0, after[it] ?: 0) }
            .filter { it.delta != 0L }
            .sortedByDescending { kotlin.math.abs(it.delta) }
    }

    /** Rules that flag a problem, new in [new] or gone since [old]. Null when the reports cannot be compared. */
    val rules: RuleChanges? = if (old.hasRules && new.hasRules) {
        val before = old.components.flags()
        val after = new.components.flags()
        RuleChanges(appeared = (after - before).sortedWith(FLAG_ORDER), gone = (before - after).sortedWith(FLAG_ORDER))
    } else {
        null
    }

    /** Whether one report has ProGuard data and the other has none, so nothing about rules can be said. */
    val rulesInOneReportOnly: Boolean get() = old.hasRules != new.hasRules

    private fun List<Component>.merged() = if (size == 1) single() else reduce { a, b ->
        a.copy(downloadSize = a.downloadSize + b.downloadSize, installSize = a.installSize + b.installSize)
    }

    private fun List<Component>.totalsByOwner(): Map<String, Long> =
        groupBy { it.owner ?: NO_OWNER }.mapValues { (_, components) -> components.sumOf(Component::downloadSize) }

    private fun List<Component>.flags(): Set<FlagKey> = flatMap { component ->
        component.proguardRules.orEmpty().flatMap { file ->
            file.flags.orEmpty().map { FlagKey(component.id, it.scope, it.directive, it.targets.orEmpty()) }
        }
    }.toSet()

    companion object {
        const val NO_OWNER = "(no owner)"
        private val FLAG_ORDER = compareBy<FlagKey>({ it.component }, { it.scope }, { it.directive })
    }
}

internal class ComponentChange(val id: String, val before: Component?, val after: Component?) {
    val isAdded get() = before == null
    val isRemoved get() = after == null
    val isAddedOrRemoved get() = isAdded || isRemoved
    val downloadDelta get() = (after?.downloadSize ?: 0) - (before?.downloadSize ?: 0)
    val installDelta get() = (after?.installSize ?: 0) - (before?.installSize ?: 0)

    /** `1.3.2 → 1.5.0` when the version moved, and null when it did not. */
    val versions: String? get() = before?.version?.let { old ->
        after?.version?.takeIf { it != old }?.let { "$old → $it" }
    }
}

internal class OwnerChange(val owner: String, val before: Long, val after: Long) {
    val delta get() = after - before
}

internal data class FlagKey(val component: String, val scope: String, val directive: String, val targets: List<String>)

internal class RuleChanges(val appeared: List<FlagKey>, val gone: List<FlagKey>)
