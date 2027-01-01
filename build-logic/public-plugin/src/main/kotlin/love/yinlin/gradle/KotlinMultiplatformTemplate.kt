package love.yinlin.gradle

import com.android.build.api.dsl.KotlinMultiplatformAndroidLibraryTarget
import love.yinlin.nativebridge.NativeApplicationExtension
import love.yinlin.nativebridge.NativeBridgeExtension
import love.yinlin.nativebridge.NativeDesktopDistribution
import love.yinlin.nativeide.configureNativeForwardDeclarationsIde
import org.gradle.api.NamedDomainObjectContainer
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.gradle.api.Project
import org.gradle.api.artifacts.VersionCatalogsExtension
import org.gradle.api.file.Directory
import org.gradle.api.file.RegularFile
import org.gradle.api.provider.Provider
import org.gradle.api.tasks.SourceSetContainer
import org.gradle.kotlin.dsl.findByType
import org.gradle.kotlin.dsl.getByType
import org.jetbrains.compose.ComposeExtension
import org.jetbrains.compose.desktop.DesktopExtension
import org.jetbrains.compose.desktop.application.dsl.AotMode
import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import org.jetbrains.compose.desktop.application.tasks.AbstractCreateDistributableTask
import org.jetbrains.compose.resources.ResourcesExtension
import org.jetbrains.kotlin.compose.compiler.gradle.ComposeCompilerGradlePluginExtension
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension
import org.jetbrains.kotlin.gradle.plugin.KotlinPlatformType
import org.jetbrains.kotlin.gradle.plugin.KotlinSourceSet
import org.jetbrains.kotlin.gradle.plugin.mpp.apple.swiftimport.SwiftPMImportExtension
import org.jetbrains.kotlin.gradle.plugin.mpp.DisableCacheInKotlinVersion
import org.jetbrains.kotlin.gradle.plugin.mpp.KotlinNativeCacheApi
import org.jetbrains.kotlin.gradle.plugin.mpp.KotlinNativeTarget
import org.jetbrains.kotlin.gradle.plugin.mpp.TestExecutable
import org.jetbrains.kotlin.gradle.targets.js.dsl.KotlinJsTargetDsl
import org.jetbrains.kotlin.gradle.targets.js.dsl.KotlinWasmJsTargetDsl
import org.jetbrains.kotlin.gradle.targets.js.nodejs.NodeJsExec
import org.jetbrains.kotlin.gradle.targets.js.webpack.KotlinWebpackConfig
import org.jetbrains.kotlin.gradle.targets.jvm.KotlinJvmTarget
import org.jetbrains.kotlin.konan.target.Family
import java.util.Base64

private fun Project.configureWasmNodeSkiko(target: KotlinWasmJsTargetDsl) {
    pluginManager.withPlugin("org.jetbrains.compose") {
        val script = checkNotNull(KotlinMultiplatformTemplate::class.java.getResourceAsStream("skiko-node-preload.mjs")).use { it.readBytes() }
        val preload = "--import=data:text/javascript;base64,${Base64.getEncoder().encodeToString(script)}"
        tasks.withType(NodeJsExec::class.java).configureEach {
            if (compilation.target.name == target.name) nodeArgs.add(preload)
        }
        target.nodejs {
            testTask { nodeJsArgs.add(preload) }
        }
    }
}

class NativeSourceSetReference internal constructor(resolve: () -> KotlinSourceSet) {
    internal val actions = mutableListOf<KotlinSourceSet.() -> Unit>()
    internal val sourceSet: KotlinSourceSet by lazy { resolve().apply { actions.forEach { it(this) } } }
}

