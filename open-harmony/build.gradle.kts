import java.io.ByteArrayOutputStream
import java.io.BufferedInputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.SocketException
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.security.MessageDigest
import java.security.KeyStore
import java.time.Duration
import java.util.Properties
import java.util.Base64
import java.util.concurrent.atomic.AtomicReference
import javax.inject.Inject
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLServerSocket
import javax.net.ssl.SSLSocket
import love.yinlin.repository.openharmony.BuildHarmonyHap
import love.yinlin.repository.openharmony.HarmonyEmulatorSigning
import love.yinlin.repository.openharmony.PrepareHarmonySkikoSources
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
val upstream = UpstreamSources.directory(repositoryRoot)
val dist = workspace.resolve("dist")
val windows = System.getProperty("os.name").startsWith("Windows", ignoreCase = true)
val exe = if (windows) ".exe" else ""
val konanData = gradle.extensions.extraProperties.get("rachel.harmony.konanData") as File
val offline = gradle.startParameter.isOffline

if (sdk != null) {
    val extras = gradle.extensions.extraProperties
    @Suppress("UNCHECKED_CAST")
    val androidx = extras.get("rachel.harmony.androidx") as Map<String, String>
    val mirror = extras.get("rachel.harmony.mirror") as? String
    repositories {
        mirror?.let { maven("$it/google") }
        google()
    }
    fun prepareKotlinx(key: String, repo: String, trees: List<String>, tagPrefix: String = "", patchName: String? = null) =
        tasks.register<PrepareGitSources>("prepare${key.replaceFirstChar(Char::uppercaseChar)}") {
            val version = extras.get("rachel.harmony.$key") as String
            repository.set("Kotlin/$repo")
            tag.set("$tagPrefix$version")
            sourceTrees.set(trees)
            patchName?.let { patch.set(layout.projectDirectory.file("upstream/patches/$it.patch")) }
            destination.fileValue(harmonyVendor.resolve("kotlinx-sources/$key-$version"))
            repositoryDirectory.fileValue(repositoryRoot)
            offlineMode.set(offline)
        }
    val prepareAtomicfu = prepareKotlinx("atomicfu", "kotlinx-atomicfu", listOf("atomicfu"), patchName = "atomicfu-ohos-arm64")
    val prepareCoroutines = prepareKotlinx("coroutines", "kotlinx.coroutines", listOf("kotlinx-coroutines-core", "kotlinx-coroutines-test"), patchName = "coroutines-kotlin")
    val prepareIo = prepareKotlinx("io", "kotlinx-io", listOf("core", "bytestring"), patchName = "io-ohos-arm64")
    val prepareSerialization = prepareKotlinx("serialization", "kotlinx.serialization", listOf("core", "formats/json", "formats/json-io"), "v")
    val prepareDatetime = prepareKotlinx("datetime", "kotlinx-datetime", listOf("core"), "v", "datetime-ohos-arm64")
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
        patch.set(layout.projectDirectory.file("upstream/patches/ktor-ohos-arm64.patch"))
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
    @Suppress("UNCHECKED_CAST")
    val composeUiModules = extras.get("rachel.harmony.composeUiModules") as List<String>
    val composeTrees = composeUiModules.map { "compose/ui/$it" }
    val prepareComposeUi = tasks.register<PrepareGitSources>("prepareComposeUi") {
        group = "open harmony"
        description = "Prepare the catalog-selected Compose UI sources for ohosArm64"
        repository.set("JetBrains/compose-multiplatform-core")
        tag.set("v$cmp")
        sparsePaths.set(composeTrees)
        sourceTrees.set(composeTrees + "LICENSE.txt")
        patch.set(layout.projectDirectory.file("upstream/patches/compose-ui-ohos-arm64.patch"))
        destination.fileValue(harmonyVendor.resolve("compose-ui-sources/$cmp"))
        repositoryDirectory.fileValue(repositoryRoot)
        offlineMode.set(offline)
    }
    val skikoVersion = extras.get("rachel.harmony.skiko") as String
    val skikoSources = harmonyVendor.resolve("skiko-sources/$skikoVersion")
    val prepareSkikoSources = tasks.register<PrepareHarmonySkikoSources>("prepareSkikoSources") {
        group = "open harmony"
        description = "Prepare the catalog-selected Skiko release for ohosArm64"
        version.set(skikoVersion)
        repositoryDirectory.fileValue(repositoryRoot)
        patch.set(layout.projectDirectory.file("upstream/patches/skiko-ohos-arm64.patch"))
        destination.fileValue(skikoSources)
        offlineMode.set(offline)
    }
    val skikoAdaptation = file("adaptation/org.jetbrains.skiko_skiko")
    val vulkanWindowSource = repositoryRoot.resolve("native-compose/adaptation/org.jetbrains.skiko_skiko/src/linuxMain/cpp/LinuxVulkanWindow.cc")
    val skikoBuild = layout.buildDirectory.dir("skia/$skikoVersion").get().asFile
    val buildSkiko = tasks.register<Exec>("buildSkiko") {
        group = "open harmony"
        description = "Cross-compile the Skia release and Skiko bindings for OpenHarmony ARM64"
        dependsOn(prepareSkikoSources)
        if (sdk == file(extras.get("rachel.harmony.managedSdk") as String)) dependsOn("installNativeSdk")
        inputs.dir(skikoSources)
        inputs.dir(skikoAdaptation.resolve("src/harmonyMain/cpp"))
        inputs.file(vulkanWindowSource)
        inputs.file(skikoAdaptation.resolve("build_skia.py"))
        inputs.file(sdk.resolve("oh-uni-package.json"))
        outputs.file(skikoBuild.resolve("librachel_skiko.a"))
        val python = extras.get("rachel.harmony.python") as File
        commandLine(python, skikoAdaptation.resolve("build_skia.py"), skikoSources.resolve("skiko"), skikoAdaptation,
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
    val tlsSource = file("adaptation/org.jetbrains.kotlin_kotlin-native-platform/src/harmonyMain/tls")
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
            providers.exec {
                commandLine(cmake, "-S", tlsSource, "-B", tlsBuild, "-G", "Ninja",
                    "-DCMAKE_TOOLCHAIN_FILE=${sdk.resolve("build/cmake/ohos.toolchain.cmake").invariantSeparatorsPath}",
                    "-DCMAKE_MAKE_PROGRAM=${sdk.resolve("build-tools/cmake/bin/ninja$exe").invariantSeparatorsPath}",
                    "-DMBEDTLS_SOURCE_DIR=${mbedtlsSources.resolve(mbedtlsTag).invariantSeparatorsPath}",
                    "-DCMAKE_C_FLAGS=-Qunused-arguments", "-DCMAKE_BUILD_TYPE=Release", "-DOHOS_ARCH=arm64-v8a")
            }.result.get().assertNormalExitValue()
        }
    }
    @Suppress("UNCHECKED_CAST")
    val platformNames = extras.get("rachel.harmony.platformLibraries") as List<String>
    val installPlatformLibraries = platformNames.map { binding ->
        val packageName = "platform.harmony.$binding"
        val libraryName = "org.jetbrains.kotlin.native.$packageName"
        val suffix = binding.replaceFirstChar(Char::uppercaseChar)
        val definition = file("adaptation/org.jetbrains.kotlin_kotlin-native-platform/src/harmonyMain/cinterop/$binding.def")
        val stagedLibrary = layout.buildDirectory.dir("platform-libraries/$libraryName").get().asFile
        val generateBindings = tasks.register<JavaExec>("generate${suffix}Bindings") {
            group = "open harmony"
            description = "Build the $packageName cinterop library for ohosArm64"
            dependsOn(prepareToolchain)
            classpath(files(dist.resolve("konan/lib/kotlin-native-compiler-embeddable.jar")))
            mainClass.set("org.jetbrains.kotlin.cli.utilities.MainKt")
            jvmArgs("--enable-native-access=ALL-UNNAMED", "-Dkonan.home=$dist")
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
        dependsOn(installPlatformLibraries)
    }
    val tlsFixture = harmonyVendor.resolve("tls-fixture")
    val prepareTlsFixture = tasks.register<PrepareHarmonyTlsFixture>("prepareTlsFixture") {
        keytool.fileValue(File(System.getProperty("java.home"), "bin/keytool$exe"))
        destination.fileValue(tlsFixture)
    }
    val prepareVerification = tasks.register("prepareVerification") {
        group = "open harmony"
        description = "Prepare the toolchain, platform bindings and upstream sources for Gradle import"
        dependsOn(preparePlatformLibraries, prepareKotlinxSources, prepareAndroidxSources, prepareKtor, prepareTlsFixture, prepareSkikoSources, prepareComposeUi)
        val nativeWorkspace = if (extras.get("rachel.native.compose") as Boolean) UpstreamSources.nativeComposeDirectory(repositoryRoot) else null
        doLast {
            logger.lifecycle(UpstreamSources.report(repositoryRoot, nativeWorkspace, workspace))
        }
    }
    val compileVerification = tasks.register<Exec>("compileVerification") {
        group = "verification"
        description = "Compile the KMP verification application and its ported libraries and link an ARM64 shared library"
        dependsOn(prepareVerification, buildSkiko)
        val args = mutableListOf<String>()
        if (!windows) args.add("bash")
        args.add(rootDir.parentFile.resolve(if (windows) "gradlew.bat" else "gradlew").absolutePath)
        args.addAll(listOf("-p", file("verification").absolutePath, "--no-daemon", "--console=plain",
            "--max-workers=${gradle.startParameter.maxWorkerCount}", ":application:linkReleaseSharedOhosArm64"))
        if (offline) args.add("--offline")
        commandLine(args)
    }
    val library = layout.buildDirectory.file("verification/application/bin/ohosArm64/releaseShared/librachel_ohos_probe.so")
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
                libraries.containsAll(setOf("libc.so", "libc++_shared.so", "libnative_window.so", "libEGL.so"))) {
                "Expected an AArch64 shared library exporting the Kotlin and Skiko probes with the OpenHarmony system dependencies"
            }
            logger.lifecycle("Verified the Gradle-linked ARM64 ELF, probe exports, and OpenHarmony graphics dependencies.")
        }
    }
    val hap = layout.buildDirectory.file("hap/rachel-ohos-probe-arm64-unsigned.hap")
    val assembleHap = tasks.register<BuildHarmonyHap>("assembleHap") {
        group = "build"
        description = "Package the Gradle-linked Kotlin/Native library into the ARM64 verification HAP"
        dependsOn(verifyArm64Link)
        nativeLibrary.set(library)
        nativeHeader.fileProvider(library.map { it.asFile.resolveSibling("librachel_ohos_probe_api.h") })
        sources.set(layout.projectDirectory.dir("verification/hap"))
        composeAbility.set(layout.projectDirectory.file("adaptation/arkui/ComposeAbility.ets"))
        sdkManifest.fileValue(sdk.resolve("oh-uni-package.json"))
        commandLineTools.fileProvider(providers.gradleProperty("harmony.commandLineTools")
            .orElse(providers.environmentVariable("DEVECO_COMMAND_LINE_TOOLS_HOME")).map(::file))
        hvigorHome.fileValue(harmonyVendor.resolve(if (windows) "hvigor-home" else "hvigor-home-linux-x64"))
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
        appManifest.set(layout.projectDirectory.file("verification/hap/AppScope/app.json5"))
        testKeyStore.fileValue(tlsFixture.resolve("localhost.p12"))
    }
}

