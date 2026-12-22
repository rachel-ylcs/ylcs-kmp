package love.yinlin.repository.upstream

import love.yinlin.repository.nativecompose.NativeSourceCatalog
import love.yinlin.repository.nativecompose.NativeUpstreamSync
import java.io.File
import java.nio.file.Files
import java.nio.file.LinkOption

object UpstreamSources {
    fun directory(repository: File): File = repository.canonicalFile.resolve("vendor/upstream")

    internal fun <T> withInputs(repository: File, offline: Boolean, action: (UpstreamSourceInputs) -> T): T {
        val cache = directory(repository)
        return SourceWorkspace(cache).locked(cache) {
            val staging = lazy { Files.createTempDirectory(cache.toPath(), ".inputs-").toFile() }
            try {
                action(UpstreamSourceInputs(cache, repository.resolve("vendor/native-compose"), offline) { staging.value })
            }
            finally {
                if (staging.isInitialized()) removeStaging(cache, staging.value)
            }
        }
    }

    internal fun removeStaging(cache: File, staging: File) {
        checkedSourcePath(cache, staging)
        check(staging.canonicalFile.parentFile == cache.canonicalFile && staging.name.startsWith("."))
        Files.walk(staging.toPath()).use { paths ->
            paths.sorted(Comparator.reverseOrder()).forEach {
                if (File.separatorChar == '\\' && Files.isRegularFile(it, LinkOption.NOFOLLOW_LINKS)) {
                    Files.getFileAttributeView(it, java.nio.file.attribute.DosFileAttributeView::class.java, LinkOption.NOFOLLOW_LINKS)
                        .setReadOnly(false)
                }
                Files.delete(it)
            }
        }
    }

    internal fun checkout(cache: File, repository: String, tag: String, offline: Boolean, paths: List<String>): File {
        check(Regex("[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+").matches(repository)) { "Invalid source repository: $repository" }
        check(Regex("[A-Za-z0-9_.-]+").matches(tag)) { "Invalid source tag: $tag" }
        val checkout = checkedSourcePath(cache, cache.resolve("git/${sourceRelativePath(repository)}"))
        val lock = checkedSourcePath(cache, cache.resolve("locks/$repository"))
        return SourceWorkspace(cache).locked(lock) {
            val origin = "https://github.com/$repository.git"
            if (!checkout.resolve(".git").exists()) {
                check(!checkout.exists()) { "Unrecognized upstream checkout preserved: $checkout" }
                check(!offline) { "Offline Git sources are missing: $repository@$tag" }
                println("Cloning upstream sources $repository@$tag")
                checkout.parentFile.mkdirs()
                val options = if (paths.isEmpty()) emptyList() else listOf("--sparse")
                sourceCommand(checkout.parentFile, listOf("git", "clone", "--config", "core.longpaths=true",
                    "--config", "core.autocrlf=false", "--config", "core.eol=lf", "--depth=1", "--single-branch",
                    "--filter=blob:none") + options + listOf("--branch", tag, "--", origin, checkout.absolutePath))
            }
            check(sourceGit(checkout, "remote", "get-url", "origin").trim() == origin &&
                sourceGit(checkout, "status", "--porcelain", "--untracked-files=no").isBlank()) {
                "Expected a clean upstream checkout: $checkout"
            }
            val ref = "refs/tags/$tag"
            val hasTag = sourceGit(checkout, "tag", "--list", tag).trim() == tag
            if (!hasTag) {
                check(!offline) { "Offline Git tag is missing: $repository@$tag" }
                println("Fetching upstream sources $repository@$tag")
                sourceGit(checkout, "fetch", "--depth=1", "--filter=blob:none", "--no-tags", "origin", "$ref:$ref")
            }
            if (sourceGit(checkout, "config", "--type=bool", "--get", "core.sparseCheckout", allowedExitCodes = setOf(0, 1)).trim() == "true") {
                if (paths.isEmpty()) {
                    check(!offline) { "The complete offline checkout is missing: $repository@$tag" }
                    sourceGit(checkout, "sparse-checkout", "disable")
                }
                else sourceGit(checkout, "sparse-checkout", "add", "--", *paths.toTypedArray())
            }
            val commit = sourceGit(checkout, "rev-parse", "$ref^{commit}").trim()
            if (sourceGit(checkout, "rev-parse", "HEAD").trim() != commit) {
                println("Checking out upstream sources $repository@$tag")
                sourceGit(checkout, "checkout", "--detach", commit)
            }
            checkout
        }
    }

    fun checkout(repository: File, slug: String, tag: String, offline: Boolean): File =
        checkout(directory(repository), slug, tag, offline, emptyList())

    fun checkoutSelected(repository: File, slug: String, tag: String, offline: Boolean, paths: List<String>): File =
        checkout(directory(repository), slug, tag, offline, paths)

    fun git(directory: File, vararg args: String): String = sourceGit(directory, *args).trim()

    fun nativeComposeDirectory(repository: File): File = NativeUpstreamSync(repository.resolve("native-compose")).generationDirectory()

    fun report(repository: File, nativeCompose: File?, openHarmony: File?): String {
        val versions = NativeSourceCatalog(repository).versions
        val keys = listOf("kotlin", "cmp", "material3-adaptive", "navigation3-ui", "navigation3-runtime", "skiko", "sdl", "icu")
        val nativeStatus = if (nativeCompose == null) "disabled" else "enabled"
        val harmonyStatus = if (openHarmony == null) "disabled" else "enabled"
        return buildString {
            appendLine("Upstream synchronization")
            appendLine("  Native-Compose: $nativeStatus")
            appendLine("  Open-Harmony: $harmonyStatus")
            appendLine("  Version bindings: ${keys.joinToString(" / ") { key -> "$key=${versions.getValue(key)}" }}")
            appendLine("  Intermediate directories:")
            appendLine("    Native-Compose: ${workspacePath(nativeCompose, "ready.json")}")
            append("    Open-Harmony: ${workspacePath(openHarmony, ".toolchain-ready")}")
        }
    }

    private fun workspacePath(directory: File?, marker: String): String = when {
        directory == null -> "disabled"
        directory.resolve(marker).isFile -> directory.absolutePath
        else -> "${directory.absolutePath} (pending)"
    }
}
