package com.kibotu.ruler.diff

import java.util.Locale
import kotlin.math.abs

/** Writes a [ReportDiff] as plain text that reads the same in a terminal and in a pull request comment. */
internal object DiffText {

    fun render(diff: ReportDiff, minDelta: Long): String = buildString {
        val (old, new) = diff.old to diff.new
        appendLine("${new.name} ${new.variant}".trim() + versionMove(old, new))
        appendLine()
        appendLine("Download  ${size(old.downloadSize)} → ${size(new.downloadSize)}  ${delta(new.downloadSize - old.downloadSize, old.downloadSize)}")
        appendLine("Install   ${size(old.installSize)} → ${size(new.installSize)}  ${delta(new.installSize - old.installSize, old.installSize)}")

        section("Components (download size)", diff.components, minDelta, { it.downloadDelta }, { it.isAddedOrRemoved }) { change ->
            when {
                change.isAdded -> "${change.id} ${change.after?.version.orEmpty()}".trim() + "  (new)"
                change.isRemoved -> "${change.id} ${change.before?.version.orEmpty()}".trim() + "  (gone)"
                else -> listOfNotNull(change.id, change.versions).joinToString("  ")
            }
        }
        section("Owners (download size)", diff.owners, minDelta, { it.delta }, { false }) { it.owner }
        rules(diff)
    }

    private fun versionMove(old: Report, new: Report) =
        if (old.version == new.version) "" else "  ${old.version} → ${new.version}"

    private fun <T> StringBuilder.section(
        title: String,
        changes: List<T>,
        minDelta: Long,
        delta: (T) -> Long,
        alwaysShown: (T) -> Boolean,
        label: (T) -> String,
    ) {
        val (shown, hidden) = changes.partition { abs(delta(it)) >= minDelta || alwaysShown(it) }
        if (changes.isEmpty()) return
        appendLine().appendLine(title)
        val width = shown.maxOfOrNull { signed(delta(it)).length } ?: 0
        shown.forEach { appendLine("  ${signed(delta(it)).padStart(width)}  ${label(it)}") }
        if (hidden.isNotEmpty()) appendLine("  (${hidden.size} more under ${size(minDelta)} hidden)")
    }

    private fun StringBuilder.rules(diff: ReportDiff) {
        val rules = diff.rules
        when {
            rules == null && diff.rulesInOneReportOnly -> {
                appendLine().appendLine("ProGuard rules").appendLine("  Not compared: only one of the reports has rule data.")
            }
            rules != null && (rules.appeared.isNotEmpty() || rules.gone.isNotEmpty()) -> {
                appendLine().appendLine("ProGuard rules")
                rules.appeared.forEach { appendLine("  new   ${flag(it)}") }
                rules.gone.forEach { appendLine("  gone  ${flag(it)}") }
            }
        }
    }

    private fun flag(flag: FlagKey): String {
        val reaches = if (flag.targets.isEmpty()) "" else " (reaches ${flag.targets.joinToString(", ")})"
        return "${flag.component}  ${flag.scope.lowercase().replace('_', ' ')}  ${flag.directive}$reaches"
    }

    /** Decimal units, like the thresholds in `ruler { verification { … } }`. */
    fun size(bytes: Long): String = when {
        abs(bytes) < 1_000 -> "$bytes B"
        abs(bytes) < 1_000_000 -> "%.1f KB".format(Locale.ROOT, bytes / 1_000.0)
        else -> "%.2f MB".format(Locale.ROOT, bytes / 1_000_000.0)
    }

    private fun signed(bytes: Long) = (if (bytes > 0) "+" else if (bytes < 0) "-" else "") + size(abs(bytes))

    private fun delta(bytes: Long, before: Long): String {
        if (bytes == 0L) return "no change"
        val percent = if (before == 0L) "" else " (%+.1f%%)".format(Locale.ROOT, bytes * 100.0 / before)
        return signed(bytes) + percent
    }
}
