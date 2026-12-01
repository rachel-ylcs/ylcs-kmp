import java.util.Properties

rootProject.name = "harmony-verification"
apply(from = "../gradle/toolchain.settings.gradle.kts")

val extras = gradle.extensions.extraProperties
val directory = extras.get("rachel.harmony.directory") as File
val workspace = extras.get("rachel.harmony.workspace") as File
val localProperties = Properties().apply {
    val file = directory.parentFile.resolve("local.properties")
    if (file.isFile) file.inputStream().use(::load)
}
extras.set("rachel.harmony.mirror", localProperties.getProperty("mirror")?.trimEnd('/'))
val harmony = !localProperties.getProperty("rachel.harmony")?.trim().equals("false", ignoreCase = true)
val nativeUtils = workspace.resolve("kotlin-native-utils.jar")
val stdlib = workspace.resolve("dist/klib/common/stdlib/default/manifest")
@Suppress("UNCHECKED_CAST")
val platformLibraries = extras.get("rachel.harmony.platformLibraries") as List<String>
val platform = workspace.resolve("dist/klib/platform/ohos_arm64")
val sources = directory.resolve("vendor/kotlinx-sources")
val modules = mapOf(
    "atomicfu" to ("atomicfu" to "atomicfu"),
    "kotlinx-coroutines-core" to ("coroutines" to "kotlinx-coroutines-core"),
    "kotlinx-io-bytestring" to ("io" to "bytestring"),
    "kotlinx-io-core" to ("io" to "core"),
    "kotlinx-serialization-core" to ("serialization" to "core"),
    "kotlinx-serialization-json" to ("serialization" to "formats/json"),
    "kotlinx-datetime" to ("datetime" to "core")
)

dependencyResolutionManagement.versionCatalogs.create("libs") {
    from(files(directory.parentFile.resolve("libs.versions.toml")))
}

if (harmony && workspace.resolve(".toolchain-ready").isFile && nativeUtils.isFile &&
    platformLibraries.all { platform.resolve("org.jetbrains.kotlin.native.platform.harmony.$it/default/manifest").isFile } &&
    modules.values.all { (key, tree) ->
        val root = sources.resolve("$key-${extras.get("rachel.harmony.$key")}")
        root.resolve(".prepared").isFile && root.resolve(tree).isDirectory
    } &&
    stdlib.isFile && Regex("""(?m)^native_targets=.*\bohos_arm64\b""").containsMatchIn(stdlib.readText())) {
    include("runtime", "application")
    modules.forEach { (module, upstream) ->
        val (key, tree) = upstream
        include(module)
        project(":$module").projectDir = directory.resolve("adaptation/org.jetbrains.kotlinx_$module")
        extras.set("rachel.harmony.$module.sources", sources.resolve("$key-${extras.get("rachel.harmony.$key")}/$tree"))
    }
    extras.set("rachel.harmony.modules", modules.keys.toList())
}
else {
    rootProject.buildFileName = "unprepared.gradle.kts"
}
