import java.util.Properties
import java.security.MessageDigest

val directory = checkNotNull(buildscript.sourceFile).parentFile.parentFile
apply(from = directory.resolve("gradle/workspace.settings.gradle.kts"))
apply(from = directory.resolve("../build-logic/gradle/adaptation-publications.settings.gradle.kts"))

val vendor = directory.parentFile.resolve("vendor/open-harmony")
val catalog = directory.parentFile.resolve("libs.versions.toml").readText()
fun version(key: String) = checkNotNull(Regex("""(?m)^$key\s*=\s*"([^"]+)"\s*$""").find(catalog)) {
    "Cannot read the $key version from libs.versions.toml"
}.groupValues[1]
val linux = System.getProperty("os.name").startsWith("Linux", ignoreCase = true)
val mac = System.getProperty("os.name").startsWith("Mac", ignoreCase = true)
val localProperties = Properties().apply {
    val file = directory.parentFile.resolve("local.properties")
    if (file.isFile) file.inputStream().use(::load)
}
val repository = directory.parentFile
val compilerArgs = Properties().apply {
    repository.resolve("gradle.properties").inputStream().use(::load)
}.getProperty("rachel.kotlin.compilerArgs").split(',')
val skikoAdaptation = repository.resolve("ylcs-adaptation/org.jetbrains.skiko.skiko")
val sourceInputs = listOf(directory.resolve("build.gradle.kts"), directory.resolve("gradle/ports/build_skia.py"),
    skikoAdaptation.resolve("src/linuxMain/cpp/LinuxVulkanWindow.cc")) +
    skikoAdaptation.resolve("src/harmonyMain/cpp").walkTopDown().filter(File::isFile).toList() +
    directory.resolve("upstream").walkTopDown().filter(File::isFile).toList() +
    directory.resolve("gradle").walkTopDown().filter { it.isFile && it.name.endsWith(".settings.gradle.kts") }.toList() +
    repository.resolve("ylcs-adaptation").walkTopDown().filter {
        it.isFile && it.extension == "patch" && it.parentFile.name in setOf("common", "harmony")
    }.toList()
val sourceDigest = MessageDigest.getInstance("SHA-256")
sourceDigest.update((gradle.extensions.extraProperties.get("rachel.adaptation.harmony.sha256") as String).encodeToByteArray())
for (input in sourceInputs.sortedBy { it.relativeTo(repository).invariantSeparatorsPath }) {
    sourceDigest.update(input.relativeTo(repository).invariantSeparatorsPath.encodeToByteArray())
    sourceDigest.update(0)
    sourceDigest.update(MessageDigest.getInstance("SHA-256").digest(input.readBytes()))
}
val sourceIdentity = sourceDigest.digest().joinToString("") { "%02x".format(it) }

gradle.extensions.extraProperties.apply {
    set("rachel.harmony.directory", directory)
    set("rachel.harmony.vendor", vendor)
    set("rachel.harmony.sourceIdentity", sourceIdentity)
    set("rachel.harmony.compilerArgs", compilerArgs)
    set("rachel.harmony.konanData", vendor.resolve(if (linux) "konan-data-linux-x64" else if (mac) "konan-data-macos-arm64" else "konan-data"))
    set("rachel.harmony.coroutines", version("coroutines"))
    set("rachel.harmony.atomicfu", version("atomicfu"))
    set("rachel.harmony.io", version("io"))
    set("rachel.harmony.serialization", version("json"))
    set("rachel.harmony.datetime", version("datetime"))
    set("rachel.harmony.ktor", version("ktor"))
    set("rachel.harmony.mbedtls", version("mbedtls"))
    set("rachel.harmony.skiko", version("skiko"))
    set("rachel.harmony.cmp", version("cmp"))
    set("rachel.harmony.mirror", localProperties.getProperty("mirror")?.trimEnd('/'))
    if (!has("rachel.harmony.enabled")) {
        val flag = providers.gradleProperty("rachel.harmony").orNull ?: localProperties.getProperty("rachel.harmony")
        set("rachel.harmony.enabled", !flag?.trim().equals("false", ignoreCase = true))
    }
    set("rachel.harmony.platformLibraries", listOf("posix", "ability", "time", "zlib", "tls", "napi", "graphics", "ui", "resources", "window", "pasteboard", "inputmethod"))
}
