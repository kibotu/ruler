import io.github.gradlenexus.publishplugin.NexusPublishExtension
import org.gradle.api.publish.PublishingExtension
import org.gradle.api.publish.maven.MavenPublication
import org.gradle.api.publish.maven.tasks.PublishToMavenRepository
import org.gradle.plugins.signing.Sign
import org.gradle.plugins.signing.SigningExtension

plugins {
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.shadow) apply false
    alias(libs.plugins.pluginPublish) apply false
    alias(libs.plugins.nexusPublish)
}

allprojects {
    group = "net.kibotu"
    findProperty("version")?.toString()?.let {
        version = it
    }
}

extensions.configure(NexusPublishExtension::class) {
    repositories {
        sonatype {
            nexusUrl.set(uri("https://ossrh-staging-api.central.sonatype.com/service/local/"))
            snapshotRepositoryUrl.set(uri("https://central.sonatype.com/repository/maven-snapshots/"))

            val username = System.getenv("SONATYPE_USERNAME")
            val password = System.getenv("SONATYPE_PASSWORD")
            if (username != null && password != null) {
                this.username.set(username)
                this.password.set(password)
            }
        }
    }
}

subprojects {
    // Everything we publish shares one POM and one signature. Each project names itself.
    plugins.withId("maven-publish") {
        extensions.configure<PublishingExtension> {
            publications.withType<MavenPublication>().configureEach {
                pom {
                    url = "https://github.com/kibotu/ruler"
                    inceptionYear = "2021"
                    licenses {
                        license {
                            name = "The Apache License, Version 2.0"
                            url = "https://www.apache.org/licenses/LICENSE-2.0.txt"
                            distribution = "repo"
                        }
                    }
                    developers {
                        developer {
                            id = "kibotu"
                            name = "Jan Rabe"
                            url = "https://github.com/kibotu"
                        }
                    }
                    scm {
                        url = "https://github.com/kibotu/ruler"
                        connection = "scm:git:https://github.com/kibotu/ruler.git"
                        developerConnection = "scm:git:ssh://git@github.com/kibotu/ruler.git"
                    }
                }
            }
        }
    }

    plugins.withId("signing") {
        plugins.withId("maven-publish") {
            extensions.configure<SigningExtension> {
                val key = System.getenv("PGP_SIGNING_KEY")
                val password = System.getenv("PGP_SIGNING_PASSWORD")
                isRequired = key != null && password != null
                if (isRequired) {
                    useInMemoryPgpKeys(key, password)
                    sign(extensions.getByType<PublishingExtension>().publications)
                }
            }
        }
    }

    tasks.withType<PublishToMavenRepository>().configureEach {
        mustRunAfter(tasks.withType<Sign>())
    }
}
