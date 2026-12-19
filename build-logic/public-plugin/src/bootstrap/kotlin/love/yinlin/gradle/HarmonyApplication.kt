package love.yinlin.gradle

import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFile
import org.gradle.api.file.Directory
import org.gradle.api.provider.ListProperty
import org.gradle.api.provider.Property
import org.gradle.api.provider.Provider
import java.io.File

class HarmonyApplicationTemplate {
    var napiModule: String = ""
    var libraryName: String? = null
    var sources: File? = null
    var bundleName: String? = null
    var displayName: String? = null
    var vendor: String = "Rachel"
    var deviceTypes: List<String> = listOf("phone")
    var permissions: List<String> = emptyList()
    var backgroundModes: List<String> = emptyList()
    var pages: List<String> = listOf("pages/Index")
    var deepLinks: List<String> = emptyList()
    var devEcoModelVersion: String = "6.26.22"
}

abstract class HarmonyApplication {
    abstract val sources: DirectoryProperty
    abstract val napiModule: Property<String>
    abstract val composeResources: DirectoryProperty
    abstract val bundleName: Property<String>
    abstract val displayName: Property<String>
    abstract val vendor: Property<String>
    abstract val deviceTypes: ListProperty<String>
    abstract val permissions: ListProperty<String>
    abstract val backgroundModes: ListProperty<String>
    abstract val pages: ListProperty<String>
    abstract val deepLinks: ListProperty<String>
    abstract val devEcoModelVersion: Property<String>
}

object HarmonyApplicationTasks {
    const val RunDebug = "harmonyRunDebug"
    const val RunRelease = "harmonyRunRelease"
    const val Publish = "harmonyPublish"
    const val PrepareDevEco = "prepareDevEcoProject"
    const val LinkDebug = "linkDebugSharedOhosArm64"
    const val LinkRelease = "linkReleaseSharedOhosArm64"
    const val AssembleDebug = "assembleOhosArm64Debug"
    const val AssembleRelease = "assembleOhosArm64Release"
    const val InstallRunDebug = "runOhosArm64Debug"
    const val InstallRunRelease = "runOhosArm64Release"
    const val SignDebug = "signOhosArm64Debug"
    const val SignRelease = "signOhosArm64Release"
    const val SignReleaseApp = "signOhosArm64ReleaseApp"
}

class HarmonyDistribution(
    val releaseTask: String,
    val releaseHap: Provider<RegularFile>,
    val outputDirectory: Directory,
    val fileName: String,
)
