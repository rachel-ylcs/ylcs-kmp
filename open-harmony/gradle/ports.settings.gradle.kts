import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.logging.Logging
import org.gradle.api.provider.ListProperty
import org.gradle.api.provider.Property
import org.gradle.api.provider.ValueSource
import org.gradle.api.provider.ValueSourceParameters
import org.gradle.process.ExecOperations
import java.nio.channels.FileChannel
import java.nio.file.Files
import java.nio.file.StandardOpenOption
import javax.inject.Inject

abstract class PrepareHarmonyIdeInputs @Inject constructor(private val execOperations: ExecOperations) : ValueSource<Boolean, PrepareHarmonyIdeInputs.Parameters> {
    interface Parameters : ValueSourceParameters {
        val repository: DirectoryProperty
        val command: ListProperty<String>
        val marker: RegularFileProperty
        val identity: Property<String>
        val files: ListProperty<File>
        val directories: ListProperty<File>
        val archives: ListProperty<File>
        val stdlib: RegularFileProperty
    }

    override fun obtain(): Boolean {
        val marker = parameters.marker.get().asFile
        fun ready() = marker.isFile && marker.readText() == parameters.identity.get() &&
            portsPrepared(parameters.files.get(), parameters.directories.get(), parameters.stdlib.get().asFile) &&
            parameters.archives.get().all { it.isFile && it.length() > 0L }
        if (ready()) return true

        val workspace = marker.parentFile
        val lockFile = workspace.resolveSibling("${workspace.name}.sources.lock").toPath()
        Files.createDirectories(lockFile.parent)
        FileChannel.open(lockFile, StandardOpenOption.CREATE, StandardOpenOption.WRITE).use { channel ->
            channel.lock().use {
                if (ready()) return true
                Logging.getLogger(PrepareHarmonyIdeInputs::class.java).lifecycle("Preparing OpenHarmony IDE inputs in $workspace")
                val result = execOperations.exec {
                    workingDir(parameters.repository.get().asFile)
                    commandLine(parameters.command.get())
                    isIgnoreExitValue = true
                }
                check(result.exitValue == 0) { "OpenHarmony prepareIdeInputs failed with exit code ${result.exitValue}. See the Gradle output above." }
                check(ready()) { "OpenHarmony prepareIdeInputs did not prepare all required inputs in $workspace" }
            }
        }
        return true
    }

    companion object {
        fun portsPrepared(files: List<File>, directories: List<File>, stdlib: File) = files.all(File::isFile) &&
            directories.all(File::isDirectory) && stdlib.isFile && Regex("""(?m)^native_targets=.*\bohos_arm64\b""").containsMatchIn(stdlib.readText())
    }
}

val settingsScript = checkNotNull(buildscript.sourceFile)
apply(from = settingsScript.resolveSibling("toolchain.settings.gradle.kts"))

