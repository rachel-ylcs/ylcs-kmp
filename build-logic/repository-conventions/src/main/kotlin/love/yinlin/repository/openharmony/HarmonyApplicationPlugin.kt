package love.yinlin.repository.openharmony

import love.yinlin.gradle.BuildDefaults
import love.yinlin.gradle.HarmonyApplication
import love.yinlin.gradle.HarmonyApplicationTasks
import love.yinlin.repository.RepositoryVersions
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.artifacts.ProjectDependency
import org.gradle.kotlin.dsl.register
import org.jetbrains.kotlin.gradle.ComposeKotlinGradlePluginApi
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension
import org.jetbrains.kotlin.gradle.plugin.mpp.KotlinNativeTarget
import org.jetbrains.kotlin.gradle.plugin.mpp.NativeBuildType
import org.jetbrains.kotlin.gradle.plugin.mpp.SharedLibrary
import org.jetbrains.kotlin.gradle.plugin.mpp.resources.KotlinTargetResourcesPublication
import java.io.File

@OptIn(ComposeKotlinGradlePluginApi::class)
class HarmonyApplicationPlugin : Plugin<Project> {
    override fun apply(project: Project) {
        project.pluginManager.apply("love.yinlin.harmony-bridge")
        val shared = project.gradle.extensions.extraProperties
        if (shared.get("rachel.harmony.enabled") != true) return
        val sdkVersions = BuildDefaults.Harmony().apply {
            useHarmonySdkProfile(shared.get("rachel.harmony.sdkProfile") as Map<*, *>)
        }
        val directory = shared.get("rachel.harmony.directory") as File
        val signingDirectory = directory.parentFile.harmonySigningDirectory()
        val application = project.extensions.create("harmonyApplication", HarmonyApplication::class.java)
        application.sources.convention(project.layout.projectDirectory.dir("hap"))
        project.configureHarmonyHapDefaults(sdkVersions)
        fun arktsSource(module: String, path: String) = project.providers.provider {
            val sources = listOf("commonMainImplementation", "commonMainApi", "harmonyMainImplementation", "harmonyMainApi")
            val usesModule = sources.any { source ->
                project.configurations.findByName(source)?.allDependencies?.withType(ProjectDependency::class.java)
                    ?.any { it.path == module } == true
            }
            if (usesModule) directory.parentFile.resolve(path) else null
        }
        project.tasks.withType(BuildHarmonyHap::class.java).configureEach {
            sources.set(application.sources)
            bundleName.set(project.providers.gradleProperty("harmony.bundleName").orElse(application.bundleName))
            displayName.set(application.displayName)
            vendor.set(application.vendor)
            deviceTypes.set(application.deviceTypes)
            permissions.set(application.permissions)
            backgroundModes.set(application.backgroundModes)
            pages.set(application.pages)
            deepLinks.set(application.deepLinks)
            devEcoModelVersion.set(application.devEcoModelVersion)
            versionName.set(RepositoryVersions.current)
            versionCode.set(RepositoryVersions.code)
            runtimeOS.convention(project.providers.gradleProperty("harmony.runtimeOS").orElse("HarmonyOS"))
            composeResources.set(application.composeResources)
            composeAbility.fileProvider(arktsSource(":ylcs-module:compose:app", "ylcs-module/compose/app/src/harmonyMain/arkts/ComposeAbility.ets"))
            harmonyWindowHost.fileProvider(arktsSource(":ylcs-module:compose:app", "ylcs-module/compose/app/src/harmonyMain/arkts/HarmonyWindowHost.ets"))
            val platformViewSource = "ylcs-module/compose/platform-view/src/harmonyMain/arkts/HarmonyPlatformViewOverlay.ets"
            platformViewOverlay.fileProvider(arktsSource(":ylcs-module:compose:platform-view", platformViewSource)
                .orElse(arktsSource(":ylcs-module:compose:components:webview", platformViewSource)))
            webViewOverlay.fileProvider(arktsSource(":ylcs-module:compose:components:webview", "ylcs-module/compose/components/webview/src/harmonyMain/arkts/HarmonyWebViewOverlay.ets"))
            qrcodeScanKit.fileProvider(arktsSource(":ylcs-module:compose:components:qrcode", "ylcs-module/compose/components/qrcode/src/harmonyMain/arkts/HarmonyQrcodeScanKit.ets"))
            napiModule.set(application.napiModule)
            napiSource.set(application.napiModule.map { "entry/src/main/cpp/$it.c" })
        }
        val devEcoMode = project.providers.gradleProperty("harmony.devEcoBuildMode").map { mode ->
            require(mode == "debug" || mode == "release") { "Unsupported DevEco build mode: $mode" }
            mode
        }.orElse("debug")
        val prepareDevEco = project.tasks.register<BuildHarmonyHap>(HarmonyApplicationTasks.PrepareDevEco) {
            group = "build"
            description = "Prepare native libraries and generated sources for DevEco Studio"
            buildMode.set(devEcoMode)
            prepareDevEco.set(true)
        }

        val variants = mapOf(
            NativeBuildType.DEBUG to Triple(HarmonyApplicationTasks.AssembleDebug, HarmonyApplicationTasks.InstallRunDebug, HarmonyApplicationTasks.SignDebug),
            NativeBuildType.RELEASE to Triple(HarmonyApplicationTasks.AssembleRelease, HarmonyApplicationTasks.InstallRunRelease, HarmonyApplicationTasks.SignRelease),
        )
        val buildTasks = variants.mapValues { (type, names) ->
            val mode = type.name.lowercase()
            val assemble = project.tasks.register<BuildHarmonyHap>(names.first) {
                group = "build"
                description = "Package the $mode HarmonyOS ARM64 shared library as a HAP"
                buildMode.set(mode)
                val path = if (type == NativeBuildType.DEBUG) "hap" else "hap/release"
                outputHap.set(project.layout.buildDirectory.file("$path/${project.name}-unsigned.hap"))
                if (type == NativeBuildType.RELEASE) outputApp.set(project.layout.buildDirectory.file("$path/${project.name}-unsigned.app"))
            }
            val sign = project.tasks.register<SignHarmonyHap>(names.third) {
                group = "build"
                description = "Sign the $mode HAP with the configured certificate and provisioning profile"
                signingMode.set(type.name)
                inputHap.set(assemble.flatMap { it.outputHap })
                sdkManifest.set(assemble.flatMap { it.sdkManifest })
                localSigningDirectory.fileValue(signingDirectory)
                val path = if (type == NativeBuildType.DEBUG) "hap" else "hap/release"
                signedHap.set(project.layout.buildDirectory.file("$path/${project.name}-signed.hap"))
                outputs.upToDateWhen { false }
            }
            project.tasks.register<RunHarmonyHap>(names.second) {
                group = "application"
                description = "Install and run the $mode HAP on the configured HarmonyOS device"
                configureRunHarmonyHap(project, sign)
            }
            assemble
        }
        val releaseAssemble = buildTasks.getValue(NativeBuildType.RELEASE)
        project.tasks.register<SignHarmonyHap>(HarmonyApplicationTasks.SignReleaseApp) {
            group = "build"
            description = "Sign the release HarmonyOS App Pack (.app) with the configured certificate and provisioning profile"
            signingMode.set(NativeBuildType.RELEASE.name)
            inputHap.set(releaseAssemble.flatMap { it.outputApp })
            sdkManifest.set(releaseAssemble.flatMap { it.sdkManifest })
            localSigningDirectory.fileValue(signingDirectory)
            signedHap.set(project.layout.buildDirectory.file("hap/release/${project.name}-signed.app"))
            outputs.upToDateWhen { false }
        }

        project.pluginManager.withPlugin("org.jetbrains.kotlin.multiplatform") {
            val kotlin = project.extensions.getByType(KotlinMultiplatformExtension::class.java)
            kotlin.targets.withType(KotlinNativeTarget::class.java).matching { it.name == "ohosArm64" }.configureEach {
                val target = this
                project.pluginManager.withPlugin("org.jetbrains.compose") {
                    val resources = project.extensions.extraProperties.get(KotlinTargetResourcesPublication.EXTENSION_NAME) as KotlinTargetResourcesPublication
                    application.composeResources.convention(project.layout.dir(resources.resolveResources(target)))
                }
                binaries.withType(SharedLibrary::class.java).configureEach {
                    val link = linkTaskProvider
                    val library = link.map { it.outputFile.get() }
                    val tasks = listOf(buildTasks.getValue(buildType)) + listOfNotNull(prepareDevEco.takeIf { buildType.name.lowercase() == devEcoMode.get() })
                    for (task in tasks) {
                        task.configure {
                            nativeLibrary.fileProvider(library)
                            nativeHeader.fileProvider(library.map { it.resolveSibling("${it.nameWithoutExtension}_api.h") })
                        }
                    }
                }
            }
        }
    }
}
