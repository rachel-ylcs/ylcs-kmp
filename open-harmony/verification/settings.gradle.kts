rootProject.name = "harmony-verification"
apply(from = "../gradle/toolchain.settings.gradle.kts")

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
val sources = vendor.resolve("kotlinx-sources")
val skikoVersion = extras.get("rachel.harmony.skiko") as String
val skikoSources = vendor.resolve("skiko-sources/$skikoVersion")
val cmp = extras.get("rachel.harmony.cmp") as String
@Suppress("UNCHECKED_CAST")
val composeUiModules = extras.get("rachel.harmony.composeUiModules") as List<String>
val composeUiSources = vendor.resolve("compose-ui-sources/$cmp")
val modules = mapOf(
    "atomicfu" to ("atomicfu" to "atomicfu"),
    "kotlinx-coroutines-core" to ("coroutines" to "kotlinx-coroutines-core"),
    "kotlinx-coroutines-test" to ("coroutines" to "kotlinx-coroutines-test"),
    "kotlinx-io-bytestring" to ("io" to "bytestring"),
    "kotlinx-io-core" to ("io" to "core"),
    "kotlinx-serialization-core" to ("serialization" to "core"),
    "kotlinx-serialization-json" to ("serialization" to "formats/json"),
    "kotlinx-serialization-json-io" to ("serialization" to "formats/json-io"),
    "kotlinx-datetime" to ("datetime" to "core")
)

dependencyResolutionManagement.versionCatalogs.create("libs") {
    from(files(directory.parentFile.resolve("libs.versions.toml")))
}

if (harmony && workspace.resolve(".toolchain-ready").isFile && nativeUtils.isFile &&
    platformLibraries.all { platform.resolve("org.jetbrains.kotlin.native.platform.harmony.$it/default/manifest").isFile } &&
    androidxSources.values.all { it.resolve(".prepared").isFile && it.resolve("commonMain").isDirectory } &&
    ktorRoot.resolve(".prepared").isFile && ktorSources.values.all { it.resolve("common/src").isDirectory } &&
    skikoSources.resolve(".prepared").isFile &&
    composeUiSources.resolve(".prepared").isFile && composeUiModules.all { composeUiSources.resolve("compose/ui/$it/src").isDirectory } &&
    modules.values.all { (key, tree) ->
        val root = sources.resolve("$key-${extras.get("rachel.harmony.$key")}")
        root.resolve(".prepared").isFile && root.resolve(tree).isDirectory
    } &&
    stdlib.isFile && Regex("""(?m)^native_targets=.*\bohos_arm64\b""").containsMatchIn(stdlib.readText())) {
    include("runtime", "application", "skiko")
    project(":skiko").projectDir = directory.resolve("adaptation/org.jetbrains.skiko_skiko")
    composeUiModules.forEach { name ->
        include(name)
        project(":$name").apply {
            projectDir = composeUiSources.resolve("compose/ui/$name")
            buildFileName = "harmony.gradle.kts"
        }
    }
    modules.forEach { (module, upstream) ->
        val (key, tree) = upstream
        include(module)
        project(":$module").projectDir = directory.resolve("adaptation/org.jetbrains.kotlinx_$module")
        extras.set("rachel.harmony.$module.sources", sources.resolve("$key-${extras.get("rachel.harmony.$key")}/$tree"))
    }
    androidxModules.forEach { (module, coordinate) ->
        include(module)
        project(":$module").projectDir = androidxSources.getValue(coordinate)
    }
    ktorSources.forEach { (module, source) ->
        include(module)
        project(":$module").apply {
            projectDir = source
            buildFileName = "harmony.gradle.kts"
        }
    }
    extras.set("rachel.harmony.modules", modules.keys.associateWith { "org.jetbrains.kotlinx:$it" } +
            androidxModules + ktorSources.keys.associateWith { "io.ktor:$it" } + ("skiko" to "org.jetbrains.skiko:skiko") +
            composeUiModules.associateWith { "org.jetbrains.compose.ui:$it" })
}
else {
    rootProject.buildFileName = "unprepared.gradle.kts"
}
