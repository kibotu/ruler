package com.kibotu.ruler.plugin

import com.kibotu.ruler.analysis.dependency.ArtifactResult
import com.kibotu.ruler.analysis.dependency.DependencyEntry
import com.kibotu.ruler.analysis.dependency.DependencyParser
import com.kibotu.ruler.analysis.proguard.RuleArchive
import org.gradle.api.Transformer
import org.gradle.api.artifacts.Configuration
import org.gradle.api.artifacts.component.ProjectComponentIdentifier
import org.gradle.api.artifacts.result.ResolvedArtifactResult
import org.gradle.api.attributes.Attribute
import org.gradle.api.provider.Provider
import java.io.File

/** Artifact types that hold code. Their files are parsed as classes. */
private val CODE_ARTIFACT_TYPES = listOf("android-classes")

/** Artifact types that hold everything else. */
private val ASSET_ARTIFACT_TYPES = listOf("android-res", "android-assets", "android-jni")

/** Lists the files that each runtime dependency contributes to the app. */
class EntryParser {

    /** @return One lazy list of entries per artifact type. */
    fun parse(configuration: Configuration): Map<String, Provider<List<DependencyEntry>>> {
        return CODE_ARTIFACT_TYPES.associateWith { parse(configuration, it, holdsCode = true) } +
            ASSET_ARTIFACT_TYPES.associateWith { parse(configuration, it, holdsCode = false) }
    }

    /**
     * @return The AAR and JAR archives of every runtime dependency, untransformed, since the
     *  bundled ProGuard rules never survive AGP's artifact transformations. A project module has
     *  no archive: it is listed by its classes, which say where it lives.
     */
    fun ruleArchives(configuration: Configuration): Provider<List<RuleArchive>> {
        val archives = configuration.incoming
            .artifactView { view -> view.isLenient = true }
            .artifacts
            .resolvedArtifacts
            .map(::ruleArchives)
        val modules = configuration.incoming
            .artifactView { view ->
                view.attributes { it.attribute(Attribute.of("artifactType", String::class.java), "android-classes") }
                view.componentFilter { it is ProjectComponentIdentifier }
                view.isLenient = true
            }
            .artifacts
            .resolvedArtifacts
            .map(::ruleArchives)
        return archives.zip(modules) { a, b -> (a + b).distinctBy { it.component to it.file } }
    }

    private fun ruleArchives(artifacts: Collection<ResolvedArtifactResult>) =
        artifacts.map { RuleArchive(it.id.componentIdentifier.displayName, it.file) }

    private fun parse(configuration: Configuration, artifactType: String, holdsCode: Boolean) =
        configuration.incoming
            .artifactView { view ->
                view.attributes {
                    it.attribute(Attribute.of("artifactType", String::class.java), artifactType)
                }
            }
            .artifacts
            .resolvedArtifacts
            .map(EntryExtractor(holdsCode))

    internal class EntryExtractor(
        private val holdsCode: Boolean,
    ) : Transformer<List<DependencyEntry>, Collection<ResolvedArtifactResult>> {

        override fun transform(artifacts: Collection<ResolvedArtifactResult>): List<DependencyEntry> {
            return DependencyParser().parse(
                artifacts.flatMap { artifact ->
                    val component = artifact.id.componentIdentifier.displayName
                    artifact.file.walkTopDown().filter(File::isFile).map { file ->
                        when {
                            !holdsCode -> ArtifactResult.DefaultArtifact(file, artifact.file, component)
                            file.extension.equals("jar", ignoreCase = true) ->
                                ArtifactResult.JarArtifact(file, component)

                            file.extension.equals("class", ignoreCase = true) ->
                                ArtifactResult.ClassArtifact(file, artifact.file, component)

                            else -> ArtifactResult.DefaultArtifact(file, artifact.file, component)
                        }
                    }
                },
            )
        }
    }
}
