import java.security.MessageDigest

val directory = checkNotNull(buildscript.sourceFile).parentFile.parentFile
val catalog = directory.parentFile.resolve("libs.versions.toml").readText()
val kotlin = checkNotNull(Regex("""(?m)^kotlin\s*=\s*"([^"]+)"\s*$""").find(catalog)) {
    "Cannot read the kotlin version from libs.versions.toml"
}.groupValues[1]
val patch = directory.resolve("upstream/patches/kotlin-ohos-arm64.patch")
val patchHash = MessageDigest.getInstance("SHA-256").digest(patch.readBytes()).joinToString("") { "%02x".format(it) }
val linux = System.getProperty("os.name").startsWith("Linux", ignoreCase = true)
val mac = System.getProperty("os.name").startsWith("Mac", ignoreCase = true)
val host = if (linux) "linux-x64" else if (mac) "macos-arm64" else "windows-x64"
val identity = "$kotlin\n$host\n$patchHash" + if (mac) "\nmacos-ohos-host-v1" else ""
val hash = MessageDigest.getInstance("SHA-256").digest(identity.toByteArray(Charsets.UTF_8)).take(12).joinToString("") { "%02x".format(it) }
val vendor = directory.parentFile.resolve("vendor/open-harmony")

gradle.extensions.extraProperties.apply {
    set("rachel.harmony.kotlin", kotlin)
    set("rachel.harmony.workspace", vendor.resolve("g/$hash"))
}
