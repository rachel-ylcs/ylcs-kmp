package love.yinlin.repository.publication

import groovy.json.JsonOutput
import groovy.json.JsonSlurper
import org.tukaani.xz.LZMA2Options
import org.tukaani.xz.XZInputStream
import org.tukaani.xz.XZOutputStream
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.util.Properties
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

private typealias JsonObject = Map<String, Any?>
private const val ProjectStructurePath = "metadata/kotlin-project-structure-metadata.json"
private const val UpstreamSourcesPath = "META-INF/licenses/upstream-sources.json"
private const val IcuProvenancePath = "META-INF/provenance/icu.json"
private val SourceTextExtensions = setOf("c", "cc", "cpp", "cxx", "def", "gitattributes", "h", "hpp", "java", "js", "json", "kt", "kts", "m", "md", "mm", "properties", "s", "swift", "txt", "xml")

object KarRepository {
    @JvmStatic
    fun main(arguments: Array<String>) {
        if (arguments.firstOrNull() == "--framework-repositories") {
            require(arguments.size == 4) { "Expected base, OpenHarmony and complete framework repositories" }
            overlayFrameworkRepositories(File(arguments[1]).canonicalFile, File(arguments[2]).canonicalFile, File(arguments[3]).canonicalFile)
            return
        }
        if (arguments.firstOrNull() == "--framework") {
            require(arguments.size == 4) { "Expected a framework KAR, its OpenHarmony slice and an output directory" }
            overlayFramework(File(arguments[1]).canonicalFile, File(arguments[2]).canonicalFile, File(arguments[3]).canonicalFile)
            return
        }
        require(arguments.size >= 3) { "Expected output directory, required KAR presets and one or more host repositories" }
        val output = File(arguments[0]).canonicalFile
        val targets = arguments[1].split(',').associate { target ->
            val pair = target.split(':')
            require(pair.size == 2 && pair.all { it.matches(Regex("[a-zA-Z0-9_]+")) }) { "Expected preset:target, got $target" }
            pair.first() to pair.last()
        }
        val repositories = arguments.drop(2).map { File(it).canonicalFile }
        require(repositories.distinct().size == repositories.size && repositories.all(File::isDirectory)) {
            "Expected distinct host repositories: $repositories"
        }
        require(!output.exists() && repositories.none { output.toPath().startsWith(it.toPath()) || it.toPath().startsWith(output.toPath()) }) {
            "Use a new output directory outside the input repositories: $output"
        }
        val identities = repositories.map { repository ->
            val identity = repository.resolve("adaptation-release.properties")
            check(identity.isFile) { "Missing release identity in $repository" }
            Properties().apply { identity.inputStream().use(::load) }
        }
        val canonicalIdentities = identities.map { identity -> identity.entries.filter { it.key != "hostTarget" }.associate { it.key to it.value } }
        check(canonicalIdentities.distinct().size == 1 && identities.first().getProperty("sha256").orEmpty().matches(Regex("[0-9a-f]{64}"))) {
            "Host repository release identities disagree or lack a full SHA-256"
        }
        val identity = identities.first()
        val hostTargets = repositories.zip(identities.map { it.getProperty("hostTarget") }).toMap()
        val documentationHost = hostTargets.entries.singleOrNull { it.value == "macos_arm64" }?.key
        val declaredHosts = hostTargets.values.filterNotNull()
        if (declaredHosts.isNotEmpty()) {
            check(declaredHosts.size == repositories.size && declaredHosts.size == targets.size && declaredHosts.toSet() == targets.values.toSet()) {
                "Expected one fragment repository for each required host ${targets.values}, found $declaredHosts"
            }
        }
        val version = identity.getProperty("version")
        require(version.matches(Regex("[A-Za-z0-9.]+-[a-z]{6}"))) { "Invalid port version $version" }
        val coordinates = identity.getProperty("modules").split(',')
        val routing = PortDependencies(identity.getProperty("platform"), version, coordinates)
        val expectedArchives = coordinates.associateBy { coordinate ->
            val (group, artifact) = coordinate.split(':')
            require(group.matches(Regex("[A-Za-z0-9.-]+")) && artifact.matches(Regex("[A-Za-z0-9_.-]+"))) { "Invalid port coordinate $coordinate" }
            "${group.replace('.', '/')}/$artifact/$version/$artifact-$version.kar.xz"
        }
        output.parentFile.mkdirs()
        val temporary = Files.createTempDirectory(output.parentFile.toPath(), ".kar-release-").toFile()
        try {
            val staging = temporary.resolve("repository").apply { mkdir() }
            val scratch = temporary.resolve("scratch").apply { mkdir() }
            val allFiles = repositories.flatMap { repository ->
                repository.walkTopDown().filter { it.isFile && !it.isGeneratedMavenSidecar() }
                    .map { it.relativeTo(repository).invariantSeparatorsPath to it }.toList()
            }.groupBy({ it.first }, { it.second })
            val archives = allFiles.filterKeys { it.endsWith(".kar.xz") }
            check(archives.keys == expectedArchives.keys) {
                "Unexpected Kotlin archive set. Missing ${expectedArchives.keys - archives.keys}; unexpected ${archives.keys - expectedArchives.keys}"
            }

            for ((name, fragments) in archives.toSortedMap()) {
                val declared = identity.getProperty("targets.${expectedArchives.getValue(name)}")?.split(',')?.toSet()
                val moduleTargets = if (declared == null) targets else targets.filterValues(declared::contains)
                check(declared == null || declared == moduleTargets.values.toSet()) { "Invalid targets $declared for $name" }
                val targetArchive = staging.resolve(name)
                targetArchive.parentFile.mkdirs()
                val prefix = name.removeSuffix(".kar.xz")
                val modulePath = "$prefix.module"
                val modules = allFiles[modulePath] ?: error("Missing Gradle metadata for $name")
                val sourcePath = "$prefix-sources.jar"
                val sources = allFiles[sourcePath].orEmpty()
                check(sources.size == fragments.size) { "A host repository is missing $sourcePath" }
                val targetSources = staging.resolve(sourcePath)
                if (sources.size == 1) sources.single().copyTo(targetSources)
                else mergeSources(sources, targetSources)
                val ownedPresets = fragments.map { fragment ->
                    val repository = repositories.single { fragment.toPath().startsWith(it.toPath()) }
                    moduleTargets.entries.singleOrNull { it.value == hostTargets[repository] }?.key
                }
                val manifests = mergeArchive(fragments, ownedPresets, targetArchive, scratch, routing)
                check(manifests == moduleTargets) {
                    "Incomplete Kotlin archive $name. Expected $moduleTargets, found $manifests"
                }
                mergeMetadata(modules, manifests, moduleTargets, targetArchive, staging.resolve(modulePath), routing, targetSources)
                check(allFiles.containsKey("$prefix.pom")) { "Missing POM for $name" }
            }
            val merged = archives.keys.flatMap { name ->
                val prefix = name.removeSuffix(".kar.xz")
                listOf(name, "$prefix.module", "$prefix-sources.jar")
            }.toSet()
            for ((name, fragments) in allFiles) {
                if (name !in merged) {
                    val original = fragments.first()
                    val target = staging.resolve(name)
                    if (name == "adaptation-release.properties") {
                        target.writeText(canonicalIdentities.first().entries.sortedBy { it.key.toString() }.joinToString("\n", postfix = "\n") { "${it.key}=${it.value}" })
                    }
                    else if (name.endsWith(".pom")) {
                        val pom = original.readText().replace("\r\n", "\n")
                        check(fragments.all { it.readText().replace("\r\n", "\n") == pom }) { "Host repositories disagree on $name" }
                        routing.copyPom(original, target)
                    }
                    else if (name.endsWith("-javadoc.jar") && documentationHost != null) {
                        val coordinate = expectedArchives.getValue(name.removeSuffix("-javadoc.jar") + ".kar.xz")
                        val targets = identity.getProperty("targets.$coordinate")?.split(',')
                        val owner = if (targets == null || "macos_arm64" in targets) documentationHost
                        else hostTargets.entries.single { it.value == targets.sorted().first() }.key
                        val documentation = fragments.singleOrNull { it.toPath().startsWith(owner.toPath()) }
                            ?: error("No Dokka artifact from the documentation host for $name")
                        documentation.copyTo(target)
                    }
                    else {
                        check(fragments.all { Files.mismatch(original.toPath(), it.toPath()) == -1L }) { "Host repositories disagree on $name" }
                        original.copyTo(target)
                    }
                }
            }
            staging.resolve("verified-kar.properties").writeText("targets=${targets.values.sorted().joinToString(",")}\n")
            Files.move(staging.toPath(), output.toPath(), StandardCopyOption.ATOMIC_MOVE)
            println("Merged ${archives.size} Kotlin archives covering ${targets.keys.joinToString()} in $output")
        } finally {
            temporary.deleteRecursively()
        }
    }

