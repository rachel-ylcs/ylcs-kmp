import java.io.ByteArrayOutputStream
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.file.Files
import java.security.MessageDigest
import java.time.Duration
import java.time.Instant
import java.util.Properties
import javax.inject.Inject
import javax.imageio.ImageIO
import love.yinlin.repository.openharmony.BuildHarmonyHap
import love.yinlin.repository.openharmony.HarmonyEmulatorSigning
import love.yinlin.repository.openharmony.PrepareHarmonyComposeMavenSources
import love.yinlin.repository.openharmony.PrepareHarmonySkikoSources
import love.yinlin.repository.openharmony.VerifyHarmonyApp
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
            into(output)
            if (artifact == "collection") {
                filesMatching(listOf(
                    "unixMain/androidx/collection/internal/LockImpl.unix.kt",
                    "linuxMain/androidx/collection/internal/Lock.linux.kt"
                )) {
                    filter { line: String -> line.replace("platform.posix.", "platform.harmony.posix.") }
                }
            }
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
            val digest = if (saved?.size == 2 && saved[0] == mbedtlsVersion) saved[1] else {
                val release = groovy.json.JsonSlurper().parseText(download("https://api.github.com/repos/Mbed-TLS/mbedtls/releases/tags/$mbedtlsTag").decodeToString()) as Map<*, *>
                val asset = (release["assets"] as List<*>).filterIsInstance<Map<*, *>>().single { it["name"] == mbedtlsAsset }
                (asset["digest"] as? String).orEmpty().removePrefix("sha256:")
            }
            check(digest.matches(Regex("[a-fA-F0-9]{64}"))) { "Missing Mbed TLS SHA-256 for $mbedtlsTag" }
            fun verified(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes)
                .joinToString("") { "%02x".format(it) }.equals(digest, ignoreCase = true)
            if (!mbedtlsArchive.isFile || !verified(mbedtlsArchive.readBytes())) {
                val bytes = download("https://github.com/Mbed-TLS/mbedtls/releases/download/$mbedtlsTag/$mbedtlsAsset")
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
    val prepareLinkVerification = tasks.register("prepareLinkVerification") {
        group = "verification"
        description = "Prepare the ARM64 Compose application inputs and Skiko archive"
        dependsOn(prepareMaintenanceSources, buildSkiko)
    }
    registerHarmonyGradle("verifyPortCompilation", repositoryRoot, file("verification"), ":kotlinx-io-core:compileKotlinOhosArm64") {
        group = "verification"
        description = "Compile a maintained upstream library through the isolated OpenHarmony build"
        dependsOn(prepareMaintenanceSources)
    }
    val prepareVerification = tasks.register("prepareVerification") {
        group = "open harmony"
        description = "Prepare the toolchain, platform bindings and upstream sources for Gradle import"
        dependsOn(preparePlatformLibraries, prepareKotlinxSources, prepareAndroidxSources, prepareKtor,
            prepareSkikoSources, prepareComposeUi, prepareComposeResources, prepareComposeMaterialSources)
        doLast { logger.lifecycle(upstreamReport()) }
    }
    registerHarmonyGradle("stageHarmonyRelease", repositoryRoot, file("verification"),
        "-Prachel.adaptation.publish=true", "publishPortsToReleaseRepository") {
        group = "publishing"
        description = "Stage all OpenHarmony library KARs in the local release repository"
        dependsOn(prepareVerification, buildSkiko)
    }
    registerHarmonyGradle("stageHarmonyFrameworkFragment", repositoryRoot, file("verification"),
        "-Prachel.adaptation.publish=true", "-Prachel.adaptation.framework.fragment=true",
        ":ylcs-module:core:publishKotlinMultiplatformPublicationToHarmonyFrameworkFragmentRepository",
        "-x", ":ylcs-module:core:dokkaGeneratePublicationHtml") {
        group = "publishing"
        description = "Stage the OpenHarmony contribution to the framework Core KAR"
        dependsOn(prepareMaintenanceSources)
    }
    val compileVerification = tasks.register<Exec>("compileVerification") {
        group = "verification"
        description = "Compile the KMP verification application and its ported libraries and link an ARM64 shared library"
        dependsOn(prepareLinkVerification)
        val args = mutableListOf<String>()
        if (!windows) args.add("bash")
        args.add(rootDir.parentFile.resolve(if (windows) "gradlew.bat" else "gradlew").absolutePath)
        args.addAll(listOf("-p", file("verification").absolutePath, "--no-daemon", "--console=plain",
            "--max-workers=${gradle.startParameter.maxWorkerCount}", ":application:linkDebugSharedOhosArm64",
            ":application:prepareHarmonyHapResources"))
        if (offline) args.add("--offline")
        if (gradle.startParameter.isBuildCacheEnabled) args.add("--build-cache")
        commandLine(args)
    }
    val library = layout.buildDirectory.file("verification/application/bin/ohosArm64/debugShared/librachel_ohos_probe.so")
    val verifyArm64Link = tasks.register<Exec>("verifyArm64Link") {
        group = "verification"
        description = "Verify the Gradle-linked AArch64 ELF and its system dependencies"
        dependsOn(compileVerification)
        inputs.file(library)
        val result = ByteArrayOutputStream()
        standardOutput = result
        commandLine(sdk.resolve("llvm/bin/llvm-readobj$exe"), "--file-header", "--dyn-symbols", "--needed-libs", library.get().asFile)
        doLast {
            val elf = result.toString(Charsets.UTF_8)
            val symbols = elf.split("  Symbol {")
            val probe = symbols.singleOrNull { Regex("""Name:\s+rachel_ohos_probe\b""").containsMatchIn(it) }
            val skiko = symbols.singleOrNull { Regex("""Name:\s+rachel_ohos_draw_skiko\b""").containsMatchIn(it) }
            val getpid = symbols.singleOrNull { Regex("""Name:\s+getpid\b""").containsMatchIn(it) }
            val libraries = elf.lineSequence().map(String::trim).toSet()
            check("SharedObject" in elf && "EM_AARCH64" in elf &&
                probe?.contains("Section: .text") == true && skiko?.contains("Section: .text") == true &&
                getpid?.contains("Section: Undefined") == true &&
                libraries.containsAll(setOf("libc.so", "libc++_shared.so", "libnative_window.so", "libnative_window_manager.so",
                    "libEGL.so", "librawfile.z.so", "libohresmgr.so", "libpasteboard.so", "libudmf.so", "libohinputmethod.so"))) {
                "Expected an AArch64 shared library exporting the Kotlin and Skiko probes with the OpenHarmony system dependencies"
            }
            logger.lifecycle("Verified the Gradle-linked ARM64 ELF, probe exports, and OpenHarmony system dependencies.")
        }
    }
    val hap = layout.buildDirectory.file("hap/rachel-ohos-probe-arm64-unsigned.hap")
    val assembleHap = tasks.register<BuildHarmonyHap>("assembleHap") {
        group = "build"
        description = "Package the Gradle-linked Kotlin/Native library into the ARM64 verification HAP"
        dependsOn(verifyArm64Link)
        nativeLibrary.set(library)
        nativeHeader.fileProvider(library.map { it.asFile.resolveSibling("librachel_ohos_probe_api.h") })
        sources.set(layout.projectDirectory.dir("smoke/hap"))
        composeResources.set(layout.buildDirectory.dir("verification/application/hap-resources"))
        composeAbility.set(layout.projectDirectory.file("adaptation/arkui/ComposeAbility.ets"))
        outputHap.set(hap)
    }

    tasks.register<VerifyHarmonyEmulator>("verifyEmulator") {
        group = "verification"
        description = "Install and run the ARM64 verification HAP on the selected HDC target"
        dependsOn(assembleHap)
        hdc.fileValue(sdk.resolve("../toolchains/hdc$exe").canonicalFile)
        sdkLibraries.fileValue(sdk.resolve("../toolchains/lib").canonicalFile)
        target.set(providers.gradleProperty("harmony.target"))
        inputHap.set(hap)
        signedHap.set(layout.buildDirectory.file("hap/rachel-ohos-probe-arm64-emulator.hap"))
        appManifest.set(layout.projectDirectory.file("smoke/hap/AppScope/app.json5"))
        screenshotDirectory.fileValue(harmonyVendor.resolve("screenshots"))
    }

    val assembleApp = registerHarmonyGradle("assembleHarmonyApp", repositoryRoot, file("verification"),
        ":harmony-app-feature:verifyHarmonyDependencyRouting", ":harmony-app-feature:compileKotlinJvm", ":harmony-app:assembleHarmonyHap") {
        group = "build"
        description = "Build the repository's OpenHarmony ARM64 application"
        dependsOn(prepareLinkVerification)
        environment("OHOS_NATIVE_SDK", sdk.absolutePath)
    }
    tasks.register<VerifyHarmonyApp>("verifyHarmonyApp") {
        group = "verification"
        description = "Sign, run and capture the repository's application on an ARM64 emulator"
        dependsOn(assembleApp)
        hdc.fileValue(sdk.resolve("../toolchains/hdc$exe").canonicalFile)
        sdkLibraries.fileValue(sdk.resolve("../toolchains/lib").canonicalFile)
        target.set(providers.gradleProperty("harmony.target"))
        inputHap.set(layout.buildDirectory.file("verification/harmony-app/hap/harmony-app-unsigned.hap"))
        signedHap.set(layout.buildDirectory.file("harmony-app/harmony-app-emulator.hap"))
        appManifest.fileValue(repositoryRoot.resolve("ylcs-app/harmony-app/hap/AppScope/app.json5"))
        screenshotDirectory.fileValue(harmonyVendor.resolve("screenshots"))
    }
}