class KotlinMultiplatformSourceSetsScope(
    p: Project,
    private val extension: KotlinMultiplatformExtension,
    private val set: NamedDomainObjectContainer<KotlinSourceSet>
) : KotlinSourceSetsScope(p, set) {
    private val desktopSources = mutableMapOf<String, NativeSourceSetReference>()
    private val nativeParents = mutableListOf<() -> Unit>()

    val commonMain: KotlinSourceSet by lazy { with(extension) { set.commonMain.get() } }
    val commonTest: KotlinSourceSet by lazy { with(extension) { set.commonTest.get() } }
    val cppMain: KotlinSourceSet by lazy { p.getCppMain(set) }
    val cinteropMain: KotlinSourceSet by lazy { set.maybeCreate("cinteropMain") }
    val nativeMain = NativeSourceSetReference { set.maybeCreate("nativeMain") }
    val nativeTest = NativeSourceSetReference { set.maybeCreate("nativeTest") }
    val nativeDesktopMain = NativeSourceSetReference { set.maybeCreate("nativeDesktopMain") }
    val nativeDesktopTest = NativeSourceSetReference { set.maybeCreate("nativeDesktopTest") }
    val harmonyMain = NativeSourceSetReference { set.getByName("harmonyMain") }
    val harmonyTest = NativeSourceSetReference { set.getByName("harmonyTest") }
    val androidMain: KotlinSourceSet by lazy { with(extension) { set.androidMain.get() } }
    val androidTest: KotlinSourceSet by lazy { set.getByName("androidHostTest") }
    val appleMain: KotlinSourceSet by lazy { with(extension) { set.appleMain.get() } }
    val appleTest: KotlinSourceSet by lazy { with(extension) { set.appleTest.get() } }
    val iosMain: KotlinSourceSet by lazy {
        val sourceSet = with(extension) { set.iosMain.get() }
        extension.targets.withType(KotlinNativeTarget::class.java).configureEach {
            if (konanTarget.family == Family.IOS) {
                compilations.configureEach {
                    if (name == "main" && defaultSourceSet != sourceSet) defaultSourceSet.dependsOn(sourceSet)
                }
            }
        }
        sourceSet
    }
    val iosTest: KotlinSourceSet by lazy { with(extension) { set.iosTest.get() } }
    val desktopMain: KotlinSourceSet by lazy { set.getByName("desktopMain") }
    val desktopTest: KotlinSourceSet by lazy { set.getByName("desktopTest") }
    val webMain: KotlinSourceSet by lazy { with(extension) { set.webMain.get() } }
    val webTest: KotlinSourceSet by lazy { with(extension) { set.webTest.get() } }
    val jsMain: KotlinSourceSet by lazy { with(extension) { set.jsMain.get() } }
    val jsTest: KotlinSourceSet by lazy { with(extension) { set.jsTest.get()} }
    val wasmJsMain: KotlinSourceSet by lazy { with(extension) { set.wasmJsMain.get() } }
    val wasmJsTest: KotlinSourceSet by lazy { with(extension) { set.wasmJsTest.get() } }

    val windowsMain = desktopSource("windowsMain")
    val windowsTest = desktopSource("windowsTest")
    val linuxMain = desktopSource("linuxMain")
    val linuxTest = desktopSource("linuxTest")
    val macosMain = desktopSource("macosMain")
    val macosTest = desktopSource("macosTest")

    val skikoMain: KotlinSourceSet by lazy { set.maybeCreate("skikoMain") }
    val skikoTest: KotlinSourceSet by lazy { set.maybeCreate("skikoTest") }
    val jvmMain: KotlinSourceSet by lazy { set.maybeCreate("jvmMain") }
    val jvmTest: KotlinSourceSet by lazy { set.maybeCreate("jvmTest") }
    val clientMain: KotlinSourceSet by lazy { set.maybeCreate("clientMain") }
    val clientTest: KotlinSourceSet by lazy { set.maybeCreate("clientTest") }
    val posixMain: KotlinSourceSet by lazy { set.maybeCreate("posixMain") }
    val posixTest: KotlinSourceSet by lazy { set.maybeCreate("posixTest") }
    val pcMain: KotlinSourceSet by lazy { set.maybeCreate("pcMain") }
    val pcTest: KotlinSourceSet by lazy { set.maybeCreate("pcTest") }

    private fun desktopSource(name: String): NativeSourceSetReference = NativeSourceSetReference { set.getByName(name) }.also { desktopSources[name] = it }

    operator fun NativeSourceSetReference.invoke(vararg parents: KotlinSourceSet, block: KotlinSourceSet.() -> Unit = {}) {
        actions += {
            parents.forEach { dependsOn(it) }
            block()
        }
    }

    operator fun NativeSourceSetReference.invoke(parent: NativeSourceSetReference, vararg parents: KotlinSourceSet, block: KotlinSourceSet.() -> Unit = {}) {
        actions += {
            dependsOn(parent.sourceSet)
            parents.forEach { dependsOn(it) }
            block()
        }
    }

    operator fun KotlinSourceSet.invoke(parent: NativeSourceSetReference, vararg parents: KotlinSourceSet, block: KotlinSourceSet.() -> Unit = {}) {
        nativeParents += {
            dependsOn(parent.sourceSet)
            parents.forEach { dependsOn(it) }
            block()
        }
    }

    operator fun List<KotlinSourceSet>.invoke(parent: NativeSourceSetReference, vararg parents: KotlinSourceSet, block: KotlinSourceSet.() -> Unit = {}) {
        for (source in this) source(parent, *parents, block = block)
    }

    internal fun configureNativeSources() {
        nativeParents.forEach { it() }
        for (target in extension.targets.withType(KotlinNativeTarget::class.java)) {
            for (compilation in target.compilations) {
                val source = desktopSources[compilation.defaultSourceSet.name] ?: continue
                val shared = if (compilation.name == "main") nativeDesktopMain else nativeDesktopTest
                if (shared.actions.isNotEmpty()) compilation.defaultSourceSet.dependsOn(shared.sourceSet)
                if (source.actions.isNotEmpty()) source.sourceSet
            }
        }
        if (set.findByName("harmonyMain") != null) {
            if (harmonyMain.actions.isNotEmpty()) harmonyMain.sourceSet
            if (harmonyTest.actions.isNotEmpty()) harmonyTest.sourceSet
        }
    }
}