    private fun overlayFrameworkRepositories(base: File, harmony: File, output: File) {
        require(base.isDirectory && harmony.isDirectory && !output.exists()) { "Expected separate framework repositories and a new destination" }
        val fragments = harmony.walkTopDown().filter { it.isFile && it.name.endsWith(".kar.xz") }.toList()
        val baseArchives = base.walkTopDown().filter { it.isFile && it.name.endsWith(".kar.xz") }.map { it.relativeTo(base).path }.toSet()
        val harmonyArchives = fragments.map { it.relativeTo(harmony).path }.toSet()
        check(baseArchives.isNotEmpty() && baseArchives == harmonyArchives) {
            "Framework archive sets disagree. Missing OpenHarmony ${baseArchives - harmonyArchives}; missing base ${harmonyArchives - baseArchives}"
        }
        output.parentFile.mkdirs()
        val staging = Files.createTempDirectory(output.parentFile.toPath(), ".framework-repository-").toFile()
        try {
            for (fragment in fragments.sortedBy(File::getPath)) {
                val relative = fragment.relativeTo(harmony)
                overlayFramework(base.resolve(relative), fragment, staging.resolve(relative).parentFile)
            }
            Files.move(staging.toPath(), output.toPath(), StandardCopyOption.ATOMIC_MOVE)
            println("Merged OpenHarmony variants for ${fragments.size} framework publications in $output")
        } finally {
            staging.deleteRecursively()
        }
    }

