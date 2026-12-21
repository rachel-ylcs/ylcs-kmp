import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.file.Files
import java.security.MessageDigest
import java.time.Duration
import java.util.Properties
import javax.inject.Inject
import love.yinlin.repository.openharmony.PrepareHarmonyComposeMavenSources
import love.yinlin.repository.openharmony.PrepareHarmonySkikoSources
import love.yinlin.repository.openharmony.registerHarmonyGradle
import love.yinlin.repository.upstream.UpstreamSources
import org.gradle.process.ExecOperations

plugins {
    idea
    id("ylcs.open-harmony")
}

idea.module {
    excludeDirs.addAll(files("build", ".gradle", ".kotlin").files)
}

val sdk = gradle.extensions.extraProperties.let {
    if (it.has("rachel.harmony.nativeSdk")) file(it.get("rachel.harmony.nativeSdk") as String) else null
}
val workspace = gradle.extensions.extraProperties.get("rachel.harmony.workspace") as File
val harmonyVendor = gradle.extensions.extraProperties.get("rachel.harmony.vendor") as File
val repositoryRoot = rootDir.parentFile
val adaptationRoot = repositoryRoot.resolve("ylcs-adaptation")
val upstream = UpstreamSources.directory(repositoryRoot)
val dist = workspace.resolve("dist")
val windows = System.getProperty("os.name").startsWith("Windows", ignoreCase = true)
val exe = if (windows) ".exe" else ""
val konanData = gradle.extensions.extraProperties.get("rachel.harmony.konanData") as File
val offline = gradle.startParameter.isOffline

