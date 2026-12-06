package love.yinlin.repository.openharmony

import love.yinlin.repository.upstream.SourceWorkspace
import love.yinlin.repository.upstream.UpstreamSources
import love.yinlin.repository.upstream.sourceHash
import org.gradle.api.DefaultTask
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.TaskAction
import org.gradle.process.ExecOperations
import org.gradle.work.DisableCachingByDefault
import java.io.File
import java.io.FileOutputStream
import java.nio.file.FileSystems
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.Properties
import java.util.zip.ZipFile
import javax.inject.Inject

@DisableCachingByDefault(because = "This task prepares and validates a host-specific compiler distribution")
abstract class PrepareHarmonyToolchain @Inject constructor(private val process: ExecOperations) : DefaultTask() {
    @get:Internal abstract val directory: DirectoryProperty
    @get:Internal abstract val vendorDirectory: DirectoryProperty
    @get:Internal abstract val distributionWorkspace: DirectoryProperty
    @get:Internal abstract val kotlinVersion: Property<String>
    @get:Internal abstract val nativeSdk: DirectoryProperty
    @get:Internal abstract val compileSdk: Property<Int>
    @get:Internal abstract val officialNative: DirectoryProperty
    @get:Internal abstract val jdk17: DirectoryProperty
    @get:Internal abstract val offlineMode: Property<Boolean>
    @get:Internal abstract val baseline: Property<Boolean>
    @get:Internal abstract val maxWorkers: Property<Int>

    init {
        baseline.convention(false)
        maxWorkers.convention(project.gradle.startParameter.maxWorkerCount)
    }

    private val compilerPath = "konan/lib/kotlin-native-compiler-embeddable.jar"
    @TaskAction
    fun prepare() {
        val root = directory.get().asFile
        val vendor = vendorDirectory.get().asFile
        val version = kotlinVersion.get()
        val tag = "v$version"
        val sdk = nativeSdk.get().asFile
        requireHarmonyCompileSdk(sdk.resolve("oh-uni-package.json"), compileSdk.get())
        val environment = mapOf(
            "GRADLE_USER_HOME" to vendor.resolve("gradle-home$harmonyCacheSuffix").absolutePath,
            "KONAN_DATA_DIR" to vendor.resolve("konan-data$harmonyCacheSuffix").absolutePath,
            "OHOS_NATIVE_SDK" to sdk.invariantSeparatorsPath,
        )
        SourceWorkspace(vendor).locked(vendor) {
            if (baseline.get()) {
                check(harmonyWindows) { "buildWindowsBaseline requires Windows x64" }
                val checkout = UpstreamSources.checkout(root.parentFile, "JetBrains/kotlin", tag, offlineMode.get())
                val source = vendor.resolve("baseline-$version")
                if (!source.exists()) git(checkout, "worktree", "add", "--detach", source.absolutePath, tag)
                check(git(source, "rev-parse", "HEAD") == git(checkout, "rev-parse", "refs/tags/$tag^{commit}"))
                buildUpstream(source, environment, listOf(":kotlin-native:dist"))
            }
            else {
                prepareDistribution(root, tag, environment)
            }
        }
    }

    private fun git(directory: File, vararg args: String) = UpstreamSources.git(directory, *args)