    private fun overlayFramework(base: File, harmony: File, output: File) {
        require(base.isFile && harmony.isFile && base.name == harmony.name && base.name.endsWith(".kar.xz")) { "Expected the same framework coordinate in $base and $harmony" }
        require(!output.exists()) { "Use a new framework output directory: $output" }
        output.parentFile.mkdirs()
        val temporary = Files.createTempDirectory(output.parentFile.toPath(), ".framework-kar-").toFile()
        try {
            val staging = temporary.resolve("publication").apply { mkdir() }
            val prefix = base.name.removeSuffix(".kar.xz")
            val metadata = listOf(base, harmony).map { it.resolveSibling("$prefix.module") }
            val records = metadata.map(::parse)
            require(records[0]["component"] == records[1]["component"]) { "Framework fragments have different GAVs" }
            val archive = staging.resolve(base.name)
            val routing = PortDependencies("framework", "", emptyList())
            val presets = mergeArchive(listOf(base, harmony), listOf(null, "ohosArm64"), archive, temporary, routing, true)
            val targets = mapOf("ohosArm64" to "ohos_arm64")
            check(presets["ohosArm64"] == "ohos_arm64") { "Framework KAR must contain OpenHarmony: $presets" }
            val baseTargets = (records.first()["variants"] as List<*>).mapNotNull { variant ->
                (jsonObject(variant)["attributes"] as? Map<*, *>)?.get("org.jetbrains.kotlin.native.target") as? String
            }.toSet()
            check(presets.values.containsAll(baseTargets)) { "Missing framework variants ${baseTargets - presets.values} in ${base.name}" }
            val sourceName = "$prefix-sources.jar"
            val sources = staging.resolve(sourceName)
            mergeSources(listOf(base.resolveSibling(sourceName), harmony.resolveSibling(sourceName)), sources)
            mergeMetadata(metadata, presets, targets, archive, staging.resolve("$prefix.module"), routing, sources, framework = true)
            Files.move(staging.toPath(), output.toPath(), StandardCopyOption.ATOMIC_MOVE)
            println("Combined the framework KAR and source attachments for ${presets.values.joinToString()} in $output")
        } finally {
            temporary.deleteRecursively()
        }
    }

