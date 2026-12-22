package love.yinlin.repository.nativecompose

import love.yinlin.repository.upstream.*
import java.io.File
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.NoSuchFileException
import java.nio.file.attribute.BasicFileAttributes
import java.util.Properties
import java.util.zip.ZipFile

class NativeUpstreamSync(directory: File) {
    internal val nativeDirectory = directory.canonicalFile
    internal val repository = nativeDirectory.parentFile
    internal val vendor = repository.resolve("vendor/native-compose")
    internal val catalog = NativeSourceCatalog(repository)
    internal val patches by lazy { SourcePatches(nativeDirectory) }
    internal val workspace = SourceWorkspace(vendor)
    private val skikoOrigins = repository.resolve("native-compose/upstream/adaptation-origins.json")
    private val composeSpec by lazy { nativeDirectory.resolve("upstream/compose.json").sourceJson() }
    private val sdlSpec by lazy { nativeDirectory.resolve("upstream/sdl.json").sourceJson() }
    private val versions by lazy { catalog.upstreamVersions(composeSpec["modules"].sourceObject()) }
    private val hash by lazy { bytesHash(sourceBytes(versions)) }
    // Keep paths short for MSVC/CMake; the marker always verifies all 256 bits.
    private val generation by lazy { checkedSourcePath(vendor, vendor.resolve("g/${hash.take(24)}")) }

    internal fun kotlinProperties(): Map<String, String> {
        val properties = Properties().apply { repository.resolve("gradle.properties").inputStream().use(::load) }
        return properties.stringPropertyNames().filter {
            it.startsWith("rachel.kotlin.") || it in setOf("kotlin.native.ignoreDisabledTargets", "kotlin.native.jvmArgs", "kotlin.native.ignoreDisabledTargets", "kotlin.suppressGradlePluginWarnings")
        }.sorted().associateWith(properties::getProperty)
    }

    init {
        check(nativeDirectory.name == "native-compose" && nativeDirectory.resolve("upstream").isDirectory) { "Not a Native Compose source directory: $directory" }
        check(vendor.canonicalFile == vendor && !Files.isSymbolicLink(vendor.toPath())) { "Native vendor directory escapes its repository" }
    }

    private fun inputHashes(): Map<String, String> {
        val files = mutableListOf<File>()
        for (relative in listOf("native-compose/upstream", "native-compose/gradle",
            "build-logic/repository-conventions/src/main/kotlin/love/yinlin/repository/nativecompose",
            "build-logic/repository-conventions/src/main/kotlin/love/yinlin/repository/upstream",
            "build-logic/repository-conventions/gradle/native-compose")) {
            files.addAll(repository.resolve(relative).walkTopDown().filter { it.isFile })
        }
        files.addAll(repository.resolve("ylcs-adaptation").walkTopDown().filter { it.isFile && (it.extension == "patch" || it.name == "build.gradle.kts") })
        files.addAll(listOf("native-compose/build.gradle.kts", ".gitattributes", "settings.gradle.kts", "gradle.properties", "gradle/wrapper/gradle-wrapper.properties",
            "gradle/wrapper/gradle-wrapper.jar", "gradle/wrapper/check-version.settings.gradle.kts", "gradlew", "gradlew.bat").map(repository::resolve))
        return files.distinct().sortedBy { it.invariantSeparatorsPath }.associate { it.relativeTo(repository).invariantSeparatorsPath to it.sourceHash() }
    }

    internal fun <T> stage(prefix: String, action: (File) -> T): T {
        val directory = Files.createTempDirectory(vendor.toPath(), prefix).toFile()
        try { return action(directory) }
        finally { UpstreamSources.removeStaging(vendor, directory) }
    }

    private fun version(name: String): String = catalog.versions.getValue(name).also {
        check(Regex("[0-9]+(?:[.][0-9]+)+(?:-[A-Za-z0-9.-]+)?").matches(it)) { "Invalid upstream version for $name: $it" }
    }

