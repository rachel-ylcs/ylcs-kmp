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
import org.gradle.api.provider.ListProperty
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
import java.net.URI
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
    val toolsUrl = harmonyToolsSource(repository, "url")
    val toolsDigest = harmonyToolsSource(repository, "sha256")
    tasks.withType(BuildHarmonyHap::class.java).configureEach {
        val owner = this@configureHarmonyHapDefaults
        minSdk.convention(owner.provider { harmony.minSdk })
        compileSdk.convention(owner.provider { harmony.compileSdk })
        targetSdk.convention(owner.provider { harmony.targetSdk ?: harmony.compileSdk })
        sdkManifest.convention(owner.layout.file(nativeSdk.map { it.resolve("oh-uni-package.json") }))
        if (vendor != null) hvigorHome.convention(owner.layout.dir(owner.provider {
            vendor.resolve("hvigor-home$harmonyCacheSuffix")
        }))
        commandLineTools.convention(owner.layout.dir(tools))
        packagingSdk.convention(owner.layout.dir(owner.providers.environmentVariable("DEVECO_SDK_HOME").map(repository::resolve)))
        commandLineToolsUrl.convention(toolsUrl)
        commandLineToolsDigest.convention(toolsDigest)
        commandLineToolsArchive.fileProvider(owner.providers.gradleProperty("harmony.commandLineTools.archive").map(repository::resolve))
        managedCommandLineTools.fileValue((vendor ?: repository.resolve("vendor/open-harmony")).resolve("command-line-tools/$harmonyHost"))
        offlineTools.convention(owner.gradle.startParameter.isOffline)
    }
}