    private fun mergeSources(inputs: List<File>, output: File) {
        val entries = sortedMapOf<String, ByteArray>()
        for (input in inputs) {
            ZipFile(input).use { zip ->
                val occurrences = mutableMapOf<String, Int>()
                for (entry in zip.entries()) {
                    val occurrence = occurrences.getOrDefault(entry.name, 0) + 1
                    occurrences[entry.name] = occurrence
                    val name = entry.name.substringAfterLast('/')
                    val suffix = name.substringAfterLast('.', "")
                    // KGP can flatten multiple source roots into one source-set directory.
                    val path = when {
                        occurrence == 1 || entry.isDirectory -> entry.name
                        suffix.isEmpty() -> "${entry.name}.$occurrence"
                        else -> "${entry.name.removeSuffix(".$suffix")}.$occurrence.$suffix"
                    }
                    val raw = zip.getInputStream(entry).use { it.readBytes() }
                    val text = suffix.lowercase() in SourceTextExtensions || name in setOf("LICENSE", "NOTICE", "COPYING")
                    val source = if (text) raw.decodeToString(throwOnInvalidSequence = true).replace("\r\n", "\n").encodeToByteArray() else raw
                    val previous = entries.putIfAbsent(path, source)
                    if (previous != null && !previous.contentEquals(source)) {
                        check(path in setOf(UpstreamSourcesPath, IcuProvenancePath)) { "Conflicting source $path in ${output.name}" }
                        entries[path] = mergeSourceProvenance(path, previous, source)
                    }
                }
            }
        }
        ZipOutputStream(output.outputStream().buffered()).use { stream ->
            for ((path, source) in entries) {
                stream.putNextEntry(ZipEntry(path).apply { time = 0 })
                stream.write(source)
                stream.closeEntry()
            }
        }
    }

    private fun mergeSourceProvenance(path: String, previous: ByteArray, source: ByteArray): ByteArray {
        val first = jsonObject(JsonSlurper().parse(previous))
        val second = jsonObject(JsonSlurper().parse(source))
        val merged = if (path == IcuProvenancePath) {
            check(first - "source" == second - "source") { "Conflicting ICU provenance" }
            first + ("source" to mergeArchiveReceipt(jsonObject(first["source"]), jsonObject(second["source"])))
        }
        else {
            check(first - "skiko" == second - "skiko") { "Conflicting upstream source provenance" }
            val firstSkiko = jsonObject(first["skiko"])
            val secondSkiko = jsonObject(second["skiko"])
            check(firstSkiko - "skiaAssets" == secondSkiko - "skiaAssets") { "Conflicting Skiko provenance" }
            val firstAssets = jsonObject(firstSkiko["skiaAssets"])
            val secondAssets = jsonObject(secondSkiko["skiaAssets"])
            val assets = (firstAssets.keys + secondAssets.keys).sorted().associateWith { host ->
                val left = firstAssets[host]
                val right = secondAssets[host]
                if (left != null && right != null) mergeArchiveReceipt(jsonObject(left), jsonObject(right)) else left ?: right
            }
            first + ("skiko" to (firstSkiko + ("skiaAssets" to assets)))
        }
        return (JsonOutput.toJson(merged) + "\n").encodeToByteArray()
    }

    private fun mergeArchiveReceipt(first: JsonObject, second: JsonObject): JsonObject {
        val publishedDigests = listOfNotNull(first["publishedSha256"], second["publishedSha256"])
        check(first - "publishedSha256" == second - "publishedSha256" && publishedDigests.all { it == first["sha256"] }) {
            "Conflicting source archive provenance for ${first["url"]}"
        }
        return first + second
    }