    /** Returns the exact generation prepared for this Gradle invocation. */
    fun prepare(offline: Boolean = false): File = withInputs(offline, ::prepare)

    internal fun prepareForSettings(offline: Boolean): File = workspace.locked(vendor) {
        generationOwner()
        val ready = checkedSourcePath(vendor, generation.resolve("ready.json"))
        val prepared = ready.takeIf(File::isFile)?.sourceJson()
        val inventory = checkedSourcePath(vendor, generation.resolve("settings-files.json"))
        if (prepared?.get("sha256") == hash && prepared["catalogSha256"] == catalog.sha256 &&
            prepared["host"] == skiaHostKey() &&
            prepared["inputs"] == inputHashes() && inventory.isFile &&
            inventory.sourceJson().let { files ->
                files.isNotEmpty() && files.all { (relative, stamp) -> fileStamp(generation.resolve(sourceRelativePath(relative))) == stamp }
            }) {
            writeSource(vendor, vendor.resolve("current.json"), ready.readBytes())
            generation
        } else {
            UpstreamSources.withInputs(repository, offline, ::prepare)
        }
    }

    private fun fileStamp(file: File): String? {
        val attributes = try {
            Files.readAttributes(file.toPath(), BasicFileAttributes::class.java, LinkOption.NOFOLLOW_LINKS)
        } catch (_: NoSuchFileException) {
            return null
        }
        return if (attributes.isRegularFile) "${attributes.size()}:${attributes.lastModifiedTime()}" else null
    }

    private fun recordSettingsFiles(host: String, skiaDirectory: File, modules: SourceObject) {
        val workspaces = linkedMapOf(
            "compose/files.json" to "compose/workspace",
            "resources/files.json" to "resources/workspace",
            "skiko/files.json" to "skiko/workspace",
            "sdl/files.json" to "sdl/source",
            "icu/files.json" to "icu/workspace",
            "skia/$host/files.json" to skiaDirectory.relativeTo(generation).invariantSeparatorsPath,
        )
        for ((name, module) in modules) {
            if (module.sourceObject()["sourceRepository"] == "maven") workspaces["maven/states/$name.json"] = "maven/workspace/$name"
        }
        val files = linkedSetOf("metadata/skiko.json", "metadata/compose.json", "metadata/sdl.json", "metadata/icu.json")
        for ((record, directory) in workspaces) {
            files.add(record)
            for (relative in generation.resolve(record).sourceJson()["fileHashes"].sourceObject().keys) {
                files.add("$directory/${sourceRelativePath(relative)}")
            }
        }
        for (file in listOf("settings.gradle.kts", "build.gradle.kts", "gradle.properties", "gradle/wrapper/gradle-wrapper.properties",
            "gradle/wrapper/gradle-wrapper.jar", "gradlew", "gradlew.bat")) {
            files.add("compose/workspace/native-desktop/$file")
        }
        val stamps = files.associateWith { checkNotNull(fileStamp(generation.resolve(it))) { "Missing prepared source: $it" } }
        writeSource(vendor, generation.resolve("settings-files.json"), sourceBytes(stamps))
    }

    internal fun generationDirectory(): File = generation

    internal fun sdlSourceDirectory(): File = generation.resolve("sdl/source")

    internal fun prepareSdlSources(offline: Boolean): File = withInputs(offline) { resolver ->
        val owner = generationOwner()
        val sdlVersion = version("sdl")
        val archive = NativeSdlSource.archive(resolver, sdlVersion)
        val metadata = sdlSpec + mapOf("version" to sdlVersion, "source" to archive.metadata)
        if (!owner.isFile) writeSource(vendor, owner, sourceBytes(mapOf("sha256" to hash, "identity" to versions)))
        prepareSdl(generation, archive, metadata)
        sdlSourceDirectory()
    }

    private fun generationOwner(): File {
        val owner = checkedSourcePath(vendor, generation.resolve(".rachel-generation.json"))
        if (generation.exists()) {
            check(owner.isFile && owner.sourceJson()["sha256"] == hash) { "Unrecognized Native generation preserved: $generation" }
        }
        return owner
    }

