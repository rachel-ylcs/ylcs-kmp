import java.io.ByteArrayOutputStream
import java.util.Properties
import javax.inject.Inject
import org.gradle.process.ExecOperations

plugins { idea }

idea.module {
    excludeDirs.addAll(files("vendor", "build", ".gradle", ".kotlin").files)
}

val sdk = gradle.extensions.extraProperties.let {
    if (it.has("rachel.harmony.nativeSdk")) file(it.get("rachel.harmony.nativeSdk") as String) else null
}
val workspace = gradle.extensions.extraProperties.get("rachel.harmony.workspace") as File
val dist = workspace.resolve("dist")
val konanData = layout.projectDirectory.dir("vendor/konan-data").asFile
val offline = gradle.startParameter.isOffline

if (sdk != null) {
    val extras = gradle.extensions.extraProperties
    fun prepareKotlinx(key: String, repo: String, trees: List<String>, tagPrefix: String = "", patchName: String? = null) =
        tasks.register<PrepareKotlinxSource>("prepare${key.replaceFirstChar(Char::uppercaseChar)}") {
            val version = extras.get("rachel.harmony.$key") as String
            repository.set(repo)
            tag.set("$tagPrefix$version")
            sourceTrees.set(trees)
            patchName?.let { patch.set(layout.projectDirectory.file("upstream/patches/$it.patch")) }
            destination.set(layout.projectDirectory.dir("vendor/kotlinx-sources/$key-$version"))
            vendor.set(layout.projectDirectory.dir("vendor"))
            offlineMode.set(offline)
        }
    val prepareAtomicfu = prepareKotlinx("atomicfu", "kotlinx-atomicfu", listOf("atomicfu"), patchName = "atomicfu-ohos-arm64")
    val prepareCoroutines = prepareKotlinx("coroutines", "kotlinx.coroutines", listOf("kotlinx-coroutines-core"), patchName = "coroutines-kotlin")
    val prepareIo = prepareKotlinx("io", "kotlinx-io", listOf("core", "bytestring"), patchName = "io-ohos-arm64")
    val prepareSerialization = prepareKotlinx("serialization", "kotlinx.serialization", listOf("core", "formats/json"), "v")
    val prepareDatetime = prepareKotlinx("datetime", "kotlinx-datetime", listOf("core"), "v", "datetime-ohos-arm64")
    val prepareKotlinxSources = tasks.register("prepareKotlinxSources") {
        group = "open harmony"
        description = "Prepare catalog-selected kotlinx libraries for ohosArm64"
        dependsOn(prepareAtomicfu, prepareCoroutines, prepareIo, prepareSerialization, prepareDatetime)
    }
    val prepareToolchain = tasks.register<Exec>("prepareToolchain") {
        group = "open harmony"
        description = "Prepare the catalog-selected Kotlin/Native compiler, standard library and ARM64 runtime"
        val args = mutableListOf(
            "pwsh", "-NoProfile", "-File", file("gradle/build-ohos-arm64.ps1").absolutePath,
            "-ReuseToolchain", "-NativeSdk", sdk.absolutePath
        )
        providers.gradleProperty("harmony.officialNative").orNull?.let { args.addAll(listOf("-OfficialNative", it)) }
        if (offline) args.add("-Offline")
        commandLine(args)
    }
    tasks.register<Exec>("buildWindowsBaseline") {
        group = "open harmony"
        description = "Rebuild the official Windows Kotlin/Native toolchain baseline from source"
        val args = mutableListOf("pwsh", "-NoProfile", "-File", file("gradle/build-kotlin-baseline.ps1").absolutePath)
        providers.gradleProperty("harmony.jdk17").orNull?.let { args.addAll(listOf("-Jdk17", it)) }
        if (offline) args.add("-Offline")
        commandLine(args)
    }
    tasks.register<Exec>("verifyNativeSdk") {
        group = "verification"
        description = "Verify the SDK's AArch64 C compiler and linker"
        val args = mutableListOf(
            "pwsh", "-NoProfile", "-File", file("gradle/verify-ohos-sdk.ps1").absolutePath,
            "-NativeSdk", sdk.absolutePath
        )
        providers.gradleProperty("harmony.kotlinClang").orNull?.let { args.addAll(listOf("-KotlinClang", it)) }
        commandLine(args)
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
    val prepareVerification = tasks.register("prepareVerification") {
        group = "open harmony"
        description = "Prepare the toolchain, platform bindings and upstream sources for Gradle import"
        dependsOn(preparePlatformLibraries, prepareKotlinxSources)
    }
    val compileVerification = tasks.register<Exec>("compileVerification") {
        group = "verification"
        description = "Compile the KMP verification application and its ported libraries and link an ARM64 shared library"
        dependsOn(prepareVerification)
        val args = mutableListOf(
            rootDir.parentFile.resolve("gradlew.bat").absolutePath, "-p", file("verification").absolutePath,
            "--no-daemon", "--console=plain", ":application:linkReleaseSharedOhosArm64"
        )
        if (offline) args.add("--offline")
        commandLine(args)
        environment("OHOS_NATIVE_SDK", sdk.invariantSeparatorsPath)
        environment("KONAN_DATA_DIR", konanData.absolutePath)
        environment("LIBCLANG_DISABLE_CRASH_RECOVERY", "1")
    }
    val library = layout.buildDirectory.file("verification/application/bin/ohosArm64/releaseShared/librachel_ohos_probe.so")
    val verifyArm64Link = tasks.register<Exec>("verifyArm64Link") {
        group = "verification"
        description = "Verify the Gradle-linked AArch64 ELF and its system dependencies"
        dependsOn(compileVerification)
        inputs.file(library)
        val result = ByteArrayOutputStream()
        standardOutput = result
        commandLine(sdk.resolve("llvm/bin/llvm-readobj.exe"), "--file-header", "--dyn-symbols", "--needed-libs", library.get().asFile)
        doLast {
            val elf = result.toString(Charsets.UTF_8)
            val symbols = elf.split("  Symbol {")
            val probe = symbols.singleOrNull { Regex("""Name:\s+rachel_ohos_probe\b""").containsMatchIn(it) }
            val getpid = symbols.singleOrNull { Regex("""Name:\s+getpid\b""").containsMatchIn(it) }
            check("SharedObject" in elf && "EM_AARCH64" in elf &&
                probe?.contains("Section: .text") == true && getpid?.contains("Section: Undefined") == true &&
                elf.lineSequence().map(String::trim).toSet().containsAll(setOf("libc.so", "libc++_shared.so"))) {
                "Expected an AArch64 shared library exporting the Kotlin probe and importing getpid"
            }
            logger.lifecycle("Verified the Gradle-linked ARM64 ELF and POSIX symbols.")
        }
    }
    val hap = layout.buildDirectory.file("hap/rachel-ohos-probe-arm64-unsigned.hap")
    val assembleHap = tasks.register<Exec>("assembleHap") {
        group = "build"
        description = "Package the Gradle-linked Kotlin/Native library into the ARM64 verification HAP"
        dependsOn(verifyArm64Link)
        commandLine(
            "pwsh", "-NoProfile", "-File", file("gradle/build-ohos-hap.ps1").absolutePath,
            "-NativeSdk", sdk.absolutePath, "-NativeLibrary", library.get().asFile.absolutePath
        )
        inputs.file(library)
        inputs.file(library.map { it.asFile.resolveSibling("librachel_ohos_probe_api.h") })
        inputs.dir("verification/hap")
        inputs.file("gradle/build-ohos-hap.ps1")
        inputs.file(sdk.resolve("oh-uni-package.json"))
        outputs.file(hap)
    }

    tasks.register<VerifyHarmonyEmulator>("verifyEmulator") {
        group = "verification"
        description = "Install and run the ARM64 verification HAP on the selected HDC target"
        dependsOn(assembleHap)
        hdc.fileValue(sdk.resolve("../toolchains/hdc.exe").canonicalFile)
        devEcoStudio.fileValue(sdk.resolve("../../../..").canonicalFile)
        target.set(providers.gradleProperty("harmony.target"))
        inputHap.set(hap)
        signedHap.set(layout.buildDirectory.file("hap/rachel-ohos-probe-arm64-emulator.hap"))
        appManifest.set(layout.projectDirectory.file("verification/hap/AppScope/app.json5"))
        signingScript.set(layout.projectDirectory.file("gradle/sign-ohos-emulator-hap.ps1"))
    }
}

abstract class VerifyHarmonyEmulator @Inject constructor(private val process: ExecOperations) : DefaultTask() {
    @get:InputFile abstract val hdc: RegularFileProperty
    @get:Internal abstract val devEcoStudio: DirectoryProperty
    @get:Input abstract val target: Property<String>
    @get:InputFile abstract val inputHap: RegularFileProperty
    @get:Internal abstract val signedHap: RegularFileProperty
    @get:InputFile abstract val appManifest: RegularFileProperty
    @get:InputFile abstract val signingScript: RegularFileProperty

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
        process.exec {
            commandLine(
                "pwsh", "-NoProfile", "-File", signingScript.get().asFile.absolutePath,
                "-DevEcoStudio", devEcoStudio.get().asFile.absolutePath, "-EmulatorUdid", udid,
                "-Hap", inputHap.get().asFile.absolutePath
            )
        }

        val manifest = groovy.json.JsonSlurper().parse(appManifest.get().asFile) as Map<*, *>
        val bundle = (manifest["app"] as Map<*, *>)["bundleName"] as String
        val install = remote("install", "-r", signedHap.get().asFile.absolutePath)
        check("install bundle successfully" in install) { install }
        val start = remote("shell", "aa", "start", "-a", "EntryAbility", "-b", bundle, "-m", "entry")
        check("start ability successfully" in start) { start }

        val deadline = System.nanoTime() + 40_000_000_000
        do {
            val pid = remote("shell", "pidof", bundle)
            if (pid.toIntOrNull()?.let { it > 0 } == true) {
                val logs = remote("shell", "hilog", "-x", "-T", "RachelOhosProbe")
                val failure = logs.lineSequence().lastOrNull { "FAIL pid=$pid " in it }
                if (failure != null) error(failure.trim())
                val pass = logs.lineSequence().lastOrNull { "PASS cinterop getpid=$pid process.pid=$pid coroutines=OK kotlinx=OK" in it }
                if (pass != null) {
                    logger.lifecycle(install)
                    logger.lifecycle(start)
                    logger.lifecycle(pass)
                    return
                }
            }
            Thread.sleep(1000)
        } while (System.nanoTime() < deadline)
        error("The running probe did not report matching PIDs and passing kotlinx library checks")
    }
}