    private fun prepareDistribution(root: File, tag: String, environment: Map<String, String>) {
        val workspace = distributionWorkspace.get().asFile.apply { mkdirs() }
        val dist = workspace.resolve("dist")
        val version = kotlinVersion.get()
        val nativeUtils = workspace.resolve("kotlin-native-utils.jar")
        val runtime = dist.resolve("konan/targets/ohos_arm64/native/runtime.bc")
        val stdlib = dist.resolve("klib/common/stdlib/default/manifest")
        val ready = workspace.resolve(".toolchain-ready")
        val unifiedReady = workspace.resolve(".unified-ready")
        val sdk = nativeSdk.get().asFile
        val identity = listOf(sdk.invariantSeparatorsPath, sdk.resolve("oh-uni-package.json").sourceHash(), officialNative.orNull?.asFile?.invariantSeparatorsPath.orEmpty())
            .joinToString("\n")
        val targets = if (stdlib.isFile) stdlib.harmonyProperties().getProperty("native_targets", "").split(' ') else emptyList()
        if (ready.isFile && ready.readText() == identity && runtime.isFile && nativeUtils.isFile && "ohos_arm64" in targets) {
            if (!unifiedReady.isFile || !hasStockPlatformLibraries(dist)) {
                val stock = officialNative.orNull?.asFile ?: resolveOfficial(UpstreamSources.directory(root.parentFile), version)
                installStockPlatformLibraries(stock, dist)
                unifiedReady.writeText(identity)
            }
            logger.lifecycle("Using Kotlin/Native OpenHarmony distribution at $dist")
            return
        }
        Files.deleteIfExists(ready.toPath())
        Files.deleteIfExists(unifiedReady.toPath())
        val checkout = UpstreamSources.checkout(root.parentFile, "JetBrains/kotlin", tag, offlineMode.get())
        val source = workspace.resolve("source")
        val patch = root.resolve("upstream/patches/kotlin-ohos-arm64.patch").absolutePath
        if (!source.exists()) {
            git(checkout, "worktree", "add", "--detach", source.absolutePath, tag)
        }
        check(git(source, "rev-parse", "HEAD") == git(checkout, "rev-parse", "refs/tags/$tag^{commit}")) { "Expected the isolated Kotlin checkout at $tag: $source" }
        if (git(source, "diff", "--cached", "--name-only").isEmpty()) {
            git(source, "apply", "--index", patch)
        }
        else git(source, "apply", "--cached", "--reverse", "--check", patch)
        val unstaged = git(source, "diff", "--name-only", "--", ".", ":(exclude)libraries/stdlib/src/kotlin/util/KotlinVersion.kt")
        check(unstaged.isEmpty()) { "Review unstaged changes in $source before building:\n$unstaged" }

        val stock = officialNative.orNull?.asFile ?: resolveOfficial(UpstreamSources.directory(root.parentFile), version)
        val baseCompiler = stock.resolve(compilerPath)
        val java = harmonyJava()
        val stockVersion = process.harmonyCommand(listOf(java, "--enable-native-access=ALL-UNNAMED", "-Dkonan.home=$stock", "-cp", baseCompiler.absolutePath,
            "org.jetbrains.kotlin.cli.utilities.MainKt", "konanc", "-version"), workspace, capture = true)
        check(stockVersion.lines().any { it.trim() == "Kotlin/Native: $version" }) { "Expected the official Kotlin/Native $version distribution at $stock" }

        val jvmCompiler = listOf(java, "-cp", baseCompiler.absolutePath, "org.jetbrains.kotlin.cli.jvm.K2JVMCompiler", "-no-stdlib", "-no-reflect", "-classpath", baseCompiler.absolutePath, "-Xfriend-paths=$baseCompiler")
        val utilsArgs = workspace.resolve("native-utils.args")
        utilsArgs.writeText(source.resolve("native/utils/src").walkTopDown().filter { it.isFile && it.extension == "kt" }.map { "\"${it.invariantSeparatorsPath}\"" }.joinToString("\n"))
        process.harmonyCommand(jvmCompiler + listOf("-module-name", "kotlin-native-utils", "-d", nativeUtils.absolutePath, "@$utilsArgs"), workspace)

        val overlay = workspace.resolve("ohos-compiler.jar")
        val changed = git(source, "diff", "--cached", "--name-only", "--", "native/utils/src/*.kt", "kotlin-native/backend.native/*.kt").lines()
        process.harmonyCommand(jvmCompiler + listOf("-opt-in=kotlinx.cinterop.ExperimentalForeignApi", "-module-name", "rachel_ohos_konan", "-d", overlay.absolutePath) +
            changed.map { source.resolve(it).absolutePath }, workspace)
        installCompiler(stock, dist, source, overlay, sdk)
        buildUpstream(source, environment, listOf("-PohosNativeUtils=$nativeUtils", "-Pkonan.home=$dist", "-PdeployVersion=$version",
            "-x", ":kotlin-native:distInvalidateStaleCaches", ":kotlin-native:ohos_arm64CrossDistRuntime"))

        val nativeLibraries = stock.resolve("konan/nativelib").listFiles().orEmpty().filter { it.isFile && it.extension == if (harmonyWindows) "dll" else "so" }
        check(nativeLibraries.isNotEmpty() && nativeLibraries.all { it.sourceHash() == dist.resolve("konan/nativelib/${it.name}").sourceHash() }) {
            "The prepared distribution must preserve the official $harmonyHost host libraries"
        }
        val supported = process.harmonyCommand(listOf(java, "--enable-native-access=ALL-UNNAMED", "-Dkonan.home=$dist", "-cp", dist.resolve(compilerPath).absolutePath,
            "org.jetbrains.kotlin.cli.utilities.MainKt", "konanc", "-list-targets"), workspace, environment, capture = true)
        check(supported.lines().any { it.trim() == "ohos_arm64" } && runtime.isFile &&
            "ohos_arm64" in stdlib.harmonyProperties().getProperty("native_targets").split(' ')) { "The prepared compiler does not contain the OpenHarmony ARM64 target and runtime" }
        installStockPlatformLibraries(stock, dist)
        unifiedReady.writeText(identity)
        ready.writeText(identity)
        logger.lifecycle("Verified ${nativeLibraries.size} official Kotlin $version $harmonyHost host libraries by SHA-256")
        logger.lifecycle("Prepared Kotlin/Native OpenHarmony distribution at $dist")
    }

