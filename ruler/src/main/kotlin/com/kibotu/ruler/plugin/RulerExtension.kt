package com.kibotu.ruler.plugin

import org.gradle.api.file.RegularFile
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.model.ObjectFactory
import org.gradle.api.provider.ListProperty
import org.gradle.api.provider.Property

open class RulerExtension(objects: ObjectFactory) {
    val abi: Property<String> = objects.property(String::class.java)
    val locale: Property<String> = objects.property(String::class.java)
    val screenDensity: Property<Int> = objects.property(Int::class.java)
    val sdkVersion: Property<Int> = objects.property(Int::class.java)

    val ownershipFile: RegularFileProperty = objects.fileProperty()
    val defaultOwner: Property<String> = objects.property(String::class.java)
    val staticDependenciesFile: RegularFileProperty = objects.fileProperty()

    val omitFileBreakdown: Property<Boolean> = objects.property(Boolean::class.java)
    val unstrippedNativeFiles: ListProperty<RegularFile> = objects.listProperty(RegularFile::class.java)
    val bloatyPath: Property<String> = objects.property(String::class.java)

    /**
     * Whether to read the ProGuard/R8 rules that dependencies ship and report what they cost the app.
     * Off, Ruler does not collect the rule files at all, so the task is cheaper and its report has no
     * ProGuard tab and no ProGuard keys.
     */
    val proguardAnalysis: Property<Boolean> = objects.property(Boolean::class.java)

    init {
        proguardAnalysis.convention(true)
        defaultOwner.convention("")
        omitFileBreakdown.convention(false)
        unstrippedNativeFiles.set(emptyList())
    }
}