val extras = gradle.extensions.extraProperties
val directory = extras.get("rachel.harmony.directory") as File
val vendor = extras.get("rachel.harmony.vendor") as File
val workspace = extras.get("rachel.harmony.workspace") as File
val harmony = extras.get("rachel.harmony.enabled") as Boolean
@Suppress("UNCHECKED_CAST")
val androidx = extras.get("rachel.harmony.androidx") as Map<String, String>
val androidxSources = androidx.mapValues { (coordinate, version) ->
    vendor.resolve("androidx-sources/${coordinate.substringAfter(':')}-$version")
}
val androidxModules = androidx.keys.associateBy { coordinate ->
    if (coordinate == "androidx.compose.runtime:runtime") "compose-runtime" else coordinate.substringAfter(':')
}
val ktorVersion = extras.get("rachel.harmony.ktor") as String
@Suppress("UNCHECKED_CAST")
val ktorModules = extras.get("rachel.harmony.ktorModules") as List<String>
val ktorRoot = vendor.resolve("ktor-sources/$ktorVersion")
val ktorSources = ktorModules.associate { it.substringAfterLast('/') to ktorRoot.resolve(it) }
val nativeUtils = workspace.resolve("kotlin-native-utils.jar")
val stdlib = workspace.resolve("dist/klib/common/stdlib/default/manifest")
@Suppress("UNCHECKED_CAST")
val platformLibraries = extras.get("rachel.harmony.platformLibraries") as List<String>
val platform = workspace.resolve("dist/klib/platform/ohos_arm64")
fun platformManifest(name: String) = platform.resolve("org.jetbrains.kotlin.native.platform.harmony.$name/default/manifest")
val ktorFiles = listOf(platformManifest("tls"), ktorRoot.resolve(".prepared"))
val ktorDirectories = ktorSources.values.map { it.resolve("common/src") }
fun ktorPrepared() = ktorFiles.all(File::isFile) && ktorDirectories.all(File::isDirectory)
val sources = vendor.resolve("kotlinx-sources")
val skikoVersion = extras.get("rachel.harmony.skiko") as String
val skikoSources = vendor.resolve("skiko-sources/$skikoVersion")
val cmp = extras.get("rachel.harmony.cmp") as String
@Suppress("UNCHECKED_CAST")
val composeModules = extras.get("rachel.harmony.composeModules") as Map<String, String>
val composeRoot = vendor.resolve("compose-ui-sources/$cmp")
val composeResourcesRoot = vendor.resolve("compose-resources-sources/$cmp")
@Suppress("UNCHECKED_CAST")
val composeMavenModules = extras.get("rachel.harmony.composeMavenModules") as Map<String, Pair<String, String>>
val composeMavenSources = composeMavenModules.mapValues { (name, upstream) ->
    vendor.resolve("compose-maven-sources/${upstream.second}/$name")
}
val composeSources = composeModules.mapValues { (name, family) -> composeRoot.resolve("compose/$family/$name") } +
        composeMavenSources + ("components-resources" to composeResourcesRoot.resolve("components/resources/library"))
@Suppress("UNCHECKED_CAST")
val modules = extras.get("rachel.harmony.kotlinxModules") as Map<String, Pair<String, String>>

dependencyResolutionManagement.versionCatalogs.create("libs") {
    from(files(directory.parentFile.resolve("libs.versions.toml")))
}

val kotlinxSources = modules.values.map { (key, tree) -> sources.resolve("$key-${extras.get("rachel.harmony.$key")}") to tree }
val portFiles = listOf(workspace.resolve(".toolchain-ready"), nativeUtils) + platformLibraries.filter { it != "tls" }.map(::platformManifest) +
    (androidxSources.values + skikoSources + composeRoot + composeResourcesRoot + composeMavenSources.values + kotlinxSources.map { it.first })
        .map { it.resolve(".prepared") }
val portDirectories = androidxSources.values.map { it.resolve("commonMain") } + skikoSources.resolve("skiko/skiko-skottie/src/nativeMain") +
    composeSources.values.map { it.resolve("src") } + kotlinxSources.map { (root, tree) -> root.resolve(tree) }
fun portsPrepared() = PrepareHarmonyIdeInputs.portsPrepared(portFiles, portDirectories, stdlib)