    private fun mergeArchive(fragments: List<File>, ownedPresets: List<String?>, output: File, scratch: File, routing: PortDependencies, framework: Boolean = false): Map<String, String> {
        val archives = fragments.map { compressed ->
            val expanded = Files.createTempFile(scratch.toPath(), "archive-", ".kar").toFile()
            XZInputStream(compressed.inputStream().buffered()).use { input ->
                expanded.outputStream().buffered().use(input::copyTo)
            }
            expanded
        }
        val sources = archives.map(::ZipFile)
        try {
            val entries = sortedMapOf<String, Pair<ZipFile, ZipEntry>>(compareBy<String> { it.trimEnd('/').substringAfterLast('/') }.thenBy { it })
            val structures = mutableListOf<JsonObject>()
            val metadataSources = if (framework) sources.take(1) else sources
            val commonized = completeCommonizedLibraries(metadataSources, output.name)
            for ((zip, ownedPreset) in sources.zip(ownedPresets)) {
                for (entry in zip.entries()) {
                    val path = entry.name
                    val parts = path.trimEnd('/').split('/')
                    check(parts.none { it.isEmpty() || it == "." || it == ".." || ':' in it || '\\' in it }) {
                        "Invalid Kotlin archive entry $path in ${zip.name}"
                    }
                    if (ownedPreset != null && parts.size >= 2 && parts.first() in setOf("platform", "cinterop", "resources") && parts[1] != ownedPreset) continue
                    if (framework && ownedPreset != null && path != ProjectStructurePath && parts.first() !in setOf("platform", "cinterop", "resources")) continue
                    if (parts.size >= 3 && parts[0] == "metadata" && parts[1].endsWith("-cinterop")) {
                        val library = parts.take(3).joinToString("/")
                        check(library in commonized) { "Missing commonized CInterop manifest for $library in ${output.name}" }
                        if (zip !in commonized.getValue(library)) continue
                    }
                    val previous = entries.putIfAbsent(path, zip to entry)
                    if (path == ProjectStructurePath) {
                        zip.getInputStream(entry).bufferedReader(Charsets.UTF_8).use { reader ->
                            structures.add(jsonObject(JsonSlurper().parse(reader)))
                        }
                    }
                    else if (previous != null && !entry.isDirectory) {
                        val (other, otherEntry) = previous
                        check(entry.size == otherEntry.size && zip.digest(entry) == other.digest(otherEntry)) {
                            "Conflicting Kotlin archive entry $path for ${output.name}"
                        }
                    }
                }
            }
            check("manifest.json" in entries && structures.size == sources.size) {
                "Missing Kotlin archive metadata for ${output.name}"
            }
            val structure = mergeProjectStructures(structures, output.name, routing, framework)
            ZipOutputStream(XZOutputStream(output.outputStream().buffered(), LZMA2Options())).use { zip ->
                zip.setLevel(Deflater.NO_COMPRESSION)
                for ((path, source) in entries) {
                    zip.putNextEntry(ZipEntry(path).apply { time = 0 })
                    if (path == ProjectStructurePath) zip.write(structure)
                    else if (!source.second.isDirectory) source.first.getInputStream(source.second).use { it.copyTo(zip) }
                    zip.closeEntry()
                }
            }
            return entries.entries.mapNotNull { (path, source) ->
                val parts = path.split('/')
                if (parts.size != 4 || parts[0] != "platform" || parts[2] != "default" || parts[3] != "manifest") return@mapNotNull null
                val manifest = Properties().apply { source.first.getInputStream(source.second).use(::load) }
                val target = manifest.getProperty("native_targets") ?: return@mapNotNull null
                parts[1] to target
            }.toMap()
        } finally {
            sources.forEach(ZipFile::close)
            archives.forEach(File::delete)
        }
    }

    private fun completeCommonizedLibraries(sources: List<ZipFile>, artifact: String): Map<String, Set<ZipFile>> {
        val expectedTargets = mutableMapOf<String, Set<String>>()
        val complete = mutableMapOf<String, MutableSet<ZipFile>>()
        for (zip in sources) for (entry in zip.entries()) {
            val path = entry.name.split('/')
            if (path.size != 5 || path[0] != "metadata" || !path[1].endsWith("-cinterop") || path[3] != "default" || path[4] != "manifest") continue
            val library = path.take(3).joinToString("/")
            val manifest = Properties().apply { zip.getInputStream(entry).use(::load) }
            val expected = manifest.getProperty("commonizer_native_targets").orEmpty().split(Regex("\\s+")).filter(String::isNotEmpty).toSet()
            val actual = manifest.getProperty("native_targets").orEmpty().split(Regex("\\s+")).filter(String::isNotEmpty).toSet()
            val previous = expectedTargets.putIfAbsent(library, expected)
            check(expected.isNotEmpty() && expected.containsAll(actual) && (previous == null || previous == expected)) {
                "Incompatible commonized CInterop targets for $library in $artifact: $actual of $expected"
            }
            if (actual == expected) complete.getOrPut(library, ::mutableSetOf).add(zip)
        }
        check(complete.keys == expectedTargets.keys) { "Incomplete commonized CInterop libraries in $artifact: ${expectedTargets.keys - complete.keys}" }
        return complete
    }

