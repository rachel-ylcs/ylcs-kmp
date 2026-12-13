package love.yinlin.repository.openharmony

import groovy.json.JsonOutput
import groovy.json.JsonParserType
import groovy.json.JsonSlurper
import love.yinlin.gradle.BuildDefaults
import love.yinlin.repository.upstream.sourceHash
import org.gradle.api.DefaultTask
import org.gradle.api.Project
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.FileSystemOperations
import org.gradle.api.file.FileTree
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputDirectory
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.Optional
import org.gradle.api.tasks.OutputFile
import org.gradle.api.tasks.TaskAction
import org.gradle.process.ExecOperations
import org.gradle.work.DisableCachingByDefault
import java.io.File
import java.io.OutputStream
import java.security.DigestInputStream
import java.security.MessageDigest
import java.util.HexFormat
import java.util.Properties
import java.util.zip.ZipFile
import javax.inject.Inject

internal fun Project.configureHarmonyHapDefaults(harmony: BuildDefaults.Harmony) {
    val extras = gradle.extensions.extraProperties.properties
    val sdk = (extras["rachel.harmony.nativeSdk"] as? String)?.let(::File)
    val workspace = extras["rachel.harmony.workspace"] as? File
    val preparedSdk = provider {
        val path = workspace?.resolve("dist/konan/konan.properties")
        val compiler = Properties()
        if (path?.isFile == true) path.inputStream().use(compiler::load)
        compiler.getProperty("ohosSdkRoot.ohos_arm64")?.let(::File)
    }
    val nativeSdk = if (sdk == null) providers.environmentVariable("OHOS_NATIVE_SDK").map(::File).orElse(preparedSdk) else provider { sdk }
    val vendor = extras["rachel.harmony.vendor"] as? File
    val repository = (extras["rachel.harmony.directory"] as? File)?.parentFile ?: rootDir
    val tools = providers.gradleProperty("harmony.commandLineTools")
        .orElse(providers.environmentVariable("DEVECO_COMMAND_LINE_TOOLS_HOME")).map(repository::resolve)
    tasks.withType(BuildHarmonyHap::class.java).configureEach {
        val owner = this@configureHarmonyHapDefaults
        minSdk.convention(owner.provider { harmony.minSdk })
        compileSdk.convention(owner.provider { harmony.compileSdk })
        targetSdk.convention(owner.provider { harmony.targetSdk ?: harmony.compileSdk })
        sdkManifest.convention(owner.layout.file(nativeSdk.map { it.resolve("oh-uni-package.json") }))
        if (vendor != null) hvigorHome.convention(owner.layout.dir(owner.provider {
            vendor.resolve(if (harmonyWindows) "hvigor-home" else "hvigor-home-linux-x64")
        }))
        commandLineTools.convention(owner.layout.dir(tools))
    }
}

