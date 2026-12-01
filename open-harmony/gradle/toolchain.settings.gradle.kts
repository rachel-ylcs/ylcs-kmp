import java.security.MessageDigest

val directory = if (settingsDir.resolve("upstream").isDirectory) settingsDir else settingsDir.parentFile
val catalog = directory.parentFile.resolve("libs.versions.toml").readText()
fun version(key: String) = checkNotNull(Regex("""(?m)^$key\s*=\s*"([^"]+)"\s*$""").find(catalog)) {
    "Cannot read the $key version from libs.versions.toml"
}.groupValues[1]
val kotlin = version("kotlin")
val patch = directory.resolve("upstream/patches/kotlin-ohos-arm64.patch")
val patchHash = MessageDigest.getInstance("SHA-256").digest(patch.readBytes()).take(6).joinToString("") { "%02x".format(it) }
val linux = System.getProperty("os.name").startsWith("Linux", ignoreCase = true)
val workspace = directory.resolve("vendor/ohos-$kotlin-$patchHash${if (linux) "-linux-x64" else ""}")

gradle.extensions.extraProperties.apply {
    set("rachel.harmony.kotlin", kotlin)
    set("rachel.harmony.workspace", workspace)
    set("rachel.harmony.directory", directory)
    set("rachel.harmony.konanData", directory.resolve(if (linux) "vendor/konan-data-linux-x64" else "vendor/konan-data"))
    set("rachel.harmony.coroutines", version("coroutines"))
    set("rachel.harmony.atomicfu", version("atomicfu"))
    set("rachel.harmony.io", version("kotlinxIo"))
    set("rachel.harmony.serialization", version("kotlinxSerialization"))
    set("rachel.harmony.datetime", version("kotlinxDatetime"))
    set("rachel.harmony.platformLibraries", listOf("posix", "ability", "time"))
}
