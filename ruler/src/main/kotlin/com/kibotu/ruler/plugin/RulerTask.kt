package com.kibotu.ruler.plugin

import com.android.build.api.variant.Aapt2
import com.kibotu.ruler.analysis.AppInfo
import com.kibotu.ruler.analysis.DeviceSpec
import com.kibotu.ruler.analysis.RulerConfig
import com.kibotu.ruler.analysis.SizeAnalysis
import com.kibotu.ruler.analysis.apk.ApkCreator
import com.kibotu.ruler.analysis.dependency.DependencyEntry
import com.kibotu.ruler.analysis.proguard.KeepRadiusParser
import com.kibotu.ruler.analysis.proguard.ProguardRuleExtractor
import com.kibotu.ruler.analysis.proguard.RuleArchive
import com.kibotu.ruler.analysis.verification.VerificationConfig
import com.kibotu.ruler.model.ProguardRuleFile
import org.gradle.api.DefaultTask
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFile
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.ListProperty
import org.gradle.api.provider.MapProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.Classpath
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.Nested
import org.gradle.api.tasks.Optional
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import java.io.File

/** Measures one application variant and writes its reports. */
@CacheableTask
abstract class RulerTask : DefaultTask() {

    @get:Input
    abstract val dependencyEntries: MapProperty<String, List<DependencyEntry>>

    /**
     * The dependency archives whose bundled ProGuard rules are reported. An input value rather
     * than an input file collection, since it is a component-to-file mapping. [ruleArchiveFiles]
     * adds their content, since a path alone goes stale for SNAPSHOTs and local files.
     */
    @get:Input
    abstract val ruleArchives: ListProperty<RuleArchive>

    @get:Classpath
    abstract val ruleArchiveFiles: ConfigurableFileCollection

    /** The `proguardFiles` of the variant, reported as the app's own rules. */
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.NAME_ONLY)
    abstract val appRuleFiles: ListProperty<RegularFile>

    /** Whether to analyse ProGuard rules. The plugin hands the task no rule files when this is off. */
    @get:Input
    abstract val proguardAnalysis: Property<Boolean>

    @get:Input
    abstract val projectPath: Property<String>

    /** AGP's own aapt2, which it fingerprints by version. The SDK directory is no input: it holds far more than this. */
    @get:Nested
    abstract val aapt2: Property<Aapt2>

    @get:Input
    abstract val appInfo: Property<AppInfo>

    @get:Input
    abstract val deviceSpec: Property<DeviceSpec>

    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val bundleFile: RegularFileProperty

    @get:Optional
    @get:InputFile
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val mappingFile: RegularFileProperty

    /**
     * What R8 kept, next to the mapping. A file collection, since it is missing for obfuscators
     * and AGP versions that do not write it, and it can change when the mapping does not.
     */
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val keepRadiusFile: ConfigurableFileCollection

    @get:Optional
    @get:InputFile
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val resourceMappingFile: RegularFileProperty

    @get:Optional
    @get:InputFile
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val ownershipFile: RegularFileProperty

    @get:Input
    abstract val defaultOwner: Property<String>

    @get:Input
    abstract val omitFileBreakdown: Property<Boolean>

    @get:Optional
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val unstrippedNativeFiles: ListProperty<RegularFile>

    @get:Optional
    @get:Input
    abstract val bloatyPath: Property<String>

    @get:Optional
    @get:InputFile
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val staticDependenciesFile: RegularFileProperty

    @get:Input
    abstract val verificationConfig: Property<VerificationConfig>

    @get:OutputDirectory
    abstract val workingDir: DirectoryProperty

    @get:OutputDirectory
    abstract val reportDir: DirectoryProperty

    @TaskAction
    fun analyze() {
        SizeAnalysis(
            config = RulerConfig(
                projectPath = projectPath.get(),
                apkFilesMap = splitApks(),
                reportDir = reportDir.asFile.get(),
                ownershipFile = ownershipFile.asFile.orNull,
                staticDependenciesFile = staticDependenciesFile.asFile.orNull,
                appInfo = appInfo.get(),
                defaultOwner = defaultOwner.get(),
                omitFileBreakdown = omitFileBreakdown.get(),
                verificationConfig = verificationConfig.get(),
                proguardAnalysis = proguardAnalysis.get(),
            ),
            dependencyEntries = dependencyEntries.get().values.flatten(),
            proguardRules = proguardRules(),
            archiveClasses = if (proguardAnalysis.get()) ProguardRuleExtractor().classesOf(ruleArchives.get()) else emptyMap(),
            mappingFile = mappingFile.asFile.orNull,
            resourceMappingFile = resourceMappingFile.asFile.orNull,
            unstrippedNativeFiles = unstrippedNativeFiles.get().map(RegularFile::getAsFile),
            bloatyPath = bloatyPath.orNull,
            // printRuler<Variant>Reports prints the paths, since it also runs when this task does not.
            log = logger::info,
        ).run()
    }

    private fun proguardRules(): Map<String, List<ProguardRuleFile>> {
        if (!proguardAnalysis.get()) return emptyMap()
        val extractor = ProguardRuleExtractor()
        val dependencies = extractor.parse(ruleArchives.get())
        val modules = mappingFile.asFile.orNull?.let(KeepRadiusParser::nextTo)
            ?.let { extractor.projectRules(ruleArchives.get(), it) }.orEmpty()
        val app = extractor.appRules(appRuleFiles.get().map(RegularFile::getAsFile))
        val rules = dependencies + modules
        return if (app.isEmpty()) rules else rules + (projectPath.get() to app)
    }

    /** Splits the bundle for the target device. An APK handed in directly is used as-is. */
    private fun splitApks(): Map<String, List<File>> {
        val bundle = bundleFile.asFile.get()
        if (bundle.extension == "apk") {
            return mapOf(ApkCreator.BASE_FEATURE_NAME to listOf(bundle))
        }
        return ApkCreator(aapt2.get().executable.get().asFile)
            .createSplitApks(bundle, deviceSpec.get(), workingDir.asFile.get())
    }
}
