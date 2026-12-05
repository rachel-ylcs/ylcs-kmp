import org.gradle.api.artifacts.component.ModuleComponentIdentifier
import org.gradle.api.artifacts.component.ModuleComponentSelector
import org.gradle.api.artifacts.component.ProjectComponentIdentifier
import org.gradle.api.artifacts.result.ResolvedDependencyResult
import org.gradle.api.attributes.Attribute
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension
import org.jetbrains.kotlin.gradle.plugin.mpp.KotlinNativeTarget

val kar = gradle.extensions.extraProperties
val platform = kar.get("kar.platform") as String
val cmpVersion = kar.get("kar.cmp") as String
val portVersion = kar.get("rachel.adaptation.$platform.version") as String
val material = "org.jetbrains.compose.material:material"
val target = extensions.getByType<KotlinMultiplatformExtension>().targets.withType<KotlinNativeTarget>().single()
val main = target.compilations.getByName("main")
main.defaultSourceSet.kotlin.srcDir(layout.projectDirectory.dir("release"))
main.defaultSourceSet.dependencies { implementation("$material:$cmpVersion") }
configurations.configureEach { resolutionStrategy.useGlobalDependencySubstitutionRules.set(false) }

val classpath = configurations.named(main.compileDependencyConfigurationName)
tasks.register("verifyReleaseKar") {
    group = "verification"
    description = "Compile a Compose consumer against the assembled Maven repository"
    dependsOn(main.compileTaskProvider)
    notCompatibleWithConfigurationCache("Inspects the resolved release dependency graph")
    doLast {
        val configuration = classpath.get()
        val graph = configuration.incoming.resolutionResult
        val root = graph.rootComponent.get()
        check(graph.allComponents.none { it.id is ProjectComponentIdentifier && it != root }) {
            "Release consumer resolved a dependency to a local Gradle project"
        }
        val dependency = root.dependencies.filterIsInstance<ResolvedDependencyResult>().single {
            val request = it.requested as? ModuleComponentSelector
            request != null && "${request.group}:${request.module}" == material
        }
        val module = dependency.selected.id as ModuleComponentIdentifier
        val expected = "love.yinlin.adaptation.$platform.$material:$portVersion"
        check("${module.group}:${module.module}:${module.version}" == expected) { "Expected $expected, resolved ${module.displayName}" }
        val attribute = Attribute.of("org.jetbrains.kotlin.native.target", String::class.java)
        check(dependency.resolvedVariant.attributes.getAttribute(attribute) == target.konanTarget.name) {
            "Resolved ${dependency.resolvedVariant.displayName} for ${target.konanTarget.name}"
        }
        val library = configuration.incoming.artifactView { componentFilter { it == module } }.files.files
        check(library.isNotEmpty() && library.all { it.isFile && it.extension == "klib" }) { "KGP did not extract KLIBs for $expected" }
        logger.lifecycle("Assembled Maven repository: $expected -> ${dependency.resolvedVariant.displayName} (${target.konanTarget.name})")
    }
}
