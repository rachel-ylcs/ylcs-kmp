package love.yinlin.gradle

import org.gradle.api.Project
import org.gradle.api.artifacts.Configuration
import org.gradle.api.attributes.Usage
import org.gradle.api.file.RegularFile
import org.gradle.api.provider.Provider
import org.gradle.api.services.BuildService
import org.gradle.api.services.BuildServiceParameters
import java.util.concurrent.ConcurrentSkipListSet

object GeneratedBuildSources {
    private const val ELEMENTS = "rachelGeneratedBuildSourcesElements"
    private const val IDE_SOURCES = "rachelIdeGeneratedBuildSources"
    private const val SOURCES_USAGE = "rachel-generated-build-sources"
    private const val PREPARE_MODEL = "prepareKotlinBuildScriptModel"

    private fun elements(project: Project): Configuration = project.configurations.maybeCreate(ELEMENTS).apply {
        isCanBeConsumed = true
        isCanBeResolved = false
        attributes.attribute(Usage.USAGE_ATTRIBUTE, project.objects.named(Usage::class.java, SOURCES_USAGE))
    }

    fun publish(project: Project, source: Provider<RegularFile>) {
        project.artifacts.add(elements(project).name, source)
        if (project.path != ":") producers(project).get().paths.add(project.path)
        project.tasks.matching { it.name == PREPARE_MODEL }.configureEach {
            dependsOn(source)
        }
    }

    fun aggregate(project: Project) {
        val producers = producers(project)
        val sources = project.configurations.create(IDE_SOURCES) {
            isCanBeConsumed = false
            isCanBeResolved = true
            isTransitive = false
            attributes.attribute(Usage.USAGE_ATTRIBUTE, project.objects.named(Usage::class.java, SOURCES_USAGE))
        }
        sources.dependencies.addAllLater(project.providers.provider {
            producers.get().paths.map { path ->
                project.dependencies.project(mapOf("path" to path, "configuration" to ELEMENTS))
            }
        })
        project.tasks.matching { it.name == PREPARE_MODEL }.configureEach {
            dependsOn(sources)
        }
    }

    private fun producers(project: Project): Provider<GeneratedSourceProducers> =
        project.gradle.sharedServices.registerIfAbsent(IDE_SOURCES, GeneratedSourceProducers::class.java) {}
}

abstract class GeneratedSourceProducers : BuildService<BuildServiceParameters.None> {
    internal val paths = ConcurrentSkipListSet<String>()
}
