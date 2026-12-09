package com.kibotu.ruler.report

import com.kibotu.ruler.model.AppReport
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.descriptors.SerialKind
import kotlinx.serialization.descriptors.StructureKind
import kotlinx.serialization.descriptors.elementDescriptors
import kotlinx.serialization.descriptors.elementNames
import java.io.File

/**
 * The shape of `report.json`, one line per field and enum value, read off the model that writes it.
 * It is checked in at [FILE], so a change to the contract shows up in the diff of whoever makes it.
 */
@OptIn(ExperimentalSerializationApi::class)
object ReportSchema {

    const val FILE = "api/report-schema.txt"

    private const val HEADER = """# The shape of report.json. Generated: run `./gradlew :ruler:dumpReportSchema`.
# Fields and enum values may be added. Removing or retyping one breaks whoever reads the report.
# `= optional` marks a key that may be missing, so readers treat it as null.
"""

    fun dump(): String {
        val types = sortedMapOf<String, SerialDescriptor>()
        collect(AppReport.serializer().descriptor, types)
        return HEADER + types.values.joinToString("") { type ->
            when (type.kind) {
                SerialKind.ENUM -> type.elementNames.joinToString("") { "${simpleName(type)}.$it\n" }
                else -> (0 until type.elementsCount).joinToString("") { i ->
                    val optional = if (type.isElementOptional(i)) " = optional" else ""
                    "${simpleName(type)}.${type.getElementName(i)}: ${render(type.getElementDescriptor(i))}$optional\n"
                }
            }
        }
    }

    /** The lines [committed] has that [current] lost or changed: what breaks readers. */
    fun removed(committed: String, current: String): List<String> = lines(committed) - lines(current).toSet()

    /** The lines [current] has that [committed] does not: what extends the contract. */
    fun added(committed: String, current: String): List<String> = lines(current) - lines(committed).toSet()

    private fun lines(dump: String) = dump.lines().filter { it.isNotBlank() && !it.startsWith("#") }

    private fun collect(descriptor: SerialDescriptor, into: MutableMap<String, SerialDescriptor>) {
        when (descriptor.kind) {
            StructureKind.CLASS -> if (into.put(simpleName(descriptor), descriptor) == null) {
                descriptor.elementDescriptors.forEach { collect(it, into) }
            }
            SerialKind.ENUM -> into[simpleName(descriptor)] = descriptor
            StructureKind.LIST, StructureKind.MAP -> descriptor.elementDescriptors.forEach { collect(it, into) }
            else -> Unit
        }
    }

    private fun render(descriptor: SerialDescriptor): String {
        val type = when (descriptor.kind) {
            StructureKind.LIST -> "List<${render(descriptor.getElementDescriptor(0))}>"
            StructureKind.MAP -> "Map<${render(descriptor.getElementDescriptor(0))}, ${render(descriptor.getElementDescriptor(1))}>"
            is PrimitiveKind, StructureKind.CLASS, SerialKind.ENUM -> simpleName(descriptor)
            else -> error("Add ${descriptor.serialName} to the schema dump.")
        }
        return if (descriptor.isNullable) "$type?" else type
    }

    private fun simpleName(descriptor: SerialDescriptor) = descriptor.serialName.removeSuffix("?").substringAfterLast('.')
}

/** `./gradlew :ruler:dumpReportSchema` rewrites [ReportSchema.FILE] after an intended change. */
fun main() {
    File(ReportSchema.FILE).writeText(ReportSchema.dump())
}