if (sdk != null) {
    fun adaptationPatch(module: String, name: String) = adaptationRoot.resolve("$module/patch/harmony/$name.patch")
    val extras = gradle.extensions.extraProperties
    @Suppress("UNCHECKED_CAST")
    val androidx = extras.get("rachel.harmony.androidx") as Map<String, String>
    val mirror = extras.get("rachel.harmony.mirror") as? String
    repositories {
        mirror?.let { maven("$it/google") }
        google()
    }
    fun prepareKotlinx(key: String, repo: String, trees: List<String>, tagPrefix: String = "", sourcePatch: File? = null) =
        tasks.register<PrepareGitSources>("prepare${key.replaceFirstChar(Char::uppercaseChar)}") {
            val version = extras.get("rachel.harmony.$key") as String
            repository.set("Kotlin/$repo")
            tag.set("$tagPrefix$version")
            sourceTrees.set(trees)
            sourcePatch?.let { patch.fileValue(it) }
            destination.fileValue(harmonyVendor.resolve("kotlinx-sources/$key-$version"))
            repositoryDirectory.fileValue(repositoryRoot)
            offlineMode.set(offline)
        }
    val prepareAtomicfu = prepareKotlinx("atomicfu", "kotlinx-atomicfu", listOf("atomicfu"), sourcePatch = adaptationPatch("org.jetbrains.kotlinx.atomicfu", "atomicfu-ohos-arm64"))
    val prepareCoroutines = prepareKotlinx("coroutines", "kotlinx.coroutines", listOf("kotlinx-coroutines-core", "kotlinx-coroutines-test"), sourcePatch = adaptationPatch("org.jetbrains.kotlinx.kotlinx-coroutines-core", "coroutines-kotlin"))
    val prepareIo = prepareKotlinx("io", "kotlinx-io", listOf("core", "bytestring"), sourcePatch = adaptationPatch("org.jetbrains.kotlinx.kotlinx-io-core", "io-ohos-arm64"))
    val prepareSerialization = prepareKotlinx("serialization", "kotlinx.serialization", listOf("core", "formats/json", "formats/json-io"), "v")
    val prepareDatetime = prepareKotlinx("datetime", "kotlinx-datetime", listOf("core"), "v", adaptationPatch("org.jetbrains.kotlinx.kotlinx-datetime", "datetime-ohos-arm64"))
    val prepareKotlinxSources = tasks.register("prepareKotlinxSources") {
        group = "open harmony"
        description = "Prepare catalog-selected kotlinx libraries for ohosArm64"
        dependsOn(prepareAtomicfu, prepareCoroutines, prepareIo, prepareSerialization, prepareDatetime)
    }
    val ktorVersion = extras.get("rachel.harmony.ktor") as String
    @Suppress("UNCHECKED_CAST")
    val ktorModules = extras.get("rachel.harmony.ktorModules") as List<String>
    val prepareKtor = tasks.register<PrepareGitSources>("prepareKtor") {
        group = "open harmony"
        description = "Prepare the catalog-selected Ktor release sources for ohosArm64"
        repository.set("ktorio/ktor")
        tag.set(ktorVersion)
        sourceTrees.set(ktorModules)
        excludedSources.set(listOf(
            "ktor-utils/posix/src/io/ktor/util/ContentEncodersNative.kt",
            "ktor-network/ktor-network-tls/nonJvm/src/io/ktor/network/tls/TLSClientSession.nonJvm.kt",
            "ktor-network/ktor-network-tls/nonJvm/src/io/ktor/network/tls/TLSConfig.nonJvm.kt",
            "ktor-network/ktor-network-tls/nonJvm/src/io/ktor/network/tls/TLSConfigBuilder.nonJvm.kt",
        ))
        patch.fileValue(adaptationPatch("io.ktor.ktor-utils", "ktor-ohos-arm64"))
        destination.fileValue(harmonyVendor.resolve("ktor-sources/$ktorVersion"))
        repositoryDirectory.fileValue(repositoryRoot)
        offlineMode.set(offline)
    }
    val androidxSources = androidx.map { (coordinate, version) ->
        val artifact = coordinate.substringAfter(':')
        val source = dependencies.create("${coordinate}-linuxx64:$version:sources@jar")
        val archive = configurations.detachedConfiguration(source).apply { isTransitive = false }
        val output = layout.projectDirectory.dir(harmonyVendor.resolve("androidx-sources/$artifact-$version").absolutePath)
        val suffix = artifact.split('-').joinToString("") { it.replaceFirstChar(Char::uppercaseChar) }
        val sourceJar = upstream.resolve("maven/${coordinate.substringBefore(':').replace('.', '/')}/$artifact-linuxx64/sources.jar")
        val cache = tasks.register<Sync>("cacheAndroidx${suffix}Sources") {
            from(archive) { rename { "sources.jar" } }
            into(sourceJar.parentFile)
        }
        tasks.register<Sync>("prepareAndroidx$suffix") {
            dependsOn(cache)
            inputs.file(sourceJar)
            from({ zipTree(sourceJar) })
            if (artifact == "runtime-saveable") {
                // The selected Compose sources still use the pre-RC SavedStateContainer name.
                filesMatching("commonMain/androidx/compose/runtime/saveable/SaveableStateRegistry.kt") {
                    filter { line: String -> line.replace("container.getOrPutSavedStateValue(", "container.getOrPut(") }
                }
            }
            into(output)
            doLast {
                check(output.dir("commonMain").asFile.isDirectory) { "Missing Kotlin sources in $coordinate:$version" }
                output.file(".prepared").asFile.writeText("$coordinate:$version\n")
            }
        }
    }
    val prepareAndroidxSources = tasks.register("prepareAndroidxSources") {
        group = "open harmony"
        description = "Prepare the catalog-selected AndroidX release sources for ohosArm64"
        dependsOn(androidxSources)
    }
    val prepareToolchain = tasks.named("prepareToolchain")
    val cmp = extras.get("rachel.harmony.cmp") as String
    val composeResourcesTree = "components/resources/library"
    val prepareComposeResources = tasks.register<PrepareGitSources>("prepareComposeResources") {
        group = "open harmony"
        description = "Prepare the catalog-selected Compose Resources sources for ohosArm64"
        repository.set("JetBrains/compose-multiplatform")
        tag.set("v$cmp")
        sparsePaths.set(listOf(composeResourcesTree))
        sourceTrees.set(listOf(composeResourcesTree, "LICENSE.txt"))
        excludedSources.set(listOf(
            "$composeResourcesTree/src/nativeMain/kotlin/org/jetbrains/compose/resources/ResourceLock.native.kt",
            "$composeResourcesTree/src/nativeMain/kotlin/org/jetbrains/compose/resources/vector/xmldom/DomXmlParser.kt",
        ))
        destination.fileValue(harmonyVendor.resolve("compose-resources-sources/$cmp"))
        repositoryDirectory.fileValue(repositoryRoot)
        offlineMode.set(offline)
    }
    @Suppress("UNCHECKED_CAST")
    val composeModules = extras.get("rachel.harmony.composeModules") as Map<String, String>
    val composeTrees = composeModules.map { (name, family) -> "compose/$family/$name" }
    val prepareComposeUi = tasks.register<PrepareGitSources>("prepareComposeUi") {
        group = "open harmony"
        description = "Prepare the catalog-selected Compose sources for ohosArm64"
        repository.set("JetBrains/compose-multiplatform-core")
        tag.set("v$cmp")
        sparsePaths.set(composeTrees)
        sourceTrees.set(composeTrees + "LICENSE.txt")
        patch.fileValue(adaptationPatch("org.jetbrains.compose.ui.ui", "compose-ui-ohos-arm64"))
        destination.fileValue(harmonyVendor.resolve("compose-ui-sources/$cmp"))
        repositoryDirectory.fileValue(repositoryRoot)
        offlineMode.set(offline)
    }
    @Suppress("UNCHECKED_CAST")
    val composeMavenModules = extras.get("rachel.harmony.composeMavenModules") as Map<String, Pair<String, String>>
    val composeMavenSources = composeMavenModules.map { (name, upstream) ->
        val (groupId, release) = upstream
        val taskSuffix = name.split('-').joinToString("") { it.replaceFirstChar(Char::uppercaseChar) }
        tasks.register<PrepareHarmonyComposeMavenSources>("prepareCompose$taskSuffix") {
            group = "open harmony"
            description = "Prepare the catalog-selected $name release sources for ohosArm64"
            repositoryDirectory.fileValue(repositoryRoot)
            offlineMode.set(offline)
            upstreamGroup.set(groupId)
            module.set(name)
            version.set(release)
            if (name == "adaptive-navigation3") patch.fileValue(adaptationPatch("org.jetbrains.compose.material3.adaptive.adaptive-navigation3", "adaptive-navigation3-ohos-arm64"))
            destination.fileValue(harmonyVendor.resolve("compose-maven-sources/$release/$name"))
        }
    }
    val prepareComposeMaterialSources = tasks.register("prepareComposeMaterialSources") {
        group = "open harmony"
        description = "Prepare Material, Material 3 and adaptive navigation release sources for ohosArm64"
        dependsOn(composeMavenSources)
    }
    val skikoVersion = extras.get("rachel.harmony.skiko") as String
    val skikoSources = harmonyVendor.resolve("skiko-sources/$skikoVersion")
    val prepareSkikoSources = tasks.register<PrepareHarmonySkikoSources>("prepareSkikoSources") {
        group = "open harmony"
        description = "Prepare the catalog-selected Skiko release for ohosArm64"
        version.set(skikoVersion)
        repositoryDirectory.fileValue(repositoryRoot)
        patch.fileValue(adaptationPatch("org.jetbrains.skiko.skiko", "skiko-ohos-arm64"))
        destination.fileValue(skikoSources)
        offlineMode.set(offline)
    }
    val skikoAdaptation = adaptationRoot.resolve("org.jetbrains.skiko.skiko")
    val vulkanWindowSource = skikoAdaptation.resolve("src/linuxMain/cpp/LinuxVulkanWindow.cc")
    val skiaBuilder = file("gradle/ports/build_skia.py")
    val skikoBuild = layout.buildDirectory.dir("skia/$skikoVersion").get().asFile
    val buildSkiko = tasks.register<Exec>("buildSkiko") {
        group = "open harmony"
        description = "Cross-compile the Skia release and Skiko bindings for OpenHarmony ARM64"
        dependsOn(prepareSkikoSources)
        if (sdk == file(extras.get("rachel.harmony.managedSdk") as String)) dependsOn("installNativeSdk")
        inputs.property("host", "${System.getProperty("os.name")}/${System.getProperty("os.arch")}")
        inputs.dir(skikoSources).withPathSensitivity(PathSensitivity.RELATIVE)
        inputs.dir(skikoAdaptation.resolve("src/harmonyMain/cpp")).withPathSensitivity(PathSensitivity.RELATIVE)
        inputs.file(vulkanWindowSource).withPathSensitivity(PathSensitivity.NONE)
        inputs.file(skiaBuilder).withPathSensitivity(PathSensitivity.NONE)
        inputs.file(sdk.resolve("oh-uni-package.json")).withPathSensitivity(PathSensitivity.NONE)
        outputs.file(skikoBuild.resolve("librachel_skiko.a"))
        outputs.file(skikoBuild.resolve("librachel_skottie.a"))
        outputs.cacheIf("Skia and Skiko sources are pinned and only the final ARM64 archive is cached") { true }
        val python = extras.get("rachel.harmony.python") as File
        commandLine(python, skiaBuilder, skikoSources.resolve("skiko"), skikoAdaptation,
            upstream.resolve("skia"), sdk, skikoBuild, vulkanWindowSource, gradle.startParameter.maxWorkerCount)
        if (offline) args("--offline")
    }
    val mbedtlsVersion = extras.get("rachel.harmony.mbedtls") as String
    val mbedtlsTag = "mbedtls-$mbedtlsVersion"
    val mbedtlsAsset = "$mbedtlsTag.tar.bz2"
    val mbedtlsArchive = upstream.resolve("mbedtls/mbedtls.tar.bz2")
    val mbedtlsDigest = mbedtlsArchive.parentFile.resolve("${mbedtlsArchive.name}.sha256")
    val mbedtlsSources = harmonyVendor.resolve("mbedtls-sources/$mbedtlsVersion")
    val prepareMbedTlsSources = tasks.register("prepareMbedTlsSources") {
        inputs.property("version", mbedtlsVersion)
        outputs.dir(mbedtlsSources)
        doLast {
            fun download(url: String): ByteArray {
                check(!offline) { "Mbed TLS $mbedtlsVersion is missing or invalid. Rerun without --offline." }
                return HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(30))
                    .followRedirects(HttpClient.Redirect.NORMAL).build().use { client ->
                        val request = HttpRequest.newBuilder(URI(url)).timeout(Duration.ofMinutes(5)).build()
                        val response = client.send(request, HttpResponse.BodyHandlers.ofByteArray())
                        check(response.statusCode() == 200) { "Cannot retrieve $url (HTTP ${response.statusCode()})" }
                        response.body()
                    }
            }
            val saved = mbedtlsDigest.takeIf(File::isFile)?.readText()?.trim()?.split(' ')
            val release = "https://github.com/Mbed-TLS/mbedtls/releases/download/$mbedtlsTag"
            val digest = if (saved?.size == 2 && saved[0] == mbedtlsVersion) saved[1] else {
                download("$release/$mbedtlsTag-sha256sum.txt").decodeToString().lineSequence()
                    .map { it.trim().split(Regex("\\s+"), limit = 2) }
                    .single { it.size == 2 && it[1].removePrefix("*") == mbedtlsAsset }[0]
            }
            check(digest.matches(Regex("[a-fA-F0-9]{64}"))) { "Missing Mbed TLS SHA-256 for $mbedtlsTag" }
            fun verified(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes)
                .joinToString("") { "%02x".format(it) }.equals(digest, ignoreCase = true)
            if (!mbedtlsArchive.isFile || !verified(mbedtlsArchive.readBytes())) {
                val bytes = download("$release/$mbedtlsAsset")
                check(verified(bytes)) { "SHA-256 mismatch for $mbedtlsAsset" }
                mbedtlsArchive.parentFile.mkdirs()
                mbedtlsArchive.writeBytes(bytes)
            }
            mbedtlsDigest.writeText("$mbedtlsVersion $digest\n")
            sync {
                from(tarTree(resources.bzip2(mbedtlsArchive)))
                into(mbedtlsSources)
            }
        }
    }
    val tlsSource = adaptationRoot.resolve("org.jetbrains.kotlin.kotlin-native-platform/src/harmonyMain/tls")
    val tlsBuild = layout.buildDirectory.dir("mbedtls-$mbedtlsVersion").get().asFile
    val tlsArchives = tlsBuild.resolve("mbedtls/library")
    val cmake = sdk.resolve("build-tools/cmake/bin/cmake$exe")
    val buildMbedTls = tasks.register<Exec>("buildMbedTls") {
        dependsOn(prepareToolchain, prepareMbedTlsSources)
        inputs.dir(tlsSource)
        inputs.dir(mbedtlsSources)
        inputs.file(sdk.resolve("oh-uni-package.json"))
        outputs.files(tlsBuild.resolve("librachel_tls.a"), tlsArchives.resolve("libmbedtls.a"),
            tlsArchives.resolve("libmbedx509.a"), tlsArchives.resolve("libtfpsacrypto.a"))
        commandLine(cmake, "--build", tlsBuild, "--parallel", gradle.startParameter.maxWorkerCount.toString())
        doFirst {
            val configure = providers.exec {
                isIgnoreExitValue = true
                commandLine(cmake, "--fresh", "-S", tlsSource, "-B", tlsBuild, "-G", "Ninja",
                    "-DCMAKE_TOOLCHAIN_FILE=${sdk.resolve("build/cmake/ohos.toolchain.cmake").invariantSeparatorsPath}",
                    "-DCMAKE_MAKE_PROGRAM=${sdk.resolve("build-tools/cmake/bin/ninja$exe").invariantSeparatorsPath}",
                    "-DMBEDTLS_SOURCE_DIR=${mbedtlsSources.resolve(mbedtlsTag).invariantSeparatorsPath}",
                    "-DCMAKE_C_FLAGS=-Qunused-arguments", "-DCMAKE_BUILD_TYPE=Release", "-DOHOS_ARCH=arm64-v8a")
            }
            check(configure.result.get().exitValue == 0) {
                "Mbed TLS CMake configuration failed:\n${configure.standardOutput.asText.get()}\n${configure.standardError.asText.get()}"
            }
        }
    }
    @Suppress("UNCHECKED_CAST")
    val platformNames = extras.get("rachel.harmony.platformLibraries") as List<String>
    val installPlatformLibraries = platformNames.associateWith { binding ->
        val packageName = "platform.harmony.$binding"
        val libraryName = "org.jetbrains.kotlin.native.$packageName"
        val suffix = binding.replaceFirstChar(Char::uppercaseChar)
        val definition = adaptationRoot.resolve("org.jetbrains.kotlin.kotlin-native-platform/src/harmonyMain/cinterop/$binding.def")
        val stagedLibrary = layout.buildDirectory.dir("platform-libraries/$libraryName").get().asFile
        val generateBindings = tasks.register<JavaExec>("generate${suffix}Bindings") {
            group = "open harmony"
            description = "Build the $packageName cinterop library for ohosArm64"
            dependsOn(prepareToolchain)
            classpath(files(dist.resolve("konan/lib/kotlin-native-compiler-embeddable.jar")))
            mainClass.set("org.jetbrains.kotlin.cli.utilities.MainKt")
            jvmArgs("--enable-native-access=ALL-UNNAMED", "-Dkonan.home=$dist")
            maxHeapSize = "768m"
            environment("OHOS_NATIVE_SDK", sdk.invariantSeparatorsPath)
            environment("KONAN_DATA_DIR", konanData.absolutePath)
            environment("LIBCLANG_DISABLE_CRASH_RECOVERY", "1")
            args("cinterop", "-target", "ohos_arm64", "-def", definition, "-no-default-libs", "-nopack", "-o", stagedLibrary)
            if (binding == "tls") {
                dependsOn(buildMbedTls)
                inputs.files(buildMbedTls)
                inputs.file(tlsSource.resolve("rachel_tls.h"))
                args("-compiler-option", "-I${tlsSource.invariantSeparatorsPath}", "-libraryPath", tlsBuild, "-libraryPath", tlsArchives)
            }
            inputs.file(definition)
            inputs.file(sdk.resolve("oh-uni-package.json"))
            inputs.dir(sdk.resolve("sysroot/usr/include"))
            outputs.dir(stagedLibrary)
            doLast {
                val manifest = Properties().apply { stagedLibrary.resolve("default/manifest").inputStream().use(::load) }
                check(manifest.getProperty("native_targets") == "ohos_arm64" && manifest.getProperty("package") == packageName) {
                    "Expected an ohos_arm64 cinterop KLIB for $packageName"
                }
            }
        }
        tasks.register<Sync>("install${suffix}Bindings") {
            dependsOn(generateBindings)
            from(stagedLibrary)
            into(dist.resolve("klib/platform/ohos_arm64/$libraryName"))
        }
    }
    val preparePlatformLibraries = tasks.register("preparePlatformLibraries") {
        group = "open harmony"
        description = "Install the generated platform bindings in the ARM64 compiler distribution"
        dependsOn(installPlatformLibraries.values)
    }
    fun upstreamReport(): String {
        val nativeWorkspace = if (extras.get("rachel.native.compose") as Boolean) UpstreamSources.nativeComposeDirectory(repositoryRoot) else null
        return UpstreamSources.report(repositoryRoot, nativeWorkspace, workspace)
    }
    val prepareMaintenanceSources = tasks.register("prepareMaintenanceSources") {
        group = "open harmony"
        description = "Synchronize upstream sources and bindings for maintenance verification"
        dependsOn(installPlatformLibraries.filterKeys { it != "tls" }.values, prepareKotlinxSources, prepareAndroidxSources,
            prepareComposeUi, prepareComposeResources, prepareComposeMaterialSources, prepareSkikoSources)
        doLast { logger.lifecycle(upstreamReport()) }
    }
    val prepareComposeRuntime = tasks.register("prepareComposeRuntime") {
        group = "open harmony"
        description = "Prepare the ARM64 Compose application inputs and Skiko archive"
        dependsOn(prepareMaintenanceSources, buildSkiko)
    }
    val sourceIdentity = extras.get("rachel.harmony.sourceIdentity") as String
    fun markReady(name: String) {
        val staging = Files.createTempFile(workspace.toPath(), "$name-", ".tmp")
        try {
            Files.writeString(staging, sourceIdentity)
            Files.move(staging, workspace.resolve(name).toPath(), java.nio.file.StandardCopyOption.ATOMIC_MOVE, java.nio.file.StandardCopyOption.REPLACE_EXISTING)
        }
        finally { Files.deleteIfExists(staging) }
    }
    val syncUpstream = tasks.register("syncUpstream") {
        group = "open harmony"
        description = "Prepare the toolchain, platform bindings and upstream sources for Gradle import"
        dependsOn(preparePlatformLibraries, prepareKotlinxSources, prepareAndroidxSources, prepareKtor,
            prepareSkikoSources, prepareComposeUi, prepareComposeResources, prepareComposeMaterialSources)
        doLast {
            markReady(".sources-ready")
            logger.lifecycle(upstreamReport())
        }
    }
    tasks.register("prepareIdeInputs") {
        group = "open harmony"
        description = "Prepare sources, toolchain and Skiko cinterop archives for IDEA import"
        dependsOn(syncUpstream, buildSkiko)
        doLast { markReady(".ide-inputs-ready") }
    }
    registerHarmonyGradle("stageHarmonyRelease", repositoryRoot, file("workspace"),
        "-Prachel.adaptation.publish=true", "publishPortsToReleaseRepository") {
        group = "publishing"
        description = "Stage all OpenHarmony library KARs in the local release repository"
        dependsOn(syncUpstream, buildSkiko)
    }
    registerHarmonyGradle("generateHarmonyDokka", repositoryRoot, repositoryRoot.resolve("gradle/harmony"),
        "-Prachel.dokka=true", ":dokkaGeneratePublicationHtml") {
        group = "documentation"
        description = "Generate the OpenHarmony sections of the Rachel API reference"
        dependsOn(syncUpstream, buildSkiko)
    }
}

