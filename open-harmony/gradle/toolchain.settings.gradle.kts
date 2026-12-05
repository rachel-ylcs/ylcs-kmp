import java.util.Properties

val directory = checkNotNull(buildscript.sourceFile).parentFile.parentFile
apply(from = directory.resolve("gradle/workspace.settings.gradle.kts"))
apply(from = directory.resolve("../build-logic/gradle/adaptation-publications.settings.gradle.kts"))

val vendor = directory.parentFile.resolve("vendor/open-harmony")
val catalog = directory.parentFile.resolve("libs.versions.toml").readText()
fun version(key: String) = checkNotNull(Regex("""(?m)^$key\s*=\s*"([^"]+)"\s*$""").find(catalog)) {
    "Cannot read the $key version from libs.versions.toml"
}.groupValues[1]
val linux = System.getProperty("os.name").startsWith("Linux", ignoreCase = true)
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
val composeMavenModules =
    listOf("material-ripple", "material").associateWith { "org.jetbrains.compose.material" to version("cmp") } +
        listOf("material3-ripple", "material3", "material3-window-size-class", "material3-adaptive-navigation-suite")
            .associateWith { "org.jetbrains.compose.material3" to version("cmp") } +
        listOf("adaptive", "adaptive-layout", "adaptive-navigation", "adaptive-navigation3")
            .associateWith { "org.jetbrains.compose.material3.adaptive" to version("material3-adaptive") } +
        ("navigation3-ui" to ("org.jetbrains.androidx.navigation3" to version("navigation3")))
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
val composeModules = listOf("ui-util", "ui-geometry", "ui-unit", "ui-graphics", "ui-text", "ui-skiko", "ui-backhandler", "ui")
    .associateWith { "ui" } + mapOf(
        "foundation-layout" to "foundation",
        "animation-core" to "animation",
        "animation" to "animation",
        "animation-graphics" to "animation",
        "foundation" to "foundation"
    )
val mavenPorts = androidx.keys + listOf("atomicfu", "kotlinx-coroutines-core", "kotlinx-coroutines-test", "kotlinx-io-bytestring",
    "kotlinx-io-core", "kotlinx-serialization-core", "kotlinx-serialization-json", "kotlinx-serialization-json-io", "kotlinx-datetime")
    .map { "org.jetbrains.kotlinx:$it" } + ktorModules.map { "io.ktor:${it.substringAfterLast('/')}" } +
    composeModules.map { (name, group) -> "org.jetbrains.compose.$group:$name" } +
    composeMavenModules.map { (name, upstream) -> "${upstream.first}:$name" } +
    listOf("org.jetbrains.skiko:skiko", "org.jetbrains.compose.components:components-resources")

gradle.extensions.extraProperties.apply {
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
    set("rachel.harmony.composeModules", composeModules)
    set("rachel.harmony.mavenPorts", mavenPorts.associateWith { it } + mapOf(
        "org.jetbrains.compose.runtime:runtime" to "androidx.compose.runtime:runtime",
        "org.jetbrains.compose.runtime:runtime-saveable" to "androidx.compose.runtime:runtime-saveable",
    ))
    set("rachel.harmony.composeMavenModules", composeMavenModules)
    set("rachel.harmony.ktorModules", ktorModules)
    set("rachel.harmony.mirror", localProperties.getProperty("mirror")?.trimEnd('/'))
    if (!has("rachel.harmony.enabled")) {
        set("rachel.harmony.enabled", !localProperties.getProperty("rachel.harmony")?.trim().equals("false", ignoreCase = true))
    }
    set("rachel.harmony.platformLibraries", listOf("posix", "ability", "time", "zlib", "tls", "napi", "graphics", "ui", "resources", "window", "pasteboard", "inputmethod"))
}
