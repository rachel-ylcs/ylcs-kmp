package love.yinlin.gradle.task

import love.yinlin.gradle.buildDefaults
import love.yinlin.gradle.cmakeCacheNeedsReset
import love.yinlin.gradle.KonanMingwToolchain
import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.FileTree
import org.gradle.api.provider.ListProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.*
import org.gradle.process.ExecOperations
import org.gradle.work.DisableCachingByDefault
import org.jetbrains.kotlin.konan.target.HostManager
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import java.util.HexFormat
import java.util.Properties
import javax.inject.Inject

@DisableCachingByDefault(because = "CMake archives depend on the selected host compiler and Kotlin/Native SDK")
abstract class BuildNativeCppTask : DefaultTask() {
    @get:Internal
    abstract val inputDir: DirectoryProperty

    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    val sourceFiles: FileTree get() = inputDir.asFileTree.matching { exclude("**/.git", "**/.git/**", "**/build/**") }

    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val extraSourceFiles: ConfigurableFileCollection

    @get:Input
    abstract val nativeTarget: Property<String>

    @get:Input
    abstract val compilerHost: Property<String>

    @get:Internal
    abstract val nativeHome: DirectoryProperty

    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    val compilerProperties: File get() = nativeHome.file("konan/konan.properties").get().asFile

    @get:Optional
    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    val harmonySdkManifest: File?
        get() = if (nativeTarget.get() == "ohos_arm64") resolveHarmonySdk(readCompilerProperties()).resolve("oh-uni-package.json") else null

    @get:OutputDirectory
    abstract val libraryDirectory: DirectoryProperty

    @get:LocalState
    abstract val cmakeBuildDirectory: DirectoryProperty

    @get:LocalState
    abstract val shortCmakeBuildDirectory: DirectoryProperty

    @get:Input
    abstract val cmakeOptions: ListProperty<Pair<String, String>>

    @get:Input
    abstract val parallelism: Property<Int>

    @get:Input
    abstract val cmakeExecutable: Property<String>

    @get:Optional
    @get:Input
    abstract val ninjaExecutable: Property<String>

    @get:Internal
    abstract val konanDataDirectory: DirectoryProperty

    @get:Inject
    abstract val execOperations: ExecOperations

    init {
        group = "native build"
        cmakeOptions.convention(emptyList())
        compilerHost.convention(HostManager.host.name)
        val taskDigest = MessageDigest.getInstance("SHA-256").digest(path.encodeToByteArray())
        val taskDirectory = HexFormat.of().formatHex(taskDigest, 0, 8)
        shortCmakeBuildDirectory.convention(project.rootProject.layout.buildDirectory.dir("cmake/$taskDirectory"))
        val defaults = project.buildDefaults.native
        parallelism.convention(defaults.parallelism.coerceAtMost(Runtime.getRuntime().availableProcessors().coerceAtLeast(1)))
        cmakeExecutable.convention(defaults.cmakeExecutable)
        defaults.ninjaExecutable?.let { ninjaExecutable.convention(it) }
        konanDataDirectory.convention(project.layout.dir(project.providers.provider {
            File(System.getenv("KONAN_DATA_DIR") ?: File(System.getProperty("user.home"), ".konan").path)
        }))
    }

    private fun execute(arguments: List<String>, environment: Map<String, String> = emptyMap()) {
        execOperations.exec {
            commandLine(arguments)
            environment(environment)
        }
    }

    private fun bootstrapToolchain(work: File, target: String = nativeTarget.get()) {
        val bootstrap = work.resolve("bootstrap").apply { mkdirs() }
        val definition = bootstrap.resolve("toolchain.def")
        definition.writeText("headers = stdint.h\npackage = love.yinlin.nativecpp.toolchain\n")
        val windows = compilerHost.get() == "mingw_x64"
        val executable = nativeHome.get().asFile.resolve(if (windows) "bin/cinterop.bat" else "bin/cinterop")
        val arguments = listOf(executable.absolutePath, "-def", definition.absolutePath, "-target", target, "-o", bootstrap.resolve("toolchain.klib").absolutePath)
        execute(if (windows) listOf("cmd", "/d", "/c") + arguments else arguments)
    }

    private fun readCompilerProperties() = Properties().apply { compilerProperties.inputStream().use(::load) }

