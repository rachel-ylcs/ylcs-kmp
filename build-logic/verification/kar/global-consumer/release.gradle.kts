import org.gradle.api.artifacts.component.ModuleComponentIdentifier
import org.gradle.api.artifacts.component.ModuleComponentSelector
import org.gradle.api.artifacts.component.ProjectComponentIdentifier
import org.gradle.api.artifacts.result.ResolvedDependencyResult
import org.gradle.api.artifacts.result.UnresolvedDependencyResult
import org.gradle.api.attributes.Attribute
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension
import org.jetbrains.kotlin.gradle.plugin.mpp.KotlinNativeTarget

val kar = gradle.extensions.extraProperties
val platform = kar.get("kar.platform") as String
val cmpVersion = kar.get("kar.cmp") as String
val portVersion = kar.get("rachel.adaptation.$platform.version") as String
val material = "org.jetbrains.compose.material:material"
val kotlin = extensions.getByType<KotlinMultiplatformExtension>()
if (platform == "harmony") {
    @Suppress("UNCHECKED_CAST")
    val compilerArgs = kar.get("rachel.harmony.compilerArgs") as List<String>
    kotlin.compilerOptions.freeCompilerArgs.addAll(compilerArgs)
}
val target = kotlin.targets.withType<KotlinNativeTarget>().single()
val main = target.compilations.getByName("main")
main.defaultSourceSet.kotlin.srcDir(layout.projectDirectory.dir("release"))
main.defaultSourceSet.dependencies { implementation("$material:$cmpVersion") }
configurations.configureEach { resolutionStrategy.useGlobalDependencySubstitutionRules.set(false) }

val classpath = configurations.named(main.compileDependencyConfigurationName)
val mismatchedVersion = if (platform == "harmony") configurations.create("mismatchedOpenHarmonyMavenVersion") {
    isCanBeConsumed = false
    attributes.attribute(Attribute.of("org.jetbrains.kotlin.native.target", String::class.java), target.konanTarget.name)
    resolutionStrategy.useGlobalDependencySubstitutionRules.set(false)
    dependencies.add(project.dependencies.create("$material:9999.0"))
} else null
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
        if (mismatchedVersion != null) {
            val failure = mismatchedVersion.incoming.resolutionResult.rootComponent.get().dependencies.single() as UnresolvedDependencyResult
            val diagnostics = generateSequence(failure.failure as Throwable?) { it.cause }.joinToString("\n") { it.message.orEmpty() }
            check("conflicts with the published port for upstream $cmpVersion" in diagnostics) { diagnostics }
            logger.lifecycle("Rejected the incompatible OpenHarmony Maven request $material:9999.0")
        }
        logger.lifecycle("Assembled Maven repository: $expected -> ${dependency.resolvedVariant.displayName} (${target.konanTarget.name})")
    }
}