abstract class VerifyHarmonyEmulator @Inject constructor(private val process: ExecOperations) : DefaultTask() {
    @get:InputFile abstract val hdc: RegularFileProperty
    @get:Internal abstract val sdkLibraries: DirectoryProperty
    @get:Input abstract val target: Property<String>
    @get:InputFile abstract val inputHap: RegularFileProperty
    @get:Internal abstract val signedHap: RegularFileProperty
    @get:InputFile abstract val appManifest: RegularFileProperty
    @get:Internal abstract val screenshotDirectory: DirectoryProperty

    @TaskAction
    fun verify() {
        val device = target.get()
        fun remote(vararg args: String): String {
            val result = ByteArrayOutputStream()
            process.exec {
                commandLine(listOf(hdc.get().asFile.absolutePath, "-t", device) + args)
                standardOutput = result
            }
            return result.toString(Charsets.UTF_8).trim()
        }

        check(remote("shell", "uname", "-m") in setOf("aarch64", "arm64")) {
            "Select an ARM64 OpenHarmony emulator with -Pharmony.target"
        }
        val udid = checkNotNull(Regex("""\b[0-9a-fA-F]{64}\b""").find(remote("shell", "bm", "get", "--udid"))) {
            "The emulator did not return a valid UDID"
        }.value
        val manifest = groovy.json.JsonSlurper().parse(appManifest.get().asFile) as Map<*, *>
        val bundle = (manifest["app"] as Map<*, *>)["bundleName"] as String
        HarmonyEmulatorSigning.sign(process, sdkLibraries.get().asFile, bundle, udid, inputHap.get().asFile, signedHap.get().asFile)
        val install = remote("install", "-r", signedHap.get().asFile.absolutePath)
        check("install bundle successfully" in install) { install }
        remote("shell", "aa", "force-stop", bundle)
        val start = remote("shell", "aa", "start", "-a", "EntryAbility", "-b", bundle, "-m", "entry")
        check("start ability successfully" in start) { start }

        val deadline = System.nanoTime() + 120_000_000_000
        var tappedPid: String? = null
        var backSentPid: String? = null
        var pasteClick: String? = null
        do {
            val pid = remote("shell", "pidof", bundle)
            if (pid.toIntOrNull()?.let { it > 0 } == true) {
                val logs = remote("shell", "hilog", "-x", "-T", "RachelOhosProbe")
                val failure = logs.lineSequence().lastOrNull { "FAIL pid=$pid " in it }
                if (failure != null) error(failure.trim())
                val pass = logs.lineSequence().lastOrNull { "PASS cinterop getpid=$pid process.pid=$pid skiko=OK resources=OK" in it }
                val ability = logs.lineSequence().lastOrNull { "PASS ability pid=$pid event=foreground" in it }
                val skiko = logs.lineSequence().lastOrNull { "PASS skiko pid=$pid surface=XComponent backend=" in it }
                val materialDate = logs.lineSequence().lastOrNull { "PASS material-date pid=$pid locales=en-US,ar-EG" in it }
                val resources = logs.lineSequence().lastOrNull { "PASS compose-resources pid=$pid strings=OK raster=OK vector=OK font=OK" in it }
                val clipboard = Regex("RESULT harmony-clipboard pid=$pid outcome=(pasted|write-verified-read-denied|existing-clipboard-preserved)")
                    .findAll(logs).lastOrNull()
                val clipboardReady = Regex("PASS harmony-clipboard-ready pid=$pid stage=(snapshot|read)").findAll(logs).lastOrNull()?.value
                val theme = Regex("PASS harmony-theme pid=$pid mode=(light|dark) resources=OK").findAll(logs).lastOrNull()
                val compactAdaptive = logs.lineSequence().lastOrNull { "PASS adaptive-material pid=$pid layout=compact bar=OK panes=1" in it }
                val expandedAdaptive = logs.lineSequence().lastOrNull { "PASS adaptive-material pid=$pid layout=expanded rail=OK panes=2" in it }
                val windowInsets = Regex("PASS harmony-insets pid=$pid navigation=[1-9][0-9]* layout=OK ime=0 route=ready")
                val readyInsets = logs.lineSequence().lastOrNull { windowInsets.containsMatchIn(it) }
                val returnedInsets = logs.lineSequence().lastOrNull {
                    "PASS harmony-insets pid=$pid " in it && " layout=OK ime=0 route=list" in it
                }
                val consumedBack = logs.lineSequence().lastOrNull { "PASS system-back pid=$pid consumed=true" in it }
                val initial = logs.lineSequence().lastOrNull {
                    "PASS compose-ui pid=$pid frame=initial surface=XComponent backend=" in it && " layout=OK foundation=OK vector=OK material=OK" in it
                }
                val updated = logs.lineSequence().lastOrNull {
                    "PASS compose-ui pid=$pid frame=updated surface=XComponent backend=" in it && " layout=OK foundation=OK animation=OK vector=OK material=OK" in it
                }
                if (initial != null && compactAdaptive != null && tappedPid != pid) {
                    clickProbeComponent(bundle, "compose-probe", ::remote)
                    tappedPid = pid
                }
                if (clipboardReady != null && clipboardReady != pasteClick && clipboard == null) {
                    clickProbeComponent(bundle, "clipboard-paste-probe", ::remote)
                    pasteClick = clipboardReady
                }
                if (expandedAdaptive != null && updated != null && readyInsets != null && clipboard != null && tappedPid == pid && backSentPid != pid) {
                    remote("shell", "uitest", "uiInput", "keyEvent", "Back")
                    backSentPid = pid
                }
                if (pass != null && ability != null && skiko != null && materialDate != null && resources != null &&
                    compactAdaptive != null && expandedAdaptive != null && initial != null && updated != null &&
                    readyInsets != null && returnedInsets != null && consumedBack != null && backSentPid == pid && theme != null && clipboard != null) {
                    val backend = Regex("backend=(VULKAN|OPENGL)\\b").find(updated)?.groupValues?.get(1)
                    check(backend != null && (backend == "VULKAN" || "vulkanFallback=" in updated)) {
                        "Expected a Vulkan frame or a documented OpenGL fallback: $updated"
                    }
                    logger.lifecycle(install)
                    logger.lifecycle(start)
                    logger.lifecycle(pass)
                    logger.lifecycle(ability)
                    logger.lifecycle(skiko)
                    logger.lifecycle(materialDate)
                    logger.lifecycle(resources)
                    if (clipboard.groupValues[1] == "pasted") logger.lifecycle(clipboard.value)
                    else logger.warn(clipboard.value)
                    logger.lifecycle(compactAdaptive)
                    logger.lifecycle(expandedAdaptive)
                    logger.lifecycle(initial)
                    logger.lifecycle(updated)
                    logger.lifecycle(readyInsets)
                    logger.lifecycle(consumedBack)
                    logger.lifecycle(returnedInsets)
                    val initialMode = theme.groupValues[1]
                    val switchedMode = if (initialMode == "light") "dark" else "light"
                    logger.lifecycle(theme.value)
                    clickProbeComponent(bundle, "theme-probe", ::remote)
                    logger.lifecycle(awaitProbeTheme(pid, switchedMode, ::remote))
                    clickProbeComponent(bundle, "theme-probe", ::remote)
                    logger.lifecycle(awaitProbeTheme(pid, initialMode, ::remote))
                    verifyImeEditing(bundle, pid, ::remote)
                    runCatching { captureScreenshot(pid, ::remote) }
                        .onSuccess { logger.lifecycle("Emulator screenshot: ${it.absolutePath}") }
                        .onFailure { logger.warn("Emulator verification passed, but the screenshot could not be saved: ${it.message}") }
                    remote("shell", "uitest", "uiInput", "keyEvent", "Back")
                    logger.lifecycle(awaitImeProbe(pid, Regex("ime=0 text=hi"), ::remote).value)
                    verifyHardwareEditing(pid, ::remote)
                    remote("shell", "uitest", "uiInput", "keyEvent", "Back")
                    val fallbackDeadline = System.nanoTime() + 20_000_000_000
                    do {
                        val fallback = remote("shell", "hilog", "-x", "-T", "RachelOhosProbe")
                            .lineSequence().lastOrNull { "PASS system-back pid=$pid consumed=false" in it }
                        if (fallback != null) {
                            logger.lifecycle(fallback)
                            return
                        }
                        Thread.sleep(1000)
                    } while (System.nanoTime() < fallbackDeadline)
                    error("System back after closing the keyboard was not delegated to ArkUI")
                }
            }
            Thread.sleep(1000)
        } while (System.nanoTime() < deadline)
        error("The running probe did not report all library, Compose layout, clipboard, window insets, system back and initial theme checks")
    }