open class KotlinMultiplatformTemplate : KotlinTemplate<KotlinMultiplatformExtension>() {
    private val resourceOptions = NativeResourcesOptions()
    fun resources(block: NativeResourcesOptions.() -> Unit) { resourceOptions.block() }

    private val inHarmonyWorkspace: Boolean
        get() = owner.gradle.extensions.extraProperties.has("rachel.harmony.projects")

    /** Whether this module may register its requested desktop Kotlin/Native targets. */
    private val nativeDesktopTargetsEnabled: Boolean
        get() = !inHarmonyWorkspace && (defaults.native.composeEnabled ||
            (!owner.pluginManager.hasPlugin("love.yinlin.native-bridge") &&
                !owner.pluginManager.hasPlugin("org.jetbrains.kotlin.plugin.compose")))

    internal val interopSettings = KotlinMultiplatformInterop()
    fun interop(block: KotlinMultiplatformInterop.() -> Unit) { interopSettings.block() }

    // SourceSets
    private var sourceBlock: KotlinMultiplatformSourceSetsScope.() -> Unit = {}
    fun sources(block: KotlinMultiplatformSourceSetsScope.() -> Unit) {
        val previous = sourceBlock
        sourceBlock = {
            previous()
            block()
        }
    }
    internal fun KotlinMultiplatformSourceSetsScope.source() { sourceBlock(this) }

    private fun Project.configureComposeTest(kotlin: KotlinMultiplatformExtension) {
        val desktop = kotlin.targets.findByName("desktop") as? KotlinJvmTarget
        val platformTests = listOf("desktop", "js", "wasmJs", "iosSimulatorArm64", "windows", "linux", "macos").mapNotNull { name ->
            kotlin.targets.findByName(name)?.compilations?.findByName("test")?.defaultSourceSet
        }
        if (platformTests.isEmpty()) return

        val catalog = extensions.getByType<VersionCatalogsExtension>().named("libs")
        val commonTest = kotlin.sourceSets.getByName("commonTest")
        val composeTest = kotlin.sourceSets.create("composeTest") {
            dependsOn(commonTest)
            dependencies {
                implementation(catalog.findLibrary("test").get())
                implementation(catalog.findLibrary("compose-ui-test").get())
            }
        }
        if (desktop != null && harmonyTarget) configureHarmonyHostCompilation(desktop, commonTest)
        for (platformTest in platformTests) platformTest.dependsOn(composeTest)
    }

    private fun Project.configureHarmonyHostCompilation(desktop: KotlinJvmTarget, commonTest: KotlinSourceSet) {
        // Capture the ordinary JVM test sources before desktopTest inherits composeTest.
        val desktopTest = desktop.compilations.getByName("test")
        val ordinaryTests = setOf(commonTest, desktopTest.defaultSourceSet) + desktopTest.allKotlinSourceSets
        val main = desktop.compilations.getByName("main")
        val compilation = desktop.compilations.create("harmonyHostTest") { associateWith(main) }
        val hostTest = compilation.defaultSourceSet
        for (source in ordinaryTests) {
            hostTest.kotlin.source(source.kotlin)
            hostTest.resources.source(source.resources)
        }
        val dependencyConfigurations = listOf(
            hostTest.apiConfigurationName to ordinaryTests.map { it.apiConfigurationName },
            hostTest.implementationConfigurationName to ordinaryTests.map { it.implementationConfigurationName },
            hostTest.compileOnlyConfigurationName to ordinaryTests.map { it.compileOnlyConfigurationName },
            hostTest.runtimeOnlyConfigurationName to ordinaryTests.map { it.runtimeOnlyConfigurationName },
        )
        for ((destination, sources) in dependencyConfigurations) {
            configurations.named(destination) {
                extendsFrom(*sources.map(configurations::getByName).toTypedArray())
            }
        }
        desktop.testRuns.create("harmonyHost") { setExecutionSourceFrom(compilation) }
    }

    // Android
    private var androidBlock: KotlinMultiplatformAndroidLibraryTarget.() -> Unit = {}
    fun android(block: KotlinMultiplatformAndroidLibraryTarget.() -> Unit) {
        val previous = androidBlock
        androidBlock = {
            previous()
            block()
        }
    }
    internal fun KotlinMultiplatformAndroidLibraryTarget.android() { androidBlock(this) }

