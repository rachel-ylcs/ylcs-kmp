package love.yinlin.repository

import love.yinlin.adaptation.declaresHarmonyTarget
import love.yinlin.gradle.BuildDefaults
import org.gradle.api.Project
import org.gradle.api.publish.PublishingExtension
import org.gradle.api.publish.maven.MavenPublication
import org.gradle.api.publish.maven.tasks.PublishToMavenRepository
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

internal fun Project.configureFrameworkPublication(defaults: BuildDefaults, repository: File) {
    if (!path.startsWith(":ylcs-module:") || providers.gradleProperty("rachel.adaptation.publish").orNull != "true") return
    val script = providers.fileContents(layout.projectDirectory.file("build.gradle.kts")).asText.orNull ?: return
    if (!declaresHarmonyTarget(script)) return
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
        pluginManager.withPlugin("maven-publish") {
            val replacements = mapOf(
                "packKotlinArchive" to ".kar.xz",
                "sourcesJar" to "-sources.jar",
                "generateMetadataFileForKotlinMultiplatformPublication" to ".module",
            )
            extensions.getByType(PublishingExtension::class.java).publications.withType(MavenPublication::class.java)
                .matching { it.name == "kotlinMultiplatform" }.configureEach {
                    val publication = this
                    tasks.configureEach {
                        val suffix = replacements[name] ?: return@configureEach
                        val file = providers.provider {
                            val prefix = "${publication.artifactId}-${publication.version}"
                            complete.resolve("${publication.groupId.replace('.', '/')}/${publication.artifactId}/${publication.version}/$prefix$suffix")
                        }
                        inputs.file(file)
                        doLast("attachFrameworkOpenHarmonyVariant") {
                            Files.copy(file.get().toPath(), outputs.files.singleFile.toPath(), StandardCopyOption.REPLACE_EXISTING)
                        }
                    }
                }
        }
    }
    tasks.withType(PublishToMavenRepository::class.java).configureEach {
        val publishingTask = this
        doFirst {
            if (publishingTask.publication.name == "kotlinMultiplatform" && publishingTask.repository.name == "mavenCentral") {
                check(complete != null) { "Assemble the OpenHarmony framework KAR before publishing ${publishingTask.publication.artifactId}" }
            }
        }
    }
}
