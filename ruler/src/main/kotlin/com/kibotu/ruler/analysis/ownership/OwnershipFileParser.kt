package com.kibotu.ruler.analysis.ownership

import org.yaml.snakeyaml.LoaderOptions
import org.yaml.snakeyaml.Yaml
import org.yaml.snakeyaml.constructor.SafeConstructor
import java.io.File

/** Reads ownership entries from a YAML file. */
class OwnershipFileParser {

    fun parse(ownershipFile: File): List<OwnershipEntry> = try {
        // Plain data only: the default constructor would instantiate any class a tag names.
        val yaml = Yaml(SafeConstructor(LoaderOptions()))
        val entries = ownershipFile.inputStream().use { yaml.load<Any?>(it) } as? List<*>
            ?: error("Expected a list of entries")
        entries.mapIndexed { index, raw ->
            @Suppress("UNCHECKED_CAST")
            val entry = raw as? Map<String, Any?> ?: error("Entry ${index + 1} is not a mapping")
            OwnershipEntry(
                identifier = requireNotNull(entry["identifier"]) { "Missing 'identifier'" }.toString(),
                owners = parseOwners(entry),
                internal = entry["internal"]?.toString()?.lowercase()?.toBooleanStrictOrNull(),
            )
        }
    } catch (exception: Exception) {
        throw IllegalStateException("Could not parse ownership file ${ownershipFile.name}", exception)
    }

    private fun parseOwners(entry: Map<String, Any?>): List<String> {
        val owners = entry["owners"] ?: entry["owner"] ?: throw IllegalArgumentException("Missing 'owner' or 'owners'")
        return when (owners) {
            is List<*> -> owners.map { requireNotNull(it) { "Null owner in list" }.toString() }
            else -> listOf(owners.toString())
        }
    }
}
