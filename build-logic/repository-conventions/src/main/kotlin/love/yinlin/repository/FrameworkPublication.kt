package love.yinlin.repository

import love.yinlin.gradle.BuildDefaults
import org.gradle.api.Project
import org.gradle.api.publish.PublishingExtension
import org.gradle.api.publish.maven.tasks.PublishToMavenRepository
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

internal fun Project.configureFrameworkPublication(defaults: BuildDefaults, repository: File) {
    if (path != ":ylcs-module:core" || providers.gradleProperty("rachel.adaptation.publish").orNull != "true") return
    val base = providers.gradleProperty("adaptation.framework.baseRepository").orNull?.let(repository::resolve)
    val complete = providers.gradleProperty("adaptation.framework.complete").orNull?.let(repository::resolve)
    check(base == null || complete == null) { "Use the framework base repository and completed archive in separate invocations" }
    if (base != null) {
        defaults.publishing.central = false
        defaults.publishing.sign = false
        pluginManager.withPlugin("maven-publish") {
            extensions.getByType(PublishingExtension::class.java).repositories.maven {
                name = "FrameworkBase"
                url = uri(base)
            }
        }
    }
    if (complete != null) {
        val prefix = "core-${defaults.publishing.version}"
        val replacements = mapOf(
            "packKotlinArchive" to "$prefix.kar.xz",
            "sourcesJar" to "$prefix-sources.jar",
            "generateMetadataFileForKotlinMultiplatformPublication" to "$prefix.module",
        )
        tasks.configureEach {
            val replacement = replacements[name] ?: return@configureEach
            val file = complete.resolve(replacement)
            inputs.file(file)
            doLast("attachFrameworkOpenHarmonyVariant") {
                Files.copy(file.toPath(), outputs.files.singleFile.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
        }
    }
    tasks.withType(PublishToMavenRepository::class.java).configureEach {
        val publishingTask = this
        doFirst {
            if (publishingTask.publication.name == "kotlinMultiplatform" && publishingTask.repository.name == "mavenCentral") {
                check(complete != null) { "Assemble the OpenHarmony and Apple framework KAR before publishing Core" }
            }
        }
    }
}