abstract class PrepareKotlinxSource @Inject constructor(
    private val process: ExecOperations,
    private val archives: ArchiveOperations,
    private val files: FileSystemOperations
) : DefaultTask() {
    @get:Input abstract val repository: Property<String>
    @get:Input abstract val tag: Property<String>
    @get:Input abstract val sourceTrees: ListProperty<String>
    @get:InputFile @get:Optional @get:PathSensitive(PathSensitivity.NONE) abstract val patch: RegularFileProperty
    @get:Internal abstract val vendor: DirectoryProperty
    @get:Internal abstract val offlineMode: Property<Boolean>
    @get:OutputDirectory abstract val destination: DirectoryProperty

    @TaskAction
    fun prepare() {
        val name = repository.get()
        val version = tag.get()
        val checkout = vendor.dir("$name-$version").get().asFile
        val upstream = "https://github.com/Kotlin/$name.git"
        fun git(vararg args: String, workTree: File = checkout): String {
            val result = ByteArrayOutputStream()
            process.exec {
                workingDir(workTree)
                commandLine(listOf("git") + args)
                standardOutput = result
            }
            return result.toString(Charsets.UTF_8).trim()
        }
        if (!checkout.resolve(".git").exists()) {
            check(!offlineMode.get()) { "Source for $name $version is missing. Rerun without --offline." }
            checkout.parentFile.mkdirs()
            git("clone", "--depth", "1", "--branch", version, upstream, checkout.absolutePath, workTree = checkout.parentFile)
        }
        check(git("config", "--local", "--get", "remote.origin.url") == upstream) { "Unexpected Git origin in $checkout" }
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