    private fun clickProbeComponent(bundle: String, id: String, remote: (Array<out String>) -> String) {
        val (left, top, right, bottom) = readProbeBounds(bundle, id, remote)
        tap((left + right) / 2, (top + bottom) / 2, remote)
    }

    private fun readProbeBounds(bundle: String, id: String, remote: (Array<out String>) -> String): List<Int> {
        val path = "/data/local/tmp/rachel-compose-probe-layout.json"
        remote(arrayOf("shell", "uitest", "dumpLayout", "-b", bundle, "-p", path))
        val layout = groovy.json.JsonSlurper().parseText(remote(arrayOf("shell", "cat", path))) as Map<*, *>
        val bounds = checkNotNull(probeComponentBounds(layout, id)) { "$id is missing from the emulator layout" }
        val (left, top, right, bottom) = bounds
        check(right > left && bottom > top) { "$id has empty bounds" }
        return bounds
    }

    private fun tap(x: Int, y: Int, remote: (Array<out String>) -> String) {
        remote(arrayOf("shell", "uitest", "uiInput", "click", x.toString(), y.toString()))
    }

    private fun verifyImeEditing(bundle: String, pid: String, remote: (Array<out String>) -> String) {
        val editor = awaitImeProbe(pid, Regex("editor=(\\d+),(\\d+),(\\d+),(\\d+)"), remote)
        val (left, top, right, bottom) = editor.groupValues.drop(1).map(String::toInt)
        val (hostLeft, hostTop, hostRight, hostBottom) = readProbeBounds(bundle, "compose-probe", remote)
        tap(hostLeft + (left + right) / 2, hostTop + (top + bottom) / 2, remote)
        logger.lifecycle(awaitImeProbe(pid, Regex("layout=OK ime=[1-9]\\d*"), remote).value)
        val keyboard = remote(arrayOf("shell", "param", "get", "persist.sys.default_ime"))
        check(hostRight - hostLeft in 780..800 && hostBottom in 476..500 && keyboard.startsWith("com.example.kikakeyboard/")) {
            "The touch typing probe expects the reference 800×500 QEMU image and its Kika keyboard"
        }
        // The reference keyboard window does not expose its keys through UITest's layout tree.
        tap(480, 389, remote) // h
        tap(602, 348, remote) // i
        tap(683, 348, remote) // o
        logger.lifecycle(awaitImeProbe(pid, Regex("ime=[1-9]\\d* text=hio"), remote).value)
        tap(748, 430, remote) // Backspace
        logger.lifecycle(awaitImeProbe(pid, Regex("ime=[1-9]\\d* text=hi"), remote).value)
    }

