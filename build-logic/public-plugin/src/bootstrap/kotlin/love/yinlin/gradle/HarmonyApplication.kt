package love.yinlin.gradle

import org.gradle.api.file.DirectoryProperty
import org.gradle.api.provider.Property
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
    const val AssembleDebug = "assembleHarmonyHap"
    const val AssembleRelease = "assembleHarmonyReleaseHap"
}