    private fun <T> withInputs(offline: Boolean, action: (UpstreamSourceInputs) -> T): T =
        workspace.locked(vendor) { UpstreamSources.withInputs(repository, offline, action) }

    private fun prepare(resolver: UpstreamSourceInputs): File {
        val inputs = inputHashes()
        val catalogHash = catalog.sha256
        check(catalog.file.sourceHash() == catalogHash) { "Version catalog changed during Native source preparation; retry synchronization." }
        val cmpVersion = version("cmp")
        val skikoVersion = version("skiko")
        val sdlVersion = version("sdl")
        val icuVersion = version("icu")
        val owner = generationOwner()
        val skikoSpec = nativeDirectory.resolve("upstream/skiko.json").sourceJson()
        check(skikoSpec["group"] == "love.yinlin.native.skiko") { "Invalid Native Skiko publication namespace" }
        println("Resolving Native Compose $cmpVersion sources and resources")
        val icuSpec = nativeDirectory.resolve("upstream/icu.json").sourceJson()
        val maven = linkedMapOf<String, UpstreamSourceInputs.Archive>()
        val modules = composeSpec["modules"].sourceObject().mapValues { (name, value) ->
            val module = value.sourceObject()
            val selectedVersion = version(module["versionRef"] as? String ?: "cmp")
            if (module["sourceRepository"] != "maven") module + ("version" to selectedVersion)
            else {
                val archive = resolver.composeMaven(module["upstreamGroup"] as String, name, selectedVersion)
                maven[name] = archive
                module + mapOf("version" to selectedVersion, "sourceArchive" to (module["sourceArchive"].sourceObject() + archive.metadata))
            }
        }
        val core = resolver.gitTree("compose", composeSpec["repository"] as String, cmpVersion, modules.filterValues { it["sourceRepository"] == null }.map { (name, module) -> ComposeSourceSync.sourcePath(name, module) })
        val resources = resolver.gitTree("resources", composeSpec["resourceSource"].sourceObject()["repository"] as String, cmpVersion, listOf("components/resources/library"))
        val compose = composeSpec + core.metadata + mapOf("resourceSource" to resources.metadata, "modules" to modules)
        println("Resolving Native Compose dependencies: Skiko $skikoVersion, Skia SDK, SDL $sdlVersion and ICU $icuVersion")
        val skikoArchive = resolver.skiko(skikoVersion)
        skikoArchive.file
        val skikoRecord = checkedSourcePath(vendor, generation.resolve("metadata/skiko.json"))
        val previousSkiko = if (skikoRecord.isFile) skikoRecord.sourceJson() else emptyMap()
        val skia = (previousSkiko["skia"] as? String)?.takeIf {
            previousSkiko["source"].sourceObject()["sha256"] == skikoArchive.metadata["sha256"] && Regex("m[0-9]+-[a-f0-9]+").matches(it)
        } ?: skiaVersion(skikoArchive.file)
        val host = skiaHostKey()
        val hostSdk = checkedSourcePath(vendor, generation.resolve("skiko/workspace/skiko/dependencies/skia/$skia/Skia-$skia-$host.zip"))
        val runtime = icuSpec["runtime"].sourceObject()
        val sdk = setOf(host, runtime["archive"] as String).associateWith { key ->
            resolver.archive("skia-$key", skia, "https://github.com/JetBrains/skia/releases/download/$skia/Skia-$skia-$key.zip", 1024L * 1024 * 1024, hostSdk.takeIf { key == host })
        }
        val patchOrigins = skikoOrigins.sourceJson().getValue("patchOrigins")
        val skiko = skikoSpec + mapOf("patchOrigins" to patchOrigins, "version" to skikoVersion, "source" to (skikoArchive.metadata + ("ref" to "refs/tags/v$skikoVersion")), "skia" to skia,
            "skiaAssets" to sdk.mapValues { it.value.metadata })
        val sdlArchive = NativeSdlSource.archive(resolver, sdlVersion)
        val sdl = sdlSpec + mapOf("version" to sdlVersion, "source" to sdlArchive.metadata)
        val icuArchive = resolver.archive("icu", icuVersion, "https://github.com/unicode-org/icu/releases/download/release-$icuVersion/icu4c-$icuVersion-data-bin-l.zip", 64L * 1024 * 1024)
        if (!owner.isFile) writeSource(vendor, owner, sourceBytes(mapOf("sha256" to hash, "identity" to versions)))
        // This directory is reused across configuration and patch changes; a failed refresh is not ready.
        val ready = checkedSourcePath(vendor, generation.resolve("ready.json"))
        val previous = if (ready.isFile) ready.sourceJson() else emptyMap()
        val refreshSkiko = previous["sha256"] != hash || previous["catalogSha256"] != catalogHash || previous["inputs"] != inputs
        check(!ready.exists() || ready.delete()) { "Cannot invalidate Native source readiness: $ready" }
        println("Preparing Native Compose sources and SDKs in $generation")
        writeMetadata(generation, "skiko", skiko)
        writeMetadata(generation, "compose", compose)
        writeMetadata(generation, "sdl", sdl)
        prepareSdl(generation, sdlArchive, sdl)
        prepareIcu(generation, icuVersion, icuArchive, sdk.getValue(runtime.getValue("archive") as String), runtime, skia)
        val hostArchive = sdk.getValue(host)
        val skiaDirectory = hostSdk.resolveSibling(hostSdk.nameWithoutExtension)
        prepareSkia(generation, host, skiaDirectory, hostArchive)
        prepareSkiko(generation, skikoArchive, skiko, sdl, refreshSkiko)
        ComposeSourceSync(this, generation, compose).prepare(core, resources, maven)
        check(catalog.file.sourceHash() == catalogHash && inputHashes() == inputs) { "Native synchronization inputs changed during preparation; retry synchronization." }
        if (hostSdk.isFile && hostSdk.sourceHash() == hostArchive.metadata["sha256"]) {
            check(hostSdk.delete()) { "Cannot remove superseded Skia archive: $hostSdk" }
        }
        val current = mapOf("directory" to generation.relativeTo(repository).invariantSeparatorsPath, "sha256" to hash,
            "catalogSha256" to catalogHash, "inputs" to inputs, "host" to host)
        recordSettingsFiles(host, skiaDirectory, modules)
        writeSource(vendor, generation.resolve("ready.json"), sourceBytes(current))
        writeSource(vendor, vendor.resolve("current.json"), sourceBytes(current))
        println("Native Compose sources are ready in $generation")
        return generation
    }