    // iOS
    var iosTarget: Boolean = true
    private var iosBlock: KotlinNativeTarget.() -> Unit = {}
    fun ios(block: KotlinNativeTarget.() -> Unit) {
        val previous = iosBlock
        iosBlock = {
            previous()
            block()
        }
    }
    internal fun KotlinNativeTarget.ios() { iosBlock(this) }
    var iosFrameworkBaseName: String? = null
    var iosFrameworkIsStatic: Boolean? = null

    // Desktop
    var desktopTarget: Boolean = true
    private var desktopBlock: KotlinJvmTarget.() -> Unit = {}
    fun desktop(block: KotlinJvmTarget.() -> Unit) {
        val previous = desktopBlock
        desktopBlock = {
            previous()
            block()
        }
    }
    internal fun KotlinJvmTarget.desktop() { desktopBlock(this) }
    var desktopPackage: DesktopPackage? = null
    fun desktopPackage(block: DesktopPackage.() -> Unit) {
        desktopPackage = DesktopPackage().apply(block)
    }

    private val desktopApplicationName get() = desktopPackage?.packageName ?: uniqueSafeName

    val desktopReleaseDirectoryName: String
        get() = if (defaults.platform == BuildPlatform.Mac) "$desktopApplicationName.app" else desktopApplicationName

    val desktopReleaseDistribution: Provider<Directory>
        get() {
            val directoryName = desktopReleaseDirectoryName
            return owner.tasks.named("createReleaseDistributable", AbstractCreateDistributableTask::class.java)
                .flatMap { it.destinationDir.dir(directoryName) }
        }

    val desktopReleaseExecutable: Provider<RegularFile>
        get() {
            val path = when (defaults.platform) {
                BuildPlatform.Windows -> "$desktopApplicationName.exe"
                BuildPlatform.Linux -> "bin/$desktopApplicationName"
                BuildPlatform.Mac -> "Contents/MacOS/$desktopApplicationName"
            }
            return desktopReleaseDistribution.map { it.file(path) }
        }

    // Web
    fun browserDistribution(target: BrowserArtifactTarget): Provider<Directory> = owner.browserDistribution(target)

    var webTarget: Boolean = true
    var webBrowser: Boolean = true
    var webNodeJs: Boolean = false
    var webExecutable: Boolean? = null
    var webTestHeadless: Boolean = true
    private var wasmJsBlock: KotlinWasmJsTargetDsl.() -> Unit = {}
    fun wasmJs(block: KotlinWasmJsTargetDsl.() -> Unit) {
        val previous = wasmJsBlock
        wasmJsBlock = {
            previous()
            block()
        }
    }
    internal fun KotlinWasmJsTargetDsl.wasmJs() { wasmJsBlock(this) }
    private var jsBlock: KotlinJsTargetDsl.() -> Unit = {}
    fun js(block: KotlinJsTargetDsl.() -> Unit) {
        val previous = jsBlock
        jsBlock = {
            previous()
            block()
        }
    }
    internal fun KotlinJsTargetDsl.js() { jsBlock(this) }
    private var webpackBlock: KotlinWebpackConfig.() -> Unit = {}
    fun webpack(block: KotlinWebpackConfig.() -> Unit) {
        val previous = webpackBlock
        webpackBlock = {
            previous()
            block()
        }
    }
    internal fun KotlinWebpackConfig.webpack() { webpackBlock(this) }

    fun webDevProxy(port: Int, outputFileName: String) {
        val proxy = owner.tasks.register("prepareWebDevProxy", PrepareWebDevProxy::class.java) {
            script.set(checkNotNull(PrepareWebDevProxy::class.java.getResource("${PrepareWebDevProxy.PROXY_JS_NAME}.js")).readText())
            outputDirectory.set(owner.layout.buildDirectory.dir(PrepareWebDevProxy.PROXY_JS_NAME))
        }
        val directory = proxy.flatMap { it.outputDirectory }

        owner.tasks.matching { it.name in listOf("jsBrowserDevelopmentRun", "wasmJsBrowserDevelopmentRun") }.configureEach {
            dependsOn(proxy)
        }

        webpack {
            this.outputFileName = outputFileName
            devServer?.let { server ->
                server.port = port
                server.client?.overlay = false
                configDirectory = directory.get().asFile
            }
        }
    }

    // DesktopNative
    private var composeDesktopPackageBlock: (NativeDesktopDistribution.() -> Unit)? = null

    val nativeDesktopReleaseArchive: Provider<RegularFile>
        get() {
            val application = owner.extensions.getByType<NativeApplicationExtension>()
            return owner.providers.provider { application.hostReleaseArchive }.flatMap { it }
        }