@DisableCachingByDefault(because = "HAP builds use a locally installed DevEco toolchain")
abstract class BuildHarmonyHap @Inject constructor(
    private val process: ExecOperations,
    private val files: FileSystemOperations,
) : DefaultTask() {
    @get:Input abstract val buildMode: Property<String>
    @get:Input abstract val runtimeOS: Property<String>
    @get:Input abstract val bundleName: Property<String>
    @get:Input abstract val versionName: Property<String>
    @get:Input abstract val versionCode: Property<Int>
    @get:Input abstract val displayName: Property<String>
    @get:Input abstract val vendor: Property<String>
    @get:Input abstract val deviceTypes: ListProperty<String>
    @get:Input abstract val permissions: ListProperty<String>
    @get:Input abstract val backgroundModes: ListProperty<String>
    @get:Input abstract val pages: ListProperty<String>
    @get:Input abstract val deepLinks: ListProperty<String>
    @get:Input abstract val devEcoModelVersion: Property<String>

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
    @get:Optional @get:InputDirectory abstract val packagingSdk: DirectoryProperty
    @get:Internal abstract val commandLineToolsUrl: Property<String>
    @get:Optional @get:Input abstract val commandLineToolsDigest: Property<String>
    @get:Optional @get:InputFile abstract val commandLineToolsArchive: RegularFileProperty
    @get:Internal abstract val managedCommandLineTools: DirectoryProperty
    @get:Internal abstract val offlineTools: Property<Boolean>
    @get:Optional @get:OutputFile abstract val outputHap: RegularFileProperty
    @get:Optional @get:OutputFile abstract val outputApp: RegularFileProperty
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

    private fun projectExclusions(): List<String> = listOf(
        "**/.idea/**", "**/.hvigor/**", "**/oh_modules/**", "**/build/**", "**/local.properties", "**/oh-package-lock.json5",
        "entry/libs/**/*.so", "entry/src/main/ets/rachel/**", "entry/src/main/resources/rawfile/composeResources/**",
        "AppScope/app.json5", "AppScope/resources/base/element/string.json", "build-profile.json5", "oh-package.json5",
        "hvigor/hvigor-config.json5", "entry/build-profile.json5", "entry/oh-package.json5", "entry/src/main/module.json5",
        "entry/src/main/resources/base/element/color.json", "entry/src/main/resources/base/profile/main_pages.json",
        "entry/src/main/cpp/types/lib${napiModule.get()}/oh-package.json5",
    )

    private fun File.writeConfig(path: String, content: Map<String, Any?>) {
        val file = resolve(path)
        val text = JsonOutput.prettyPrint(JsonOutput.toJson(content)) + "\n"
        if (file.isFile && file.readText() == text) return
        file.parentFile.mkdirs()
        file.writeText(text)
    }

    private fun writeToolProfiles(project: File, modelVersion: String) {
        val level = if (buildMode.get() == "debug" && !prepareDevEco.get()) "standard" else "ultimate"
        project.writeConfig("hvigor/hvigor-config.json5", mapOf(
            "modelVersion" to modelVersion, "dependencies" to emptyMap<String, String>(),
            "properties" to mapOf("ohos.pack.compressLevel" to level),
        ))
        project.writeConfig("oh-package.json5", mapOf("name" to "rachel-harmony", "version" to "1.0.0", "modelVersion" to modelVersion))
    }

    private fun writeProjectProfiles(project: File, sdkVersion: String, appIdentity: Map<String, Any>) {
        val icon = "\$media:app_icon"
        val label = "\$string:app_name"
        project.writeConfig("AppScope/app.json5", mapOf("app" to appIdentity + mapOf("vendor" to vendor.get(), "icon" to icon, "label" to label)))
        project.writeConfig("AppScope/resources/base/element/string.json", mapOf("string" to listOf(mapOf("name" to "app_name", "value" to displayName.get()))))

        val profile = project.resolve("build-profile.json5")
        val existingApp = if (prepareDevEco.get() && profile.isFile) json5(profile)["app"] as? Map<*, *> else null
        val existingProducts = existingApp?.get("products") as? List<*>
        val existingProduct = existingProducts.orEmpty().filterIsInstance<Map<*, *>>().firstOrNull { it["name"] == "default" }
        val product = mutableMapOf<String, Any>(
            "name" to "default", "runtimeOS" to runtimeOS.get(), "compileSdkVersion" to sdkVersion,
            "compatibleSdkVersion" to profileVersion(minSdk.get()),
            "targetSdkVersion" to if (targetSdk.get() == compileSdk.get()) sdkVersion else profileVersion(targetSdk.get()),
        )
        existingProduct?.get("signingConfig")?.let { product["signingConfig"] = it }
        val app = mutableMapOf<String, Any>(
            "products" to listOf(product), "buildModeSet" to listOf(mapOf("name" to "debug"), mapOf("name" to "release")),
        )
        existingApp?.get("signingConfigs")?.let { app["signingConfigs"] = it }
        project.writeConfig("build-profile.json5", mapOf(
            "app" to app, "modules" to listOf(mapOf(
                "name" to "entry", "srcPath" to "./entry", "targets" to listOf(mapOf("name" to "default", "applyToProducts" to listOf("default"))),
            )),
        ))
        project.writeConfig("entry/build-profile.json5", mapOf(
            "apiType" to "stageMode", "buildOption" to mapOf("nativeLib" to mapOf("debugSymbol" to mapOf("strip" to false))),
            "targets" to listOf(mapOf("name" to "default")),
        ))
        val napi = "lib${napiModule.get()}"
        project.writeConfig("entry/oh-package.json5", mapOf(
            "name" to "entry", "version" to "1.0.0", "dependencies" to mapOf("$napi.so" to "file:./src/main/cpp/types/$napi"),
        ))
        project.writeConfig("entry/src/main/cpp/types/$napi/oh-package.json5", mapOf("name" to "$napi.so", "version" to "1.0.0", "types" to "./index.d.ts"))

        val home = mapOf("entities" to listOf("entity.system.home"), "actions" to listOf("ohos.want.action.home"))
        val links = deepLinks.get().map { value ->
            val uri = URI(value)
            require(uri.scheme != null && uri.host != null && uri.rawAuthority == uri.host && uri.rawPath.isNullOrEmpty() && uri.rawQuery == null && uri.rawFragment == null) {
                "Expected a HarmonyOS deep link scheme and host: $value"
            }
            mapOf("scheme" to uri.scheme, "host" to uri.host)
        }
        val skills = if (links.isEmpty()) listOf(home) else listOf(home, mapOf(
            "entities" to listOf("entity.system.browsable"), "actions" to listOf("ohos.want.action.viewData"), "uris" to links,
        ))
        project.writeConfig("entry/src/main/module.json5", mapOf("module" to mapOf(
            "name" to "entry", "type" to "entry", "mainElement" to "EntryAbility", "deviceTypes" to deviceTypes.get(),
            "deliveryWithInstall" to true, "compressNativeLibs" to true, "extractNativeLibs" to true,
            "requestPermissions" to permissions.get().map { mapOf("name" to it) }, "pages" to "\$profile:main_pages",
            "abilities" to listOf(mapOf(
                "name" to "EntryAbility", "srcEntry" to "./ets/entryability/EntryAbility.ets", "icon" to icon, "label" to label,
                "startWindowIcon" to icon, "startWindowBackground" to "\$color:start_window_background", "exported" to true,
                "skills" to skills, "backgroundModes" to backgroundModes.get(),
            )),
        )))
        val base = "entry/src/main/resources/base"
        project.writeConfig("$base/element/color.json", mapOf("color" to listOf(mapOf("name" to "start_window_background", "value" to "#FFFFFF"))))
        project.writeConfig("$base/profile/main_pages.json", mapOf("src" to pages.get()))
        writeToolProfiles(project, devEcoModelVersion.get())
    }

    @TaskAction
    fun assemble() {
        val manifest = sdkManifest.get().asFile
        val sdk = manifest.parentFile
        val nativeSdk = requireHarmonyCompileSdk(manifest, compileSdk.get())
        val sourceProject = sources.get().asFile
        check(runtimeOS.get() == "HarmonyOS") { "HarmonyOS HAP packaging requires harmony.runtimeOS=HarmonyOS" }
        val minApi = minSdk.get()
        val mode = buildMode.get()
        check(mode in setOf("debug", "release")) { "Unknown HarmonyOS build mode: $mode" }
        val compileApi = compileSdk.get()
        val targetApi = targetSdk.get()
        check(minApi in 1 .. targetApi && targetApi <= compileApi) {
            "Expected 1 <= harmony.minSdk ($minApi) <= harmony.targetSdk ($targetApi) <= harmony.compileSdk ($compileApi)"
        }
        val appIdentity = mapOf("bundleName" to bundleName.get(), "versionCode" to versionCode.get(), "versionName" to versionName.get())
        require(bundleName.get().matches(Regex("[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z0-9_]+)+"))) { "Invalid HarmonyOS bundle name" }
        if (prepareDevEco.get()) {
            val version = nativeSdk["platformVersion"] as? String ?: profileVersion(compileApi)
            writeProjectProfiles(sourceProject, version, appIdentity)
            prepareRuntime(sourceProject, sdk)
            logger.lifecycle("Prepared DevEco Studio project at $sourceProject")
            return
        }
        val artifact = outputHap.get().asFile
        val output = artifact.parentFile
        val project = output.resolve("project")
        val kotlinLibrary = nativeLibrary.get().asFile
        val externalSdk = packagingSdk.orNull?.asFile
        val ide = sdk.parentFile.parentFile.parentFile.parentFile
        val canReuseIde = harmonyWindows && ide.resolve("tools/hvigor/bin/hvigorw.js").isFile &&
            ide.resolve("tools/ohpm/bin/ohpm.bat").isFile && ide.resolve("sdk/default/sdk-pkg.json").isFile
        val cachedTools = if (commandLineToolsDigest.isPresent) null else
            cachedHarmonyCommandLineTools(managedCommandLineTools.get().asFile, compileApi, qrcodeScanKit.isPresent, externalSdk)
        val tools = commandLineTools.orNull?.asFile?.canonicalFile ?: cachedTools ?: if (canReuseIde && !commandLineToolsDigest.isPresent) null else {
            installHarmonyCommandLineTools(managedCommandLineTools.get().asFile, commandLineToolsUrl.orNull, commandLineToolsDigest.orNull,
                commandLineToolsArchive.orNull?.asFile, offlineTools.get(), compileApi, qrcodeScanKit.isPresent, process, files, externalSdk)
        }
        val windowsCli = if (harmonyWindows) ".bat" else ""
        val installed = tools ?: ide
        val node = if (tools == null) installed.resolve("tools/node") else tools.resolve(if (harmonyWindows) "tool/node" else "tool/node/bin")
        val hvigor = if (tools == null) listOf(node.resolve("node.exe").absolutePath, installed.resolve("tools/hvigor/bin/hvigorw.js").absolutePath)
        else listOf(tools.resolve("bin/hvigorw$windowsCli").absolutePath)
        val ohpm = if (tools == null) installed.resolve("tools/ohpm/bin/ohpm.bat") else tools.resolve("bin/ohpm$windowsCli")
        check((tools != null || harmonyWindows) && ohpm.isFile && hvigor.all { File(it).isFile }) {
            "HAP assembly needs DevEco tools for this host. Set -Pharmony.commandLineTools or DEVECO_COMMAND_LINE_TOOLS_HOME."
        }
        val sdkHome = externalSdk ?: installed.resolve("sdk")
        val sdkPackage = sdkHome.resolve("default/sdk-pkg.json")
        check(sdkPackage.isFile) { "HarmonyOS packaging needs the full DevEco SDK at $sdkHome" }
        if (qrcodeScanKit.isPresent) {
            check(sdkHome.resolve("default/hms/ets/kits/@kit.ScanKit.d.ts").isFile) {
                "The HarmonyOS DevEco SDK at $sdkHome lacks Scan Kit"
            }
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
        writeProjectProfiles(project, version, appIdentity)
        prepareRuntime(project, sdk)
        val resourceSource = composeResources.orNull?.asFile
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
        writeToolProfiles(project, hvigorVersion)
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
        outputApp.orNull?.asFile?.let { appArtifact ->
            process.harmonyCommand(hvigor + listOf("--mode", "project", "-p", "product=default", "-p", "buildMode=$mode", "assembleApp", "--no-daemon"), project, environment)
            val app = project.resolve("build/outputs/default/project-default-unsigned.app")
            app.copyTo(appArtifact, overwrite = true)
            logger.lifecycle("Assembled APP at $appArtifact")
        }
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
        val scanKit = qrcodeScanKit.orNull?.asFile
        files.sync {
            from(arktsSources + listOfNotNull(scanKit))
            into(abilityDirectory)
            if (scanKit != null) preserve { include("HarmonyQrcodeBootstrap.ets") }
        }
        if (scanKit != null) {
            abilityDirectory.mkdirs()
            val bootstrap = abilityDirectory.resolve("HarmonyQrcodeBootstrap.ets")
            val text = """
                import { HarmonyQrcodeScanKit } from './HarmonyQrcodeScanKit';

                export function installQrcodeScanKit(bind: (kit: Object) => void): void {
                    bind(new HarmonyQrcodeScanKit());
                }
            """.trimIndent() + "\n"
            if (!bootstrap.isFile || bootstrap.readText() != text) bootstrap.writeText(text)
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
        val currentLibraries = setOf(libraries.resolve(libraryName), libraries.resolve(napi), libraries.resolve(cpp))
        files.delete {
            delete(libraries.listFiles().orEmpty().filter { it.isFile && it.extension == "so" && it !in currentLibraries })
        }
    }
}