abstract class VerifyHarmonyEmulator @Inject constructor(private val process: ExecOperations) : DefaultTask() {
    @get:InputFile abstract val hdc: RegularFileProperty
    @get:Internal abstract val sdkLibraries: DirectoryProperty
    @get:Input abstract val target: Property<String>
    @get:InputFile abstract val inputHap: RegularFileProperty
    @get:Internal abstract val signedHap: RegularFileProperty
    @get:InputFile abstract val appManifest: RegularFileProperty
    @get:InputFile abstract val testKeyStore: RegularFileProperty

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
        HarmonyTlsFixturePeer(testKeyStore.get().asFile).use { peer ->
            val guest = "tcp:${HarmonyTlsFixtureSettings.guestPort}"
            val host = "tcp:${peer.port}"
            val forward = remote("rport", guest, host)
            check("result:OK" in forward) { "Could not create TLS test reverse forward: $forward" }
            try {
                val install = remote("install", "-r", signedHap.get().asFile.absolutePath)
                check("install bundle successfully" in install) { install }
                remote("shell", "aa", "force-stop", bundle)
                val start = remote("shell", "aa", "start", "-a", "EntryAbility", "-b", bundle, "-m", "entry")
                check("start ability successfully" in start) { start }

                val deadline = System.nanoTime() + 60_000_000_000
                var tappedPid: String? = null
                do {
                    val pid = remote("shell", "pidof", bundle)
                    if (pid.toIntOrNull()?.let { it > 0 } == true) {
                        val logs = remote("shell", "hilog", "-x", "-T", "RachelOhosProbe")
                        val failure = logs.lineSequence().lastOrNull { "FAIL pid=$pid " in it }
                        if (failure != null) error(failure.trim())
                        val pass = logs.lineSequence().lastOrNull { "PASS cinterop getpid=$pid process.pid=$pid coroutines=OK kotlinx=OK androidx=OK ktor=OK tls=OK main=OK runtime=OK skiko=OK" in it }
                        val ability = logs.lineSequence().lastOrNull { "PASS ability pid=$pid event=foreground" in it }
                        val skiko = logs.lineSequence().lastOrNull { "PASS skiko pid=$pid surface=XComponent backend=" in it }
                        val initial = logs.lineSequence().lastOrNull { "PASS compose-ui pid=$pid frame=initial surface=XComponent backend=" in it }
                        val updated = logs.lineSequence().lastOrNull { "PASS compose-ui pid=$pid frame=updated surface=XComponent backend=" in it }
                        if (initial != null && tappedPid != pid) {
                            val path = "/data/local/tmp/rachel-compose-probe-layout.json"
                            remote("shell", "uitest", "dumpLayout", "-b", bundle, "-p", path)
                            val layout = groovy.json.JsonSlurper().parseText(remote("shell", "cat", path)) as Map<*, *>
                            val bounds = checkNotNull(composeProbeBounds(layout)) { "Compose XComponent is missing from the emulator layout" }
                            val (left, top, right, bottom) = bounds
                            check(right > left && bottom > top) { "Compose XComponent has empty bounds" }
                            remote("shell", "uitest", "uiInput", "click", ((left + right) / 2).toString(), ((top + bottom) / 2).toString())
                            tappedPid = pid
                        }
                        if (pass != null && ability != null && skiko != null && initial != null && updated != null && tappedPid == pid) {
                            val backend = Regex("backend=(VULKAN|OPENGL)\\b").find(updated)?.groupValues?.get(1)
                            check(backend != null && (backend == "VULKAN" || "vulkanFallback=" in updated)) {
                                "Expected a Vulkan frame or a documented OpenGL fallback: $updated"
                            }
                            logger.lifecycle(install)
                            logger.lifecycle(start)
                            logger.lifecycle(pass)
                            logger.lifecycle(ability)
                            logger.lifecycle(skiko)
                            logger.lifecycle(initial)
                            logger.lifecycle(updated)
                            return
                        }
                    }
                    Thread.sleep(1000)
                } while (System.nanoTime() < deadline)
                error("The running probe did not report all library checks and both Compose UI frames (initial and after touch)")
            }
            finally {
                remote("fport", "rm", guest, host)
            }
        }
    }

    private fun composeProbeBounds(node: Map<*, *>): List<Int>? {
        val attributes = node["attributes"] as? Map<*, *>
        if (attributes?.get("id") == "compose-probe" || attributes?.get("key") == "compose-probe") {
            val bounds = attributes["bounds"] as? String ?: return null
            return Regex("""-?\d+""").findAll(bounds).map { it.value.toInt() }.toList().takeIf { it.size == 4 }
        }
        val children = node["children"] as? List<*> ?: return null
        return children.filterIsInstance<Map<*, *>>().firstNotNullOfOrNull(::composeProbeBounds)
    }
}