    fun composeDesktopPackage(block: NativeDesktopDistribution.() -> Unit) {
        val previous = composeDesktopPackageBlock
        composeDesktopPackageBlock = {
            previous?.invoke(this)
            block()
        }
    }

    var nativeDesktopTarget: Boolean = false
    var harmonyTarget: Boolean = false
    private val harmonyBlocks = mutableListOf<KotlinNativeTarget.() -> Unit>()
    private var harmonyApplicationOptions: HarmonyApplicationTemplate? = null

    fun harmony(block: KotlinNativeTarget.() -> Unit) { harmonyBlocks.add(block) }

    fun harmonyApplication(block: HarmonyApplicationTemplate.() -> Unit) {
        val options = harmonyApplicationOptions ?: HarmonyApplicationTemplate().also { harmonyApplicationOptions = it }
        options.block()
    }
    private var windowsTargetOverride: Boolean? = null
    private var linuxTargetOverride: Boolean? = null
    private var macosTargetOverride: Boolean? = null
    var windowsTarget: Boolean
        get() = windowsTargetOverride ?: nativeDesktopTarget
        set(value) { windowsTargetOverride = value }
    var linuxTarget: Boolean
        get() = linuxTargetOverride ?: nativeDesktopTarget
        set(value) { linuxTargetOverride = value }
    var macosTarget: Boolean
        get() = macosTargetOverride ?: nativeDesktopTarget
        set(value) { macosTargetOverride = value }
    private var windowsBlock: KotlinNativeTarget.() -> Unit = {}
    fun windows(block: KotlinNativeTarget.() -> Unit) {
        val previous = windowsBlock
        windowsBlock = {
            previous()
            block()
        }
    }
    internal fun KotlinNativeTarget.windows() { windowsBlock(this) }
    private var linuxBlock: KotlinNativeTarget.() -> Unit = {}
    fun linux(block: KotlinNativeTarget.() -> Unit) {
        val previous = linuxBlock
        linuxBlock = {
            previous()
            block()
        }
    }
    internal fun KotlinNativeTarget.linux() { linuxBlock(this) }
    private var macosBlock: KotlinNativeTarget.() -> Unit = {}
    fun macos(block: KotlinNativeTarget.() -> Unit) {
        val previous = macosBlock
        macosBlock = {
            previous()
            block()
        }
    }
    internal fun KotlinNativeTarget.macos() { macosBlock(this) }
    private var nativeBlock: KotlinNativeTarget.() -> Unit = {}
    fun native(block: KotlinNativeTarget.() -> Unit) {
        val previous = nativeBlock
        nativeBlock = {
            previous()
            block()
        }
    }
    internal fun KotlinNativeTarget.native() { nativeBlock(this) }

