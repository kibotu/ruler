package com.kibotu.ruler.diff

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * What `ruler-diff` reads of a `report.json`. It is its own, smaller model on purpose: it needs only
 * a handful of fields, it ignores the rest, and a key that a newer Ruler adds cannot break it.
 */
@Serializable
internal data class Report(
    val name: String,
    val version: String = "",
    val variant: String = "",
    val downloadSize: Long,
    val installSize: Long,
    val components: List<Component> = emptyList(),
) {
    /** Whether Ruler analysed ProGuard rules for this report. */
    val hasRules: Boolean get() = components.any { it.proguardRules != null }

    companion object {
        private val json = Json { ignoreUnknownKeys = true }

        fun parse(text: String): Report = json.decodeFromString(text)
    }
}

@Serializable
internal data class Component(
    val name: String,
    val downloadSize: Long,
    val installSize: Long,
    val owner: String? = null,
    val proguardRules: List<RuleFile>? = null,
) {
    /** The component without its version, so `core:1.3.2` and `core:1.5.0` are the same one. */
    val id: String get() = if (name.startsWith(":")) name else name.split(':').let { if (it.size >= 3) it.dropLast(1).joinToString(":") else name }

    /** The version of a dependency, or null for a project module. */
    val version: String? get() = name.removePrefix(id).removePrefix(":").ifEmpty { null }
}

@Serializable
internal data class RuleFile(val flags: List<Flag>? = null)

/** A rule that does not stay within the component that ships it. [scope] is text, so a new one reads fine. */
@Serializable
internal data class Flag(val directive: String, val scope: String, val targets: List<String>? = null)