    private fun writeMetadata(generation: File, name: String, metadata: SourceObject) {
        writeSource(vendor, generation.resolve("metadata/$name.json"), sourceBytes(metadata))
    }

    private fun skiaVersion(archive: File): String = ZipFile(archive).use { zip ->
        val entry = zip.entries().asSequence().single { it.name.substringAfter('/') == "skiko/gradle.properties" }
        check(entry.size in 1 .. 64L * 1024) { "Invalid Skiko Gradle properties" }
        val content = zip.getInputStream(entry).bufferedReader().use { it.readText() }
        Regex("(?m)^dependencies[.]skia=(m[0-9]+-[a-f0-9]+)[ \t]*\r?$").find(content)?.groupValues?.get(1)
            ?: error("Cannot resolve the Skia SDK from Skiko's release")
    }

    private fun prepareIcu(generation: File, version: String, archive: UpstreamSourceInputs.Archive, sdk: UpstreamSourceInputs.Archive, runtime: SourceObject, skia: String) {
        val destination = generation.resolve("icu/workspace")
        val record = generation.resolve("icu/files.json")
        val identity = mapOf("archiveSha256" to archive.metadata["sha256"], "sdkSha256" to sdk.metadata["sha256"], "version" to version, "runtime" to runtime)
        if (!workspace.reusable(destination, record, identity)) stage(".icu-") { staging ->
            val dataFile = "icudt${version.substringBefore('.')}l.dat"
            val extracted = SourceArchive.extract(archive.file, staging, false) { relative ->
                when (relative) {
                    dataFile -> "icudtl.dat"
                    "LICENSE" -> "icu-LICENSE.txt"
                    else -> null
                }
            }
            check(extracted.size == 2) { "Missing complete ICU data or license in ${archive.file}" }
            val text = SourceArchive.extract(sdk.file, staging, false) { relative -> if (relative == runtime["entry"]) "text/icudtl.dat" else null }
            check(text.size == 1) { "The Skia SDK is missing its external text ICU data" }
            workspace.synchronize(staging, destination, record, identity)
        }
        writeMetadata(generation, "icu", mapOf("version" to version, "skia" to skia, "source" to archive.metadata,
            "data" to mapOf("sha256" to destination.resolve("icudtl.dat").sourceHash()),
            "runtime" to (runtime + ("sha256" to destination.resolve("text/icudtl.dat").sourceHash())),
            "licenseSha256" to destination.resolve("icu-LICENSE.txt").sourceHash()))
    }