private object HarmonyTlsFixtureSettings {
    const val guestPort = 17891
    const val password = "local-test-only"

    fun load(file: File) = KeyStore.getInstance("PKCS12").apply {
        file.inputStream().use { load(it, password.toCharArray()) }
    }
}

abstract class PrepareHarmonyTlsFixture @Inject constructor(private val process: ExecOperations) : DefaultTask() {
    @get:InputFile abstract val keytool: RegularFileProperty
    @get:OutputDirectory abstract val destination: DirectoryProperty

    @TaskAction
    fun prepare() {
        val directory = destination.get().asFile
        directory.mkdirs()
        val fixture = directory.resolve("localhost.p12")
        val issuer = temporaryDir.resolve("issuer.p12")
        val issuerCertificate = temporaryDir.resolve("issuer.pem")
        val request = temporaryDir.resolve("localhost.csr")
        val certificate = temporaryDir.resolve("localhost.pem")
        java.nio.file.Files.deleteIfExists(fixture.toPath())
        java.nio.file.Files.deleteIfExists(issuer.toPath())
        fun keytool(store: File, vararg arguments: String) {
            process.exec {
                commandLine(listOf(keytool.get().asFile.absolutePath) + arguments + listOf("-storetype", "PKCS12",
                    "-storepass", HarmonyTlsFixtureSettings.password, "-keystore", store.absolutePath))
            }
        }
        keytool(issuer, "-genkeypair", "-alias", "issuer", "-dname", "CN=Rachel HAP Test CA", "-keyalg", "EC", "-groupname", "secp256r1",
            "-ext", "BC:critical=ca:true,pathlen:0", "-ext", "KU:critical=keyCertSign", "-startdate", "-1d", "-validity", "3650")
        keytool(issuer, "-exportcert", "-alias", "issuer", "-rfc", "-file", issuerCertificate.absolutePath)
        keytool(fixture, "-genkeypair", "-alias", "localhost", "-dname", "CN=localhost", "-keyalg", "EC", "-groupname", "secp256r1")
        keytool(fixture, "-certreq", "-alias", "localhost", "-file", request.absolutePath)
        keytool(issuer, "-gencert", "-alias", "issuer", "-rfc", "-infile", request.absolutePath, "-outfile", certificate.absolutePath,
            "-ext", "SAN=dns:localhost", "-ext", "KU=digitalSignature", "-ext", "EKU=serverAuth", "-startdate", "-1d", "-validity", "3650")
        keytool(fixture, "-importcert", "-noprompt", "-alias", "issuer", "-file", issuerCertificate.absolutePath)
        keytool(fixture, "-importcert", "-noprompt", "-alias", "localhost", "-file", certificate.absolutePath)

        val kotlin = directory.resolve("kotlin/TlsProbeFixture.kt")
        kotlin.parentFile.mkdirs()
        kotlin.writeText("package love.yinlin.harmony.verification\n\n" +
            "internal const val TLS_PROBE_PORT = ${HarmonyTlsFixtureSettings.guestPort}\n" +
            "internal val tlsProbeRoots = \"\"\"${issuerCertificate.readText().trim()}\n\"\"\"\n")
    }
}

