import groovy.json.JsonSlurper
import java.math.BigInteger
import java.security.MessageDigest

val repository = checkNotNull(buildscript.sourceFile).parentFile.parentFile.parentFile
apply(from = repository.resolve("build-logic/gradle/harmony-release-inputs.settings.gradle.kts"))
val catalog = repository.resolve("libs.versions.toml")
val versions = Regex("""(?m)^([a-zA-Z0-9_.-]+)\s*=\s*"([^"]+)"\s*$""")
    .findAll(catalog.readText().substringAfter("[versions]").substringBefore("[libraries]"))
    .associate { it.groupValues[1] to it.groupValues[2] }
val compose = JsonSlurper().parse(repository.resolve("native-compose/upstream/compose.json")) as Map<*, *>
val modules = compose["modules"] as Map<*, *>
val commonKeys = listOf("kotlin", "cmp", "skiko", "sdl", "icu", "navigation3-runtime") + modules.values.map { module ->
    ((module as Map<*, *>)["versionRef"] as? String) ?: "cmp"
}
val harmonyKeys = listOf("annotation", "collection", "graphics-shapes", "window-core", "lifecycle", "savedstate", "navigation-event",
    "atomicfu", "coroutines", "io", "json", "datetime", "ktor", "mbedtls")
val space = BigInteger.valueOf(26)

for ((platform, keys) in mapOf("native" to commonKeys, "harmony" to commonKeys + harmonyKeys)) {
    @Suppress("UNCHECKED_CAST")
    val generic = if (platform == "harmony") {
        (gradle.extensions.extraProperties.get("rachel.harmony.genericMavenPorts") as Map<String, Pair<String, String>>).mapValues { it.value.first }
    }
    else {
        (gradle.extensions.extraProperties.get("rachel.native.genericMavenPorts") as Map<String, List<String>>).mapValues { it.value.first() }
    }
    val input = (keys.distinct().associateWith(versions::getValue) + generic.mapKeys { "module.${it.key}" }).toSortedMap()
    val canonical = input.entries.joinToString("\n", postfix = "\n") { "${it.key}=${it.value}" }
    val digest = MessageDigest.getInstance("SHA-256").digest(canonical.toByteArray(Charsets.UTF_8))
    var residue = BigInteger(1, digest).mod(space.pow(6))
    val suffix = CharArray(6)
    for (index in suffix.indices.reversed()) {
        val (quotient, remainder) = residue.divideAndRemainder(space)
        suffix[index] = 'a' + remainder.toInt()
        residue = quotient
    }
    gradle.extensions.extraProperties.apply {
        set("rachel.adaptation.$platform.version", "${versions.getValue("rachel")}-${suffix.concatToString()}")
        set("rachel.adaptation.$platform.sha256", digest.joinToString("") { "%02x".format(it) })
        set("rachel.adaptation.$platform.versions", input)
    }
}