    private fun resolveHarmonySdk(properties: Properties): File = File(
        properties.getProperty("ohosSdkRoot.ohos_arm64")?.takeIf(String::isNotBlank)
            ?: System.getenv("OHOS_NATIVE_SDK")?.takeIf(String::isNotBlank)
            ?: error("Prepare the OpenHarmony Native SDK first")
    )

    private fun configureCmake(executable: String, build: File, initialCache: File, options: List<String>, environment: Map<String, String>, retryOnLongObjectPath: Boolean): Boolean {
        // A subproject can enable C++ even when the top-level CMake project only enables C.
        // Preload optional defaults while keeping explicit module arguments on the command line.
        val [defaults, configureOptions] = options.partition {
            it.startsWith("-DCMAKE_CXX_COMPILER") || it.startsWith("-DRACHEL_NATIVE_TARGET=")
        }
        initialCache.writeText(defaults.joinToString("\n", postfix = "\n") { option ->
            val key = option.removePrefix("-D").substringBefore('=')
            val value = option.substringAfter('=').replace("\\", "\\\\").replace("\"", "\\\"").replace("$", "\\$")
            val type = if (key == "CMAKE_CXX_COMPILER") "FILEPATH" else "STRING"
            "set($key \"$value\" CACHE $type \"\" FORCE)"
        })
        val source = inputDir.get().asFile
        val moduleOptions = cmakeOptions.get().map { [key, value] -> "-D$key=$value" }
        val configure = mutableListOf(executable, "-C", initialCache.path, "-S", source.path, "-B", build.path)
        configure += configureOptions + moduleOptions
        if (cmakeCacheNeedsReset(build, source, executable, options + moduleOptions)) configure += "--fresh"

        val stderr = ByteArrayOutputStream()
        val result = execOperations.exec {
            commandLine(configure)
            environment(environment)
            errorOutput = stderr
            isIgnoreExitValue = true
        }
        val diagnostics = stderr.toString(Charsets.UTF_8)
        val retry = retryOnLongObjectPath && result.exitValue == 0 && objectPathWarning.containsMatchIn(diagnostics)
        val remaining = if (retry) objectPathWarning.replace(diagnostics, "") else diagnostics
        if (remaining.isNotBlank()) logger.warn(remaining.trimEnd())
        result.assertNormalExitValue()
        return !retry
    }