    final override fun Project.build(extension: KotlinMultiplatformExtension) {
        val exportResources = hasKMPResources
        val composeTestsEnabled = file("src/composeTest").isDirectory
        val harmony = gradle.extensions.extraProperties
        val hasHarmonyApplication = file("hap/entry").isDirectory
        if (harmony.properties["rachel.harmony"] == true) configureNativeForwardDeclarationsIde()
        if (!inHarmonyWorkspace && (windowsTarget || linuxTarget || macosTarget) && harmony.properties["rachel.native.compose"] == true) {
            pluginManager.apply("love.yinlin.native-bridge")
            if (composeTestsEnabled) extensions.getByType<NativeBridgeExtension>().skikoTests()
        }
        if (harmonyTarget && harmony.has("rachel.harmony.konanData") && harmony.get("rachel.harmony.enabled") == true) {
            pluginManager.apply("love.yinlin.harmony-bridge")
            val target = extension.targets.getByName("ohosArm64") as KotlinNativeTarget
            interopSettings.harmonySettings.configure(target)
            harmonyBlocks.forEach { it(target) }
            (harmonyApplicationOptions ?: if (hasHarmonyApplication) HarmonyApplicationTemplate() else null)?.let { options ->
                val napi = options.napiModule.ifBlank { "${uniqueSafeName}_napi" }
                require(napi.matches(Regex("[A-Za-z_][A-Za-z0-9_]*"))) { "Set a valid harmonyApplication.napiModule" }
                pluginManager.apply("love.yinlin.harmony-application")
                val application = extensions.getByType<HarmonyApplication>()
                application.napiModule.set(napi)
                options.sources?.let(application.sources::fileValue)
                application.bundleName.set(options.bundleName ?: defaults.harmony.namespace ?: defaults.namespace)
                application.displayName.set(options.displayName ?: name)
                application.vendor.set(options.vendor)
                application.deviceTypes.set(options.deviceTypes)
                application.permissions.set(options.permissions)
                application.backgroundModes.set(options.backgroundModes)
                application.pages.set(options.pages)
                application.deepLinks.set(options.deepLinks)
                application.devEcoModelVersion.set(options.devEcoModelVersion)
                target.binaries.sharedLib(org.jetbrains.kotlin.gradle.plugin.mpp.NativeBuildType.entries.toSet()) {
                    baseName = options.libraryName ?: uniqueSafeName
                }
            }
        }
        else if (harmonyTarget && harmony.properties["rachel.harmony"] == true) {
            extensions.findByType<HarmonyDistribution>()?.let { distribution ->
                tasks.register(HarmonyApplicationTasks.RunDebug) {
                    group = "application"
                    dependsOn(HarmonyApplicationTasks.InstallRunDebug)
                }
                tasks.register(HarmonyApplicationTasks.RunRelease) {
                    group = "application"
                    dependsOn(HarmonyApplicationTasks.InstallRunRelease)
                }
                ArtifactExports(this).copy(
                    HarmonyApplicationTasks.Publish,
                    distribution.releaseHap,
                    distribution.outputDirectory,
                    distribution.fileName,
                    "发布鸿蒙端安装包",
                ).configure {
                    group = "distribution"
                    dependsOn(distribution.releaseTask)
                }
            }
        }

        composeDesktopPackageBlock?.takeIf { nativeDesktopTargetsEnabled }?.let { block ->
            check(pluginManager.hasPlugin("love.yinlin.native-bridge")) { "composeDesktopPackage requires an active Native Compose bridge" }
            check(windowsTarget || linuxTarget || macosTarget) { "composeDesktopPackage requires an enabled desktop Native target (nativeDesktopTarget, windowsTarget, linuxTarget or macosTarget)" }
            val application = extensions.getByType<NativeApplicationExtension>()
            application.skikoWindow()
            application.desktop {
                packageName = uniqueSafeName
                displayName = uniqueName
                packageVersion = defaults.desktop.packageVersion ?: defaults.publishing.version ?: version.toString()
                vendor = defaults.organization
                author = defaults.publishing.developerName.orEmpty()
                copyright = defaults.copyright
                bundleId = uniqueSafeModuleName.replace('_', '-')
                block(this)
            }
            application.entryPoint.set(application.desktop.entryPoint)
            application.baseName.set(application.desktop.packageName)
            application.arguments.addAll(application.desktop.arguments)
            application.desktop.workingDirectory?.let { application.workingDirectory.set(it) }
        }

        with(extension) {
            compilerOptions {
                useLanguageFeature()
            }

            // Android
            extensions.findByType<KotlinMultiplatformAndroidLibraryTarget>()?.apply {
                namespace = uniqueSafeModuleName
                compileSdk {
                    val [major, minor] = buildDefaults.android.compileSdk
                    version = release(major) {
                        minorApiLevel = minor
                    }
                }
                minSdk = buildDefaults.android.minSdk
                lint.targetSdk = buildDefaults.android.targetSdk

                compilations.configureEach {
                    compileTaskProvider.configure {
                        compilerOptions {
                            jvmTarget.set(JvmTarget.fromTarget(buildDefaults.jvm.androidTarget))
                        }
                    }
                }

                withHostTest {}

                @Suppress("UnstableApiUsage")
                optimization {
                    val proguardDir = androidProguardKMPDir.asFile
                    if (proguardDir.isDirectory) {
                        val proguardFiles = proguardDir.listFiles { it.extension == "pro" }
                        consumerKeepRules.apply {
                            publish = true
                            files(*proguardFiles)
                        }
                    }
                }

                if (exportResources) androidResources.enable = true

                android()
            }

            // iOS
            if (iosTarget) {
                buildList {
                    add(iosArm64())
                    if (buildDefaults.platform == BuildPlatform.Mac) {
                        when (buildDefaults.architecture) {
                            // cmp 自 1.11 起已经停止对 iosX64 的支持
                            // BuildArchitecture.X86_64 -> add(iosX64())
                            BuildArchitecture.AARCH64 -> add(iosSimulatorArm64())
                            else -> { }
                        }
                    }
                }.forEach { target ->
                    target.ios()
                    interopSettings.iosSettings.configureCpp(target)

                    // https://youtrack.jetbrains.com/issue/KT-80715
                    if (buildDefaults.platform == BuildPlatform.Mac &&
                        (defaults.ios.frameworkByDefault || iosFrameworkBaseName != null || iosFrameworkIsStatic != null)) {
                        target.binaries.framework {
                            iosFrameworkBaseName?.let { baseName = it }
                            iosFrameworkIsStatic?.let { isStatic = it }
                            if (buildDefaults.ios.linkUIKit) linkerOpts("-framework", "UIKit")
                            @OptIn(KotlinNativeCacheApi::class)
                            disableNativeCache(
                                version = DisableCacheInKotlinVersion.`2_5_20`,
                                reason = "cache bug",
                                issueUrl = java.net.URI("https://youtrack.jetbrains.com/issue/KT-80715")
                            )
                        }
                    }
                }

                if (buildDefaults.platform == BuildPlatform.Mac) {
                    extensions.findByType<SwiftPMImportExtension>()?.let {
                        interopSettings.iosSettings.configureSwiftPackages(it, iosLocalSPMDir, buildDefaults.ios.target)
                    }
                }
            }

            // Desktop
            if (desktopTarget) {
                val javaTarget = buildDefaults.jvm.target
                jvm("desktop") {
                    compilerOptions {
                        jvmTarget.set(JvmTarget.fromTarget(buildDefaults.jvm.target))
                    }

                    compilations.configureEach {
                        compileJavaTaskProvider?.configure {
                            sourceCompatibility = javaTarget
                            targetCompatibility = javaTarget
                        }
                    }

                    desktop()
                    if (harmonyTarget) {
                        compilations.named("test") {
                            defaultSourceSet.kotlin.srcDir("src/harmonyHostTest/kotlin")
                        }
                        tasks.register("harmonyHostTest") {
                            group = "verification"
                            description = "Run shared and Harmony host tests on the desktop JVM"
                            dependsOn(if (composeTestsEnabled) "desktopHarmonyHostTest" else "desktopTest")
                        }
                    }
                }
            }

            // Web
            if (webTarget) {
                val useWebTestGradleProperty = providers.gradleProperty("rachel.web.test").orNull == "true"
                val enableWebExecutable = (webExecutable ?: defaults.web.executableByDefault) || (webBrowser && useWebTestGradleProperty && pluginManager.hasPlugin("org.jetbrains.compose"))

                wasmJs {
                    compilerOptions {
                        target.set(buildDefaults.web.jsTarget)
                        useLanguageFeature()
                    }

                    if (webBrowser) browser {
                        testTask {
                            useKarma {
                                if (webTestHeadless) useChromeHeadless()
                                else useChrome()
                            }
                        }

                        commonWebpackConfig {
                            cssSupport {
                                enabled.set(true)
                            }

                            webpack()
                        }
                    }
                    if (webNodeJs) {
                        nodejs()
                        owner.configureWasmNodeSkiko(this)
                    }
                    if (enableWebExecutable) binaries.executable()

                    js()
                    wasmJs()
                }

                js {
                    compilerOptions {
                        target.set(buildDefaults.web.jsTarget)
                        useLanguageFeature()
                    }

                    if (webBrowser) browser {
                        testTask {
                            useKarma {
                                if (webTestHeadless) useChromeHeadless()
                                else useChrome()
                            }
                        }

                        commonWebpackConfig {
                            cssSupport {
                                enabled.set(true)
                            }

                            webpack()
                        }
                    }
                    if (webNodeJs) nodejs()
                    if (enableWebExecutable) binaries.executable()

                    js()
                }
            }

            // DesktopNative
            if (nativeDesktopTargetsEnabled) {
                buildList {
                    if (windowsTarget) add(mingwX64("windows") { windows() })
                    if (linuxTarget) add(linuxX64("linux") { linux() })
                    if (macosTarget) add(macosArm64("macos") { macos() })
                }.forEach { target ->
                    target.native()
                }
            }

            // SourceSet
            if (harmonyTarget && targets.none { it.name != "metadata" }) jvm("harmonyTooling")
            KotlinMultiplatformSourceSetsScope(this@build, extension, sourceSets).apply {
                source()
                configureNativeSources()
            }

            if (composeTestsEnabled) this@build.configureComposeTest(this)
            action()
        }

        extensions.findByType<ComposeCompilerGradlePluginExtension>()?.apply {
            val composeCompilerOutput = layout.buildDirectory.dir("composeStability")
            if (buildDefaults.composeReports) {
                reportsDestination.set(composeCompilerOutput)
                metricsDestination.set(composeCompilerOutput)
            }
        }

        if (desktopTarget) registerDesktopProguard(extension.targets.getByName("desktop").compilations.getByName("main"))

        extensions.findByType<ComposeExtension>()?.apply {
            if (exportResources) {
                this.extensions.findByType<ResourcesExtension>()?.apply {
                    publicResClass = true
                    packageOfResClass = "$uniqueSafeModuleName.resources"
                }
            }

            this.extensions.findByType<DesktopExtension>()?.apply {
                val dpkg = desktopPackage
                if (dpkg != null && dpkg.usePlatformPackage()) {
                    application {
                        mainClass = dpkg.mainClass ?: "MainKt"
                        jvmArgs += dpkg.jvmArgs
                        jvmArgs += buildDefaults.jvm.args

                        buildTypes {
                            release {
                                proguard {
                                    version.set(buildDefaults.desktop.proguardVersion)
                                    isEnabled.set(true)
                                    optimize.set(true)
                                    obfuscate.set(true)
                                    joinOutputJars.set(true)

                                    // 自动收集桌面运行时递归项目依赖和项目自身的规则
                                    val compilation = extension.targets.getByName("desktop").compilations.getByName("main")
                                    configurationFiles.from(this@build.desktopProguardFiles(compilation))
                                }

                                if (dpkg.useAOT) {
                                    aot {
                                        mode = AotMode.AotPrebuild
                                        logging = false
                                        exitAppOnAotFailure = true
                                    }
                                }
                            }
                        }

                        nativeDistributions {
                            packageName = dpkg.packageName ?: uniqueSafeName
                            packageVersion = buildDefaults.desktop.packageVersion
                            copyright = buildDefaults.copyright
                            vendor = buildDefaults.organization
                            buildDefaults.desktop.licenseFile?.let { licenseFile.set(project.file(it)) }

                            modules(*dpkg.jvmModules.toTypedArray())

                            stripJreFonts = !dpkg.useJreFonts

                            appResourcesRootDir.set(project.packageResourcesDir)

                            val targetList = mutableListOf<TargetFormat>()

                            if (dpkg.windowsSettings != null) {
                                targetList += TargetFormat.Exe
                                windows {
                                    console = false
                                    exePackageVersion = buildDefaults.desktop.packageVersion
                                    dpkg.windowsSettings!!.invoke(this)
                                }
                            }

                            if (dpkg.linuxSettings != null) {
                                targetList += TargetFormat.Deb
                                linux {
                                    debPackageVersion = buildDefaults.desktop.packageVersion
                                    dpkg.linuxSettings!!.invoke(this)
                                }
                            }

                            if (dpkg.macosSettings != null) {
                                targetList += TargetFormat.Pkg
                                macOS {
                                    pkgPackageVersion = buildDefaults.desktop.packageVersion
                                    dpkg.macosSettings!!.invoke(this)
                                }
                            }

                            targetFormats(*targetList.toTypedArray())

                            with(dpkg) { onPackage() }
                        }
                    }
                }
            }
        }

        registerNativeResources(extension, resourceOptions)
        configureActions()
        if (harmony.properties["rachel.harmony.ideaProjects"] == true && !inHarmonyWorkspace) {
            // Included builds can request a model without waiting for the root projectsEvaluated event.
            extensions.extraProperties.set("rachel.harmony.ideaSourceRoots", providers.provider {
                val javaSources = extensions.findByType<SourceSetContainer>()
                val roots = extension.targets.filter { it.platformType != KotlinPlatformType.common }
                    .flatMap { target -> target.compilations.flatMap { it.allKotlinSourceSets } }.distinct()
                    .associate { sourceSet ->
                        val java = javaSources?.findByName(sourceSet.name)
                        sourceSet.name to (sourceSet.kotlin.srcDirs + sourceSet.resources.srcDirs +
                            java?.java?.srcDirs.orEmpty() + java?.resources?.srcDirs.orEmpty())
                    }
                roots
            })
        }
        val lightweightNativeTests = findProperty("rachel.repository.lightweightNativeTests") == true
        extension.targets.withType(KotlinNativeTarget::class.java).configureEach {
            if (!harmony.has("rachel.harmony.konanData") || name == "ohosArm64") configureSourceSetCInterops(this)
            if (iosTarget && konanTarget.family == Family.IOS) registerIosCpp(this, interopSettings.iosSettings.sources)
            if (harmonyTarget && name == "ohosArm64") registerHarmonyCpp(this, interopSettings.harmonySettings.sources)
            if (lightweightNativeTests && konanTarget.name in setOf("mingw_x64", "linux_x64", "macos_arm64", "macos_x64")) {
                binaries.withType(TestExecutable::class.java).configureEach {
                    debuggable = false
                    optimized = false
                    freeCompilerArgs += "-enable-assertions"
                }
            }
        }
        if (!harmony.has("rachel.harmony.konanData")) {
            val desktopMain = extension.targets.findByName("desktop")?.compilations?.findByName("main")
            registerDesktopNative(desktopNativeKMPSourceDir, "desktopJar", interopSettings.desktopSources(), desktopMain?.let { inheritedCppSource(it) })
            if (nativeDesktopTargetsEnabled) {
                interopSettings.configureNative(extension)
                registerNativeCpp(extension, interopSettings.nativeSettings::resolveSources)
            }
        }
    }
}