    private fun mergeProjectStructures(documents: List<JsonObject>, name: String, routing: PortDependencies, framework: Boolean): ByteArray {
        val structures = documents.map { jsonObject(it.getValue("projectStructure")) }
        val immutableFields = structures.first() - listOf("variants", "sourceSets")
        check(structures.all { it - listOf("variants", "sourceSets") == immutableFields }) { "Incompatible Kotlin project structure versions for $name" }
        val merged = immutableFields + listOf("variants", "sourceSets").associateWith { field ->
            val records = structures.flatMapIndexed { index, structure ->
                val named = (structure.getValue(field) as List<*>).map(::jsonObject)
                if (!framework || index == 0) named
                else if (field == "variants") named.filter { it.getValue("name").toString().startsWith("ohosArm64") }
                else emptyList()
            }
            val resolved = if (field == "sourceSets") records.map(routing::sourceSet) else records
            mergeNamed(resolved, "project structure $field in $name")
        }
        if (framework) {
            val named = (merged.getValue("sourceSets") as List<*>).map { jsonObject(it).getValue("name") }.toSet()
            for (variant in (merged.getValue("variants") as List<*>).map(::jsonObject)) {
                check(named.containsAll(variant.getValue("sourceSet") as List<*>)) { "Framework variant ${variant["name"]} refers to unavailable shared metadata" }
            }
        }
        return JsonOutput.toJson(mapOf("projectStructure" to merged)).toByteArray(Charsets.UTF_8)
    }

    private fun mergeMetadata(input: List<File>, presets: Map<String, String>, targets: Map<String, String>, archive: File, output: File, routing: PortDependencies, sources: File, framework: Boolean = false) {
        val documents = input.map { parse(it) }
        val base = documents.first() - "variants"
        check(documents.all { it - "variants" == base }) { "Host repositories disagree on the component for ${archive.name}" }
        val allVariants = documents.flatMapIndexed { index, document ->
            val items = variants(document)
            if (!framework || index == 0) items else items.filter { nativeTarget(it) == "ohos_arm64" }
        }
        val files = listOf(archive, sources).associate { artifact ->
            val digests = mapOf("sha512" to "SHA-512", "sha256" to "SHA-256", "sha1" to "SHA-1", "md5" to "MD5")
            artifact.name to (mapOf("name" to artifact.name, "url" to artifact.name, "size" to artifact.length()) +
                digests.mapValues { (_, algorithm) -> artifact.inputStream().buffered().use { it.digest(algorithm) } })
        }
        val variants = mergeNamed(allVariants.map(routing::variant).map { variant ->
            if (variant.containsKey("files")) variant + ("files" to variantsFiles(variant).map { (it["url"] as? String)?.let(files::get) ?: it })
            else variant
        }, "Gradle variant in ${archive.name}")
        val archivedTargets = variants.filter { variant -> variantsFiles(variant).any { it["url"] == archive.name } }.mapNotNull(::nativeTarget).toSet()
        check(archivedTargets.containsAll(targets.values)) { "Missing target metadata for ${targets.values.toSet() - archivedTargets} in ${archive.name}" }
        check(archivedTargets.all { it in presets.values }) { "Gradle metadata advertises missing native payloads in ${archive.name}" }
        output.writeText(JsonOutput.prettyPrint(JsonOutput.toJson(base + ("variants" to variants))) + "\n")
    }

    private fun nativeTarget(variant: JsonObject): String? = (variant["attributes"] as? Map<*, *>)?.get("org.jetbrains.kotlin.native.target") as? String

    private fun mergeNamed(records: List<JsonObject>, description: String): List<JsonObject> =
        records.groupBy { it.getValue("name").toString() }.toSortedMap().map { (name, candidates) ->
            candidates.distinct().singleOrNull() ?: error("Conflicting $description: $name")
        }

    private fun File.isGeneratedMavenSidecar(): Boolean = name.startsWith("maven-metadata") || name == "verified-kar.properties" ||
        extension in setOf("md5", "sha1", "sha256", "sha512", "asc")
    private fun ZipFile.digest(entry: ZipEntry): String = getInputStream(entry).use { it.digest("SHA-256") }

    private fun java.io.InputStream.digest(algorithm: String): String {
        val digest = MessageDigest.getInstance(algorithm)
        val buffer = ByteArray(64 * 1024)
        while (true) {
            val read = read(buffer)
            if (read < 0) break
            digest.update(buffer, 0, read)
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun parse(file: File): JsonObject = jsonObject(JsonSlurper().parse(file))

    @Suppress("UNCHECKED_CAST")
    private fun jsonObject(value: Any?): JsonObject = value as JsonObject

    @Suppress("UNCHECKED_CAST")
    private fun variants(document: JsonObject): List<JsonObject> = document.getValue("variants") as List<JsonObject>

    @Suppress("UNCHECKED_CAST")
    private fun variantsFiles(variant: JsonObject): List<JsonObject> = variant["files"] as? List<JsonObject> ?: emptyList()
}