private class HarmonyTlsFixturePeer(keyStore: File) : AutoCloseable {
    private val server = run {
        val manager = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm())
        manager.init(HarmonyTlsFixtureSettings.load(keyStore), HarmonyTlsFixtureSettings.password.toCharArray())
        val context = SSLContext.getInstance("TLS")
        context.init(manager.keyManagers, null, null)
        context.serverSocketFactory.createServerSocket(0, 4, InetAddress.getByName("127.0.0.1")) as SSLServerSocket
    }
    private val connection = AtomicReference<SSLSocket>()
    val port: Int get() = server.localPort

    private val thread = Thread.ofVirtual().name("OpenHarmony TLS fixture").start {
        while (!server.isClosed) {
            val socket = try {
                server.accept() as SSLSocket
            }
            catch (_: SocketException) {
                break
            }
            connection.set(socket)
            socket.use {
                it.soTimeout = 5000
                runCatching { respond(it) }
            }
            connection.compareAndSet(socket, null)
        }
    }

    private fun respond(socket: SSLSocket) {
        socket.startHandshake()
        val input = BufferedInputStream(socket.inputStream)
        val output = socket.outputStream
        val request = input.readTlsFixtureLine()
        val headers = mutableMapOf<String, String>()
        while (true) {
            val line = input.readTlsFixtureLine()
            if (line.isEmpty()) break
            headers[line.substringBefore(':').lowercase()] = line.substringAfter(':').trim()
        }
        if (request == "GET /tls HTTP/1.1") {
            output.write("HTTP/1.1 200 OK\r\nContent-Length: 11\r\nConnection: close\r\n\r\nharmony-tls".toByteArray())
            output.flush()
        }
        else if (request == "GET /wss HTTP/1.1") {
            val nonce = headers.getValue("sec-websocket-key")
            val accept = Base64.getEncoder().encodeToString(MessageDigest.getInstance("SHA-1")
                .digest((nonce + "258EAFA5-E914-47DA-95CA-C5AB0DC85B11").toByteArray()))
            output.write("HTTP/1.1 101 Switching Protocols\r\nUpgrade: websocket\r\nConnection: Upgrade\r\nSec-WebSocket-Accept: $accept\r\n\r\n".toByteArray())
            output.flush()
            output.writeTlsFixtureFrame(0x81, input.readTlsFixtureFrame(0x81))
            output.writeTlsFixtureFrame(0x88, input.readTlsFixtureFrame(0x88))
        }
    }

    override fun close() {
        server.close()
        connection.get()?.close()
        thread.join(6000)
    }
    private fun InputStream.readTlsFixtureLine(): String = buildString {
        while (length < 4096) {
            val value = read()
            check(value >= 0) { "Truncated TLS fixture request" }
            if (value == 10) return@buildString
            if (value != 13) append(value.toChar())
        }
        error("TLS fixture header exceeds 4096 bytes")
    }

    private fun InputStream.readTlsFixtureFrame(opcode: Int): ByteArray {
        check(read() == opcode) { "Unexpected TLS fixture WebSocket opcode" }
        val length = read()
        check(length in 128..253) { "Unexpected TLS fixture WebSocket frame length" }
        val mask = readNBytes(4)
        val payload = readNBytes(length - 128)
        check(mask.size == 4 && payload.size == length - 128) { "Truncated TLS fixture WebSocket frame" }
        for (index in payload.indices) payload[index] = (payload[index].toInt() xor mask[index % 4].toInt()).toByte()
        return payload
    }

    private fun OutputStream.writeTlsFixtureFrame(opcode: Int, payload: ByteArray) {
        write(opcode)
        write(payload.size)
        write(payload)
        flush()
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
        git("archive", "--format=zip", "--output=${archive.absolutePath}", commit, *sourceTrees.get().toTypedArray())
        val source = temporaryDir.resolve("source")
        files.sync {
            from(archives.zipTree(archive))
            into(source)
        }
        patch.orNull?.asFile?.let {
            git("--git-dir=${checkout.resolve(".git").absolutePath}", "--work-tree=${source.absolutePath}", "apply", it.absolutePath, workTree = source)
        }
        source.resolve(".prepared").writeText("$commit\n")
        files.sync {
            from(source)
            into(destination)
        }
    }
}