    private fun prepareSkia(generation: File, target: String, destination: File, archive: UpstreamSourceInputs.Archive) {
        val record = generation.resolve("skia/$target/files.json")
        val identity = mapOf("archiveSha256" to archive.metadata["sha256"], "layout" to 1)
        if (workspace.reusable(destination, record, identity)) return
        stage(".skia-") { staging ->
            val files = SourceArchive.extract(archive.file, staging, false) { relative ->
                val name = relative.substringAfterLast('/')
                if (target.startsWith("windows-") && name.startsWith("lib") && name.endsWith(".lib"))
                    relative.removeSuffix(name) + name.removePrefix("lib")
                else relative
            }
            check(files.keys.any { it.startsWith("include/") } && files.keys.any { it.startsWith("out/") }) { "Incomplete Skia SDK: $target" }
            workspace.synchronize(staging, destination, record, identity, adoptMatchingFiles = true)
        }
    }

    private fun prepareSkiko(generation: File, archive: UpstreamSourceInputs.Archive, skiko: SourceObject, sdl: SourceObject, refreshBuild: Boolean) {
        val destination = generation.resolve("skiko/workspace")
        val record = generation.resolve("skiko/files.json")
        val identity = mapOf("sourceSha256" to skiko["source"].sourceObject()["sha256"], "patch" to patches.manifest["skiko"], "originsSha256" to skikoOrigins.sourceHash())
        val reusable = workspace.reusable(destination, record, identity)
        if (!reusable) stage(".skiko-") { staging ->
            SourceArchive.extract(archive.file, staging, true)
            patches.apply(staging, patches.manifest["skiko"].sourceObject())
            for (module in listOf("skiko", "skiko/skiko-skottie")) {
                val directory = staging.resolve(module)
                Files.move(directory.resolve("build.gradle.kts").toPath(), directory.resolve("rachel-upstream.gradle.kts").toPath())
            }
            catalog.alignUpstreamCatalog(staging.resolve("dependencies.toml"))
            updateSkikoProfile(staging, skiko)
            for (path in listOf("skiko/settings.gradle.kts", "skiko/buildSrc/settings.gradle.kts")) {
                val settings = staging.resolve(path)
                val build = destination.resolve(path).parentFile
                val repositoryPath = build.toPath().relativize(repository.toPath()).toString().replace(File.separatorChar, '/')
                settings.writeText(settings.readText().replace("__REPOSITORY__", repositoryPath))
            }
            catalog.copyWrappers(staging)
            prepareNotices(staging, skiko, sdl)
            removeShadows(staging)
            workspace.synchronize(staging, destination, record, identity, setOf("skiko/dependencies/skia"))
        }
        if (!reusable || refreshBuild) refreshSkikoBuild(destination, record, skiko, sdl)
    }

