package love.yinlin.repository.nativecompose

import groovy.json.JsonSlurper
import love.yinlin.adaptation.AdaptationModules
import love.yinlin.adaptation.IncludedAdaptation
import love.yinlin.nativebridge.NativeBridgeSettingsPlugin
import love.yinlin.repository.RepositorySettings
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.initialization.Settings
import org.gradle.api.provider.Property
import org.gradle.api.provider.ValueSource
import org.gradle.api.provider.ValueSourceParameters
import org.gradle.kotlin.dsl.getByType
import java.io.File

private fun Settings.includeNativeComposeSources(directory: File): File {
    val generation = providers.of(NativeComposeWorkspace::class.java) {
        parameters.directory.fileValue(directory)
        parameters.offline.set(gradle.startParameter.isOffline)
        parameters.ideaSync.set(providers.systemProperty("idea.sync.active").map(String::toBoolean).orElse(false))
    }.get()
    val extras = gradle.extensions.extraProperties
    extras.set("love.yinlin.nativeCompose.generation", generation)
    val skiko = JsonSlurper().parse(generation.resolve("metadata/skiko.json")) as Map<*, *>
    for (rule in listOf("skiko-core", "skiko-skottie")) {
        extras.set("love.yinlin.nativeBridge.version.$rule", skiko["version"] as String)
    }
    val adaptationRoot = directory.parentFile.resolve("ylcs-adaptation")
    val targets = setOf("mingw_x64", "linux_x64", "macos_arm64")
    val skikoVersion = skiko["version"] as String
    includePortSources(generation.resolve("skiko/workspace/skiko"), "skiko", adaptationRoot, mapOf(
        "skiko-core" to IncludedAdaptation("org.jetbrains.skiko:skiko", skikoVersion, ":", targets, "love.yinlin.adaptation.native.org.jetbrains.skiko:skiko"),
        "skiko-skottie" to IncludedAdaptation("org.jetbrains.skiko:skiko-skottie", skikoVersion, ":skiko-skottie", targets, "love.yinlin.adaptation.native.org.jetbrains.skiko:skiko-skottie"),
    ))

    val compose = JsonSlurper().parse(generation.resolve("metadata/compose.json")) as Map<*, *>
    val modules = compose["modules"] as Map<*, *>
    val projects = modules.entries.associate { (artifact, value) ->
        val module = value as Map<*, *>
        val rule = "compose-$artifact"
        gradle.extensions.extraProperties.set("love.yinlin.nativeBridge.version.$rule", module["version"] as String)
        val upstream = module["upstreamGroup"] ?: "org.jetbrains.compose.${module["family"] ?: "ui"}"
        rule to IncludedAdaptation("$upstream:$artifact", module["version"] as String, ":$artifact", targets,
            "love.yinlin.adaptation.native.$upstream:$artifact")
    }
    includePortSources(generation.resolve("compose/workspace/native-desktop"), "compose-ui", adaptationRoot, projects)
    return generation
}

private fun Settings.includePortSources(directory: File, name: String, root: File, modules: Map<String, IncludedAdaptation>) {
    val rules = modules.entries.associate { it.value.upstream to it.key }
    extensions.getByType<AdaptationModules>().includeBuild(directory, name, modules.values.toList()) { module, selector ->
        val rule = rules.getValue(module.upstream)
        val extras = gradle.extensions.extraProperties
        extras.set("love.yinlin.nativeBridge.source.$rule", selector)
        extras.set("love.yinlin.nativeBridge.sourceInfo.$rule", mapOf("build" to name, "project" to module.projectPath,
            "adaptation" to root.resolve("${module.upstream.replace(':', '.')}/build.gradle.kts").invariantSeparatorsPath))
    }
}

internal fun Settings.nativeComposeMaintainer(configuration: RepositorySettings): File {
    gradle.extensions.extraProperties.set("love.yinlin.nativeCompose.maintainer", true)

    pluginManager.apply(NativeBridgeSettingsPlugin::class.java)
    configuration.modules {
        module("native-compose")
    }

    val directory = settingsDir.resolve("native-compose")
    return includeNativeComposeSources(directory)
}

internal abstract class NativeComposeWorkspace : ValueSource<File, NativeComposeWorkspace.Parameters> {
    interface Parameters : ValueSourceParameters {
        val directory: DirectoryProperty
        val offline: Property<Boolean>
        val ideaSync: Property<Boolean>
    }

    // Include builds need prepared sources during settings evaluation.
    override fun obtain(): File {
        val sync = NativeUpstreamSync(parameters.directory.get().asFile)
        val offline = parameters.offline.get()
        return if (parameters.ideaSync.get()) sync.prepareForSettings(offline) else sync.prepare(offline)
    }
}