if (harmony && extras.properties["rachel.harmony.prepareOnDemand"] == true) {
    val repository = directory.parentFile
    val start = gradle.startParameter
    val windows = System.getProperty("os.name").startsWith("Windows", ignoreCase = true)
    val forwarded = setOf("harmony.sdk.dir", "harmony.sdk.archive", "harmony.python", "harmony.jdk17", "harmony.officialNative")
    val command = buildList {
        if (!windows) add("bash")
        add(repository.resolve(if (windows) "gradlew.bat" else "gradlew").absolutePath)
        addAll(listOf("-p", directory.absolutePath, "--console=plain", "--gradle-user-home", start.gradleUserHomeDir.absolutePath,
            "-Prachel.harmony=true", "-Prachel.native.compose=false", "prepareIdeInputs"))
        if (start.isOffline) add("--offline")
        if (start.isBuildCacheEnabled) add("--build-cache")
        for ((key, value) in start.projectProperties) {
            if (key in forwarded) add("-P$key=$value")
        }
    }
    providers.of(PrepareHarmonyIdeInputs::class.java) {
        parameters.repository.fileValue(repository)
        parameters.command.set(command)
        parameters.marker.fileValue(workspace.resolve(".ide-inputs-ready"))
        parameters.identity.set(extras.get("rachel.harmony.sourceIdentity") as String)
        parameters.files.set(portFiles + ktorFiles)
        parameters.directories.set(portDirectories + ktorDirectories)
        parameters.archives.set(listOf("librachel_skiko.a", "librachel_skottie.a").map { directory.resolve("build/skia/$skikoVersion/$it") })
        parameters.stdlib.fileValue(stdlib)
    }.get()
}

if (harmony && portsPrepared()) {
    include("skiko")
    project(":skiko").apply {
        projectDir = workspace.resolve("port-projects/skiko").apply { mkdirs() }
        buildFileName = directory.resolve("gradle/ports/org.jetbrains.skiko.skiko.gradle.kts").relativeTo(projectDir).path
    }
    include("skiko-skottie")
    project(":skiko-skottie").apply {
        projectDir = workspace.resolve("port-projects/skiko-skottie").apply { mkdirs() }
        buildFileName = directory.resolve("gradle/ports/org.jetbrains.skiko.skiko-skottie.gradle.kts").relativeTo(projectDir).path
    }
    include("jetbrains-annotations")
    project(":jetbrains-annotations").apply {
        projectDir = workspace.resolve("port-projects/jetbrains-annotations").apply { mkdirs() }
        buildFileName = directory.resolve("gradle/ports/org.jetbrains.annotations.gradle.kts").relativeTo(projectDir).path
    }
    composeSources.forEach { (name, source) ->
        include(name)
        project(":$name").apply {
            projectDir = source
            buildFileName = "harmony.gradle.kts"
        }
    }
    modules.forEach { (module, upstream) ->
        val (key, tree) = upstream
        include(module)
        project(":$module").apply {
            projectDir = workspace.resolve("port-projects/$module").apply { mkdirs() }
            buildFileName = directory.resolve("gradle/ports/org.jetbrains.kotlinx.$module.gradle.kts").relativeTo(projectDir).path
        }
        extras.set("rachel.harmony.$module.sources", sources.resolve("$key-${extras.get("rachel.harmony.$key")}/$tree"))
    }
    androidxModules.forEach { (module, coordinate) ->
        include(module)
        project(":$module").projectDir = androidxSources.getValue(coordinate)
    }
    val availableKtor = if (ktorPrepared()) ktorSources else emptyMap()
    availableKtor.forEach { (module, source) ->
        include(module)
        project(":$module").apply {
            projectDir = source
            buildFileName = "harmony.gradle.kts"
        }
    }
    extras.set("rachel.harmony.modules", modules.keys.associateWith { "org.jetbrains.kotlinx:$it" } +
            androidxModules + availableKtor.keys.associateWith { "io.ktor:$it" } +
            mapOf("skiko" to "org.jetbrains.skiko:skiko", "skiko-skottie" to "org.jetbrains.skiko:skiko-skottie",
                "jetbrains-annotations" to "org.jetbrains:annotations") +
            composeModules.mapValues { (name, family) -> "org.jetbrains.compose.$family:$name" } +
            composeMavenModules.mapValues { (name, upstream) -> "${upstream.first}:$name" } +
            ("components-resources" to "org.jetbrains.compose.components:components-resources"))
}
else {
    rootProject.buildFileName = directory.resolve("workspace/unprepared.gradle.kts").relativeTo(rootDir).path
}