    private fun resolveOfficial(vendor: File, version: String): File {
        val bundle = "kotlin-native-prebuilt-$harmonyHost-x86_64-$version"
        val cached = File(System.getProperty("user.home"), ".konan/$bundle")
        if (cached.resolve(compilerPath).isFile) return cached
        val official = vendor.resolve("official")
        val target = official.resolve(bundle)
        val marker = target.resolve(".rachel-download-complete")
        if (marker.isFile && target.resolve(compilerPath).isFile) return target
        check(!offlineMode.get()) { "Official Kotlin/Native $version is missing. Rerun without --offline." }
        val archiveName = "$bundle.${if (harmonyWindows) "zip" else "tar.gz"}"
        val url = "https://github.com/JetBrains/kotlin/releases/download/v$version/$archiveName"
        val archive = HarmonyDownloads().use { it.archive(url, it.checksum("$url.sha256"), official.resolve(archiveName)) }
        process.harmonyCommand(listOf("tar", "-xf", archive.absolutePath), official)
        check(target.resolve(compilerPath).isFile) { "Missing compiler in $archive" }
        marker.writeText("$version\n")
        return target
    }

    private fun hasStockPlatformLibraries(dist: File): Boolean {
        val hostTarget = if (harmonyWindows) "mingw_x64" else "linux_x64"
        return dist.resolve("klib/platform/$hostTarget").listFiles().orEmpty().isNotEmpty()
    }

    private fun installStockPlatformLibraries(stock: File, dist: File) {
        for (source in stock.resolve("klib/platform").listFiles().orEmpty().filter { it.isDirectory && it.name != "ohos_arm64" }) {
            val destination = dist.resolve("klib/platform/${source.name}").apply { mkdirs() }
            if (harmonyWindows) source.copyRecursively(destination, overwrite = true)
            else process.harmonyCommand(listOf("cp", "-a", "${source.absolutePath}/.", destination.absolutePath), stock)
        }
        check(hasStockPlatformLibraries(dist)) { "The unified Kotlin/Native distribution is missing its official host platform libraries" }
        val hostTarget = if (harmonyWindows) "mingw_x64" else "linux_x64"
        val targets = dist.resolve("klib/common/stdlib/default/manifest").harmonyProperties().getProperty("native_targets", "").split(' ')
        check(hostTarget in targets && "ohos_arm64" in targets) { "The unified stdlib must support $hostTarget and ohos_arm64: $targets" }
    }

    private fun installCompiler(stock: File, dist: File, source: File, overlay: File, sdk: File) {
        for (name in listOf("bin", "konan", "klib/common", "licenses", "tools")) {
            val original = stock.resolve(name)
            if (!original.isDirectory) continue
            val destination = dist.resolve(name).apply { mkdirs() }
            if (harmonyWindows) original.copyRecursively(destination, overwrite = true)
            else process.harmonyCommand(listOf("cp", "-a", "${original.absolutePath}/.", destination.absolutePath), stock)
        }
        if (harmonyWindows) {
            val launcher = dist.resolve("bin/run_konan.bat")
            val text = launcher.readText()
            if ("in (\"%%i\") do (" in text && "!_version:~1!" in text) {
                launcher.writeText(text.replace("in (\"%%i\") do (", "in (\"%%~i\") do (").replace("!_version:~1!", "!_version!"))
            }
        }
        val properties = source.resolve("kotlin-native/konan/konan.properties").readLines().filter { Regex("^[^=]+\\.ohos_arm64\\s*=").containsMatchIn(it) }
        val konanProperties = dist.resolve("konan/konan.properties")
        konanProperties.appendText(properties.joinToString("\n", prefix = "\n", postfix = "\n"))
        val sdkLocation = Properties().apply { setProperty("ohosSdkRoot.ohos_arm64", sdk.invariantSeparatorsPath) }
        FileOutputStream(konanProperties, true).use { sdkLocation.store(it, null) }
        FileSystems.newFileSystem(dist.resolve(compilerPath).toPath(), emptyMap<String, Any>()).use { compiler ->
            ZipFile(overlay).use { zip ->
                for (entry in zip.entries().asSequence().filter { it.name.endsWith(".class") || it.name.endsWith(".kotlin_module") }) {
                    val target = compiler.getPath("/${entry.name}")
                    Files.createDirectories(target.parent)
                    zip.getInputStream(entry).use { Files.copy(it, target, StandardCopyOption.REPLACE_EXISTING) }
                }
            }
        }
    }

    private fun buildUpstream(source: File, environment: Map<String, String>, tasks: List<String>) {
        val args = mutableListOf("--no-daemon", "--console=plain", "--max-workers=${maxWorkers.get()}", "-Pkotlin.native.enabled=true",
            "-Pkotlin.build.internal.gradle.setup=false", "-Porg.gradle.java.installations.fromEnv=JAVA_HOME_17_X64,JAVA_HOME_21_X64")
        if (offlineMode.get()) args.add("--offline")
        jdk17.orNull?.asFile?.let { args.add("-Porg.gradle.java.installations.paths=$it") }
        process.harmonyCommand(harmonyWrapper(source) + args + tasks, source, environment)
    }
}