    private fun verifyHardwareEditing(pid: String, remote: (Array<out String>) -> String) {
        fun key(vararg keys: String) {
            remote(arrayOf("shell", "uitest", "uiInput", "keyEvent", *keys))
        }

        key("2014") // Left
        logger.lifecycle(awaitImeProbe(pid, Regex("modern=1,1 text=hi"), remote).value)
        key("2047", "2014") // Shift + Left
        logger.lifecycle(awaitImeProbe(pid, Regex("modern=(0,1|1,0) text=hi"), remote).value)
        key("2072", "2017") // Ctrl + A
        logger.lifecycle(awaitImeProbe(pid, Regex("modern=0,2 text=hi"), remote).value)
        runCatching { captureScreenshot(pid, remote, "hardware-selection") }
            .onSuccess { logger.lifecycle("Hardware keyboard screenshot: ${it.absolutePath}") }
            .onFailure { logger.warn("Could not save the hardware selection screenshot: ${it.message}") }

        key("2049") // Tab
        logger.lifecycle(awaitImeProbe(pid, Regex("legacy=\\d+,\\d+ text=legacy"), remote).value)
        logger.lifecycle(awaitImeProbe(pid, Regex("legacyIme=[1-9]\\d*"), remote).value)
        key("2072", "2017") // Ctrl + A
        logger.lifecycle(awaitImeProbe(pid, Regex("legacy=0,6 text=legacy"), remote).value)
        tap(480, 389, remote) // The system IME replaces the legacy selection with h.
        logger.lifecycle(awaitImeProbe(pid, Regex("legacy=1,1 text=h"), remote).value)
        key("Back")
        logger.lifecycle(awaitImeProbe(pid, Regex("legacyIme=0"), remote).value)
    }

