val settingsScript = checkNotNull(buildscript.sourceFile)
apply(from = settingsScript.resolveSibling("toolchain.settings.gradle.kts"))

val extras = gradle.extensions.extraProperties
val directory = extras.get("rachel.harmony.directory") as File
val adaptationRoot = directory.parentFile.resolve("ylcs-adaptation")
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
val ktorPrepared = hasPlatformLibrary("tls") && ktorRoot.resolve(".prepared").isFile &&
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

if (harmony && workspace.resolve(".toolchain-ready").isFile && nativeUtils.isFile &&
    platformLibraries.filter { it != "tls" }.all(::hasPlatformLibrary) &&
    androidxSources.values.all { it.resolve(".prepared").isFile && it.resolve("commonMain").isDirectory } &&
    skikoSources.resolve(".prepared").isFile &&
    composeRoot.resolve(".prepared").isFile && composeSources.values.all { it.resolve("src").isDirectory } &&
    composeResourcesRoot.resolve(".prepared").isFile &&
    composeMavenSources.values.all { it.resolve(".prepared").isFile } &&
    modules.values.all { (key, tree) ->
        val root = sources.resolve("$key-${extras.get("rachel.harmony.$key")}")
        root.resolve(".prepared").isFile && root.resolve(tree).isDirectory
    } &&
    stdlib.isFile && Regex("""(?m)^native_targets=.*\bohos_arm64\b""").containsMatchIn(stdlib.readText())) {
    val portPaths = mutableMapOf<String, String>()
    val businessBuild = extras.properties["rachel.harmony.businessBuild"] == true
    fun registerPort(module: String, projectName: String = module) {
        val registeredName = if (businessBuild) module else projectName
        if (businessBuild) require(registeredName.matches(Regex("[a-zA-Z][a-zA-Z0-9_-]*"))) {
            "Invalid type-safe project accessor name: $registeredName"
        }
        include(registeredName)
        portPaths[module] = ":$registeredName"
    }
    registerPort("skiko", "org.jetbrains.skiko.skiko")
    project(portPaths.getValue("skiko")).apply {
        projectDir = adaptationRoot.resolve("org.jetbrains.skiko.skiko")
        buildFileName = directory.resolve("gradle/ports/org.jetbrains.skiko.skiko.gradle.kts").relativeTo(projectDir).path
    }
    composeSources.forEach { (name, source) ->
        registerPort(name)
        project(portPaths.getValue(name)).apply {
            projectDir = source
            buildFileName = "harmony.gradle.kts"
        }
    }
    modules.forEach { (module, upstream) ->
        val (key, tree) = upstream
        registerPort(module, "org.jetbrains.kotlinx.$module")
        project(portPaths.getValue(module)).apply {
            projectDir = adaptationRoot.resolve("org.jetbrains.kotlinx.$module")
            buildFileName = directory.resolve("gradle/ports/org.jetbrains.kotlinx.$module.gradle.kts").relativeTo(projectDir).path
        }
        extras.set("rachel.harmony.${portPaths.getValue(module).removePrefix(":")}.sources", sources.resolve("$key-${extras.get("rachel.harmony.$key")}/$tree"))
    }
    androidxModules.forEach { (module, coordinate) ->
        registerPort(module)
        project(portPaths.getValue(module)).projectDir = androidxSources.getValue(coordinate)
    }
    val availableKtor = if (ktorPrepared) ktorSources else emptyMap()
    availableKtor.forEach { (module, source) ->
        registerPort(module)
        project(portPaths.getValue(module)).apply {
            projectDir = source
            buildFileName = "harmony.gradle.kts"
        }
    }
    extras.set("rachel.harmony.portPaths", portPaths.toMap())
    extras.set("rachel.harmony.modules", modules.keys.associateWith { "org.jetbrains.kotlinx:$it" } +
            androidxModules + availableKtor.keys.associateWith { "io.ktor:$it" } + ("skiko" to "org.jetbrains.skiko:skiko") +
            composeModules.mapValues { (name, family) -> "org.jetbrains.compose.$family:$name" } +
            composeMavenModules.mapValues { (name, upstream) -> "${upstream.first}:$name" } +
            ("components-resources" to "org.jetbrains.compose.components:components-resources"))
}
else {
    rootProject.buildFileName = directory.resolve("workspace/unprepared.gradle.kts").relativeTo(rootDir).path
}
