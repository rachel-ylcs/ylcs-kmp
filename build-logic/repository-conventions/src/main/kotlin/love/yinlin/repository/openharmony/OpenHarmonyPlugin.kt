package love.yinlin.repository.openharmony

import love.yinlin.gradle.BuildDefaults
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.register
import java.io.File

class OpenHarmonyPlugin : Plugin<Project> {
    override fun apply(project: Project) {
        val extras = project.gradle.extensions.extraProperties
        val harmony = (extras.properties["rachel.harmony.sdkVersions"] as? BuildDefaults.Harmony) ?: BuildDefaults.Harmony()
        project.extensions.add("harmony", harmony)
        project.tasks.withType(BuildHarmonyHap::class.java).configureEach {
            minSdk.convention(project.provider { harmony.minSdk })
            compileSdk.convention(project.provider { harmony.compileSdk })
            targetSdk.convention(project.provider { harmony.targetSdk ?: harmony.compileSdk })
        }
        project.tasks.withType(PrepareHarmonyToolchain::class.java).configureEach {
            compileSdk.convention(project.provider { harmony.compileSdk })
        }
        val sdk = (extras.properties["rachel.harmony.nativeSdk"] as? String)?.let(::File) ?: return
        val managed = File(extras.get("rachel.harmony.managedSdk") as String)
        val vendor = extras.get("rachel.harmony.vendor") as File
        val workspace = extras.get("rachel.harmony.workspace") as File
        val version = extras.get("rachel.harmony.kotlin") as String
        val offline = project.gradle.startParameter.isOffline

        val install = project.tasks.register<InstallHarmonySdk>("installNativeSdk") {
            group = "open harmony"
            description = "Install the pinned public OpenHarmony SDK for the current host"
            sdkSpec.set(project.layout.projectDirectory.file("upstream/sdk.properties"))
            destination.fileValue(managed.parentFile)
            archive.fileProvider(project.providers.gradleProperty("harmony.sdk.archive").map(project::file))
            offlineMode.set(offline)
        }
        project.tasks.register<PrepareHarmonyToolchain>("prepareToolchain") {
            group = "open harmony"
            description = "Prepare the catalog-selected Kotlin/Native toolchain and ARM64 runtime"
            if (sdk == managed) dependsOn(install)
            directory.set(project.layout.projectDirectory)
            vendorDirectory.fileValue(vendor)
            distributionWorkspace.fileValue(workspace)
            kotlinVersion.set(version)
            nativeSdk.fileValue(sdk)
            officialNative.fileProvider(project.providers.gradleProperty("harmony.officialNative").map(project::file))
            jdk17.fileProvider(project.providers.gradleProperty("harmony.jdk17").map(project::file))
            offlineMode.set(offline)
        }
        project.tasks.register<PrepareHarmonyToolchain>("buildWindowsBaseline") {
            group = "open harmony"
            description = "Rebuild the official Windows Kotlin/Native baseline from source"
            directory.set(project.layout.projectDirectory)
            vendorDirectory.fileValue(vendor)
            distributionWorkspace.fileValue(workspace)
            kotlinVersion.set(version)
            nativeSdk.fileValue(sdk)
            jdk17.fileProvider(project.providers.gradleProperty("harmony.jdk17").map(project::file))
            offlineMode.set(offline)
            baseline.set(true)
        }
        project.tasks.register<VerifyHarmonySdk>("verifyNativeSdk") {
            group = "verification"
            description = "Verify the SDK's AArch64 C compiler and linker"
            if (sdk == managed) dependsOn(install)
            nativeSdk.fileValue(sdk)
            kotlinClang.fileProvider(project.providers.gradleProperty("harmony.kotlinClang").map(project::file))
            source.set(project.layout.projectDirectory.file("verification/sdk-probe.c"))
            outputDirectory.set(project.layout.buildDirectory.dir("sdk-probe"))
        }
    }
}
