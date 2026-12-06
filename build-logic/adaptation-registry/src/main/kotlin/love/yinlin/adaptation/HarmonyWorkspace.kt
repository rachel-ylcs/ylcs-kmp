package love.yinlin.adaptation

import org.gradle.api.initialization.Settings
import java.io.File
import java.net.URI

fun Settings.useHarmonyWorkspace(repository: File) {
    val directory = repository.resolve("open-harmony")
    apply(mapOf("from" to directory.resolve("gradle/ports.settings.gradle.kts")))
    apply(mapOf("from" to directory.resolve("gradle/sdk.settings.gradle.kts")))

    val harmony = gradle.extensions.extraProperties
    dependencyResolutionManagement.repositories.apply {
        (harmony.get("rachel.harmony.mirror") as? String)?.let { mirror ->
            maven { url = URI("$mirror/central") }
            maven { url = URI("$mirror/google") }
        }
        google()
        mavenCentral()
    }
    if (harmony.has("rachel.harmony.modules")) {
        @Suppress("UNCHECKED_CAST")
        val ports = harmony.get("rachel.harmony.modules") as Map<String, String>
        @Suppress("UNCHECKED_CAST")
        val maven = harmony.get("rachel.harmony.mavenPorts") as Map<String, Pair<String, String>>
        @Suppress("UNCHECKED_CAST")
        val portPaths = harmony.get("rachel.harmony.portPaths") as Map<String, String>
        val sources = extensions.getByType(AdaptationModules::class.java)
        for ((name, upstream) in ports) {
            sources.project(upstream, maven.getValue(upstream).first, portPaths.getValue(name), "ohos_arm64")
        }
        val paths = ports.entries.associate { (name, coordinate) -> coordinate to portPaths.getValue(name) }
        for ((upstream, route) in maven) {
            val (version, canonical) = route
            if (upstream != canonical) paths[canonical]?.let { sources.project(upstream, version, it, "ohos_arm64") }
        }
        sources.supplied("org.jetbrains.kotlin:kotlin-native-platform")
        @Suppress("UNCHECKED_CAST")
        val ktor = harmony.get("rachel.harmony.ktorModules") as List<String>
        ktor.forEach { sources.supplied("io.ktor:${it.substringAfterLast('/')}") }
        sources.generatedDirectory((harmony.get("rachel.harmony.workspace") as File).resolve("adaptations").path)
        sources.directory(repository.resolve("ylcs-adaptation").path, repository.resolve("libs.versions.toml").path)
        rootProject.buildFileName = repository.resolve("build-logic/gradle/harmony-workspace.gradle.kts").relativeTo(rootDir).path
    }
}


/** Register OHOS variants from a separate third-party producer without re-including business modules. */
@Suppress("UnstableApiUsage")
fun Settings.useHarmonyInRoot(repository: File) {
    val shared = gradle.extensions.extraProperties
    shared.set("rachel.harmony.rootConsumer", true)
    val directory = repository.resolve("open-harmony")
    apply(mapOf("from" to directory.resolve("gradle/ports.settings.gradle.kts")))
    apply(mapOf("from" to directory.resolve("gradle/sdk.settings.gradle.kts")))
    val workspace = shared.get("rachel.harmony.workspace") as File
    val ready = shared.has("rachel.harmony.modules") && workspace.resolve(".unified-ready").isFile
    if (!ready) {
        shared.set("rachel.harmony.enabled", false)
        check(providers.gradleProperty("rachel.harmony.requirePrepared").orNull != "true") {
            "Prepare the unified OpenHarmony toolchain and ports: ./gradlew -p open-harmony prepareComposeRuntime"
        }
        includeBuild(directory.resolve("workspace")) { name = "rachel-harmony-ports" }
        return
    }
    @Suppress("UNCHECKED_CAST")
    val ports = shared.get("rachel.harmony.modules") as Map<String, String>
    @Suppress("UNCHECKED_CAST")
    val portPaths = shared.get("rachel.harmony.portPaths") as Map<String, String>
    @Suppress("UNCHECKED_CAST")
    val maven = shared.get("rachel.harmony.mavenPorts") as Map<String, Pair<String, String>>
    @Suppress("UNCHECKED_CAST")
    val generic = shared.get("rachel.harmony.genericMavenPorts") as Map<String, Pair<String, String>>
    val paths = ports.entries.associate { (name, coordinate) -> coordinate to portPaths.getValue(name) } +
        generic.keys.associateWith { adaptationProjectPath(it, false) }
    val routes = maven.mapNotNull { (upstream, route) ->
        val (version, canonical) = route
        paths[canonical]?.let { IncludedAdaptation(upstream, version, it, setOf("ohos_arm64")) }
    }
    // Native Desktop producers may own the same upstream coordinates for different targets.
    extensions.getByType(AdaptationModules::class.java).includeBuild(
        directory.resolve("workspace"), "rachel-harmony-ports", routes, markSupplied = false
    )
    gradle.lifecycle.beforeProject(ConfigureOpenHarmonyCompiler(workspace.resolve("dist"), workspace.resolve("kotlin-native-utils.jar")))
}
