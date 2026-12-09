import com.github.jengelman.gradle.plugins.shadow.tasks.ShadowJar
import java.time.Duration

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.shadow)
    application
    `maven-publish`
    signing
}

kotlin {
    jvmToolchain(21)
    compilerOptions {
        allWarningsAsErrors = true
    }
}

java {
    withSourcesJar()
    withJavadocJar()
}

application {
    mainClass = "com.kibotu.ruler.diff.MainKt"
    applicationName = "ruler-diff"
}

dependencies {
    implementation(libs.kotlinx.serialization.json)

    testImplementation(libs.junit.api)
    testImplementation(libs.truth)
    testRuntimeOnly(libs.junit.engine)
    testRuntimeOnly(libs.junit.platformLauncher)
}

// `java -jar ruler-diff-<version>.jar old.json new.json` is all a CI job needs.
val shadowJar = tasks.named<ShadowJar>("shadowJar") {
    archiveClassifier = ""
    manifest.attributes("Main-Class" to "com.kibotu.ruler.diff.MainKt")
    mergeServiceFiles()
}

tasks.named<Jar>("jar") {
    archiveClassifier = "plain"
}

publishing {
    publications {
        create<MavenPublication>("rulerDiff") {
            artifactId = "ruler-diff"
            artifact(shadowJar)
            artifact(tasks.named("sourcesJar"))
            artifact(tasks.named("javadocJar"))
            pom {
                name = "Ruler Diff"
                description = "Shows what changed in app size between two Ruler reports."
            }
        }
    }
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
    timeout = Duration.ofMinutes(5)
}
