val repository = checkNotNull(buildscript.sourceFile).parentFile.parentFile.parentFile
val catalog = repository.resolve("libs.versions.toml").readText()
fun version(key: String) = checkNotNull(Regex("""(?m)^$key\s*=\s*"([^"]+)"\s*$""").find(catalog)) {
    "Cannot read the $key version from libs.versions.toml"
}.groupValues[1]

val libraries = catalog.substringAfter("[libraries]").substringBefore("[bundles]")
fun pinnedVersion(coordinate: String): String {
    val artifact = Regex.escape(coordinate)
    val entry = checkNotNull(Regex("""(?m)^\s*[^#\r\n=]+\s*=\s*\{[^\r\n]*\bmodule\s*=\s*"$artifact"[^\r\n]*\}""").find(libraries)) {
        "Declare the pinned upstream coordinate $coordinate in libs.versions.toml"
    }.value
    return Regex("""\bversion\.ref\s*=\s*"([^"]+)"""").find(entry)?.groupValues?.get(1)?.let(::version)
        ?: checkNotNull(Regex("""\bversion\s*=\s*"([^"]+)"""").find(entry)) { "Pin $coordinate to an upstream version" }.groupValues[1]
}

val androidx = mapOf(
    "androidx.annotation:annotation" to version("annotation"),
    "androidx.collection:collection" to version("collection"),
    "androidx.graphics:graphics-shapes" to version("graphics-shapes"),
    "androidx.window:window-core" to version("window-core"),
    "androidx.compose.runtime:runtime-annotation" to version("cmp"),
    "androidx.compose.runtime:runtime" to version("cmp"),
    "androidx.compose.runtime:runtime-saveable" to version("cmp"),
    "androidx.compose.runtime:runtime-retain" to pinnedVersion("androidx.compose.runtime:runtime-retain"),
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
    "androidx.navigation3:navigation3-runtime" to version("navigation3-runtime")
)
val composeMavenModules =
    listOf("material-ripple", "material").associateWith { "org.jetbrains.compose.material" to version("cmp") } +
        listOf("material3-ripple", "material3", "material3-window-size-class", "material3-adaptive-navigation-suite")
            .associateWith { "org.jetbrains.compose.material3" to version("cmp") } +
        listOf("adaptive", "adaptive-layout", "adaptive-navigation", "adaptive-navigation3")
            .associateWith { "org.jetbrains.compose.material3.adaptive" to version("material3-adaptive") } +
        ("navigation3-ui" to ("org.jetbrains.androidx.navigation3" to version("navigation3-ui")))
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

val kotlinxModules = mapOf(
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

val builtIn = androidx +
    ktorModules.associate { "io.ktor:${it.substringAfterLast('/')}" to version("ktor") } +
    kotlinxModules.map { (name, source) ->
        val key = if (source.first == "serialization") "json" else source.first
        "org.jetbrains.kotlinx:$name" to version(key)
    } +
    composeModules.map { (name, family) -> "org.jetbrains.compose.$family:$name" to version("cmp") } +
    composeMavenModules.map { (name, upstream) -> "${upstream.first}:$name" to upstream.second } +
    mapOf("org.jetbrains:annotations" to pinnedVersion("org.jetbrains:annotations"),
        "org.jetbrains.compose.components:components-resources" to version("cmp"),
        "org.jetbrains.skiko:skiko" to version("skiko"), "org.jetbrains.skiko:skiko-skottie" to version("skiko"))
val aliases = listOf("runtime", "runtime-saveable").associate { artifact ->
    "org.jetbrains.compose.runtime:$artifact" to (version("cmp") to "androidx.compose.runtime:$artifact")
}
val desktopSources = mapOf("windowsMain" to "mingw_x64", "linuxMain" to "linux_x64", "macosMain" to "macos_arm64")
val nativeSpec = groovy.json.JsonSlurper().parse(repository.resolve("native-compose/upstream/compose.json")) as Map<*, *>
val nativeBuiltIn = (nativeSpec["modules"] as Map<*, *>).map { (artifact, value) ->
    val module = value as Map<*, *>
    val group = module["upstreamGroup"] ?: "org.jetbrains.compose.${module["family"] ?: "ui"}"
    "$group:$artifact"
} + listOf("org.jetbrains.skiko:skiko", "org.jetbrains.skiko:skiko-skottie")
val genericPorts = sortedMapOf<String, Pair<String, String>>()
val nativePorts = sortedMapOf<String, List<String>>()
fun File.hasFiles(): Boolean = walkTopDown().any(File::isFile)

for (folder in repository.resolve("ylcs-adaptation").listFiles().orEmpty().filter { it.isDirectory && !it.name.startsWith('.') }) {
    val coordinate = "${folder.name.substringBeforeLast('.')}:${folder.name.substringAfterLast('.')}"
    val desktopLeaves = desktopSources.filterKeys { folder.resolve("src/$it").hasFiles() }.values.toList()
    val native = when {
        folder.resolve("src/nativeDesktopMain").hasFiles() -> desktopSources.values.toList()
        desktopLeaves.isNotEmpty() -> desktopLeaves
        folder.resolve("patch/native").hasFiles() -> desktopSources.values.toList()
        else -> emptyList()
    }
    val declaration = folder.resolve("build.gradle.kts").takeIf(File::isFile)?.readText().orEmpty()
    val harmony = Regex("""(?m)^\s*harmony\(\)\s*$""").containsMatchIn(declaration) ||
        folder.resolve("src/harmonyMain").hasFiles() || folder.resolve("patch/harmony").hasFiles()
    val sharedSource = folder.resolve("src/adaptationMain").hasFiles()
    val shared = sharedSource || (native.isEmpty() && !harmony && (folder.resolve("src/nativeMain").hasFiles() || folder.resolve("patch/common").hasFiles()))
    if ((harmony || shared) && coordinate !in builtIn && coordinate !in aliases && coordinate != "org.jetbrains.kotlin:kotlin-native-platform") {
        genericPorts[coordinate] = pinnedVersion(coordinate) to coordinate
    }
    if ((native.isNotEmpty() || shared) && coordinate !in nativeBuiltIn) {
        nativePorts[coordinate] = listOf(pinnedVersion(coordinate)) + if (shared) desktopSources.values.toList() else native
    }
}

gradle.extensions.extraProperties.apply {
    set("rachel.harmony.androidx", androidx)
    set("rachel.harmony.composeModules", composeModules)
    set("rachel.harmony.composeMavenModules", composeMavenModules)
    set("rachel.harmony.ktorModules", ktorModules)
    set("rachel.harmony.kotlinxModules", kotlinxModules)
    set("rachel.harmony.genericMavenPorts", genericPorts)
    set("rachel.harmony.mavenPorts", builtIn.mapValues { (coordinate, version) -> version to coordinate } + aliases + genericPorts)
    set("rachel.native.genericMavenPorts", nativePorts)
}
