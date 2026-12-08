package love.yinlin.adaptation

import org.gradle.api.initialization.Settings
import java.io.File
import java.net.URI
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.Properties

@Suppress("UnstableApiUsage")
fun Settings.inheritHarmonyAndroidSdk(repository: File) {
    val workspaceProperties = layout.settingsDirectory.file("local.properties")
    val contents = providers.fileContents(workspaceProperties).asBytes.orNull ?: byteArrayOf()
    val properties = Properties().apply { contents.inputStream().use(::load) }
    if (!properties.getProperty("sdk.dir").isNullOrBlank()) return
    if (providers.environmentVariable("ANDROID_HOME").orNull?.isNotBlank() == true ||
        providers.environmentVariable("ANDROID_SDK_ROOT").orNull?.isNotBlank() == true ||
        providers.systemProperty("android.home").orNull?.isNotBlank() == true) return

    // AGP reads sdk.dir from the included build's own root, even for the shared Rachel modules.
    val repositoryProperties = layout.settingsDirectory.file(repository.resolve("local.properties").absolutePath)
    val source = providers.fileContents(repositoryProperties).asBytes.orNull ?: return
    val sdk = Properties().apply { source.inputStream().use(::load) }.getProperty("sdk.dir")?.takeIf { it.isNotBlank() } ?: return
    val inherited = Properties().apply { setProperty("sdk.dir", repository.resolve(sdk).canonicalFile.path) }
    val destination = workspaceProperties.asFile.toPath()
    val staging = Files.createTempFile(destination.parent, ".android-sdk-", ".properties")
    try {
        Files.newOutputStream(staging).use { output ->
            if (contents.isNotEmpty()) {
                output.write(contents)
                output.write('\n'.code)
            }
            inherited.store(output, "Android SDK inherited from the repository local.properties")
        }
        Files.move(staging, destination, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
    }
    finally { Files.deleteIfExists(staging) }
}

@Suppress("UnstableApiUsage")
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
        maven {
            url = URI("https://redirector.kotlinlang.org/maven/compose-dev")
            content { includeGroup("org.jetbrains.skiko") }
        }
    }
    if (harmony.has("rachel.harmony.modules")) {
        @Suppress("UNCHECKED_CAST")
        val ports = harmony.get("rachel.harmony.modules") as Map<String, String>
        @Suppress("UNCHECKED_CAST")
        val maven = harmony.get("rachel.harmony.mavenPorts") as Map<String, Pair<String, String>>
        val sources = extensions.getByType(AdaptationModules::class.java)
        for ([name, upstream] in ports) {
            sources.project(upstream, maven.getValue(upstream).first, ":$name", "ohos_arm64")
        }
        val paths = ports.entries.associate { [name, coordinate] -> coordinate to ":$name" }
        for ([upstream, route] in maven) {
            val [version, canonical] = route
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