    private fun awaitImeProbe(pid: String, event: Regex, remote: (Array<out String>) -> String): MatchResult {
        val prefix = "PASS harmony-ime pid=$pid "
        val eventPrefix = "$prefix${event.pattern.substringBefore('=')}="
        val pattern = Regex("$prefix${event.pattern}$")
        val deadline = System.nanoTime() + 30_000_000_000
        do {
            val logs = remote(arrayOf("shell", "hilog", "-x", "-T", "RachelOhosProbe"))
            logs.lineSequence().lastOrNull { "FAIL pid=$pid " in it }?.let { error(it.trim()) }
            val match = logs.lineSequence().lastOrNull { eventPrefix in it }?.let(pattern::find)
            if (match != null) return match
            Thread.sleep(1000)
        } while (System.nanoTime() < deadline)
        error("The Compose text editor did not report ${event.pattern}")
    }

    private fun awaitProbeTheme(pid: String, mode: String, remote: (Array<out String>) -> String): String {
        val deadline = System.nanoTime() + 30_000_000_000
        do {
            val logs = remote(arrayOf("shell", "hilog", "-x", "-T", "RachelOhosProbe"))
            val failure = logs.lineSequence().lastOrNull { "FAIL pid=$pid " in it }
            if (failure != null) error(failure.trim())
            val theme = logs.lineSequence().lastOrNull { "PASS harmony-theme pid=$pid " in it }
            if (theme != null && "mode=$mode resources=OK" in theme) return theme
            Thread.sleep(1000)
        } while (System.nanoTime() < deadline)
        error("The running probe did not present themed resources in $mode mode")
    }