    private fun refreshSkikoBuild(destination: File, record: File, skiko: SourceObject, sdl: SourceObject) {
        stage(".skiko-build-") { staging ->
            val upstreamScripts = record.sourceJson()["fileHashes"].sourceObject().keys.filter { it.endsWith(".gradle.kts") }
            val files = mutableSetOf("dependencies.toml", "skiko/gradle.properties", "skiko/buildSrc/build.gradle.kts", "LICENSE", "NOTICE")
            files.addAll(upstreamScripts)
            files.addAll(destination.walkTopDown().onEnter { it.name !in setOf("build", ".gradle", ".git", ".kotlin", "dependencies") }.filter {
                it.name == "gradle-wrapper.properties" && it.parentFile.name == "wrapper" && it.parentFile.parentFile.name == "gradle"
            }.map { it.relativeTo(destination).invariantSeparatorsPath })
            for (relative in files) destination.resolve(relative).copyTo(staging.resolve(relative))
            catalog.alignUpstreamCatalog(staging.resolve("dependencies.toml"))
            updateSkikoProfile(staging, skiko)
            val suppressWarnings = "@file:Suppress(\"warnings\")\n\n"
            for (relative in upstreamScripts) {
                val script = staging.resolve(relative)
                val source = script.readText()
                if (!source.startsWith(suppressWarnings)) script.writeText(suppressWarnings + source)
            }
            // Compiler artifacts resolve through a composite include outside pluginManagement.
            val skikoSettings = staging.resolve("skiko/settings.gradle.kts")
            val buildLogic = destination.resolve("skiko").toPath().relativize(repository.resolve("build-logic").toPath()).toString().replace(File.separatorChar, '/')
            val includeBuild = "includeBuild(\"$buildLogic\")"
            if (includeBuild !in skikoSettings.readLines()) skikoSettings.appendText("\n$includeBuild\n")
            val publicationSettings = "apply(from = \"$buildLogic/gradle/adaptation-publications.settings.gradle.kts\")"
            if (publicationSettings !in skikoSettings.readLines()) skikoSettings.appendText("\n$publicationSettings\n")
            val buildSrcSettings = staging.resolve("skiko/buildSrc/settings.gradle.kts")
            val settings = buildSrcSettings.readText()
            if (!Regex("(?m)^rootProject[.]name\\s*=").containsMatchIn(settings)) {
                buildSrcSettings.writeText(settings + "\nrootProject.name = \"buildSrc\"\n")
            }
            // The SDK is owned by source preparation and must survive Skiko's Gradle clean.
            val upstreamBuild = staging.resolve("skiko/rachel-upstream.gradle.kts")
            upstreamBuild.writeText(upstreamBuild.readText().replace(Regex("""(?m)^[ \t]*delete\(skiko\.dependenciesDir\)[ \t]*\r?\n"""), ""))
            catalog.copyWrappers(staging)
            prepareNotices(staging, skiko, sdl)
            workspace.updateGenerated(staging, destination, record)
        }
    }

