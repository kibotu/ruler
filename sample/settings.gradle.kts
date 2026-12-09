// The sample is a separate build so that it consumes Ruler exactly like a real
// consumer does. `includeBuild` substitutes the published plugin with the local
// project, so no `publishToMavenLocal` round-trip is needed.
pluginManagement {
    includeBuild("..")
    repositories {
        gradlePluginPortal()
        google()
        mavenCentral()
    }
}

dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
    }
    versionCatalogs {
        create("libs") {
            from(files("../gradle/libs.versions.toml"))
            // `-PagpVersion=9.2.1` builds the sample with another Android Gradle plugin than the
            // catalog's, which is how CI checks the oldest AGP that Ruler supports.
            providers.gradleProperty("agpVersion").orNull?.let { version("agp", it) }
        }
    }
}

rootProject.name = "ruler-sample"

include(":app")
include(":lib")