    private fun captureScreenshot(pid: String, remote: (Array<out String>) -> String, scenario: String? = null): File {
        val directory = screenshotDirectory.get().asFile
        Files.createDirectories(directory.toPath())
        val timestamp = Instant.now().toString().replace(':', '-')
        val suffix = scenario?.let { "-$it" }.orEmpty()
        val name = "rachel-ohos-probe-$timestamp-pid-$pid$suffix.png"
        val deviceFile = "/data/local/tmp/$name"
        val screenshot = directory.resolve(name)
        val temporary = File.createTempFile(".rachel-ohos-probe-", ".png", directory)
        try {
            val result = remote(arrayOf("shell", "snapshot_display", "-f", deviceFile, "-t", "png"))
            check("success: snapshot display" in result) { result }
            remote(arrayOf("file", "recv", deviceFile, temporary.absolutePath))
            check(ImageIO.read(temporary) != null) { "The emulator did not return a readable PNG" }
            Files.move(temporary.toPath(), screenshot.toPath())
            return screenshot
        }
        finally {
            Files.deleteIfExists(temporary.toPath())
            runCatching { remote(arrayOf("shell", "rm", "-f", deviceFile)) }
                .onFailure { logger.warn("Could not remove the temporary emulator screenshot: ${it.message}") }
        }
    }

