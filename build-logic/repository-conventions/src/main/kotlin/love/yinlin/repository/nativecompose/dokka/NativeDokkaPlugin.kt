package love.yinlin.repository.nativecompose.dokka

import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.file.DuplicatesStrategy
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.Sync
import org.gradle.api.publish.PublishingExtension
import org.gradle.api.publish.maven.MavenPublication
import org.gradle.jvm.tasks.Jar
import org.gradle.kotlin.dsl.getByType
import org.gradle.kotlin.dsl.register
import org.gradle.kotlin.dsl.withType
import org.jetbrains.dokka.gradle.DokkaExtension
import org.jetbrains.dokka.gradle.tasks.DokkaGenerateTask
import java.io.File
import java.net.URI

class NativeDokkaPlugin : Plugin<Project> {
    override fun apply(project: Project) {
        project.pluginManager.apply("org.jetbrains.dokka")
        val publishDocs = project.providers.gradleProperty("rachel.adaptation.publish").orNull == "true" &&
            System.getProperty("os.name").startsWith("Mac", ignoreCase = true)
        if (publishDocs) {
            val html = project.extensions.getByType<DokkaExtension>().dokkaPublications.named("html")
            val docs = project.tasks.register<Jar>("nativeJavadocJar") {
                archiveClassifier.set("javadoc")
                dependsOn("dokkaGeneratePublicationHtml")
                from(html.flatMap { it.outputDirectory })
            }
            project.pluginManager.withPlugin("maven-publish") {
                project.extensions.getByType<PublishingExtension>().publications.withType(MavenPublication::class.java).configureEach {
                    if (name == "kotlinMultiplatform") {
                        artifacts.removeIf { it.classifier == "javadoc" }
                        artifact(docs)
                    }
                }
            }
        }
        project.afterEvaluate {
            val adaptationDirectory = (project.extensions.extraProperties.get("love.yinlin.adaptation.directory") as File).toPath()
            val repository = adaptationDirectory.parent.parent
            val dokka = project.extensions.getByType<DokkaExtension>()
            dokka.dokkaSourceSets.all {
                if (suppress.get()) return@all
                val sourceSetName = name
                val originalRoots = project.objects.fileCollection().from(sourceRoots.from.toList())
                val sources = project.tasks.register<Sync>("prepare${sourceSetName.replaceFirstChar(Char::uppercase)}DokkaSources") {
                    into(project.layout.buildDirectory.dir("dokka-sources/$sourceSetName"))
                    includeEmptyDirs = false
                    duplicatesStrategy = DuplicatesStrategy.EXCLUDE
                    from(originalRoots.asFileTree) {
                        include("**/*.kt", "**/*.java")
                        eachFile {
                            val original = file.canonicalFile.toPath()
                            require(original.startsWith(repository)) { "Native documentation source is outside $repository: $original" }
                            val category = if (original.startsWith(adaptationDirectory)) "adaptation" else "upstream"
                            path = "$category/${repository.relativize(original).toString().replace('\\', '/')}"
                        }
                    }
                }
                sourceRoots.setFrom(sources.map { it.destinationDir })
                sourceLink {
                    val revision = project.providers.environmentVariable("GITHUB_SHA").orElse("main")
                    localDirectory.set(project.layout.dir(sources.map { it.destinationDir.resolve("adaptation/ylcs-adaptation") }))
                    remoteUrl.set(revision.map { URI("https://github.com/rachel-ylcs/ylcs-kmp/tree/$it/ylcs-adaptation") })
                    remoteLineSuffix.set("#L")
                }
                if (!publishDocs) {
                    suppressedFiles.setFrom(sources.map { task ->
                        project.fileTree(task.destinationDir.resolve("upstream")) { include("**/*.kt", "**/*.java") }
                    })
                }
            }
            project.tasks.withType<DokkaGenerateTask>().configureEach {
                inputs.files(project.provider { dokka.dokkaSourceSets.filter { !it.suppress.get() }.map { it.sourceRoots } })
                    .withPropertyName("nativeDocumentationAnalysisSources")
                    .withPathSensitivity(PathSensitivity.RELATIVE)
            }
        }
    }
}
