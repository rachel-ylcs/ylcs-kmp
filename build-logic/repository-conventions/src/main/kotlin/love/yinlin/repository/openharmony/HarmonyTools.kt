package love.yinlin.repository.openharmony

import love.yinlin.repository.upstream.sourceHash
import org.gradle.process.ExecOperations
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.time.Duration
import java.util.Properties

internal val harmonyWindows get() = System.getProperty("os.name").startsWith("Windows", ignoreCase = true)
internal val harmonyExe get() = if (harmonyWindows) ".exe" else ""
internal val harmonyMac get() = System.getProperty("os.name").startsWith("Mac", ignoreCase = true)
internal val harmonyHost get() = if (harmonyWindows) "windows" else if (harmonyMac) "macos" else "linux"
internal val harmonyCacheSuffix get() = if (harmonyWindows) "" else if (harmonyMac) "-macos-arm64" else "-linux-x64"
internal fun harmonyJava(name: String = "java") = File(System.getProperty("java.home"), "bin/$name$harmonyExe").absolutePath

internal fun File.harmonyProperties() = Properties().apply { inputStream().use(::load) }

internal fun harmonyWrapper(directory: File): List<String> =
    if (harmonyWindows) listOf(directory.resolve("gradlew.bat").absolutePath)
    else listOf("bash", directory.resolve("gradlew").absolutePath)

internal fun ExecOperations.harmonyCommand(
    arguments: List<String>,
    directory: File,
    environment: Map<String, String> = emptyMap(),
    capture: Boolean = false,
): String {
    val output = if (capture) ByteArrayOutputStream() else null
    exec {
        workingDir(directory)
        commandLine(arguments)
        environment(environment)
        if (output != null) standardOutput = output
    }
    return output?.toString(Charsets.UTF_8)?.trim().orEmpty()
}

internal class HarmonyDownloads : AutoCloseable {
    private val client = HttpClient.newBuilder()
        .followRedirects(HttpClient.Redirect.NORMAL)
        .connectTimeout(Duration.ofSeconds(30))
        .build()

    private fun request(url: String) = HttpRequest.newBuilder(URI(url)).timeout(Duration.ofMinutes(20)).build()

    fun checksum(url: String): String {
        val response = client.send(request(url), HttpResponse.BodyHandlers.ofString())
        check(response.statusCode() == 200) { "Cannot read checksum from $url (HTTP ${response.statusCode()})" }
        return response.body().trim()
    }

    fun archive(url: String, sha256: String, destination: File): File =
        archive(listOf(url), sha256, destination)

    fun archive(urls: List<String>, sha256: String, destination: File): File {
        check(urls.isNotEmpty()) { "No download URLs for ${destination.name}" }
        check(sha256.matches(Regex("[a-fA-F0-9]{64}"))) { "Invalid SHA-256 for ${destination.name}" }
        if (destination.isFile && destination.sourceHash().equals(sha256, ignoreCase = true)) return destination
        destination.parentFile.mkdirs()
        val staging = Files.createTempFile(destination.parentFile.toPath(), "download-", ".part")
        try {
            Files.newOutputStream(staging).use { archive ->
                for (url in urls) {
                    val source = URI(url)
                    val description = "${source.host}/${source.path.substringAfterLast('/')}"
                    val response = client.send(request(url), HttpResponse.BodyHandlers.ofInputStream())
                    response.body().use { part ->
                        check(response.statusCode() == 200) { "Cannot download $description (HTTP ${response.statusCode()})" }
                        part.copyTo(archive)
                    }
                }
            }
            check(staging.toFile().sourceHash().equals(sha256, ignoreCase = true)) { "SHA-256 mismatch for ${destination.name}" }
            Files.move(staging, destination.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        }
        finally {
            Files.deleteIfExists(staging)
        }
        return destination
    }

    override fun close() = client.close()
}