abstract class PrepareGitSources @Inject constructor(
    private val archives: ArchiveOperations,
    private val files: FileSystemOperations
) : DefaultTask() {
    @get:Input abstract val repository: Property<String>
    @get:Input abstract val tag: Property<String>
    @get:Input abstract val sourceTrees: ListProperty<String>
    @get:Input abstract val sparsePaths: ListProperty<String>
    @get:Input abstract val excludedSources: ListProperty<String>
    @get:InputFile @get:Optional @get:PathSensitive(PathSensitivity.NONE) abstract val patch: RegularFileProperty
    @get:Internal abstract val repositoryDirectory: DirectoryProperty
    @get:Internal abstract val offlineMode: Property<Boolean>
    @get:OutputDirectory abstract val destination: DirectoryProperty

    init {
        sparsePaths.convention(emptyList())
        excludedSources.convention(emptyList())
    }

    @TaskAction
    fun prepare() {
        val slug = repository.get()
        val version = tag.get()
        val checkout = UpstreamSources.checkoutSelected(repositoryDirectory.get().asFile, slug, version, offlineMode.get(), sparsePaths.get())
        fun git(vararg args: String, workTree: File = checkout): String = UpstreamSources.git(workTree, *args)
        val ref = "refs/tags/$version^{commit}"
        val commit = git("rev-parse", "--verify", ref)
        val archive = temporaryDir.resolve("upstream.zip")
        git("archive", "--format=zip", "-1", "--output=${archive.absolutePath}", commit, *sourceTrees.get().toTypedArray())
        val marker = destination.file(".prepared").get().asFile
        if (!patch.isPresent) {
            Files.deleteIfExists(marker.toPath())
            files.sync {
                from(archives.zipTree(archive)) { exclude(excludedSources.get()) }
                into(destination)
            }
            marker.writeText("$commit\n")
            return
        }
        val source = temporaryDir.resolve("source")
        files.sync {
            from(archives.zipTree(archive))
            into(source)
        }
        patch.orNull?.asFile?.let {
            git("--git-dir=${checkout.resolve(".git").absolutePath}", "--work-tree=${source.absolutePath}", "apply", it.absolutePath, workTree = source)
        }
        Files.deleteIfExists(marker.toPath())
        files.sync {
            from(source) { exclude(excludedSources.get()) }
            into(destination)
        }
        marker.writeText("$commit\n")
    }
}