    private fun probeComponentBounds(node: Map<*, *>, id: String): List<Int>? {
        val attributes = node["attributes"] as? Map<*, *>
        if (attributes?.get("id") == id || attributes?.get("key") == id) {
            val bounds = attributes["bounds"] as? String ?: return null
            return Regex("""-?\d+""").findAll(bounds).map { it.value.toInt() }.toList().takeIf { it.size == 4 }
        }
        val children = node["children"] as? List<*> ?: return null
        return children.filterIsInstance<Map<*, *>>().firstNotNullOfOrNull { probeComponentBounds(it, id) }
    }
}

@CacheableTask
abstract class PrepareGitSources @Inject constructor(
    private val archives: ArchiveOperations,
    private val files: FileSystemOperations
) : DefaultTask() {
    @get:Input abstract val repository: Property<String>
    @get:Input abstract val tag: Property<String>
    @get:Input abstract val sourceTrees: ListProperty<String>
    @get:Input abstract val sparsePaths: ListProperty<String>
    @get:InputFile @get:Optional @get:PathSensitive(PathSensitivity.NONE) abstract val patch: RegularFileProperty
    @get:Internal abstract val repositoryDirectory: DirectoryProperty
    @get:Internal abstract val offlineMode: Property<Boolean>
    @get:OutputDirectory abstract val destination: DirectoryProperty

    init {
        sparsePaths.convention(emptyList())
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
                from(archives.zipTree(archive))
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
            from(source)
            into(destination)
        }
        marker.writeText("$commit\n")
    }
}
