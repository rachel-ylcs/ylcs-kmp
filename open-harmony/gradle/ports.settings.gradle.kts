import java.nio.channels.FileChannel
import java.nio.file.Files
import java.nio.file.StandardOpenOption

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
fun hasPlatformLibrary(name: String) = platform.resolve("org.jetbrains.kotlin.native.platform.harmony.$name/default/manifest").isFile
fun ktorPrepared() = hasPlatformLibrary("tls") && ktorRoot.resolve(".prepared").isFile &&
    ktorSources.values.all { it.resolve("common/src").isDirectory }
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

fun portsPrepared() = workspace.resolve(".toolchain-ready").isFile && nativeUtils.isFile &&
    platformLibraries.filter { it != "tls" }.all(::hasPlatformLibrary) &&
    androidxSources.values.all { it.resolve(".prepared").isFile && it.resolve("commonMain").isDirectory } &&
    skikoSources.resolve(".prepared").isFile && skikoSources.resolve("skiko/skiko-skottie/src/nativeMain").isDirectory &&
    composeRoot.resolve(".prepared").isFile && composeSources.values.all { it.resolve("src").isDirectory } &&
    composeResourcesRoot.resolve(".prepared").isFile &&
    composeMavenSources.values.all { it.resolve(".prepared").isFile } &&
    modules.values.all { (key, tree) ->
        val root = sources.resolve("$key-${extras.get("rachel.harmony.$key")}")
        root.resolve(".prepared").isFile && root.resolve(tree).isDirectory
    } &&
    stdlib.isFile && Regex("""(?m)^native_targets=.*\bohos_arm64\b""").containsMatchIn(stdlib.readText())

if (harmony && extras.properties["rachel.harmony.prepareOnDemand"] == true) {
    val marker = workspace.resolve(".sources-ready")
    val identity = extras.get("rachel.harmony.sourceIdentity") as String
    val repository = directory.parentFile
    val parameters = gradle.startParameter
    val windows = System.getProperty("os.name").startsWith("Windows", ignoreCase = true)
    val forwarded = setOf("harmony.sdk.dir", "harmony.sdk.archive", "harmony.python", "harmony.jdk17", "harmony.officialNative")
    fun openHarmony(task: String) = buildList {
        if (!windows) add("bash")
        add(repository.resolve(if (windows) "gradlew.bat" else "gradlew").absolutePath)
        addAll(listOf("-p", directory.absolutePath, "--console=plain", "--gradle-user-home", parameters.gradleUserHomeDir.absolutePath,
            "-Prachel.harmony=true", "-Prachel.native.compose=false", task))
        if (parameters.isOffline) add("--offline")
        if (parameters.isBuildCacheEnabled) add("--build-cache")
        for ((key, value) in parameters.projectProperties) {
            if (key in forwarded) add("-P$key=$value")
        }
    }
    fun locked(name: String, prepare: () -> Unit) {
        val lockFile = workspace.resolveSibling("${workspace.name}.$name.lock").toPath()
        Files.createDirectories(lockFile.parent)
        FileChannel.open(lockFile, StandardOpenOption.CREATE, StandardOpenOption.WRITE).use { channel ->
            channel.lock().use { prepare() }
        }
    }
    fun ready() = marker.isFile && marker.readText() == identity && portsPrepared() && ktorPrepared()
    fun prepareSources() {
        println("Preparing OpenHarmony sources and toolchain for the versions selected in libs.versions.toml")
        val execution = providers.exec {
            workingDir(repository)
            commandLine(openHarmony("syncUpstream"))
            isIgnoreExitValue = true
        }
        check(execution.result.get().exitValue == 0) {
            "OpenHarmony syncUpstream failed:\n${execution.standardOutput.asText.get().takeLast(8000)}\n${execution.standardError.asText.get().takeLast(8000)}"
        }
        check(ready()) { "OpenHarmony syncUpstream completed without preparing all required sources and platform bindings in $workspace" }
    }
    if (!ready()) locked("sources") { if (!ready()) prepareSources() }

    // The Skiko cinterop inputs need the cross-compiled archives, which only the OpenHarmony build produces.
    val archives = listOf("librachel_skiko.a", "librachel_skottie.a").map { directory.resolve("build/skia/$skikoVersion/$it") }
    fun archivesReady() = archives.all(File::isFile)
    fun prepareArchives() {
        println("Cross-compiling the Skia and Skiko archives for Skiko $skikoVersion")
        val execution = providers.exec {
            workingDir(repository)
            commandLine(openHarmony("buildSkiko"))
            isIgnoreExitValue = true
        }
        check(execution.result.get().exitValue == 0) {
            "OpenHarmony buildSkiko failed:\n${execution.standardOutput.asText.get().takeLast(8000)}\n${execution.standardError.asText.get().takeLast(8000)}"
        }
        check(archivesReady()) { "OpenHarmony buildSkiko completed without producing ${archives.joinToString { it.name }} in ${archives.first().parentFile}" }
    }
    if (portsPrepared() && !archivesReady()) locked("skiko") { if (!archivesReady()) prepareArchives() }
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
