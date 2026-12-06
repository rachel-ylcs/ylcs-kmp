package love.yinlin.repository.upstream

import groovy.json.JsonSlurper
import java.io.File
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.DigestInputStream
import java.security.MessageDigest
import java.time.Duration

/** The reference records are local download receipts, never a second source of versions. */
internal class UpstreamSourceInputs(
    private val vendor: File,
    private val legacyVendor: File,
    private val offline: Boolean,
    private val staging: () -> File
) {
    private val client by lazy {
        HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(30)).followRedirects(HttpClient.Redirect.NORMAL).build()
    }

    private val releaseDigests = mutableMapOf<String, Map<String, String>>()

    class Archive(val metadata: SourceObject, resolve: () -> File) {
        val file by lazy(resolve)
    }

    class GitTree(val metadata: SourceObject, resolve: () -> GitSnapshot) {
        val snapshot by lazy(resolve)
    }

    data class GitSnapshot(val directory: File, val files: Set<String>)

    fun skiko(version: String): Archive =
        archive("skiko", version, "https://codeload.github.com/JetBrains/skiko/zip/refs/tags/v$version", 128L * 1024 * 1024)

    fun composeMaven(group: String, module: String, version: String): Archive {
        val path = group.replace('.', '/')
        val artifact = "$module-macosarm64"
        val url = "https://repo.maven.apache.org/maven2/$path/$artifact/$version/$artifact-$version-sources.jar"
        return archive("maven-$module", version, url, 32L * 1024 * 1024)
    }

    private fun current(kind: String, name: String): File =
        checkedSourcePath(vendor, vendor.resolve("metadata/$kind/${sourceRelativePath(name)}.json"))

    private fun legacy(name: String, version: String, key: String, kind: String): File =
        checkedSourcePath(legacyVendor, legacyVendor.resolve("$kind/${sourceRelativePath(name)}/${sourceRelativePath(version)}/$key.json"))

    private fun archiveFile(name: String, metadata: SourceObject): File {
        val url = metadata["url"] as String
        val hash = metadata["sha256"] as String
        check(Regex("[a-f0-9]{64}").matches(hash) && (metadata["publishedSha256"] == null || metadata["publishedSha256"] == hash))
        val key = bytesHash(url.toByteArray())
        return checkedSourcePath(vendor, vendor.resolve("archives/${sourceRelativePath(name)}/$key-$hash.zip"))
    }

    fun archive(name: String, version: String, url: String, maximum: Long, existing: File? = null): Archive {
        val uri = URI(url)
        check(uri.scheme == "https" && uri.host in setOf("codeload.github.com", "github.com", "repo.maven.apache.org")) { "Unexpected upstream archive URL: $url" }
        val key = bytesHash(url.toByteArray())
        val receipt = current("archives", name)
        val active = receipt.takeIf(File::isFile)?.sourceJson()
        val legacyArchive = legacy(name, version, key, "archives")
        fun matching(metadata: SourceObject?) = metadata?.takeIf { it["url"] == url && it["version"] == version }
        val previous = matching(active) ?: listOf(legacy(name, version, key, "metadata"), legacyArchive)
            .firstOrNull(File::isFile)?.sourceJson()?.let { checkNotNull(matching(it)) { "Invalid archive receipt for $url" } }
        val fetched = if (previous == null) download(uri, version, maximum, key, null) else null
        val metadata = previous ?: checkNotNull(fetched).metadata
        return Archive(metadata) {
            val hash = metadata["sha256"] as String
            val cached = archiveFile(name, metadata)
            if (!cached.isFile) {
                val old = checkedSourcePath(legacyVendor, legacyArchive.resolveSibling("$hash.zip"))
                val source = existing?.takeIf(File::isFile) ?: old.takeIf(File::isFile)
                    ?: (fetched ?: download(uri, version, maximum, key, hash)).file
                check(source.length() in 1 .. maximum && source.sourceHash() == hash) { "Cached archive SHA-256 mismatch: $source" }
                cached.parentFile.mkdirs()
                val temporary = checkedSourcePath(vendor, staging().resolve("$key.active"))
                Files.copy(source.toPath(), temporary.toPath(), StandardCopyOption.REPLACE_EXISTING)
                Files.move(temporary.toPath(), cached.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
            else check(cached.length() in 1 .. maximum && cached.sourceHash() == hash) { "Cached archive SHA-256 mismatch: $cached" }
            writeSource(vendor, receipt, sourceBytes(metadata))
            if (active != null && active != metadata) {
                val superseded = archiveFile(name, active)
                if (superseded != cached && superseded.isFile) {
                    check(superseded.sourceHash() == active["sha256"]) { "Locally modified upstream archive preserved: $superseded" }
                    Files.delete(superseded.toPath())
                }
            }
            cached
        }
    }

    private fun download(uri: URI, version: String, maximum: Long, key: String, expected: String?): Archive {
        check(!offline) { "Offline upstream archive is missing: $uri" }
        val temporary = staging().resolve("$key.zip")
        val releaseHash = releaseDigest(uri)
        val request = HttpRequest.newBuilder(uri).timeout(Duration.ofMinutes(5)).GET().build()
        var response = client.send(request, HttpResponse.BodyHandlers.ofInputStream())
        for (attempt in 0 until 3) {
            if (response.statusCode() !in setOf(429, 502, 503, 504)) break
            val seconds = response.headers().firstValue("Retry-After").orElse("").toLongOrNull()
                ?.coerceIn(1, 60) ?: (2L shl attempt)
            response.body().close()
            Thread.sleep(seconds * 1000)
            response = client.send(request, HttpResponse.BodyHandlers.ofInputStream())
        }
        val advertised = releaseHash ?: response.headers().firstValue("X-Checksum-Sha256").orElse(null)
        val digest = MessageDigest.getInstance("SHA-256")
        response.body().use { body ->
            check(response.statusCode() == 200 && response.uri().scheme == "https") { "Source download returned HTTP ${response.statusCode()}: $uri" }
            DigestInputStream(body, digest).use { input ->
                temporary.outputStream().use { output ->
                    check(input.transferToLimited(output, maximum) > 0) { "Empty source archive: $uri" }
                }
            }
        }
        val hash = digest.digest().joinToString("") { "%02x".format(it) }
        check(temporary.sourceHash() == hash && (expected == null || expected == hash)) { "Downloaded archive SHA-256 mismatch: $uri" }
        check(advertised == null || advertised.equals(hash, ignoreCase = true)) { "Upstream archive SHA-256 mismatch: $uri" }
        val metadata = buildMap {
            put("version", version)
            put("url", uri.toString())
            put("sha256", hash)
            if (advertised != null) put("publishedSha256", advertised.lowercase())
        }
        return Archive(metadata) { temporary }
    }

    private fun releaseDigest(uri: URI): String? {
        if (uri.host != "github.com") return null
        val path = Regex("^/([A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+)/releases/download/([A-Za-z0-9_.-]+)/[^/]+$").matchEntire(uri.path)
            ?: return null
        val endpoint = "https://api.github.com/repos/${path.groupValues[1]}/releases/tags/${path.groupValues[2]}"
        return releaseDigests.getOrPut(endpoint) {
            // Some releases do not advertise a digest, and anonymous API requests can be rate limited.
            // In that case use HTTPS and the calculated checksum for subsequent local verification.
            val request = HttpRequest.newBuilder(URI(endpoint)).header("Accept", "application/vnd.github+json")
                .timeout(Duration.ofSeconds(20)).GET().build()
            val response = try { client.send(request, HttpResponse.BodyHandlers.ofInputStream()) }
            catch (_: java.io.IOException) { return@getOrPut emptyMap() }
            response.body().use { body ->
                if (response.statusCode() != 200) return@use emptyMap()
                val bytes = body.readNBytes(4 * 1024 * 1024 + 1)
                check(bytes.size <= 4 * 1024 * 1024) { "Oversized GitHub release metadata: $endpoint" }
                val assets = JsonSlurper().parseText(bytes.toString(Charsets.UTF_8)).sourceObject()["assets"] as List<*>
                assets.mapNotNull { asset ->
                    val entry = asset.sourceObject()
                    val url = entry["browser_download_url"] as? String ?: return@mapNotNull null
                    val digest = (entry["digest"] as? String)?.removePrefix("sha256:") ?: return@mapNotNull null
                    if (Regex("[a-fA-F0-9]{64}").matches(digest)) url to digest else null
                }.toMap()
            }
        }[uri.toString()]
    }

    fun gitTree(name: String, repository: String, version: String, paths: List<String>): GitTree {
        val ref = "refs/tags/v$version"
        val url = "https://github.com/$repository.git"
        val selected = (paths.map(::sourceRelativePath) + "LICENSE.txt").distinct().sorted()
        val selector = bytesHash(sourceBytes(listOf(url, ref, selected)))
        val receipt = current("git", name)
        val active = receipt.takeIf(File::isFile)?.sourceJson()
        val old = legacy(name, version, selector, "metadata").takeIf(File::isFile)?.sourceJson()
        val expected = (active?.takeIf { it["version"] == version && it["paths"] == selected } ?: old)?.minus("files")
        val tree = fetchGitTree(repository, version, ref, paths, selected, expected)
        writeSource(vendor, receipt, sourceBytes(tree.metadata))
        return tree
    }

    private fun fetchGitTree(repository: String, version: String, ref: String, paths: List<String>, selected: List<String>, expected: SourceObject?): GitTree {
        val checkout = UpstreamSources.checkout(vendor, repository, ref.removePrefix("refs/tags/"), offline, paths)
        val commit = sourceGit(checkout, "rev-parse", "$ref^{commit}").trim()
        check(Regex("[a-f0-9]{40}").matches(commit)) { "Invalid Git commit for $repository@$ref" }
        val files = sourceGit(checkout, "ls-files", "-z", "--", *selected.toTypedArray()).split('\u0000').filter { it.isNotEmpty() }
        check("LICENSE.txt" in files && paths.all { path -> files.any { it.startsWith("$path/") } }) { "Missing selected Git sources in $repository@$ref" }
        val hashes = files.associate { relative ->
            val original = checkedSourcePath(checkout, checkout.resolve(sourceRelativePath(relative)))
            check(original.isFile) { "Missing Git source: $original" }
            relative to original.sourceHash()
        }.toSortedMap()
        val hash = bytesHash(sourceBytes(hashes))
        val metadata = mapOf("repository" to repository, "ref" to ref, "commit" to commit, "version" to version, "paths" to selected, "sha256" to hash)
        check(expected == null || metadata == expected) { "Git source changed for $repository@$ref" }
        return GitTree(metadata) { GitSnapshot(checkout, hashes.keys) }
    }
}

private fun java.io.InputStream.transferToLimited(output: java.io.OutputStream, limit: Long): Long {
    var count = 0L
    val buffer = ByteArray(64 * 1024)
    while (true) {
        val read = read(buffer)
        if (read < 0) return count
        count += read
        check(count <= limit) { "Source archive exceeds its size limit" }
        output.write(buffer, 0, read)
    }
}