    @TaskAction
    fun buildNative() {
        val target = nativeTarget.get()
        val work = cmakeBuildDirectory.get().asFile.apply { mkdirs() }
        val output = libraryDirectory.get().asFile.apply { mkdirs() }
        val properties = readCompilerProperties()
        val cmakeDirectoryName = "cmake-${properties.getProperty("compilerVersion")}"
        val options = mutableListOf("-G", "Ninja", "-DCMAKE_BUILD_TYPE=Release",
            "-DCMAKE_ARCHIVE_OUTPUT_DIRECTORY=${output.invariantSeparatorsPath}", "-DCMAKE_POSITION_INDEPENDENT_CODE=ON", "-DCMAKE_TRY_COMPILE_TARGET_TYPE=STATIC_LIBRARY", "-DRACHEL_NATIVE_TARGET=$target")
        ninjaExecutable.orNull?.let { options += "-DCMAKE_MAKE_PROGRAM=${File(it).invariantSeparatorsPath}" }
        val environment = mutableMapOf<String, String>()
        val dependencies = konanDataDirectory.get().asFile.resolve("dependencies")
        val windowsHost = compilerHost.get() == "mingw_x64"
        val llvm = dependencies.resolve(properties.getProperty("llvm.${compilerHost.get()}.user"))
        val executableSuffix = if (windowsHost) ".exe" else ""
        val compiler = llvm.resolve("bin/clang$executableSuffix")
        val cppCompiler = llvm.resolve("bin/clang++$executableSuffix")
        val archiver = llvm.resolve("bin/llvm-ar$executableSuffix")
        var executable = cmakeExecutable.get()
        if (target == "ohos_arm64") {
            val sdk = resolveHarmonySdk(properties)
            val sdkTools = sdk.resolve("build-tools/cmake/bin")
            val toolchain = sdk.resolve("build/cmake/ohos.toolchain.cmake")
            require(toolchain.isFile) { "Missing OpenHarmony SDK toolchain: $toolchain" }
            executable = sdkTools.resolve("cmake$executableSuffix").path
            options += listOf("-DCMAKE_TOOLCHAIN_FILE=${toolchain.invariantSeparatorsPath}", "-DOHOS_ARCH=arm64-v8a",
                "-DCMAKE_MAKE_PROGRAM=${sdkTools.resolve("ninja$executableSuffix").invariantSeparatorsPath}")
        }
        else if (target == "mingw_x64") {
            val mingw = KonanMingwToolchain(properties, dependencies, compilerHost.get())
            if (!mingw.ready) bootstrapToolchain(work)
            options += mingw.options()
            environment["PATH"] = mingw.path()
        }
        else if (target == "linux_x64") {
            val toolchain = dependencies.resolve(properties.getProperty("toolchainDependency.linux_x64"))
            val sysroot = toolchain.resolve("x86_64-unknown-linux-gnu/sysroot")
            if (!compiler.isFile || !sysroot.isDirectory) bootstrapToolchain(work)
            check(compiler.isFile && sysroot.isDirectory) { "Missing Kotlin/Native Linux toolchain" }
            options += listOf("-DCMAKE_SYSTEM_NAME=Linux", "-DCMAKE_SYSTEM_PROCESSOR=x86_64",
                "-DCMAKE_C_COMPILER=${compiler.invariantSeparatorsPath}", "-DCMAKE_CXX_COMPILER=${cppCompiler.invariantSeparatorsPath}", "-DCMAKE_AR=${archiver.invariantSeparatorsPath}",
                "-DCMAKE_C_COMPILER_TARGET=x86_64-unknown-linux-gnu", "-DCMAKE_CXX_COMPILER_TARGET=x86_64-unknown-linux-gnu",
                "-DCMAKE_C_COMPILER_EXTERNAL_TOOLCHAIN=${toolchain.invariantSeparatorsPath}", "-DCMAKE_CXX_COMPILER_EXTERNAL_TOOLCHAIN=${toolchain.invariantSeparatorsPath}", "-DCMAKE_SYSROOT=${sysroot.invariantSeparatorsPath}")
            if (windowsHost) {
                val objcopy = dependencies.resolve(properties.getProperty("toolchainDependency.mingw_x64")).resolve("bin/objcopy.exe")
                if (!objcopy.isFile) bootstrapToolchain(work, "mingw_x64")
                check(objcopy.isFile) { "Missing Kotlin/Native host objcopy: $objcopy" }
                environment["RACHEL_HOST_OBJCOPY"] = objcopy.invariantSeparatorsPath
            }
        }
        else if (target == "macos_arm64") options += listOf("-DCMAKE_OSX_ARCHITECTURES=arm64", "-DCMAKE_OSX_DEPLOYMENT_TARGET=12.0")
        else if (target == "ios_arm64" || target == "ios_simulator_arm64") {
            val sdk = if (target == "ios_arm64") "iphoneos" else "iphonesimulator"
            options += listOf("-DCMAKE_SYSTEM_NAME=iOS", "-DCMAKE_OSX_SYSROOT=$sdk", "-DCMAKE_OSX_ARCHITECTURES=arm64")
        }
        else throw GradleException("Unsupported Native C++ target: $target")
        val regularBuild = work.resolve(cmakeDirectoryName)
        val shortBuild = shortCmakeBuildDirectory.get().asFile.resolve(cmakeDirectoryName)
        val hasShorterPath = shortBuild.absolutePath.length < regularBuild.absolutePath.length
        // An existing fallback cache means CMake already diagnosed this task's regular path.
        var build = if (hasShorterPath && shortBuild.resolve("CMakeCache.txt").isFile) shortBuild else regularBuild
        val initialCache = work.resolve("native-defaults.cmake")
        if (!configureCmake(executable, build, initialCache, options, environment, retryOnLongObjectPath = hasShorterPath && build == regularBuild)) {
            logger.lifecycle("CMake object paths exceed the limit. Retrying in ${shortBuild.path}")
            build = shortBuild
            configureCmake(executable, build, initialCache, options, environment, retryOnLongObjectPath = false)
        }
        execute([executable, "--build", build.path, "--config", "Release", "--parallel", parallelism.get().toString()], environment)
        check(output.walkTopDown().any { it.isFile && (it.extension == "a" || it.extension == "lib") }) { "CMake did not produce a static archive in $output" }
    }

    private companion object {
        val objectPathWarning = Regex("""(?ms)^CMake Warning[^\r\n]*:\R[ \t]+The object file directory\b.*?(?=^\S|\z)""")
    }
}
