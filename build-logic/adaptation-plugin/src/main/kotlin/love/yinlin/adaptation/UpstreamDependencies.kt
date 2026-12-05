package love.yinlin.adaptation

import groovy.json.JsonSlurper
import org.gradle.api.Project
import org.gradle.api.artifacts.ExternalModuleDependency
import org.gradle.api.attributes.Category

internal fun Project.configureUpstreamDependencies(apiConfiguration: String, upstream: String) {
    val metadata = configurations.detachedConfiguration(dependencies.create("$upstream@module")).apply {
        isTransitive = false
        resolutionStrategy.useGlobalDependencySubstitutionRules.set(false)
    }.incoming.artifactView { isLenient = true }.files

    configurations.named(apiConfiguration).configure {
        dependencies.addAllLater(project.provider {
            val file = metadata.files.singleOrNull() ?: return@provider emptyList()
            val component = JsonSlurper().parse(file) as Map<*, *>
            val variants = (component["variants"] as? List<*>).orEmpty().filterIsInstance<Map<*, *>>()
            variants.filter { variant ->
                val attributes = variant["attributes"] as? Map<*, *>
                attributes?.get("org.jetbrains.kotlin.platform.type") == "common" &&
                    attributes["org.gradle.category"] == "library" && "available-at" !in variant
            }.flatMap { variant -> (variant["dependencies"] as? List<*>).orEmpty() }.distinct().map { record ->
                val module = record as Map<*, *>
                val dependency = project.dependencies.create("${module["group"]}:${module["module"]}") as ExternalModuleDependency
                val version = module["version"] as? Map<*, *>
                dependency.version {
                    (version?.get("requires") as? String)?.let(::require)
                    (version?.get("strictly") as? String)?.let(::strictly)
                    (version?.get("prefers") as? String)?.let(::prefer)
                }
                val category = (module["attributes"] as? Map<*, *>)?.get(Category.CATEGORY_ATTRIBUTE.name) as? String
                if (category != null) dependency.attributes { attribute(Category.CATEGORY_ATTRIBUTE, objects.named(Category::class.java, category)) }
                dependency
            }
        })
    }
}