    private fun updateSkikoProfile(directory: File, skiko: SourceObject) {
        val properties = directory.resolve("skiko/gradle.properties")
        val language = catalog.versions.getValue("kotlin").split('.').take(2).joinToString(".")
        val values = linkedMapOf("deploy.version" to "${catalog.versions.getValue("rachel")}-cmp-${catalog.versions.getValue("cmp")}", "deploy.group" to skiko["group"].toString(), "dependencies.skia" to skiko["skia"].toString(),
            "skiko.kotlin.language.version" to language, "skiko.kotlin.api.version" to language,
            "skiko.kotlin.native.language.version" to language, "skiko.kotlin.native.api.version" to language)
        values.putAll(kotlinProperties())
        var text = properties.readText()
        for ((name, value) in values) {
            val pattern = Regex("(?m)^${Regex.escape(name)}[ \\t]*=[^\r\n]*")
            text = if (pattern.containsMatchIn(text)) pattern.replace(text) { "$name=$value" } else "$text\n$name=$value\n"
        }
        properties.writeText(text)
        val buildSrc = directory.resolve("skiko/buildSrc/build.gradle.kts")
        val buildScript = Regex("jvmToolchain\\(\\d+\\)").replace(buildSrc.readText(), "jvmToolchain(${catalog.java})")
        val generationInputs = """
            |tasks.configureEach {
            |    inputs.property("rachel.native.generation", projectDir.resolve("../../../..").canonicalFile.name)
            |}
        """.trimMargin() + "\n"
        val suppressBuildSrcWarnings = "\nkotlin.compilerOptions.suppressWarnings.set(true)\n"
        var updatedScript = if (generationInputs in buildScript) buildScript else buildScript + generationInputs
        if (suppressBuildSrcWarnings !in updatedScript) updatedScript += suppressBuildSrcWarnings
        buildSrc.writeText(updatedScript)
    }

    private fun prepareNotices(directory: File, skiko: SourceObject, sdl: SourceObject) {
        val notices = directory.resolve("skiko/rachel-notices").apply { mkdirs() }
        directory.resolve("LICENSE").copyTo(notices.resolve("Apache-2.0.txt"), overwrite = true)
        directory.resolve("NOTICE").copyTo(notices.resolve("NOTICE"), overwrite = true)
        skikoOrigins.copyTo(notices.resolve("adaptation-origins.json"), overwrite = true)
        notices.resolve("upstream-sources.json").writeBytes(sourceBytes(mapOf("skiko" to skiko, "sdl" to sdl, "patches" to patches.manifest)))
        notices.resolve("THIRD_PARTY_NOTICES.md").writeText(
            "# Native desktop source provenance\n\nRachel modifies Skiko and SDL for Native desktop. See upstream-sources.json for the resolved releases and SHA-256 values. " +
                "Original licenses remain in the sources. adaptation-origins.json records reference-derived files.\n"
        )
    }

    private fun removeShadows(directory: File) {
        val origins = skikoOrigins.sourceJson()["files"].sourceObject()
        for ((relative, origin) in origins) {
            val maintained = repository.resolve(sourceRelativePath(relative))
            check(maintained.isFile) { "Missing maintained Skiko source: $relative" }
            checkedSourcePath(directory, directory.resolve(sourceRelativePath(origin as String))).delete()
        }
    }

    private fun prepareSdl(generation: File, archive: UpstreamSourceInputs.Archive, metadata: SourceObject) {
        val destination = sdlSourceDirectory()
        val record = generation.resolve("sdl/files.json")
        val patch = patches.entry("sdl")
        val identity = mapOf("sourceSha256" to metadata["source"].sourceObject()["sha256"], "patch" to patch, "build" to metadata["build"])
        if (workspace.reusable(destination, record, identity)) return
        stage(".sdl-") { staging ->
            SourceArchive.extract(archive.file, staging, true)
            check(staging.resolve("include/SDL3/SDL.h").isFile && staging.resolve("LICENSE.txt").isFile) { "SDL headers/license are missing" }
            check(metadata["build"].sourceObject()["dynamicApi"] == false) { "The static Compose SDL profile requires direct API calls" }
            NativeSdlSource.disableDynamicApi(staging)
            patches.apply(staging, patch)
            workspace.synchronize(staging, destination, record, identity)
        }
    }

    private fun skiaHostKey(): String {
        val os = System.getProperty("os.name").lowercase()
        val arch = System.getProperty("os.arch").lowercase()
        return when {
            os.startsWith("windows") && arch in setOf("amd64", "x86_64") -> "windows-Release-x64"
            os.startsWith("linux") && arch in setOf("amd64", "x86_64") -> "linux-Release-x64"
            os.startsWith("mac") && arch in setOf("arm64", "aarch64") -> "macos-Release-arm64"
            else -> error("Unsupported desktop Native host: $os/$arch")
        }
    }
}
