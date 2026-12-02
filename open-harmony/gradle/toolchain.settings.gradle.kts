import java.security.MessageDigest
import java.util.Properties

val directory = if (settingsDir.resolve("upstream").isDirectory) settingsDir else settingsDir.parentFile
val vendor = directory.parentFile.resolve("vendor/open-harmony")
val catalog = directory.parentFile.resolve("libs.versions.toml").readText()
fun version(key: String) = checkNotNull(Regex("""(?m)^$key\s*=\s*"([^"]+)"\s*$""").find(catalog)) {
    "Cannot read the $key version from libs.versions.toml"
}.groupValues[1]
val kotlin = version("kotlin")
val patch = directory.resolve("upstream/patches/kotlin-ohos-arm64.patch")
val patchHash = MessageDigest.getInstance("SHA-256").digest(patch.readBytes()).take(6).joinToString("") { "%02x".format(it) }
val linux = System.getProperty("os.name").startsWith("Linux", ignoreCase = true)
val workspace = vendor.resolve("ohos-$kotlin-$patchHash${if (linux) "-linux-x64" else ""}")
val localProperties = Properties().apply {
    val file = directory.parentFile.resolve("local.properties")
    if (file.isFile) file.inputStream().use(::load)
}
val androidx = mapOf(
    "androidx.annotation:annotation" to version("annotation"),
    "androidx.collection:collection" to version("collection"),
    "androidx.graphics:graphics-shapes" to version("graphics-shapes"),
    "androidx.window:window-core" to version("window-core"),
    "androidx.compose.runtime:runtime-annotation" to version("cmp"),
    "androidx.compose.runtime:runtime" to version("cmp"),
    "androidx.compose.runtime:runtime-saveable" to version("cmp"),
    "androidx.compose.runtime:runtime-retain" to version("cmp"),
    "androidx.lifecycle:lifecycle-common" to version("lifecycle"),
    "androidx.lifecycle:lifecycle-runtime" to version("lifecycle"),
    "androidx.lifecycle:lifecycle-viewmodel" to version("lifecycle"),
    "androidx.lifecycle:lifecycle-viewmodel-savedstate" to version("lifecycle"),
    "androidx.lifecycle:lifecycle-runtime-compose" to version("lifecycle"),
    "androidx.lifecycle:lifecycle-viewmodel-compose" to version("lifecycle"),
    "androidx.lifecycle:lifecycle-viewmodel-navigation3" to version("lifecycle"),
    "androidx.savedstate:savedstate" to version("savedstate"),
    "androidx.savedstate:savedstate-compose" to version("savedstate"),
    "androidx.navigationevent:navigationevent" to version("navigation-event"),
    "androidx.navigationevent:navigationevent-compose" to version("navigation-event"),
    "androidx.navigation3:navigation3-runtime" to version("navigation3")
)
val ktorModules = listOf(
    "ktor-io", "ktor-utils", "ktor-http", "ktor-http/ktor-http-cio", "ktor-network", "ktor-network/ktor-network-tls",
    "ktor-shared/ktor-events", "ktor-shared/ktor-sse", "ktor-shared/ktor-websockets", "ktor-shared/ktor-websocket-serialization",
    "ktor-shared/ktor-openapi-schema", "ktor-shared/ktor-serialization",
    "ktor-shared/ktor-serialization/ktor-serialization-kotlinx",
    "ktor-shared/ktor-serialization/ktor-serialization-kotlinx/ktor-serialization-kotlinx-json",
    "ktor-client/ktor-client-core", "ktor-client/ktor-client-cio",
    "ktor-client/ktor-client-plugins/ktor-client-content-negotiation",
    "ktor-client/ktor-client-plugins/ktor-client-encoding", "ktor-client/ktor-client-plugins/ktor-client-websockets"
)

gradle.extensions.extraProperties.apply {
    set("rachel.harmony.kotlin", kotlin)
    set("rachel.harmony.workspace", workspace)
    set("rachel.harmony.directory", directory)
    set("rachel.harmony.vendor", vendor)
    set("rachel.harmony.konanData", vendor.resolve(if (linux) "konan-data-linux-x64" else "konan-data"))
    set("rachel.harmony.coroutines", version("coroutines"))
    set("rachel.harmony.atomicfu", version("atomicfu"))
    set("rachel.harmony.io", version("io"))
    set("rachel.harmony.serialization", version("json"))
    set("rachel.harmony.datetime", version("datetime"))
    set("rachel.harmony.androidx", androidx)
    set("rachel.harmony.ktor", version("ktor"))
    set("rachel.harmony.mbedtls", version("mbedtls"))
    set("rachel.harmony.skiko", version("skiko"))
    set("rachel.harmony.cmp", version("cmp"))
    set("rachel.harmony.composeUiModules", listOf("ui-util", "ui-geometry", "ui-unit", "ui-graphics", "ui-text", "ui-skiko", "ui-backhandler", "ui"))
    set("rachel.harmony.ktorModules", ktorModules)
    set("rachel.harmony.mirror", localProperties.getProperty("mirror")?.trimEnd('/'))
    set("rachel.harmony.enabled", !localProperties.getProperty("rachel.harmony")?.trim().equals("false", ignoreCase = true))
    set("rachel.harmony.platformLibraries", listOf("posix", "ability", "time", "zlib", "tls", "napi", "graphics", "ui"))
}