@DisableCachingByDefault(because = "HAP builds use a locally installed DevEco toolchain")
abstract class BuildHarmonyHap @Inject constructor(
    private val process: ExecOperations,
    private val files: FileSystemOperations,
) : DefaultTask() {
    @get:Input abstract val buildMode: Property<String>
    @get:Input abstract val runtimeOS: Property<String>
    @get:Optional @get:Input abstract val bundleName: Property<String>
    @get:Input abstract val versionName: Property<String>
    @get:Input abstract val versionCode: Property<Int>

    init {
        buildMode.convention("debug")
        runtimeOS.convention("HarmonyOS")
        prepareDevEco.convention(false)
    }
    @get:Internal abstract val sources: DirectoryProperty
    @get:InputFiles
    val projectSources: FileTree get() = sources.asFileTree.matching { exclude(projectExclusions()) }
    @get:Input abstract val prepareDevEco: Property<Boolean>
    @get:Optional @get:InputDirectory abstract val composeResources: DirectoryProperty
    @get:Optional @get:InputFile abstract val composeAbility: RegularFileProperty
    @get:Optional @get:InputFile abstract val harmonyWindowHost: RegularFileProperty
    @get:Optional @get:InputFile abstract val platformViewOverlay: RegularFileProperty
    @get:Optional @get:InputFile abstract val webViewOverlay: RegularFileProperty
    @get:Optional @get:InputFile abstract val qrcodeScanKit: RegularFileProperty
    @get:InputFile abstract val nativeLibrary: RegularFileProperty
    @get:InputFile abstract val nativeHeader: RegularFileProperty
    @get:InputFile abstract val sdkManifest: RegularFileProperty
    @get:Input abstract val minSdk: Property<Int>
    @get:Input abstract val compileSdk: Property<Int>
    @get:Input abstract val targetSdk: Property<Int>
    @get:Input abstract val napiModule: Property<String>
    @get:Input abstract val napiSource: Property<String>
    @get:Optional @get:InputDirectory abstract val commandLineTools: DirectoryProperty
    @get:Optional @get:OutputFile abstract val outputHap: RegularFileProperty
    @get:Internal abstract val hvigorHome: DirectoryProperty

    private fun json(file: File): Map<*, *> = JsonSlurper().parse(file) as Map<*, *>
    private fun json5(file: File): Map<*, *> = JsonSlurper().setType(JsonParserType.LAX).parse(file) as Map<*, *>

    private fun profileVersion(api: Int): String {
        if (api >= 26) return "$api.0.0"
        val release = when (api) {
            in 12 .. 17 -> "5.0.${api - 12}"
            in 18 .. 19 -> "5.1.${api - 18}"
            in 20 .. 22 -> "6.0.${api - 20}"
            in 23 .. 24 -> "6.1.${api - 23}"
            else -> error("No HarmonyOS release version is defined for API $api")
        }
        return "$release($api)"
    }

    private val generatedFiles = listOf("**/.idea/**", "**/.hvigor/**", "**/oh_modules/**", "**/build/**", "**/local.properties", "**/oh-package-lock.json5",
        "entry/libs/arm64-v8a/libc++_shared.so", "entry/src/main/ets/rachel/ComposeAbility.ets",
        "entry/src/main/ets/rachel/HarmonyWindowHost.ets",
        "entry/src/main/ets/rachel/HarmonyPlatformViewOverlay.ets",
        "entry/src/main/ets/rachel/HarmonyWebViewOverlay.ets",
        "entry/src/main/ets/rachel/HarmonyQrcodeScanKit.ets",
        "entry/src/main/ets/rachel/HarmonyQrcodeBootstrap.ets",
        "entry/src/main/resources/rawfile/composeResources/**")

    private fun projectExclusions(): List<String> = generatedFiles + listOf(
        "entry/libs/arm64-v8a/${nativeLibrary.get().asFile.name}",
        "entry/libs/arm64-v8a/lib${napiModule.get()}.so",
    )

    @TaskAction
    fun assemble() {
        val manifest = sdkManifest.get().asFile
        val sdk = manifest.parentFile
        requireHarmonyCompileSdk(manifest, compileSdk.get())
        val sourceProject = sources.get().asFile
        check(runtimeOS.get() == "HarmonyOS") { "HarmonyOS HAP packaging requires harmony.runtimeOS=HarmonyOS" }
        val config = json5(sourceProject.resolve("build-profile.json5"))
        val appProfile = config["app"] as Map<*, *>
        val products = (appProfile["products"] as List<*>).map { it as Map<*, *> }
        check(products.any { it["name"] == "default" } && products.all { it["runtimeOS"] == "HarmonyOS" }) {
            "Define the default product and set runtimeOS to HarmonyOS for every product in build-profile.json5"
        }
        val appPath = "AppScope/app.json5"
        val application = json5(sourceProject.resolve(appPath))
        val app = application["app"] as Map<*, *>
        val appIdentity = mapOf("bundleName" to (bundleName.orNull ?: app["bundleName"]), "versionCode" to versionCode.get(), "versionName" to versionName.get())
        val updatedApplication = application + ("app" to (app + appIdentity))
        if (prepareDevEco.get()) {
            prepareRuntime(sourceProject, sdk)
            if (appIdentity.any { (key, value) -> app[key] != value }) {
                sourceProject.resolve(appPath).writeText(JsonOutput.prettyPrint(JsonOutput.toJson(updatedApplication)) + "\n")
            }
            logger.lifecycle("Prepared DevEco Studio project at $sourceProject")
            return
        }
        val artifact = outputHap.get().asFile
        val output = artifact.parentFile
        val project = output.resolve("project")
        val kotlinLibrary = nativeLibrary.get().asFile
        val tools = commandLineTools.orNull?.asFile?.canonicalFile
        val windowsCli = if (harmonyWindows) ".bat" else ""
        val installed = tools ?: sdk.parentFile.parentFile.parentFile.parentFile
        val node = if (tools == null) installed.resolve("tools/node") else tools.resolve(if (harmonyWindows) "tool/node" else "tool/node/bin")
        val hvigor = if (tools == null) listOf(node.resolve("node.exe").absolutePath, installed.resolve("tools/hvigor/bin/hvigorw.js").absolutePath)
        else listOf(tools.resolve("bin/hvigorw$windowsCli").absolutePath)
        val ohpm = if (tools == null) installed.resolve("tools/ohpm/bin/ohpm.bat") else tools.resolve("bin/ohpm$windowsCli")
        check((tools != null || harmonyWindows) && ohpm.isFile && hvigor.all { File(it).isFile }) {
            "HAP assembly needs DevEco tools for this host. Set -Pharmony.commandLineTools or DEVECO_COMMAND_LINE_TOOLS_HOME."
        }
        val sdkHome = installed.resolve("sdk")
        val sdkPackage = sdkHome.resolve("default/sdk-pkg.json")
        check(sdkPackage.isFile) { "HarmonyOS packaging needs the full DevEco SDK at $sdkHome" }
        if (qrcodeScanKit.isPresent) {
            check(sdkHome.resolve("default/hms/ets/kits/@kit.ScanKit.d.ts").isFile) {
                "The HarmonyOS DevEco SDK at $sdkHome lacks Scan Kit"
            }
        }
        val minApi = minSdk.get()
        val mode = buildMode.get()
        check(mode in setOf("debug", "release")) { "Unknown HarmonyOS build mode: $mode" }
        val compileApi = compileSdk.get()
        val targetApi = targetSdk.get()
        check(minApi in 1 .. targetApi && targetApi <= compileApi) {
            "Expected 1 <= harmony.minSdk ($minApi) <= harmony.targetSdk ($targetApi) <= harmony.compileSdk ($compileApi)"
        }
        val platformSdk = json(sdkPackage)["data"] as Map<*, *>
        val version = platformSdk["platformVersion"] as? String
        check(platformSdk["apiVersion"].toString().toIntOrNull() == compileApi &&
            version != null && version.matches(Regex("[0-9]+(?:\\.[0-9]+)*"))) {
            "Expected a HarmonyOS DevEco SDK for API $compileApi at $sdkHome"
        }

        files.sync {
            from(sources) { exclude(projectExclusions()) }
            into(project)
            // OHPM links local packages back into this tree. Keep its links out of Sync's deletion pass.
            preserve { include("**/oh_modules", "**/oh_modules/**") }
        }
        project.resolve(appPath).writeText(JsonOutput.toJson(updatedApplication))
        prepareRuntime(project, sdk)
        val resourceSource = composeResources.orNull?.asFile
        val packageProducts = products.map { product ->
            (product - "signingConfig") + mapOf(
                "compileSdkVersion" to version,
                "compatibleSdkVersion" to profileVersion(minApi),
                "targetSdkVersion" to if (targetApi == compileApi) version else profileVersion(targetApi),
            )
        }
        val packageProfile = config + ("app" to ((appProfile - "signingConfigs") + ("products" to packageProducts)))
        project.resolve("build-profile.json5").writeText(JsonOutput.toJson(packageProfile))
        val abi = "arm64-v8a"
        val libraries = project.resolve("entry/libs/$abi")
        val libraryName = kotlinLibrary.name
        val napi = "lib${napiModule.get()}.so"
        val cpp = "libc++_shared.so"

        val environment = mapOf(
            "DEVECO_SDK_HOME" to sdkHome.absolutePath,
            "HVIGOR_USER_HOME" to hvigorHome.get().asFile.absolutePath,
            "RACHEL_HARMONY_PREPARED" to "true",
            "PATH" to listOf(node.absolutePath, File(System.getProperty("java.home"), "bin").absolutePath, System.getenv("PATH")).joinToString(File.pathSeparator),
        )
        val hvigorVersion = checkNotNull(Regex("""(?m)^\s*(\d+\.\d+\.\d+(?:[-+][\w.-]+)?)\s*$""")
            .find(process.harmonyCommand(hvigor + "-v", project, environment, capture = true))) { "Unable to determine the Hvigor version" }.groupValues[1]
        project.resolve("hvigor/hvigor-config.json5").apply {
            parentFile.mkdirs()
            val config = if (isFile) json5(this) else emptyMap<String, Any>()
            val properties = config["properties"] as? Map<*, *> ?: emptyMap<String, Any>()
            val packingProperties = if (mode == "debug" && properties["ohos.pack.compressLevel"] == "ultimate")
                properties + ("ohos.pack.compressLevel" to "standard") else properties
            writeText(JsonOutput.toJson(config + mapOf(
                "modelVersion" to hvigorVersion,
                "dependencies" to emptyMap<String, String>(),
                "properties" to packingProperties,
            )))
        }
        project.resolve("oh-package.json5").apply {
            writeText(JsonOutput.toJson(json(this) + ("modelVersion" to hvigorVersion)))
        }
        process.harmonyCommand(listOf(ohpm.absolutePath, "install", "--all"), project, environment)
        process.harmonyCommand(hvigor + listOf("--mode", "module", "-p", "module=entry@default", "-p", "buildMode=$mode", "assembleHap", "--no-daemon"), project, environment)

        val hap = project.resolve("entry/build/default/outputs/default/entry-default-unsigned.hap")
        ZipFile(hap).use { zip ->
            check(zip.getEntry("ets/modules.abc") != null) { "The HAP is missing its ArkTS entry" }
            val module = checkNotNull(zip.getEntry("module.json")) { "The HAP is missing its module manifest" }
            val packaged = zip.getInputStream(module).bufferedReader().use { JsonSlurper().parse(it) as Map<*, *> }
            val packagedApp = packaged["app"] as Map<*, *>
            val expectedApp = appIdentity + ("debug" to (mode == "debug"))
            for ((key, expected) in expectedApp) {
                check(packagedApp[key] == expected) { "Expected HAP app.$key to be $expected, found ${packagedApp[key]}" }
            }
            for (name in listOf(libraryName, napi, cpp)) {
                verifyHapFile(zip, "libs/$abi/$name", libraries.resolve(name))
            }
            if (resourceSource != null) {
                for (resource in resourceSource.walkTopDown().filter(File::isFile)) {
                    val path = resource.relativeTo(resourceSource).invariantSeparatorsPath
                    verifyHapFile(zip, "resources/rawfile/$path", resource)
                }
            }
        }
        hap.copyTo(artifact, overwrite = true)
        logger.lifecycle("Verified HAP at $artifact")
    }

    private fun verifyHapFile(zip: ZipFile, path: String, source: File) {
        val entry = checkNotNull(zip.getEntry(path)) { "The HAP is missing $path" }
        val digest = MessageDigest.getInstance("SHA-256")
        DigestInputStream(zip.getInputStream(entry), digest).use { it.transferTo(OutputStream.nullOutputStream()) }
        check(source.sourceHash() == HexFormat.of().formatHex(digest.digest())) { "The HAP changed the contents of $path" }
    }

    private fun prepareRuntime(project: File, sdk: File) {
        val abilityDirectory = project.resolve("entry/src/main/ets/rachel")
        val arktsSources = listOf(composeAbility, harmonyWindowHost, platformViewOverlay, webViewOverlay).mapNotNull { it.orNull?.asFile }
        if (arktsSources.isNotEmpty()) {
            files.copy {
                from(arktsSources)
                into(abilityDirectory)
            }
        }
        qrcodeScanKit.orNull?.asFile?.let { scanKit ->
            abilityDirectory.mkdirs()
            val bootstrap = abilityDirectory.resolve("HarmonyQrcodeBootstrap.ets")
            scanKit.copyTo(abilityDirectory.resolve(scanKit.name), overwrite = true)
            bootstrap.writeText("""
                import { HarmonyQrcodeScanKit } from './HarmonyQrcodeScanKit';

                export function installQrcodeScanKit(bind: (kit: Object) => void): void {
                    bind(new HarmonyQrcodeScanKit());
                }
            """.trimIndent() + "\n")
        }
        val resourceSource = composeResources.orNull?.asFile?.resolve("composeResources")
        if (resourceSource != null) check(resourceSource.isDirectory) { "No assembled Compose resources at $resourceSource" }
        files.sync {
            if (resourceSource != null) from(resourceSource)
            into(project.resolve("entry/src/main/resources/rawfile/composeResources"))
        }
        val libraries = project.resolve("entry/libs/arm64-v8a").apply { mkdirs() }
        val kotlinLibrary = nativeLibrary.get().asFile
        val libraryName = kotlinLibrary.name
        check(libraryName.matches(Regex("lib[\\w-]+\\.so"))) { "Expected a named Kotlin shared library at $kotlinLibrary" }
        val napi = "lib${napiModule.get()}.so"
        val cpp = "libc++_shared.so"
        kotlinLibrary.copyTo(libraries.resolve(libraryName), overwrite = true)
        sdk.resolve("llvm/lib/aarch64-linux-ohos/$cpp").copyTo(libraries.resolve(cpp), overwrite = true)
        process.harmonyCommand(listOf(sdk.resolve("llvm/bin/clang$harmonyExe").absolutePath, "--target=aarch64-linux-ohos", "--sysroot=${sdk.resolve("sysroot")}",
            "-fPIC", "-shared", "-O2", "-Wall", "-Wextra", "-Werror", "-I${nativeHeader.get().asFile.parentFile}", "-L$libraries",
            "-Wl,--no-undefined", "-Wl,-soname,$napi", napiSource.get(), "-l:$libraryName", "-lace_napi.z", "-o",
            libraries.resolve(napi).absolutePath), project)
        // Keep the original linked library for symbolication and leave symbols available to DevEco's debugger.
        if (!prepareDevEco.get() || buildMode.get() == "release") {
            val strip = sdk.resolve("llvm/bin/llvm-strip$harmonyExe")
            process.harmonyCommand(listOf(strip.absolutePath, "--strip-unneeded") +
                listOf(libraryName, napi, cpp).map { libraries.resolve(it).absolutePath }, project)
        }
    }
}
