package love.yinlin.gradle

import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFile
import org.gradle.api.file.Directory
import org.gradle.api.provider.Property
import org.gradle.api.provider.Provider
import java.io.File

class HarmonyApplicationTemplate {
    var napiModule: String = ""
    var libraryName: String? = null
    var sources: File? = null
}

abstract class HarmonyApplication {
    abstract val sources: DirectoryProperty
    abstract val napiModule: Property<String>
    abstract val composeResources: DirectoryProperty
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
}

class HarmonyDistribution(
    val releaseTask: String,
    val releaseHap: Provider<RegularFile>,
    val outputDirectory: Directory,
    val fileName: String,
)
